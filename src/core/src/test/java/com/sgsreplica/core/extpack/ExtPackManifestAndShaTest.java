package com.sgsreplica.core.extpack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** P3 包清单校验、台账字段与文件 SHA256 校验测试。 */
class ExtPackManifestAndShaTest {
    @TempDir Path tmp;

    @Test void builtinManifestsPassValidation() {
        assertTrue(ExtPackValidator.isValid(BuiltinExtPacks.rulePack()));
        assertTrue(ExtPackValidator.isValid(BuiltinExtPacks.portraitPack()));
        assertTrue(ExtPackValidator.isValid(BuiltinExtPacks.animPack()));
        assertTrue(ExtPackValidator.isValid(BuiltinExtPacks.uiThemePack()));
    }

    @Test void rejectsInvalidId() {
        ExtPackManifest bad = ExtPackManifest.builder("bad id!", ExtPackLayer.RulePack).build();
        assertFalse(ExtPackValidator.isValid(bad));
        assertThrows(ExtPackException.class, () -> ExtPackValidator.requireValid(bad));
    }

    @Test void rejectsNonSemverVersion() {
        ExtPackManifest m = ExtPackManifest.builder("valid-id", ExtPackLayer.RulePack).version("1.0").build();
        assertFalse(ExtPackValidator.isValid(m));
        ExtPackManifest m2 = ExtPackManifest.builder("valid-id", ExtPackLayer.RulePack).version("1.2.3-rc.1").build();
        assertTrue(ExtPackValidator.isValid(m2));
    }

    @Test void rejectsSelfDependency() {
        ExtPackManifest m = ExtPackManifest.builder("self-pack", ExtPackLayer.RulePack)
                .addDependency("self-pack", "^1.0.0").build();
        assertFalse(ExtPackValidator.isValid(m));
        assertTrue(String.join(";", ExtPackValidator.validate(m)).contains("自依赖"));
    }

    @Test void rejectsUnsafeFileAndSkeletonPaths() {
        assertFalse(ExtPackValidator.isValid(ExtPackManifest.builder("p1", ExtPackLayer.RulePack)
                .addFile("../secret.txt", 1, "a".repeat(64)).build()));
        assertFalse(ExtPackValidator.isValid(ExtPackManifest.builder("p2", ExtPackLayer.RulePack)
                .addFile("/abs.txt", 1, "a".repeat(64)).build()));
        assertFalse(ExtPackValidator.isValid(ExtPackManifest.builder("p3", ExtPackLayer.RulePack)
                .addFile("sub/ok.txt", -1, "a".repeat(64)).build()));
    }

    @Test void rejectsNonHexSha() {
        assertFalse(ExtPackValidator.isValid(ExtPackManifest.builder("p4", ExtPackLayer.RulePack)
                .addFile("a.txt", 1, "not-a-sha").build()));
    }

    @Test void animPackRequiresFormatVersionAndRoot() {
        assertFalse(ExtPackValidator.isValid(ExtPackManifest.builder("a1", ExtPackLayer.AnimPack)
                .animFormat("unknown").spineVersion("4.0.18").skeletonRoot("x.skel").build()));
        assertFalse(ExtPackValidator.isValid(ExtPackManifest.builder("a2", ExtPackLayer.AnimPack)
                .animFormat("laya_sk").skeletonRoot("x.sk").build()));
        assertTrue(ExtPackValidator.isValid(ExtPackManifest.builder("a3", ExtPackLayer.AnimPack)
                .animFormat("spine_skel_atlas").spineVersion("4.0.18").skeletonRoot("x.skel").build()));
    }

    @Test void ledgerRequiresLicenseAuthorSource() {
        ExtPackManifest m = ExtPackManifest.builder("led1", ExtPackLayer.PortraitPack)
                .addLedger("a1", "", "", "", "", "").build();
        assertFalse(ExtPackValidator.isValid(m));
        assertEquals(3, ExtPackValidator.validate(m).size());
    }

    @Test void manifestJsonRoundTripKeepsFields() {
        ExtPackManifest orig = ExtPackManifest.builder("rt-pack", ExtPackLayer.AnimPack)
                .version("2.1.0").enabledByDefault(false)
                .addDependency("dep-a", "^1.0.0").addDependency("dep-b", ">=2.0.0")
                .addFile("f/a.sk", 100, "b".repeat(64))
                .addLedger("la", "official-cdn", "作者", "MIT", "https://example.invalid", "署名")
                .animFormat("laya_sk").spineVersion("LAYAANIMATION:1.6.0").skeletonRoot("f/a.sk")
                .putAttach("hand", "root", 1.5, -2.5, 0.8, 15)
                .cidList(List.of(201, 213)).themeId("t1")
                .publicLine(Map.of("renamedDisplayName", "预留武将", "rewrittenSkillText", "预留原创文本"))
                .build();
        ExtPackManifest rt = ExtPackManifest.fromJson(orig.toJson());
        assertEquals(orig.id, rt.id);
        assertEquals(ExtPackLayer.AnimPack, rt.layer);
        assertEquals(2, rt.dependencies.size());
        assertEquals("root", rt.attachPoints.get("hand").bone());
        assertEquals(List.of(201, 213), rt.cidList);
        assertEquals("预留武将", rt.publicLine.get("renamedDisplayName"));
        assertEquals(1, rt.attachPoints.size());
    }

    @Test void sha256HexMatchesRealFile() {
        Path p = ExtPackTestSupport.wsRoot().resolve("data/datapack/config/app.config.character.json");
        assertEquals("5477400640ce000a182b24f7b7e1432be9d40bd07db68e1bdb20848daa8832c9", ExtPackValidator.sha256Hex(
                p));
    }

    @Test void shaReportDetectsMismatchAndMissing() throws Exception {
        Path f1 = ExtPackTestSupport.write(tmp, "a.txt", "hello");
        Path f2 = ExtPackTestSupport.write(tmp, "b.txt", "world");
        ExtPackManifest m = ExtPackManifest.builder("sha-p", ExtPackLayer.RulePack)
                .addFile("a.txt", Files.size(f1), ExtPackValidator.sha256Hex(f1))
                .addFile("b.txt", Files.size(f2), ExtPackValidator.sha256Hex(f2))
                .addFile("missing.txt", 5, "c".repeat(64)).build();
        ExtPackValidator.ShaReport okPart = ExtPackValidator.verifyFiles(tmp, m);
        assertEquals(1, okPart.missing().size());
        assertEquals(0, okPart.mismatched().size());
        assertEquals(2, okPart.checked());
        assertFalse(okPart.ok());
        assertTrue(okPart.missing().contains("missing.txt"));
        ExtPackTestSupport.write(tmp, "a.txt", "tampered");
        Files.delete(f2);
        ExtPackValidator.ShaReport bad = ExtPackValidator.verifyFiles(tmp, m);
        assertTrue(bad.mismatched().contains("a.txt"));
        assertTrue(bad.missing().contains("b.txt"));
        assertFalse(bad.ok());
    }

    @Test void versionRangeMatchingWorks() {
        assertTrue(ExtPackValidator.versionMatches("1.2.3", "^1.0.0"));
        assertFalse(ExtPackValidator.versionMatches("2.0.0", "^1.0.0"));
        assertTrue(ExtPackValidator.versionMatches("1.5.0", ">=1.2.0"));
        assertFalse(ExtPackValidator.versionMatches("1.1.0", ">=1.2.0"));
        assertTrue(ExtPackValidator.versionMatches("1.2.3", "1.2.3"));
        assertTrue(ExtPackValidator.versionMatches("9.9.9", ""));
        assertTrue(ExtPackValidator.versionMatches("9.9.9", "*"));
    }
}
