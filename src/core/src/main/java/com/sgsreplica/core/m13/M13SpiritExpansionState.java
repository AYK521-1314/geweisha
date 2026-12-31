package com.sgsreplica.core.m13;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** M13-2 将灵官方对标扩展状态：出征、聚宝盆、唤灵宝箱、转生丹、元素碎屑与 PVE 特权，进 stateTrace()。 */
public final class M13SpiritExpansionState {
    public long seed;
    public int dayIndex;
    public int dispatchCount;
    public int dispatchToday;
    public int huanLingBoxOpened;
    public int seniorRebirthCount;
    public int elementShards;
    public String lastAction = "INIT";

    public final TreeSet<Integer> dispatchedSpiritUids = new TreeSet<>();
    public final Map<Integer, Long> dispatchEndMinute = new TreeMap<>();
    public final TreeSet<String> claimedDispatchRewards = new TreeSet<>();

    public M13SpiritExpansionState(long seed, int dayIndex) {
        this.seed = seed;
        this.dayIndex = dayIndex;
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M13SPIRIT|seed=").append(seed)
                .append(",day=").append(dayIndex)
                .append(",dispatch=").append(dispatchCount).append(",dispatchToday=").append(dispatchToday)
                .append(",boxOpened=").append(huanLingBoxOpened)
                .append(",seniorRebirth=").append(seniorRebirthCount)
                .append(",elementShards=").append(elementShards)
                .append(",lastAction=").append(lastAction)
                .append("|dispatched=").append(dispatchedSpiritUids)
                .append("|dispatchEnd=").append(dispatchEndMinute)
                .append("|claimed=").append(claimedDispatchRewards);
        return sb.toString();
    }
}
