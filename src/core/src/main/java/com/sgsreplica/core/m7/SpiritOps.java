package com.sgsreplica.core.m7;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** M7-1 唤灵与图鉴/星级、M7-2 转生、M7-3 养成与聚宝盆、M7-5 运营闭环纯 Java 离线实现。 */
public final class SpiritOps {
    public final SpiritState state;
    public final SpiritConfig config;

    // 当前 UP 名单（可由活动批次设置，默认对齐 2026-12-18 冬至公告）
    private final Map<Character, List<Integer>> spiritUpLists = new java.util.TreeMap<>();
    private final Map<Character, Integer> shardUpBases = new java.util.TreeMap<>();
    public boolean lastSpiritUpHit;
    public boolean lastShardUpHit;
    public int specificRefundCount;

    public SpiritOps(SpiritState state, SpiritConfig config) {
        this.state = state;
        this.config = config;
        spiritUpLists.put('S', List.of(705));   // 诸葛果（12/18 冬至 S UP）
        spiritUpLists.put('A', List.of(513));   // 戏志才（12/18 冬至 A UP）
        spiritUpLists.put('B', List.of(402));   // 孙登（12/18 冬至 B UP）
        shardUpBases.put('A', 513);             // 戏志才碎片 UP
        shardUpBases.put('B', 402);             // 孙登碎片 UP
        state.items.putIfAbsent(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 30);
        state.items.putIfAbsent(SpiritConfig.itemKey(SpiritConfig.ID_TURNSHENG_DAN), 20);
        state.items.putIfAbsent(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN), 10);
        state.items.putIfAbsent(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN), 2000);
        state.items.putIfAbsent(SpiritConfig.itemKey(SpiritConfig.ID_EVOLVE_STONE), 5);
    }

    public void setSpiritUpList(char rate, List<Integer> ids) {
        spiritUpLists.put(Character.toUpperCase(rate), List.copyOf(ids));
    }

    public void setShardUpBase(char rate, int baseId) {
        shardUpBases.put(Character.toUpperCase(rate), baseId);
    }

    // ================= M7-1 唤灵与图鉴 / 加星保星 =================

    public int huanlingDraw(int count) {
        if (count != 1 && count != 10) return 0;
        String boxKey = SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX);
        if (state.itemCount(boxKey) < count) return 0;
        state.addItem(boxKey, -count);
        state.totalHuanlingDraws += count;
        for (int i = 0; i < count; i++) {
            state.huanlingValue++;
            resolveOneHuanlingOutcome();
        }
        int pity = config.intParam("huanlingPity");
        if (state.huanlingValue >= pity) {
            state.huanlingValue = 0;
            List<Integer> bPool = config.poolByRate('B');
            int baseId = bPool.get(state.nextInt(bPool.size()));
            grantSpiritInstance(baseId);
            state.lastAction = "huanling_pity100_B_" + baseId;
        }
        checkDrawMilestones();
        return count;
    }

    private void resolveOneHuanlingOutcome() {
        List<int[]> pool = config.huanlingSimPool();
        int total = 0;
        for (int[] row : pool) total += row[1];
        int roll = state.nextInt(total);
        int acc = 0;
        for (int[] row : pool) {
            acc += row[1];
            if (roll < acc) {
                if (row[0] == 1 || row[0] == 2 || row[0] == 3 || row[0] == 4) {
                    grantByRate((char) row[2]);
                } else if (row[0] == 5) {
                    List<Integer> all = new ArrayList<>(SpiritConfig.SPIRITS.keySet());
                    int bid = all.get(state.nextInt(all.size()));
                    state.addItem(SpiritConfig.shardKey(bid), 10);
                    state.lastAction = "huanling_shards_" + bid;
                } else {
                    state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN), 50);
                    state.lastAction = "huanling_lingyun";
                }
                return;
            }
        }
    }

    private void grantByRate(char rate) {
        List<Integer> pool = config.poolByRate(rate);
        if (pool.isEmpty()) return;
        int baseId = pool.get(state.nextInt(pool.size()));
        grantSpiritInstance(baseId);
    }

    /** 已拥有同 baseId 将灵时防重复：不新增实例，转化为该将灵碎片；返回实例 uid（新建或已拥有）。 */
    public int grantSpiritInstance(int baseId) {
        SpiritConfig.SpiritDef def = SpiritConfig.SPIRITS.get(baseId);
        if (def == null) return -1;
        for (SpiritInstance s : state.spirits) {
            if (s.baseId == baseId) {
                state.addItem(SpiritConfig.shardKey(baseId), config.intParam("simDuplicateShardConvert"));
                state.lastAction = "duplicate_converted_shard_" + baseId;
                return s.uid;
            }
        }
        SpiritInstance s = new SpiritInstance(state.nextUid++, baseId, def.baseRate());
        state.spirits.add(s);
        state.atlas.add(String.valueOf(baseId));
        if (state.activeSpiritUid == 0) state.activeSpiritUid = s.uid;
        state.lastAction = "grant_spirit_" + baseId + "_" + s.quality().label;
        return s.uid;
    }

    /** 精确发放指定品质组合（供测试与 UP 定向接口使用）：baseId 必须属该基础评级。 */
    public int grantSpiritOfQuality(int baseId, SpiritQuality targetQ) {
        SpiritConfig.SpiritDef def = SpiritConfig.SPIRITS.get(baseId);
        if (def == null || def.baseRate() != targetQ.baseRate) return -1;
        int uid = grantSpiritInstance(baseId);
        SpiritInstance s = state.findSpirit(uid);
        if (s != null && s.quality() != targetQ) {
            if (s.baseRate == 'A' && targetQ == SpiritQuality.AA) s.gameSkillExtra = true;
            if (s.baseRate == 'S') {
                s.gameSkillExtra = targetQ == SpiritQuality.SA || targetQ == SpiritQuality.SSA;
                s.cornSkillExtra = targetQ == SpiritQuality.SS || targetQ == SpiritQuality.SSA;
            }
        }
        return uid;
    }

    /** 加星：消耗 1 张加星卡（710468）；失败默认掉 1 星（不低于 0），若 useProtectCard 则消耗保星卡（710469）保星。 */
    public boolean starUp(int uid, boolean useProtectCard) {
        SpiritInstance s = state.findSpirit(uid);
        if (s == null || s.star >= config.intParam("simStarMax")) return false;
        String addKey = SpiritConfig.itemKey(SpiritConfig.ID_STAR_ADD);
        String protKey = SpiritConfig.itemKey(SpiritConfig.ID_STAR_PROTECT);
        if (state.itemCount(addKey) < 1) return false;
        if (useProtectCard && state.itemCount(protKey) < 1) return false;
        state.addItem(addKey, -1);
        boolean ok = state.nextInt(10000) < config.intParam("simStarBaseSuccessBps");
        if (ok) {
            s.star++;
            state.lastAction = "star_up_ok_" + s.star;
        } else if (useProtectCard) {
            state.addItem(protKey, -1);
            state.lastAction = "star_up_fail_protected_" + s.star;
        } else {
            s.star = Math.max(0, s.star - 1);
            state.lastAction = "star_up_fail_drop_" + s.star;
        }
        return ok;
    }

    /** 神吕蒙福袋（聚宝盆灵猎产出 210009）：产出加星卡/保星卡/资源（掉落组 2109000 结构，权重本地仿真）。 */
    public boolean openShenLingMengBag() {
        String key = SpiritConfig.itemKey(SpiritConfig.ID_SHENLM_BAG);
        if (state.itemCount(key) < 1) return false;
        state.addItem(key, -1);
        int r = state.nextInt(7);
        if (r == 0) state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_STAR_ADD), 1);
        else if (r == 1) state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_STAR_PROTECT), 1);
        else state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN), 250);
        state.lastAction = "open_shenlm_bag_" + r;
        return true;
    }

    // ================= M7-2 转生体系 =================

    /** 转生：source 须满级（默认普通档上限 25）；UP 武将池与碎片 UP 独立两次随机结算。 */
    public int rebirth(int sourceUid, boolean seniorPage) {
        SpiritInstance src = state.findSpirit(sourceUid);
        if (src == null) return -1;
        if (src.level < config.intParam("maxLevelNormalBand")) return -1;
        if (state.rebirthToday >= config.intParam("simRebirthDailyLimit")) return -1;
        int danId = seniorPage ? SpiritConfig.ID_HIGH_TURNSHENG_DAN : SpiritConfig.ID_TURNSHENG_DAN;
        String danKey = SpiritConfig.itemKey(danId);
        if (state.itemCount(danKey) < 1) return -1;
        state.addItem(danKey, -1);
        state.rebirthToday++;
        state.totalRebirths++;
        state.rebirthPity++;

        int bps = config.rebirthSuccessBps(src.baseRate, seniorPage);
        boolean forceSuccess = state.rebirthPity >= config.intParam("simRebirthPityCount");
        boolean success = forceSuccess || state.nextInt(10000) < bps;
        if (!success) {
            state.lastAction = "rebirth_fail_keep_source";
            return 0;
        }
        char nextRate = SpiritConfig.nextRateInChain(src.baseRate);
        int targetBaseId = pickRebirthSpiritWithUp(nextRate);
        // 碎片 UP 独立结算（独立随机序列、独立保底计数）
        rollShardUpIndependent(nextRate);

        int keepUid = src.uid;
        state.spirits.remove(src);
        SpiritInstance born = new SpiritInstance(keepUid, targetBaseId, SpiritConfig.SPIRITS.get(
                targetBaseId).baseRate());
        born.level = 1;
        state.spirits.add(born);
        state.atlas.add(String.valueOf(targetBaseId));
        if (state.activeSpiritUid == keepUid) state.activeSpiritUid = keepUid;
        checkRebirthMilestones();
        state.lastAction = "rebirth_ok_" + nextRate + "_" + targetBaseId;
        return keepUid;
    }

    /** 独立结算武将 UP（50% 官方公示结构 + 本地保底配置）。 */
    public int pickRebirthSpiritWithUp(char targetRate) {
        char r = Character.toUpperCase(targetRate);
        List<Integer> ups = spiritUpLists.getOrDefault(r, List.of());
        boolean hitUp = false;
        if (!ups.isEmpty()) {
            boolean byPity = state.spiritUpPity >= config.intParam("simRebirthPityCount");
            hitUp = byPity || state.nextInt(10000) < config.intParam("officialSpiritUpBps");
        }
        lastSpiritUpHit = hitUp && !ups.isEmpty();
        if (hitUp) {
            state.spiritUpPity = 0;
            return ups.get(state.nextInt(ups.size()));
        }
        state.spiritUpPity++;
        List<Integer> pool = config.poolByRate(r);
        return pool.get(state.nextInt(pool.size()));
    }

    /** 独立结算碎片 UP（不读取、不干扰武将 UP 的命中结果与 pity）。 */
    public int rollShardUpIndependent(char tierRate) {
        char r = Character.toUpperCase(tierRate);
        Integer upBase = shardUpBases.get(r);
        List<Integer> pool = config.poolByRate(r);
        if (pool.isEmpty()) return 0;
        boolean hit = false;
        if (upBase != null) {
            boolean byPity = state.shardUpPity >= config.intParam("simRebirthPityCount");
            hit = byPity || state.nextInt(10000) < config.intParam("officialShardUpBps");
        }
        lastShardUpHit = hit && upBase != null;
        int chosen;
        if (hit) {
            state.shardUpPity = 0;
            chosen = upBase;
        } else {
            state.shardUpPity++;
            chosen = pool.get(state.nextInt(pool.size()));
        }
        state.addItem(SpiritConfig.shardKey(chosen), 5);
        return chosen;
    }

    /** 指定武将转生丹转生（关索/周夷/诸葛果/戏志才/郭嘉/猪猪侠等客户端已实装道具）。 */
    public int rebirthWithSpecificDan(int sourceUid, int specificDanItemId) {
        SpiritInstance src = state.findSpirit(sourceUid);
        if (src == null || src.level < config.intParam("maxLevelNormalBand")) return -1;
        Integer targetBase = specificDanTargetBase(specificDanItemId);
        if (targetBase == null) return -1;
        String danKey = SpiritConfig.itemKey(specificDanItemId);
        String normKey = SpiritConfig.itemKey(SpiritConfig.ID_TURNSHENG_DAN);
        if (state.itemCount(danKey) < 1 || state.itemCount(normKey) < 1) return -1;
        SpiritConfig.SpiritDef def = SpiritConfig.SPIRITS.get(targetBase);
        // 目标须为 source 链上下一级或同级 S（C->B->A->S 约束）
        char expected = SpiritConfig.nextRateInChain(src.baseRate);
        if (def.baseRate() != expected) return -1;
        state.addItem(danKey, -1);
        state.addItem(normKey, -1);
        state.totalRebirths++;
        state.rebirthToday++;
        int keepUid = src.uid;
        state.spirits.remove(src);
        SpiritInstance born = new SpiritInstance(keepUid, targetBase, def.baseRate());
        state.spirits.add(born);
        state.atlas.add(String.valueOf(targetBase));
        state.lastAction = "specific_dan_rebirth_" + targetBase;
        return keepUid;
    }

    public static Integer specificDanTargetBase(int itemId) {
        return switch (itemId) {
            case SpiritConfig.ID_GUAN_SUO_DAN -> 713;
            case SpiritConfig.ID_ZHOU_YI_DAN -> 717;
            case SpiritConfig.ID_ZHU_GE_GUO_DAN -> 705;
            case SpiritConfig.ID_XI_ZHI_CAI_DAN -> 513;
            case SpiritConfig.ID_GUO_JIA_DAN -> 504;
            case SpiritConfig.ID_PIG_DAN -> 723;
            default -> null;
        };
    }

    /** 官方猪猪侠定向转生：满级 S+转生丹 或 满级 A+高级转生丹 + 定向转生丹 → 1级 S 猪猪侠；失败返还定向转生丹。 */
    public int directionalRebirthPig(int sourceUid) {
        SpiritInstance src = state.findSpirit(sourceUid);
        if (src == null || src.level < config.intParam("maxLevelNormalBand")) return -1;
        int otherDanId = src.baseRate == 'S' ? SpiritConfig.ID_TURNSHENG_DAN
                : src.baseRate == 'A' ? SpiritConfig.ID_HIGH_TURNSHENG_DAN : 0;
        if (otherDanId == 0) return -1;
        String dirKey = SpiritConfig.itemKey(SpiritConfig.ID_PIG_DAN);
        String otherKey = SpiritConfig.itemKey(otherDanId);
        if (state.itemCount(dirKey) < 1 || state.itemCount(otherKey) < 1) return -1;
        state.addItem(dirKey, -1);
        state.addItem(otherKey, -1);
        boolean ok = state.nextInt(10000) < config.intParam("simDirectionalSuccessBps");
        if (!ok) {
            // 失败返还定向转生丹（官方公告口径）；其余丹返还与否走本地仿真配置
            state.addItem(dirKey, 1);
            if (config.boolParam("simDirectionalRefundOtherDan")) state.addItem(otherKey, 1);
            specificRefundCount++;
            state.lastAction = "directional_pig_fail_refund_dir_dan";
            return 0;
        }
        int keepUid = src.uid;
        state.spirits.remove(src);
        SpiritInstance born = new SpiritInstance(keepUid, 723, 'S');
        born.level = 1;
        state.spirits.add(born);
        state.atlas.add("723");
        state.lastAction = "directional_pig_ok_723_lv1";
        return keepUid;
    }

    /** 将灵碎片 + 转生丹合成指定武将将灵（如曹婴无独立转生丹道具时的官方客户端碎片合成路径）。 */
    public int synthesizeSpecificSpirit(int baseId) {
        SpiritConfig.SpiritDef def = SpiritConfig.SPIRITS.get(baseId);
        if (def == null) return -1;
        String shardKey = SpiritConfig.shardKey(baseId);
        String danKey = SpiritConfig.itemKey(def.baseRate() == 'S' ? SpiritConfig.ID_HIGH_TURNSHENG_DAN
                : SpiritConfig.ID_TURNSHENG_DAN);
        if (state.itemCount(shardKey) < config.intParam("simSpecificShardCost")) return -1;
        if (state.itemCount(danKey) < 1) return -1;
        state.addItem(shardKey, -config.intParam("simSpecificShardCost"));
        state.addItem(danKey, -1);
        int uid = grantSpiritInstance(baseId);
        state.lastAction = "shard_synthesize_" + baseId + "_uid_" + uid;
        return uid;
    }

    /** B 级将灵福袋（201236）：必出 1 只 B 级将灵（本地仿真从官方 B 池抽取）。 */
    public boolean openBSpiritBag() {
        String key = SpiritConfig.itemKey(SpiritConfig.ID_B_FORTUNE_BAG);
        if (state.itemCount(key) < 1) return false;
        state.addItem(key, -1);
        List<Integer> pool = config.poolByRate('B');
        grantSpiritInstance(pool.get(state.nextInt(pool.size())));
        state.lastAction = "open_b_fortune_bag_ok";
        return true;
    }

    // ================= M7-3 养成与特权 =================

    /** 灵韵升级：每批消耗灵韵道具（本地仿真汇率），将灵等级受配置上限约束（普通档 1–25）。 */
    public int addLingyunExp(int uid) {
        SpiritInstance s = state.findSpirit(uid);
        if (s == null || s.level >= config.intParam("maxLevelNormalBand")) return -1;
        String lyKey = SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN);
        int cost = config.intParam("simLingyunBatch");
        if (state.itemCount(lyKey) < cost) return -1;
        state.addItem(lyKey, -cost);
        s.exp += config.intParam("simLingyunPerExp") * cost;
        int expNeeded = s.level * 100;
        while (s.exp >= expNeeded && s.level < config.intParam("maxLevelNormalBand")) {
            s.exp -= expNeeded;
            s.level++;
            expNeeded = s.level * 100;
        }
        if (s.level >= config.intParam("maxLevelNormalBand")) {
            s.level = config.intParam("maxLevelNormalBand");
            s.exp = 0;
        }
        state.lastAction = "lingyun_lv_" + s.level;
        return s.level;
    }

    /** 进化灵石升阶：将灵进化后必定提升 1 档基础品质（C→B→A→S 链，进化灵石 700025 道具说明一致）。 */
    public boolean evolveWithStone(int uid) {
        SpiritInstance s = state.findSpirit(uid);
        if (s == null || s.baseRate == 'S') return false;
        String key = SpiritConfig.itemKey(SpiritConfig.ID_EVOLVE_STONE);
        if (state.itemCount(key) < config.intParam("simEvolveStoneCost")) return false;
        char next = SpiritConfig.nextRateInChain(s.baseRate);
        // 进化灵石升阶改变本体基础评级：映射到该评级下同名或默认官方将灵定义
        Integer mapped = mapBaseIdForNewRate(s.baseId, next);
        if (mapped == null) return false;
        state.addItem(key, -config.intParam("simEvolveStoneCost"));
        s.baseRate = next;
        s.baseId = mapped;
        state.atlas.add(String.valueOf(mapped));
        state.lastAction = "evolve_stone_to_" + next + "_base_" + mapped;
        return true;
    }

    /** 将灵基础 ID 随评级升阶映射（官方 SpriteItemConf 命名同族优先，否则取该评级代表 ID）。 */
    public static Integer mapBaseIdForNewRate(int baseId, char nextRate) {
        SpiritConfig.SpiritDef def = SpiritConfig.SPIRITS.get(baseId);
        if (def != null) {
            // 官方 SpriteItemConf 同族命名（如孙登 C/B/A 同族）按名称匹配目标评级
            for (SpiritConfig.SpiritDef cand : SpiritConfig.SPIRITS.values()) {
                if (cand.baseRate() == nextRate && cand.name().equals(def.name())) return cand.baseId();
            }
        }
        // 无同名跨级将灵时返回该评级首个代表 ID（本地映射规则，报告披露）
        List<Integer> pool = new ArrayList<>();
        for (SpiritConfig.SpiritDef cand : SpiritConfig.SPIRITS.values()) {
            if (cand.baseRate() == nextRate) pool.add(cand.baseId());
        }
        Collections.sort(pool);
        return pool.isEmpty() ? null : pool.get(0);
    }

    /** 将灵特权档位：按等级分段（本地仿真档位阈值配置 1/5/10/15/20/25 -> 1..6 档）。 */
    public int privilegeTier(int uid) {
        SpiritInstance s = state.findSpirit(uid);
        if (s == null) return 0;
        return Math.min(6, 1 + (s.level - 1) / 5);
    }

    /** 聚宝盆【灵猎】产出周期（分钟）：官方 72 小时基础 - (品质档-1)*216 分钟，下限走本地仿真配置防非正。 */
    public long cornucopiaCycleMinutes(SpiritQuality q) {
        // 客户端 getReduceTime: ItemPeriod - (grade - 1) * ItemPeriodReduceTime，grade 对应品质序列位次
        int gradeIndex = qualityGradeIndex(q);
        long cycle = config.intParam("cornBasePeriodMinutes")
                - (long) (Math.max(1, gradeIndex) - 1) * config.intParam("cornReducePerQualityMinutes");
        return Math.max(config.intParam("simMinCornCycleMinutes"), cycle);
    }

    /** 客户端品质档索引：C/B/A/AA/S/SA/SS/SSA 递进位次（最低从 1 起算，避免基础 S 直接减空）。 */
    public static int qualityGradeIndex(SpiritQuality q) {
        return switch (q) {
            case E, D, C -> 1;
            case B -> 2;
            case A -> 3;
            case AA -> 4;
            case S -> 1;
            case SA -> 2;
            case SS -> 3;
            case SSA -> 4;
            case SSS -> 5;
        };
    }

    /** 聚宝盆收取：未解锁【灵猎】（cornSkillExtra）不可收取 S 级二阶产出；普通聚宝盆按等级与周期结算假道具。 */
    public int collectCornucopia(int uid, long nowMinute) {
        SpiritInstance s = state.findSpirit(uid);
        if (s == null || s.baseRate != 'S') return -1;
        long last = state.cornLastMinute.getOrDefault(uid, nowMinute);
        if (!state.cornLastMinute.containsKey(uid)) {
            state.cornLastMinute.put(uid, nowMinute);
            return 0;
        }
        long cycle = cornucopiaCycleMinutes(s.quality());
        long periods = (nowMinute - last) / cycle;
        if (periods <= 0) return 0;
        state.cornLastMinute.put(uid, last + periods * cycle);
        // 灵猎解锁后每周期额外必得福袋（公告「必然获得额外奖励」），神吕蒙系掉落灵猎福袋
        int bags = (int) Math.min(99, periods);
        int extraPerPeriod = s.cornSkillExtra ? 2 : 1;
        state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_SHENLM_BAG), bags * extraPerPeriod);
        state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN), (int) Math.min(5000, periods * s.level));
        state.lastAction = "corn_collect_periods_" + periods;
        return bags * extraPerPeriod;
    }

    // ================= M7-5 运营闭环 =================

    /** 每日限购兑换（对接如意莲/假元宝/道具；跨日 nextDay 重置 dailyBought）。 */
    public boolean dailyExchange(String offerKey, int maxDaily, long ruyiCost, long yuanbaoCost, String itemKey,
            int giveCount) {
        int bought = state.dailyBought.getOrDefault(offerKey, 0);
        if (bought >= maxDaily) return false;
        if (state.ruyiLotus < ruyiCost || state.yuanbao < yuanbaoCost) return false;
        state.ruyiLotus -= ruyiCost;
        state.yuanbao -= yuanbaoCost;
        state.dailyBought.merge(offerKey, 1, Integer::sum);
        state.addItem(itemKey, giveCount);
        state.lastAction = "daily_exchange_" + offerKey;
        return true;
    }

    /** 如意商城指定武将转生丹兑换结构（官方 12/18 关索转生丹 122800 如意莲限兑 1 次公示走配置入参）。 */
    public boolean exchangeGuanSuoDanWithRuyi(long officialRuyiPrice) {
        if (state.exchangedSpecific.contains("guan_suo_dan_122800")) return false;
        if (state.ruyiLotus < officialRuyiPrice) return false;
        state.ruyiLotus -= officialRuyiPrice;
        state.exchangedSpecific.add("guan_suo_dan_122800");
        state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_GUAN_SUO_DAN), 1);
        state.lastAction = "ruyi_exchange_guansuo_dan_once";
        return true;
    }

    /** 跨日重置：限购与当日转生次数重置；未消耗道具跨期保留。 */
    public void nextDay() {
        state.dayIndex++;
        state.dailyBought.clear();
        state.rebirthToday = 0;
        state.lastAction = "m7_next_day_" + state.dayIndex;
    }

    /** 跨期结转：更新期号、清空限购计数，道具/碎片/玉玺/将灵全部保留结转。 */
    public void rolloverPeriod(String newPeriodId) {
        state.periodId = newPeriodId;
        state.dailyBought.clear();
        state.rebirthToday = 0;
        state.lastAction = "m7_rollover_" + newPeriodId;
    }

    /** 连连看离线仿真抽取：严格按官方公示权重 31.14/8.02/9.21/14.17/1.62/1.09% + 剩余 34.75% 本地灵韵。 */
    public String lianlianKanRoll() {
        List<int[]> pool = config.lianlianKanSimPool();
        int r = state.nextInt(10000);
        int acc = 0;
        for (int[] row : pool) {
            acc += row[1];
            if (r < acc) {
                switch (row[0]) {
                    case 1 -> { grantByRate('C'); return "C_SPIRIT"; }
                    case 2 -> { grantByRate('B'); return "B_SPIRIT"; }
                    case 3 -> { state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN),
                            1); return "HIGH_DAN"; }
                    case 4 -> {
                        List<Integer> ap = config.poolByRate('A');
                        int bid = ap.get(state.nextInt(ap.size()));
                        state.addItem(SpiritConfig.shardKey(bid), 10);
                        return "A_SHARDS";
                    }
                    case 5 -> { grantByRate('D'); return "D_SPIRIT"; }
                    case 6 -> { grantByRate('E'); return "E_SPIRIT"; }
                    default -> { state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_LINGYUN),
                            100); return "SIM_LINGYUN_REST"; }
                }
            }
        }
        return "NONE";
    }

    private void checkDrawMilestones() {
        // 进度由 state.totalHuanlingDraws 派生，奖励通过 claimMilestoneOnce 显式领取并防重
    }

    private void checkRebirthMilestones() {
        // 进度由 state.totalRebirths 派生，奖励通过 claimMilestoneOnce 显式领取并防重
    }

    public boolean claimMilestoneOnce(String kind, int milestone) {
        if ("draw".equals(kind)) {
            String tag = "D" + milestone;
            if (state.totalHuanlingDraws < milestone || state.drawMilestones.contains(tag)) return false;
            state.drawMilestones.add(tag);
            state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HUANLING_BOX), 3);
            return true;
        }
        if ("rebirth".equals(kind)) {
            String tag = "R" + milestone;
            if (state.totalRebirths < milestone || state.rebirthMilestones.contains(tag)) return false;
            state.rebirthMilestones.add(tag);
            state.addItem(SpiritConfig.itemKey(SpiritConfig.ID_HIGH_TURNSHENG_DAN), 1);
            return true;
        }
        return false;
    }


    /** 免费自用线按名称获取客户端全量 57 将灵之一（含排行榜来源的神赵云 703；零真实支付、假道具零扣费赠送/假元宝免费接口）。 */
    public int freeObtainByName(String spiritName) {
        for (SpiritConfig.SpiritDef def : SpiritConfig.SPIRITS.values()) {
            if (def.name().equals(spiritName)) {
                return grantSpiritInstance(def.baseId());
            }
        }
        return -1;
    }


    // ================= GM 代金券模式（本地模拟充值，零真实支付、零联网） =================

    /** GM 模拟充值：发放指定数量假代金券并模拟官方充值附赠假元宝（本地仿真比例），不触碰任何真实支付接口。 */
    public long gmMockRecharge(long voucherAmount) {
        if (voucherAmount <= 0) return -1;
        state.gmVouchers += voucherAmount;
        state.gmSimRechargeFlow += voucherAmount;
        long bonusYb = voucherAmount * config.intParam("gmRechargeBonusYuanbaoPerVoucher");
        state.yuanbao += bonusYb;
        state.lastAction = "gm_mock_recharge_v_" + voucherAmount + "_yb_" + bonusYb;
        return state.gmVouchers;
    }

    /** GM 商城礼包购买：优先扣代金券（GM 模式），非 GM 模式按配置比例扣假元宝；走每日限购与跨日重置。 */
    public boolean gmBuyOffer(String offerId) {
        SpiritConfig.GmOffer target = null;
        for (SpiritConfig.GmOffer o : config.gmShopOffers()) {
            if (o.id().equals(offerId)) target = o;
        }
        if (target == null) return false;
        String limitKey = "gm:" + offerId;
        int bought = state.dailyBought.getOrDefault(limitKey, 0);
        if (bought >= target.dailyLimit()) return false;
        long cost = target.voucherPrice();
        if (state.gmMode) {
            if (state.gmVouchers < cost) return false;
            state.gmVouchers -= cost;
        } else {
            long ybCost = cost * config.intParam("gmVoucherPriceScaleYuanbao");
            if (state.yuanbao < ybCost) return false;
            state.yuanbao -= ybCost;
        }
        state.dailyBought.merge(limitKey, 1, Integer::sum);
        for (Map.Entry<String, Integer> e : target.items().entrySet()) {
            state.addItem(e.getKey(), e.getValue());
        }
        if (target.spiritBaseId() > 0) {
            grantSpiritInstance(target.spiritBaseId());
        }
        state.lastAction = "gm_buy_offer_" + offerId;
        return true;
    }

    /** 任意客户端 57 将灵代金券直购（如神赵云 703），每日限购可配置，重复拥有自动转碎片。 */
    public boolean gmBuySpiritByVoucher(int baseId, long voucherPrice) {
        if (!SpiritConfig.SPIRITS.containsKey(baseId) || voucherPrice < 0) return false;
        String limitKey = "gmSpirit:" + baseId;
        int limit = config.intParam("gmSpiritDailyLimit");
        if (state.dailyBought.getOrDefault(limitKey, 0) >= limit) return false;
        if (state.gmMode) {
            if (state.gmVouchers < voucherPrice) return false;
            state.gmVouchers -= voucherPrice;
        } else {
            long ybCost = voucherPrice * config.intParam("gmVoucherPriceScaleYuanbao");
            if (state.yuanbao < ybCost) return false;
            state.yuanbao -= ybCost;
        }
        state.dailyBought.merge(limitKey, 1, Integer::sum);
        grantSpiritInstance(baseId);
        state.lastAction = "gm_buy_spirit_" + baseId;
        return true;
    }

    public SpiritState getState() {
        return state;
    }

    public Map<String, String> configSnapshotPublicity() {
        return config.officialPublicityTable();
    }

    public Map<String, String> configSnapshotLocalSim() {
        return config.localSimRateTable();
    }
}
