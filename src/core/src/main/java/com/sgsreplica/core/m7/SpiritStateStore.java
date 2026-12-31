package com.sgsreplica.core.m7;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/** M7 状态本地落盘器（UTF-8 key=value 行格式），加载后 stateTrace() 与保存前逐字一致。 */
public final class SpiritStateStore {
    private SpiritStateStore() {}

    public static void save(Path file, SpiritState s) {
        StringBuilder sb = new StringBuilder("# M7 spirit offline state v1\n");
        put(sb, "seed", s.seed);
        put(sb, "rngState", s.rngState);
        put(sb, "dayIndex", s.dayIndex);
        put(sb, "periodId", s.periodId);
        put(sb, "nextUid", s.nextUid);
        put(sb, "nextEquipUid", s.nextEquipUid);
        put(sb, "yuanbao", s.yuanbao);
        put(sb, "gmVouchers", s.gmVouchers);
        put(sb, "gmMode", s.gmMode);
        put(sb, "gmSimRechargeFlow", s.gmSimRechargeFlow);
        put(sb, "ruyiLotus", s.ruyiLotus);
        put(sb, "huanlingValue", s.huanlingValue);
        put(sb, "totalHuanlingDraws", s.totalHuanlingDraws);
        put(sb, "totalRebirths", s.totalRebirths);
        put(sb, "spiritUpPity", s.spiritUpPity);
        put(sb, "shardUpPity", s.shardUpPity);
        put(sb, "rebirthPity", s.rebirthPity);
        put(sb, "rebirthToday", s.rebirthToday);
        put(sb, "activeSpiritUid", s.activeSpiritUid);
        put(sb, "gongxinSpiritUid", s.gongxinSpiritUid);
        put(sb, "forgeProficiency", s.forgeProficiency);
        put(sb, "forgeCriticalValue", s.forgeCriticalValue);
        put(sb, "maxUnlockedForgeQuality", s.maxUnlockedForgeQuality);
        put(sb, "totalForged", s.totalForged);
        put(sb, "totalDecomposed", s.totalDecomposed);
        put(sb, "criticalHits", s.criticalHits);
        put(sb, "homeLastProduceMinute", s.homeLastProduceMinute);
        put(sb, "pendingDevourToken", s.pendingDevourToken);
        put(sb, "devourInProgress", s.devourInProgress);
        put(sb, "devourCount", s.devourCount);
        put(sb, "materialLevelTreatedAsOneTotal", s.materialLevelTreatedAsOneTotal);
        put(sb, "lastDevourSummary", s.lastDevourSummary);
        put(sb, "lastAction", s.lastAction);
        put(sb, "items", encMap(s.items));
        put(sb, "dailyBought", encMap(s.dailyBought));
        put(sb, "cornLastMinute", encCorn(s.cornLastMinute));
        put(sb, "atlas", String.join(";", s.atlas));
        put(sb, "drawMilestones", String.join(";", s.drawMilestones));
        put(sb, "rebirthMilestones", String.join(";", s.rebirthMilestones));
        put(sb, "exchangedSpecific", String.join(";", s.exchangedSpecific));
        put(sb, "spiritCount", s.spirits.size());
        for (int i = 0; i < s.spirits.size(); i++) {
            put(sb, "spirit." + i, s.spirits.get(i).toRecord()
                    + "@" + s.cornLastMinute.getOrDefault(s.spirits.get(i).uid, 0L));
        }
        put(sb, "equipCount", s.equips.size());
        for (int i = 0; i < s.equips.size(); i++) {
            put(sb, "equip." + i, s.equips.get(i).toRecord());
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("M7 状态保存失败: " + e.getMessage(), e);
        }
    }

    public static SpiritState load(Path file, long defaultSeed, int defaultDay) {
        if (!Files.isRegularFile(file)) {
            return new SpiritState(defaultSeed, defaultDay, new TreeMap<>());
        }
        Map<String, String> kv = new TreeMap<>();
        try {
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq > 0) kv.put(line.substring(0, eq), line.substring(eq + 1));
            }
        } catch (IOException e) {
            throw new IllegalStateException("M7 状态读取失败: " + e.getMessage(), e);
        }
        SpiritState s = new SpiritState(lng(kv, "seed", defaultSeed), num(kv, "dayIndex", defaultDay),
                new TreeMap<>());
        s.rngState = lng(kv, "rngState", s.rngState);
        s.periodId = kv.getOrDefault("periodId", "P1");
        s.nextUid = num(kv, "nextUid", 1);
        s.nextEquipUid = num(kv, "nextEquipUid", 1);
        s.yuanbao = lng(kv, "yuanbao", 50000L);
        s.gmVouchers = lng(kv, "gmVouchers", 1280L);
        s.gmMode = Boolean.parseBoolean(kv.getOrDefault("gmMode", "true"));
        s.gmSimRechargeFlow = lng(kv, "gmSimRechargeFlow", 0L);
        s.ruyiLotus = lng(kv, "ruyiLotus", 0L);
        s.huanlingValue = num(kv, "huanlingValue", 0);
        s.totalHuanlingDraws = num(kv, "totalHuanlingDraws", 0);
        s.totalRebirths = num(kv, "totalRebirths", 0);
        s.spiritUpPity = num(kv, "spiritUpPity", 0);
        s.shardUpPity = num(kv, "shardUpPity", 0);
        s.rebirthPity = num(kv, "rebirthPity", 0);
        s.rebirthToday = num(kv, "rebirthToday", 0);
        s.activeSpiritUid = num(kv, "activeSpiritUid", 0);
        s.gongxinSpiritUid = num(kv, "gongxinSpiritUid", 0);
        s.forgeProficiency = num(kv, "forgeProficiency", 0);
        s.forgeCriticalValue = num(kv, "forgeCriticalValue", 0);
        s.maxUnlockedForgeQuality = num(kv, "maxUnlockedForgeQuality", 1);
        s.totalForged = num(kv, "totalForged", 0);
        s.totalDecomposed = num(kv, "totalDecomposed", 0);
        s.criticalHits = num(kv, "criticalHits", 0);
        s.homeLastProduceMinute = lng(kv, "homeLastProduceMinute", -1L);
        s.pendingDevourToken = kv.getOrDefault("pendingDevourToken", "");
        s.devourInProgress = Boolean.parseBoolean(kv.getOrDefault("devourInProgress", "false"));
        s.devourCount = num(kv, "devourCount", 0);
        s.materialLevelTreatedAsOneTotal = num(kv, "materialLevelTreatedAsOneTotal", 0);
        s.lastDevourSummary = kv.getOrDefault("lastDevourSummary", "");
        s.lastAction = kv.getOrDefault("lastAction", "");
        decMap(kv.getOrDefault("items", ""), s.items);
        decMap(kv.getOrDefault("dailyBought", ""), s.dailyBought);
        s.cornLastMinute.clear();
        for (String entry : kv.getOrDefault("cornLastMinute", "").split(";")) {
            if (entry.isBlank() || !entry.contains(":")) continue;
            String[] p = entry.split(":", 2);
            s.cornLastMinute.put(Integer.parseInt(p[0]), Long.parseLong(p[1]));
        }
        loadSet(kv.getOrDefault("atlas", ""), s.atlas);
        loadSet(kv.getOrDefault("drawMilestones", ""), s.drawMilestones);
        loadSet(kv.getOrDefault("rebirthMilestones", ""), s.rebirthMilestones);
        loadSet(kv.getOrDefault("exchangedSpecific", ""), s.exchangedSpecific);
        s.spirits.clear();
        int sc = num(kv, "spiritCount", 0);
        for (int i = 0; i < sc; i++) {
            String raw = kv.get("spirit." + i);
            if (raw == null) continue;
            String[] parts = raw.split("@", -1);
            SpiritInstance si = SpiritInstance.fromRecord(parts[0]);
            s.spirits.add(si);
            if (parts.length > 1 && Long.parseLong(parts[1]) != 0L) {
                s.cornLastMinute.put(si.uid, Long.parseLong(parts[1]));
            }
        }
        s.equips.clear();
        int ec = num(kv, "equipCount", 0);
        for (int i = 0; i < ec; i++) {
            String raw = kv.get("equip." + i);
            if (raw != null) s.equips.add(SpiritEquipment.fromRecord(raw));
        }
        return s;
    }

    private static void put(StringBuilder sb, String k, Object v) {
        sb.append(k).append('=').append(v).append('\n');
    }

    private static long lng(Map<String, String> m, String k, long def) {
        try { return m.containsKey(k) ? Long.parseLong(m.get(k)) : def; } catch (
                NumberFormatException e) { return def; }
    }

    private static int num(Map<String, String> m, String k, int def) {
        try { return m.containsKey(k) ? Integer.parseInt(m.get(k)) : def; } catch (
                NumberFormatException e) { return def; }
    }

    private static String encMap(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (var e : new TreeMap<>(m).entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    private static void decMap(String raw, Map<String, Integer> out) {
        out.clear();
        for (String entry : raw.split(";")) {
            int eq = entry.lastIndexOf('=');
            if (entry.isBlank() || eq <= 0) continue;
            String k = entry.substring(0, eq);
            String v = entry.substring(eq + 1);
            out.merge(k, Integer.parseInt(v), Integer::sum);
        }
    }

    private static String encCorn(Map<Integer, Long> m) {
        StringBuilder sb = new StringBuilder();
        for (var e : new TreeMap<>(m).entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    private static void loadSet(String raw, java.util.Set<String> out) {
        out.clear();
        for (String p : raw.split(";")) {
            if (!p.isBlank()) out.add(p);
        }
    }
}
