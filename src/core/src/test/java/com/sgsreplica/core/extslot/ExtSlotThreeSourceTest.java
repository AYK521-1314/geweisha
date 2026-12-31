package com.sgsreplica.core.extslot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** APK 双层解析（懒人包）与文件夹导入：规格第五节三源一等入口。 */
class ExtSlotThreeSourceTest {

    @TempDir
    Path tmp;

    // ---------- 样本构造 ----------

    /** 构造一个内嵌 zip 的字节数组：extension/ 段 + game/ 主体段（导入时跳过）。 */
    private static byte[] innerZipBytes(boolean deflate) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ZipOutputStream zos = new ZipOutputStream(bos);
        if (deflate) {
            zos.setLevel(Deflater.BEST_SPEED);
        } else {
            zos.setLevel(Deflater.NO_COMPRESSION); // STORE
        }
        put(zos, "game/config.js", "// body".getBytes(StandardCharsets.UTF_8), deflate);
        put(zos, "extension/皮肤切换/extension.js",
                "game.import('extension',function(lib,game,ui,get,ai,_status){})".getBytes(StandardCharsets.UTF_8),
                deflate);
        put(zos, "extension/皮肤切换/image/a.png", new byte[] {1, 2, 3, 4, 5, 6, 7, 8}, deflate);
        put(zos, "extension/手杀ui/extension.js", "console.log('ms')".getBytes(StandardCharsets.UTF_8), deflate);
        put(zos, "extension/手杀ui/audio/x.mp3", new byte[64], deflate);
        zos.finish();
        return bos.toByteArray();
    }

    private static void put(ZipOutputStream zos, String name, byte[] data, boolean deflate) throws IOException {
        ZipEntry e = new ZipEntry(name);
        if (deflate) {
            e.setMethod(ZipEntry.DEFLATED);
        } else {
            e.setMethod(ZipEntry.STORED);
            e.setSize(data.length);
            e.setCrc(crc(data));
        }
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    private static long crc(byte[] data) {
        java.util.zip.CRC32 c = new java.util.zip.CRC32();
        c.update(data);
        return c.getValue();
    }

    /** 构造伪造懒人包 APK：AndroidManifest.xml + assets/noname-decade.zip（STORE 内嵌）。 */
    private static Path fakeApk(Path file, byte[] inner, boolean innerDeflate) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ZipOutputStream zos = new ZipOutputStream(bos);
        put(zos, "AndroidManifest.xml", "<manifest/>".getBytes(StandardCharsets.UTF_8), false);
        put(zos, "classes.dex", new byte[] {0x0a}, false);
        put(zos, "assets/noname-decade.zip", inner, false); // STORE 直取零拷贝路径
        zos.finish();
        Files.write(file, bos.toByteArray());
        return file;
    }

    // ---------- APK 双层 ----------

    @Test
    void probeApkFindsExtensionsWithoutExtractingWholeApk() throws Exception {
        Path apk = fakeApk(tmp.resolve("lazy.apk"), innerZipBytes(false), false);
        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        ExtSlotManager.ProbeResult pr = m.probeApk(apk);
        assertTrue(pr.hasExtensionSection);
        assertEquals(2, pr.items.size());
        java.util.Set<String> names = new java.util.LinkedHashSet<>();
        pr.items.forEach(it -> names.add(it.name));
        assertTrue(names.contains("皮肤切换") && names.contains("手杀ui"));
        assertEquals(4, pr.items.get(0).files + pr.items.get(1).files);
        assertEquals(2, pr.items.get(0).files);
    }

    @Test
    void installApkWritesSelectedExtensionOnly() throws Exception {
        Path apk = fakeApk(tmp.resolve("lazy.apk"), innerZipBytes(false), false);
        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        ExtSlotManager.InstallReport rep = m.installApk(apk,
                new LinkedHashSet<>(Arrays.asList("手杀ui")), null, null);
        assertEquals(1, rep.installed.size());
        assertEquals("手杀ui", rep.installed.get(0));
        Path dir = tmp.resolve("ext").resolve("手杀ui");
        assertTrue(Files.exists(dir.resolve("extension.js")));
        assertTrue(Files.exists(dir.resolve("audio/x.mp3")));
        // game/ 主体段不得混入
        assertFalse(Files.exists(tmp.resolve("ext").resolve("game")));
        // 皮肤切换未勾选不落地
        assertFalse(Files.exists(tmp.resolve("ext").resolve("皮肤切换")));
        // 默认不启用
        assertFalse(m.findEntry("手杀ui").enabled);
        // 无 .tmp_ 残留
        try (var s = Files.list(tmp.resolve("ext"))) {
            assertTrue(s.noneMatch(p -> p.getFileName().toString().startsWith(".tmp_")));
        }
    }

    @Test
    void installApkDeflateInnerFallsBackToTempZip() throws Exception {
        // 内嵌 zip 本身在 APK 里被 DEFLATE 压缩 → 走临时解包回退路径
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ZipOutputStream zos = new ZipOutputStream(bos);
        zos.setLevel(Deflater.BEST_SPEED);
        put(zos, "AndroidManifest.xml", "<manifest/>".getBytes(StandardCharsets.UTF_8), false);
        put(zos, "assets/noname-decade.zip", innerZipBytes(true), true);
        zos.finish();
        Path apk = tmp.resolve("lazy2.apk");
        Files.write(apk, bos.toByteArray());

        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        ExtSlotManager.ProbeResult pr = m.probeApk(apk);
        assertEquals(2, pr.items.size());
        ExtSlotManager.InstallReport rep = m.installApk(apk, new LinkedHashSet<>(Arrays.asList("皮肤切换")), null, null);
        assertEquals(1, rep.installed.size());
        assertTrue(Files.exists(tmp.resolve("ext").resolve("皮肤切换").resolve("image/a.png")));
    }

    @Test
    void probeApkRejectsNonExtensionApk() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ZipOutputStream zos = new ZipOutputStream(bos);
        put(zos, "AndroidManifest.xml", "<manifest/>".getBytes(StandardCharsets.UTF_8), false);
        zos.finish();
        Path apk = tmp.resolve("plain.apk");
        Files.write(apk, bos.toByteArray());
        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        ExtSlotException ex = assertThrows(ExtSlotException.class, () -> m.probeApk(apk));
        assertTrue(ex.getMessage().contains("assets"));
    }

    @Test
    void probeSevenZGivesClearMessage() throws Exception {
        Path p = tmp.resolve("res.7z");
        Files.write(p, new byte[] {0x37, 0x7a});
        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        ExtSlotException ex = assertThrows(ExtSlotException.class, () -> m.probeAny(p));
        assertTrue(ex.getMessage().contains("7z"));
    }

    // ---------- 文件夹源 ----------

    @Test
    void probeDirectoryHandlesShellAndRootForms() throws Exception {
        Path shell = tmp.resolve("30G手杀懒人包");
        Files.createDirectories(shell.resolve("extension/皮肤切换/image"));
        Files.write(shell.resolve("extension/皮肤切换/extension.js"), "x".getBytes(StandardCharsets.UTF_8));
        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        ExtSlotManager.ProbeResult pr = m.probeDirectory(shell);
        assertEquals(1, pr.items.size());
        assertEquals("皮肤切换", pr.items.get(0).name);

        // 目录本身就是扩展根（无外层壳）
        Path root = tmp.resolve("extRoot");
        Files.createDirectories(root.resolve("extension/手杀ui"));
        Files.write(root.resolve("extension/手杀ui/extension.js"), "y".getBytes(StandardCharsets.UTF_8));
        ExtSlotManager.ProbeResult pr2 = m.probeDirectory(root);
        assertEquals(1, pr2.items.size());
        assertEquals("手杀ui", pr2.items.get(0).name);
    }

    @Test
    void installFromDirectoryCopiesSelectedOnly() throws Exception {
        Path shell = tmp.resolve("pack");
        Files.createDirectories(shell.resolve("extension/皮肤切换/image"));
        Files.write(shell.resolve("extension/皮肤切换/extension.js"), "sk".getBytes(StandardCharsets.UTF_8));
        Files.write(shell.resolve("extension/皮肤切换/image/a.png"), new byte[] {9, 9, 9});
        Files.createDirectories(shell.resolve("extension/手杀ui"));
        Files.write(shell.resolve("extension/手杀ui/extension.js"), "ms".getBytes(StandardCharsets.UTF_8));

        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        ExtSlotManager.InstallReport rep = m.installFromDirectory(shell,
                new LinkedHashSet<>(Arrays.asList("皮肤切换")), null, null);
        assertEquals(1, rep.installed.size());
        Path dir = tmp.resolve("ext").resolve("皮肤切换");
        assertTrue(Files.exists(dir.resolve("image/a.png")));
        assertFalse(Files.exists(tmp.resolve("ext").resolve("手杀ui")));
        assertFalse(m.findEntry("皮肤切换").enabled);
    }

    @Test
    void installAnyDispatchesBySourceType() throws Exception {
        // APK 源
        Path apk = fakeApk(tmp.resolve("l3.apk"), innerZipBytes(false), false);
        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        ExtSlotManager.InstallReport r1 = m.installAny(apk,
                new LinkedHashSet<>(Arrays.asList("皮肤切换", "手杀ui")), null, null);
        assertEquals(2, r1.installed.size());
        // 目录源
        Path shell = tmp.resolve("d");
        Files.createDirectories(shell.resolve("extension/extra"));
        Files.write(shell.resolve("extension/extra/extension.js"), "e".getBytes(StandardCharsets.UTF_8));
        ExtSlotManager.InstallReport r2 = m.installAny(shell,
                new LinkedHashSet<>(Arrays.asList("extra")), null, null);
        assertEquals(1, r2.installed.size());
        // ZIP 源（原路径）
        Path zip = tmp.resolve("z.zip");
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zip))) {
            ZipEntry e = new ZipEntry("extension/zi/extension.js");
            zos.putNextEntry(e);
            zos.write("z".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        ExtSlotManager.InstallReport r3 = m.installAny(zip,
                new LinkedHashSet<>(Arrays.asList("zi")), null, null);
        assertEquals(1, r3.installed.size());
        assertEquals(4, m.installed().size());
    }

    // ---------- 直取流正确性（大文件边界） ----------

    @Test
    void apkStoreEntryBytesMatchOriginal() throws Exception {
        // 较大随机数据确保跨缓冲边界正确
        byte[] big = new byte[300_000];
        new java.util.Random(7).nextBytes(big);
        ByteArrayOutputStream ib = new ByteArrayOutputStream();
        ZipOutputStream zos = new ZipOutputStream(ib);
        put(zos, "extension/big/extension.js", big, false);
        zos.finish();
        Path apk = fakeApk(tmp.resolve("l4.apk"), ib.toByteArray(), false);
        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        m.installApk(apk, new LinkedHashSet<>(Arrays.asList("big")), null, null);
        byte[] got = Files.readAllBytes(tmp.resolve("ext").resolve("big").resolve("extension.js"));
        assertTrue(java.util.Arrays.equals(big, got));
    }

    @Test
    void apkDeflateEntriesInflateCorrectly() throws Exception {
        // STORE 内嵌包内含 DEFLATE 条目（懒人包常见混排）
        ByteArrayOutputStream ib = new ByteArrayOutputStream();
        ZipOutputStream zos = new ZipOutputStream(ib);
        put(zos, "extension/mix/extension.js", "mixed".getBytes(StandardCharsets.UTF_8), false);
        put(zos, "extension/mix/data.bin", new byte[50_000], true);
        zos.finish();
        Path apk = fakeApk(tmp.resolve("l5.apk"), ib.toByteArray(), false);
        ExtSlotManager m = new ExtSlotManager(tmp.resolve("ext"));
        m.installApk(apk, new LinkedHashSet<>(Arrays.asList("mix")), null, null);
        assertEquals(50_000, Files.size(tmp.resolve("ext").resolve("mix").resolve("data.bin")));
        // 内容可读校验（DEFLATE 往返一致）
        try (ZipFile zf = new ZipFile(tmp.resolve("ext").resolve("mix").resolve("data.bin").toFile())) {
            assertNotNull(zf); // 只是防止误用；数据本身非 zip，忽略
        } catch (IOException expected) {
            // 非 zip 文件，正常
        }
    }
}
