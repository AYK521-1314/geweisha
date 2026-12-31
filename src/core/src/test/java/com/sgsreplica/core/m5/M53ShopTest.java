package com.sgsreplica.core.m5;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** M5-3 商城/模拟充值/战令月卡/PVE/武将练习/图鉴/公会包裹离线仿真单测。 */
class M53ShopTest {
    @TempDir Path tmp;

    private static M5ShopOps shop(M5ShopState s) { return new M5ShopOps(s); }
    private static M5PlayModesOps modes(M5ShopState s) { return new M5PlayModesOps(s); }

    @Test void shopMallAndSpecialSaleBuy() {
        M5ShopState s = new M5ShopState(1L, 20000);
        long y0 = s.yuanbao;
        assertTrue(shop(s).buyShopItem("mall_gift_a"));
        assertTrue(shop(s).buyShopItem("special_a"));
        assertEquals(y0 - 480L, s.yuanbao);
        assertEquals(1, s.items.get("goods_mall_gift_a"));
        assertEquals(1, s.items.get("goods_special_a"));
        assertFalse(shop(s).buyShopItem("not_exist_item"));
    }

    @Test void flashSaleDailyLimitAndReset() {
        M5ShopState s = new M5ShopState(2L, 20000);
        assertTrue(shop(s).buyShopItem("flash_a"));
        assertFalse(shop(s).buyShopItem("flash_a")); // 日限 1
        shop(s).nextDay();
        assertTrue(shop(s).buyShopItem("flash_a")); // 跨日恢复限购
    }

    @Test void installmentFirstEnjoyPayAndBailout() {
        M5ShopState s = new M5ShopState(3L, 20000);
        assertTrue(shop(s).payInstallment("shen_box"));
        assertFalse(s.installmentDone.contains("shen_box")); // 未付清不交付
        long spendBefore = s.activitySpend;
        assertTrue(shop(s).bailOutInstallment("shen_box"));
        assertTrue(s.installmentDone.contains("shen_box"));
        assertEquals(spendBefore, s.activitySpend); // 元宝补齐不计入活动消费
        assertEquals(1, s.items.get("xianxiang_shen_box"));
        assertFalse(shop(s).payInstallment("shen_box")); // 已付清拒绝重复付
    }

    @Test void celebrationMallExchangeWithDouPoints() {
        M5ShopState s = new M5ShopState(4L, 20000);
        s.douPoints = 60L;
        assertTrue(shop(s).buyShopItem("cele_box"));
        assertEquals(0L, s.douPoints);
        assertFalse(shop(s).buyShopItem("cele_box")); // 积分不足
    }

    @Test void mockRechargeFakeOnlyIncreasesYuanbao() {
        M5ShopState s = new M5ShopState(5L, 20000);
        long y0 = s.yuanbao;
        assertTrue(shop(s).mockRecharge(2));
        assertEquals(y0 + 680L, s.yuanbao);
        assertEquals(68L, s.simRechargeTotalYuan);
        assertFalse(shop(s).mockRecharge(99));
    }

    @Test void battlePassExpLevelUpAndRewardAntiRepeat() {
        M5ShopState s = new M5ShopState(6L, 20000);
        shop(s).addBpExp(350); // 3 级
        assertEquals(3, shop(s).bpLevel());
        assertFalse(shop(s).claimBpReward(4));
        assertTrue(shop(s).claimBpReward(3));
        long yb = s.yuanbao;
        assertFalse(shop(s).claimBpReward(3)); // 防重
        assertEquals(yb, s.yuanbao);
    }

    @Test void battlePassBeansYearExchangeListAndHeroExchange() {
        M5ShopState s = new M5ShopState(7L, 20000);
        shop(s).addBpExp(400); // 升到 4 级可领 1,2,3,4
        for (int lv = 1; lv <= 4; lv++) assertTrue(shop(s).claimBpReward(lv));
        assertTrue(s.upgradeCoupons >= 2); // 4 级给 4 张升级券? 仅 level>=3 每次给 1 -> 2 张（lv3,lv4）
        assertFalse(M5ShopOps.BP_EXCHANGE_LIST.isEmpty());
        assertTrue(shop(s).exchangeBpHero(M5ShopOps.BP_EXCHANGE_LIST.get(0)));
        assertFalse(shop(s).exchangeBpHero(M5ShopOps.BP_EXCHANGE_LIST.get(0))); // 同项防重
    }

    @Test void monthCardActivateDailyClaimAntiRepeat() {
        M5ShopState s = new M5ShopState(8L, 20000);
        assertTrue(shop(s).buyMonthCard());
        long yb = s.yuanbao;
        assertTrue(shop(s).claimMonthCardDaily());
        assertEquals(150L, s.yuanbao - yb);
        assertFalse(shop(s).claimMonthCardDaily()); // 当日防重
        shop(s).nextDay();
        assertTrue(shop(s).claimMonthCardDaily()); // 次日可再领
    }

    @Test void monthCardAndGloryExchangeList() {
        M5ShopState s = new M5ShopState(9L, 20000);
        assertEquals(3, M5ShopOps.MONTH_EXCHANGE_LIST.size());
        assertTrue(shop(s).exchangeMonthList(M5ShopOps.MONTH_EXCHANGE_LIST.get(0)));
        assertFalse(shop(s).exchangeMonthList(M5ShopOps.MONTH_EXCHANGE_LIST.get(0)));
        long g0 = s.gloryPoints;
        assertTrue(shop(s).exchangeGlory("glory_hero_box", 50L));
        assertEquals(50L, g0 - s.gloryPoints);
        assertFalse(shop(s).exchangeGlory("glory_hero_box", 50L));
    }

    @Test void pveUnlockRequiresLevel30() {
        M5ShopState s = new M5ShopState(10L, 20000);
        s.playerLevel = 29;
        assertEquals("LOCKED", modes(s).pveFinish(true));
        s.playerLevel = 30;
        int item0 = s.items.getOrDefault("pve_pao_reward", 0);
        assertEquals("WIN_REWARD|1", modes(s).pveFinish(true)); // 无需道具直接结算胜利
        assertEquals(item0 + 1, s.items.get("pve_pao_reward"));
    }

    @Test void pveWinConsumesRewardCountTwoPerDayAndLoseFree() {
        M5ShopState s = new M5ShopState(11L, 20000);
        assertEquals("LOSE_NO_COST", modes(s).pveFinish(false));
        assertEquals(2, s.pveRewardLeft); // 失败不消耗奖励次数
        assertEquals("WIN_REWARD|1", modes(s).pveFinish(true));
        assertEquals("WIN_REWARD|0", modes(s).pveFinish(true));
        assertEquals("WIN_NO_REWARD_LEFT", modes(s).pveFinish(true)); // 次数耗尽胜利不再发奖扣已尽次数
        assertEquals(0, s.pveRewardLeft);
        assertEquals(2, s.items.get("pve_pao_reward"));
    }

    @Test void pveDailyResetRestoresTwoChances() {
        M5ShopState s = new M5ShopState(12L, 20000);
        modes(s).pveFinish(true); modes(s).pveFinish(true);
        assertEquals(0, s.pveRewardLeft);
        shop(s).nextDay();
        assertEquals(2, s.pveRewardLeft);
    }

    @Test void practiceRequiresLevel7Unlock() {
        M5ShopState s = new M5ShopState(13L, 20000);
        s.playerLevel = 6;
        assertFalse(modes(s).createPracticeRoom());
        s.playerLevel = 7;
        assertTrue(modes(s).createPracticeRoom());
    }

    @Test void practiceFourGeneralsGlobalNoDuplicate() {
        M5ShopState s = new M5ShopState(14L, 20000);
        assertFalse(modes(s).startPracticeRound() && s.practiceGenerals.size() == 0);
        assertFalse(modes(s).setPracticeConfig(List.of("a", "b", "c"), 15)); // 长度非4拒绝
        assertTrue(modes(s).setPracticeConfig(List.of("dup", "x", "y", "dup"), 15));
        assertFalse(modes(s).startPracticeRound()); // 4 将含重复拒绝开局
        assertTrue(modes(s).setPracticeConfig(List.of("a", "b", "c", "d"), 30));
        assertTrue(modes(s).startPracticeRound());
        assertEquals(4, s.practiceGenerals.stream().distinct().count());
    }

    @Test void practiceSettingsOnlyApplyNextRound() {
        M5ShopState s = new M5ShopState(15L, 20000);
        assertTrue(modes(s).startPracticeRound()); // 当前默认 15s, g1..g4
        assertEquals(15, s.practiceTimeSec);
        assertTrue(modes(s).setPracticeConfig(List.of("n1", "n2", "n3", "n4"), 60));
        assertEquals(15, s.practiceTimeSec); // 当前局参数不变（仅下局生效）
        assertTrue(s.practiceGenerals.get(0).equals("g1"));
        modes(s).exitPracticeRoom();
        assertTrue(modes(s).startPracticeRound());
        assertEquals(60, s.practiceTimeSec);
        assertEquals("n1", s.practiceGenerals.get(0));
    }

    @Test void practiceRoundTimeOptions15_30_60() {
        M5ShopState s = new M5ShopState(16L, 20000);
        for (int t : new int[]{15, 30, 60}) {
            assertTrue(modes(s).setPracticeConfig(List.of("a", "b", "c", "d"), t));
        }
        assertFalse(modes(s).setPracticeConfig(List.of("a", "b", "c", "d"), 45));
    }

    @Test void practiceFirstRoundInfiniteHandSwapNoCardCost() {
        M5ShopState s = new M5ShopState(17L, 20000);
        s.items.put("hand_luck_card", 5); // 5 张手气卡
        assertTrue(modes(s).startPracticeRound());
        for (int i = 0; i < 50; i++) assertTrue(modes(s).swapFirstRoundHand());
        assertEquals(50, s.practiceHandSwaps);
        assertEquals(5, s.items.get("hand_luck_card")); // 手气卡一张不耗
        modes(s).enterSecondRoundForTest();
        assertFalse(modes(s).swapFirstRoundHand()); // 非首轮不再无限换
    }

    @Test void practiceExitAnytimeNoPenalty() {
        M5ShopState s = new M5ShopState(18L, 20000);
        assertTrue(modes(s).startPracticeRound());
        long y0 = s.yuanbao;
        assertTrue(modes(s).exitPracticeRoom());
        assertFalse(s.practiceInGame);
        assertEquals(y0, s.yuanbao);
        assertEquals(1000, s.rankPoints);
    }

    @Test void practiceDataIsolationFromRecordAndRewards() {
        M5ShopState s = new M5ShopState(19L, 20000);
        s.playerWins = 12; s.rankPoints = 1500; s.taskProgress = 7;
        String guardBefore = s.isolatedGuardTrace();
        String traceBefore = s.stateTrace();
        assertTrue(modes(s).startPracticeRound());
        modes(s).swapFirstRoundHand(); modes(s).swapFirstRoundHand();
        String msg = modes(s).settlePracticeRound(true);
        assertTrue(msg.contains("数据隔离"));
        assertEquals(guardBefore, s.isolatedGuardTrace()); // 胜率/段位/任务/货币/道具完全隔离
        // 允许练习内部换手计数变化，但隔离基准严格不变
        assertTrue(s.stateTrace().contains("wins=12,rank=1500,task=7"));
        assertNotEquals(traceBefore, s.stateTrace());
    }

    @Test void guideFiveQualitiesFilter() {
        M5PlayModesOps op = modes(new M5ShopState(20L, 20000));
        for (String q : M5PlayModesOps.QUALITIES) {
            var list = op.filterGuides(q, null, null, null, false, false);
            assertFalse(list.isEmpty(), q + " 品质应至少有 1 条样本");
            assertTrue(list.stream().allMatch(g -> g.quality().equals(q)));
        }
    }

    @Test void guideGenderCountryTagBiographyFilters() {
        M5PlayModesOps op = modes(new M5ShopState(21L, 20000));
        var shen = op.filterGuides(null, null, "神", null, false, false);
        assertTrue(shen.size() >= 2 && shen.stream().allMatch(g -> g.country().equals("神")));
        var femaleShen = op.filterGuides(null, "女", "神", null, false, false);
        assertTrue(femaleShen.stream().allMatch(g -> g.gender().equals("女")));
        var liZhuan = op.filterGuides(null, null, null, null, false, true);
        assertTrue(liZhuan.stream().allMatch(g -> g.hasBiography()));
        var tagOut = op.filterGuides(null, null, null, "输出", false, false);
        assertTrue(tagOut.stream().allMatch(g -> g.tag().equals("输出")));
    }

    @Test void guideWeiStrategyAvailability() {
        M5PlayModesOps op = modes(new M5ShopState(22L, 20000));
        var withGuide = op.filterGuides(null, null, null, null, true, false);
        assertFalse(withGuide.isEmpty());
        assertTrue(withGuide.stream().allMatch(M5PlayModesOps.GuideEntry::hasGuide));
    }

    @Test void jieFormTogglePerGeneral() {
        M5ShopState s = new M5ShopState(23L, 20000);
        assertTrue(modes(s).toggleJieForm("g_liubei"));
        assertTrue(modes(s).isJieForm("g_liubei"));
        assertTrue(modes(s).toggleJieForm("g_liubei"));
        assertFalse(modes(s).isJieForm("g_liubei"));
        assertFalse(modes(s).toggleJieForm("g_shenlv")); // 无界限形态拒绝
    }

    @Test void guildResetAndShopOwnedBadge() {
        M5ShopState s = new M5ShopState(24L, 20000);
        assertTrue(modes(s).resetGuildUi());
        assertTrue(s.guildResetDone);
        assertEquals("", modes(s).guildShopBadge("gp_1"));
        assertTrue(modes(s).buyGuildShopItem("gp_1"));
        assertEquals("已拥有", modes(s).guildShopBadge("gp_1"));
        assertFalse(modes(s).buyGuildShopItem("gp_1")); // 已拥有不重复购买
    }

    @Test void bagGoldTicketJumpToExchange() {
        M5ShopState s = new M5ShopState(25L, 20000);
        assertEquals("yuXiExchange", modes(s).bagGoldTicketTarget());
        s.goldTickets = 0;
        assertEquals("", modes(s).bagGoldTicketTarget());
    }

    @Test void m5ShopStateSaveLoadTraceAndSeedDeterminism() {
        M5ShopState a = new M5ShopState(20261229L, 20000), b = new M5ShopState(20261229L, 20000);
        for (M5ShopState s : List.of(a, b)) {
            shop(s).mockRecharge(1); shop(s).buyShopItem("mall_gift_a");
            shop(s).payInstallment("bx"); shop(s).bailOutInstallment("bx");
            shop(s).addBpExp(350); shop(s).claimBpReward(3); shop(s).buyMonthCard();
            shop(s).claimMonthCardDaily(); modes(s).pveFinish(true);
            modes(s).startPracticeRound(); modes(s).swapFirstRoundHand();
            modes(s).toggleJieForm("g_guanyu"); modes(s).buyGuildShopItem("g1");
        }
        assertEquals(a.stateTrace(), b.stateTrace());
        Path f = tmp.resolve("m5shop.properties");
        M5ShopStateStore.save(f, a);
        assertEquals(a.stateTrace(), M5ShopStateStore.load(f, 9L, 1).stateTrace());
    }
}
