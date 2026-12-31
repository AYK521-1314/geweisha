package com.sgsreplica.m10.state;

import com.sgsreplica.m10.calendar.ActivityCalendar;
import com.sgsreplica.m10.calendar.ActivityWindow;
import com.sgsreplica.m10.calendar.SeasonStage;
import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.util.MiniJson;

import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.LongSupplier;

/** M10 时间/日历/降级状态落盘器：离线重读从存档锚点 + 单调时钟恢复并标 OFFLINE_SIM，不重复发奖。 */
public final class M10StateStore {
    private M10StateStore() {}

    public static void save(Path file, M10CoreState s) {
        StringBuilder sb = new StringBuilder("# M10 time calendar state v1\n");
        put(sb, "seedAnchorServerMs", s.clock.anchorServerMs);
        put(sb, "offsetMs", s.clock.offsetMs);
        put(sb, "medianRttMs", s.clock.medianRttMs);
        put(sb, "validSampleCount", s.clock.validSampleCount);
        put(sb, "lastDailyResetDay", s.clock.lastDailyResetDay);
        put(sb, "dailyResetCount", s.clock.dailyResetCount);
        put(sb, "settledSeasons", joinEnc(s.settledSeasons));
        put(sb, "grantedRewardKeys", joinEnc(s.grantedRewardKeys));
        put(sb, "syncSuccessCount", s.syncSuccessCount);
        put(sb, "syncFailCount", s.syncFailCount);
        put(sb, "lastSyncResult", enc(s.lastSyncResult));
        List<Object> ws = new ArrayList<>();
        for (ActivityWindow w : s.calendar.windows()) {
            ws.add(Map.of("id", w.id(), "title", w.title(), "st", w.startEpochMs(), "en", w.endEpochMs(),
                    "ds", w.dailyStart(), "de", w.dailyEnd(), "url", w.sourceUrl(), "date", w.sourceDate()));
        }
        put(sb, "windowsJson", enc(MiniJson.stringify(ws)));
        List<Object> ss = new ArrayList<>();
        for (SeasonStage st : s.calendar.stages()) {
            ss.add(Map.of("sid", st.seasonId(), "stage", st.stage(), "st", st.startEpochMs(), "en", st.endEpochMs(),
                    "ds", st.dailyStart(), "de", st.dailyEnd(), "url", st.sourceUrl()));
        }
        put(sb, "stagesJson", enc(MiniJson.stringify(ss)));
        put(sb, "ladClosed", s.calendar.identityLadderClosedAfterDecSeason);
        put(sb, "ladBoundary", s.calendar.identityLadderCloseBoundaryMs);
        put(sb, "lastSyncEpochMs", s.calendar.lastSyncEpochMs);
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("M10 时间日历状态保存失败");
        }
    }

    public static M10CoreState loadOffline(Path file, long fallbackServerMs, LongSupplier monoNs) {
        if (!Files.isRegularFile(file)) {
            ActivityCalendar cal = ActivityCalendar.withOfficialAnchors();
            AuthoritativeClock clock = new AuthoritativeClock(fallbackServerMs, monoNs);
            return new M10CoreState(clock, cal);
        }
        Map<String, String> kv = new TreeMap<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.startsWith("#") || !line.contains("=")) {
                    continue;
                }
                int eq = line.indexOf('=');
                kv.put(line.substring(0, eq), line.substring(eq + 1));
            }
        } catch (IOException e) {
            throw new IllegalStateException("M10 时间日历状态读取失败");
        }
        ActivityCalendar cal = new ActivityCalendar();
        cal.identityLadderClosedAfterDecSeason = bool(kv, "ladClosed");
        cal.identityLadderCloseBoundaryMs = numL(kv, "ladBoundary", 0L);
        for (Object o : (List<?>) MiniJson.parse(dec(kv.get("windowsJson")))) {
            Map<String, Object> m = MiniJson.obj(o);
            cal.putWindow(new ActivityWindow(str(m, "id"), str(m, "title"), numObj(m, "st", 0L), numObj(m, "en", 0L),
                    str(m, "ds"), str(m, "de"), str(m, "url"), str(m, "date")));
        }
        for (Object o : (List<?>) MiniJson.parse(dec(kv.getOrDefault("stagesJson", enc("[]"))))) {
            Map<String, Object> m = MiniJson.obj(o);
            cal.putStage(new SeasonStage(str(m, "sid"), str(m, "stage"), numObj(m, "st", 0L), numObj(m, "en", 0L),
                    str(m, "ds"), str(m, "de"), str(m, "url")));
        }
        cal.lastSyncEpochMs = numL(kv, "lastSyncEpochMs", 0L);
        cal.recomputeVersion();
        AuthoritativeClock clock = new AuthoritativeClock(numL(kv, "seedAnchorServerMs", fallbackServerMs), monoNs);
        clock.offsetMs = numL(kv, "offsetMs", 0L);
        clock.medianRttMs = numL(kv, "medianRttMs", 0L);
        clock.validSampleCount = (int) numL(kv, "validSampleCount", 0L);
        clock.lastDailyResetDay = numL(kv, "lastDailyResetDay", Long.MIN_VALUE);
        clock.dailyResetCount = (int) numL(kv, "dailyResetCount", 0L);
        M10CoreState s = new M10CoreState(clock, cal);
        for (String k : splitEnc(kv.get("settledSeasons"))) {
            s.settledSeasons.add(k);
        }
        for (String k : splitEnc(kv.get("grantedRewardKeys"))) {
            s.grantedRewardKeys.add(k);
        }
        s.syncSuccessCount = (int) numL(kv, "syncSuccessCount", 0L);
        s.syncFailCount = (int) numL(kv, "syncFailCount", 0L);
        s.lastSyncResult = dec(kv.getOrDefault("lastSyncResult", enc("INIT")));
        return s;
    }

    private static String str(Map<String, Object> m, String k) {
        return String.valueOf(m.getOrDefault(k, ""));
    }

    private static long numObj(Map<?, ?> m, String k, long def) {
        Object v = m.get(k);
        return v instanceof Number n ? n.longValue() : def;
    }

    private static void put(StringBuilder sb, String k, Object v) {
        sb.append(k).append('=').append(v).append('\n');
    }

    private static String enc(String s) {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private static String dec(String s) {
        return URLDecoder.decode(s == null ? "" : s, StandardCharsets.UTF_8);
    }

    private static String joinEnc(java.util.Set<String> set) {
        StringBuilder sb = new StringBuilder();
        for (String s : set) {
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(enc(s));
        }
        return sb.toString();
    }

    private static List<String> splitEnc(String raw) {
        List<String> out = new ArrayList<>();
        if (raw != null && !raw.isBlank()) {
            for (String p : raw.split(";")) {
                out.add(dec(p));
            }
        }
        return out;
    }

    private static long numL(Map<String, String> kv, String k, long def) {
        try {
            return kv.containsKey(k) ? Long.parseLong(kv.get(k)) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean bool(Map<String, String> kv, String k) {
        return Boolean.parseBoolean(kv.getOrDefault(k, "false"));
    }
}
