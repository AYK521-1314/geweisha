package com.sgsreplica.core.m12;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** M12-3/4 招募、纳贤、祈福、官阶、战令月卡与代金券经济全量状态，全部字段进 stateTrace()。 */
public final class M12AcquisitionState {
    public long seed;
    public long rngState;
    public int dayIndex;
    public int naxianDrawsToday;
    public int naxianDiscountUsedToday;
    public int prayCount;
    public int freePrayUsedToday;
    public long lastFreePrayMs = -1L;
    public int passBoxClaimed;
    public int huangDouDraws;
    public String lastAction = "INIT";

    /** 共享道具仓库（与 VoucherState.items 同一引用，保证 1:1 代金券闭环一致）。 */
    public final Map<String, Integer> items;

    public final TreeSet<Integer> recruitHistory = new TreeSet<>();
    public final TreeSet<Integer> monthBoxHeroes = new TreeSet<>();
    public final TreeSet<String> ownedSkins = new TreeSet<>();
    public final TreeSet<String> rankRewardClaimed = new TreeSet<>();
    public final TreeSet<String> memberLoginClaimed = new TreeSet<>();
    public final TreeMap<Integer, Integer> naxianProgressById = new TreeMap<>();
    public final TreeSet<Integer> naxianClaimed = new TreeSet<>();

    /** 祈福结果历史（仅记录类别，概率公示与本地仿真分离）。 */
    public final List<String> prayResults = new ArrayList<>();

    public M12AcquisitionState(long seed, int dayIndex, Map<String, Integer> sharedItems) {
        this.seed = seed;
        this.rngState = seed ^ 0x51A7B11L;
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
        return bound <= 0 ? 0 : (int) ((nextRandom() >>> 11) % bound);
    }

    public void nextDay() {
        dayIndex++;
        naxianDrawsToday = 0;
        naxianDiscountUsedToday = 0;
        freePrayUsedToday = 0;
        lastAction = "m12_next_day_" + dayIndex;
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M12ACQ|seed=").append(seed)
                .append(",rng=").append(rngState).append(",day=").append(dayIndex)
                .append(",naxDraws=").append(naxianDrawsToday)
                .append(",naxDisc=").append(naxianDiscountUsedToday)
                .append(",prayCount=").append(prayCount)
                .append(",freePray=").append(freePrayUsedToday)
                .append(",lastFreePray=").append(lastFreePrayMs)
                .append(",passBox=").append(passBoxClaimed)
                .append(",huangDou=").append(huangDouDraws)
                .append(",lastAction=").append(lastAction)
                .append("|items=").append(items)
                .append("|recruit=").append(recruitHistory)
                .append("|monthBox=").append(monthBoxHeroes)
                .append("|skins=").append(ownedSkins)
                .append("|rankClaimed=").append(rankRewardClaimed)
                .append("|memberClaimed=").append(memberLoginClaimed)
                .append("|naxProg=").append(naxianProgressById)
                .append("|naxClaimed=").append(naxianClaimed)
                .append("|prayResults=").append(prayResults);
        return sb.toString();
    }
}
