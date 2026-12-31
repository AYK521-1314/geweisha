package com.sgsreplica.core.m11;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** P1 框架：M11 皮肤品质分级、原皮切换与 Spine/Laya 双格式骨骼资源校验。 */
class M11P1SkinFrameworkTest {
    @Test
    void skinGradesMatchOfficialSixTiers() {
        assertEquals(6, M11SkinState.SkinGrade.values().length);
        assertEquals("普通", M11SkinState.SkinGrade.COMMON.label());
        assertEquals("限定动态", M11SkinState.SkinGrade.LIMIT_DYNAMIC.label());
    }

    @Test
    void originalSkinAlwaysSwitchableAndOwnedSkinSwitchPersists() {
        M11SkinState st = new M11SkinState(1L, 1);
        M11SkinOps ops = new M11SkinOps(st);
        assertFalse(ops.switchSkin(2, "40250100", "身份"));
        assertTrue(ops.switchSkin(2, M11SkinState.ORIGINAL_SKIN, "身份"));
        ops.ownSkin("40250100", M11SkinState.SkinGrade.LEGEND);
        assertTrue(ops.switchSkin(2, "40250100", "身份"));
        assertEquals("40250100", st.selectedSkinByGeneral.get(2));
        assertTrue(ops.switchSkin(2, M11SkinState.ORIGINAL_SKIN, "身份"));
        assertNull(st.selectedSkinByGeneral.get(2));
    }

    @Test
    void collaborationSkinFreeUseNeverEntersOwned() {
        M11SkinState st = new M11SkinState(2L, 1);
        M11SkinOps ops = new M11SkinOps(st);
        assertTrue(ops.markFreeUse("60250100", M11SkinState.SkinGrade.LIMIT));
        assertTrue(st.freeUseSkins.contains("60250100"));
        assertFalse(st.ownedSkins.contains("60250100"));
        assertTrue(ops.switchSkin(25, "60250100", "身份"));
    }

    @Test
    void dualFormatSkeletonAssetsRequireNonEmptyFiles(@TempDir Path dir) throws Exception {
        Path spine = dir.resolve("hero/skin_a");
        Files.createDirectories(spine);
        M11SkinOps ops = new M11SkinOps(new M11SkinState(3L, 1));
        assertFalse(ops.validateSkeletonAssets(dir, "hero/skin_a", "spine"));
        Files.writeString(dir.resolve("hero/skin_a.skel"), "skel");
        assertFalse(ops.validateSkeletonAssets(dir, "hero/skin_a", "spine"));
        Files.writeString(dir.resolve("hero/skin_a.atlas"), "atlas");
        assertTrue(ops.validateSkeletonAssets(dir, "hero/skin_a", "spine"));
        Files.writeString(dir.resolve("hero/skin_a.sk"), "sk");
        assertTrue(ops.validateSkeletonAssets(dir, "hero/skin_a", "laya"));
        assertEquals(2, ops.equippedAssetsSnapshot().size());
        assertFalse(ops.validateSkeletonAssets(dir, "hero/skin_a", "unknown"));
    }

    @Test
    void themeSwitchBaselineAndNewVisualAndSkipAnim() {
        M11SkinState st = new M11SkinState(4L, 1);
        M11SkinOps ops = new M11SkinOps(st);
        assertEquals(M11SkinState.BASELINE_THEME, st.activeThemeId);
        ops.setTheme(false);
        assertEquals(M11SkinState.NEW_VISUAL_THEME, st.activeThemeId);
        ops.setTheme(true);
        assertEquals(M11SkinState.BASELINE_THEME, st.activeThemeId);
        ops.setSkipDrawAnim(true);
        assertTrue(st.skipDrawAnim);
        assertTrue(ops.grantDynamicCrystal(3));
        assertTrue(st.stateTrace().contains("crystal=3"));
    }
}
