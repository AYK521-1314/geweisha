package com.sgsreplica.core.extslot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * M27：房间扩展一致性提示（联动 M26 导入器）。
 *
 * <p>依据无名杀联机约束：双方「武将 / 卡牌 / 规则」扩展不一致会导致选将或结算报错；
 * 皮肤 / 语音 / UI 类不一致不影响对局，仅提示差异但不拦截、不阻断建房或加入。
 * 本类只做清单比对，不修改任何扩展文件或对局协议。
 */
public final class ExtensionCompat {
    private static final Pattern VERSION_JS = Pattern.compile(
            "(?:@version|version\\s*[:=])\\s*[\"']?([0-9A-Za-z_\\-.+]{1,32})");
    private static final Pattern VERSION_IMPORT = Pattern.compile(
            "game\\.import\\s*\\(\\s*[\"']extension[\"']\\s*,\\s*\\{[\\s\\S]{0,1200}?version\\s*:\\s*[\"']([^\"']{1,64})[\"']");

    private ExtensionCompat() {
    }

    /** 一条扩展清单项（名称 + 版本 + 类别）。 */
    public static class Item {
        public final String name;
        public final String version;
        public final String kind; // "gameplay" | "cosmetic"

        public Item(String name, String version, String kind) {
            this.name = name;
            this.version = version == null ? "" : version;
            this.kind = "cosmetic".equals(kind) ? "cosmetic" : "gameplay";
        }

        public String toJson() {
            return "{\"name\":\"" + ExtSlotManager.J.esc(name)
                    + "\",\"version\":\"" + ExtSlotManager.J.esc(version)
                    + "\",\"kind\":\"" + kind + "\"}";
        }

        @Override
        public String toString() {
            return name + (version.isEmpty() ? "" : "@" + version);
        }
    }

    /** 比对结果。 */
    public static final class Diff {
        public final List<Item> onlyLocal = new ArrayList<>();
        public final List<Item> onlyRemote = new ArrayList<>();
        public final List<Item> versionMismatch = new ArrayList<>();
        public final List<Item> ignoredCosmetic = new ArrayList<>();
        public boolean warn;

        public String message() {
            if (!warn) {
                return "";
            }
            StringBuilder sb = new StringBuilder("双方扩展不同，武将可能无法互选");
            if (!onlyLocal.isEmpty()) {
                sb.append("\n仅本端有：").append(join(onlyLocal));
            }
            if (!onlyRemote.isEmpty()) {
                sb.append("\n仅对方有：").append(join(onlyRemote));
            }
            if (!versionMismatch.isEmpty()) {
                sb.append("\n版本不同：");
                for (int i = 0; i < versionMismatch.size(); i++) {
                    if (i > 0) sb.append("、");
                    Item it = versionMismatch.get(i);
                    String rv = (it instanceof VersionMismatchItem) ? ((VersionMismatchItem) it).remoteVersion : "未知";
                    sb.append(it.name).append("（本地 ").append(it.version).append(" / 对方 ")
                            .append(rv == null ? "未知" : rv).append("）");
                }
            }
            return sb.toString();
        }

        private static String join(List<Item> list) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) sb.append("、");
                sb.append(list.get(i).toString());
            }
            return sb.toString();
        }

        public String toJson() {
            StringBuilder sb = new StringBuilder(512);
            sb.append("{\"warn\":").append(warn)
                    .append(",\"message\":\"").append(ExtSlotManager.J.esc(message())).append('"')
                    .append(",\"onlyLocal\":").append(jsonList(onlyLocal))
                    .append(",\"onlyRemote\":").append(jsonList(onlyRemote))
                    .append(",\"versionMismatch\":").append(jsonList(versionMismatch))
                    .append(",\"ignoredCosmetic\":").append(jsonList(ignoredCosmetic))
                    .append('}');
            return sb.toString();
        }
    }

    /** 版本不同项，额外保留对方版本用于提示文案。 */
    public static final class VersionMismatchItem extends Item {
        public final String remoteVersion;

        VersionMismatchItem(String name, String localVersion, String remoteVersion) {
            super(name, localVersion, "gameplay");
            this.remoteVersion = remoteVersion;
        }
    }

    /** 皮肤 / 语音 / 音效 / UI 类视为不影响对局；其余按武将/卡牌/规则扩展处理。 */
    public static String classify(String name) {
        if (name == null) {
            return "gameplay";
        }
        String n = name.toLowerCase(Locale.ROOT);
        if (n.contains("皮肤") || n.contains("语音") || n.contains("音效") || n.contains("立绘")
                || n.contains("背景") || n.contains("主题") || n.contains("外观")
                || n.contains("skin") || n.contains("voice") || n.contains("audio")
                || n.contains("bgm") || n.contains("sound") || n.contains("theme")
                || n.endsWith("ui") || n.contains("_ui") || n.contains("-ui")
                || n.contains("decadeui") || n.contains("手杀ui") || n.contains("十周年ui")) {
            return "cosmetic";
        }
        return "gameplay";
    }

    /** 读取扩展版本：优先 extension.js 中的版本声明，其次索引 SHA 前 8 位。 */
    public static String versionOf(Path extDir, String fallbackSha) {
        Path js = extDir.resolve("extension.js");
        if (Files.isRegularFile(js)) {
            try {
                byte[] head = Files.readAllBytes(js);
                int len = Math.min(head.length, 96 * 1024);
                String src = new String(head, 0, len, StandardCharsets.UTF_8);
                Matcher m = VERSION_IMPORT.matcher(src);
                if (m.find()) return m.group(1).trim();
                m = VERSION_JS.matcher(src);
                if (m.find()) return m.group(1).trim();
            } catch (IOException ignored) {
                // 回落 SHA
            }
        }
        if (fallbackSha != null && fallbackSha.length() >= 8) {
            return "sha:" + fallbackSha.substring(0, 8);
        }
        return "unknown";
    }

    /** 生成本端已启用扩展清单 JSON（数组）。 */
    public static String buildLocalRosterJson(ExtSlotManager mgr) {
        List<Item> items = new ArrayList<>();
        for (ExtSlotManager.Entry e : mgr.enabledEntries()) {
            items.add(new Item(e.name, versionOf(mgr.root().resolve(e.name), e.sha), classify(e.name)));
        }
        return jsonList(items);
    }

    /** 解析房间对端清单 JSON（数组或 {"items":[...]}）。 */
    public static List<Item> parseRoster(String json) {
        List<Item> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) {
            return out;
        }
        try {
            Object root = PresetConfig.MiniJson.parse(json);
            if (root instanceof Map) {
                root = ((Map<?, ?>) root).get("items");
            }
            if (!(root instanceof List)) {
                return out;
            }
            for (Object o : (List<?>) root) {
                if (!(o instanceof Map)) continue;
                Map<?, ?> m = (Map<?, ?>) o;
                String name = String.valueOf(m.get("name") == null ? "" : m.get("name")).trim();
                if (name.isEmpty()) continue;
                String version = m.get("version") == null ? "" : String.valueOf(m.get("version"));
                String kind = m.get("kind") == null ? "" : String.valueOf(m.get("kind"));
                out.add(new Item(name, version, kind));
            }
        } catch (RuntimeException ignored) {
            // 无效清单按空处理，不阻断联机
        }
        return out;
    }

    /** 比对本端与对端清单；仅 gameplay 差异触发 warn。 */
    public static Diff diff(List<Item> local, List<Item> remote) {
        Diff d = new Diff();
        if (local == null || remote == null) {
            return d;
        }
        Map<String, Item> lm = new LinkedHashMap<>();
        Map<String, Item> rm = new LinkedHashMap<>();
        for (Item it : local) lm.put(it.name, it);
        for (Item it : remote) rm.put(it.name, it);

        for (Map.Entry<String, Item> e : lm.entrySet()) {
            Item r = rm.get(e.getKey());
            if (r == null) {
                addByKind(d, e.getValue(), d.onlyLocal, d.ignoredCosmetic);
            } else if ("gameplay".equals(e.getValue().kind) || "gameplay".equals(r.kind)) {
                if (!e.getValue().version.equals(r.version)) {
                    d.versionMismatch.add(new VersionMismatchItem(e.getKey(), e.getValue().version, r.version));
                    d.warn = true;
                }
            } else {
                d.ignoredCosmetic.add(e.getValue());
            }
        }
        for (Map.Entry<String, Item> e : rm.entrySet()) {
            if (!lm.containsKey(e.getKey())) {
                addByKind(d, e.getValue(), d.onlyRemote, d.ignoredCosmetic);
            }
        }
        return d;
    }

    private static void addByKind(Diff d, Item it, List<Item> target, List<Item> ignored) {
        if ("cosmetic".equals(it.kind)) {
            ignored.add(it);
        } else {
            target.add(it);
            d.warn = true;
        }
    }

    private static String jsonList(List<Item> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(items.get(i).toJson());
        }
        return sb.append(']').toString();
    }
}
