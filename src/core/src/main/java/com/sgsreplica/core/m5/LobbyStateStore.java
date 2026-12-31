package com.sgsreplica.core.m5;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** M5-1 离线状态本地落盘（UTF-8 简单 key=value 行格式），加载后 stateTrace 与保存前完全一致。 */
public final class LobbyStateStore {
    private LobbyStateStore() {}

    public static void save(Path file, LobbySimState s) {
        StringBuilder sb = new StringBuilder("# M5-1 offline lobby sim state\n");
        sb.append("seed=").append(s.seed).append('\n')
                .append("rngState=").append(s.rngState).append('\n')
                .append("dayIndex=").append(s.dayIndex).append('\n')
                .append("lastSignDay=").append(s.lastSignDay).append('\n')
                .append("totalLoginDays=").append(s.totalLoginDays).append('\n')
                .append("yuanbao=").append(s.yuanbao).append('\n')
                .append("bindYuan=").append(s.bindYuan).append('\n')
                .append("activityTicket=").append(s.activityTicket).append('\n')
                .append("activityOpen=").append(s.activityOpen).append('\n')
                .append("items=").append(joinMap(s.items)).append('\n')
                .append("claimedMilestones=").append(joinInts(s.claimedMilestones)).append('\n')
                .append("readNotices=").append(String.join(",", s.readNotices)).append('\n');
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("M5-1 状态落盘失败: " + e.getMessage(), e);
        }
    }

    public static LobbySimState load(Path file, long defaultSeed, int defaultDay) {
        if (!Files.isRegularFile(file)) return new LobbySimState(defaultSeed, defaultDay);
        Map<String, String> kv = new LinkedHashMap<>();
        try {
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq > 0) kv.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
        } catch (IOException e) {
            throw new IllegalStateException("M5-1 状态读取失败: " + e.getMessage(), e);
        }
        LobbySimState s = new LobbySimState(lng(kv, "seed", defaultSeed), num(kv, "dayIndex", defaultDay));
        s.rngState = lng(kv, "rngState", s.rngState);
        s.lastSignDay = num(kv, "lastSignDay", -1);
        s.totalLoginDays = num(kv, "totalLoginDays", 0);
        s.yuanbao = lng(kv, "yuanbao", 5000L);
        s.bindYuan = lng(kv, "bindYuan", 1000L);
        s.activityTicket = lng(kv, "activityTicket", 0L);
        s.activityOpen = Boolean.parseBoolean(kv.getOrDefault("activityOpen", "false"));
        loadMap(kv.getOrDefault("items", ""), s.items);
        for (String part : kv.getOrDefault("claimedMilestones", "").split(",")) {
            if (!part.isBlank()) s.claimedMilestones.add(Integer.parseInt(part.trim()));
        }
        for (String part : kv.getOrDefault("readNotices", "").split(",")) {
            if (!part.isBlank()) s.readNotices.add(part.trim());
        }
        return s;
    }

    private static long lng(Map<String, String> m, String k, long def) {
        try { return m.containsKey(k) ? Long.parseLong(m.get(k)) : def; } catch (
                NumberFormatException e) { return def; }
    }

    private static int num(Map<String, String> m, String k, int def) {
        try { return m.containsKey(k) ? Integer.parseInt(m.get(k)) : def; } catch (
                NumberFormatException e) { return def; }
    }

    private static String joinMap(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (var e : m.entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    private static String joinInts(java.util.Set<Integer> set) {
        StringBuilder sb = new StringBuilder();
        for (Integer v : set) { if (sb.length() > 0) sb.append(','); sb.append(v); }
        return sb.toString();
    }

    private static void loadMap(String raw, Map<String, Integer> out) {
        for (String entry : raw.split(";")) {
            if (entry.isBlank() || !entry.contains(":")) continue;
            String[] parts = entry.split(":", 2);
            out.merge(parts[0], Integer.parseInt(parts[1]), Integer::sum);
        }
    }
}
