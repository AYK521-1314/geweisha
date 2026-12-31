package com.sgsreplica.core.m5;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * M5-3 PVE 铜雀夺袍、6.5.1 武将练习、图鉴筛选/界限形态、公会重置/商店已拥有与包裹金票离线规则。
 */
public final class M5PlayModesOps {
    public record GuideEntry(String id, String name, String quality, String gender, String country, String tag,
                             boolean hasGuide, boolean hasBiography, boolean hasJieForm) {}

    /** 图鉴筛选样本（含五品质、男女、神势力、标签、列传、威系列攻略与界限形态；覆盖 6.4.1–6.5.1 筛选项）。 */
    public static final List<GuideEntry> GUIDE_SAMPLE = List.of(
            new GuideEntry("g_liubei", "刘备", "普通", "男", "蜀", "辅助", false, true, true),
            new GuideEntry("g_guanyu", "关羽", "稀有", "男", "蜀", "输出", false, true, true),
            new GuideEntry("g_zhenji", "甄姬", "史诗", "女", "魏", "爆发", false, true, true),
            new GuideEntry("g_caocao", "曹操", "传说", "男", "魏", "控制", true, true, true),
            new GuideEntry("g_shenlv", "神吕布", "限定", "男", "神", "输出", true, true, false),
            new GuideEntry("g_diaochan", "貂蝉", "稀有", "女", "群", "控制", false, true, false),
            new GuideEntry("g_weiwu", "威武将甲", "传说", "女", "群", "辅助", true, true, false),
            new GuideEntry("g_shenzhang", "神张角", "限定", "男", "神", "爆发", true, true, false),
            new GuideEntry("g_zhugeliang", "诸葛亮", "传说", "男", "蜀", "控制", true, true, true),
            new GuideEntry("g_machao", "马超", "史诗", "女", "群", "输出", false, true, false)
    );

    public static final List<String> QUALITIES = List.of("普通", "稀有", "史诗", "传说", "限定");
    public static final int PVE_MIN_LEVEL = 30;
    public static final int PRACTICE_MIN_LEVEL = 7;

    private final M5ShopState s;

    public M5PlayModesOps(M5ShopState state) { this.s = state; }

    // ---- PVE 铜雀夺袍（用户给定 12/18 规则：30 级、每日 2 次奖励、胜利消耗次数、无需道具） ----

    public boolean pveUnlocked() { return s.playerLevel >= PVE_MIN_LEVEL; }

    /** 模拟一局 PVE：胜利时若有剩余奖励次数则扣 1 次并发假奖励；失败不扣奖励次数、不发奖。 */
    public String pveFinish(boolean win) {
        if (!pveUnlocked()) return "LOCKED";
        if (!win) return "LOSE_NO_COST";
        if (s.pveRewardLeft <= 0) { s.pveTotalWins++; return "WIN_NO_REWARD_LEFT"; }
        s.pveRewardLeft--;
        s.pveTotalWins++;
        s.items.merge("pve_pao_reward", 1, Integer::sum);
        s.yuanbao += 50L;
        return "WIN_REWARD|" + s.pveRewardLeft;
    }

    // ---- 武将练习（6.5.1 官方规则） ----

    public boolean createPracticeRoom() {
        if (s.playerLevel < PRACTICE_MIN_LEVEL) return false;
        s.practiceInGame = false;
        s.practiceHandSwaps = 0;
        return true;
    }

    /** 配置仅暂存（官方：设置仅下局生效），校验出牌时间只允许 15/30/60 秒。 */
    public boolean setPracticeConfig(List<String> generals4, int timeSec) {
        if (generals4 == null || generals4.size() != 4) return false;
        if (timeSec != 15 && timeSec != 30 && timeSec != 60) return false;
        s.pendingPracticeGenerals.clear();
        s.pendingPracticeGenerals.addAll(generals4);
        s.pendingPracticeTimeSec = timeSec;
        return true;
    }

    /** 开始新一局：应用下局设置并校验 4 名武将全局不重复（1 玩家 + 3 AI）。 */
    public boolean startPracticeRound() {
        if (s.playerLevel < PRACTICE_MIN_LEVEL || s.pendingPracticeGenerals.size() != 4) return false;
        Set<String> distinct = new HashSet<>(s.pendingPracticeGenerals);
        if (distinct.size() != 4) return false;
        s.practiceGenerals.clear();
        s.practiceGenerals.addAll(s.pendingPracticeGenerals);
        s.practiceTimeSec = s.pendingPracticeTimeSec;
        s.practiceInGame = true;
        s.practiceFirstRound = true;
        s.practiceHandSwaps = 0;
        return true;
    }

    /** 首轮无限换手牌：不消耗手气卡道具（完全不动 items 中的 hand_luck_card）。 */
    public boolean swapFirstRoundHand() {
        if (!s.practiceInGame || !s.practiceFirstRound) return false;
        s.practiceHandSwaps++;
        return true;
    }

    public void enterSecondRoundForTest() { s.practiceFirstRound = false; }

    /** 随时退出：无惩罚，回到房间（不清空已获资产、不写战绩）。 */
    public boolean exitPracticeRoom() {
        s.practiceInGame = false;
        return true;
    }

    /** 练习结算：仅返回展示文本，严格数据隔离（胜率/战绩/段位/任务/成就/奖励道具一概不碰）。 */
    public String settlePracticeRound(boolean win) {
        s.practiceInGame = false;
        return (win ? "练习胜" : "练习负") + "（数据隔离：不计胜率/战绩/段位/任务/成就，不产奖励）";
    }

    // ---- 图鉴筛选与界限突破形态切换 ----

    /** 多维筛选：品质（五品质）、性别、势力（含神）、标签、攻略存在、列传存在、国家列传神势力。 */
    public List<GuideEntry> filterGuides(String quality, String gender, String country, String tag,
                                         boolean onlyGuide, boolean onlyBiography) {
        List<GuideEntry> out = new ArrayList<>();
        for (GuideEntry g : GUIDE_SAMPLE) {
            if (quality != null && !quality.isBlank() && !g.quality().equals(quality)) continue;
            if (gender != null && !gender.isBlank() && !g.gender().equals(gender)) continue;
            if (country != null && !country.isBlank() && !g.country().equals(country)) continue;
            if (tag != null && !tag.isBlank() && !g.tag().equals(tag)) continue;
            if (onlyGuide && !g.hasGuide()) continue;
            if (onlyBiography && !g.hasBiography()) continue;
            out.add(g);
        }
        return out;
    }

    /** 界限突破形态切换（6.4.6）：无界限形态条目不可切换。 */
    public boolean toggleJieForm(String guideId) {
        GuideEntry found = null;
        for (GuideEntry g : GUIDE_SAMPLE) if (g.id().equals(guideId)) found = g;
        if (found == null || !found.hasJieForm()) return false;
        if (s.jieFormActive.contains(guideId)) s.jieFormActive.remove(guideId);
        else s.jieFormActive.add(guideId);
        return true;
    }

    public boolean isJieForm(String guideId) { return s.jieFormActive.contains(guideId); }

    // ---- 公会重置、公会商店已拥有标识、包裹金票跳转 ----

    public boolean resetGuildUi() {
        s.guildResetDone = true;
        s.items.remove("guild_red_dot");
        return true;
    }

    /** 公会商店条目角标：已拥有商品严格返回 "已拥有"（6.5.1 公告第 7 条结构）。 */
    public String guildShopBadge(String itemKey) {
        return s.ownedGuildItems.contains("guild:" + itemKey) ? "已拥有" : "";
    }

    public boolean buyGuildShopItem(String itemKey) {
        if (s.ownedGuildItems.contains("guild:" + itemKey)) return false;
        s.ownedGuildItems.add("guild:" + itemKey);
        s.items.merge("guild_goods_" + itemKey, 1, Integer::sum);
        return true;
    }

    /** 包裹金票跳转按钮：有金票时返回目标兑换界面标识（6.5.1 公告第 8 条结构）。 */
    public String bagGoldTicketTarget() {
        return s.goldTickets > 0 ? "yuXiExchange" : "";
    }
}
