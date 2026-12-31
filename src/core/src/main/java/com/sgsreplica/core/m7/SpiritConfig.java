package com.sgsreplica.core.m7;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * M7 配置表集中定义（规格红线：数值与逻辑分离，全部走配置表）。
 * 来源分三级：客户端配置原值（标注 C）、2026 官方公告公示（标注 O）、本地仿真数值（标注 L，代码注释与公示接口分离）。
 */
public final class SpiritConfig {

    public record SpiritDef(int baseId, String name, char baseRate, int rebirthRatePermyriad, int itemId) {}

    // ---- 官方客户端道具 ID 原值（GameItemConfig / ItemTipCfg / DropItemConf） ----
    public static final int ID_TURNSHENG_DAN = 700026;      // 转生丹
    public static final int ID_HIGH_TURNSHENG_DAN = 700034; // 高级转生丹
    public static final int ID_EVOLVE_STONE = 700025;       // 进化灵石
    public static final int ID_HUANLING_BOX = 700033;       // 唤灵宝箱
    public static final int ID_LINGYUN = 720006;            // 灵韵
    public static final int ID_IRON = 900003;               // 铁矿
    public static final int ID_CLOTH = 900004;              // 布匹
    public static final int ID_JADE = 900005;               // 玉石
    public static final int ID_PIG_DAN = 700068;            // 猪猪侠转生丹（定向转生丹实例）
    public static final int ID_B_FORTUNE_BAG = 201236;      // B级将灵福袋（GameItemConfig 原值）
    public static final int ID_STAR_ADD = 710468;           // 排位加星卡（限）（官方文案「加星卡（1天）」客户端实道具）
    public static final int ID_STAR_PROTECT = 710469;       // 排位保护卡（限）（官方文案「保星卡（1天）」客户端实道具）
    public static final int ID_SHENLM_BAG = 210009;         // 神吕蒙福袋

    // 指定武将转生丹道具 ID（客户端 GameItemConfig 原值；曹婴转生丹以命名映射配置）
    public static final int ID_GUAN_SUO_DAN = 700056;
    public static final int ID_ZHOU_YI_DAN = 700059;
    public static final int ID_ZHU_GE_GUO_DAN = 700052;
    public static final int ID_XI_ZHI_CAI_DAN = 700051;
    public static final int ID_GUO_JIA_DAN = 700039;
    // 曹婴转生丹：GameItemConfig 全量检索无独立道具条目，不编造 ID（曹婴以碎片合成或通用丹路径支持）

    public static String itemKey(int itemId) {
        return "i" + itemId;
    }

    public static String shardKey(int baseId) {
        return "shard_" + baseId;
    }

    public static final Map<Integer, SpiritDef> SPIRITS;
    public static final Map<String, String> ITEM_NAMES = new TreeMap<>();

    // ---- 客户端配置原值：穿戴门槛（lua_config:58084/58090/58096/58097，以客户端为主） ----
    public static final Map<Integer, Set<SpiritQuality>> CLIENT_WEAR_LISTS = new TreeMap<>();
    // ---- 客户端配置原值：分解暴击值（EquipmentQualityTypDecomposeCriticalNumConf） ----
    public static final Map<Integer, Integer> DECOMPOSE_CRIT = new TreeMap<>();
    // ---- 客户端配置原值：附加属性词条数（SpriteEquipmentForgeExtraLemmaNumConf） ----
    public static final Map<Integer, Integer> AFFIX_COUNT = new TreeMap<>();

    public record ForgeRule(int quality, String qualityName, boolean openInClient, int materialCostEach,
                            int critMax, int expMax, int unlockProficiency, int commonAWeight, int commonBWeight,
                            int critTargetQuality) {}

    /** 锻造炉 4 品质规则：1–3 行来自客户端 SpriteEquipmentSmithForgeGlobalConf；第 4 行 IsOpen=BOTNo 如实登记。 */
    public static final List<ForgeRule> FORGE_RULES = new ArrayList<>();

    static {
        Map<Integer, SpiritDef> defs = new TreeMap<>();
        SpiritCatalogData.loadInto(defs);
        SPIRITS = Collections.unmodifiableMap(defs);

        CLIENT_WEAR_LISTS.put(1, setOfQualities("S", "SS", "SA", "SSA"));
        CLIENT_WEAR_LISTS.put(2, setOfQualities("S", "SS", "SA", "SSA"));
        CLIENT_WEAR_LISTS.put(3, setOfQualities("SA", "SSA"));
        CLIENT_WEAR_LISTS.put(4, setOfQualities("SS", "SSA"));

        DECOMPOSE_CRIT.put(1, 2);
        DECOMPOSE_CRIT.put(2, 5);
        DECOMPOSE_CRIT.put(3, 20);
        DECOMPOSE_CRIT.put(4, 50);
        AFFIX_COUNT.put(1, 0);
        AFFIX_COUNT.put(2, 1);
        AFFIX_COUNT.put(3, 1);
        AFFIX_COUNT.put(4, 2);

        FORGE_RULES.add(new ForgeRule(1, "普通", true, 200, 20, 100, 0, 900, 100, 2));
        FORGE_RULES.add(new ForgeRule(2, "稀有", true, 500, 50, 500, 100, 950, 50, 3));
        FORGE_RULES.add(new ForgeRule(3, "史诗", true, 2000, 200, 0, 500, 980, 20, 4));
        FORGE_RULES.add(new ForgeRule(4, "传说", false, 15000, 0, 0, 2000, 100, 0, 4));

        ITEM_NAMES.put(itemKey(ID_TURNSHENG_DAN), "转生丹");
        ITEM_NAMES.put(itemKey(ID_HIGH_TURNSHENG_DAN), "高级转生丹");
        ITEM_NAMES.put(itemKey(ID_EVOLVE_STONE), "进化灵石");
        ITEM_NAMES.put(itemKey(ID_HUANLING_BOX), "唤灵宝箱");
        ITEM_NAMES.put(itemKey(ID_LINGYUN), "灵韵");
        ITEM_NAMES.put(itemKey(ID_IRON), "铁矿");
        ITEM_NAMES.put(itemKey(ID_CLOTH), "布匹");
        ITEM_NAMES.put(itemKey(ID_JADE), "玉石");
        ITEM_NAMES.put(itemKey(ID_PIG_DAN), "猪猪侠转生丹(定向)");
        ITEM_NAMES.put(itemKey(ID_STAR_ADD), "排位加星卡(限)");
        ITEM_NAMES.put(itemKey(ID_STAR_PROTECT), "排位保护卡(限)");
        ITEM_NAMES.put(itemKey(ID_SHENLM_BAG), "神吕蒙福袋");
        ITEM_NAMES.put(itemKey(ID_B_FORTUNE_BAG), "B级将灵福袋");
        ITEM_NAMES.put(itemKey(ID_XI_ZHI_CAI_DAN), "戏志才转生丹");
        ITEM_NAMES.put(itemKey(ID_GUO_JIA_DAN), "郭嘉转生丹");
        ITEM_NAMES.put(itemKey(ID_GUAN_SUO_DAN), "关索转生丹");
        ITEM_NAMES.put(itemKey(ID_ZHOU_YI_DAN), "周夷转生丹");
        ITEM_NAMES.put(itemKey(ID_ZHU_GE_GUO_DAN), "诸葛果转生丹");
    }

    private static Set<SpiritQuality> setOfQualities(String... labels) {
        Set<SpiritQuality> out = new LinkedHashSet<>();
        for (String s : labels) out.add(SpiritQuality.fromLabel(s));
        return Collections.unmodifiableSet(out);
    }

    public static ForgeRule forgeRule(int quality) {
        for (ForgeRule r : FORGE_RULES) {
            if (r.quality() == quality) return r;
        }
        throw new IllegalArgumentException("非法锻造炉品质 " + quality);
    }

    // ---- 可配置参数对象（测试/后续批次可调整，不写死在逻辑里） ----
    public final Map<String, Object> params = new LinkedHashMap<>();

    public SpiritConfig() {
        // C：客户端原值
        params.put("maxLevelNormalBand", 25);          // SpriteRateGradeConf GSGTCommon LevelMax=25
        params.put("huanlingPity", 100);               // JiangLingHuanLingView.lua:115,260 唤灵值 /100
        params.put("shelieBaseBps", 2500);             // SpriteSkillConf 72211 SkillTriggerRate=2500
        params.put("shelieAddBpsPerLevel", 80);        // SpriteSkillConf 72211 SkillTriggerAddRate=80
        params.put("cornBasePeriodMinutes", 4320);     // 灵猎 ItemPeriod=259200s = 72h = 4320min
        params.put("cornReducePerQualityMinutes", 216); // 灵猎 ItemPeriodReduceTime=12960s = 216min
        params.put("cornMaxPeriodMinutes", 12960);     // 灵猎 MaxItemPeriod=777600s = 12960min
        params.put("equipUnlockQuality", "S");         // OpenSpriteEquipmentSpriteGradeType = SAGTS
        // O：2026 官方公告公示（x.sanguosha.com）
        params.put("officialSpiritUpBps", 5000);       // S/A/B 转生 UP 50%
        params.put("officialShardUpBps", 5000);        // 碎片 UP 50%
        // C：客户端 GeneralSpriteReincarnateRateUpgrade（auto_global.lua:451-458）与高级页签 100%（ReincarnateNode.lua:113）
        params.put("clientRebirthBpsE", 10000);
        params.put("clientRebirthBpsD", 10000);
        params.put("clientRebirthBpsC", 10000);
        params.put("clientRebirthBpsB", 8000);
        params.put("clientRebirthBpsA", 5000);
        params.put("clientRebirthBpsS", 10000);
        params.put("clientSeniorRebirthBps", 10000);
        params.put("simDirectionalRefundOtherDan", true);
        // L：本地仿真数值（全部标注，不冒充官方配置）
        params.put("simStarMax", 5);
        params.put("simStarBaseSuccessBps", 7000);
        params.put("simStarProtectKeepBps", 10000);
        params.put("simDuplicateShardConvert", 15);
        params.put("simRebirthSuccessBps", 7000);
        params.put("simRebirthDailyLimit", 20);
        params.put("simDirectionalSuccessBps", 5000);
        params.put("simRebirthPityCount", 10);
        params.put("simSpecificShardCost", 30);
        params.put("simSpecificDanShardCost", 10);
        params.put("simEvolveStoneCost", 1);
        params.put("simLingyunPerExp", 10);
        params.put("simLingyunBatch", 10);
        params.put("simMinCornCycleMinutes", 60);      // 防止周期缩短为负或 0 卡死
        params.put("simB福袋GuaranteeB", 1);
        // 客户端未开放传说锻造炉（IsOpen=BOTNo），如需测试开放可显式改配置（测试标本地仿真覆盖）
        params.put("forgeLegendOverrideOpen", false);
        params.put("gmVoucherPriceScaleYuanbao", 100); // 本地仿真：1 代金券面值等价 100 假元宝展示，购买扣代金券
        params.put("gmRechargeBonusYuanbaoPerVoucher", 100); // 本地仿真：模拟充值赠假元宝比例
        params.put("gmSpiritDailyLimit", 1);
    }

    public int intParam(String key) {
        return ((Number) params.get(key)).intValue();
    }

    public boolean boolParam(String key) {
        Object v = params.get(key);
        return Boolean.TRUE.equals(v);
    }

    /** 官方公告概率公示（O 口径）与本地仿真概率严格分离展示。 */
    public Map<String, String> officialPublicityTable() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("2026-12-18 冬至 转生UP", "S诸葛果 / A戏志才 / B孙登 转生UP 各50%；A戏志才碎片 / B孙登碎片 UP 各50%");
        m.put("2026-12-05 年终盛典 转生UP", "S曹婴 / A郭嘉 转生UP 50%（公告结构）");
        m.put("2026-11-20 小雪 转生UP", "S神曹操 / A貂蝉 / B曹叡 转生UP 50%");
        m.put("2026-06-18 端阳 涉猎公示", "普通1-25级：摸牌阶段25~45%概率额外获得弃牌堆两种不同花色牌各一张（生效模式：PVE）");
        m.put("2026-12-18 冬至 连连看公示", "C级将灵31.14%、B级将灵8.02%、高级转生丹9.21%、A级将灵碎片14.17%、D级1.62%、E级1.09%"
                + "（六项合计精确 65.25%，其余 34.75% 为公告表内其他非本批条目，本地不估算）");
        return m;
    }

    public Map<String, String> localSimRateTable() {
        Map<String, String> m = new TreeMap<>();
        m.put("【本地仿真数值】唤灵D/E/C/B权重", "20/35/30/15（万分比外另配碎片与灵韵权重，见 simHuanlingOutcomes）");
        m.put("【本地仿真数值】转生成功率", intParam("simRebirthSuccessBps") + " 万分比；保底 " + intParam("simRebirthPityCount") +
                " 次");
        m.put("【本地仿真数值】定向转生成功率", intParam("simDirectionalSuccessBps") + " 万分比（失败返还定向转生丹）");
        m.put("【本地仿真数值】加星成功率", intParam("simStarBaseSuccessBps") + " 万分比；保星卡保底不掉星");
        m.put("【本地仿真数值】将灵星级上限", String.valueOf(intParam("simStarMax"))
                + "（口径待核：客户端 JiangLingServerData 无 star 字段）");
        return m;
    }

    /** 连连看官方掉落公示项与本地兜底项映射（总和 10000 万分比；65.25% 官方公示值，34.75% 为公告其余项（本地映射灵韵））。 */
    public List<int[]> lianlianKanSimPool() {
        List<int[]> pool = new ArrayList<>();
        pool.add(new int[]{1, 3114});  // C 级将灵 31.14%（官方公示）
        pool.add(new int[]{2, 802});   // B 级将灵 8.02%（官方公示）
        pool.add(new int[]{3, 921});   // 高级转生丹 9.21%（官方公示）
        pool.add(new int[]{4, 1417});  // A 级将灵碎片 14.17%（官方公示）
        pool.add(new int[]{5, 162});   // D 级将灵 1.62%（官方公示）
        pool.add(new int[]{6, 109});   // E 级将灵 1.09%（官方公示）
        pool.add(new int[]{7, 3475});  // 剩余 34.75%：本地仿真给灵韵（不冒充官方条目）
        return pool;
    }

    /** 技能生效模式配置（客户端/官方公告口径）：涉猎 72211 仅 PVE（公告 6.18 明确「生效模式：PVE」）。 */
    public Set<String> effectiveModesForSkill(int skillId) {
        // 同时兼容客户端 GameSkillID=1776 与 SpriteSkillConf SkillID=72211
        if (skillId == 72211 || skillId == 1776) {
            return Set.of("PVE", "文和乱武");
        }
        return Set.of();
    }

    /** 穿戴门槛可配置接口：默认严格使用客户端 CLIENT_WEAR_LISTS（客户端为主）。 */
    public boolean canWearQuality(SpiritQuality spiritQuality, int equipQuality) {
        Set<SpiritQuality> allowed = CLIENT_WEAR_LISTS.get(equipQuality);
        return allowed != null && allowed.contains(spiritQuality);
    }

    public List<Integer> poolByRate(char rate) {
        char r = Character.toUpperCase(rate);
        List<Integer> ids = new ArrayList<>();
        for (SpiritDef d : SPIRITS.values()) {
            if (d.baseRate() == r) ids.add(d.baseId());
        }
        Collections.sort(ids);
        return ids;
    }

    public static char nextRateInChain(char rate) {
        return switch (Character.toUpperCase(rate)) {
            case 'E' -> 'D';
            case 'D' -> 'C';
            case 'C' -> 'B';
            case 'B' -> 'A';
            case 'A' -> 'S';
            case 'S' -> 'S';
            default -> throw new IllegalArgumentException("非法评级 " + rate);
        };
    }

    /** 客户端普通转生成功率（auto_global.lua:451-458）或高级页签 100%（ReincarnateNode.lua:113）。 */
    public int rebirthSuccessBps(char sourceRate, boolean seniorPage) {
        if (seniorPage) return intParam("clientSeniorRebirthBps");
        String key = "clientRebirthBps" + Character.toUpperCase(sourceRate);
        return params.containsKey(key) ? intParam(key) : 10000;
    }

    /** 本地仿真唤灵产出池（权重合计 10000；全部标注本地仿真，非官方公示掉率）。 */
    public List<int[]> huanlingSimPool() {
        List<int[]> pool = new ArrayList<>();
        pool.add(new int[]{1, 1200, 'D'});   // D 将灵（本地仿真）
        pool.add(new int[]{2, 1800, 'E'});   // E 将灵（本地仿真）
        pool.add(new int[]{3, 2000, 'C'});   // C 将灵（本地仿真）
        pool.add(new int[]{4, 800, 'B'});    // B 将灵（本地仿真）
        pool.add(new int[]{5, 2200, 0});     // 将灵碎片包（本地仿真）
        pool.add(new int[]{6, 2000, 0});     // 灵韵 / 进化灵石资源（本地仿真）
        return pool;
    }

    public record GmOffer(String id, String name, long voucherPrice, int dailyLimit,
                          int spiritBaseId, Map<String, Integer> items, String sourceTag) {}

    /** GM 模式代金券商城礼包配置：全部本地仿真价格（模拟官方充值活动礼包结构，不花真金白银、不冒充官方原价）。 */
    public List<GmOffer> gmShopOffers() {
        List<GmOffer> list = new ArrayList<>();
        Map<String, Integer> packA = new TreeMap<>();
        packA.put(itemKey(ID_LINGYUN), 500);
        list.add(new GmOffer("gm_shenzhaoyun", "神赵云将灵模拟礼包", 328L, 1, 703, packA,
                "本地仿真礼包：原型为客户端消费排行将灵神赵云，GM 代金券免费购"));
        list.add(new GmOffer("gm_shenlimeng", "神吕蒙将灵模拟礼包", 328L, 1, 722, packA,
                "本地仿真礼包：结构参考端阳将灵活动，价格本地仿真"));
        list.add(new GmOffer("gm_cao_ying", "曹婴将灵模拟礼包", 268L, 1, 709, packA,
                "本地仿真礼包：曹婴无独立转生丹道具，走将灵礼包与碎片双路径"));
        Map<String, Integer> boxes = new TreeMap<>();
        boxes.put(itemKey(ID_HUANLING_BOX), 10);
        list.add(new GmOffer("gm_box10", "唤灵宝箱十连模拟礼包", 60L, 3, 0, boxes,
                "本地仿真礼包：模拟官方唤灵礼包限购结构"));
        Map<String, Integer> dans = new TreeMap<>();
        dans.put(itemKey(ID_TURNSHENG_DAN), 5);
        dans.put(itemKey(ID_HIGH_TURNSHENG_DAN), 2);
        list.add(new GmOffer("gm_dan_pack", "转生丹特惠模拟礼包", 88L, 2, 0, dans,
                "本地仿真礼包：模拟官方转生礼包限购结构"));
        return list;
    }
}
