package com.sgsreplica.core.m12;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M12-3 获取途径官方对齐目录：概率公示与「本地仿真数值」严格分离。
 *
 * <p>祈福 10 项概率来自 x.sanguosha.com 2026 官方公告（合计 100.00%）；
 * 代金券价格、产券与兑换数量均为本地仿真数值，不接真实支付、不连服务端。
 */
public final class M12AcquisitionCatalog {
    private M12AcquisitionCatalog() {
    }

    public static final String SOURCE_OFFICIAL_SITE = "x.sanguosha.com 2026 官方公告";
    public static final String SOURCE_CHANNEL_APP = "官方渠道应用介绍 v1.0.349（2026-12-18）";
    public static final String LOCAL_SIM = "本地仿真数值";

    public static final List<String> ACQUISITION_CHANNELS = List.of(
            "招募令", "纳贤令", "祈福", "将符商店", "神奇黄豆", "战令宝箱", "月卡宝箱",
            "官阶奖励", "等级限免", "会员福利", "牌局掉落", "PVE兑换");

    /** 祈福概率公示（百分比，官方原文口径，总计 100.00）。 */
    public static final Map<String, Double> PRAY_PUBLICITY = new LinkedHashMap<>();

    static {
        PRAY_PUBLICITY.put("祈福武将", 0.10);
        PRAY_PUBLICITY.put("限定武将", 0.27);
        PRAY_PUBLICITY.put("限定皮肤", 0.70);
        PRAY_PUBLICITY.put("三国秀", 24.21);
        PRAY_PUBLICITY.put("普通皮肤", 26.91);
        PRAY_PUBLICITY.put("稀有皮肤", 8.10);
        PRAY_PUBLICITY.put("史诗皮肤", 4.09);
        PRAY_PUBLICITY.put("传说皮肤", 1.59);
        PRAY_PUBLICITY.put("热门武将", 7.91);
        PRAY_PUBLICITY.put("其他道具", 26.12);
    }

    /** 代金券 1:1 本地仿真价（非真实充值价格）。 */
    public static final long PRICE_RECRUIT_TICKET = 200L;
    public static final long PRICE_NAXIAN_TICKET = 200L;
    public static final long PRICE_PRAY_LAMP = 300L;
    public static final long PRICE_PASS = 680L;
    public static final long PRICE_MONTH_CARD = 300L;
    public static final long PRICE_SKIN_PACK = 500L;
    public static final long PRICE_MEMBER = 1000L;

    public static final int RECRUIT_TICKET_PER_PASS_BOX = 10;
    public static final int JIANG_FU_PER_PASS_BOX = 200;
    public static final int MONTH_BOX_HEROES_PER_YEAR = 24;
    public static final int NAXIAN_TARGET = 120;
    public static final int NAXIAN_DAILY_LIMIT = 10;
    public static final long NAXIAN_FIRST_DISCOUNT = 200L;
    public static final long NAXIAN_SECOND_DISCOUNT = 500L;
    public static final long NAXIAN_NORMAL_PRICE = 600L;
    public static final long PRAY_MEMBER_CD_MS = 24L * 3_600_000L;

    /** 官阶达标奖励：只给招募令/纳贤令/皮肤包/祈福灯，不直接送永久武将。 */
    public static final Map<String, Map<String, Integer>> RANK_REWARDS = new LinkedHashMap<>();

    static {
        RANK_REWARDS.put("校尉", Map.of("recruit_ticket", 1, "pray_lamp", 1));
        RANK_REWARDS.put("将军", Map.of("recruit_ticket", 2, "naxian_ticket", 1, "skin_pack", 1));
        RANK_REWARDS.put("国都护", Map.of("recruit_ticket", 3, "naxian_ticket", 2,
                "pray_lamp", 2, "skin_pack", 2));
    }

    public static double prayerProbabilitySum() {
        double sum = 0.0;
        for (double p : PRAY_PUBLICITY.values()) {
            sum += p;
        }
        return sum;
    }

    public static String acquisitionLabelFor(int cid) {
        return switch (Math.floorMod(cid, 5)) {
            case 0 -> "招募令";
            case 1 -> "纳贤令";
            case 2 -> "祈福";
            case 3 -> "将符商店";
            default -> "活动兑换";
        };
    }
}
