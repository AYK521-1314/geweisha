package com.sgsreplica.core.extpack;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** M11-1 Design Tokens 与六类基础组件参数及 UiThemePack 清单测试。 */
class M11UiThemeTest {
    private static Path wsRoot() {
        return ExtPackTestSupport.wsRoot();
    }

    @Test
    void paletteAndTokensAreCompleteAndWellFormed() {
        assertEquals(14, M11UiTheme.PALETTE.size());
        for (String hex : M11UiTheme.PALETTE.values()) {
            assertTrue(hex.matches("#[0-9A-F]{6}"), hex);
        }
        Map<String, Object> m = M11UiTheme.themeMap();
        assertEquals("m11-ui-theme-v1", m.get("schema"));
        assertTrue(m.get("spacingAndBorders") instanceof Map<?, ?>);
        assertTrue(m.get("motion") instanceof Map<?, ?>);
    }

    @Test
    void ninePatchInsetsAndPresetsAreValid() {
        assertEquals(3, M11UiTheme.NINE_PATCHES.size());
        for (M11UiTheme.NinePatchSpec n : M11UiTheme.NINE_PATCHES) {
            assertTrue(n.validFor(120, 48));
            assertFalse(n.validFor(15, 15));
            assertEquals(10, n.left());
            assertEquals(10, n.bottom());
        }
        assertNotEquals(M11UiTheme.BUTTON_PRIMARY.fillColor(), M11UiTheme.BUTTON_SECONDARY.fillColor());
    }

    @Test
    void iconSetHasTwentyFourDistinctNormalizedIcons() {
        Map<String, M11UiTheme.IconSpec> icons = M11UiTheme.iconSet();
        assertEquals(24, icons.size());
        Set<String> names = new HashSet<>();
        for (Map.Entry<String, M11UiTheme.IconSpec> en : icons.entrySet()) {
            assertEquals(en.getKey(), en.getValue().name());
            assertTrue(names.add(en.getValue().name()));
            assertFalse(en.getValue().glyphs().isEmpty());
            for (M11UiTheme.IconGlyph g : en.getValue().glyphs()) {
                assertTrue(g.normalizedValid(), en.getKey());
            }
        }
        assertNotNull(icons.get("crown"));
        assertNotNull(icons.get("calibrate"));
        assertNotNull(icons.get("server"));
    }

    @Test
    void iconSetReturnsImmutableGlyphLists() {
        M11UiTheme.IconSpec spec = M11UiTheme.iconSet().get("plus");
        assertThrows(UnsupportedOperationException.class, () -> spec.glyphs().clear());
    }

    @Test
    void avatarFrameSpecsExposeStandardAndHostVariants() {
        assertEquals(2, M11UiTheme.AVATAR_FRAMES.size());
        assertEquals("standard", M11UiTheme.FRAME_STANDARD.name());
        assertEquals("host", M11UiTheme.FRAME_HOST.name());
        assertTrue(M11UiTheme.FRAME_HOST.borderWidth() > M11UiTheme.FRAME_STANDARD.borderWidth());
        assertNotEquals(M11UiTheme.FRAME_HOST.borderColor(), M11UiTheme.FRAME_STANDARD.borderColor());
    }

    @Test
    void badgeFormatsOverflowAndDotMode() {
        assertEquals("1", M11UiTheme.BADGE_DEFAULT.labelFor(1, false));
        assertEquals("99", M11UiTheme.BADGE_DEFAULT.labelFor(99, false));
        assertEquals("99+", M11UiTheme.BADGE_DEFAULT.labelFor(100, false));
        assertEquals("99+", M11UiTheme.BADGE_DEFAULT.labelFor(9999, false));
        assertEquals("", M11UiTheme.BADGE_DEFAULT.labelFor(12, true));
        assertEquals("", M11UiTheme.BADGE_DEFAULT.labelFor(0, false));
    }

    @Test
    void statusLightsCoverFiveStatesAndValidPulsePeriods() {
        var lights = M11UiTheme.statusLights();
        assertEquals(5, lights.size());
        Set<String> states = new HashSet<>();
        for (M11UiTheme.StatusLightSpec s : lights) {
            assertTrue(states.add(s.state()));
            assertNotNull(M11UiTheme.PALETTE.get(s.colorToken()));
            assertTrue(s.pulsePeriodMs() >= 0L);
        }
        assertTrue(states.contains("online"));
        assertTrue(states.contains("connecting"));
    }

    @Test
    void themeJsonRoundTripsThroughCoreParser() {
        String json = M11UiTheme.themeJson();
        assertTrue(json.endsWith("\n"));
        Object parsed = com.sgsreplica.core.util.Json.parse(json);
        assertInstanceOf(Map.class, parsed);
        Map<?, ?> root = (Map<?, ?>) parsed;
        assertEquals(M11UiTheme.THEME_ID, root.get("themeId"));
        assertEquals(24, ((java.util.List<?>) root.get("icons")).size());
    }

    @Test
    void tokenAssetWriteIsIdempotentAndByteStable() throws Exception {
        Path root = wsRoot();
        Path p1 = M11UiTheme.writeTokenAsset(root);
        byte[] a = Files.readAllBytes(p1);
        Path p2 = M11UiTheme.writeTokenAsset(root);
        byte[] b = Files.readAllBytes(p2);
        assertEquals(p1, p2);
        assertArrayEquals(a, b);
        assertEquals(a.length, Files.size(p1));
    }

    @Test
    void manifestIsValidUiThemePackWithCompleteLedger() {
        M11UiTheme.writeTokenAsset(wsRoot());
        ExtPackManifest m = M11UiTheme.manifest(wsRoot());
        assertTrue(ExtPackValidator.isValid(m), ExtPackValidator.validate(m).toString());
        assertEquals(ExtPackLayer.UiThemePack, m.layer);
        assertEquals(M11UiTheme.THEME_ID, m.themeId);
        assertEquals(1, m.files.size());
        assertEquals(M11UiTheme.TOKEN_ASSET, m.files.get(0).path());
        assertEquals(1, m.assetsLedger.size());
        assertEquals("CC0-1.0（项目自绘主题参数，公开线可用）", m.assetsLedger.get(0).license());
        assertEquals(Boolean.FALSE, m.publicLine.get("officialAssets"));
    }

    @Test
    void manifestRegistersMountsAndShaVerifiesInDefaultExtPackManager() {
        Path root = wsRoot();
        M11UiTheme.writeTokenAsset(root);
        ExtPackManager mgr = BuiltinExtPacks.registerDefaultWithDeps(root);
        ExtPackManifest m = M11UiTheme.manifest(root);
        mgr.register(m, root);
        assertTrue(mgr.enableWithDependencies(m.id));
        assertTrue(mgr.mount(m.id));
        ExtPackValidator.ShaReport sr = ExtPackValidator.verifyFiles(root, m);
        assertTrue(sr.ok(), sr.missing() + "/" + sr.mismatched());
    }

    @Test
    void builtinLegacyUiThemePackRemainsUntouched() {
        ExtPackManifest legacy = BuiltinExtPacks.uiThemePack();
        assertEquals("fuqinyizhou-hall-default", legacy.themeId);
        assertEquals("builtin-ui-official-hall", legacy.id);
        assertNotEquals(legacy.id, M11UiTheme.PACK_ID);
    }

    @Test
    void themeMapDoesNotClaimOfficialAssetsForPublicLine() {
        Map<String, Object> map = M11UiTheme.themeMap();
        @SuppressWarnings("unchecked")
        Map<String, Object> policy = (Map<String, Object>) map.get("assetLinePolicy");
        assertEquals(Boolean.FALSE, policy.get("officialAssets"));
        assertEquals("UiThemePack 整包替换，无需修改 UI 代码", policy.get("replaceStrategy"));
    }

    @Test
    void tokenJsonHasZeroOfficialMaterialPaths() {
        String json = M11UiTheme.themeJson();
        assertFalse(json.contains("assets/web/"));
        assertFalse(json.contains("assets_m2"));
        assertFalse(json.contains(".sk\""));
    }
}
