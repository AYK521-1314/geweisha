package com.sgsreplica.core.m5;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * M5-2 抽奖与兑换离线仿真状态（纯数据）：假货币（元宝/绑元/活动券/如意莲/宣毫/玉玺）与假道具、
 * 纳贤多任务进度/专属令/每日折扣、三签筒签池、夺宝各转盘独立吉运与累抽、群英绘卷与藏卷阁、
 * 已拥有武将/皮肤、每日限购计数。全部纳入 stateTrace()。
 */
public final class M52LotteryState {
    public long seed;
    public long rngState;
    public int dayIndex;
    public long yuanbao = 20000L;
    public long bindYuan = 3000L;
    public long activityTicket = 0L;
    public long ruyiLian = 0L;
    public long xuanhao = 40L;
    public long yuXi = 30L;
    public final Map<String, Integer> items = new TreeMap<>();

    // 祈福与通用拥有集合、每日限购
    public int prayCount;
    public int prayPity;
    public final TreeSet<String> ownedGenerals = new TreeSet<>();
    public int dailyBought;

    // 纳贤
    public final Map<String, Integer> naxianProgress = new TreeMap<>();
    public final Map<String, Integer> naxianSpecialTickets = new TreeMap<>();
    public final TreeSet<String> naxianClaimed = new TreeSet<>();
    public int naxianDrawsToday;
    public int naxianDiscountUsedToday;

    // 如意签：筒名 -> [大奖, 大吉, 中吉, 小吉] 剩余签数；已关闭签筒集合
    public final Map<String, int[]> tubePool = new LinkedHashMap<>();
    public final TreeSet<String> closedTubes = new TreeSet<>();

    // 夺宝：转盘 ID -> 吉运进度 / 累计次数
    public final Map<String, Integer> wheelJiyun = new TreeMap<>();
    public final Map<String, Integer> wheelDraws = new TreeMap<>();
    public final TreeSet<String> wheelClaimed = new TreeSet<>();

    // 群英绘卷与藏卷阁
    public int paintDrawTotal;
    public final TreeSet<Integer> paintBoxClaimed = new TreeSet<>();
    public final List<String> hiddenSkins = new ArrayList<>();
    public final TreeSet<String> ownedSkins = new TreeSet<>();
    public long skinShards;

    public M52LotteryState(long seed, int startDay) {
        this.seed = seed;
        this.rngState = seed ^ 0x9e3779b97f4a7c15L;
        this.dayIndex = startDay;
        initTubes();
    }

    private void initTubes() {
        // 金瑶签 1/5/25/69（官方公告配置）；其余两筒为本地仿真签数配置
        tubePool.put("gold", new int[]{1, 5, 25, 69});
        tubePool.put("ruyi", new int[]{1, 8, 30, 61});
        tubePool.put("fan", new int[]{1, 12, 40, 47});
    }

    public static M52LotteryState freshDefault(long seed, int day) {
        M52LotteryState s = new M52LotteryState(seed, day);
        // 初始假道具/签材/券配置（本地仿真初始发放）
        s.items.put("qian_gold", 200);
        s.items.put("qian_ruyi", 200);
        s.items.put("qian_fan", 200);
        s.items.put("treasure_coupon", 1200);
        s.items.put("naxian_ticket", 30);
        s.naxianSpecialTickets.put("sim_yanghuiyu", 3);
        return s;
    }

    /** 确定性 SplitMix64 推进一步并返回 64 位随机数（跨子引擎共享同一 rngState）。 */
    public long nextRandom() {
        long z = (rngState += 0x9e3779b97f4a7c15L);
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    public int nextIntBound(int bound) {
        if (bound <= 0) throw new IllegalArgumentException("bound 必须为正");
        return (int) Math.floorMod(nextRandom(), (long) bound);
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("M5S2|");
        sb.append("day=").append(dayIndex).append(",yb=").append(yuanbao).append(",by=").append(bindYuan)
                .append(",tk=").append(activityTicket).append(",lian=").append(ruyiLian)
                .append(",xh=").append(xuanhao).append(",yuxi=").append(yuXi)
                .append(",pray=").append(prayCount).append(",").append(prayPity)
                .append(",dailyBought=").append(dailyBought).append(",nxToday=").append(naxianDrawsToday)
                .append(",").append(naxianDiscountUsedToday).append(",paintTotal=").append(paintDrawTotal)
                .append(",shards=").append(skinShards).append(",rng=").append(rngState).append('|');
        sb.append("items=").append(mapStr(items)).append(";nxP=").append(mapStr(naxianProgress))
                .append(";nxT=").append(mapStr(naxianSpecialTickets)).append(";nxC=").append(naxianClaimed)
                .append(";tube=").append(tubeStr()).append(";closed=").append(closedTubes)
                .append(";jy=").append(mapStr(wheelJiyun)).append(";wd=").append(mapStr(wheelDraws))
                .append(";wc=").append(wheelClaimed).append(";pb=").append(paintBoxClaimed)
                .append(";hidden=").append(hiddenSkins).append(";skins=").append(ownedSkins)
                .append(";owned=").append(ownedGenerals);
        return sb.toString();
    }

    private String tubeStr() {
        StringBuilder sb = new StringBuilder("{");
        for (Map.Entry<String, int[]> e : new TreeMap<>(tubePool).entrySet()) {
            int[] a = e.getValue();
            sb.append(e.getKey()).append(':').append(a[0]).append(',').append(a[1]).append(',')
                    .append(a[2]).append(',').append(a[3]).append(';');
        }
        return sb.append('}').toString();
    }

    private static String mapStr(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder("{");
        for (Map.Entry<String, Integer> e : new TreeMap<>(m).entrySet()) {
            sb.append(e.getKey()).append(':').append(e.getValue()).append(',');
        }
        return sb.append('}').toString();
    }
}
