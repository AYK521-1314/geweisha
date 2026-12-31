package com.sgsreplica.m10.time;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.LongSupplier;

/**
 * M10-1 权威时钟：校准后严格使用「单调时钟 + 锚点」，本地墙钟（System.currentTimeMillis）只作诊断不出发奖。
 * 离线回退使用存档锚点 + 单调时钟，标 OFFLINE_SIM（离线仿真时间）。
 */
public final class AuthoritativeClock {
    public static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
    public static final long BEIJING_OFFSET_MS = 8L * 3_600_000L;

    public long anchorServerMs;
    public long anchorMonoNs;
    public long offsetMs;
    public long medianRttMs;
    public int validSampleCount;
    public String timeMode;
    public String calendarVersion = "UNSET";
    public long lastDailyResetDay = Long.MIN_VALUE;
    public int dailyResetCount;

    private final LongSupplier monotonicNs;

    public AuthoritativeClock(long initialServerMs, LongSupplier monotonicNs) {
        this.anchorServerMs = initialServerMs;
        this.anchorMonoNs = monotonicNs.getAsLong();
        this.timeMode = "OFFLINE_SIM";
        this.monotonicNs = monotonicNs;
    }

    public void applyCalibration(List<TimeSample> samples, long maxRttMs) {
        TimeCalibrator.CalibrationResult r = new TimeCalibrator().calibrate(samples, maxRttMs);
        this.anchorServerMs = r.chosenSample().serverEpochMs();
        this.anchorMonoNs = r.chosenSample().t1MonoNs();
        this.offsetMs = r.offsetMs();
        this.medianRttMs = r.medianRttMs();
        this.validSampleCount = r.validSampleCount();
        this.timeMode = "CALIBRATED";
    }

    /** 校准后/离线回退后唯一时间来源：单调时钟增量。 */
    public long nowEpochMs() {
        long elapsedMs = Math.max(0L, (monotonicNs.getAsLong() - anchorMonoNs) / 1_000_000L);
        return anchorServerMs + elapsedMs;
    }

    /** 云端不可用回退：取当前权威时刻与存档锚点较大者，保证回退瞬间时钟不倒退。 */
    public void fallbackToOffline(long persistedAnchorMs) {
        long cur = nowEpochMs();
        this.anchorServerMs = Math.max(cur, persistedAnchorMs);
        this.anchorMonoNs = monotonicNs.getAsLong();
        this.timeMode = "OFFLINE_SIM";
    }

    public String timeLabel() {
        return "OFFLINE_SIM".equals(timeMode) ? "离线仿真时间" : "服务器校准时间";
    }

    public long beijingDayNumber() {
        return (nowEpochMs() + BEIJING_OFFSET_MS) / 86_400_000L;
    }

    /** 每日重置判定：只按权威北京日切换，同日重复调用幂等返回 false。 */
    public boolean tickDailyReset() {
        long day = beijingDayNumber();
        if (lastDailyResetDay == Long.MIN_VALUE) {
            lastDailyResetDay = day;
            return false;
        }
        if (day > lastDailyResetDay) {
            lastDailyResetDay = day;
            dailyResetCount++;
            return true;
        }
        return false;
    }

    public static String beijingText(long epochMs) {
        return DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(BEIJING)
                .format(Instant.ofEpochMilli(epochMs));
    }

    public String stateTrace() {
        return "mode=" + timeMode + ",anchor=" + anchorServerMs + ",off=" + offsetMs + ",mrtt=" + medianRttMs
                + ",vs=" + validSampleCount
                + ",calVer=" + calendarVersion + ",resetDay=" + lastDailyResetDay + ",resets=" + dailyResetCount;
    }
}
