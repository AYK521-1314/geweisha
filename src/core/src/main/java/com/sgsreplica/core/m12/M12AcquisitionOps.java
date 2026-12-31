package com.sgsreplica.core.m12;

import com.sgsreplica.core.m8.VoucherEconomy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * M12-3/M12-4 获取途径与代金券 1:1 经济闭环操作：复用 M5-2 抽奖道具与 M8 钱包。
 *
 * <p>所有价格与产出数量均为「本地仿真数值」，祈福概率公示严格按官方 10 项口径；
 * 不接真实支付、不连服务端、不实现任何无限加券入口。
 */
public final class M12AcquisitionOps {
    private static final int[] PRAY_BASIS_POINTS = {10, 27, 70, 2421, 2691, 810, 409, 159, 791, 2612};
    private static final String[] PRAY_LABELS = M12AcquisitionCatalog.PRAY_PUBLICITY.keySet().toArray(new String[0]);

    public final M12AcquisitionState state;
    public final M12OwnershipState ownership;
    public final VoucherEconomy wallet;

    public M12AcquisitionOps(M12AcquisitionState state, M12OwnershipState ownership, VoucherEconomy wallet) {
        this.state = state;
        this.ownership = ownership;
        this.wallet = wallet;
    }

    /** 代金券 1:1 购买各类令牌/礼包，映射为对应收支明细去向。 */
    public boolean buyTicket(String kind) {
        long price = switch (kind) {
            case "recruit_ticket" -> M12AcquisitionCatalog.PRICE_RECRUIT_TICKET;
            case "naxian_ticket" -> M12AcquisitionCatalog.PRICE_NAXIAN_TICKET;
            case "pray_lamp" -> M12AcquisitionCatalog.PRICE_PRAY_LAMP;
            case "pass" -> M12AcquisitionCatalog.PRICE_PASS;
            case "month_card" -> M12AcquisitionCatalog.PRICE_MONTH_CARD;
            case "skin_pack" -> M12AcquisitionCatalog.PRICE_SKIN_PACK;
            case "member" -> M12AcquisitionCatalog.PRICE_MEMBER;
            default -> -1L;
        };
        if (price <= 0L || !wallet.spend(price, expenseCategory(kind), "M12-" + kind)) {
            return false;
        }
        if ("member".equals(kind)) {
            boolean ok = ownership.activateMember(state.dayIndex, 0L, wallet);
            if (!ok) {
                return false;
            }
        } else {
            state.items.merge(kind, 1, Integer::sum);
        }
        state.lastAction = "m12_buy_" + kind + "_" + price;
        return true;
    }

    private static String expenseCategory(String kind) {
        return switch (kind) {
            case "recruit_ticket" -> "武将招募";
            case "naxian_ticket" -> "纳贤";
            case "pray_lamp" -> "祈福";
            case "skin_pack" -> "皮肤";
            default -> "商城";
        };
    }

    /** 武将招募令：必得 1 名未拥有永久武将；无招募令时按 1:1 代金券自动购。 */
    public int recruit(List<Integer> pool) {
        List<Integer> candidates = new ArrayList<>();
        for (int cid : pool) {
            if (!ownership.owns(cid)) {
                candidates.add(cid);
            }
        }
        if (candidates.isEmpty()) {
            state.lastAction = "m12_recruit_all_owned";
            return -1;
        }
        if (!consumeTicket("recruit_ticket", "武将招募", "招募令", M12AcquisitionCatalog.PRICE_RECRUIT_TICKET)) {
            return -1;
        }
        int pick = candidates.get(state.nextInt(candidates.size()));
        ownership.grantOwned(pick);
        state.recruitHistory.add(pick);
        state.lastAction = "m12_recruit_" + pick;
        return pick;
    }

    private boolean consumeTicket(String key, String category, String label, long voucherPrice) {
        int have = state.items.getOrDefault(key, 0);
        if (have > 0) {
            state.items.merge(key, -1, Integer::sum);
            return true;
        }
        return wallet.spend(voucherPrice, category, label + "1:1代金券");
    }

    /** 纳贤令 1/10 抽：多武将进度独立、累计 120 保底、每日前两次特惠、每日 10 次限。 */
    public String naxianDraw(int targetCid, int count, List<Integer> pool) {
        if (count != 1 && count != 10) {
            return "BAD_COUNT";
        }
        if (state.naxianDrawsToday + count > M12AcquisitionCatalog.NAXIAN_DAILY_LIMIT) {
            return "DAILY_LIMIT";
        }
        long cost = naxianCost(count);
        if (cost < 0 || !wallet.spend(cost, "纳贤", "纳贤" + count + "抽")) {
            return "INSUFFICIENT";
        }
        state.naxianDrawsToday += count;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < count; i++) {
            String one = naxianSingle(targetCid, pool);
            if (out.length() > 0) {
                out.append(';');
            }
            out.append(one);
        }
        state.lastAction = "m12_naxian_" + targetCid + "_" + count;
        return out.toString();
    }

    private long naxianCost(int count) {
        int used = state.naxianDiscountUsedToday;
        long single = used == 0 ? M12AcquisitionCatalog.NAXIAN_FIRST_DISCOUNT
                : used == 1 ? M12AcquisitionCatalog.NAXIAN_SECOND_DISCOUNT
                : M12AcquisitionCatalog.NAXIAN_NORMAL_PRICE;
        state.naxianDiscountUsedToday = Math.min(2, used + 1);
        return single * count;
    }

    private String naxianSingle(int targetCid, List<Integer> pool) {
        state.naxianProgressById.merge(targetCid, 1, Integer::sum);
        if (state.naxianClaimed.contains(targetCid) || ownership.owns(targetCid)) {
            return "DUP_SHARD";
        }
        int roll = state.nextInt(100);
        if (roll < 5) {
            ownership.grantOwned(targetCid);
            state.naxianClaimed.add(targetCid);
            return "NEW_GENERAL_EARLY";
        }
        if (state.naxianProgressById.get(targetCid) >= M12AcquisitionCatalog.NAXIAN_TARGET) {
            ownership.grantOwned(targetCid);
            state.naxianClaimed.add(targetCid);
            return "NEW_GENERAL_PITY";
        }
        return "PROGRESS";
    }

    /** 祈福：会员每日免费 1 次（24h CD），否则 1 灯或 300 代金券；按官方 10 项概率公示落奖。 */
    public String pray(List<Integer> generalPool, List<String> skinPool, long nowMs) {
        long cd = M12AcquisitionCatalog.PRAY_MEMBER_CD_MS;
        boolean free = ownership.memberActive && state.freePrayUsedToday == 0
                && (state.lastFreePrayMs < 0 || nowMs - state.lastFreePrayMs >= cd);
        if (!free && !consumeTicket("pray_lamp", "祈福", "祈福灯", M12AcquisitionCatalog.PRICE_PRAY_LAMP)) {
            return "INSUFFICIENT";
        }
        if (free) {
            state.freePrayUsedToday++;
            state.lastFreePrayMs = nowMs;
        }
        String label = rollPrayLabel();
        state.prayCount++;
        state.prayResults.add(label);
        applyPrayReward(label, generalPool, skinPool);
        state.lastAction = "m12_pray_" + label;
        return (free ? "FREE|" : "") + label;
    }

    private String rollPrayLabel() {
        int roll = state.nextInt(10000);
        int acc = 0;
        for (int i = 0; i < PRAY_BASIS_POINTS.length; i++) {
            acc += PRAY_BASIS_POINTS[i];
            if (roll < acc) {
                return PRAY_LABELS[i];
            }
        }
        return PRAY_LABELS[PRAY_LABELS.length - 1];
    }

    private void applyPrayReward(String label, List<Integer> generalPool, List<String> skinPool) {
        if ("祈福武将".equals(label) || "限定武将".equals(label) || "热门武将".equals(label)) {
            for (int cid : generalPool) {
                if (!ownership.owns(cid)) {
                    ownership.grantOwned(cid);
                    return;
                }
            }
            state.items.merge("general_shard", 5, Integer::sum);
        } else if (label.endsWith("皮肤") && !skinPool.isEmpty()) {
            String skin = skinPool.get(state.nextInt(skinPool.size()));
            state.ownedSkins.add(skin);
        } else if ("三国秀".equals(label)) {
            state.items.merge("san_guo_xiu", 1, Integer::sum);
        } else {
            state.items.merge("pray_misc", 1, Integer::sum);
        }
    }

    /** 官阶达标奖励：校尉/将军/国都护只给招募令/纳贤令/皮肤包/祈福灯，不直接送永久武将。 */
    public boolean claimRankReward(String rank) {
        Map<String, Integer> reward = M12AcquisitionCatalog.RANK_REWARDS.get(rank);
        if (reward == null || !state.rankRewardClaimed.add(rank)) {
            return false;
        }
        for (Map.Entry<String, Integer> e : reward.entrySet()) {
            state.items.merge(e.getKey(), e.getValue(), Integer::sum);
        }
        state.lastAction = "m12_rank_" + rank;
        return true;
    }

    /** 战令宝箱：必出 10 招募令、200 将符或武将之一（本地仿真数值）。 */
    public String claimPassBox(List<Integer> pool) {
        if (state.passBoxClaimed > 0) {
            return "ALREADY";
        }
        state.passBoxClaimed++;
        int roll = state.nextInt(3);
        if (roll == 0) {
            state.items.merge("recruit_ticket", M12AcquisitionCatalog.RECRUIT_TICKET_PER_PASS_BOX, Integer::sum);
            state.lastAction = "m12_pass_recruit10";
            return "RECRUIT_10";
        }
        if (roll == 1) {
            state.items.merge("jiang_fu", M12AcquisitionCatalog.JIANG_FU_PER_PASS_BOX, Integer::sum);
            state.lastAction = "m12_pass_jiangfu200";
            return "JIANG_FU_200";
        }
        for (int cid : pool) {
            if (!ownership.owns(cid)) {
                ownership.grantOwned(cid);
                state.lastAction = "m12_pass_general_" + cid;
                return "GENERAL_" + cid;
            }
        }
        state.items.merge("jiang_fu", M12AcquisitionCatalog.JIANG_FU_PER_PASS_BOX, Integer::sum);
        return "JIANG_FU_200";
    }

    /** 月卡武将宝箱：全年 24 位、每月 2 位，按当月序号领取。 */
    public int claimMonthBox(int month, List<Integer> pool) {
        if (month < 1 || month > 12 || state.items.getOrDefault("month_card", 0) <= 0) {
            return -1;
        }
        int picked = 0;
        for (int k = 0; k < 2; k++) {
            int idx = (month - 1) * 2 + k;
            if (idx >= M12AcquisitionCatalog.MONTH_BOX_HEROES_PER_YEAR || pool.isEmpty()) {
                break;
            }
            int cid = pool.get(Math.floorMod(idx * 7 + 3, pool.size()));
            if (ownership.grantOwned(cid) && state.monthBoxHeroes.add(cid)) {
                picked++;
            }
        }
        state.lastAction = "m12_month_box_" + month + "_" + picked;
        return picked;
    }

    /** 会员累计登录 3/5 天领武将招募令与稀有将印宝箱。 */
    public boolean claimMemberLogin(int day) {
        if (!ownership.memberActive || (day != 3 && day != 5)) {
            return false;
        }
        String key = "member_login_" + day;
        if (!state.memberLoginClaimed.add(key) || ownership.lastMemberLoginDay == -1) {
            return false;
        }
        state.items.merge("recruit_ticket", 1, Integer::sum);
        state.items.merge("rare_seal_box", 1, Integer::sum);
        state.lastAction = "m12_" + key;
        return true;
    }

    /** 将符商店兑换与神奇黄豆开豆爆限定。 */
    public boolean exchangeJiangFu(int cid, long cost, List<Integer> pool) {
        if (cost <= 0L || state.items.getOrDefault("jiang_fu", 0) < cost || !pool.contains(cid)
                || !ownership.grantOwned(cid)) {
            return false;
        }
        state.items.merge("jiang_fu", (int) -cost, Integer::sum);
        state.lastAction = "m12_jiangfu_" + cid + "_" + cost;
        return true;
    }

    public int openHuangDou(List<Integer> pool) {
        if (state.items.getOrDefault("magic_bean", 0) <= 0 || pool.isEmpty()) {
            return -1;
        }
        state.items.merge("magic_bean", -1, Integer::sum);
        state.huangDouDraws++;
        int cid = pool.get(state.nextInt(pool.size()));
        ownership.grantOwned(cid);
        state.lastAction = "m12_huangdou_" + cid;
        return cid;
    }

    /** 牌局掉落与 PVE 兑换产券，全部经 M8 权威钱包入账，无凭空加券入口。 */
    public long recordMatchDrop(String mode, boolean win) {
        return wallet.recordMatch(mode, win);
    }

    public boolean pveExchange(String rewardKey, long voucherCost) {
        if (voucherCost <= 0L || !wallet.spend(voucherCost, "PVE", "PVE兑换-" + rewardKey)) {
            return false;
        }
        state.items.merge(rewardKey, 1, Integer::sum);
        state.lastAction = "m12_pve_exchange_" + rewardKey;
        return true;
    }
}
