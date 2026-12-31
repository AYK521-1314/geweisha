package com.sgsreplica.m10.calendar;

import java.time.LocalTime;

/** 每日起止时分秒窗口判断（支持 00:00:00~23:59:59 与跨午夜窗口）。 */
public final class TimeWindows {
    private TimeWindows() {}

    public static boolean inDailyWindow(LocalTime t, String start, String end) {
        LocalTime s = LocalTime.parse(start);
        LocalTime e = LocalTime.parse(end);
        LocalTime cur = t.withNano(0);
        if (!e.isBefore(s)) {
            return !cur.isBefore(s) && !cur.isAfter(e);
        }
        return !cur.isBefore(s) || !cur.isAfter(e);
    }
}
