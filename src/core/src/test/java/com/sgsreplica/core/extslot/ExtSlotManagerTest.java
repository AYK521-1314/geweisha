package com.sgsreplica.core.extslot;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

/** V1 扩展插槽：探测 / 流式安装 / 启用 / 排序 / 覆盖回滚 / 删除 / 非法包与取消。 */
class ExtSlotManagerTest {

    private static Path makeZip(Path dir, String name, Map<String, String> entries) throws IOException {
        Path zip = dir.resolve(name);
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zip))) {
            for (Map.Entry<String, String> e : entries.entrySet()) {
                zos.putNextEntry(new ZipEntry(e.getKey()));
                if (!e.getKey().endsWith("/")) {
                    zos.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                }
                zos.closeEntry();
            }
        }
        return zip;
    }

    private static Map<String, String> pack(String prefix, String ext, int files, int size) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(prefix + "extension/" + ext + "/extension.js", "game.import('extension',function(){})");
        for (int i = 0; i < files; i++) {
            m.put(prefix + "extension/" + ext + "/image/a" + i + ".txt", "x".repeat(size));
        }
        return m;
    }

    @Test
    void probeNestedPackageAndListExtensions(@TempDir Path tmp) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("30G手杀懒人包/extension/十周年UI/extension.js", "ext");
        entries.put("30G手杀懒人包/extension/十周年UI/image/a.txt", "12345");
        entries.put("30G手杀懒人包/extension/皮肤切换/extension.js", "ext");
        entries.put("30G手杀懒人包/extension/皮肤切换/audio/b.txt", "1");
        entries.put("30G手杀懒人包/game/other.txt", "主体目录应跳过");
        Path zip = makeZip(tmp, "lazy.zip", entries);

        Path root = tmp.resolve("root/extension");
        ExtSlotManager m = new ExtSlotManager(root);
        ExtSlotManager.ProbeResult pr = m.probe(zip);
        assertEquals("30G手杀懒人包/", pr.prefix);
        assertEquals(2, pr.items.size());
        // 按体积降序：十周年UI 居前
        assertEquals("十周年UI", pr.items.get(0).name);
        assertEquals(2, pr.items.get(0).files);
        assertEquals(8, pr.items.get(0).bytes);
        assertTrue(pr.items.get(0).hasEntry);
        assertFalse(pr.items.get(0).installed);
        assertEquals("皮肤切换", pr.items.get(1).name);
        assertEquals(2, pr.items.get(1).files);
    }

    @Test
    void rejectsNonExtensionZipWithoutWriting(@TempDir Path tmp) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("game/extension.js", "not a pack");
        entries.put("image/a.png", "x");
        Path zip = makeZip(tmp, "plain.zip", entries);
        Path root = tmp.resolve("root/extension");
        ExtSlotManager m = new ExtSlotManager(root);
        ExtSlotException ex = assertThrows(ExtSlotException.class, () -> m.probe(zip));
        assertTrue(ex.getMessage().contains("不是无名杀扩展包"));
        assertEquals(0, Files.list(root).count(), "不应写任何文件");
    }

    @Test
    void installOnlySelectedAndAtomicNoTmpLeft(@TempDir Path tmp) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.putAll(pack("", "十周年UI", 5, 100));
        entries.putAll(pack("", "皮肤切换", 2, 10));
        entries.put("extension/只有文件/readme.txt", "not an extension");
        entries.put("game/main.txt", "skip");
        Path zip = makeZip(tmp, "pkg.zip", entries);

        Path root = tmp.resolve("root/extension");
        ExtSlotManager m = new ExtSlotManager(root);
        List<String> progress = new java.util.ArrayList<>();
        ExtSlotManager.InstallReport rep = m.install(zip, Set.of("皮肤切换"),
                (name, done, total, df, tf) -> progress.add(name + ":" + df + "/" + tf), new AtomicBoolean(false));
        assertTrue(rep.failed.isEmpty(), rep.failed.toString());
        assertEquals(List.of("皮肤切换"), rep.installed);
        assertTrue(Files.exists(root.resolve("皮肤切换/extension.js")));
        assertTrue(Files.exists(root.resolve("皮肤切换/audio/b.txt")) || Files.list(root.resolve("皮肤切换")).count() > 0);
        assertFalse(Files.exists(root.resolve("十周年UI")), "未勾选不落盘");
        assertFalse(Files.exists(root.resolve("game")), "主体目录不落盘");
        assertEquals(0, Files.list(root).filter(p -> p.getFileName().toString().startsWith(".tmp_")).count(),
                "无 .tmp_ 残留");
        assertFalse(progress.isEmpty());

        ExtSlotManager.Entry e = m.findEntry("皮肤切换");
        assertNotNull(e);
        assertFalse(e.enabled, "安装后不自动启用");
        assertTrue(e.files > 0);
        assertEquals(1, m.installed().size());
    }

    @Test
    void enableWritesLibConfigAndReorder(@TempDir Path tmp) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.putAll(pack("", "A", 1, 10));
        entries.putAll(pack("", "B", 1, 10));
        Path zip = makeZip(tmp, "two.zip", entries);
        Path base = tmp.resolve("noname");
        Path root = base.resolve("extension");
        ExtSlotManager m = new ExtSlotManager(root);
        m.install(zip, Set.of("A", "B"), null, new AtomicBoolean(false));
        assertTrue(m.setEnabled("A", true));
        assertTrue(m.setEnabled("B", true));
        Path cfg = base.resolve("lib.config.extensions");
        assertTrue(Files.exists(cfg), "写 lib.config.extensions");
        List<String> enabled = Files.readAllLines(cfg);
        assertTrue(enabled.contains("A") && enabled.contains("B"));
        // 上移 B：启用顺序随之变化
        assertTrue(m.move("B", -1));
        List<ExtSlotManager.Entry> list = m.installed();
        assertEquals("B", list.get(0).name);
        assertEquals("B", Files.readAllLines(cfg).get(0));
        assertTrue(m.setEnabled("A", false));
        assertEquals(List.of("B"), Files.readAllLines(cfg));
    }

    @Test
    void overwriteBacksUpAndCanRollbackAndUninstall(@TempDir Path tmp) throws IOException {
        Path root = tmp.resolve("root/extension");
        ExtSlotManager m = new ExtSlotManager(root);
        Map<String, String> v1 = pack("", "皮肤切换", 1, 10);
        Path z1 = makeZip(tmp, "v1.zip", v1);
        m.install(z1, Set.of("皮肤切换"), null, new AtomicBoolean(false));
        assertEquals("x".repeat(10), Files.readString(root.resolve("皮肤切换/image/a0.txt")));

        Map<String, String> v2 = new LinkedHashMap<>();
        v2.put("extension/皮肤切换/extension.js", "ext v2");
        v2.put("extension/皮肤切换/image/a0.txt", "y".repeat(20));
        Path z2 = makeZip(tmp, "v2.zip", v2);
        m.install(z2, Set.of("皮肤切换"), null, new AtomicBoolean(false));
        assertEquals("y".repeat(20), Files.readString(root.resolve("皮肤切换/image/a0.txt")));
        assertTrue(m.canRollback("皮肤切换"));

        assertTrue(m.rollback("皮肤切换"));
        assertEquals("x".repeat(10), Files.readString(root.resolve("皮肤切换/image/a0.txt")), "回滚恢复上一版");
        assertFalse(Files.exists(root.resolve(".bak_皮肤切换")));

        assertTrue(m.uninstall("皮肤切换"));
        assertFalse(Files.exists(root.resolve("皮肤切换")));
        assertTrue(m.installed().isEmpty());
    }

    @Test
    void zipSlipEntriesAreRejected(@TempDir Path tmp) throws IOException {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("extension/evil/extension.js", "ext");
        entries.put("extension/evil/../../escape.txt", "bad");
        Path zip = makeZip(tmp, "evil.zip", entries);
        Path root = tmp.resolve("root/extension");
        ExtSlotManager m = new ExtSlotManager(root);
        ExtSlotManager.InstallReport rep = m.install(zip, Set.of("evil"), null, new AtomicBoolean(false));
        assertEquals(List.of("evil"), rep.installed);
        assertFalse(rep.skipped.isEmpty(), "非法路径应记录跳过");
        assertFalse(Files.exists(tmp.resolve("root/escape.txt")));
        assertFalse(Files.exists(root.resolve("escape.txt")));
    }

    @Test
    void cancelLeavesNoPartialDirectory(@TempDir Path tmp) throws IOException {
        Map<String, String> entries = pack("", "大包", 20, 512);
        Path zip = makeZip(tmp, "big.zip", entries);
        Path root = tmp.resolve("root/extension");
        ExtSlotManager m = new ExtSlotManager(root);
        AtomicBoolean cancel = new AtomicBoolean(false);
        ExtSlotManager.InstallReport rep = m.install(zip, Set.of("大包"), (name, done, total, df, tf) -> {
            if (df >= 2) {
                cancel.set(true);
            }
        }, cancel);
        assertTrue(rep.cancelled);
        assertFalse(Files.exists(root.resolve("大包")));
        assertEquals(0, Files.list(root).filter(p -> p.getFileName().toString().startsWith(".tmp_")).count());
    }

    @Test
    void indexPersistsAcrossReload(@TempDir Path tmp) throws IOException {
        Map<String, String> entries = pack("", "持久", 1, 5);
        Path zip = makeZip(tmp, "p.zip", entries);
        Path root = tmp.resolve("root/extension");
        ExtSlotManager m = new ExtSlotManager(root);
        m.install(zip, Set.of("持久"), null, new AtomicBoolean(false));
        m.setEnabled("持久", true);

        ExtSlotManager m2 = new ExtSlotManager(root);
        assertEquals(1, m2.installed().size());
        assertTrue(m2.findEntry("持久").enabled);
        assertTrue(m2.listJson().contains("\"enabled\":true"));
        assertTrue(m2.statusJson().contains("\"installed\":1"));
    }
}
