package com.sgsreplica.core.m5;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** M5-2 纳贤与如意签离线规则（官方结构对齐，消耗数值含本地仿真标注）。 */
public final class M52NaxianQianOps {
    public static final int NAXIAN_TARGET = 120;
    public static final int NAXIAN_DISCOUNT1 = 200;
    public static final int NAXIAN_DISCOUNT2 = 500;
    /** 第 3 次起单次纳贤假元宝价（本地仿真标准价）。 */
    public static final int NAXIAN_NORMAL_COST = 600;
    public static final int NAXIAN_TEN_COST = 6000;
    public static final int DAILY_LIMIT = 10;
    public static final long DAILY_ITEM_PRICE = 100L;

    private final M52LotteryState s;

    public M52NaxianQianOps(M52LotteryState state) { this.s = state; }

    /** 每日限购购买假纳贤令（每日限购 DAILY_LIMIT 次）。 */
    public boolean buyDailyTicket() {
        if (s.dailyBought >= DAILY_LIMIT) return false;
        if (s.yuanbao < DAILY_ITEM_PRICE) return false;
        s.yuanbao -= DAILY_ITEM_PRICE;
        s.items.merge("naxian_ticket", 1, Integer::sum);
        s.dailyBought++;
        return true;
    }

    public boolean nextDay() {
        if (s.naxianDrawsToday < 0) return false;
        s.dayIndex++;
        s.naxianDrawsToday = 0;
        s.naxianDiscountUsedToday = 0;
        s.dailyBought = 0;
        return true;
    }

    /** 单次纳贤：优先专属令（指定武将且开启 useSpecial）→ 通用纳贤令 → 假元宝（前两次折扣 200/500）。 */
    public String drawNaxianSingle(String heroKey, boolean useSpecial) {
        String mode;
        if (useSpecial && s.naxianSpecialTickets.getOrDefault(heroKey, 0) > 0) {
            s.naxianSpecialTickets.merge(heroKey, -1, Integer::sum);
            mode = "SPECIAL_TICKET";
        } else if (s.items.getOrDefault("naxian_ticket", 0) > 0) {
            s.items.merge("naxian_ticket", -1, Integer::sum);
            mode = "TICKET";
        } else {
            int disc = s.naxianDiscountUsedToday;
            int cost = disc == 0 ? NAXIAN_DISCOUNT1 : disc == 1 ? NAXIAN_DISCOUNT2 : NAXIAN_NORMAL_COST;
            if (s.yuanbao < cost) return "INSUFFICIENT";
            s.yuanbao -= cost;
            s.naxianDiscountUsedToday++;
            mode = "YUANBAO_" + cost;
        }
        s.naxianDrawsToday++;
        addNaxianProgress(heroKey, 1);
        // 抽奖结果：5%（本地仿真概率）出目标武将，重复转 5 个道具碎片，否则给普通道具
        int roll = s.nextIntBound(100);
        if (roll < 5) {
            if (s.ownedGenerals.contains(heroKey)) {
                s.items.merge("general_shard_sim", 5, Integer::sum);
                return "DUP_GENERAL_TO_SHARD|" + mode;
            }
            s.ownedGenerals.add(heroKey);
            return "NEW_GENERAL|" + mode;
        }
        s.items.merge("naxian_normal_box", 1, Integer::sum);
        return "NORMAL_BOX|" + mode;
    }

    /** 十连纳贤：逐个执行单抽逻辑（共享 PRNG 与折扣序列）；资源不足则整次拒绝返回空列表。 */
    public List<String> drawNaxianTen(String heroKey, boolean useSpecial) {
        // 预检十连可支付能力（避免扣到一半才失败）
        int need = estimateTenCost(heroKey, useSpecial);
        if (s.yuanbao < need) return List.of();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < 10; i++) out.add(drawNaxianSingle(heroKey, useSpecial));
        return out;
    }

    private int estimateTenCost(String heroKey, boolean useSpecial) {
        int cost = 0, draws = s.naxianDrawsToday, disc = s.naxianDiscountUsedToday;
        int special = useSpecial ? s.naxianSpecialTickets.getOrDefault(heroKey, 0) : 0;
        int tickets = s.items.getOrDefault("naxian_ticket", 0);
        for (int i = 0; i < 10; i++) {
            if (special > 0) { special--; continue; }
            if (tickets > 0) { tickets--; continue; }
            int c = disc == 0 ? NAXIAN_DISCOUNT1 : disc == 1 ? NAXIAN_DISCOUNT2 : NAXIAN_NORMAL_COST;
            disc++;
            cost += c;
            draws++;
        }
        return cost;
    }

    public void addNaxianProgress(String heroKey, int delta) {
        s.naxianProgress.merge(heroKey, delta, Integer::sum);
    }

    public int naxianProgress(String heroKey) { return s.naxianProgress.getOrDefault(heroKey, 0); }

    /** 累计纳贤满 NAXIAN_TARGET 领奖一次（本地仿真奖励：假玉玺+假活动券），防重复。 */
    public boolean claimNaxianReward(String heroKey) {
        if (s.naxianClaimed.contains(heroKey)) return false;
        if (naxianProgress(heroKey) < NAXIAN_TARGET) return false;
        s.naxianClaimed.add(heroKey);
        s.yuXi += 2L;
        s.activityTicket += 10L;
        return true;
    }

    // ---- 如意签（金瑶签/如意签/凡木签三签筒，无放回签池） ----

    public static final String[] QIAN_ITEMS = {"qian_gold", "qian_ruyi", "qian_fan"};
    public static final long[] RUYI_LIAN_VALUES = {0L, 2000L, 1500L, 1000L};

    public static final List<String> TUBE_IDS = List.of("gold", "ruyi", "fan");

    public int remainingTickets(String tubeId) {
        int[] a = s.tubePool.get(tubeId);
        if (a == null) return 0;
        return a[0] + a[1] + a[2] + a[3];
    }

    public boolean isTubeClosed(String tubeId) { return s.closedTubes.contains(tubeId) || remainingTickets(
            tubeId) <= 0; }

    /** 签筒概率公示（当前四档签数/剩余总签数，未关闭筒求和恒为 1.0）。 */
    public Map<String, Double> tubeProbabilities(String tubeId) {
        int[] a = s.tubePool.get(tubeId);
        Map<String, Double> m = new LinkedHashMap<>();
        if (a == null) return m;
        int total = remainingTickets(tubeId);
        String[] names = {"grand", "daJi", "zhongJi", "xiaoJi"};
        for (int i = 0; i < 4; i++) m.put(names[i], total <= 0 ? 0.0 : a[i] * 1.0 / total);
        return m;
    }

    /**
     * 单抽一签：消耗对应签材；抽中大奖→该签筒关闭并发大奖道具；未中大奖→移出该签，按大吉/中吉/小吉发如意莲。
     * 返回 `GRAND|<item>` 或 `LIAN|<count>` 或 `CLOSED` / `INSUFFICIENT`。
     */
    public String drawQian(String tubeId) {
        int[] pool = s.tubePool.get(tubeId);
        int itemIdx = TUBE_IDS.indexOf(tubeId);
        if (pool == null || itemIdx < 0) return "CLOSED";
        if (isTubeClosed(tubeId)) return "CLOSED";
        String itemKey = QIAN_ITEMS[itemIdx];
        int have = s.items.getOrDefault(itemKey, 0);
        if (have <= 0) return "INSUFFICIENT";
        s.items.put(itemKey, have - 1);
        int total = remainingTickets(tubeId);
        int r = s.nextIntBound(total);
        int chosen = 0;
        for (int i = 0; i < 4; i++) {
            if (r < pool[i]) { chosen = i; break; }
            r -= pool[i];
        }
        pool[chosen]--;
        if (chosen == 0) {
            s.closedTubes.add(tubeId);
            String prize = "qian_grand_" + tubeId;
            s.items.merge(prize, 1, Integer::sum);
            return "GRAND|" + prize;
        }
        long lian = RUYI_LIAN_VALUES[chosen];
        s.ruyiLian += lian;
        return "LIAN|" + lian + "|" + chosen;
    }
}
