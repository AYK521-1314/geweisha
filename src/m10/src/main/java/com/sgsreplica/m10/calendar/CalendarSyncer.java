package com.sgsreplica.m10.calendar;

import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.util.CryptoUtil;
import com.sgsreplica.m10.util.MiniJson;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** M10-1 Cron 日历同步解析器：解析 yjcmgg API JSON 与公告 HTML 活动时间窗，幂等合并并生成配置版本。 */
public final class CalendarSyncer {
    public record SyncReport(int parsedCount, int totalWindows, String calendarVersion, boolean versionChanged) {}

    private static final Pattern RANGE = Pattern.compile(
            "(\\d{4})[年/-](\\d{1,2})[月/-](\\d{1,2})日?\\s*(?:(\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?"
                    + "\\s*(?:~|～|至)\\s*"
                    + "(\\d{4})[年/-](\\d{1,2})[月/-](\\d{1,2})日?\\s*(?:(\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?");

    public static String stripHtml(String html) {
        return html == null ? "" : html.replaceAll("<[^>]+>", " ").replace("&nbsp;", " ")
                .replaceAll("\\s+", " ").trim();
    }

    /** 从公告正文提取「活动时间：YYYY-MM-DD HH:mm:ss ~ ...」窗口；无活动时间的维护条目跳过。 */
    public List<ActivityWindow> parseAnnouncementWindows(String label, String announcementHtml, String sourceUrl,
                                                         String sourceDate) {
        String plain = stripHtml(announcementHtml);
        List<ActivityWindow> out = new ArrayList<>();
        Matcher m = RANGE.matcher(plain);
        while (m.find()) {
            int prefixStart = Math.max(0, m.start() - 12);
            String prefix = plain.substring(prefixStart, m.start());
            if (!prefix.contains("活动时间") && !prefix.contains("开启时间") && !label.contains("活动")) {
                continue;
            }
            String st = fmt(group(m, 1), group(m, 2), group(m, 3), group(m, 4), group(m, 5), group(m, 6), false);
            String en = fmt(group(m, 7), group(m, 8), group(m, 9), group(m, 10), group(m, 11), group(m, 12), true);
            long stMs;
            long enMs;
            try {
                stMs = ActivityWindow.parseBeijingMs(st);
                enMs = ActivityWindow.parseBeijingMs(en);
            } catch (RuntimeException ex) {
                continue;
            }
            if (enMs < stMs) {
                continue;
            }
            String id = anchorIdForLabel(label);
            if (id == null) {
                id = "act_" + CryptoUtil.sha256Hex(label + "|" + st + "|" + en).substring(0, 12);
            }
            out.add(new ActivityWindow(id, label, stMs, enMs, "00:00:00", "23:59:59", sourceUrl, sourceDate));
        }
        return out;
    }

    private static String anchorIdForLabel(String label) {
        if (label == null) {
            return null;
        }
        if (label.contains("祥冬")) {
            return "act_xiangdong";
        }
        if (label.contains("冬至")) {
            return "act_dongzhi";
        }
        if (label.contains("年终盛典")) {
            return "act_nianzhong";
        }
        if (label.contains("铜雀")) {
            return "act_tongque";
        }
        return null;
    }

    private static String group(Matcher m, int idx) {
        String v = m.group(idx);
        return v == null ? "" : v;
    }

    private static String fmt(String y, String mo, String d, String h, String mi, String s, boolean end) {
        int hh = h.isEmpty() ? (end ? 23 : 0) : Integer.parseInt(h);
        int mm = mi.isEmpty() ? (end ? 59 : 0) : Integer.parseInt(mi);
        int ss = s.isEmpty() ? (end ? 59 : 0) : Integer.parseInt(s);
        return String.format("%s-%02d-%02d %02d:%02d:%02d", y, Integer.parseInt(mo), Integer.parseInt(d), hh, mm, ss);
    }

    /** 解析 yjcmgg /api/list JSON（支持 {data:[...]} 或根数组）并合并进日历，返回新配置版本。 */
    public SyncReport syncFromApiJson(String apiJson, ActivityCalendar calendar, AuthoritativeClock clock) {
        Object root = MiniJson.parse(apiJson);
        List<Object> list;
        if (root instanceof List<?> l) {
            list = l.stream().map(x -> (Object) x).toList();
        } else {
            Object data = MiniJson.obj(root).get("data");
            list = data instanceof List<?> dl ? dl.stream().map(x -> (Object) x).toList() : List.of();
        }
        Map<String, ActivityWindow> merged = new TreeMap<>();
        for (Object o : list) {
            Map<String, Object> item = MiniJson.obj(o);
            String label = String.valueOf(item.getOrDefault("label", ""));
            String ann = String.valueOf(item.getOrDefault("announcement", ""));
            String url = item.get("url") instanceof String u && !u.isBlank()
                    ? u : "https://yjcmgg.sanguosha.com/api/list";
            for (ActivityWindow w : parseAnnouncementWindows(label, ann, url, "")) {
                merged.put(w.id(), w);
            }
        }
        String oldVer = calendar.calendarVersion;
        // 合并官方锚点与 Cron 解析结果：同 id 以最新公告窗口覆盖
        calendar.putWindows(merged.values());
        calendar.lastSyncEpochMs = clock.nowEpochMs();
        calendar.recomputeVersion();
        clock.calendarVersion = calendar.calendarVersion;
        return new SyncReport(merged.size(), calendar.windows().size(), calendar.calendarVersion,
                !oldVer.equals(calendar.calendarVersion));
    }
}
