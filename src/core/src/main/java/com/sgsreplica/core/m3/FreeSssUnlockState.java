package com.sgsreplica.core.m3;

import com.sgsreplica.core.m5.M52LotteryState;

import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * B2-0 免费解锁与 150 抽全量状态：复用 M8 邮箱四字段命名与共享道具仓库、M5-2 抽奖状态对象。
 * 所有持久字段纳入 {@link #stateTrace()}，绝不包含真实凭据。
 */
public final class FreeSssUnlockState {
    public long seed;
    public int dayIndex;
    public boolean mailDelivered;
    public boolean mailUnread;
    public boolean mailClaimed;
    public String mailTitle;

    public boolean mouHuangGaiOwned;
    public long mouHuangGaiClaimedAtMs;
    public int recruitTicketsLeft;
    public long lastRecruitAtMs;
    public int recruitTotalDraws;
    public int recruitNewGenerals;
    public int recruitDupShards;
    public int recruitNormalBoxes;

    public int shendianMarks;
    public boolean shendianOwned;
    public long shendianRedeemedAtMs;
    public String lastRedeemResult = "INIT";
    public String lastClockLabel = "离线仿真时间";
    public String lastAction = "init";

    public final TreeSet<String> completedTasks = new TreeSet<>();
    public final Map<String, Integer> sharedItems;
    public final M52LotteryState recruitState;

    public FreeSssUnlockState(long seed, int dayIndex, String mailTitle, Map<String, Integer> sharedItems) {
        this(seed, dayIndex, mailTitle, sharedItems, new M52LotteryState(seed, dayIndex));
    }

    public FreeSssUnlockState(long seed, int dayIndex, String mailTitle, Map<String, Integer> sharedItems,
                              M52LotteryState recruitState) {
        this.seed = seed;
        this.dayIndex = dayIndex;
        this.mailTitle = mailTitle == null ? "登录礼·永久谋黄盖" : mailTitle;
        this.sharedItems = sharedItems != null ? sharedItems : new TreeMap<>();
        this.recruitState = recruitState;
    }

    public String stateTrace() {
        return "B20U|seed=" + seed + ",day=" + dayIndex
                + "|mail=" + mailDelivered + "," + mailUnread + "," + mailClaimed + "," + mailTitle
                + "|mhg=" + mouHuangGaiOwned + "," + mouHuangGaiClaimedAtMs
                + "|rec=" + recruitTicketsLeft + "," + lastRecruitAtMs + "," + recruitTotalDraws + ","
                + recruitNewGenerals + "," + recruitDupShards + "," + recruitNormalBoxes
                + "|sdw=" + shendianMarks + "," + shendianOwned + "," + shendianRedeemedAtMs + "," + lastRedeemResult
                + "|clk=" + lastClockLabel + "|act=" + lastAction
                + "|tasks=" + String.join(",", completedTasks)
                + "|shared=" + mapStr(sharedItems)
                + "|m52owned=" + String.join(",", recruitState.ownedGenerals)
                + "|m52rng=" + recruitState.rngState;
    }

    private static String mapStr(Map<String, Integer> m) {
        TreeMap<String, Integer> sorted = new TreeMap<>(m);
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Integer> e : sorted.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            sb.append(e.getKey()).append(':').append(e.getValue());
            first = false;
        }
        return sb.append('}').toString();
    }
}
