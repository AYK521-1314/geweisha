package com.sgsreplica.core.m5;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * M5-3 商城/兑换/模拟充值/战令月卡/PVE/武将练习/图鉴/公会包裹离线仿真状态。
 * 全部使用假货币与假道具，固定种子 SplitMix64 可复现，全字段纳入 stateTrace()。
 */
public final class M5ShopState {
    public long seed;
    public long rngState;
    public int dayIndex;

    // 假货币与积分（非真实支付）
    public long yuanbao = 30000L;
    public long bindYuan = 2000L;
    public long douPoints = 0L;
    public long gloryPoints = 120L;
    public long activitySpend = 0L;      // 活动消费计数（先享购补齐元宝明确不计入）

    public final Map<String, Integer> items = new TreeMap<>();
    public final Map<String, Integer> dailyBought = new TreeMap<>();
    public final Map<String, Integer> totalBought = new TreeMap<>();
    public final Map<String, Integer> installmentPaid = new TreeMap<>();
    public final TreeSet<String> installmentDone = new TreeSet<>();
    public long simRechargeTotalYuan = 0L;

    // 战令与月卡
    public int bpExp;
    public final TreeSet<Integer> bpClaimed = new TreeSet<>();
    public final TreeSet<String> bpExchangeDone = new TreeSet<>();
    public final Map<String, Integer> beansShow = new TreeMap<>();
    public int upgradeCoupons;
    public int monthCardExpireDay = -1;
    public int monthCardLastClaimDay = -1;
    public final TreeSet<String> monthExchangeDone = new TreeSet<>();

    // PVE 与练习
    public int playerLevel = 35;
    public int pveRewardLeft = 2;
    public int pveTotalWins;
    public final List<String> practiceGenerals = new ArrayList<>(List.of("g1", "g2", "g3", "g4"));
    public final List<String> pendingPracticeGenerals = new ArrayList<>(List.of("g1", "g2", "g3", "g4"));
    public int practiceTimeSec = 15;
    public int pendingPracticeTimeSec = 15;
    public boolean practiceInGame;
    public boolean practiceFirstRound = true;
    public int practiceHandSwaps;
    public int playerWins;           // 隔离校验基准字段（练习绝不写）
    public int rankPoints = 1000;    // 段位积分（练习隔离）
    public int taskProgress;         // 任务进度（练习隔离）

    // 图鉴与公会/包裹
    public final TreeSet<String> jieFormActive = new TreeSet<>();
    public final TreeSet<String> ownedGuildItems = new TreeSet<>();
    public boolean guildResetDone;
    public int goldTickets = 3;

    public M5ShopState(long seed, int dayIndex) {
        this.seed = seed;
        this.rngState = seed ^ 0x9e3779b97f4a7c15L;
        this.dayIndex = dayIndex;
    }

    public long nextRandom() {
        long z = (rngState += 0x9e3779b97f4a7c15L);
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    public int nextIntBound(int bound) { return (int) Math.floorMod(nextRandom(), (long) bound); }

    /** 战斗外隔离基准快照（武将练习校验数据隔离专用）。 */
    public String isolatedGuardTrace() {
        return "lv=" + playerLevel + ",w=" + playerWins + ",rank=" + rankPoints + ",task=" + taskProgress
                + ",yb=" + yuanbao + ",by=" + bindYuan + ",items=" + items.size() + ",exp=" + bpExp;
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M5S3|");
        sb.append("day=").append(dayIndex).append(",yb=").append(yuanbao).append(",by=").append(bindYuan)
                .append(",dou=").append(douPoints).append(",glory=").append(gloryPoints).append(",spend=").append(
                        activitySpend)
                .append(",rch=").append(simRechargeTotalYuan).append(",bpExp=").append(bpExp)
                .append(",mcExp=").append(monthCardExpireDay).append(",mcLast=").append(monthCardLastClaimDay)
                .append(",cpn=").append(upgradeCoupons).append(",lv=").append(playerLevel).append(",pveL=").append(
                        pveRewardLeft)
                .append(",pveW=").append(pveTotalWins).append(",t=").append(practiceTimeSec).append(",pt=")
                .append(pendingPracticeTimeSec).append(",inG=").append(practiceInGame).append(",fr=")
                .append(practiceFirstRound).append(",swaps=").append(practiceHandSwaps).append(",wins=")
                .append(playerWins).append(",rank=").append(rankPoints).append(",task=").append(taskProgress)
                .append(",grst=").append(guildResetDone).append(",goldT=").append(goldTickets)
                .append(",rng=").append(rngState).append('|');
        sb.append("items=").append(mapStr(items)).append(";db=").append(mapStr(dailyBought))
                .append(";tb=").append(mapStr(totalBought)).append(";ip=").append(mapStr(installmentPaid))
                .append(";idone=").append(installmentDone).append(";bpc=").append(bpClaimed)
                .append(";bpe=").append(bpExchangeDone).append(";bs=").append(mapStr(beansShow))
                .append(";mcd=").append(monthExchangeDone).append(";pg=").append(practiceGenerals)
                .append(";ppg=").append(pendingPracticeGenerals).append(";jie=").append(jieFormActive)
                .append(";ogi=").append(ownedGuildItems);
        return sb.toString();
    }

    private static String mapStr(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder("{");
        for (Map.Entry<String, Integer> e : new TreeMap<>(m).entrySet()) {
            sb.append(e.getKey()).append(':').append(e.getValue()).append(',');
        }
        return sb.append('}').toString();
    }
}
