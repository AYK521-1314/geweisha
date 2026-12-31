package com.sgsreplica.core.m11;

import com.sgsreplica.core.extpack.M11UiTheme;
import com.sgsreplica.core.m12.M12AcquisitionOps;
import com.sgsreplica.core.m12.M12AcquisitionState;
import com.sgsreplica.core.m12.M12OwnershipState;
import com.sgsreplica.core.m13.M13PveOps;
import com.sgsreplica.core.m13.M13PveState;
import com.sgsreplica.core.m13.M13SpiritExpansionOps;
import com.sgsreplica.core.m13.M13SpiritExpansionState;
import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritOps;
import com.sgsreplica.core.m7.SpiritState;
import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.core.m8.VoucherIncomeConfig;
import com.sgsreplica.core.m8.VoucherMailConfig;
import com.sgsreplica.core.m8.VoucherState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

/** M11 皮肤骨骼与 M13 PVE/将灵 P2 全量验收。 */
class M11M13P2AcceptanceTest {
    private static VoucherEconomy wallet(long seed) {
        VoucherState vs = new VoucherState(seed, 1, new TreeMap<>());
        VoucherEconomy w = new VoucherEconomy(vs, new VoucherMailConfig(), new VoucherIncomeConfig());
        w.claimStartupMail();
        return w;
    }

    private static M11SkinOps skin(long seed) {
        return new M11SkinOps(new M11SkinState(seed, 1));
    }

    private static M13SpiritExpansionOps spirit(long seed) {
        SpiritState ss = new SpiritState(seed, 1, new TreeMap<>());
        SpiritOps so = new SpiritOps(ss, new SpiritConfig());
        int baseId = SpiritConfig.SPIRITS.keySet().iterator().next();
        so.grantSpiritInstance(baseId);
        return new M13SpiritExpansionOps(new M13SpiritExpansionState(seed, 1), ss, so);
    }

    @Test
    void skinSixGradesAllOwnableAndSwitchable() {
        M11SkinOps ops = skin(201L);
        for (M11SkinState.SkinGrade g : M11SkinState.SkinGrade.values()) {
            ops.ownSkin("skin_" + g.name(), g);
            assertEquals(g.label(), ops.state.skinGrades.get("skin_" + g.name()));
        }
        assertEquals(6, ops.state.ownedSkins.size());
        assertTrue(ops.switchSkin(25, "skin_LEGEND", "身份"));
        assertEquals("skin_LEGEND", ops.state.selectedSkinByGeneral.get(25));
    }

    @Test
    void originalSkinRestoredByRemovingSelection() {
        M11SkinOps ops = skin(202L);
        ops.ownSkin("40250100", M11SkinState.SkinGrade.LEGEND);
        assertTrue(ops.switchSkin(2, "40250100", "身份"));
        assertTrue(ops.switchSkin(2, M11SkinState.ORIGINAL_SKIN, "身份"));
        assertFalse(ops.state.selectedSkinByGeneral.containsKey(2));
    }

    @Test
    void collaborationSkinFreeUseAndNeverOwned() {
        M11SkinOps ops = skin(203L);
        assertTrue(ops.markFreeUse("60250100", M11SkinState.SkinGrade.LIMIT));
        assertTrue(ops.switchSkin(25, "60250100", "身份"));
        assertTrue(ops.state.freeUseSkins.contains("60250100"));
        assertFalse(ops.state.ownedSkins.contains("60250100"));
    }

    @Test
    void spineAndLayaDualFormatValidation(@TempDir Path dir) throws IOException {
        Path base = dir.resolve("skins/demo");
        Files.createDirectories(base);
        M11SkinOps ops = skin(204L);
        assertFalse(ops.validateSkeletonAssets(dir, "skins/demo", "spine"));
        Files.writeString(dir.resolve("skins/demo.skel"), "binary");
        assertFalse(ops.validateSkeletonAssets(dir, "skins/demo", "spine"));
        Files.writeString(dir.resolve("skins/demo.atlas"), "atlas");
        Files.writeString(dir.resolve("skins/demo.sk"), "sk");
        assertTrue(ops.validateSkeletonAssets(dir, "skins/demo", "spine"));
        assertTrue(ops.validateSkeletonAssets(dir, "skins/demo", "laya"));
        assertEquals(2, ops.equippedAssetsSnapshot().size());
    }

    @Test
    void dynamicCrystalAndSkipAnimButtonState() {
        M11SkinOps ops = skin(205L);
        assertTrue(ops.grantDynamicCrystal(5));
        assertFalse(ops.grantDynamicCrystal(0));
        ops.setSkipDrawAnim(true);
        assertTrue(ops.state.skipDrawAnim);
        assertTrue(ops.state.stateTrace().contains("crystal=5"));
    }

    @Test
    void baselineAndNewVisualThemeSwitchViaM6Pack() {
        M11SkinOps ops = skin(206L);
        assertEquals(M11SkinState.BASELINE_THEME, ops.state.activeThemeId);
        ops.setTheme(false);
        assertEquals(M11UiTheme.THEME_ID, ops.state.activeThemeId);
        ops.setTheme(true);
        assertEquals(M11SkinState.BASELINE_THEME, ops.state.activeThemeId);
    }

    @Test
    void pveTeamAndSoloModesWithBannedGeneral() {
        M13PveState st = new M13PveState(207L, 1);
        M13PveOps ops = new M13PveOps(st, wallet(207L));
        st.bannedGenerals.add(1682);
        assertFalse(ops.enter(M13PveState.MODE_TEAM, List.of(1682), 0, 0));
        assertTrue(ops.enter(M13PveState.MODE_TEAM, List.of(2, 3, 5), 1, 1));
        assertTrue(ops.enter(M13PveState.MODE_SOLO, List.of(2), 0, 0));
        assertFalse(ops.enter("未知模式", List.of(2), 0, 0));
    }

    @Test
    void pveDailyRewardLimitIsTwoAndRejectsThirdClear() {
        M13PveState st = new M13PveState(208L, 1);
        M13PveOps ops = new M13PveOps(st, wallet(208L));
        assertTrue(ops.enter(M13PveState.MODE_TEAM, List.of(2, 3, 5), 0, 0));
        assertFalse(ops.clearStage("普通", 1000L).equals("NO_REWARD_LEFT"));
        assertFalse(ops.clearStage("普通", 2000L).equals("NO_REWARD_LEFT"));
        assertEquals("NO_REWARD_LEFT", ops.clearStage("普通", 3000L));
        assertEquals(0, st.dailyRewardLeft);
    }

    @Test
    void pveKillHealAndDrawReflectGeneralAndSpiritPrivileges() {
        M13PveState st = new M13PveState(209L, 1);
        M13PveOps ops = new M13PveOps(st, wallet(209L));
        assertTrue(ops.enter(M13PveState.MODE_TEAM, List.of(2), 2, 3));
        assertEquals("HEAL", ops.killEffect("heal"));
        assertEquals(4, st.lastKillHeal);
        assertEquals("DRAW", ops.killEffect("draw"));
        assertEquals(4, st.lastKillDraw);
        assertEquals("NONE", ops.killEffect("other"));
    }

    @Test
    void pveStageProgressAndBattlePassExp() {
        M13PveState st = new M13PveState(210L, 1);
        M13PveOps ops = new M13PveOps(st, wallet(210L));
        assertTrue(ops.enter(M13PveState.MODE_TEAM, List.of(2), 0, 0));
        ops.clearStage("普通", 1000L);
        ops.clearStage("普通", 2000L);
        assertEquals(2, st.stageIndex);
        assertEquals(2, st.clearedStages.size());
        assertEquals(40, st.bpExpGained);
    }

    @Test
    void pveExchangeGoesThroughVoucherLedger() {
        VoucherEconomy w = wallet(211L);
        M13PveOps ops = new M13PveOps(new M13PveState(211L, 1), w);
        M12AcquisitionOps acq = new M12AcquisitionOps(
                new M12AcquisitionState(211L, 1, w.state.items),
                new M12OwnershipState(211L, 1), w);
        long before = w.balance();
        assertTrue(ops.exchange("skin_pack", 500L, acq));
        assertEquals(before - 500L, w.balance());
        assertEquals("PVE", w.state.ledger.get(w.state.ledger.size() - 1).category());
    }

    @Test
    void pveCrossDayResetUsesAuthoritativeDayNumber() {
        M13PveState st = new M13PveState(212L, 1);
        M13PveOps ops = new M13PveOps(st, wallet(212L));
        assertTrue(ops.enter(M13PveState.MODE_SOLO, List.of(2), 0, 0));
        assertTrue(ops.nextDay(100));
        ops.clearStage("困难", 1000L);
        assertFalse(ops.nextDay(100));
        assertTrue(ops.nextDay(101));
        assertEquals(2, st.dailyRewardLeft);
        assertTrue(st.stateTrace().contains("resetDay=101"));
    }

    @Test
    void spiritDispatchCooldownAndElementShards() {
        M13SpiritExpansionOps ops = spirit(213L);
        int uid = ops.spiritState.spirits.get(0).uid;
        assertTrue(ops.dispatch(uid, 100L));
        assertFalse(ops.claimDispatch(uid, 150L));
        assertTrue(ops.claimDispatch(uid, 220L));
        assertFalse(ops.claimDispatch(uid, 230L));
        assertEquals(5, ops.state.elementShards);
    }

    @Test
    void spiritHuanLingBoxAndSeniorRebirthItemGating() {
        M13SpiritExpansionOps ops = spirit(214L);
        ops.spiritState.items.remove(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX));
        assertEquals(-1, ops.openHuanLingBox());
        ops.spiritState.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 1);
        assertEquals(1, ops.openHuanLingBox());
        ops.spiritState.items.remove(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN));
        assertEquals(-1, ops.rebirth(ops.spiritState.spirits.get(0).uid, true));
    }

    @Test
    void spiritPrivilegeAndSaSynthesisAndCrossDay() {
        M13SpiritExpansionOps ops = spirit(215L);
        assertTrue(ops.pvePrivilegeTier(ops.spiritState.spirits.get(0).uid) >= 0);
        assertTrue(ops.addElementShards(10));
        assertTrue(ops.synthesizeSAFromShards(10));
        assertEquals(0, ops.state.elementShards);
        ops.nextDay();
        assertEquals(0, ops.state.dispatchToday);
    }

    @Test
    void pveAndSpiritFullTracesDeterministicTwoRuns() {
        assertEquals(runTrace(216L), runTrace(216L));
    }

    private static String runTrace(long seed) {
        VoucherEconomy w = wallet(seed);
        M13PveState ps = new M13PveState(seed, 1);
        M13PveOps po = new M13PveOps(ps, w);
        po.enter(M13PveState.MODE_TEAM, List.of(2, 3, 5), 1, 1);
        po.clearStage("普通", 1000L);
        M13SpiritExpansionOps so = spirit(seed);
        so.dispatch(so.spiritState.spirits.get(0).uid, 100L);
        return ps.stateTrace() + "|" + so.state.stateTrace() + "|" + w.state.stateTrace();
    }

    @Test
    void dualLineAssetLedgerFiledAndPublicLineHasNoOfficialAssets() throws IOException {
        Path p = Path.of("/workspace/docs/m12_asset_ledger.json");
        assertTrue(Files.isRegularFile(p));
        String txt = Files.readString(p);
        assertTrue(txt.contains("\"officialAssets\": false"));
        assertTrue(txt.contains("已交接") && txt.contains("仅引用未落地") && txt.contains("在未解容器内"));
    }
}
