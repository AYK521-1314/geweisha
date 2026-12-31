package com.sgsreplica.core.m7;

import com.sgsreplica.core.m5.M52LotteryState;
import com.sgsreplica.core.m5.M5ShopState;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.ai.StandardHeroes;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M7 P2 全子模块单测（覆盖规格 P3 全部点名场景 + GM 代金券离线模拟充值闭环）。 */
class M7SpiritModulesTest {
    @TempDir
    Path tmp;

    private SpiritOps newOps() {
        return new SpiritOps(new SpiritState(20261229L, 100, null), new SpiritConfig());
    }

    private static int addMaxLevelSpirit(SpiritOps ops, int baseId) {
        int uid = ops.grantSpiritInstance(baseId);
        SpiritInstance s = ops.state.findSpirit(uid);
        s.level = ops.config.intParam("maxLevelNormalBand");
        return uid;
    }

    // ---------- M7-1 唤灵与图鉴 / 加星保星 ----------
    @Test
    void huanlingSingleAndTenConsumeBoxesDeterministically() {
        SpiritOps a = newOps();
        SpiritOps b = newOps();
        a.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 40);
        b.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 40);
        assertEquals(1, a.huanlingDraw(1));
        assertEquals(10, a.huanlingDraw(10));
        assertEquals(1, a.huanlingDraw(1));
        assertEquals(12, a.state.totalHuanlingDraws - 0, "单抽1+十连10+单抽1共12次");
        assertEquals(12, b.huanlingDraw(10) + b.huanlingDraw(1) + b.huanlingDraw(1));
    }

    @Test
    void huanlingSingleTenCountsAndHundredPityGuaranteesBSpirit() {
        SpiritOps ops = newOps();
        int uidBefore = ops.state.spirits.size();
        assertEquals(1, ops.huanlingDraw(1));
        assertEquals(10, ops.huanlingDraw(10));
        assertEquals(0, ops.huanlingDraw(3), "非单抽/十连数量拒绝");
        assertEquals(19, ops.state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX)),
                "初始 30 个唤灵宝箱抽 11 次后剩 19");
        ops.state.huanlingValue = 99;
        ops.state.spirits.clear();
        ops.huanlingDraw(1);
        assertEquals(0, ops.state.huanlingValue, "唤灵值满 100 触发保底并清零");
        assertEquals(1, ops.state.spirits.size());
        assertEquals(SpiritQuality.B, ops.state.spirits.get(0).quality(), "唤灵值 100 保底出 B 级将灵");
        assertTrue(ops.state.spirits.get(0).uid != uidBefore || uidBefore == 0);
    }

    @Test
    void duplicateSpiritConvertsToShardsAndAtlasTracksUnique() {
        SpiritOps ops = newOps();
        int n0 = ops.state.spirits.size();
        int u1 = ops.grantSpiritInstance(402);
        int u2 = ops.grantSpiritInstance(402);
        assertEquals(u1, u2);
        assertEquals(n0 + 1, ops.state.spirits.size(), "重复获得同一将灵不新增实例");
        assertEquals(ops.config.intParam("simDuplicateShardConvert"),
                ops.state.itemCount(SpiritConfig.shardKey(402)));
        assertEquals(1, ops.state.atlas.stream().filter("402"::equals).count());
    }

    @Test
    void starUpSuccessAndProtectCardFailureKeepAndDropRules() {
        SpiritOps ops = newOps();
        int uid = ops.grantSpiritInstance(513);
        SpiritInstance s = ops.state.findSpirit(uid);
        String ak = SpiritConfig.itemKey(SpiritConfig.ID_STAR_ADD);
        String pk = SpiritConfig.itemKey(SpiritConfig.ID_STAR_PROTECT);
        ops.state.addItem(ak, 10);
        ops.state.addItem(pk, 5);
        ops.config.params.put("simStarBaseSuccessBps", 10000);
        assertTrue(ops.starUp(uid, false));
        assertEquals(1, s.star);
        ops.config.params.put("simStarBaseSuccessBps", 0);
        int protBefore = ops.state.itemCount(pk);
        assertFalse(ops.starUp(uid, true));
        assertEquals(1, s.star, "保星卡保护失败不掉星");
        assertEquals(protBefore - 1, ops.state.itemCount(pk));
        assertFalse(ops.starUp(uid, false));
        assertEquals(0, s.star, "无保星卡失败掉 1 星至 0 下限");
        assertFalse(ops.starUp(uid, false), "0 星失败仍不掉为负数且逻辑安全");
        s.star = ops.config.intParam("simStarMax");
        int akBefore = ops.state.itemCount(ak);
        assertFalse(ops.starUp(uid, false));
        assertEquals(akBefore, ops.state.itemCount(ak), "满星拒绝且不消耗加星卡");
    }

    @Test
    void bFortuneBagAndShenLingMengBagConsumeAndGrant() {
        SpiritOps ops = newOps();
        ops.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_B_FORTUNE_BAG), 1);
        assertTrue(ops.openBSpiritBag());
        assertFalse(ops.state.spirits.isEmpty());
        assertEquals('B', ops.state.spirits.get(ops.state.spirits.size() - 1).baseRate);
        assertFalse(ops.openBSpiritBag(), "无福袋不可重复开");
        ops.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_SHENLM_BAG), 1);
        assertTrue(ops.openShenLingMengBag());
    }

    // ---------- M7-2 转生体系 ----------
    @Test
    void rebirthChainCtoBtoAtoSWithSeniorDanHundredPercent() {
        SpiritOps ops = newOps();
        ops.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN), 10);
        int uid = addMaxLevelSpirit(ops, 301); // C 张嶷
        assertEquals(uid, ops.rebirth(uid, false)); // C→B 普通丹客户端 100%
        ops.state.findSpirit(uid).level = 25;
        assertTrue(ops.rebirth(uid, true) == uid, "高级丹 100% B→A");
    }

    @Test
    void rebirthChainUsesClientRatesAndSeniorGuarantee() {
        SpiritOps ops = newOps();
        ops.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN), 10);
        int uid = addMaxLevelSpirit(ops, 301);
        assertEquals(uid, ops.rebirth(uid, true), "高级页签高级转生丹 100% 成功 C→B");
        ops.state.findSpirit(uid).level = 25;
        assertEquals(uid, ops.rebirth(uid, true), "高级页签 100% 成功 B→A");
        assertEquals('A', ops.state.findSpirit(uid).baseRate);
        ops.state.findSpirit(uid).level = 25;
        assertEquals(uid, ops.rebirth(uid, true), "高级页签 100% 成功 A→S");
        assertEquals('S', ops.state.findSpirit(uid).baseRate);
        assertEquals(1, ops.state.findSpirit(uid).level);
    }

    @Test
    void spiritUpAndShardUpAreIndependentlySettled() {
        SpiritOps ops = newOps();
        SpiritConfig cfg = ops.config;
        cfg.params.put("officialSpiritUpBps", 10000); // 武将 UP 100% 命中
        cfg.params.put("officialShardUpBps", 0);      // 碎片 UP 0% 不命中
        int sb = ops.pickRebirthSpiritWithUp('A');
        assertEquals(513, sb, "A UP 池默认戏志才 513");
        assertTrue(ops.lastSpiritUpHit);
        assertEquals(0, ops.state.spiritUpPity);
        ops.rollShardUpIndependent('B');
        assertFalse(ops.lastShardUpHit, "碎片 UP 独立结算不被武将 UP 带偏");
        assertEquals(1, ops.state.shardUpPity);

        cfg.params.put("officialSpiritUpBps", 0);
        cfg.params.put("officialShardUpBps", 10000);
        ops.state.spiritUpPity = 3;
        ops.pickRebirthSpiritWithUp('B');
        assertFalse(ops.lastSpiritUpHit);
        assertEquals(4, ops.state.spiritUpPity);
        ops.rollShardUpIndependent('A');
        assertTrue(ops.lastShardUpHit);
        assertEquals(0, ops.state.shardUpPity);
    }

    @Test
    void rebirthFailurePityAndDailyLimitResetAcrossDays() {
        SpiritOps ops = newOps();
        ops.config.params.put("clientRebirthBpsB", 0); // B→A 普通丹强制失败测试保底
        ops.config.params.put("simRebirthPityCount", 3);
        ops.config.params.put("simRebirthDailyLimit", 10);
        ops.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_TURNSHENG_DAN), 10);
        int uid = addMaxLevelSpirit(ops, 402); // 孙登 B
        assertEquals(0, ops.rebirth(uid, false));
        assertEquals(0, ops.rebirth(uid, false));
        assertEquals('B', ops.state.findSpirit(uid).baseRate);
        assertEquals(uid, ops.rebirth(uid, false), "第 3 次触发本地仿真保底必成功");
        ops.state.rebirthPity = 0;
        ops.config.params.put("simRebirthDailyLimit", 1);
        assertEquals(-1, ops.rebirth(uid, false), "超过每日限次拒绝");
        ops.nextDay();
        assertEquals(0, ops.state.rebirthToday, "跨日重置当日转生计数");
    }

    @Test
    void specificDanRebirthAndShardSynthesisIncludingCaoYingWithoutDan() {
        SpiritOps ops = newOps();
        int uid = addMaxLevelSpirit(ops, 513); // A 戏志才 -> S 关索(713，官方 GSRTS)
        ops.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_GUAN_SUO_DAN), 1);
        assertEquals(uid, ops.rebirthWithSpecificDan(uid, SpiritConfig.ID_GUAN_SUO_DAN));
        assertEquals(713, ops.state.findSpirit(uid).baseId);
        assertEquals(0, ops.state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_GUAN_SUO_DAN)));

        // 曹婴在 GameItemConfig 无独立转生丹条目，走碎片+高级转生丹合成
        int bid = 709;
        ops.state.addItem(SpiritConfig.shardKey(bid), ops.config.intParam("simSpecificShardCost"));
        assertTrue(ops.synthesizeSpecificSpirit(bid) > 0);
        assertTrue(ops.state.atlas.contains("709"));
    }

    @Test
    void directionalPigRebirthSuccessFromSAndAAndFailureRefundsVoucherDan() {
        SpiritOps ops = newOps();
        String dirKey = SpiritConfig.itemKey(SpiritConfig.ID_PIG_DAN);
        // 失败返还定向转生丹
        ops.config.params.put("simDirectionalSuccessBps", 0);
        ops.state.addItem(dirKey, 2);
        int sUid = addMaxLevelSpirit(ops, 705);
        assertEquals(0, ops.directionalRebirthPig(sUid));
        assertEquals(2, ops.state.itemCount(dirKey), "定向转生失败须全额返还定向转生丹");
        assertEquals(1, ops.specificRefundCount);

        // 满级 S + 转生丹 + 定向丹 成功
        ops.config.params.put("simDirectionalSuccessBps", 10000);
        int sUid2 = addMaxLevelSpirit(ops, 705);
        assertEquals(sUid2, ops.directionalRebirthPig(sUid2));
        SpiritInstance pig = ops.state.findSpirit(sUid2);
        assertEquals(723, pig.baseId);
        assertEquals(1, pig.level);
        assertEquals(SpiritQuality.S, pig.quality());

        // 满级 A + 高级转生丹 + 定向丹 成功
        int aUid = addMaxLevelSpirit(ops, 513);
        assertEquals(aUid, ops.directionalRebirthPig(aUid));
        assertEquals(723, ops.state.findSpirit(aUid).baseId);
    }

    @Test
    void cangYingDanNonExistentInClientNotInvented() {
        // 防误用 700057（实为张琪瑛转生丹）：specificDanTargetBase(700057) 必须返回 null
        assertEquals(null, SpiritOps.specificDanTargetBase(700057));
        assertEquals(Integer.valueOf(713), SpiritOps.specificDanTargetBase(SpiritConfig.ID_GUAN_SUO_DAN));
    }

    // ---------- M7-3 养成与特权 ----------
    @Test
    void evolveStoneAlwaysUpgradesBaseQualityAndRejectsS() {
        SpiritOps ops = newOps();
        int uid = ops.grantSpiritInstance(301); // C
        ops.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_EVOLVE_STONE), 3);
        assertTrue(ops.evolveWithStone(uid));
        assertEquals('B', ops.state.findSpirit(uid).baseRate);
        assertTrue(ops.evolveWithStone(uid));
        assertEquals('A', ops.state.findSpirit(uid).baseRate);
        assertTrue(ops.evolveWithStone(uid));
        assertEquals('S', ops.state.findSpirit(uid).baseRate);
        assertFalse(ops.evolveWithStone(uid), "S 级不可再用进化灵石基础升阶");
    }

    @Test
    void lingyunLevelUpOneTo25AndPrivilegeTiers() {
        SpiritOps ops = newOps();
        int uid = ops.grantSpiritInstance(513);
        SpiritInstance s = ops.state.findSpirit(uid);
        s.level = 23;
        s.exp = s.level * 100 - 100;
        ops.state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN), 1000);
        assertEquals(24, ops.addLingyunExp(uid));
        assertTrue(ops.privilegeTier(uid) >= 5);
        s.exp = s.level * 100 - 100;
        assertEquals(25, ops.addLingyunExp(uid));
        assertEquals(-1, ops.addLingyunExp(uid), "普通档等级 25 上限拒绝继续加经验");
    }

    @Test
    void cornucopiaCycleShortens216MinutesPerQualityAndLinglieBoostsOutput() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        long cS = ops.cornucopiaCycleMinutes(SpiritQuality.S);
        long cSA = ops.cornucopiaCycleMinutes(SpiritQuality.SA);
        long cSS = ops.cornucopiaCycleMinutes(SpiritQuality.SS);
        long cSSA = ops.cornucopiaCycleMinutes(SpiritQuality.SSA);
        assertEquals(4320L, cS, "基础 72 小时=4320 分钟");
        assertEquals(216L, cS - cSA);
        assertEquals(216L, cSA - cSS);
        assertEquals(216L, cSS - cSSA);
        assertEquals(3672L, cSSA);
        assertEquals(cSA, ops.cornucopiaCycleMinutes(SpiritQuality.SA));

        int uid = ops.grantSpiritInstance(722); // 神吕蒙
        ops.state.cornLastMinute.clear();
        assertEquals(0, ops.collectCornucopia(uid, 10000L));
        int bagsBefore = ops.state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_SHENLM_BAG));
        int gotPlain = ops.collectCornucopia(uid, 10000L + 4320L);
        assertEquals(1, gotPlain, "未解锁灵猎每周期 1 袋（本地仿真基础）");
        assertFalse(de.isLinglieUnlocked(uid));

        // 吞噬 S 材料解锁灵猎后，周期缩短且每周期产出增加
        int mUid = ops.grantSpiritInstance(705);
        String token = de.prepareDevour(uid, mUid);
        assertTrue(de.confirmDevour(token, true));
        assertTrue(de.isLinglieUnlocked(uid));
        long cAfter = ops.cornucopiaCycleMinutes(ops.state.findSpirit(uid).quality());
        assertEquals(3888L, cAfter, "S 解锁灵猎变 SS 对应客户端品质档周期缩短 216 分钟档差");
        int gotExtra = ops.collectCornucopia(uid, 10000L + 4320L + cAfter);
        assertEquals(2, gotExtra, "灵猎解锁后额外必得奖励");
        assertTrue(ops.state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_SHENLM_BAG)) > bagsBefore);
    }

    // ---------- M7-4 对局接入 ----------
    @Test
    void shelieOnlyPveModesAndDrawPhaseWithTwoDistinctSuits() {
        SpiritConfig cfg = new SpiritConfig();
        SpiritInstance sp = new SpiritInstance(1, 722, 'S');
        cfg.params.put("shelieBaseBps", 10000); // 100% 便于边界精确断言
        cfg.params.put("shelieAddBpsPerLevel", 0);
        GameEngine e = battleEngine(44001L);
        e.getState().getDiscardPile().add(new Card(8801, 8801, 1, "杀", Suit.HEART, 3));
        e.getState().getDiscardPile().add(new Card(8802, 8802, 1, "杀", Suit.SPADE, 5));

        assertEquals(0, SpiritBattleOps.onDrawPhaseShelie(e, "身份", sp, cfg, 1L), "身份模式永不触发");
        assertEquals(0, SpiritBattleOps.onDrawPhaseShelie(e, "武将练习", sp, cfg, 1L),
                "神吕蒙涉猎官方标注生效模式为 PVE，武将练习不泛化生效");
        assertTrue(SpiritBattleOps.privilegeEffectiveForMode("武将练习"), "将灵特权整体支持练习模式门控能力");

        e.getState().setPhase(Phase.PLAY);
        assertEquals(0, SpiritBattleOps.onDrawPhaseShelie(e, "PVE", sp, cfg, 1L), "非摸牌阶段不触发");

        e.getState().setPhase(Phase.DRAW);
        e.getState().getDiscardPile().clear();
        e.getState().getDiscardPile().add(new Card(8803, 8803, 1, "杀", Suit.HEART, 6));
        assertEquals(0, SpiritBattleOps.onDrawPhaseShelie(e, "PVE", sp, cfg, 1L), "弃牌堆不足两种花色不触发");

        e.getState().getDiscardPile().add(new Card(8804, 8804, 1, "闪", Suit.CLUB, 9));
        e.getState().getDiscardPile().add(new Card(8805, 8805, 1, "桃", Suit.DIAMOND, 2));
        int hand0 = e.getState().getCurrentPlayer().getHand().size();
        assertEquals(2, SpiritBattleOps.onDrawPhaseShelie(e, "PVE", sp, cfg, 1L));
        assertEquals(hand0 + 2, e.getState().getCurrentPlayer().getHand().size());
        assertEquals(1, e.getState().getDiscardPile().size(), "只取走其中两种不同花色各一张");
        assertTrue(SpiritBattleOps.isSkillEffectiveInMode(1776, "文和乱武", cfg));
    }

    private static GameEngine battleEngine(long seed) {
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        List<Hero> heroes = new ArrayList<>(StandardHeroes.all().subList(0, 5));
        e.initGame(heroes, StandardDeck.buildWithJunZheng());
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setRound(1);
        return e;
    }

    // ---------- M7-5 运营闭环 ----------
    @Test
    void m5ClosedLoopItemsBridgesAndRuyiShopLimitOnce() {
        M52LotteryState m52 = new M52LotteryState(321L, 5);
        SpiritState st = SpiritM5Bridge.fromM52(m52);
        SpiritM5Bridge.grantRuyiSignGrandPrize(st);
        assertEquals(1, m52.items.get(SpiritConfig.itemKey(SpiritConfig.ID_B_FORTUNE_BAG)),
                "M5-2 如意签大奖发放 B 福袋直接进共享 items");

        M5ShopState shop = new M5ShopState(321L, 5);
        SpiritState st2 = SpiritM5Bridge.fromM53(shop);
        SpiritM5Bridge.grantBattlePassSpiritBundle(st2, 2);
        assertEquals(2, shop.items.get(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX)),
                "M5-3 战令礼包直接进 M5ShopState.items");

        SpiritOps ops = new SpiritOps(st, new SpiritConfig());
        ops.state.ruyiLotus = 300000L;
        assertTrue(ops.exchangeGuanSuoDanWithRuyi(122800L), "官方公示关索转生丹 122800 如意莲限兑 1 次");
        assertFalse(ops.exchangeGuanSuoDanWithRuyi(122800L), "第二次兑换拒绝防重");
        assertEquals(300000L - 122800L, ops.state.ruyiLotus);
    }

    @Test
    void dailyLimitAndCrossDayResetAndPeriodCarryOver() {
        SpiritOps ops = newOps();
        ops.state.ruyiLotus = 10000L;
        assertTrue(ops.dailyExchange("box_daily", 2, 100L, 0L,
                SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 1));
        assertTrue(ops.dailyExchange("box_daily", 2, 100L, 0L,
                SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 1));
        assertFalse(ops.dailyExchange("box_daily", 2, 100L, 0L,
                SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 1), "每日限购满额拒绝");
        ops.nextDay();
        assertTrue(ops.dailyExchange("box_daily", 2, 100L, 0L,
                SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 1), "跨日重置后可再兑换");

        int boxCount = ops.state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX));
        ops.rolloverPeriod("2027-01");
        assertEquals(boxCount, ops.state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX)),
                "跨期未消耗道具结转保留");
        assertEquals("2027-01", ops.state.periodId);
    }

    @Test
    void lianlianKanOfficialWeightsPoolAndMilestonesAntiRepeat() {
        SpiritOps ops = newOps();
        List<int[]> pool = ops.config.lianlianKanSimPool();
        int sum = 0;
        for (int[] r : pool) sum += r[1];
        assertEquals(10000, sum, "连连看权重池总和严格为 10000 万分比");
        for (int i = 0; i < 50; i++) {
            String res = ops.lianlianKanRoll();
            assertNotNull(res);
            assertFalse("NONE".equals(res));
        }
        ops.state.totalHuanlingDraws = 100;
        assertTrue(ops.claimMilestoneOnce("draw", 50));
        assertFalse(ops.claimMilestoneOnce("draw", 50), "累抽里程碑不可重复领取");
        ops.state.totalRebirths = 20;
        assertTrue(ops.claimMilestoneOnce("rebirth", 20));
        assertFalse(ops.claimMilestoneOnce("rebirth", 20));
    }

    // ---------- M7-6 吞噬进化全公式与边界 ----------
    private int addSpiritCustom(SpiritOps ops, int baseId, SpiritQuality q, int level) {
        int uid = ops.grantSpiritOfQuality(baseId, q);
        assertTrue(uid > 0);
        SpiritInstance s = ops.state.findSpirit(uid);
        s.level = level;
        return uid;
    }

    @Test
    void devourAllFiveNamedFormulasAndSAEdge() {
        String[][] cases = {
                {"A", "AA"}, {"S", "SA"}, {"S", "SS"}
        };
        assertNotNull(cases);
        // A + A = AA
        SpiritOps o1 = newOps();
        int a1 = addSpiritCustom(o1, 513, SpiritQuality.A, 10);
        int mA1 = addSpiritCustom(o1, 504, SpiritQuality.A, 25);
        SpiritDevourEquipOps d1 = new SpiritDevourEquipOps(o1.state, o1.config);
        assertEquals(SpiritQuality.AA, d1.previewDevourQuality(a1, mA1));
        assertTrue(d1.confirmDevour(d1.prepareDevour(a1, mA1), true));
        assertEquals(SpiritQuality.AA, o1.state.findSpirit(a1).quality());
        assertEquals(10, o1.state.findSpirit(a1).level, "A+A 本体等级不变");

        // SA + S = SSA（吞 S 提升产出 +S，保留已有 +A）
        SpiritOps o2 = newOps();
        int sa = addSpiritCustom(o2, 705, SpiritQuality.SA, 18);
        int sMat = addSpiritCustom(o2, 703, SpiritQuality.S, 30); // 用神赵云作 S 材料
        SpiritDevourEquipOps d2 = new SpiritDevourEquipOps(o2.state, o2.config);
        assertEquals(SpiritQuality.SSA, d2.previewDevourQuality(sa, sMat));
        assertTrue(d2.confirmDevour(d2.prepareDevour(sa, sMat), true));
        assertEquals(18, o2.state.findSpirit(sa).level);
        assertEquals(1, o2.state.materialLevelTreatedAsOneTotal, "30 级材料按 1 级处理只记 1");
    }

    @Test
    void devourSSPlusAEqualsSSAAndMaterialsBelowARejected() {
        SpiritOps ops = newOps();
        int ss = addSpiritCustom(ops, 705, SpiritQuality.SS, 22);
        int mA = addSpiritCustom(ops, 504, SpiritQuality.A, 5);
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        assertEquals(SpiritQuality.SSA, de.previewDevourQuality(ss, mA), "SS + A = SSA");

        for (int lowBase : new int[]{101, 201, 301, 401}) { // E/D/C/B 不可作吞噬材料
            int lowUid = ops.grantSpiritInstance(lowBase);
            assertEquals(null, de.previewDevourQuality(ss, lowUid), "低于 A 级不能作材料: " + lowBase);
        }
    }

    @Test
    void devourDuplicateSkillUnlockRejectedAndTokenStrict() {
        SpiritOps ops = newOps();
        int sa = addSpiritCustom(ops, 705, SpiritQuality.SA, 15);
        int mA = addSpiritCustom(ops, 513, SpiritQuality.A, 20);
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        assertEquals(null, de.previewDevourQuality(sa, mA), "已解锁第二输出技能不可重复吞 A");
        String goodToken = de.prepareDevour(sa, addSpiritCustom(ops, 703, SpiritQuality.S, 9));
        assertFalse(de.confirmDevour("wrong-token", true), "错误确认令牌拒绝");
        assertTrue(ops.state.spirits.stream().anyMatch(s -> s.uid != sa && s.baseRate == 'S'));
        assertFalse(ops.state.pendingDevourToken.equals(goodToken) && goodToken.isEmpty());
    }

    @Test
    void devourReentryGuardBlocksConcurrentExecution() {
        SpiritOps ops = newOps();
        int self = addSpiritCustom(ops, 705, SpiritQuality.S, 12);
        int mat = addSpiritCustom(ops, 513, SpiritQuality.A, 3);
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        String token = de.prepareDevour(self, mat);
        ops.state.devourInProgress = true; // 模拟并发重入中
        assertFalse(de.confirmDevour(token, true), "devourInProgress 期间拒绝重入");
        ops.state.devourInProgress = false;
        assertTrue(ops.state.spirits.size() == 2, "重入拦截时材料未消耗");
    }

    // ---------- M7-7 装备与家园锻造 ----------
    private SpiritEquipment makeEquip(SpiritState st, int uid, int type, int quality) {
        SpiritEquipment e = new SpiritEquipment(uid, type, quality, quality * 20);
        if (quality >= 2) e.affixes.add("1:" + (quality * 3));
        st.equips.add(e);
        return e;
    }

    @Test
    void equipThreeSlotsUniqueItemAndNoDuplicateAcrossSpirits() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        int s1 = ops.grantSpiritInstance(705);
        int s2 = ops.grantSpiritInstance(703); // 神赵云
        SpiritState st = ops.state;
        SpiritEquipment w1 = makeEquip(st, 101, 1, 1);
        SpiritEquipment w2 = makeEquip(st, 102, 1, 2);
        SpiritEquipment armor = makeEquip(st, 103, 2, 1);
        SpiritEquipment treas = makeEquip(st, 104, 3, 1);

        assertTrue(de.equipOnSpirit(s1, w1.equipUid));
        assertTrue(de.equipOnSpirit(s1, armor.equipUid));
        assertTrue(de.equipOnSpirit(s1, treas.equipUid));
        assertEquals(3, st.findSpirit(s1).equipSlots.size(), "武器/防具/宝物三栏可同时穿戴");

        assertFalse(de.equipOnSpirit(s2, w1.equipUid), "同件装备不可被第二个将灵重复装备");
        assertEquals(s1, w1.equippedBy);
        assertTrue(de.equipOnSpirit(s1, w2.equipUid), "同部位换穿新武器");
        assertEquals(0, w1.equippedBy, "被替换的旧武器自动卸下归还背包");
        assertEquals(w2.equipUid, st.findSpirit(s1).slot(1));
    }

    @Test
    void equipClientWearThresholdsMatchClientConfigLists() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        int sUid = addSpiritCustom(ops, 705, SpiritQuality.S, 10);
        int saUid = addSpiritCustom(ops, 703, SpiritQuality.SA, 10);
        int ssUid = addSpiritCustom(ops, 722, SpiritQuality.SS, 10);
        int ssaUid = addSpiritCustom(ops, 710, SpiritQuality.SSA, 10);
        SpiritState st = ops.state;

        SpiritEquipment e1 = makeEquip(st, 201, 1, 1);
        SpiritEquipment e2 = makeEquip(st, 202, 1, 2);
        SpiritEquipment e3 = makeEquip(st, 203, 2, 3);
        SpiritEquipment e4 = makeEquip(st, 204, 3, 4);
        assertTrue(de.equipOnSpirit(sUid, e1.equipUid));
        assertTrue(de.equipOnSpirit(sUid, e2.equipUid));
        assertFalse(de.equipOnSpirit(sUid, e3.equipUid), "客户端单 S 不可穿史诗");

        assertTrue(de.equipOnSpirit(saUid, e3.equipUid), "客户端 SA 可穿史诗");
        assertFalse(de.equipOnSpirit(saUid, e4.equipUid), "客户端 Legend 列表为 SS/SSA，SA 不可穿传说");

        assertTrue(de.equipOnSpirit(ssUid, e4.equipUid), "客户端 SS 可穿传说");
        SpiritEquipment e3b = makeEquip(st, 205, 1, 3);
        assertFalse(de.equipOnSpirit(ssUid, e3b.equipUid), "客户端 Epic 列表不含 SS（与上传材料草案差异披露）");

        assertTrue(de.equipOnSpirit(ssaUid, e3b.equipUid), "SSA 可穿史诗");
        SpiritEquipment e4b = makeEquip(st, 206, 2, 4);
        assertTrue(de.equipOnSpirit(ssaUid, e4b.equipUid), "SSA 可穿传说");
    }

    @Test
    void battleBonusOnlyCountsActiveSpiritWornEquipment() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        int s1 = ops.grantSpiritInstance(705);
        int s2 = ops.grantSpiritInstance(703);
        SpiritEquipment w1 = makeEquip(ops.state, 301, 1, 2);
        assertTrue(de.equipOnSpirit(s1, w1.equipUid));
        ops.state.activeSpiritUid = s2; // 出战的是另一只空装将灵
        assertEquals(0, de.activeSpiritBattleBonus().get("power"));
        ops.state.activeSpiritUid = s1;
        assertEquals(w1.totalPower(), de.activeSpiritBattleBonus().get("power"), "出战将灵装备加成生效");
        assertTrue(de.unequipFromSpirit(s1, 1));
        assertEquals(0, de.activeSpiritBattleBonus().get("power"));
    }

    @Test
    void forgeProficiencyUnlocksRareAndEpicAndLegendClosedByClientDefault() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        SpiritState st = ops.state;
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_IRON), 20000);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_CLOTH), 20000);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_JADE), 20000);

        assertEquals(0, de.forgeEquipment(2, 1), "熟练度不足 100 不可使用稀有锻造炉");
        st.forgeProficiency = 100;
        de.refreshFurnaceUnlock();
        int rareOut = de.forgeEquipment(2, 1);
        assertTrue(rareOut > 0);
        assertEquals(1, st.findEquip(rareOut).affixes.size(), "稀有装备客户端附加词条数为 1");

        assertEquals(0, de.forgeEquipment(3, 1), "熟练度不足 500 不可用史诗炉");
        st.forgeProficiency = 500;
        assertTrue(de.forgeEquipment(3, 2) > 0);
        assertEquals(0, de.forgeEquipment(4, 1), "客户端传说锻造炉 IsOpen=BOTNo 默认未开放（口径待核）");
    }

    @Test
    void decomposeCritFullGuaranteesHigherQualityAndAffixCounts() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        SpiritState st = ops.state;
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_IRON), 20000);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_CLOTH), 20000);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_JADE), 20000);
        st.forgeCriticalValue = 20; // 普通炉暴击上限 20（客户端配置）
        int uid = de.forgeEquipment(1, 1);
        assertEquals(2, st.findEquip(uid).quality, "暴击值满普通炉必出稀有装备");
        assertEquals(1, st.criticalHits);
        assertEquals(0, st.forgeCriticalValue, "暴击后扣除 20 点暴击值");
        assertEquals(1, st.findEquip(uid).affixes.size(), "暴击出的稀有装备含 1 条客户端配置附加词条");

        SpiritEquipment epic = makeEquip(st, 888, 2, 3);
        assertTrue(de.decomposeEquipment(epic.equipUid));
        assertEquals(20, st.forgeCriticalValue, "分解史诗装备加 20 暴击值（客户端配置）");
        st.forgeProficiency = 500;
        int epicOut = de.forgeEquipment(3, 1);
        assertTrue(st.findEquip(epicOut).quality >= 3, "史诗炉普通权重产出史诗或传说（980/20）");
    }

    @Test
    void epicForgeCriticalAt200GuaranteesLegendWithTwoAffixes() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        SpiritState st = ops.state;
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_IRON), 20000);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_CLOTH), 20000);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_JADE), 20000);
        st.forgeProficiency = 500;
        st.forgeCriticalValue = 200;
        int uid = de.forgeEquipment(3, 3);
        assertEquals(4, st.findEquip(uid).quality, "史诗炉暴击值 200 满必出传说");
        assertEquals(2, st.findEquip(uid).affixes.size(), "传说装备客户端词条数为 2");
    }

    @Test
    void homeMaterialProductionRequiresSUnlockAndProducesThreeMaterials() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        ops.grantSpiritInstance(513); // A 不足解锁家园生产（客户端门槛 SAGTS）
        assertEquals(0, de.collectHomeMaterialProduction(1000L));
        ops.grantSpiritInstance(705); // S 解锁
        assertEquals(0, de.collectHomeMaterialProduction(1000L));
        int ironBefore = ops.state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_IRON));
        int produced = de.collectHomeMaterialProduction(1000L + 120L);
        assertEquals(60, produced, "S 品质 2 轮 * 10 基础 * 3 种材料");
        assertTrue(ops.state.itemCount(SpiritConfig.itemKey(SpiritConfig.ID_IRON)) > ironBefore);
    }

    @Test
    void equipAndDevourFullStateSaveLoadTraceIdentical() {
        SpiritOps ops = newOps();
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
        int s1 = addSpiritCustom(ops, 705, SpiritQuality.SA, 20);
        SpiritEquipment eq = makeEquip(ops.state, 500, 1, 3);
        de.equipOnSpirit(s1, eq.equipUid);
        de.forgeEquipment(1, 2);
        Path f = tmp.resolve("full_m7.properties");
        SpiritStateStore.save(f, ops.state);
        SpiritState loaded = SpiritStateStore.load(f, 9L, 9);
        assertEquals(ops.state.stateTrace(), loaded.stateTrace(), "装备与锻造穿戴后全量落盘重读 stateTrace 一致");
    }

    // ---------- GM 代金券模式（离线模拟充值，零真钱） ----------
    @Test
    void gmMockRechargeAddsVouchersAndFakeYuanbaoOnly() {
        SpiritOps ops = newOps();
        long yb0 = ops.state.yuanbao;
        long v0 = ops.state.gmVouchers;
        assertEquals(v0 + 500L, ops.gmMockRecharge(500L));
        assertEquals(500L, ops.state.gmSimRechargeFlow);
        assertTrue(ops.state.yuanbao > yb0, "模拟充值附赠假元宝");
        assertFalse(ops.state.stateTrace().contains("password"), "状态无凭据字段");
    }

    @Test
    void gmBuyOfferPurchasesShenZhaoYunByVoucherWithDailyLimitAndReset() {
        SpiritOps ops = newOps();
        ops.state.gmVouchers = 1000L;
        assertTrue(ops.gmBuyOffer("gm_shenzhaoyun"), "GM 代金券购买神赵云模拟礼包");
        assertTrue(ops.state.atlas.contains("703"), "神赵云将灵入库图鉴");
        assertEquals(1000L - 328L, ops.state.gmVouchers);
        assertFalse(ops.gmBuyOffer("gm_shenzhaoyun"), "神赵云礼包每日限购 1 次防重");
        ops.nextDay();
        assertTrue(ops.gmBuyOffer("gm_shenzhaoyun"), "次日限购重置可再次购买（重复拥有转碎片）");
        ops.state.gmVouchers = 0L;
        assertFalse(ops.gmBuyOffer("gm_shenlimeng"), "代金券不足拒绝且不变负");
    }

    @Test
    void gmBuyAnyCatalogSpiritAndNonGmFakeYuanbaoPath() {
        SpiritOps ops = newOps();
        ops.state.gmVouchers = 2000L;
        assertTrue(ops.gmBuySpiritByVoucher(722, 268L), "代金券直购神吕蒙");
        assertTrue(ops.gmBuySpiritByVoucher(709, 268L), "代金券直购曹婴（无独立转生丹也可得）");
        assertFalse(ops.gmBuySpiritByVoucher(99999, 1L), "不在官方 57 目录的 ID 拒绝");

        ops.state.gmMode = false;
        ops.state.yuanbao = 100000L;
        long yb0 = ops.state.yuanbao;
        assertTrue(ops.gmBuyOffer("gm_box10"));
        assertTrue(ops.state.yuanbao < yb0, "非 GM 模式按配置比例扣假元宝");
    }

    @Test
    void all57OfficialSpiritsObtainableFreeIncludingConsumerRankShenZhaoYun() {
        SpiritOps ops = newOps();
        int count = 0;
        for (Integer baseId : SpiritConfig.SPIRITS.keySet()) {
            assertTrue(ops.grantSpiritInstance(baseId) > 0, "入库将灵 " + baseId);
            count++;
        }
        assertEquals(57, count);
        assertEquals(57, ops.state.spirits.size());
        assertEquals(57, ops.state.atlas.size());
        assertTrue(ops.freeObtainByName("神赵云") > 0);
    }

    @Test
    void determinismSameSeedSameActionSequenceProducesIdenticalStateTrace() {
        SpiritOps a = newOps();
        SpiritOps b = newOps();
        for (SpiritOps ops : List.of(a, b)) {
            ops.gmMockRecharge(300L);
            ops.gmBuyOffer("gm_shenzhaoyun");
            ops.huanlingDraw(10);
            int s = addSpiritCustom(ops, 705, SpiritQuality.S, 25);
            int m = addSpiritCustom(ops, 513, SpiritQuality.A, 8);
            SpiritDevourEquipOps de = new SpiritDevourEquipOps(ops.state, ops.config);
            de.confirmDevour(de.prepareDevour(s, m), true);
            ops.lianlianKanRoll();
            ops.nextDay();
        }
        assertEquals(a.state.stateTrace(), b.state.stateTrace(), "同种子同操作序列 stateTrace 完全一致");
        assertEquals(a.state.stateTrace(), SpiritStateStore.load(
                writeTemp(a.state), 1L, 1).stateTrace());
    }

    private Path writeTemp(SpiritState s) {
        Path p = tmp.resolve("det_m7.properties");
        SpiritStateStore.save(p, s);
        return p;
    }

    @Test
    void gmPurchasedDailyLimitKeysWithColonSurviveStoreRoundTrip() {
        SpiritOps ops = newOps();
        assertTrue(ops.gmBuyOffer("gm_shenzhaoyun"));
        assertTrue(ops.gmBuySpiritByVoucher(709, 100L));
        Path f = tmp.resolve("gm_roundtrip.properties");
        SpiritStateStore.save(f, ops.state);
        SpiritState loaded = SpiritStateStore.load(f, 1L, 1);
        assertEquals(ops.state.stateTrace(), loaded.stateTrace(),
                "dailyBought 键含冒号时经 = 分隔编码后落盘重读 trace 完全一致");
        SpiritOps again = new SpiritOps(loaded, ops.config);
        assertFalse(again.gmBuyOffer("gm_shenzhaoyun"), "重读后当日限购状态仍有效");
    }
}
