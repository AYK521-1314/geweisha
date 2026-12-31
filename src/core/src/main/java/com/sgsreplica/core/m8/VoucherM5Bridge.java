package com.sgsreplica.core.m8;

import com.sgsreplica.core.m5.LobbyOpsEngine;
import com.sgsreplica.core.m5.M52DuoBaoPaintOps;
import com.sgsreplica.core.m5.M52LotteryState;
import com.sgsreplica.core.m5.M52NaxianQianOps;
import com.sgsreplica.core.m5.M5ShopOps;
import com.sgsreplica.core.m5.M5ShopState;
import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritOps;

/** M8 钱包与 M5/M7 原元宝消费位置 1:1 等价桥接（复用原规则方法，不触发充值档位发奖，不开放 mockRecharge）。 */
public final class VoucherM5Bridge {
    private final VoucherEconomy economy;
    private final VoucherIncomeConfig config;

    public VoucherM5Bridge(VoucherEconomy economy) {
        this.economy = economy;
        this.config = economy.incomeConfig;
    }

    /** 商城商品购买：扣代金券 = M5ShopOps 原假元宝价（如 300/800/180/99/50），复用原限购与发货。 */
    public boolean buyShopItem(M5ShopState shop, String itemId) {
        M5ShopOps.ShopItem item = M5ShopOps.findItem(itemId);
        if (item == null || item.douCost() > 0L) {
            return false;
        }
        long cost = item.priceYuan();
        if (!canAfford(cost)) {
            return false;
        }
        long yb0 = shop.yuanbao;
        shop.yuanbao = Math.max(yb0, cost);
        boolean ok;
        try {
            ok = new M5ShopOps(shop).buyShopItem(itemId);
        } finally {
            shop.yuanbao = yb0;
        }
        return ok && economy.spend(cost, VoucherEconomy.EXP_SHOP, "buyShopItem:" + itemId);
    }

    /** 月卡开通：原价 300 假元宝 1:1 扣钱包，复用 M5ShopOps.buyMonthCard 有效期顺延规则。 */
    public boolean buyMonthCard(M5ShopState shop) {
        long cost = 300L;
        if (!canAfford(cost)) {
            return false;
        }
        long yb0 = shop.yuanbao;
        shop.yuanbao = Math.max(yb0, cost);
        boolean ok;
        try {
            ok = new M5ShopOps(shop).buyMonthCard();
        } finally {
            shop.yuanbao = yb0;
        }
        return ok && economy.spend(cost, VoucherEconomy.EXP_PASS, "buyMonthCard");
    }

    /** 月卡每日领取：M5 当日防重通过后，额外从活动奖励池发代金券（受月卡奖励池日限次约束）。 */
    public long claimMonthCardDailyVoucher(M5ShopState shop) {
        if (!new M5ShopOps(shop).claimMonthCardDaily()) {
            return 0L;
        }
        return economy.claimActivityReward("month_daily_reward");
    }

    /** 战令高级资格开通（本地仿真价格，配置驱动）：开通一次后不可重复购买，发战令经验。 */
    public boolean unlockBattlePass(M5ShopState shop) {
        long cost = config.longParam("battlePassUnlockVoucherPrice");
        if (shop.items.getOrDefault("bp_advanced_unlocked", 0) > 0 || !canAfford(cost)) {
            return false;
        }
        if (!economy.spend(cost, VoucherEconomy.EXP_PASS, "unlockBattlePass")) {
            return false;
        }
        shop.items.merge("bp_advanced_unlocked", 1, Integer::sum);
        new M5ShopOps(shop).addBpExp(100);
        return true;
    }

    /** 战令等级奖励：M5 战令等级达标与终身防重通过后，从活动奖励池产券。 */
    public long claimBattlePassVoucher(M5ShopState shop, int level) {
        if (!new M5ShopOps(shop).claimBpReward(level)) {
            return 0L;
        }
        return economy.claimActivityReward("pass_lv_reward");
    }

    /** M5-1 签到联动：原签到规则防重通过后从活动奖励池发代金券（同日重复签到拒绝）。 */
    public long signInWithVoucher(LobbyOpsEngine signOps) {
        if (!signOps.signIn()) {
            return 0L;
        }
        return economy.claimActivityReward("sign_daily");
    }

    /** 如意签：代金券按配置价购买签材 1:1 结算后执行原 drawQian 无放回抽池，签材库存恢复原值。 */
    public String drawRuyiQian(M52LotteryState lot, String tubeId) {
        int idx = M52NaxianQianOps.TUBE_IDS.indexOf(tubeId);
        long cost = config.longParam("ruyiQianTicketVoucherPrice");
        if (idx < 0 || !canAfford(cost)) {
            return null;
        }
        M52NaxianQianOps ops = new M52NaxianQianOps(lot);
        if (ops.isTubeClosed(tubeId)) {
            return null;
        }
        String key = M52NaxianQianOps.QIAN_ITEMS[idx];
        int have = lot.items.getOrDefault(key, 0);
        lot.items.put(key, have + 1);
        String res;
        try {
            res = ops.drawQian(tubeId);
        } finally {
            if (have > 0) {
                lot.items.put(key, have);
            } else {
                lot.items.remove(key);
            }
        }
        if (res != null && (res.startsWith("GRAND|") || res.startsWith("LIAN|"))
                && economy.spend(cost, VoucherEconomy.EXP_LOTTERY, "ruyi:" + tubeId + ":" + res)) {
            return res;
        }
        return null;
    }

    /** 夺宝转盘：代金券支付等价券包价后执行原 duoBaoDraw 吉运与掉落，夺宝券库存恢复原值。 */
    public boolean duoBaoDraw(M52LotteryState lot, String wheelId, int count) {
        if (count != 1 && count != 10) {
            return false;
        }
        long cost = config.longParam(count == 1 ? "duoBaoSingleVoucherPrice" : "duoBaoTenVoucherPrice");
        if (!canAfford(cost)) {
            return false;
        }
        int neededTickets = count == 1 ? 5 : 50;
        int have = lot.items.getOrDefault("treasure_coupon", 0);
        lot.items.put("treasure_coupon", have + neededTickets);
        boolean ok;
        try {
            ok = new M52DuoBaoPaintOps(lot).duoBaoDraw(wheelId, count);
        } finally {
            if (have > 0) {
                lot.items.put("treasure_coupon", have);
            } else {
                lot.items.remove("treasure_coupon");
            }
        }
        return ok && economy.spend(cost, VoucherEconomy.EXP_LOTTERY,
                "duoBao:" + wheelId + ":" + count);
    }

    /** 祈福：走原元宝 200 等价位置（无活动券时），1:1 扣代金券并复用原保底与武将池。 */
    public boolean prayOnce(M52LotteryState lot) {
        long cost = config.longParam("prayYuanbaoEquivalentPrice");
        if (!canAfford(cost)) {
            return false;
        }
        long yb0 = lot.yuanbao;
        long ticket0 = lot.activityTicket;
        lot.yuanbao = Math.max(yb0, cost);
        lot.activityTicket = 0L;
        boolean ok;
        try {
            ok = new M52DuoBaoPaintOps(lot).prayOnce();
        } finally {
            lot.yuanbao = yb0;
            lot.activityTicket = ticket0;
        }
        return ok && economy.spend(cost, VoucherEconomy.EXP_LOTTERY, "prayOnce");
    }

    /** 将灵连连看：扣钱包后调用原 lianlianKanRoll（保持官方公示 65.25% 与本地兜底分离语义）。 */
    public String lianlianKan(SpiritOps spiritOps) {
        long cost = config.longParam("lianlianKanRollVoucherPrice");
        if (!economy.spend(cost, VoucherEconomy.EXP_LOTTERY, "lianlianKan")) {
            return null;
        }
        return spiritOps.lianlianKanRoll();
    }

    /** M7 GM 礼包直购：复用 gmBuyOffer 每日限购、发货与限购键，改由钱包 1:1 扣款（神将礼包入将灵直购，道具包入商城）。 */
    public boolean gmBuyOffer(SpiritOps spiritOps, String offerId) {
        SpiritConfig.GmOffer target = null;
        for (SpiritConfig.GmOffer o : spiritOps.config.gmShopOffers()) {
            if (o.id().equals(offerId)) {
                target = o;
            }
        }
        if (target == null || !canAfford(target.voucherPrice())) {
            return false;
        }
        long oldGmv = spiritOps.state.gmVouchers;
        boolean oldMode = spiritOps.state.gmMode;
        spiritOps.state.gmVouchers = Math.max(oldGmv, target.voucherPrice());
        spiritOps.state.gmMode = true;
        boolean ok;
        try {
            ok = spiritOps.gmBuyOffer(offerId);
        } finally {
            spiritOps.state.gmVouchers = oldGmv;
            spiritOps.state.gmMode = oldMode;
        }
        if (!ok) {
            return false;
        }
        String category = target.spiritBaseId() > 0 ? VoucherEconomy.EXP_SPIRIT : VoucherEconomy.EXP_SHOP;
        return economy.spend(target.voucherPrice(), category, "gmOffer:" + offerId);
    }

    public boolean buySpiritByVoucher(SpiritOps spiritOps, int baseId, long voucherPrice) {
        return economy.buySpiritByVoucher(spiritOps, baseId, voucherPrice);
    }

    private boolean canAfford(long cost) {
        return cost >= 0L && economy.balance() >= cost;
    }
}
