package com.sgsreplica.core.m8;

import com.sgsreplica.core.m5.LobbyOpsEngine;
import com.sgsreplica.core.m5.LobbySimState;
import com.sgsreplica.core.m5.M52LotteryState;
import com.sgsreplica.core.m5.M5ShopOps;
import com.sgsreplica.core.m5.M5ShopState;
import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritOps;
import com.sgsreplica.core.m7.SpiritState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M8 P2/P3 子模块正反双向测试：M5 消费桥接、M7 礼包与直购、上限/跨日/防重、账本与落盘、无后台入口。 */
class VoucherModulesTest {
    @TempDir
    Path tmp;

    private VoucherEconomy eco(long seed) {
        VoucherIncomeConfig cfg = new VoucherIncomeConfig();
        cfg.params.put("matchDropBps", 10_000);
        return new VoucherEconomy(new VoucherState(seed, 1, new TreeMap<>()), new VoucherMailConfig(), cfg);
    }

    private SpiritOps spiritOps(long seed, VoucherState wallet) {
        return new SpiritOps(new SpiritState(seed, wallet.dayIndex, wallet.items), new SpiritConfig());
    }

    @Test
    void mallBridgeDeductsExactYuanbaoPriceKeepsLimitAndGoods() {
        VoucherEconomy e = eco(1L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M5ShopState shop = new M5ShopState(1L, 1);
        long yb0 = shop.yuanbao;
        assertTrue(b.buyShopItem(shop, "mall_gift_a"), "商城礼包原价 300 假元宝 -> 扣 300 代金券");
        assertEquals(9_700L, e.balance());
        assertEquals(yb0, shop.yuanbao, "假元宝余额复原，实际由钱包扣款");
        assertEquals(1, shop.items.get("goods_mall_gift_a"));
        assertEquals(1, shop.dailyBought.get("mall_gift_a"));
        assertTrue(b.buyShopItem(shop, "flash_a"), "限时秒杀 99 扣 99 无面额门槛");
        assertEquals(9_601L, e.balance());
        assertFalse(b.buyShopItem(shop, "flash_a"), "秒杀每日限购 1 次保持");
        assertEquals(9_601L, e.balance());
        assertFalse(b.buyShopItem(shop, "cele_box"), "纯积分兑换商品不走现金钱包");
    }

    @Test
    void mallBridgeRejectsWhenWalletInsufficientWithoutPartialMutation() {
        VoucherEconomy e = eco(2L);
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M5ShopState shop = new M5ShopState(1L, 1);
        String beforeShop = shop.stateTrace();
        assertFalse(b.buyShopItem(shop, "mall_gift_a"));
        assertEquals(beforeShop, shop.stateTrace(), "钱包余额不足时商城状态零副作用");
        assertEquals(0L, e.balance());
    }

    @Test
    void monthCardBuyAndDailyVoucherUsesM5RulesAndLimits() {
        VoucherEconomy e = eco(3L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M5ShopState shop = new M5ShopState(1L, 1);
        assertTrue(b.buyMonthCard(shop));
        assertEquals(9_700L, e.balance());
        assertEquals(31, shop.monthCardExpireDay);
        long first = b.claimMonthCardDailyVoucher(shop);
        assertTrue(first > 0L, "月卡每日领取联动活动奖励池发券");
        assertEquals(0L, b.claimMonthCardDailyVoucher(shop), "月卡同日不可重复领券");
        new M5ShopOps(shop).nextDay();
        e.nextDay();
        assertTrue(b.claimMonthCardDailyVoucher(shop) > 0L, "跨日后月卡与活动池恢复");
    }

    @Test
    void battlePassUnlockAndRewardPoolAntiRepeatAndDailyCap() {
        VoucherEconomy e = eco(4L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M5ShopState shop = new M5ShopState(1L, 1);
        assertTrue(b.unlockBattlePass(shop));
        assertEquals(10_000L - e.incomeConfig.longParam("battlePassUnlockVoucherPrice"), e.balance());
        assertFalse(b.unlockBattlePass(shop), "高级战令不可重复开通");
        assertTrue(b.claimBattlePassVoucher(shop, 1) > 0L, "解锁赠 100 经验达 1 级可领战令券");
        assertEquals(0L, b.claimBattlePassVoucher(shop, 1), "同一战令等级奖励终身防重");
    }

    @Test
    void m5SignInBridgeRespectsSignAntiRepeatAndCrossDay() {
        VoucherEconomy e = eco(5L);
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        LobbyOpsEngine signOps = new LobbyOpsEngine(new LobbySimState(5L, 1));
        assertTrue(b.signInWithVoucher(signOps) > 0L);
        assertEquals(0L, b.signInWithVoucher(signOps), "同日重复签到拒绝且不产券");
        signOps.nextDay();
        e.nextDay();
        assertTrue(b.signInWithVoucher(signOps) > 0L);
    }

    @Test
    void ruyiQianBridgeDeductsExactPriceAndRestoresTicketInventory() {
        VoucherEconomy e = eco(6L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M52LotteryState lot = new M52LotteryState(6L, 1);
        int ticketsBefore = lot.items.getOrDefault("qian_fan", 0);
        int poolBefore = bTicketCount(lot);
        String res = b.drawRuyiQian(lot, "fan");
        assertNotNull(res);
        assertTrue(res.startsWith("LIAN|") || res.startsWith("GRAND|"));
        assertEquals(10_000L - e.incomeConfig.longParam("ruyiQianTicketVoucherPrice"), e.balance());
        assertEquals(ticketsBefore, lot.items.getOrDefault("qian_fan", 0), "签材库存恢复原值");
        assertTrue(poolBefore > bTicketCount(lot) || lot.closedTubes.contains("fan"));
    }

    private int bTicketCount(M52LotteryState lot) {
        int[] a = lot.tubePool.get("fan");
        return a[0] + a[1] + a[2] + a[3];
    }

    @Test
    void ruyiQianBridgeRejectsClosedOrUnknownTubeWithoutCharging() {
        VoucherEconomy e = eco(7L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M52LotteryState lot = new M52LotteryState(7L, 1);
        lot.closedTubes.add("fan");
        assertNull(b.drawRuyiQian(lot, "fan"));
        assertNull(b.drawRuyiQian(lot, "unknown"));
        assertEquals(10_000L, e.balance());
    }

    @Test
    void duoBaoBridgeSingleAndTenPayExactAndCouponCountUnchanged() {
        VoucherEconomy e = eco(8L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M52LotteryState lot = new M52LotteryState(8L, 1);
        assertTrue(b.duoBaoDraw(lot, "wheel_a", 1));
        assertTrue(b.duoBaoDraw(lot, "wheel_a", 10));
        assertEquals(10_000L - 50L - 500L, e.balance());
        assertEquals(0, lot.items.getOrDefault("treasure_coupon", 0), "原夺宝券数量不变（券包由代金券折算）");
        assertEquals(11, lot.wheelDraws.get("wheel_a"));
        assertFalse(b.duoBaoDraw(lot, "wheel_a", 3), "非 1/10 抽拒绝");
        assertEquals(9_450L, e.balance());
    }

    @Test
    void prayBridgeUsesYuanbaoPositionWithoutConsumingActivityTicket() {
        VoucherEconomy e = eco(9L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M52LotteryState lot = new M52LotteryState(9L, 1);
        lot.activityTicket = 5L;
        long yb0 = lot.yuanbao;
        assertTrue(b.prayOnce(lot));
        assertEquals(9_800L, e.balance(), "即便有活动券，本桥接走原元宝 200 等价位置由钱包付");
        assertEquals(5L, lot.activityTicket);
        assertEquals(yb0, lot.yuanbao);
        assertEquals(1, lot.prayCount);
    }

    @Test
    void lianlianKanBridgeCharges60AndReturnsConfiguredOutcome() {
        VoucherEconomy e = eco(10L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        SpiritOps ops = spiritOps(10L, e.state);
        String out = b.lianlianKan(ops);
        assertNotNull(out);
        assertFalse(out.isEmpty());
        assertEquals(10_000L - 60L, e.balance());
        e.state.balance = 59L;
        assertNull(b.lianlianKan(ops), "余额 59 < 60 时拒绝且不扣费");
        assertEquals(59L, e.balance());
    }

    @Test
    void gmOfferBridgePricePoints328_268_60_88DeductExact() {
        VoucherEconomy e = eco(11L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        SpiritOps ops = spiritOps(11L, e.state);
        long b0 = e.balance();
        assertTrue(b.gmBuyOffer(ops, "gm_shenzhaoyun"));
        assertEquals(b0 - 328L, e.balance());
        assertTrue(b.gmBuyOffer(ops, "gm_cao_ying"));
        assertEquals(b0 - 328L - 268L, e.balance());
        assertTrue(b.gmBuyOffer(ops, "gm_box10"));
        assertEquals(b0 - 328L - 268L - 60L, e.balance());
        assertTrue(b.gmBuyOffer(ops, "gm_dan_pack"));
        assertEquals(b0 - 328L - 268L - 60L - 88L, e.balance());
    }

    @Test
    void gmOfferBridgeDailyLimitAndInsufficientBalanceReject() {
        VoucherEconomy e = eco(12L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        SpiritOps ops = spiritOps(12L, e.state);
        assertTrue(b.gmBuyOffer(ops, "gm_shenzhaoyun"));
        assertFalse(b.gmBuyOffer(ops, "gm_shenzhaoyun"), "神赵云礼包每日限买 1 次");
        e.state.balance = 100L;
        assertFalse(b.gmBuyOffer(ops, "gm_cao_ying"), "余额 100 不足 268 拒绝");
        assertEquals(100L, e.balance());
    }

    @Test
    void directSpiritBuySupportsSpecifiedAndCustomExactPrices() {
        VoucherEconomy e = eco(13L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        SpiritOps ops = spiritOps(13L, e.state);
        assertTrue(b.buySpiritByVoucher(ops, 722, 328L), "神吕蒙 328");
        assertTrue(b.buySpiritByVoucher(ops, 709, 268L), "曹婴 268");
        assertEquals(10_000L - 596L, e.balance());
        assertFalse(b.buySpiritByVoucher(ops, 99999, 1L));
        assertTrue(b.buySpiritByVoucher(ops, 705, 1_000L), "支持任意正整数定价无面额限制");
        assertEquals(10_000L - 596L - 1_000L, e.balance());
    }

    @Test
    void legacyCurrenciesUnchangedAcrossBridgeSuccessAndFailure() {
        VoucherEconomy e = eco(14L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        M5ShopState shop = new M5ShopState(1L, 1);
        M52LotteryState lot = new M52LotteryState(14L, 1);
        SpiritOps ops = spiritOps(14L, e.state);
        long sy = shop.yuanbao;
        long ly = lot.yuanbao;
        long lg = ops.state.gmVouchers;
        b.buyShopItem(shop, "mall_gift_b");
        b.buyMonthCard(shop);
        b.drawRuyiQian(lot, "gold");
        b.duoBaoDraw(lot, "w1", 1);
        b.prayOnce(lot);
        b.gmBuyOffer(ops, "gm_box10");
        b.buySpiritByVoucher(ops, 722, 328L);
        assertEquals(sy, shop.yuanbao);
        assertEquals(ly, lot.yuanbao);
        assertEquals(lg, ops.state.gmVouchers);
    }

    @Test
    void stateTraceCoversAllBridgeFlowsAndStoreRoundTripExact() {
        VoucherEconomy e = eco(15L);
        e.claimStartupMail();
        VoucherM5Bridge b = new VoucherM5Bridge(e);
        b.buyShopItem(new M5ShopState(1L, 1), "special_a");
        b.buyMonthCard(new M5ShopState(1L, 1));
        Path f = tmp.resolve("full_bridge.properties");
        VoucherStateStore.save(f, e.state);
        VoucherState loaded = VoucherStateStore.load(f, 1L, 1, new TreeMap<>());
        assertEquals(e.state.stateTrace(), loaded.stateTrace());
        assertTrue(e.state.stateTrace().contains("special_a"));
        assertTrue(e.state.stateTrace().contains("buyMonthCard"));
    }

    @Test
    void ledgerIsChronologicalAndRunningBalancesChainExactly() {
        VoucherEconomy e = eco(16L);
        e.claimStartupMail();
        e.recordMatch("身份", true);
        e.claimTask("game_1");
        e.spend(268L, VoucherEconomy.EXP_SPIRIT, "曹婴");
        long running = 0L;
        long prevSeq = 0L;
        for (VoucherLedgerEntry row : e.state.ledger) {
            assertTrue(row.seq() > prevSeq);
            prevSeq = row.seq();
            running += "收入".equals(row.direction()) ? row.amount() : -row.amount();
            assertEquals(running, row.balanceAfter());
        }
        assertEquals(e.balance(), running);
    }

    @Test
    void globalDailyTotalCapBoundsCombinedFourChannels() {
        VoucherIncomeConfig cfg = new VoucherIncomeConfig();
        cfg.params.put("matchDropBps", 10_000);
        cfg.params.put("matchDailyCap", 10_000);
        cfg.params.put("taskDailyCap", 10_000);
        cfg.params.put("pveDailyCap", 10_000);
        cfg.params.put("activityDailyCap", 10_000);
        cfg.params.put("dailyTotalCap", 100);
        VoucherEconomy e = new VoucherEconomy(new VoucherState(17L, 1, null), new VoucherMailConfig(), cfg);
        e.claimStartupMail();
        for (int i = 0; i < 5; i++) {
            e.recordMatch("身份", true);
        }
        e.settlePve("困难", true);
        e.claimActivityReward("op_festival_pool");
        e.claimActivityReward("op_festival_pool");
        assertEquals(100L, e.state.dailyTotalIncome, "全局日产出总上限精确封顶（不含首邮）");
        assertEquals(10_100L, e.balance(), "首邮 10000 不计入玩法日上限，玩法产出合计精确 100");
    }

    @Test
    void channelCapTruncatesPartialRewardAtExactRemainder() {
        VoucherIncomeConfig cfg = new VoucherIncomeConfig();
        cfg.params.put("matchDropBps", 10_000);
        cfg.params.put("matchBaseMin", 50);
        cfg.params.put("matchBaseMax", 50);
        cfg.params.put("matchDailyCap", 60);
        VoucherEconomy e = new VoucherEconomy(new VoucherState(18L, 1, null), new VoucherMailConfig(), cfg);
        for (int i = 0; i < 5; i++) {
            e.recordMatch("身份", true);
        }
        assertEquals(60L, e.channelIncomeToday(VoucherEconomy.CH_MATCH));
        assertEquals(60L, e.balance());
    }

    @Test
    void crossDayPreservesWalletMailItemsLedgerAndPeriodClaims() {
        VoucherEconomy e = eco(19L);
        e.claimStartupMail();
        e.claimActivityOnce("period_once_x", 10L);
        int ledgers = e.state.ledger.size();
        int itemCount = e.state.items.size();
        long bal = e.balance();
        e.nextDay();
        assertEquals(bal, e.balance());
        assertTrue(e.state.mailClaimed);
        assertEquals(itemCount, e.state.items.size());
        assertEquals(ledgers, e.state.ledger.size());
        assertFalse(e.state.activityOnceClaimed.isEmpty());
    }

    @Test
    void noUnlimitedTopUpOrRechargeTierApiExposedInM8Classes() throws Exception {
        for (Class<?> cls : new Class<?>[]{VoucherEconomy.class, VoucherM5Bridge.class}) {
            for (Method m : cls.getDeclaredMethods()) {
                String n = m.getName().toLowerCase();
                assertFalse(n.contains("recharge") || n.contains("mock") || n.contains("topup")
                        || n.contains("addfree") || n.contains("freerefill"), "禁止凭空加券/充值档位接口：" + n);
            }
        }
        Path src = Path.of("src/main/java/com/sgsreplica/core/m8/VoucherM5Bridge.java");
        if (Files.isRegularFile(src)) {
            String text = Files.readString(src);
            assertFalse(text.contains(".mockRecharge("), "桥接源码不得调用 M5 模拟充值");
        }
    }

    @Test
    void splitMix64RngStatePersistsAndContinuesIdenticalSequence() {
        VoucherEconomy e = eco(21L);
        e.recordMatch("身份", true);
        e.recordMatch("2v2", true);
        Path f = tmp.resolve("rng.properties");
        VoucherStateStore.save(f, e.state);
        VoucherState loaded = VoucherStateStore.load(f, 1L, 1, new TreeMap<>());
        VoucherEconomy e2 = new VoucherEconomy(loaded, new VoucherMailConfig(), e.incomeConfig);
        for (int i = 0; i < 5; i++) {
            long x = e.recordMatch("身份", true);
            long y = e2.recordMatch("身份", true);
            assertEquals(x, y);
            assertEquals(e.state.stateTrace(), e2.state.stateTrace());
        }
    }

    @Test
    void sharedInventoryMapVisibleDirectlyInM5LotteryAndM7Spirit() {
        Map<String, Integer> m52Items = new TreeMap<>();
        VoucherState vs = new VoucherState(22L, 1, m52Items);
        VoucherEconomy e = new VoucherEconomy(vs, new VoucherMailConfig(), new VoucherIncomeConfig());
        SpiritState ss = new SpiritState(22L, 1, m52Items);
        e.claimStartupMail();
        assertEquals(2_000, m52Items.get(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN)));
        assertEquals(2_000, ss.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN)),
                "共享同一底层 Map 时 M5 与 M7 包裹同时可见首邮道具");
        assertEquals(10, vs.items.get("recruit_ticket"));
    }

    @Test
    void pveChannelCapDoesNotBurnRewardChancesWhenCapExhausted() {
        VoucherIncomeConfig cfg = new VoucherIncomeConfig();
        cfg.params.put("pveDailyCap", 10);
        cfg.params.put("pveCasualReward", 12L);
        VoucherEconomy e = new VoucherEconomy(new VoucherState(23L, 1, null), new VoucherMailConfig(), cfg);
        assertEquals(10L, e.settlePve("休闲", true), "渠道剩余 10 只发 10（部分截断披露）");
        assertEquals(1, e.state.pveRewardsLeft);
        assertEquals(0L, e.settlePve("休闲", true), "渠道上限耗尽返回 0 且不再扣奖励次数");
        assertEquals(1, e.state.pveRewardsLeft);
    }

    @Test
    void matchRecordsEveryGameIncludingLossPersistAcrossReload() {
        VoucherEconomy e = eco(24L);
        e.recordMatch("身份", true);
        e.recordMatch("2v2", false);
        e.recordMatch("欢乐成双", false);
        Path f = tmp.resolve("matches.properties");
        VoucherStateStore.save(f, e.state);
        VoucherState loaded = VoucherStateStore.load(f, 1L, 1, new TreeMap<>());
        assertEquals(3, loaded.matchRecords.size());
        assertTrue(loaded.matchRecords.get(1).contains("win=false"));
        assertEquals(e.state.stateTrace(), loaded.stateTrace());
    }
}
