package com.sgsreplica.core.m5;

import java.util.List;

/** M5-2 夺宝转盘、群英绘卷（藏卷阁）与祈福离线规则（本地仿真数值）。 */
public final class M52DuoBaoPaintOps {
    public static final int[] WHEEL_MILESTONES = {40, 80, 160, 240};
    public static final int[] PAINT_MILESTONES = {20, 50, 100};
    public static final int PRAY_PITY = 50;

    private final M52LotteryState s;

    public M52DuoBaoPaintOps(M52LotteryState state) { this.s = state; }

    /** 夺宝：count=1 扣夺宝券*5，count=10 扣夺宝券*50；券不足返回 false 不扣费。 */
    public boolean duoBaoDraw(String wheelId, int count) {
        if (count != 1 && count != 10) return false;
        int cost = count == 1 ? 5 : 50;
        int have = s.items.getOrDefault("treasure_coupon", 0);
        if (have < cost) return false;
        s.items.put("treasure_coupon", have - cost);
        for (int i = 0; i < count; i++) oneDuoBao(wheelId);
        return true;
    }

    private void oneDuoBao(String wheelId) {
        int jy = s.wheelJiyun.getOrDefault(wheelId, 0);
        if (jy >= 100) {
            // 吉运达到 100 后下一次必得吉运道具，吉运清零重新累计
            s.wheelJiyun.put(wheelId, 0);
            s.items.merge("jiyun_relic", 1, Integer::sum);
        } else {
            s.wheelJiyun.put(wheelId, jy + 1);
            int shard = 1 + s.nextIntBound(3);
            s.items.merge("treasure_item_shard", shard, Integer::sum);
        }
        s.wheelDraws.merge(wheelId, 1, Integer::sum);
    }

    public int wheelJiyun(String wheelId) { return s.wheelJiyun.getOrDefault(wheelId, 0); }
    public int wheelDraws(String wheelId) { return s.wheelDraws.getOrDefault(wheelId, 0); }

    /** 夺宝累抽返场奖励（40/80/160/240，防重复）。 */
    public boolean claimWheelMilestone(String wheelId, int milestone) {
        String key = wheelId + ":" + milestone;
        boolean valid = false;
        for (int m : WHEEL_MILESTONES) if (m == milestone) valid = true;
        if (!valid || s.wheelClaimed.contains(key)) return false;
        if (wheelDraws(wheelId) < milestone) return false;
        s.wheelClaimed.add(key);
        s.items.merge("wheel_return_box_" + milestone, 1, Integer::sum);
        s.yuanbao += 200L;
        return true;
    }

    // ---- 群英绘卷与藏卷阁 ----

    /** 群英绘卷：count=1 耗宣毫*1，count=10 耗宣毫*10；宣毫不足返回 false。 */
    public boolean paintDraw(int count) {
        if (count != 1 && count != 10) return false;
        if (s.xuanhao < count) return false;
        s.xuanhao -= count;
        for (int i = 0; i < count; i++) onePaint();
        return true;
    }

    private void onePaint() {
        s.paintDrawTotal++;
        int r = s.nextIntBound(100);
        if (r < 25) {
            // 抽得皮肤 → 先入藏卷阁，须手动领取才正式收录（本地仿真皮肤 ID）
            int skinIdx = s.nextIntBound(12);
            s.hiddenSkins.add("skin_sim_" + skinIdx);
        } else {
            long shards = 5L + s.nextIntBound(16);
            s.skinShards += shards;
        }
    }

    /** 藏卷阁手动领取指定下标的待领皮肤（按下标移除，防越界/重复）。 */
    public boolean claimHiddenSkin(int index) {
        if (index < 0 || index >= s.hiddenSkins.size()) return false;
        String id = s.hiddenSkins.remove(index);
        s.ownedSkins.add(id);
        return true;
    }

    /** 藏卷阁一键领取全部待领皮肤，返回实际领取件数。 */
    public int claimAllHiddenSkins() {
        int n = s.hiddenSkins.size();
        for (String id : s.hiddenSkins) s.ownedSkins.add(id);
        s.hiddenSkins.clear();
        return n;
    }

    /** 累计绘卷达档位额外领传说皮肤盒（防重复）。 */
    public boolean claimPaintLegendBox(int milestone) {
        boolean valid = false;
        for (int m : PAINT_MILESTONES) if (m == milestone) valid = true;
        if (!valid || s.paintBoxClaimed.contains(milestone)) return false;
        if (s.paintDrawTotal < milestone) return false;
        s.paintBoxClaimed.add(milestone);
        s.items.merge("legend_skin_box", 1, Integer::sum);
        return true;
    }

    /** 活动结束：累计抽取次数与对应领取标记重置；已收录皮肤与藏卷阁保留。 */
    public void endPaintActivity() {
        s.paintDrawTotal = 0;
        s.paintBoxClaimed.clear();
    }

    // ---- 祈福与玉玺/寻宝兑换、结转 ----

    /** 祈福：活动券*1 或元宝 200（本地仿真价），保底 PRAY_PITY 抽必得祈福武将（本地仿真武将池）。 */
    public boolean prayOnce() {
        boolean paid = false;
        if (s.activityTicket >= 1) { s.activityTicket--; paid = true; }
        else if (s.yuanbao >= 200) { s.yuanbao -= 200; paid = true; }
        if (!paid) return false;
        s.prayCount++;
        s.prayPity++;
        int pityThreshold = PRAY_PITY;
        boolean hit = s.prayPity >= pityThreshold || s.nextIntBound(100) < 8;
        if (hit) {
            s.prayPity = 0;
            String g = "pray_sim_general_" + s.nextIntBound(6);
            if (s.ownedGenerals.contains(g)) s.items.merge("general_shard_sim", 5, Integer::sum);
            else s.ownedGenerals.add(g);
        }
        return true;
    }

    /** 寻宝阁/传世玉玺兑换：耗假玉玺，不可重复兑换已拥有武将。 */
    public boolean exchangeWithYuXi(String generalId, long cost) {
        if (generalId == null || generalId.isBlank() || cost <= 0) return false;
        if (s.ownedGenerals.contains(generalId)) return false;
        if (s.yuXi < cost) return false;
        s.yuXi -= cost;
        s.ownedGenerals.add(generalId);
        return true;
    }

    /** 寻宝阁元宝档兑换（本地仿真假货币兑换，不可重复获得已拥有武将）。 */
    public boolean exchangeTreasureWithYuanbao(String generalId, long cost) {
        if (generalId == null || generalId.isBlank() || cost <= 0) return false;
        if (s.ownedGenerals.contains(generalId) || s.yuanbao < cost) return false;
        s.yuanbao -= cost;
        s.ownedGenerals.add(generalId);
        return true;
    }

    /** 跨期结转：未消耗玉玺原样保留结转下期，仅重置活动期次数（绘卷累计按官方重置）。 */
    public void carryOverNextPeriod() {
        endPaintActivity();
        s.prayCount = 0;
        s.prayPity = 0;
    }

    public List<String> hiddenSnapshot() { return List.copyOf(s.hiddenSkins); }
}
