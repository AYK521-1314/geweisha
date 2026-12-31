package com.sgsreplica.core.m5;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * M5-3 商城/模拟充值/战令/月卡/先享购/庆典商城离线规则（纯假货币假道具，概率与价格均本地仿真数值）。
 */
public final class M5ShopOps {
    public record ShopItem(String id, String channel, long priceYuan, int dailyLimit, long douCost) {}

    /** 本地仿真商城目录：钜惠商城/积惠特卖/限时秒杀/庆典商城条目（价格均为假元宝/假黄豆积分）。 */
    public static final List<ShopItem> CATALOG = List.of(
            new ShopItem("mall_gift_a", "钜惠商城", 300L, 3, 0L),
            new ShopItem("mall_gift_b", "钜惠商城", 800L, 2, 0L),
            new ShopItem("special_a", "积惠特卖", 180L, 5, 0L),
            new ShopItem("flash_a", "限时秒杀", 99L, 1, 0L),
            new ShopItem("item_flash_b", "道具秒杀", 50L, 2, 0L),
            new ShopItem("cele_box", "庆典商城", 0L, 3, 60L)
    );

    private final M5ShopState s;

    public M5ShopOps(M5ShopState state) { this.s = state; }

    public static ShopItem findItem(String id) {
        for (ShopItem it : CATALOG) if (it.id().equals(id)) return it;
        return null;
    }

    public List<String> shopChannels() { return List.of("钜惠商城", "积惠特卖", "限时秒杀/道具秒杀", "庆典商城"); }

    /** 商城/限时秒杀购买：校验渠道目录、日限购、假元宝或黄豆积分余额。 */
    public boolean buyShopItem(String itemId) {
        ShopItem it = findItem(itemId);
        if (it == null) return false;
        int bought = s.dailyBought.getOrDefault(itemId, 0);
        if (bought >= it.dailyLimit()) return false;
        if (it.douCost() > 0) {
            if (s.douPoints < it.douCost()) return false;
            s.douPoints -= it.douCost();
        } else {
            if (s.yuanbao < it.priceYuan()) return false;
            s.yuanbao -= it.priceYuan();
            s.activitySpend += it.priceYuan();
        }
        s.dailyBought.merge(itemId, 1, Integer::sum);
        s.totalBought.merge(itemId, 1, Integer::sum);
        s.items.merge("goods_" + itemId, 1, Integer::sum);
        return true;
    }

    /** 模拟充值（纯离线假支付）：按本地仿真档位入账假元宝，绝不触发真实支付或网络请求。 */
    public boolean mockRecharge(int tier) {
        // 本地仿真档位：档位编号 1/2/3 -> 假元宝与赠送绑元，非官方充值价格表
        long addYb, giftBy, costSim;
        switch (tier) {
            case 1 -> { addYb = 300L; giftBy = 30L; costSim = 30L; }
            case 2 -> { addYb = 680L; giftBy = 100L; costSim = 68L; }
            case 3 -> { addYb = 1280L; giftBy = 300L; costSim = 128L; }
            default -> { return false; }
        }
        s.yuanbao += addYb;
        s.bindYuan += giftBy;
        s.simRechargeTotalYuan += costSim;
        return true;
    }

    // ---- 传世宝玉先享购（6.4.1 官方结构：分期支付，元宝补齐不计入活动消费） ----

    public static final int INSTALLMENT_PERIODS = 3;
    public static final long INSTALLMENT_EACH_YUAN = 600L;

    public boolean payInstallment(String goodsKey) {
        if (s.installmentDone.contains(goodsKey)) return false;
        int paid = s.installmentPaid.getOrDefault(goodsKey, 0);
        if (paid >= INSTALLMENT_PERIODS) return false;
        if (s.yuanbao < INSTALLMENT_EACH_YUAN) return false;
        s.yuanbao -= INSTALLMENT_EACH_YUAN;
        paid++;
        s.installmentPaid.put(goodsKey, paid);
        if (paid >= INSTALLMENT_PERIODS) {
            s.installmentDone.add(goodsKey);
            s.items.merge("xianxiang_" + goodsKey, 1, Integer::sum);
        }
        return true;
    }

    /** 元宝一次性补齐剩余分期（官方说明：元宝补齐分期不计入活动消费）。 */
    public boolean bailOutInstallment(String goodsKey) {
        if (s.installmentDone.contains(goodsKey)) return false;
        int paid = s.installmentPaid.getOrDefault(goodsKey, 0);
        int remain = INSTALLMENT_PERIODS - paid;
        if (remain <= 0) return false;
        long cost = remain * INSTALLMENT_EACH_YUAN;
        if (s.yuanbao < cost) return false;
        s.yuanbao -= cost; // 不增加 activitySpend
        s.installmentPaid.put(goodsKey, INSTALLMENT_PERIODS);
        s.installmentDone.add(goodsKey);
        s.items.merge("xianxiang_" + goodsKey, 1, Integer::sum);
        return true;
    }

    // ---- 战令与月卡（黄豆年战令、战令兑换清单、月卡兑换清单、荣耀商城） ----

    public static final int BP_EXP_PER_LEVEL = 100;

    public int bpLevel() { return s.bpExp / BP_EXP_PER_LEVEL; }

    public void addBpExp(int exp) {
        if (exp > 0) s.bpExp += exp;
    }

    /** 战令等级奖励：需达到等级且未领（本地仿真奖励）。 */
    public boolean claimBpReward(int level) {
        if (level < 1 || level > bpLevel() || s.bpClaimed.contains(level)) return false;
        s.bpClaimed.add(level);
        s.yuanbao += 100L * level;
        s.douPoints += 10L; // 黄豆年战令同时产出黄豆积分（本地仿真）
        if (level % 3 == 0) s.beansShow.merge("beans_show_" + level, 1, Integer::sum);
        if (level >= 3) s.upgradeCoupons += 1;
        return true;
    }

    /** 黄豆战令升级兑换券兑换武将清单项（每兑换 1 次耗 2 张券，本地仿真）。 */
    public static final List<String> BP_EXCHANGE_LIST = List.of("sim_hero_douA", "sim_hero_douB", "sim_hero_douC");

    public boolean exchangeBpHero(String key) {
        if (!BP_EXCHANGE_LIST.contains(key) || s.bpExchangeDone.contains(key)) return false;
        if (s.upgradeCoupons < 2) return false;
        s.upgradeCoupons -= 2;
        s.bpExchangeDone.add(key);
        s.items.merge("bp_hero_" + key, 1, Integer::sum);
        return true;
    }

    public static final List<String> MONTH_EXCHANGE_LIST = List.of("month_item_a", "month_item_b", "month_item_c");

    /** 月卡购买（本地仿真 30 假元宝开通 30 天）与每日领取（当日防重）。 */
    public boolean buyMonthCard() {
        if (s.yuanbao < 300L) return false;
        s.yuanbao -= 300L;
        s.activitySpend += 300L;
        s.monthCardExpireDay = Math.max(s.monthCardExpireDay, s.dayIndex) + 30;
        return true;
    }

    public boolean claimMonthCardDaily() {
        if (s.dayIndex >= s.monthCardExpireDay) return false;
        if (s.monthCardLastClaimDay == s.dayIndex) return false;
        s.monthCardLastClaimDay = s.dayIndex;
        s.yuanbao += 150L; // 本地仿真每日赠送假元宝
        return true;
    }

    public boolean exchangeMonthList(String key) {
        if (!MONTH_EXCHANGE_LIST.contains(key) || s.monthExchangeDone.contains(key)) return false;
        s.monthExchangeDone.add(key);
        s.items.merge("mc_" + key, 1, Integer::sum);
        return true;
    }

    /** 荣耀商城入口（6.5.1 战令界面新增荣耀积分入口）：消耗假荣耀积分兑换。 */
    public boolean exchangeGlory(String itemKey, long gloryCost) {
        if (gloryCost <= 0 || s.gloryPoints < gloryCost || s.ownedGuildItems.contains("glory:" +
                itemKey)) return false;
        s.gloryPoints -= gloryCost;
        s.ownedGuildItems.add("glory:" + itemKey);
        s.items.merge("glory_item_" + itemKey, 1, Integer::sum);
        return true;
    }

    /** 跨日重置：恢复每日商城限购；月卡有效期以 dayIndex 比较自然到期。 */
    public void nextDay() {
        s.dayIndex++;
        s.dailyBought.clear();
        s.pveRewardLeft = 2;
    }
}
