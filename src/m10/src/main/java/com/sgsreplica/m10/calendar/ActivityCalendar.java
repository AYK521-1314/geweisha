package com.sgsreplica.m10.calendar;

import com.sgsreplica.m10.util.CryptoUtil;
import com.sgsreplica.m10.util.MiniJson;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** M10-1 活动日历与赛季赛程内存权威模型（配置驱动版本哈希、赛季结算防重、天梯关闭标记）。 */
public final class ActivityCalendar {
    public static final String SRC_S21 = "https://x.sanguosha.com/news/20261214_7434_3820.html";
    public static final String SRC_651 = "https://x.sanguosha.com/news/20261215_8406_1321.html";

    private final TreeMap<String, ActivityWindow> windows = new TreeMap<>();
    private final TreeMap<String, SeasonStage> stages = new TreeMap<>();
    public String calendarVersion = "UNSET";
    public long lastSyncEpochMs = 0L;
    public boolean identityLadderClosedAfterDecSeason;
    public long identityLadderCloseBoundaryMs;

    public static ActivityCalendar withOfficialAnchors() {
        ActivityCalendar c = new ActivityCalendar();
        // 官方活动起止统一 00:00:00 ~ 23:59:59（铜雀原公告 10:00 开 ~ 次日 24:00，日窗口按 docx 规格归一化并披露）
        c.putWindow(new ActivityWindow("act_xiangdong", "祥冬",
                ActivityWindow.parseBeijingMs("2026-12-27 00:00:00"),
                ActivityWindow.parseBeijingMs("2026-12-31 23:59:59"), "00:00:00", "23:59:59",
                "https://x.sanguosha.com/news/20261225_7940_0812.html", "2026-12-25"));
        c.putWindow(new ActivityWindow("act_dongzhi", "冬至",
                ActivityWindow.parseBeijingMs("2026-12-19 00:00:00"),
                ActivityWindow.parseBeijingMs("2026-12-26 23:59:59"), "00:00:00", "23:59:59",
                "https://x.sanguosha.com/news/20261218_8832_5814.html", "2026-12-18"));
        c.putWindow(new ActivityWindow("act_nianzhong", "年终盛典",
                ActivityWindow.parseBeijingMs("2026-12-05 00:00:00"),
                ActivityWindow.parseBeijingMs("2026-12-14 23:59:59"), "00:00:00", "23:59:59",
                "https://x.sanguosha.com/news/20261203_8893_5511.html", "2026-12-03"));
        c.putWindow(new ActivityWindow("act_tongque", "铜雀夺袍",
                ActivityWindow.parseBeijingMs("2026-12-18 00:00:00"),
                ActivityWindow.parseBeijingMs("2027-01-28 23:59:59"), "00:00:00", "23:59:59",
                "https://x.sanguosha.com/news/20261216_6264_2019.html", "2026-12-16"));
        c.loadS21Anchors();
        c.recomputeVersion();
        return c;
    }

    public void loadS21Anchors() {
        addStage("S21", "预约", "2026-12-15 10:00:00", "2026-12-22 16:00:00", "00:00:00", "23:59:59");
        addStage("S21", "积分赛", "2026-12-22 16:00:00", "2026-12-28 22:00:00", "16:00:00", "22:00:00");
        addStage("S21", "数据校验公示", "2026-12-29 00:00:00", "2026-12-29 23:59:59", "00:00:00", "23:59:59");
        addStage("S21", "淘汰赛报名", "2026-12-29 00:00:00", "2027-01-03 23:59:59", "00:00:00", "23:59:59");
        addStage("S21", "16进8", "2027-01-05 19:00:00", "2027-01-05 22:00:00", "19:00:00", "22:00:00");
        addStage("S21", "8进4", "2027-01-06 19:00:00", "2027-01-06 22:00:00", "19:00:00", "22:00:00");
        addStage("S21", "半决赛", "2027-01-07 19:00:00", "2027-01-07 22:00:00", "19:00:00", "22:00:00");
        addStage("S21", "决赛", "2027-01-08 19:00:00", "2027-01-08 22:00:00", "19:00:00", "22:00:00");
        // 官方仅公告「2026年12月赛季结束后」关闭，未给具体时刻；边界按本地配置次日零点并标口径待核
        this.identityLadderClosedAfterDecSeason = true;
        this.identityLadderCloseBoundaryMs = ActivityWindow.parseBeijingMs("2027-01-01 00:00:00");
        recomputeVersion();
    }

    private void addStage(String season, String stage, String st, String en, String ds, String de) {
        SeasonStage s = new SeasonStage(season, stage, ActivityWindow.parseBeijingMs(st),
                ActivityWindow.parseBeijingMs(en), ds, de, SRC_S21);
        stages.put(s.key(), s);
    }

    public void putStage(SeasonStage s) {
        stages.put(s.key(), s);
        recomputeVersion();
    }

    public void putWindow(ActivityWindow w) {
        windows.put(w.id(), w);
        recomputeVersion();
    }

    public void putWindows(Collection<ActivityWindow> list) {
        for (ActivityWindow w : list) {
            windows.put(w.id(), w);
        }
        recomputeVersion();
    }

    public Collection<ActivityWindow> windows() {
        return List.copyOf(windows.values());
    }

    public ActivityWindow window(String id) {
        return windows.get(id);
    }

    public Collection<SeasonStage> stages() {
        return List.copyOf(stages.values());
    }

    public List<String> activeWindowIds(long epochMs) {
        List<String> out = new ArrayList<>();
        for (ActivityWindow w : windows.values()) {
            if (w.isOpenAt(epochMs)) {
                out.add(w.id());
            }
        }
        return out;
    }

    public boolean isSeasonOpen(String seasonId, String stage, long epochMs) {
        SeasonStage s = stages.get(seasonId + ":" + stage);
        return s != null && s.isOpenAt(epochMs);
    }

    /** 到期未结赛季返回新结算 key 列表（同一赛季阶段绝不重复结算）。 */
    public List<String> settleDueSeasons(long nowEpochMs, Set<String> settledKeys) {
        List<String> added = new ArrayList<>();
        for (SeasonStage s : stages.values()) {
            if (s.isSettledAt(nowEpochMs) && settledKeys.add(s.key())) {
                added.add(s.key());
            }
        }
        return added;
    }

    public boolean isIdentityLadderOpenAt(long epochMs) {
        return !(identityLadderClosedAfterDecSeason && epochMs >= identityLadderCloseBoundaryMs);
    }

    public void recomputeVersion() {
        List<Object> data = new ArrayList<>();
        for (ActivityWindow w : windows.values()) {
            data.add(Map.of("id", w.id(), "st", w.startEpochMs(), "en", w.endEpochMs(),
                    "ds", w.dailyStart(), "de", w.dailyEnd()));
        }
        List<Object> ss = new ArrayList<>();
        for (SeasonStage s : stages.values()) {
            ss.add(Map.of("k", s.key(), "st", s.startEpochMs(), "en", s.endEpochMs(),
                    "ds", s.dailyStart(), "de", s.dailyEnd()));
        }
        Map<String, Object> root = new TreeMap<>();
        root.put("w", data);
        root.put("s", ss);
        root.put("lad", identityLadderClosedAfterDecSeason + "@" + identityLadderCloseBoundaryMs);
        this.calendarVersion = CryptoUtil.sha256Hex(MiniJson.stringify(root)).substring(0, 24);
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("ver=").append(calendarVersion).append(",sync=")
                .append(lastSyncEpochMs).append(",ladClose=").append(identityLadderClosedAfterDecSeason)
                .append('@').append(identityLadderCloseBoundaryMs).append("|w=");
        for (ActivityWindow w : windows.values()) {
            sb.append(w.toTrace()).append(';');
        }
        sb.append("|s=");
        for (SeasonStage s : stages.values()) {
            sb.append(s.toTrace()).append(';');
        }
        return sb.toString();
    }

    public Set<String> knownWindowIds() {
        return new TreeSet<>(windows.keySet());
    }
}
