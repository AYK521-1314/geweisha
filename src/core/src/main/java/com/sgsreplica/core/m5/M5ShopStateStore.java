package com.sgsreplica.core.m5;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** M5ShopState 本地落盘与重载（UTF-8 key=value），重读后 stateTrace 与保存前完全一致。 */
public final class M5ShopStateStore {
    private M5ShopStateStore() {}

    public static void save(Path file, M5ShopState s) {
        StringBuilder sb = new StringBuilder("# M5-3 shop/ops offline state\n");
        line(sb, "seed", s.seed); line(sb, "rngState", s.rngState); line(sb, "dayIndex", s.dayIndex);
        line(sb, "yuanbao", s.yuanbao); line(sb, "bindYuan", s.bindYuan); line(sb, "douPoints", s.douPoints);
        line(sb, "gloryPoints", s.gloryPoints); line(sb, "activitySpend", s.activitySpend);
        line(sb, "simRechargeTotalYuan", s.simRechargeTotalYuan);
        line(sb, "bpExp", s.bpExp); line(sb, "upgradeCoupons", s.upgradeCoupons);
        line(sb, "monthCardExpireDay", s.monthCardExpireDay); line(sb, "monthCardLastClaimDay",
                s.monthCardLastClaimDay);
        line(sb, "playerLevel", s.playerLevel); line(sb, "pveRewardLeft", s.pveRewardLeft); line(sb,
                "pveTotalWins", s.pveTotalWins);
        line(sb, "practiceTimeSec", s.practiceTimeSec); line(sb, "pendingPracticeTimeSec", s.pendingPracticeTimeSec);
        line(sb, "practiceInGame", s.practiceInGame); line(sb, "practiceFirstRound", s.practiceFirstRound);
        line(sb, "practiceHandSwaps", s.practiceHandSwaps); line(sb, "playerWins", s.playerWins);
        line(sb, "rankPoints", s.rankPoints); line(sb, "taskProgress", s.taskProgress);
        line(sb, "guildResetDone", s.guildResetDone); line(sb, "goldTickets", s.goldTickets);
        line(sb, "items", mapStr(s.items)); line(sb, "dailyBought", mapStr(s.dailyBought));
        line(sb, "totalBought", mapStr(s.totalBought)); line(sb, "installmentPaid", mapStr(s.installmentPaid));
        line(sb, "installmentDone", join(s.installmentDone));
        line(sb, "bpClaimed", joinInts(s.bpClaimed)); line(sb, "bpExchangeDone", join(s.bpExchangeDone));
        line(sb, "beansShow", mapStr(s.beansShow)); line(sb, "monthExchangeDone", join(s.monthExchangeDone));
        line(sb, "practiceGenerals", String.join("|", s.practiceGenerals));
        line(sb, "pendingPracticeGenerals", String.join("|", s.pendingPracticeGenerals));
        line(sb, "jieFormActive", join(s.jieFormActive)); line(sb, "ownedGuildItems", join(s.ownedGuildItems));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) { throw new IllegalStateException("M5-3 状态落盘失败: " + e.getMessage(), e); }
    }

    private static void line(StringBuilder sb, String k, Object v) { sb.append(k).append('=').append(v).append(
            '\n'); }

    public static M5ShopState load(Path file, long defSeed, int defDay) {
        if (!Files.isRegularFile(file)) return new M5ShopState(defSeed, defDay);
        Map<String, String> m = new LinkedHashMap<>();
        try {
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String s = raw.trim();
                if (s.isEmpty() || s.startsWith("#")) continue;
                int eq = s.indexOf('=');
                if (eq > 0) m.put(s.substring(0, eq), s.substring(eq + 1));
            }
        } catch (IOException e) { throw new IllegalStateException("M5-3 状态读取失败: " + e.getMessage(), e); }
        M5ShopState s = new M5ShopState(lng(m, "seed", defSeed), num(m, "dayIndex", defDay));
        s.rngState = lng(m, "rngState", s.rngState); s.yuanbao = lng(m, "yuanbao", 0L); s.bindYuan = lng(m,
                "bindYuan", 0L);
        s.douPoints = lng(m, "douPoints", 0L); s.gloryPoints = lng(m, "gloryPoints", 0L);
        s.activitySpend = lng(m, "activitySpend", 0L); s.simRechargeTotalYuan = lng(m, "simRechargeTotalYuan", 0L);
        s.bpExp = num(m, "bpExp", 0); s.upgradeCoupons = num(m, "upgradeCoupons", 0);
        s.monthCardExpireDay = num(m, "monthCardExpireDay", -1); s.monthCardLastClaimDay = num(m,
                "monthCardLastClaimDay", -1);
        s.playerLevel = num(m, "playerLevel", 35); s.pveRewardLeft = num(m, "pveRewardLeft", 2);
        s.pveTotalWins = num(m, "pveTotalWins", 0); s.practiceTimeSec = num(m, "practiceTimeSec", 15);
        s.pendingPracticeTimeSec = num(m, "pendingPracticeTimeSec", 15);
        s.practiceInGame = bool(m, "practiceInGame"); s.practiceFirstRound = bool(m, "practiceFirstRound");
        s.practiceHandSwaps = num(m, "practiceHandSwaps", 0); s.playerWins = num(m, "playerWins", 0);
        s.rankPoints = num(m, "rankPoints", 1000); s.taskProgress = num(m, "taskProgress", 0);
        s.guildResetDone = bool(m, "guildResetDone"); s.goldTickets = num(m, "goldTickets", 0);
        loadMap(m.getOrDefault("items", ""), s.items); loadMap(m.getOrDefault("dailyBought", ""), s.dailyBought);
        loadMap(m.getOrDefault("totalBought", ""), s.totalBought);
        loadMap(m.getOrDefault("installmentPaid", ""), s.installmentPaid);
        loadSet(m.get("installmentDone"), s.installmentDone);
        s.bpClaimed.clear();
        for (String p : m.getOrDefault("bpClaimed", "").split(",")) if (!p.isBlank()) s.bpClaimed.add(
                Integer.parseInt(p));
        loadSet(m.get("bpExchangeDone"), s.bpExchangeDone);
        loadMap(m.getOrDefault("beansShow", ""), s.beansShow);
        loadSet(m.get("monthExchangeDone"), s.monthExchangeDone);
        s.practiceGenerals.clear(); s.practiceGenerals.addAll(splitPipe(m.get("practiceGenerals")));
        s.pendingPracticeGenerals.clear(); s.pendingPracticeGenerals.addAll(splitPipe(m.get(
                "pendingPracticeGenerals")));
        loadSet(m.get("jieFormActive"), s.jieFormActive); loadSet(m.get("ownedGuildItems"), s.ownedGuildItems);
        return s;
    }

    private static boolean bool(Map<String, String> m, String k) { return Boolean.parseBoolean(m.getOrDefault(k,
            "false")); }
    private static long lng(Map<String, String> m, String k, long d) {
        try { return m.containsKey(k) ? Long.parseLong(m.get(k)) : d; } catch (Exception e) { return d; }
    }
    private static int num(Map<String, String> m, String k, int d) { return (int) lng(m, k, d); }
    private static String mapStr(Map<String, Integer> mp) {
        StringBuilder sb = new StringBuilder();
        for (var e : new TreeMap<>(mp).entrySet()) { if (sb.length() > 0) sb.append(';'); sb.append(e.getKey(
                )).append(':').append(e.getValue()); }
        return sb.toString();
    }
    private static void loadMap(String raw, Map<String, Integer> out) {
        out.clear();
        for (String e : raw.split(";")) {
            if (e.isBlank() || !e.contains(":")) continue;
            String[] kv = e.split(":", 2); out.put(kv[0], Integer.parseInt(kv[1]));
        }
    }
    private static String join(java.util.Set<String> set) { return String.join(",", set); }
    private static String joinInts(java.util.Set<Integer> set) {
        StringBuilder sb = new StringBuilder();
        for (Integer i : set) { if (sb.length() > 0) sb.append(','); sb.append(i); }
        return sb.toString();
    }
    private static void loadSet(String raw, java.util.Set<String> out) {
        out.clear(); if (raw == null || raw.isBlank()) return;
        for (String s : raw.split(",")) if (!s.isBlank()) out.add(s.trim());
    }
    private static List<String> splitPipe(String s) {
        List<String> out = new java.util.ArrayList<>();
        if (s != null) for (String p : s.split("\\|")) if (!p.isBlank()) out.add(p);
        return out;
    }
}
