package com.sgsreplica.core.m7;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** M7 将灵离线仿真全量状态：固定种子 SplitMix64、假货币假道具，所有可持久字段纳入 stateTrace()。 */
public final class SpiritState {
    public long seed;
    public long rngState;
    public int dayIndex;
    public String periodId = "P1";
    public int nextUid = 1;
    public int nextEquipUid = 1;

    public long yuanbao = 50000L;
    public long gmVouchers = 1280L;
    public boolean gmMode = true;
    public long gmSimRechargeFlow;
    public long ruyiLotus = 0L;
    /** 假道具与将灵碎片统一仓库（可与 M52LotteryState.items / M5ShopState.items 共享同一 Map 引用）。 */
    public final Map<String, Integer> items;

    public final List<SpiritInstance> spirits = new ArrayList<>();
    public final List<SpiritEquipment> equips = new ArrayList<>();
    public final TreeSet<String> atlas = new TreeSet<>();
    public int activeSpiritUid;
    public int gongxinSpiritUid;   // 出战将灵的第二输出技能挂载标记（预览用）

    public int huanlingValue;
    public int totalHuanlingDraws;
    public int totalRebirths;
    public int spiritUpPity;
    public int shardUpPity;
    public int rebirthPity;
    public int rebirthToday;

    public final Map<String, Integer> dailyBought = new TreeMap<>();
    public final TreeSet<String> drawMilestones = new TreeSet<>();
    public final TreeSet<String> rebirthMilestones = new TreeSet<>();
    public final TreeSet<String> exchangedSpecific = new TreeSet<>();

    public final Map<Integer, Long> cornLastMinute = new TreeMap<>();

    // 锻造与家园
    public int forgeProficiency;
    public int forgeCriticalValue;
    public int maxUnlockedForgeQuality = 1;
    public int totalForged;
    public int totalDecomposed;
    public int criticalHits;
    public long homeLastProduceMinute = -1;

    // 吞噬与审计
    public String pendingDevourToken = "";
    public boolean devourInProgress;
    public int devourCount;
    public int materialLevelTreatedAsOneTotal;
    public String lastDevourSummary = "";
    public String lastAction = "";

    public SpiritState(long seed, int dayIndex, Map<String, Integer> sharedItems) {
        this.seed = seed;
        this.rngState = seed;
        this.dayIndex = dayIndex;
        this.items = sharedItems != null ? sharedItems : new TreeMap<>();
    }

    /** 与 M5-2 同口径的 SplitMix64 推进一步。 */
    public long nextRandom() {
        long z = (rngState += 0x9E3779B97F4A7C15L);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public int nextInt(int bound) {
        if (bound <= 0) return 0;
        return (int) ((nextRandom() >>> 11) % bound);
    }

    public int itemCount(String key) {
        return items.getOrDefault(key, 0);
    }

    public void addItem(String key, int delta) {
        int n = items.getOrDefault(key, 0) + delta;
        if (n <= 0) items.remove(key); else items.put(key, n);
    }

    public SpiritInstance findSpirit(int uid) {
        for (SpiritInstance s : spirits) {
            if (s.uid == uid) return s;
        }
        return null;
    }

    public SpiritEquipment findEquip(int equipUid) {
        for (SpiritEquipment e : equips) {
            if (e.equipUid == equipUid) return e;
        }
        return null;
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M7S|seed=").append(seed)
                .append(",rng=").append(rngState).append(",day=").append(dayIndex)
                .append(",period=").append(periodId).append(",nu=").append(nextUid).append(",ne=").append(
                        nextEquipUid)
                .append(",yb=").append(yuanbao).append(",gmv=").append(gmVouchers).append(",gmm=").append(gmMode)
                .append(",gmf=").append(gmSimRechargeFlow).append(",ruyi=").append(ruyiLotus)
                .append(",hv=").append(huanlingValue).append(",td=").append(totalHuanlingDraws)
                .append(",tr=").append(totalRebirths).append(",sp=").append(spiritUpPity)
                .append(",shp=").append(shardUpPity).append(",rp=").append(rebirthPity)
                .append(",rt=").append(rebirthToday).append(",as=").append(activeSpiritUid)
                .append(",fp=").append(forgeProficiency).append(",cv=").append(forgeCriticalValue)
                .append(",fu=").append(maxUnlockedForgeQuality).append(",tf=").append(totalForged)
                .append(",tdc=").append(totalDecomposed).append(",ch=").append(criticalHits)
                .append(",hlm=").append(homeLastProduceMinute).append(",dcnt=").append(devourCount)
                .append(",mt1=").append(materialLevelTreatedAsOneTotal)
                .append(",pt=").append(pendingDevourToken).append(",din=").append(devourInProgress)
                .append(",lds=").append(lastDevourSummary).append(",la=").append(lastAction);
        sb.append("|items=").append(mapStr(items));
        sb.append("|daily=").append(mapStr(dailyBought));
        StringBuilder sp = new StringBuilder();
        for (SpiritInstance s : sortedSpirits()) {
            if (sp.length() > 0) sp.append(';');
            sp.append(s.toRecord()).append(':').append(s.quality().name())
                    .append(":cl=").append(cornLastMinute.getOrDefault(s.uid, 0L));
        }
        sb.append("|spirits=").append(sp);
        StringBuilder eq = new StringBuilder();
        for (SpiritEquipment e : sortedEquips()) {
            if (eq.length() > 0) eq.append(';');
            eq.append(e.toRecord());
        }
        sb.append("|equips=").append(eq);
        sb.append("|atlas=").append(atlas)
                .append("|dm=").append(drawMilestones).append("|rm=").append(rebirthMilestones)
                .append("|ex=").append(exchangedSpecific);
        return sb.toString();
    }

    public List<SpiritInstance> sortedSpirits() {
        List<SpiritInstance> list = new ArrayList<>(spirits);
        list.sort((a, b) -> Integer.compare(a.uid, b.uid));
        return list;
    }

    public List<SpiritEquipment> sortedEquips() {
        List<SpiritEquipment> list = new ArrayList<>(equips);
        list.sort((a, b) -> Integer.compare(a.equipUid, b.equipUid));
        return list;
    }

    private static String mapStr(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder("{");
        boolean first = true;
        for (var e : new TreeMap<>(m).entrySet()) {
            if (!first) sb.append(',');
            first = false;
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.append('}').toString();
    }
}
