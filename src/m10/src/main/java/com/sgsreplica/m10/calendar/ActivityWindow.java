package com.sgsreplica.m10.calendar;

import com.sgsreplica.m10.time.AuthoritativeClock;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** activity_calendar 活动窗（含 daily 00:00:00~23:59:59 日窗字段与来源 URL/公告日期）。 */
public record ActivityWindow(String id, String title, long startEpochMs, long endEpochMs,
                             String dailyStart, String dailyEnd, String sourceUrl, String sourceDate) {
    public static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public ActivityWindow {
        if (id == null || id.isBlank() || endEpochMs < startEpochMs) {
            throw new IllegalArgumentException("非法活动窗起止");
        }
    }

    public static long parseBeijingMs(String text) {
        LocalDateTime dt = LocalDateTime.parse(text, FMT);
        return dt.toEpochSecond(AuthoritativeClock.BEIJING.getRules().getOffset(dt)) * 1000L;
    }

    public boolean isOpenAt(long epochMs) {
        if (epochMs / 1000L < startEpochMs / 1000L || epochMs / 1000L > endEpochMs / 1000L) {
            return false;
        }
        LocalTime lt = java.time.ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMs),
                AuthoritativeClock.BEIJING).toLocalTime().withNano(0);
        return TimeWindows.inDailyWindow(lt, dailyStart, dailyEnd);
    }

    public String toTrace() {
        return id + ":" + startEpochMs + "-" + endEpochMs + "(" + dailyStart + "~" + dailyEnd + "):" + title;
    }
}
