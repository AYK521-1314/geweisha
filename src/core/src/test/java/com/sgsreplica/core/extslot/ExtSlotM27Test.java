package com.sgsreplica.core.extslot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** M27：房间扩展一致性比对、默认联机地址预填与扩展版本识别。 */
class ExtSlotM27Test {
    @TempDir
    Path tmp;

    @Test
    void classifyCosmeticVsGameplay() {
        assertEquals("cosmetic", ExtensionCompat.classify("手杀ui"));
        assertEquals("cosmetic", ExtensionCompat.classify("十周年皮肤包"));
        assertEquals("cosmetic", ExtensionCompat.classify("语音包"));
        assertEquals("cosmetic", ExtensionCompat.classify("decadeUI"));
        assertEquals("gameplay", ExtensionCompat.classify("手杀武将扩展"));
        assertEquals("gameplay", ExtensionCompat.classify("新卡牌包"));
    }

    @Test
    void cosmeticOnlyDifferenceDoesNotWarn() {
        List<ExtensionCompat.Item> local = Arrays.asList(
                new ExtensionCompat.Item("手杀ui", "1.0", "cosmetic"),
                new ExtensionCompat.Item("标准武将", "1.0", "gameplay"));
        List<ExtensionCompat.Item> remote = Arrays.asList(
                new ExtensionCompat.Item("语音包", "2.0", "cosmetic"),
                new ExtensionCompat.Item("标准武将", "1.0", "gameplay"));
        ExtensionCompat.Diff d = ExtensionCompat.diff(local, remote);
        assertFalse(d.warn);
        assertEquals("", d.message());
        assertEquals(2, d.ignoredCosmetic.size());
    }

    @Test
    void gameplayDifferenceWarnsAndListsDiff() {
        List<ExtensionCompat.Item> local = Arrays.asList(
                new ExtensionCompat.Item("标准武将", "1.0", "gameplay"),
                new ExtensionCompat.Item("手杀ui", "1.0", "cosmetic"));
        List<ExtensionCompat.Item> remote = Arrays.asList(
                new ExtensionCompat.Item("标准武将", "2.0", "gameplay"),
                new ExtensionCompat.Item("新武将包", "3.1", "gameplay"),
                new ExtensionCompat.Item("语音包", "1.0", "cosmetic"));
        ExtensionCompat.Diff d = ExtensionCompat.diff(local, remote);
        assertTrue(d.warn);
        assertEquals(1, d.versionMismatch.size());
        assertEquals(1, d.onlyRemote.size());
        assertEquals("新武将包@3.1", d.onlyRemote.get(0).toString());
        String msg = d.message();
        assertTrue(msg.contains("双方扩展不同，武将可能无法互选"));
        assertTrue(msg.contains("新武将包@3.1"));
        assertTrue(msg.contains("标准武将（本地 1.0 / 对方 2.0）"));
        assertTrue(d.toJson().contains("\"warn\":true"));
    }

    @Test
    void versionFromExtensionJsAndRosterRoundtrip() throws Exception {
        Path ext = tmp.resolve("extension").resolve("新武将包");
        Files.createDirectories(ext);
        Files.write(ext.resolve("extension.js"),
                ("game.import('extension',{name:'新武将包',version:'3.1.4'},()=>{})")
                        .getBytes(StandardCharsets.UTF_8));
        assertEquals("3.1.4", ExtensionCompat.versionOf(ext, "abcdef1234567890"));
        assertEquals("sha:abcdef12", ExtensionCompat.versionOf(tmp.resolve("extension").resolve("不存在"), "abcdef1234567890"));

        ExtSlotManager mgr = new ExtSlotManager(tmp.resolve("extension"));
        ExtSlotManager.Entry e = new ExtSlotManager.Entry();
        e.name = "新武将包";
        e.sha = "abcdef1234567890";
        e.enabled = true;
        // 借助索引落盘 + 重载构造已启用条目
        Files.write(tmp.resolve("extension").resolve(".index.json"),
                ("{\"extensions\":[" + e.toJson() + "]}").getBytes(StandardCharsets.UTF_8));
        ExtSlotManager loaded = new ExtSlotManager(tmp.resolve("extension"));
        String roster = ExtensionCompat.buildLocalRosterJson(loaded);
        List<ExtensionCompat.Item> parsed = ExtensionCompat.parseRoster(roster);
        assertEquals(1, parsed.size());
        assertEquals("新武将包", parsed.get(0).name);
        assertEquals("3.1.4", parsed.get(0).version);
        assertEquals("gameplay", parsed.get(0).kind);
        assertEquals(Collections.emptyList(), ExtensionCompat.parseRoster("not-json"));
    }

    @Test
    void defaultOnlineServerPrefillDoesNotOverwriteUserChoice() throws Exception {
        Path noname = tmp.resolve("noname");
        PresetConfig.ensureOnlineDefaults(noname);
        String cfg = Files.readString(noname.resolve("lib.config"), StandardCharsets.UTF_8);
        assertTrue(cfg.contains(PresetConfig.DEFAULT_ONLINE_SERVER));
        assertTrue(cfg.contains("noname_0.9_last_ip"));
        assertTrue(cfg.contains("noname_0.9_hall_ip"));

        Files.writeString(noname.resolve("lib.config"),
                "{\"noname_0.9_last_ip\":\"wss://my-own-server.example\",\"noname_0.9_hall_ip\":\"wss://my-own-server.example\"}",
                StandardCharsets.UTF_8);
        PresetConfig.ensureOnlineDefaults(noname);
        String cfg2 = Files.readString(noname.resolve("lib.config"), StandardCharsets.UTF_8);
        assertTrue(cfg2.contains("wss://my-own-server.example"));
        assertFalse(cfg2.contains("noname-server-377465-6-1564448086.sh.run.tcloudbase.com"));
    }
}
