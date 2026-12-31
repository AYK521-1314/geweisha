package com.sgsreplica.m10.time;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** M10-1 多次采样取 RTT 中值计算 offset（纯函数；本地墙钟只用于采样 RTT，不参与校准后计时）。 */
public final class TimeCalibrator {
    public record CalibrationResult(long offsetMs, long medianRttMs, int validSampleCount,
                                    TimeSample chosenSample) {}

    public static final long DEFAULT_MAX_RTT_MS = 5_000L;

    public CalibrationResult calibrate(List<TimeSample> samples) {
        return calibrate(samples, DEFAULT_MAX_RTT_MS);
    }

    public CalibrationResult calibrate(List<TimeSample> samples, long maxRttMs) {
        if (maxRttMs <= 0L) {
            throw new IllegalArgumentException("RTT 上限必须为正");
        }
        List<TimeSample> valid = new ArrayList<>();
        if (samples != null) {
            for (TimeSample s : samples) {
                if (s != null && s.serverEpochMs() > 0L && s.rttMs() >= 0L && s.rttMs() <= maxRttMs) {
                    valid.add(s);
                }
            }
        }
        if (valid.isEmpty()) {
            throw new IllegalArgumentException("无有效时间样本（全部被超时/负 RTT 边界拒绝）");
        }
        valid.sort(Comparator.comparingLong(TimeSample::rttMs));
        TimeSample chosen = valid.get(valid.size() / 2);
        long offset = chosen.serverEpochMs() - chosen.clientMidWallMs();
        return new CalibrationResult(offset, chosen.rttMs(), valid.size(), chosen);
    }
}
