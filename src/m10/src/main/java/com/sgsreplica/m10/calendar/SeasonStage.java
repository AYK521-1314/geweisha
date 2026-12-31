package com.sgsreplica.m10.calendar;

import com.sgsreplica.m10.time.AuthoritativeClock;

import java.time.LocalTime;
import java.time.ZonedDateTime;

/** season_schedule 赛程阶段窗（支持如积分赛每日 16:00:00~22:00:00 每日时段门控）。 */
public record SeasonStage(String seasonId, String stage, long startEpochMs, long endEpochMs,
                          String dailyStart, String dailyEnd, String sourceUrl) {
    public String key() {
        return seasonId + ":" + stage;
    }

    public boolean isOpenAt(long epochMs) {
        if (epochMs < startEpochMs || epochMs >= endEpochMs) {
            return false;
        }
        LocalTime lt = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(epochMs),
                AuthoritativeClock.BEIJING).toLocalTime().withNano(0);
        return TimeWindows.inDailyWindow(lt, dailyStart, dailyEnd);
    }

    public boolean isSettledAt(long epochMs) {
        return epochMs >= endEpochMs;
    }

    public String toTrace() {
        return key() + ":" + startEpochMs + "-" + endEpochMs + "(" + dailyStart + "~" + dailyEnd + ")";
    }
}
