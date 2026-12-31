package com.sgsreplica.core.m8;

import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritOps;
import com.sgsreplica.core.m7.SpiritState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M8 P1 先做先测：现金式钱包、首邮 mailClaimed 防重、四类产券、上限与跨日、stateTrace 确定性。 */
class VoucherP1FrameworkTest {
    @TempDir
    Path tmp;

    private VoucherEconomy newEconomy(long seed) {
        VoucherState s = new VoucherState(seed, 10, new TreeMap<>());
        return new VoucherEconomy(s, new VoucherMailConfig(), new VoucherIncomeConfig());
    }

    @Test
    void firstLoginDeliversUnreadMailAndClaimCredits10000AndItemsOnce() {
        VoucherEconomy eco = newEconomy(101L);
        assertEquals(0L, eco.balance(), "首邮领取前现金钱包初始为 0");
        eco.ensureStartupMail();
        assertEquals(1, eco.unreadMailCount());
        assertTrue(eco.state.mailDelivered && eco.state.mailUnread && !eco.state.mailClaimed);
        assertTrue(eco.claimStartupMail());
        assertEquals(10_000L, eco.balance());
        assertEquals(0, eco.unreadMailCount());
        assertTrue(eco.state.mailClaimed);
        assertTrue(eco.state.stateTrace().contains("mailClaimed=true"));
        assertEquals(10, eco.state.items.get("recruit_ticket"));
        assertEquals(3, eco.state.items.get("skin_pack"));
        assertEquals(2_000, eco.state.items.get(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN)));
        assertEquals(1, eco.state.items.get("rare_seal_box"));
        assertEquals(200, eco.state.items.get("silver"));
        assertEquals(5, eco.state.items.get("hand_luck_card"));
        assertEquals(5, eco.state.items.get("swap_card"));
        assertEquals(10, eco.state.items.get(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX)));
        assertEquals(1, eco.state.items.get(SpiritConfig.itemKey(SpiritConfig.ID_TURNSHENG_DAN)));
        assertFalse(eco.claimStartupMail(), "同一存档不可二次领取首邮");
        assertEquals(10_000L, eco.balance());
    }

    @Test
    void mailClaimedSurvivesStoreRoundTripAndNeverReissuesOnReload() {
        VoucherEconomy eco = newEconomy(102L);
        eco.ensureStartupMail();
        assertTrue(eco.claimStartupMail());
        Path f = tmp.resolve("save/m8_wallet.properties");
        VoucherStateStore.save(f, eco.state);
        VoucherState loaded = VoucherStateStore.load(f, 999L, 99, new TreeMap<>());
        assertEquals(eco.state.stateTrace(), loaded.stateTrace());
        VoucherEconomy again = new VoucherEconomy(loaded, new VoucherMailConfig(), new VoucherIncomeConfig());
        again.ensureStartupMail();
        assertEquals(0, again.unreadMailCount());
        assertFalse(again.claimStartupMail());
        assertEquals(10_000L, again.balance());
        assertEquals(10, loaded.items.get("recruit_ticket"), "重读后道具不重复叠加");
    }

    @Test
    void cashWalletDeductsArbitraryAmountsWithoutDenominationOrMinimumThreshold() {
        VoucherEconomy eco = newEconomy(103L);
        eco.claimStartupMail();
        long[] amounts = {328L, 268L, 60L, 88L, 200L, 1_000L};
        long expected = 10_000L;
        for (long a : amounts) {
            assertTrue(eco.spend(a, VoucherEconomy.EXP_SHOP, "任意面额测试"));
            expected -= a;
            assertEquals(expected, eco.balance(), "扣多少就是多少：" + a);
        }
        assertTrue(eco.spend(1L, VoucherEconomy.EXP_LOTTERY, "1 枚也可支付"), "无满额或面额下限门槛");
        expected -= 1L;
        assertEquals(expected, eco.balance());
        String beforeFail = eco.state.stateTrace();
        assertFalse(eco.spend(eco.balance() + 1L, VoucherEconomy.EXP_SHOP, "超额拒绝"));
        assertFalse(eco.spend(0L, VoucherEconomy.EXP_SHOP, "零额拒绝"));
        assertFalse(eco.spend(-5L, VoucherEconomy.EXP_SHOP, "负额拒绝"));
        assertFalse(eco.spend(1L, "未知去向", "非法类别拒绝"));
        assertEquals(beforeFail, eco.state.stateTrace(), "拒绝扣款不改状态与余额");
    }

    @Test
    void mailAndIncomeConfigsAreSeparateAndConfigDriven() {
        Map<String, Integer> customItems = new TreeMap<>();
        customItems.put("custom_item", 7);
        VoucherMailConfig mailCfg = new VoucherMailConfig("自定义首邮", 777L, customItems, "测试");
        VoucherIncomeConfig incomeCfg = new VoucherIncomeConfig();
        incomeCfg.params.put("matchDropBps", 10_000);
        incomeCfg.params.put("matchBaseMin", 50);
        incomeCfg.params.put("matchBaseMax", 50);
        VoucherState s = new VoucherState(1L, 1, null);
        VoucherEconomy eco = new VoucherEconomy(s, mailCfg, incomeCfg);
        assertTrue(eco.claimStartupMail());
        assertEquals(777L, eco.balance());
        assertEquals(7, s.items.get("custom_item"));
        long drop = eco.recordMatch("身份", true);
        assertTrue(drop >= 50 + incomeCfg.intParam("matchWinBonus")
                        + incomeCfg.intParam("matchFirstWinBonus"),
                "掉落数值由 incomeConfig 参数决定，与首邮配置独立");
    }

    @Test
    void matchDropModesBonusFirstWinLossAndInvalidModeDeterministic() {
        VoucherIncomeConfig cfg = new VoucherIncomeConfig();
        cfg.params.put("matchDropBps", 10_000);
        VoucherEconomy a = new VoucherEconomy(new VoucherState(777L, 1, null), new VoucherMailConfig(), cfg);
        VoucherEconomy b = new VoucherEconomy(new VoucherState(777L, 1, null), new VoucherMailConfig(), cfg);
        for (VoucherEconomy e : new VoucherEconomy[]{a, b}) {
            long first = e.recordMatch("身份", true);
            assertTrue(first >= 8 + 2 + 5 && first <= 15 + 2 + 5, "首胜含基础 8~15 + 胜方 + 首胜加成");
            long second = e.recordMatch("2v2", true);
            assertTrue(second >= 10 && second <= 17, "非首胜含基础与胜方加成但无首胜加成");
            assertEquals(0L, e.recordMatch("欢乐成双", false), "失败不触发胜利掉落");
            assertEquals(-1L, e.recordMatch("武将练习", true), "非指定模式拒绝计入掉落");
        }
        assertEquals(3, a.state.gamesToday, "仅三个合法模式局数计入任务进度");
        assertEquals(3, a.state.matchRecords.size());
        assertEquals(a.state.stateTrace(), b.state.stateTrace(), "同种子 SplitMix64 两跑逐字一致");
    }

    @Test
    void matchChannelCapAndGlobalDailyCapPreventFarmingAndResetNextDay() {
        VoucherIncomeConfig cfg = new VoucherIncomeConfig();
        cfg.params.put("matchDropBps", 10_000);
        cfg.params.put("matchBaseMin", 50);
        cfg.params.put("matchBaseMax", 50);
        cfg.params.put("matchDailyCap", 80);
        cfg.params.put("dailyTotalCap", 100);
        VoucherEconomy eco = new VoucherEconomy(new VoucherState(9L, 1, null), new VoucherMailConfig(), cfg);
        long sum = 0L;
        for (int i = 0; i < 10; i++) {
            sum += eco.recordMatch("身份", true);
        }
        assertEquals(80L, sum, "对局渠道日上限精确封顶");
        assertEquals(80L, eco.channelIncomeToday(VoucherEconomy.CH_MATCH));
        assertEquals(80L, eco.balance());
        eco.nextDay();
        assertEquals(0L, eco.channelIncomeToday(VoucherEconomy.CH_MATCH));
        assertTrue(eco.recordMatch("身份", true) > 0L, "跨日后对局产券上限重置恢复");
    }

    @Test
    void dailyTasksProgressAntiRepeatAndCrossDayReset() {
        VoucherEconomy eco = newEconomy(11L);
        assertEquals(0L, eco.claimTask("game_3"), "未完成 3 局不可领");
        eco.recordMatch("身份", false);
        eco.recordMatch("2v2", false);
        eco.recordMatch("欢乐成双", true);
        eco.recordSpiritUse();
        eco.recordAtlasOpen();
        long expected = eco.incomeConfig.taskById("game_1").reward()
                + eco.incomeConfig.taskById("game_3").reward()
                + eco.incomeConfig.taskById("spirit_use_1").reward()
                + eco.incomeConfig.taskById("atlas_open_1").reward();
        long got = eco.claimTask("game_1") + eco.claimTask("game_3")
                + eco.claimTask("spirit_use_1") + eco.claimTask("atlas_open_1");
        assertEquals(expected, got);
        assertEquals(0L, eco.claimTask("game_3"), "重复领取拒绝");
        eco.nextDay();
        assertEquals(0, eco.taskProgress("game_3"));
        assertTrue(eco.state.claimedTasks.isEmpty());
        assertEquals(0L, eco.claimTask("game_1"));
    }

    @Test
    void pveRewards12_30_45AndDailyTwoChancesVictoryConsumesLossFree() {
        VoucherEconomy eco = newEconomy(12L);
        assertEquals(12L, eco.settlePve("休闲", true));
        assertEquals(1, eco.state.pveRewardsLeft);
        assertEquals(30L, eco.settlePve("普通", true));
        assertEquals(0, eco.state.pveRewardsLeft);
        assertEquals(0L, eco.settlePve("困难", true), "奖励次数耗尽后胜利不再发券");
        assertEquals(42L, eco.balance());
        eco.nextDay();
        assertEquals(2, eco.state.pveRewardsLeft, "跨日补充至 2 次");
        assertEquals(45L, eco.settlePve("困难", true));
        assertEquals(1, eco.state.pveRewardsLeft);
        assertEquals(0L, eco.settlePve("困难", false), "失败不消耗奖励次数也不发券");
        assertEquals(1, eco.state.pveRewardsLeft);
        assertEquals(-1L, eco.settlePve("炼狱", true), "非法难度拒绝");
        eco.state.pveRewardsLeft = 3;
        eco.nextDay();
        assertEquals(3, eco.state.pveRewardsLeft, "大于等于 2 次不额外补充也不扣减");
    }

    @Test
    void activityDailyLimitPeriodOnceAntiRepeatAndCrossDayRules() {
        VoucherEconomy eco = newEconomy(13L);
        assertTrue(eco.claimActivityReward("sign_daily") > 0L);
        assertEquals(0L, eco.claimActivityReward("sign_daily"), "签到每日限 1 次防重");
        assertTrue(eco.claimActivityReward("pass_lv_reward") > 0L);
        assertTrue(eco.claimActivityReward("pass_lv_reward") > 0L);
        assertEquals(0L, eco.claimActivityReward("pass_lv_reward"), "战令奖励池每日 2 次上限");
        assertTrue(eco.claimActivityOnce("spring_act_gift", 40L) > 0L);
        eco.nextDay();
        assertTrue(eco.claimActivityReward("sign_daily") > 0L, "跨日签到奖励可重新领取");
        assertEquals(0L, eco.claimActivityOnce("spring_act_gift", 40L), "周期一次性奖励跨日不重置");
        eco.rolloverActivityPeriod();
        assertTrue(eco.claimActivityOnce("spring_act_gift", 40L) > 0L, "换期后才可再次领取");
    }

    @Test
    void fiveIncomeSourcesAndFourExpenseTargetsAppearInLedgerAndDeterministic() {
        VoucherEconomy eco = newEconomy(14L);
        eco.incomeConfig.params.put("matchDropBps", 10_000);
        eco.claimStartupMail();
        eco.recordMatch("身份", true);
        eco.recordSpiritUse();
        eco.claimTask("spirit_use_1");
        eco.settlePve("normal", true);
        eco.claimActivityReward("sign_daily");
        eco.spend(200L, VoucherEconomy.EXP_SHOP, "商城测试");
        eco.spend(60L, VoucherEconomy.EXP_LOTTERY, "抽奖测试");
        eco.spend(300L, VoucherEconomy.EXP_PASS, "月卡测试");
        eco.spend(88L, VoucherEconomy.EXP_SPIRIT, "将灵测试");
        for (String src : new String[]{"首邮", "对局", "任务", "PVE", "活动"}) {
            assertTrue(eco.state.ledger.stream().anyMatch(e -> src.equals(e.category()) && "收入".equals(e.direction())),
                    "流水须含收入来源：" + src);
        }
        for (String dst : new String[]{"商城", "抽奖", "战令月卡", "将灵直购"}) {
            assertTrue(eco.state.ledger.stream().anyMatch(e -> dst.equals(e.category()) && "支出".equals(e.direction())),
                    "流水须含消费去向：" + dst);
        }
        assertTrue(eco.state.totalIncome - eco.state.totalExpense == eco.balance());
        Path f = tmp.resolve("ledger.properties");
        VoucherStateStore.save(f, eco.state);
        assertEquals(eco.state.stateTrace(), VoucherStateStore.load(f, 1L, 1, new TreeMap<>()).stateTrace());
    }

    @Test
    void balanceExhaustedThenReplenishedOnlyByGameplayLoop() {
        VoucherEconomy eco = newEconomy(15L);
        eco.incomeConfig.params.put("matchDropBps", 10_000);
        eco.claimStartupMail();
        assertTrue(eco.spend(10_000L, VoucherEconomy.EXP_SHOP, "用完首邮启动资金"));
        assertEquals(0L, eco.balance());
        assertTrue(eco.recordMatch("身份", true) > 0L);
        assertTrue(eco.claimTask("game_1") > 0L);
        assertTrue(eco.settlePve("hard", true) > 0L);
        assertTrue(eco.claimActivityReward("sign_daily") > 0L);
        assertTrue(eco.balance() > 0L, "余额归零后仅玩法产券即可持续积累");
        assertFalse(eco.state.stateTrace().contains("gmMockRecharge"));
    }

    @Test
    void m7GmBuySpiritByVoucherLinkagePriceDailyLimitAndCrossDayReset() {
        VoucherEconomy eco = newEconomy(16L);
        eco.claimStartupMail();
        SpiritState ss = new SpiritState(16L, eco.state.dayIndex, eco.state.items);
        SpiritOps ops = new SpiritOps(ss, new SpiritConfig());
        long b0 = eco.balance();
        assertTrue(eco.buySpiritByVoucher(ops, 703, 328L), "神赵云 328 经 M8 钱包支付");
        assertEquals(b0 - 328L, eco.balance());
        assertEquals(328L, eco.state.ledger.get(eco.state.ledger.size() - 1).amount());
        assertTrue(ss.atlas.contains("703"));
        assertFalse(eco.buySpiritByVoucher(ops, 703, 328L), "每日限购 1 次保持");
        long beforePoor = eco.balance();
        assertFalse(eco.buySpiritByVoucher(ops, 709, beforePoor + 1L), "余额不足拒绝且将灵不发放");
        assertFalse(ss.atlas.contains("709"));
        eco.nextDay(ops);
        assertTrue(eco.buySpiritByVoucher(ops, 703, 328L), "跨日限购重置可再买（重复转碎片）");
        assertNotEquals(b0, eco.balance());
    }
}
