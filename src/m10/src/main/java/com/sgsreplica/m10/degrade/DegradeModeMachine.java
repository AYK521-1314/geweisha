package com.sgsreplica.m10.degrade;

import com.sgsreplica.m10.time.TimeSample;
import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.state.M10CoreState;

import java.util.List;

/** M10-4 云端休眠/暂停不可用 → 自动降级「离线仿真时间 + 本地存档 + 单机可玩」，恢复后不重复发奖。 */
public final class DegradeModeMachine {
    public String mode = "ONLINE";
    public int consecutiveFailures;
    public int degradeCount;
    public String lastFailureCategory = "NONE";

    private final M10CoreState core;

    public DegradeModeMachine(M10CoreState core) {
        this.core = core;
    }

    public boolean onCloudTimeCalibrated(List<TimeSample> samples, long maxRttMs) {
        core.clock.applyCalibration(samples, maxRttMs);
        mode = "ONLINE";
        consecutiveFailures = 0;
        lastFailureCategory = "NONE";
        core.syncSuccessCount++;
        core.lastSyncResult = "time_calibrated";
        return true;
    }

    public void onCloudUnavailable(String failureCategory, long persistedAnchorMs) {
        String safe = failureCategory == null ? "UNKNOWN" : failureCategory.replaceAll("[^A-Z_]", "").trim();
        consecutiveFailures++;
        degradeCount++;
        core.clock.fallbackToOffline(persistedAnchorMs);
        mode = "DEGRADED_OFFLINE";
        lastFailureCategory = safe.isEmpty() ? "UNKNOWN" : safe;
        core.syncFailCount++;
        core.lastSyncResult = "offline_fallback_" + lastFailureCategory;
    }

    public boolean localSinglePlayerAvailable() {
        return true;
    }

    public boolean isOfflineSim() {
        return "DEGRADED_OFFLINE".equals(mode) || "OFFLINE_SIM".equals(core.clock.timeMode);
    }

    public String stateTrace() {
        return "DM|mode=" + mode + ",fail=" + consecutiveFailures + ",deg=" + degradeCount
                + ",cat=" + lastFailureCategory + "|" + core.clock.stateTrace();
    }
}
