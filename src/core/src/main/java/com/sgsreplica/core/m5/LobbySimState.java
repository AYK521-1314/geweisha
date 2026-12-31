package com.sgsreplica.core.m5;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * M5-1 离线运营仿真状态（纯数据、可序列化）：假货币、假道具、签到与累计登录、公告已读、活动面板开关、
 * 确定性 PRNG 状态。全部字段纳入 {@link #stateTrace()}。
 */
public final class LobbySimState {
    public long seed;
    public long rngState;
    public int dayIndex;
    public int lastSignDay = -1;
    public int totalLoginDays;
    public long yuanbao = 5000L;
    public long bindYuan = 1000L;
    public long activityTicket;
    public final Map<String, Integer> items = new TreeMap<>();
    public final TreeSet<Integer> claimedMilestones = new TreeSet<>();
    public final TreeSet<String> readNotices = new TreeSet<>();
    public boolean activityOpen;

    public LobbySimState(long seed, int startDayIndex) {
        this.seed = seed;
        this.rngState = seed ^ 0x9e3779b97f4a7c15L;
        this.dayIndex = startDayIndex;
    }

    public LobbySimState copy() {
        LobbySimState s = new LobbySimState(seed, dayIndex);
        s.rngState = rngState;
        s.lastSignDay = lastSignDay;
        s.totalLoginDays = totalLoginDays;
        s.yuanbao = yuanbao;
        s.bindYuan = bindYuan;
        s.activityTicket = activityTicket;
        s.items.putAll(items);
        s.claimedMilestones.addAll(claimedMilestones);
        s.readNotices.addAll(readNotices);
        s.activityOpen = activityOpen;
        return s;
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M5S1|");
        sb.append("day=").append(dayIndex).append(",lastSign=").append(lastSignDay)
                .append(",totalDays=").append(totalLoginDays)
                .append(",yb=").append(yuanbao).append(",by=").append(bindYuan)
                .append(",ticket=").append(activityTicket).append(",open=").append(activityOpen)
                .append(",rng=").append(rngState).append("|items=").append(mapJoin(items))
                .append("|mile=").append(claimedMilestones).append("|read=").append(readNotices);
        return sb.toString();
    }

    private static String mapJoin(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.append('}').toString();
    }
}
