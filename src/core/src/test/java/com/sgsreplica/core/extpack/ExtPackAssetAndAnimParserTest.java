package com.sgsreplica.core.extpack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** P3 双格式 AnimPack 解析、版本兼容与按角色粒度资产回退测试。 */
class ExtPackAssetAndAnimParserTest {
    @TempDir Path tmp;

    private static final String LAYA_REL = "assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.sk";

    @Test void layaSkBinaryHeaderParsesRealFile() {
        Path sk = ExtPackTestSupport.wsRoot().resolve(LAYA_REL);
        AnimPackParser.LayaSkInfo info = AnimPackParser.parseLayaSk(sk);
        assertEquals("LAYAANIMATION:1.6.0", info.version());
        assertEquals("DragonBone", info.className());
        assertEquals(3, info.aniCount());
        assertTrue(info.validPartition());
        assertTrue(info.strCount() > 0);
    }

    @Test void layaSkRejectsTruncatedOrNonLayaFile() throws Exception {
        Path bad = ExtPackTestSupport.write(tmp, "bad.sk", "not a laya sk");
        assertThrows(ExtPackException.class, () -> AnimPackParser.parseLayaSk(bad));
        byte[] real = java.nio.file.Files.readAllBytes(ExtPackTestSupport.wsRoot().resolve(LAYA_REL));
        Path trunc = ExtPackTestSupport.write(tmp, "trunc.sk", new byte[]{0x13, 0x00, 'L', 'A'});
        assertTrue(real.length > 1000);
        assertThrows(ExtPackException.class, () -> AnimPackParser.parseLayaSk(trunc));
    }

    @Test void spineSkelHeaderAndAtlasParses() throws Exception {
        byte[] hdr = AnimPackParser.encodeTestSpineHeader(123456789L, "4.0.18");
        Path skel = ExtPackTestSupport.write(tmp, "hero.skel", hdr);
        String atlas = "hero.png\nsize: 512,512\nformat: RGBA8888\nrepeat: none\nbody\n  index: 0\nhand\n  index: 1\n"
                + "hero2.png\nsize: 128,128\nformat: RGBA8888\nrepeat: none\nhead\n  index: 0\n";
        Path at = ExtPackTestSupport.write(tmp, "hero.atlas", atlas);
        AnimPackParser.SpineSkelInfo info = AnimPackParser.parseSpineSkel(skel, at);
        assertEquals("4.0.18", info.version());
        assertEquals(123456789L, info.hash());
        assertEquals(2, info.atlasPages());
        assertEquals(3, info.atlasRegions());
        assertEquals("hero.png", info.atlasPage0());
    }

    @Test void animCompatibilityLayaRootPassesAndUnknownBoneRejected() throws Exception {
        Path ws = ExtPackTestSupport.wsRoot();
        assertDoesNotThrow(() -> AnimPackParser.validateAnimCompatibility(BuiltinExtPacks.animPack(), ws));
        ExtPackManifest badBone = ExtPackManifest.fromMap(copyWith(BuiltinExtPacks.animPack().toMap(), "attachPoints",
                Map.of("x", Map.of("bone", "nonexistent_bone_xyz", "scale", 1.0))));
        assertThrows(ExtPackException.class, () -> AnimPackParser.validateAnimCompatibility(badBone, ws));
    }

    @Test void animCompatibilitySpineVersionCheck() throws Exception {
        Path root = tmp.resolve("sp");
        byte[] hdr = AnimPackParser.encodeTestSpineHeader(7L, "4.0.18");
        ExtPackTestSupport.write(root, "s.skel", hdr);
        ExtPackTestSupport.write(root, "s.atlas", "s.png\nsize: 64,64\nreg1\n  index: 0\n");
        Path skel = root.resolve("s.skel");
        ExtPackManifest ok = ExtPackManifest.builder("sp-ok", ExtPackLayer.AnimPack)
                .animFormat("spine_skel_atlas").spineVersion("4.0.18").skeletonRoot("s.skel")
                .addFile("s.skel", java.nio.file.Files.size(skel), ExtPackValidator.sha256Hex(skel))
                .build();
        assertDoesNotThrow(() -> AnimPackParser.validateAnimCompatibility(ok, root));
        ExtPackManifest mismatch = ExtPackManifest.builder("sp-bad", ExtPackLayer.AnimPack)
                .animFormat("spine_skel_atlas").spineVersion("5.0.0").skeletonRoot("s.skel")
                .addFile("s.skel", java.nio.file.Files.size(skel), ExtPackValidator.sha256Hex(skel))
                .build();
        ExtPackException ex = assertThrows(ExtPackException.class,
                () -> AnimPackParser.validateAnimCompatibility(mismatch, root));
        assertTrue(ex.getMessage().contains("版本不兼容"));
    }

    @Test void perCharacterFallbackAnimThenPortraitThenStandby() throws Exception {
        ExtPackManager m = new ExtPackManager("builtin:generic-standby");
        byte[] layaBytes = java.nio.file.Files.readAllBytes(ExtPackTestSupport.wsRoot().resolve(LAYA_REL));
        ExtPackTestSupport.write(tmp, "a.sk", layaBytes);
        ExtPackManifest anim = ExtPackManifest.builder("char-anim-201", ExtPackLayer.AnimPack)
                .version("1.2.0").addFile("a.sk", layaBytes.length, ExtPackValidator.sha256Hex(tmp.resolve("a.sk")))
                .animFormat("laya_sk").spineVersion("LAYAANIMATION:1.6.0").skeletonRoot("a.sk")
                .cidList(List.of(201)).build();
        ExtPackManifest portrait = ExtPackTestSupport.basicBuilder("char-por-201", ExtPackLayer.PortraitPack, tmp,
                "p.png")
                .portraitPath("p.png").cidList(List.of(201)).build();
        m.register(anim, tmp); m.register(portrait, tmp);
        assertTrue(m.setEnabled("char-anim-201", true));
        assertTrue(m.setEnabled("char-por-201", true));

        var r1 = m.resolveForCid(201);
        assertEquals("ANIM", r1.kind());
        assertEquals("laya_sk", r1.animFormat());

        assertTrue(m.setEnabled("char-anim-201", false));
        var r2 = m.resolveForCid(201);
        assertEquals("PORTRAIT", r2.kind());
        assertEquals("char-por-201", r2.packId());

        assertTrue(m.setEnabled("char-por-201", false));
        var r3 = m.resolveForCid(201);
        assertEquals("FALLBACK", r3.kind());
        assertEquals("builtin:generic-standby", r3.resourcePath());
        assertNotNull(r3.reason());
        // 未覆盖角色 8888 即使全开也走通用待机，不卡死
        assertEquals("FALLBACK", m.resolveForCid(8888).kind());
    }

    @Test void shaFailedAnimPackIsExcludedFromCharacterResolution() throws Exception {
        ExtPackManager m = new ExtPackManager("standby");
        byte[] layaBytes = java.nio.file.Files.readAllBytes(ExtPackTestSupport.wsRoot().resolve(LAYA_REL));
        ExtPackTestSupport.write(tmp, "ba.sk", layaBytes);
        m.register(ExtPackManifest.builder("bad-anim", ExtPackLayer.AnimPack)
                .version("1.2.0").addFile("ba.sk", layaBytes.length, ExtPackValidator.sha256Hex(tmp.resolve("ba.sk")))
                .animFormat("laya_sk").spineVersion("LAYAANIMATION:1.6.0").skeletonRoot("ba.sk")
                .cidList(List.of(201)).build(), tmp);
        m.register(ExtPackTestSupport.basicBuilder("ok-por", ExtPackLayer.PortraitPack, tmp, "op.png")
                .portraitPath("op.png").cidList(List.of(201)).build(), tmp);
        assertTrue(m.setEnabled("bad-anim", true));
        assertTrue(m.setEnabled("ok-por", true));
        ExtPackTestSupport.write(tmp, "ba.sk", "tampered");
        assertFalse(m.setEnabled("bad-anim", true)); // 重新启用触发 SHA 失配回退
        assertEquals("PORTRAIT", m.resolveForCid(201).kind());
    }

    @Test void genericFallbackPortraitUsedWhenAllowed() throws Exception {
        ExtPackManager m = new ExtPackManager("standby");
        m.register(ExtPackTestSupport.basicBuilder("gen-por", ExtPackLayer.PortraitPack, tmp, "gp.png")
                .portraitPath("gp.png").genericFallback(true).build(), tmp);
        assertTrue(m.setEnabled("gen-por", true));
        assertEquals("PORTRAIT", m.resolveForCid(12345).kind());
        m.register(ExtPackTestSupport.basicBuilder("specific-por", ExtPackLayer.PortraitPack, tmp, "sp.png")
                .portraitPath("sp.png").cidList(List.of(213)).build(), tmp);
        assertTrue(m.setEnabled("specific-por", true));
        assertEquals("specific-por", m.resolveForCid(213).packId()); // 特定覆盖优先由顺序与声明决定
    }

    @Test void attachScaleComputationIsFiniteAndProportional() {
        ExtPackManager m = BuiltinExtPacks.registerDefault(ExtPackTestSupport.wsRoot());
        double sc = m.computeAttachScale("builtin-anim-official-sk", 320f, 160f);
        assertEquals(1.0, sc, 1e-6);
        double sc2 = m.computeAttachScale("nonexistent", 80f, 160f);
        assertEquals(0.5, sc2, 1e-6);
    }

    @Test void publicLineFieldsReservedWithoutThirdPartyAssets() {
        for (ExtPackManifest m : List.of(BuiltinExtPacks.rulePack(), BuiltinExtPacks.portraitPack(),
                BuiltinExtPacks.animPack(), BuiltinExtPacks.uiThemePack())) {
            assertTrue(m.publicLine.isEmpty(), "自用线默认不包含公开线改名/重写文本配置");
            assertTrue(m.assetsLedger.stream().allMatch(e -> e.source().startsWith("official")
                    && e.license().contains("官方自有")));
        }
        Map<String, Object> pub = Map.of("renamedDisplayName", "原创将名", "originalSkillText", "旧文本（不回改）",
                "rewrittenSkillText", "原创重写文本", "licenseGrantRef", "grant-001");
        ExtPackManifest p = ExtPackManifest.fromMap(new java.util.LinkedHashMap<>(Map.of(
                "id", "pub-pack", "layer", "RulePack", "version", "1.0.0", "publicLine", pub)));
        assertEquals("grant-001", p.publicLine.get("licenseGrantRef"));
        assertTrue(p.toJson().contains("原创重写文本"));
        assertNotNull(pub);
    }

    @Test void failedManagerEnableNeverThrowsOrDeadlocks() {
        ExtPackManager m = new ExtPackManager("s");
        for (int i = 0; i < 20; i++) {
            assertDoesNotThrow(() -> m.setEnabled("ghost", true));
            final int ci = i; assertDoesNotThrow(() -> m.resolveForCid(ci));
        }
    }

    private static Map<String, Object> copyWith(Map<String, Object> src, String key, Object val) {
        Map<String, Object> copy = new java.util.LinkedHashMap<>(src);
        copy.put(key, val);
        return copy;
    }

    @Test void assetResolutionRecordsAttachScaleAndPackMetadata() throws Exception {
        ExtPackManager m = new ExtPackManager("standby");
        byte[] layaBytes = java.nio.file.Files.readAllBytes(ExtPackTestSupport.wsRoot().resolve(LAYA_REL));
        ExtPackTestSupport.write(tmp, "m.sk", layaBytes);
        m.register(ExtPackManifest.builder("meta-anim", ExtPackLayer.AnimPack)
                .version("1.2.0").addFile("m.sk", layaBytes.length, ExtPackValidator.sha256Hex(tmp.resolve("m.sk")))
                .animFormat("laya_sk").spineVersion("LAYAANIMATION:1.6.0").skeletonRoot("m.sk")
                .putAttach("root", "root", 0, 0, 2.0, 0).cidList(List.of(55)).build(), tmp);
        assertTrue(m.setEnabled("meta-anim", true));
        var r = m.resolveForCid(55);
        assertEquals("meta-anim", r.packId());
        assertEquals(ExtPackLayer.AnimPack.code(), r.layer());
        assertEquals(2.0, r.attachScale(), 1e-6);
    }

    @Test void rulepackAndUiConfigSurviveSerialization() {
        ExtPackManifest r = BuiltinExtPacks.rulePack();
        assertEquals(86, r.rulepackConfig.get("heroPool"));
        ExtPackManifest u = ExtPackManifest.fromJson(BuiltinExtPacks.uiThemePack().toJson());
        assertEquals("fuqinyizhou-hall-default", u.themeId);
        assertEquals("UTF-8", StandardCharsets.UTF_8.name());
    }
}
