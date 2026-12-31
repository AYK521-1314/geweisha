package com.sgsreplica.core.m8;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** M8 玩法产券与消费桥接配置（全部数值集中在此，均标注本地仿真数值，与首邮配置分离）。 */
public final class VoucherIncomeConfig {
    public record TaskRule(String id, String metric, int threshold, long reward, String desc) {}

    public record ActivityRewardRule(String id, long reward, int dailyLimit, String sourceLabel) {}

    public static final Set<String> MATCH_MODES = Set.of("身份", "2v2", "欢乐成双");
    public static final Set<String> EXPENSE_TARGETS = Set.of("商城", "抽奖", "战令月卡", "将灵直购");
    /** M12 新增收支明细去向，与旧四项分离展示，保证旧 M8 四项断言不变。 */
    public static final Set<String> M12_EXPENSE_TARGETS = Set.of(
            "武将招募", "纳贤", "祈福", "皮肤", "PVE");

    public final Map<String, Object> params = new LinkedHashMap<>();
    private final List<TaskRule> tasks = new ArrayList<>();
    private final List<ActivityRewardRule> activityRules = new ArrayList<>();

    public VoucherIncomeConfig() {
        // 对局掉落（L：本地仿真数值；基础 8~15 + 胜方加成 + 当日首胜加成，渠道每日上限防刷）
        params.put("matchDropBps", 3_500);
        params.put("matchBaseMin", 8);
        params.put("matchBaseMax", 15);
        params.put("matchWinBonus", 2);
        params.put("matchFirstWinBonus", 5);
        params.put("matchDailyCap", 150);
        // 四类渠道每日上限与全局每日总上限（L：本地仿真数值）
        params.put("taskDailyCap", 300);
        params.put("pveDailyCap", 120);
        params.put("activityDailyCap", 200);
        params.put("dailyTotalCap", 600);
        // PVE：对齐官方文和乱武金镝 12/30/45 数值锚点与每天补充至 2 次、胜利消耗次数（发放代金券为本地仿真）
        params.put("pveCasualReward", 12L);
        params.put("pveNormalReward", 30L);
        params.put("pveHardReward", 45L);
        params.put("pveDailyRewardMax", 2);
        // 消费桥接价格（L：本地仿真数值；M5 商城商品价直接读取 M5ShopOps 原商品假元宝价 1:1）
        params.put("ruyiQianTicketVoucherPrice", 100L);
        params.put("duoBaoSingleVoucherPrice", 50L);
        params.put("duoBaoTenVoucherPrice", 500L);
        params.put("prayYuanbaoEquivalentPrice", 200L);
        params.put("lianlianKanRollVoucherPrice", 60L);
        params.put("battlePassUnlockVoucherPrice", 128L);

        // 每日任务结构：完成 1 局 + 官方累计 3/5/10 局结构 + 将灵使用与图鉴打开（奖励均为本地仿真数值）
        tasks.add(new TaskRule("game_1", "games", 1, 20L, "每日完成 1 局游戏"));
        tasks.add(new TaskRule("game_3", "games", 3, 30L, "累计完成 3 局游戏"));
        tasks.add(new TaskRule("game_5", "games", 5, 40L, "累计完成 5 局游戏"));
        tasks.add(new TaskRule("game_10", "games", 10, 50L, "累计完成 10 局游戏"));
        tasks.add(new TaskRule("spirit_use_1", "spiritUse", 1, 25L, "使用将灵 1 次"));
        tasks.add(new TaskRule("atlas_open_1", "atlasOpen", 1, 15L, "打开将灵图鉴 1 次"));

        // 活动与签到奖励池（接入 M5 签到/战令/月卡/运营活动结构；奖励数值本地仿真）
        activityRules.add(new ActivityRewardRule("sign_daily", 20L, 1, "签到"));
        activityRules.add(new ActivityRewardRule("pass_lv_reward", 30L, 2, "战令"));
        activityRules.add(new ActivityRewardRule("month_daily_reward", 30L, 1, "月卡"));
        activityRules.add(new ActivityRewardRule("op_festival_pool", 25L, 3, "运营活动"));
    }

    public int intParam(String key) {
        return ((Number) params.get(key)).intValue();
    }

    public long longParam(String key) {
        return ((Number) params.get(key)).longValue();
    }

    public boolean allowedMatchMode(String mode) {
        return MATCH_MODES.contains(mode);
    }

    public List<TaskRule> tasks() {
        return List.copyOf(tasks);
    }

    public TaskRule taskById(String id) {
        for (TaskRule r : tasks) {
            if (r.id().equals(id)) {
                return r;
            }
        }
        return null;
    }

    public List<ActivityRewardRule> activityRules() {
        return List.copyOf(activityRules);
    }

    public ActivityRewardRule activityRuleById(String id) {
        for (ActivityRewardRule r : activityRules) {
            if (r.id().equals(id)) {
                return r;
            }
        }
        return null;
    }

    public String pveRewardParamKey(String difficulty) {
        return switch (difficulty) {
            case "casual", "休闲" -> "pveCasualReward";
            case "normal", "普通" -> "pveNormalReward";
            case "hard", "困难" -> "pveHardReward";
            default -> null;
        };
    }

    public String channelCapParamKey(String channel) {
        return switch (channel) {
            case VoucherEconomy.CH_MATCH -> "matchDailyCap";
            case VoucherEconomy.CH_TASK -> "taskDailyCap";
            case VoucherEconomy.CH_PVE -> "pveDailyCap";
            case VoucherEconomy.CH_ACTIVITY -> "activityDailyCap";
            default -> "dailyTotalCap";
        };
    }

    public Map<String, String> localSimPublicTable() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("首邮启动资金", "10000 代金券 + 9 类道具（首邮独立配置，本地仿真数值）");
        m.put("对局掉落", "身份/2v2/欢乐成双胜利 35% 概率基础 8~15 + 胜方 2 + 首胜 5，日上限 150（本地仿真数值）");
        m.put("每日任务", "1 局 20 / 3 局 30 / 5 局 40 / 10 局 50 / 用将灵 25 / 开图鉴 15（本地仿真数值）");
        m.put("PVE 产出", "休闲 12 / 普通 30 / 困难 45，每日 2 次奖励次数胜利消耗（锚点官方、发放本地仿真）");
        m.put("活动签到", "签到 20、战令 30、月卡 30、运营活动 25，各自每日限次（本地仿真数值）");
        m.put("防护上限", "渠道日上限对局150/任务300/PVE120/活动200，全局日产出上限 600（本地仿真数值）");
        return m;
    }
}
