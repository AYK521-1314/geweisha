package com.sgsreplica.m10.server;

import com.sgsreplica.m10.calendar.ActivityCalendar;
import com.sgsreplica.m10.calendar.CalendarSyncer;
import com.sgsreplica.m10.cloud.CloudEnv;
import com.sgsreplica.m10.cloud.SupabaseServerStore;
import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.util.MiniJson;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** CLI 日历同步入口：供本地定时任务、GitHub Actions 兜底或未来可选付费 Render Cron 直接执行后退出。 */
public final class CalendarCronMain {
    private CalendarCronMain() {}

    public static void main(String[] args) {
        String json = args != null && args.length > 0 ? args[0] : null;
        if (json == null || json.isBlank()) {
            json = new OfficialCalendarFeedFetcher().fetchPublicApiJson();
        }
        ActivityCalendar cal = ActivityCalendar.withOfficialAnchors();
        AuthoritativeClock clock = new AuthoritativeClock(System.currentTimeMillis(), System::nanoTime);
        CalendarSyncer.SyncReport report = new CalendarSyncer().syncFromApiJson(json, cal, clock);
        int upserted = 0;
        if (CloudEnv.has("SUPABASE_URL") && CloudEnv.has("SUPABASE_SERVICE_ROLE_KEY")) {
            SupabaseServerStore store = new SupabaseServerStore(CloudEnv.require("SUPABASE_URL"),
                    CloudEnv.require("SUPABASE_SERVICE_ROLE_KEY"));
            List<Map<String, Object>> rows = cal.windows().stream().map(w -> {
                Map<String, Object> m = new TreeMap<>();
                m.put("id", w.id());
                m.put("title", w.title());
                m.put("start_epoch_ms", w.startEpochMs());
                m.put("end_epoch_ms", w.endEpochMs());
                m.put("daily_start", w.dailyStart());
                m.put("daily_end", w.dailyEnd());
                m.put("source_url", w.sourceUrl());
                m.put("calendar_version", report.calendarVersion());
                return m;
            }).toList();
            if (store.upsert("activity_calendar", rows, "id")) {
                upserted = rows.size();
            }
        }
        Map<String, Object> out = new TreeMap<>();
        out.put("ok", upserted > 0 || (!CloudEnv.has("SUPABASE_URL")));
        out.put("version", report.calendarVersion());
        out.put("parsed", report.parsedCount());
        out.put("upsertedRows", upserted);
        System.getLogger("CalendarCronMain").log(System.Logger.Level.INFO, MiniJson.stringify(out));
    }
}
