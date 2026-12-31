package com.sgsreplica.core.m3;

import com.sgsreplica.core.m5.M52LotteryState;
import com.sgsreplica.core.m5.M52StateStore;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** B2-0 解锁状态 UTF-8 落盘器（本状态 key=value + 内嵌 M5-2 状态 sidecar 文件，重读 stateTrace 逐字一致）。 */
public final class FreeSssUnlockStore {
    private FreeSssUnlockStore() {
    }

    private static Path m52File(Path file) {
        return file.resolveSibling(file.getFileName() + ".m52");
    }

    public static void save(Path file, FreeSssUnlockState s) {
        StringBuilder sb = new StringBuilder("# B2-0 free unlock state v1\n");
        put(sb, "seed", s.seed);
        put(sb, "dayIndex", s.dayIndex);
        put(sb, "mailDelivered", s.mailDelivered);
        put(sb, "mailUnread", s.mailUnread);
        put(sb, "mailClaimed", s.mailClaimed);
        put(sb, "mailTitle", enc(s.mailTitle));
        put(sb, "mouHuangGaiOwned", s.mouHuangGaiOwned);
        put(sb, "mouHuangGaiClaimedAtMs", s.mouHuangGaiClaimedAtMs);
        put(sb, "recruitTicketsLeft", s.recruitTicketsLeft);
        put(sb, "lastRecruitAtMs", s.lastRecruitAtMs);
        put(sb, "recruitTotalDraws", s.recruitTotalDraws);
        put(sb, "recruitNewGenerals", s.recruitNewGenerals);
        put(sb, "recruitDupShards", s.recruitDupShards);
        put(sb, "recruitNormalBoxes", s.recruitNormalBoxes);
        put(sb, "shendianMarks", s.shendianMarks);
        put(sb, "shendianOwned", s.shendianOwned);
        put(sb, "shendianRedeemedAtMs", s.shendianRedeemedAtMs);
        put(sb, "lastRedeemResult", enc(s.lastRedeemResult));
        put(sb, "lastClockLabel", enc(s.lastClockLabel));
        put(sb, "lastAction", enc(s.lastAction));
        put(sb, "tasks", String.join(",", s.completedTasks));
        sb.append("sharedItems=").append(encMap(s.sharedItems)).append('\n');
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("B2-0 状态落盘失败: " + e.getMessage(), e);
        }
        M52StateStore.save(m52File(file), s.recruitState);
    }

    public static FreeSssUnlockState load(Path file, long defSeed, int defDay, String defTitle,
                                          Map<String, Integer> sharedItems) {
        Map<String, String> m = new LinkedHashMap<>();
        if (Files.isRegularFile(file)) {
            try {
                for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String line = raw.trim();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    int eq = line.indexOf('=');
                    if (eq > 0) {
                        m.put(line.substring(0, eq), line.substring(eq + 1));
                    }
                }
            } catch (IOException e) {
                throw new IllegalStateException("B2-0 状态读取失败: " + e.getMessage(), e);
            }
        }
        M52LotteryState m52 = Files.isRegularFile(m52File(file))
                ? M52StateStore.load(m52File(file), defSeed, defDay)
                : new M52LotteryState(defSeed, defDay);
        FreeSssUnlockState s = new FreeSssUnlockState(
                lng(m, "seed", defSeed), (int) lng(m, "dayIndex", defDay),
                dec(m.getOrDefault("mailTitle", enc(defTitle))), sharedItems, m52);
        s.mailDelivered = bool(m, "mailDelivered");
        s.mailUnread = bool(m, "mailUnread");
        s.mailClaimed = bool(m, "mailClaimed");
        s.mouHuangGaiOwned = bool(m, "mouHuangGaiOwned");
        s.mouHuangGaiClaimedAtMs = lng(m, "mouHuangGaiClaimedAtMs", 0L);
        s.recruitTicketsLeft = (int) lng(m, "recruitTicketsLeft", 0L);
        s.lastRecruitAtMs = lng(m, "lastRecruitAtMs", 0L);
        s.recruitTotalDraws = (int) lng(m, "recruitTotalDraws", 0L);
        s.recruitNewGenerals = (int) lng(m, "recruitNewGenerals", 0L);
        s.recruitDupShards = (int) lng(m, "recruitDupShards", 0L);
        s.recruitNormalBoxes = (int) lng(m, "recruitNormalBoxes", 0L);
        s.shendianMarks = (int) lng(m, "shendianMarks", 0L);
        s.shendianOwned = bool(m, "shendianOwned");
        s.shendianRedeemedAtMs = lng(m, "shendianRedeemedAtMs", 0L);
        s.lastRedeemResult = dec(m.getOrDefault("lastRedeemResult", "INIT"));
        s.lastClockLabel = dec(m.getOrDefault("lastClockLabel", enc("离线仿真时间")));
        s.lastAction = dec(m.getOrDefault("lastAction", "init"));
        s.completedTasks.clear();
        String tasks = m.get("tasks");
        if (tasks != null && !tasks.isEmpty()) {
            for (String t : tasks.split(",")) {
                if (!t.isEmpty()) {
                    s.completedTasks.add(t);
                }
            }
        }
        loadMap(m.getOrDefault("sharedItems", ""), s.sharedItems);
        return s;
    }

    private static void put(StringBuilder sb, String k, Object v) {
        sb.append(k).append('=').append(v).append('\n');
    }

    private static long lng(Map<String, String> m, String k, long def) {
        try {
            return Long.parseLong(m.getOrDefault(k, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean bool(Map<String, String> m, String k) {
        return "true".equals(m.get(k));
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String dec(String s) {
        return URLDecoder.decode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private static String encMap(Map<String, Integer> map) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : new java.util.TreeMap<>(map).entrySet()) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(enc(e.getKey())).append(',').append(e.getValue());
        }
        return sb.toString();
    }

    private static void loadMap(String raw, Map<String, Integer> target) {
        target.clear();
        if (raw == null || raw.isEmpty()) {
            return;
        }
        for (String pair : raw.split(";")) {
            int c = pair.indexOf(',');
            if (c > 0) {
                target.put(dec(pair.substring(0, c)), Integer.parseInt(pair.substring(c + 1)));
            }
        }
    }
}
