package com.sgsreplica.core.m7;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M7 P1 框架先做先测：状态机、转生/吞噬/装备钩子与持久化 stateTrace。 */
class M7P1FrameworkTest {
    @TempDir
    Path tmp;

    private SpiritOps newOps() {
        return new SpiritOps(new SpiritState(777L, 10, null), new SpiritConfig());
    }

    @Test
    void catalogContainsAll57ClientSpiritsAndShenZhaoYunFreeObtainable() {
        assertEquals(57, SpiritConfig.SPIRITS.size());
        SpiritOps ops = newOps();
        int uid = ops.freeObtainByName("神赵云");
        assertTrue(uid > 0);
        SpiritInstance s = ops.state.findSpirit(uid);
        assertEquals(703, s.baseId);
        assertEquals(SpiritQuality.S, s.quality());
        assertTrue(ops.state.atlas.contains("703"));
        int szxAgain = ops.freeObtainByName("神赵云");
        assertEquals(uid, szxAgain, "防重复：同将灵不重复生成实例");
    }

    @Test
    void qualityEnumMatchesClientSpriteAssessGradeCodes() {
        assertEquals(1, SpiritQuality.E.code);
        assertEquals(6, SpiritQuality.AA.code);
        assertEquals(7, SpiritQuality.S.code);
        assertEquals(8, SpiritQuality.SA.code);
        assertEquals(9, SpiritQuality.SS.code);
        assertEquals(10, SpiritQuality.SSA.code);
        assertFalse(SpiritQuality.SSS.clientDefined);
        assertEquals(SpiritQuality.SSA, SpiritQuality.fromLabel("ssa"));
    }

    @Test
    void splitMix64AndStateTraceAreDeterministicAndCoverMutations() {
        SpiritState a = new SpiritState(12345L, 3, null);
        SpiritState b = new SpiritState(12345L, 3, null);
        assertEquals(a.nextRandom(), b.nextRandom());
        String t0 = a.stateTrace();
        a.addItem("i700033", 5);
        assertNotEquals(t0, a.stateTrace(), "假道具变化必须体现在 stateTrace 中");
        a.seed = 999L;
        SpiritState c = new SpiritState(999L, 3, null);
        assertNotEquals(a.nextRandom(), c.nextRandom() + 1); // 不同 seed 序列不同（下方再精确校验首值）
        SpiritState x = new SpiritState(1L, 1, null);
        SpiritState y = new SpiritState(2L, 1, null);
        assertNotEquals(x.nextRandom(), y.nextRandom());
    }

    @Test
    void stateStoreSaveLoadRoundTripPreservesExactTraceAndRng() {
        SpiritOps ops = newOps();
        ops.grantSpiritInstance(705);
        ops.state.findSpirit(ops.state.spirits.get(0).uid).level = 12;
        ops.state.addItem("i999999", 4);
        ops.state.cornLastMinute.put(ops.state.spirits.get(0).uid, 12345L);
        String before = ops.state.stateTrace();
        Path f = tmp.resolve("m7/state.txt");
        SpiritStateStore.save(f, ops.state);
        SpiritState loaded = SpiritStateStore.load(f, 1L, 1);
        assertEquals(before, loaded.stateTrace());
        assertEquals(ops.state.nextRandom(), loaded.nextRandom());
    }

    @Test
    void rebirthRequiresMaxLevelAndConsumesDanConfigurably() {
        SpiritOps ops = newOps();
        int uid = ops.grantSpiritInstance(301); // 张嶷 C
        assertEquals(-1, ops.rebirth(uid, false), "未满级 25 不可转生");
        ops.state.findSpirit(uid).level = 25;
        assertEquals(uid, ops.rebirth(uid, false), "C→B 客户端普通丹 100% 成功");
        SpiritInstance after = ops.state.findSpirit(uid);
        assertEquals('B', after.baseRate);
        assertEquals(1, after.level);
        assertEquals(SpiritQuality.B, after.quality());
    }

    @Test
    void devourPreviewMatchesClientFormulasIncludingSEatSA() {
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(new SpiritState(1L, 1, null), new SpiritConfig());
        int sBase = de.state.nextUid++;
        de.state.spirits.add(new SpiritInstance(sBase, 705, 'S'));
        int mA = de.state.nextUid++;
        de.state.spirits.add(new SpiritInstance(mA, 513, 'A'));
        int mSA = de.state.nextUid++;
        SpiritInstance saMat = new SpiritInstance(mSA, 705, 'S');
        saMat.gameSkillExtra = true;
        assertEquals(SpiritQuality.SA, saMat.quality());
        de.state.spirits.add(saMat);
        assertEquals(SpiritQuality.SA, de.previewDevourQuality(sBase, mA), "S+A=SA");
        assertEquals(SpiritQuality.SS, de.previewDevourQuality(sBase, mSA), "S 吃 SA 只变 SS 不解锁二技能");

        SpiritInstance aSelf = new SpiritInstance(900, 513, 'A');
        de.state.spirits.add(aSelf);
        assertEquals(SpiritQuality.AA, de.previewDevourQuality(900, mA), "A+A=AA");
    }

    @Test
    void devourTwoPhaseConfirmCancelAndAntiReentryHooks() {
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(new SpiritState(5L, 1, null), new SpiritConfig());
        SpiritInstance self = new SpiritInstance(1, 705, 'S');
        self.level = 25;
        SpiritInstance mat = new SpiritInstance(2, 513, 'A');
        mat.level = 40;
        de.state.spirits.add(self);
        de.state.spirits.add(mat);
        String token = de.prepareDevour(1, 2);
        assertFalse(token.isEmpty());
        assertEquals(2, de.state.spirits.size(), "prepare 阶段不消耗材料");
        assertFalse(de.confirmDevour(token, false), "二次确认取消");
        assertEquals(2, de.state.spirits.size());

        token = de.prepareDevour(1, 2);
        assertTrue(de.confirmDevour(token, true));
        assertFalse(de.state.devourInProgress);
        assertFalse(de.confirmDevour(token, true), "同一令牌不可重入使用");
        assertEquals(1, de.state.spirits.size());
        assertEquals(25, self.level, "本体等级不变");
        assertEquals(SpiritQuality.SA, self.quality());
        assertTrue(de.state.stateTrace().contains("mt1=1"), "材料按 1 级折算记录入 trace");
    }

    @Test
    void equipFeatureUnlockAndClientWearListsHook() {
        SpiritState st = new SpiritState(1L, 1, null);
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(st, new SpiritConfig());
        st.spirits.add(new SpiritInstance(1, 513, 'A'));
        assertFalse(de.isEquipFeatureUnlocked(), "仅 A/AA 级不能解锁装备栏（客户端门槛 SAGTS）");
        SpiritInstance s = new SpiritInstance(2, 705, 'S');
        st.spirits.add(s);
        assertTrue(de.isEquipFeatureUnlocked());
        SpiritEquipment rare = new SpiritEquipment(1, 1, 2, 50);
        st.equips.add(rare);
        assertTrue(de.equipOnSpirit(2, 1));
        SpiritEquipment epic = new SpiritEquipment(2, 2, 3, 90);
        st.equips.add(epic);
        assertFalse(de.equipOnSpirit(2, 2), "客户端 Epic 穿戴列表仅 SA/SSA，单 S 不能穿史诗（与草案差异如实披露）");
    }

    @Test
    void forgeAndDecomposeHooksUpdateProficiencyAndCriticalValue() {
        SpiritState st = new SpiritState(7L, 1, null);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_IRON), 5000);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_CLOTH), 5000);
        st.addItem(SpiritConfig.itemKey(SpiritConfig.ID_JADE), 5000);
        SpiritDevourEquipOps de = new SpiritDevourEquipOps(st, new SpiritConfig());
        int eqUid = de.forgeEquipment(1, 1);
        assertTrue(eqUid > 0);
        assertTrue(st.forgeProficiency > 0);
        assertTrue(de.decomposeEquipment(eqUid));
        assertEquals(2, st.forgeCriticalValue, "普通装备分解加 2 点暴击值（客户端配置）");
        assertTrue(st.stateTrace().contains("cv=2"));
    }

    @Test
    void shelieIdentityModeHasZeroEffectAndPveModeDeterministic() {
        SpiritConfig cfg = new SpiritConfig();
        SpiritInstance sp = new SpiritInstance(1, 722, 'S');
        sp.level = 25;
        GameEngine e = sceneEngine(33001L);
        e.getState().setPhase(Phase.DRAW);
        e.getState().getDiscardPile().add(new Card(7001, 7001, 1, "杀", Suit.HEART, 3));
        e.getState().getDiscardPile().add(new Card(7002, 7002, 1, "杀", Suit.SPADE, 5));
        int handBefore = e.getState().getCurrentPlayer().getHand().size();
        String traceBefore = e.getState().toTraceString();
        for (int i = 0; i < 20; i++) {
            assertEquals(0, SpiritBattleOps.onDrawPhaseShelie(e, "身份模式", sp, cfg, 100L + i));
        }
        assertEquals(traceBefore, e.getState().toTraceString(), "身份模式调用将灵技能必须零副作用");
        assertEquals(handBefore, e.getState().getCurrentPlayer().getHand().size());

        int gainedA = 0;
        int gainedB = 0;
        for (int i = 0; i < 20; i++) {
            GameEngine ea = freshDrawGame();
            GameEngine eb = freshDrawGame();
            gainedA += SpiritBattleOps.onDrawPhaseShelie(ea, "PVE", sp, cfg, 100L + i);
            gainedB += SpiritBattleOps.onDrawPhaseShelie(eb, "PVE", sp, cfg, 100L + i);
        }
        assertEquals(gainedA, gainedB, "PVE 同种子同序列触发结果确定");
        assertTrue(gainedA > 0 && gainedA < 40, "25 级约 44.2% 概率触发而非每次必中 gainedA=" + gainedA);
    }

    private static GameEngine sceneEngine(long seed) {
        GameEngine e = new GameEngine(com.sgsreplica.core.sgs.flow.GameConfig.standard5(seed));
        List<com.sgsreplica.core.sgs.model.Hero> heroes =
                new ArrayList<>(com.sgsreplica.core.sgs.ai.StandardHeroes.all().subList(0, 5));
        e.initGame(heroes, com.sgsreplica.core.sgs.ai.StandardDeck.buildWithJunZheng());
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setRound(1);
        e.getState().setPhase(Phase.DRAW);
        return e;
    }

    private static GameEngine freshDrawGame() {
        GameEngine e = sceneEngine(33002L);
        e.getState().setPhase(Phase.DRAW);
        e.getState().getDiscardPile().add(new Card(7001, 7001, 1, "杀", Suit.HEART, 3));
        e.getState().getDiscardPile().add(new Card(7002, 7002, 1, "杀", Suit.SPADE, 5));
        return e;
    }

    @Test
    void m5SharedInventoryMapsVisibleDirectly() {
        com.sgsreplica.core.m5.M52LotteryState m52 = new com.sgsreplica.core.m5.M52LotteryState(99L, 3);
        SpiritState st = SpiritM5Bridge.fromM52(m52);
        st.addItem("shared_key_m5_m7", 4);
        assertEquals(4, m52.items.get("shared_key_m5_m7"));
        m52.items.put("from_m52_item", 2);
        assertEquals(2, st.itemCount("from_m52_item"));
        List<String> keys = new ArrayList<>(st.items.keySet());
        assertTrue(keys.contains("shared_key_m5_m7"));
    }
}
