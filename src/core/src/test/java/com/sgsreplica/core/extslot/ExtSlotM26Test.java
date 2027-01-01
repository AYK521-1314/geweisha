package com.sgsreplica.core.extslot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** M26：设置预设 base64 JSON 解码合入、三源预设探测、UI 扩展默认启用、ZIP64 中央目录。 */
class ExtSlotM26Test {
    @TempDir
    Path tmp;

    private static byte[] presetBytes(Map<String, Object> obj) {
        String json = PresetConfig.MiniJson.stringify(obj);
        return Base64.getEncoder().encode(json.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, Object> samplePreset() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("noname_inited", "1");
        root.put("noname_0.9_key", "device-online-key");
        root.put("noname_0.9_extensions", "[\"手杀ui\",\"十周年UI\",\"皮肤切换\"]");
        root.put("noname_0.9_keybind_skill_1", "q");
        root.put("noname_0.9_keybind_skill_2", "w");
        root.put("noname_0.9_hotkey_confirm", "Space");
        root.put("noname_0.9_start_screen", "identity");
        root.put("noname_0.9_theme_ui", "手杀样式");
        root.put("noname_0.9_volume", "0.75");
        return root;
    }

    @Test
    void decodeBase64Utf8PresetAndKeybindings() throws Exception {
        byte[] raw = presetBytes(samplePreset());
        PresetConfig.Decoded d = PresetConfig.decode(raw);
        assertEquals("base64", d.format);
        assertEquals(samplePreset().size(), d.flat.size());
        assertEquals("q", d.flat.get("noname_0.9_keybind_skill_1"));
        assertEquals("手杀样式", d.flat.get("noname_0.9_theme_ui"));
        assertTrue(d.extensions.contains("手杀ui"));
        assertTrue(d.extensions.contains("十周年UI"));
        assertTrue(d.keybindKeys.contains("noname_0.9_keybind_skill_1"));
        assertTrue(d.keybindKeys.contains("noname_0.9_hotkey_confirm"));
        assertTrue(d.toJson().contains("\"keybindCount\":3"));
    }

    @Test
    void decodeDbFormatPreset() throws Exception {
        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("keybind_skill_1", "e");
        cfg.put("extensions", "[\"皮肤切换\"]");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("history", "[]");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("config", cfg);
        root.put("data", data);
        PresetConfig.Decoded d = PresetConfig.decode(presetBytes(root));
        assertEquals("base64+db", d.format);
        assertEquals("e", d.flat.get("noname_0.9_keybind_skill_1"));
        assertTrue(d.extensions.contains("皮肤切换"));
    }

    @Test
    void mergeIntoLibConfigPreservesDeviceKeysAndKeyOrder() throws Exception {
        Path noname = tmp.resolve("noname");
        Files.createDirectories(noname.resolve("extension/手杀ui"));
        Files.write(noname.resolve("extension/手杀ui/extension.js"), "game.import('extension',()=>{})".getBytes(StandardCharsets.UTF_8));
        Files.createDirectories(noname.resolve("extension/皮肤切换"));
        Files.write(noname.resolve("extension/皮肤切换/extension.js"), "game.import('extension',()=>{})".getBytes(StandardCharsets.UTF_8));
        Files.write(noname.resolve("lib.config"), "{\"noname_inited\":\"1\",\"noname_0.9_key\":\"my-own-key\",\"noname_0.9_volume\":\"0.2\"}"
                .getBytes(StandardCharsets.UTF_8));
        Files.write(noname.resolve("lib.config.extensions"), "皮肤切换\n".getBytes(StandardCharsets.UTF_8));

        PresetConfig.Decoded d = PresetConfig.decode(presetBytes(samplePreset()));
        int keys = PresetConfig.mergeInto(noname, d, PresetConfig.readEnabledExtensions(noname));
        assertTrue(keys >= 9);

        String cfg = new String(Files.readAllBytes(noname.resolve("lib.config")), StandardCharsets.UTF_8);
        // 键位逐键落到原位置
        assertTrue(cfg.contains("\"noname_0.9_keybind_skill_1\":\"q\""));
        assertTrue(cfg.contains("\"noname_0.9_keybind_skill_2\":\"w\""));
        assertTrue(cfg.contains("\"noname_0.9_hotkey_confirm\":\"Space\""));
        assertTrue(cfg.contains("\"noname_0.9_start_screen\":\"identity\""));
        assertTrue(cfg.contains("\"noname_0.9_theme_ui\":\"手杀样式\""));
        // 设备身份键不被覆盖
        assertTrue(cfg.contains("\"noname_0.9_key\":\"my-own-key\""));
        // 启用列表 = 预设 ∪ 本地
        String list = new String(Files.readAllBytes(noname.resolve("lib.config.extensions")), StandardCharsets.UTF_8);
        assertTrue(list.contains("手杀ui"));
        assertTrue(list.contains("皮肤切换"));
        assertFalse(list.contains("十周年UI"), "未落盘的扩展不写入启用列表");
    }

    @Test
    void invalidPresetRejected() {
        assertThrows(ExtSlotException.class, () -> PresetConfig.decode(new byte[0]));
        assertThrows(ExtSlotException.class, () -> PresetConfig.decode("not-base64!!!".getBytes(StandardCharsets.UTF_8)));
        assertThrows(ExtSlotException.class, () -> PresetConfig.decode("[1,2,3]".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void presetNameDetection() {
        assertTrue(PresetConfig.isPresetName("无名杀 - 数据 - by夜雨触花开"));
        assertTrue(PresetConfig.isPresetName("assets/无名杀 - 数据 - 2026/12/30 10:00:00"));
        assertFalse(PresetConfig.isPresetName("extension.js"));
    }

    @Test
    void zipPresetAutoDetectAndApply() throws Exception {
        Path zip = tmp.resolve("29G-style.zip");
        Map<String, Object> obj = samplePreset();
        byte[] preset = presetBytes(obj);
        try (OutputStream os = Files.newOutputStream(zip); ZipOutputStream zos = new ZipOutputStream(os)) {
            put(zos, "30G手杀懒人包/无名杀 - 数据 - by夜雨触花开", preset);
            put(zos, "30G手杀懒人包/extension/手杀ui/extension.js", "game.import('extension',()=>{})".getBytes(StandardCharsets.UTF_8));
            put(zos, "30G手杀懒人包/extension/手杀ui/image/a.png", new byte[128]);
            put(zos, "game/noname.js", "ignored".getBytes(StandardCharsets.UTF_8));
        }
        String entry = ExtSlotManager.findPresetInZip(zip);
        assertNotNull(entry);
        assertTrue(entry.contains("无名杀 - 数据"));
        assertFalse(entry.contains("noname.js"));

        ExtSlotManager mgr = new ExtSlotManager(tmp.resolve("noname/extension"));
        mgr.setAutoEnableUiExtensions(true);
        byte[] read = ExtSlotManager.readPresetFromZip(zip, entry);
        assertTrue(Arrays.equals(preset, read));
        PresetConfig.Decoded d = mgr.applyPresetBytes(read, "29G-style.zip");
        assertEquals(3, d.extensions.size());
        assertTrue(mgr.lastPresetJson().contains("\"keys\""));

        ExtSlotManager.ProbeResult pr = mgr.probe(zip);
        assertTrue(pr.hasExtensionSection);
        assertEquals("30G手杀懒人包/", pr.prefix);
        ExtSlotManager.InstallReport rep = mgr.install(zip, java.util.Collections.singleton("手杀ui"), null, null);
        assertTrue(rep.failed.isEmpty(), rep.failed.toString());
        assertTrue(mgr.findEntry("手杀ui").enabled, "M26 UI 扩展默认启用");
        assertFalse(Files.exists(tmp.resolve("noname/extension/game")), "主体段不落盘");
        assertFalse(Files.exists(tmp.resolve("noname/extension/.tmp_手杀ui")), "无临时目录残留");
    }

    @Test
    void apkNestedPresetDetectAndAutoEnable() throws Exception {
        Path apk = tmp.resolve("yeyu-lazy.apk");
        byte[] preset = presetBytes(samplePreset());
        Path inner = tmp.resolve("noname-decade.zip");
        try (OutputStream os = Files.newOutputStream(inner); ZipOutputStream zos = new ZipOutputStream(os)) {
            zos.setMethod(ZipOutputStream.STORED);
            putStored(zos, "无名杀 - 数据 - by夜雨触花开", preset);
            putStored(zos, "extension/手杀ui/extension.js", "game.import('extension',()=>{})".getBytes(StandardCharsets.UTF_8));
            putStored(zos, "extension/皮肤切换/extension.js", "game.import('extension',()=>{})".getBytes(StandardCharsets.UTF_8));
            putStored(zos, "game/noname.js", "body".getBytes(StandardCharsets.UTF_8));
        }
        try (OutputStream os = Files.newOutputStream(apk); ZipOutputStream zos = new ZipOutputStream(os)) {
            zos.setMethod(ZipOutputStream.STORED);
            putStored(zos, "AndroidManifest.xml", "<manifest/>".getBytes(StandardCharsets.UTF_8));
            putStored(zos, "assets/noname-decade.zip", Files.readAllBytes(inner));
        }
        String presetEntry = ExtSlotManager.findPresetInApk(apk);
        assertTrue(presetEntry.contains("无名杀 - 数据"));

        ExtSlotManager mgr = new ExtSlotManager(tmp.resolve("noname/extension"));
        mgr.setAutoEnableUiExtensions(true);
        PresetConfig.Decoded d = mgr.applyPresetBytes(ExtSlotManager.readPresetFromApk(apk, presetEntry), apk.getFileName().toString());
        assertEquals(3, d.extensions.size());

        ExtSlotManager.ProbeResult pr = mgr.probeApk(apk);
        assertTrue(pr.items.stream().anyMatch(x -> x.name.equals("手杀ui")));
        ExtSlotManager.InstallReport rep = mgr.installApk(apk, java.util.Collections.singleton("手杀ui"), null, null);
        assertTrue(rep.failed.isEmpty(), rep.failed.toString());
        assertTrue(mgr.findEntry("手杀ui").enabled);
        assertFalse(Files.exists(tmp.resolve("noname/extension/game")));
    }

    @Test
    void zip64CentralDirectoryParsed() throws Exception {
        // 构造带 ZIP64 EOCD + ZIP64 扩展字段的最小合法包（验证大包解析路径不溢出）
        Path zip = tmp.resolve("zip64.zip");
        byte[] content = "game.import('extension',()=>{})".getBytes(StandardCharsets.UTF_8);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(content);
        byte[] entryName = "extension/手杀ui/extension.js".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream cd = new ByteArrayOutputStream();
        writeU32(cd, 0x02014b50L); // CDH
        writeU16(cd, 45);          // version made by
        writeU16(cd, 45);          // version needed
        writeU16(cd, 0x0800);      // UTF-8
        writeU16(cd, 0);           // STORE
        writeU16(cd, 0); writeU16(cd, 0);
        writeU32(cd, crc.getValue());
        writeU32(cd, 0xFFFFFFFFL); // ZIP64 comp size
        writeU32(cd, 0xFFFFFFFFL); // ZIP64 uncomp size
        writeU16(cd, entryName.length);
        writeU16(cd, 28);          // ZIP64 extra (4 头 + 24 数据)
        writeU16(cd, 0);
        writeU16(cd, 0); writeU16(cd, 0); writeU32(cd, 0);
        writeU32(cd, 0xFFFFFFFFL); // ZIP64 local offset
        cd.write(entryName);
        writeU16(cd, 0x0001); writeU16(cd, 24);
        writeU64(cd, content.length);
        writeU64(cd, content.length);
        writeU64(cd, 0L);          // local header offset

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeU32(out, 0x04034b50L);
        writeU16(out, 45); writeU16(out, 0x0800); writeU16(out, 0);
        writeU16(out, 0); writeU16(out, 0);
        writeU32(out, crc.getValue()); writeU32(out, content.length); writeU32(out, content.length);
        writeU16(out, entryName.length); writeU16(out, 0);
        out.write(entryName);
        out.write(content);
        int cdOffset = out.size();
        byte[] cdBytes = cd.toByteArray();
        out.write(cdBytes);
        int z64Eocd = out.size();
        writeU32(out, 0x06064b50L);
        writeU64(out, 44);
        writeU16(out, 45); writeU16(out, 45);
        writeU32(out, 0); writeU32(out, 0);
        writeU64(out, 1); writeU64(out, 1);
        writeU64(out, cdBytes.length); writeU64(out, cdOffset);
        writeU32(out, 0x07064b50L);
        writeU32(out, 0); writeU64(out, z64Eocd); writeU32(out, 1);
        writeU32(out, 0x06054b50L);
        writeU16(out, 0); writeU16(out, 0);
        writeU16(out, 0xFFFF); writeU16(out, 0xFFFF);
        writeU32(out, 0xFFFFFFFFL); writeU32(out, 0xFFFFFFFFL);
        writeU16(out, 0);
        Files.write(zip, out.toByteArray());

        ExtSlotManager mgr = new ExtSlotManager(tmp.resolve("noname/extension"));
        ExtSlotManager.ProbeResult pr = mgr.probe(zip);
        assertEquals(1, pr.items.size());
        assertEquals("手杀ui", pr.items.get(0).name);
        assertEquals(content.length, pr.items.get(0).bytes);
    }

    private static void put(ZipOutputStream zos, String name, byte[] data) throws IOException {
        ZipEntry ze = new ZipEntry(name);
        zos.putNextEntry(ze);
        zos.write(data);
        zos.closeEntry();
    }

    private static void putStored(ZipOutputStream zos, String name, byte[] data) throws IOException {
        ZipEntry ze = new ZipEntry(name);
        ze.setMethod(ZipEntry.STORED);
        ze.setSize(data.length);
        ze.setCompressedSize(data.length);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(data);
        ze.setCrc(crc.getValue());
        zos.putNextEntry(ze);
        zos.write(data);
        zos.closeEntry();
    }

    private static void writeU16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF); o.write((v >> 8) & 0xFF);
    }

    private static void writeU32(ByteArrayOutputStream o, long v) {
        for (int i = 0; i < 4; i++) o.write((int) ((v >> (8 * i)) & 0xFF));
    }

    private static void writeU64(ByteArrayOutputStream o, long v) {
        for (int i = 0; i < 8; i++) o.write((int) ((v >> (8 * i)) & 0xFF));
    }
}
