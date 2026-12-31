package com.sgsreplica.core.m13;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** M13-1 PVE 活动场全量状态：3 人组队/休闲单人、每日 2 次奖励、禁将、特权与兑换，进 stateTrace()。 */
public final class M13PveState {
    public static final String MODE_TEAM = "3人组队闯关";
    public static final String MODE_SOLO = "休闲单人";
    public static final int DAILY_REWARD_LIMIT = 2;
    public static final int STAGE_COUNT = 12;

    public long seed;
    public long rngState;
    public int dayIndex;
    public long lastResetDay = -1L;
    public String activeMode = MODE_TEAM;
    public int dailyRewardLeft = DAILY_REWARD_LIMIT;
    public int totalClears;
    public int stageIndex;
    public int bpExpGained;
    public int generalPrivilegeTier;
    public int spiritPrivilegeTier;
    public int lastKillHeal;
    public int lastKillDraw;
    public long lastClearMs = -1L;
    public String lastAction = "INIT";

    public final TreeSet<Integer> bannedGenerals = new TreeSet<>();
    public final TreeSet<String> clearedStages = new TreeSet<>();
    public final TreeSet<String> exchangedRewards = new TreeSet<>();
    public final List<Integer> activeLineup = new ArrayList<>();

    public M13PveState(long seed, int dayIndex) {
        this.seed = seed;
        this.rngState = seed ^ 0x71A3C5L;
        this.dayIndex = dayIndex;
    }

    public long nextRandom() {
        long z = (rngState += 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M13PVE|seed=").append(seed)
                .append(",rng=").append(rngState).append(",day=").append(dayIndex)
                .append(",resetDay=").append(lastResetDay)
                .append(",mode=").append(activeMode)
                .append(",rewardsLeft=").append(dailyRewardLeft)
                .append(",clears=").append(totalClears).append(",stage=").append(stageIndex)
                .append(",bpExp=").append(bpExpGained)
                .append(",genPriv=").append(generalPrivilegeTier)
                .append(",spiritPriv=").append(spiritPrivilegeTier)
                .append(",killHeal=").append(lastKillHeal).append(",killDraw=").append(lastKillDraw)
                .append(",lastMs=").append(lastClearMs).append(",lastAction=").append(lastAction)
                .append("|banned=").append(bannedGenerals)
                .append("|cleared=").append(clearedStages)
                .append("|exchanged=").append(exchangedRewards)
                .append("|lineup=").append(activeLineup);
        return sb.toString();
    }
}
