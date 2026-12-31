package com.sgsreplica.core.m8;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** M8 GM 代金券现金式钱包全量状态：纯 Java、SplitMix64，所有可持久字段纳入 stateTrace()。 */
public final class VoucherState {
    public long seed;
    public long rngState;
    public int dayIndex;
    /** 现金式通用余额：初始 0，首邮领取后 10000（本地仿真配置），无面额与门槛。 */
    public long balance;
    public boolean mailDelivered;
    public boolean mailUnread;
    public boolean mailClaimed;
    public String mailTitle = VoucherMailConfig.DEFAULT_TITLE;

    public long totalIncome;
    public long totalExpense;
    public long nextLedgerSeq = 1L;

    /** 与 M5/M7 共享的道具仓库引用。 */
    public final Map<String, Integer> items;

    public final Map<String, Integer> dailyChannelIncome = new TreeMap<>();
    public long dailyTotalIncome;
    public int gamesToday;
    public int spiritUseToday;
    public int atlasOpenToday;
    public boolean matchFirstWinDone;
    public int pveRewardsLeft = 2;

    public final TreeSet<String> claimedTasks = new TreeSet<>();
    public final Map<String, Integer> dailyActivityBought = new TreeMap<>();
    public final TreeSet<String> activityOnceClaimed = new TreeSet<>();

    public final List<VoucherLedgerEntry> ledger = new ArrayList<>();
    public final List<String> matchRecords = new ArrayList<>();
    public String lastAction = "";

    public VoucherState(long seed, int dayIndex, Map<String, Integer> sharedItems) {
        this.seed = seed;
        this.rngState = seed;
        this.dayIndex = dayIndex;
        this.items = sharedItems != null ? sharedItems : new TreeMap<>();
    }

    public long nextRandom() {
        long z = (rngState += 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public int nextInt(int bound) {
        if (bound <= 0) {
            return 0;
        }
        return (int) ((nextRandom() >>> 11) % bound);
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M8V|seed=").append(seed)
                .append(",rng=").append(rngState).append(",day=").append(dayIndex)
                .append(",balance=").append(balance)
                .append(",mailDelivered=").append(mailDelivered).append(",mailUnread=").append(mailUnread)
                .append(",mailClaimed=").append(mailClaimed).append(",mailTitle=").append(mailTitle)
                .append(",totalIncome=").append(totalIncome).append(",totalExpense=").append(totalExpense)
                .append(",nextSeq=").append(nextLedgerSeq)
                .append(",dailyTotalIncome=").append(dailyTotalIncome)
                .append(",gamesToday=").append(gamesToday).append(",spiritUseToday=").append(spiritUseToday)
                .append(",atlasOpenToday=").append(atlasOpenToday)
                .append(",matchFirstWinDone=").append(matchFirstWinDone)
                .append(",pveRewardsLeft=").append(pveRewardsLeft).append(",lastAction=").append(lastAction);
        sb.append("|items=").append(mapStr(items));
        sb.append("|chIncome=").append(mapStr(dailyChannelIncome));
        sb.append("|dailyAct=").append(mapStr(dailyActivityBought));
        sb.append("|claimedTasks=").append(claimedTasks).append("|actOnce=").append(activityOnceClaimed);
        StringBuilder led = new StringBuilder();
        for (VoucherLedgerEntry e : ledger) {
            if (led.length() > 0) {
                led.append(';');
            }
            led.append(e.toTrace());
        }
        sb.append("|ledger=").append(led);
        sb.append("|matches=").append(String.join(";", matchRecords));
        return sb.toString();
    }

    private static String mapStr(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (var e : new TreeMap<>(m).entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.append('}').toString();
    }
}
