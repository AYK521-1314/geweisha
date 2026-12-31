package com.sgsreplica.core.m5;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** M5-2 状态本地落盘（UTF-8 key=value 行），重读后 stateTrace 与保存前完全一致。 */
public final class M52StateStore {
    private M52StateStore() {}

    public static void save(Path file, M52LotteryState s) {
        StringBuilder sb = new StringBuilder("# M5-2 offline lottery state\n");
        put(sb, "seed", s.seed);
        put(sb, "rngState", s.rngState);
        put(sb, "dayIndex", s.dayIndex);
        put(sb, "yuanbao", s.yuanbao);
        put(sb, "bindYuan", s.bindYuan);
        put(sb, "activityTicket", s.activityTicket);
        put(sb, "ruyiLian", s.ruyiLian);
        put(sb, "xuanhao", s.xuanhao);
        put(sb, "yuXi", s.yuXi);
        put(sb, "prayCount", s.prayCount);
        put(sb, "prayPity", s.prayPity);
        put(sb, "dailyBought", s.dailyBought);
        put(sb, "naxianDrawsToday", s.naxianDrawsToday);
        put(sb, "naxianDiscountUsedToday", s.naxianDiscountUsedToday);
        put(sb, "paintDrawTotal", s.paintDrawTotal);
        put(sb, "skinShards", s.skinShards);
        put(sb, "items", mapStr(s.items));
        put(sb, "ownedGenerals", String.join(",", s.ownedGenerals));
        put(sb, "naxianProgress", mapStr(s.naxianProgress));
        put(sb, "naxianSpecialTickets", mapStr(s.naxianSpecialTickets));
        put(sb, "naxianClaimed", String.join(",", s.naxianClaimed));
        sb.append("tubePool=").append(tubeSave(s)).append('\n');
        put(sb, "closedTubes", String.join(",", s.closedTubes));
        put(sb, "wheelJiyun", mapStr(s.wheelJiyun));
        put(sb, "wheelDraws", mapStr(s.wheelDraws));
        put(sb, "wheelClaimed", String.join(",", s.wheelClaimed));
        put(sb, "paintBoxClaimed", intsJoin(s.paintBoxClaimed));
        put(sb, "hiddenSkins", String.join("|", s.hiddenSkins));
        put(sb, "ownedSkins", String.join(",", s.ownedSkins));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("M5-2 状态落盘失败: " + e.getMessage(), e);
        }
    }

    private static StringBuilder put(StringBuilder sb, String k, Object v) {
        return sb.append(k).append('=').append(v).append('\n');
    }

    public static M52LotteryState load(Path file, long defSeed, int defDay) {
        if (!Files.isRegularFile(file)) return M52LotteryState.freshDefault(defSeed, defDay);
        Map<String, String> m = new LinkedHashMap<>();
        try {
            for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String line = raw.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq > 0) m.put(line.substring(0, eq), line.substring(eq + 1));
            }
        } catch (IOException e) {
            throw new IllegalStateException("M5-2 状态读取失败: " + e.getMessage(), e);
        }
        M52LotteryState s = new M52LotteryState(lng(m, "seed", defSeed), num(m, "dayIndex", defDay));
        s.rngState = lng(m, "rngState", s.rngState);
        s.yuanbao = lng(m, "yuanbao", 0L); s.bindYuan = lng(m, "bindYuan", 0L);
        s.activityTicket = lng(m, "activityTicket", 0L); s.ruyiLian = lng(m, "ruyiLian", 0L);
        s.xuanhao = lng(m, "xuanhao", 0L); s.yuXi = lng(m, "yuXi", 0L);
        s.prayCount = num(m, "prayCount", 0); s.prayPity = num(m, "prayPity", 0);
        s.dailyBought = num(m, "dailyBought", 0);
        s.naxianDrawsToday = num(m, "naxianDrawsToday", 0);
        s.naxianDiscountUsedToday = num(m, "naxianDiscountUsedToday", 0);
        s.paintDrawTotal = num(m, "paintDrawTotal", 0); s.skinShards = lng(m, "skinShards", 0L);
        loadMap(m.getOrDefault("items", ""), s.items);
        loadSet(m.get("ownedGenerals"), s.ownedGenerals);
        loadMap(m.getOrDefault("naxianProgress", ""), s.naxianProgress);
        loadMap(m.getOrDefault("naxianSpecialTickets", ""), s.naxianSpecialTickets);
        loadSet(m.get("naxianClaimed"), s.naxianClaimed);
        loadTube(m.getOrDefault("tubePool", ""), s);
        loadSet(m.get("closedTubes"), s.closedTubes);
        loadMap(m.getOrDefault("wheelJiyun", ""), s.wheelJiyun);
        loadMap(m.getOrDefault("wheelDraws", ""), s.wheelDraws);
        loadSet(m.get("wheelClaimed"), s.wheelClaimed);
        s.paintBoxClaimed.clear();
        for (String p : m.getOrDefault("paintBoxClaimed", "").split(",")) {
            if (!p.isBlank()) s.paintBoxClaimed.add(Integer.parseInt(p.trim()));
        }
        s.hiddenSkins.clear();
        for (String p : m.getOrDefault("hiddenSkins", "").split("\\|")) if (!p.isBlank()) s.hiddenSkins.add(p);
        loadSet(m.get("ownedSkins"), s.ownedSkins);
        return s;
    }

    private static long lng(Map<String, String> m, String k, long d) {
        try { return m.containsKey(k) ? Long.parseLong(m.get(k)) : d; } catch (Exception e) { return d; }
    }
    private static int num(Map<String, String> m, String k, int d) { return (int) lng(m, k, d); }

    private static String mapStr(Map<String, Integer> mp) {
        StringBuilder sb = new StringBuilder();
        for (var e : new TreeMap<>(mp).entrySet()) {
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    private static void loadMap(String raw, Map<String, Integer> out) {
        out.clear();
        for (String e : raw.split(";")) {
            if (e.isBlank() || !e.contains(":")) continue;
            String[] kv = e.split(":", 2);
            out.put(kv[0], Integer.parseInt(kv[1]));
        }
    }

    private static void loadSet(String raw, java.util.Set<String> out) {
        out.clear();
        if (raw == null || raw.isBlank()) return;
        for (String s : raw.split(",")) if (!s.isBlank()) out.add(s.trim());
    }

    private static String intsJoin(java.util.Set<Integer> set) {
        List<String> parts = new ArrayList<>();
        for (Integer i : set) parts.add(String.valueOf(i));
        return String.join(",", parts);
    }

    private static String tubeSave(M52LotteryState s) {
        StringBuilder sb = new StringBuilder();
        for (var e : new TreeMap<>(s.tubePool).entrySet()) {
            int[] a = e.getValue();
            if (sb.length() > 0) sb.append(';');
            sb.append(e.getKey()).append(':').append(a[0]).append(',').append(a[1]).append(',')
                    .append(a[2]).append(',').append(a[3]);
        }
        return sb.toString();
    }

    private static void loadTube(String raw, M52LotteryState s) {
        s.tubePool.clear();
        for (String e : raw.split(";")) {
            if (e.isBlank() || !e.contains(":")) continue;
            String[] kv = e.split(":", 2);
            String[] nums = kv[1].split(",");
            if (nums.length == 4) {
                s.tubePool.put(kv[0], new int[]{Integer.parseInt(nums[0]), Integer.parseInt(nums[1]),
                        Integer.parseInt(nums[2]), Integer.parseInt(nums[3])});
            }
        }
    }
}
