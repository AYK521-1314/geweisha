package com.sgsreplica.core.m8;

import com.sgsreplica.core.m7.SpiritConfig;
import com.sgsreplica.core.m7.SpiritOps;

/** M8 代金券现金式钱包与四类玩法产券状态机（零后台、零凭空加券入口、零充值档位发奖）。 */
public final class VoucherEconomy {
    public static final String CH_MATCH = "对局";
    public static final String CH_TASK = "任务";
    public static final String CH_PVE = "PVE";
    public static final String CH_ACTIVITY = "活动";
    public static final String SRC_MAIL = "首邮";

    public static final String EXP_SHOP = "商城";
    public static final String EXP_LOTTERY = "抽奖";
    public static final String EXP_PASS = "战令月卡";
    public static final String EXP_SPIRIT = "将灵直购";

    public final VoucherState state;
    public final VoucherMailConfig mailConfig;
    public final VoucherIncomeConfig incomeConfig;

    public VoucherEconomy(VoucherState state, VoucherMailConfig mailConfig,
                          VoucherIncomeConfig incomeConfig) {
        this.state = state;
        this.mailConfig = mailConfig;
        this.incomeConfig = incomeConfig;
    }

    /** 每份存档首次登录投递系统邮件（未读角标=1）；已投递或已领取后重复调用幂等不变。 */
    public void ensureStartupMail() {
        if (!state.mailDelivered && !state.mailClaimed) {
            state.mailDelivered = true;
            state.mailUnread = true;
            state.mailTitle = mailConfig.title();
            state.lastAction = "m8_startup_mail_delivered";
        }
        if (state.mailClaimed && state.mailUnread) {
            state.mailUnread = false;
        }
    }

    public long balance() {
        return state.balance;
    }

    public int unreadMailCount() {
        return state.mailDelivered && state.mailUnread && !state.mailClaimed ? 1 : 0;
    }

    /** 领取首邮：原子入账 10,000 余额与启航道具包，置 mailClaimed=true，永久防重。 */
    public boolean claimStartupMail() {
        if (state.mailClaimed) {
            return false;
        }
        ensureStartupMail();
        long amount = mailConfig.voucherAmount();
        state.balance += amount;
        state.totalIncome += amount;
        for (var e : mailConfig.items().entrySet()) {
            if (e.getValue() != null && e.getValue() > 0) {
                state.items.merge(e.getKey(), e.getValue(), Integer::sum);
            }
        }
        state.mailClaimed = true;
        state.mailUnread = false;
        appendLedger("收入", SRC_MAIL, mailConfig.title(), amount);
        state.lastAction = "m8_startup_mail_claimed_v_" + amount;
        return true;
    }

    /** 现金式 1:1 扣款：任意正整数金额按值扣减，无面额、无满减/最低消费门槛；余额不足原样拒绝。 */
    public boolean spend(long amount, String targetCategory, String detail) {
        if (amount <= 0L || (!VoucherIncomeConfig.EXPENSE_TARGETS.contains(targetCategory)
                && !VoucherIncomeConfig.M12_EXPENSE_TARGETS.contains(targetCategory))
                || state.balance < amount) {
            return false;
        }
        state.balance -= amount;
        state.totalExpense += amount;
        appendLedger("支出", targetCategory, detail, amount);
        state.lastAction = "m8_spend_" + targetCategory + "_" + amount;
        return true;
    }

    /** 对局结算：身份/2v2/欢乐成双胜利概率掉落基础 8~15 + 胜方/首胜加成；每局结果入 matchRecords 与 stateTrace。 */
    public long recordMatch(String mode, boolean win) {
        if (!incomeConfig.allowedMatchMode(mode)) {
            return -1L;
        }
        state.gamesToday++;
        long dropped = 0L;
        if (win) {
            boolean firstWin = !state.matchFirstWinDone;
            state.matchFirstWinDone = true;
            if (state.nextInt(10_000) < incomeConfig.intParam("matchDropBps")) {
                int lo = incomeConfig.intParam("matchBaseMin");
                int hi = incomeConfig.intParam("matchBaseMax");
                dropped = lo + state.nextInt(Math.max(1, hi - lo + 1))
                        + incomeConfig.intParam("matchWinBonus")
                        + (firstWin ? incomeConfig.intParam("matchFirstWinBonus") : 0);
            }
        }
        long actual = dropped > 0L ? creditGameplay(CH_MATCH, dropped, mode + (win ? "胜利" : "失败")) : 0L;
        state.matchRecords.add(state.dayIndex + ":" + mode + ":win=" + win + ":drop=" + actual
                + ":bal=" + state.balance);
        state.lastAction = "m8_match_" + mode + "_" + (win ? "win" : "lose") + "_drop_" + actual;
        return actual;
    }

    public void recordSpiritUse() {
        state.spiritUseToday++;
        state.lastAction = "m8_spirit_used_" + state.spiritUseToday;
    }

    public void recordAtlasOpen() {
        state.atlasOpenToday++;
        state.lastAction = "m8_atlas_opened_" + state.atlasOpenToday;
    }

    public int taskProgress(String taskId) {
        VoucherIncomeConfig.TaskRule r = incomeConfig.taskById(taskId);
        if (r == null) {
            return 0;
        }
        return switch (r.metric()) {
            case "games" -> state.gamesToday;
            case "spiritUse" -> state.spiritUseToday;
            case "atlasOpen" -> state.atlasOpenToday;
            default -> 0;
        };
    }

    /** 每日任务领奖：达标且当日未领，受任务渠道与全局日上限约束；跨日自动重置进度与已领集合。 */
    public long claimTask(String taskId) {
        VoucherIncomeConfig.TaskRule r = incomeConfig.taskById(taskId);
        if (r == null || state.claimedTasks.contains(taskId) || taskProgress(taskId) < r.threshold()) {
            return 0L;
        }
        long actual = creditGameplay(CH_TASK, r.reward(), r.desc());
        if (actual > 0L) {
            state.claimedTasks.add(taskId);
            state.lastAction = "m8_claim_task_" + taskId + "_" + actual;
        }
        return actual;
    }

    /** PVE 胜利按休闲/普通/困难产券（12/30/45 锚点，本地仿真发放）；仅胜利且剩余奖励次数 >0 时消耗 1 次。 */
    public long settlePve(String difficulty, boolean win) {
        String pkey = incomeConfig.pveRewardParamKey(difficulty);
        if (pkey == null) {
            return -1L;
        }
        if (!win) {
            state.lastAction = "m8_pve_" + difficulty + "_lose_no_reward";
            return 0L;
        }
        if (state.pveRewardsLeft <= 0) {
            state.lastAction = "m8_pve_" + difficulty + "_win_no_reward_left";
            return 0L;
        }
        long amount = incomeConfig.longParam(pkey);
        long actual = creditGameplay(CH_PVE, amount, difficulty + "难度胜利");
        if (actual > 0L) {
            state.pveRewardsLeft--;
            state.lastAction = "m8_pve_" + difficulty + "_win_reward_" + actual + "_left_" + state.pveRewardsLeft;
        }
        return actual;
    }

    /** 活动与签到奖励池按日限次领取（M5 限次与跨日重置结构）。 */
    public long claimActivityReward(String ruleId) {
        VoucherIncomeConfig.ActivityRewardRule r = incomeConfig.activityRuleById(ruleId);
        if (r == null) {
            return 0L;
        }
        int bought = state.dailyActivityBought.getOrDefault(ruleId, 0);
        if (bought >= r.dailyLimit()) {
            return 0L;
        }
        long actual = creditGameplay(CH_ACTIVITY, r.reward(), r.sourceLabel() + ":" + ruleId);
        if (actual > 0L) {
            state.dailyActivityBought.merge(ruleId, 1, Integer::sum);
            state.lastAction = "m8_activity_" + ruleId + "_" + actual;
        }
        return actual;
    }

    /** 周期型活动一次性奖励防重：跨日不重置，仅活动换期 rolloverActivityPeriod 后允许新期领取。 */
    public long claimActivityOnce(String claimKey, long amount) {
        if (claimKey == null || claimKey.isBlank() || amount <= 0L || state.activityOnceClaimed.contains(claimKey)) {
            return 0L;
        }
        long actual = creditGameplay(CH_ACTIVITY, amount, "周期活动:" + claimKey);
        if (actual > 0L) {
            state.activityOnceClaimed.add(claimKey);
            state.lastAction = "m8_activity_once_" + claimKey + "_" + actual;
        }
        return actual;
    }

    public void rolloverActivityPeriod() {
        state.activityOnceClaimed.clear();
        state.lastAction = "m8_activity_period_rollover";
    }

    private long creditGameplay(String channel, long amount, String detail) {
        String capKey = incomeConfig.channelCapParamKey(channel);
        long chCap = incomeConfig.longParam(capKey);
        long chUsed = state.dailyChannelIncome.getOrDefault(channel, 0);
        long chRemain = Math.max(0L, chCap - chUsed);
        long totalRemain = Math.max(0L, incomeConfig.longParam("dailyTotalCap") - state.dailyTotalIncome);
        long give = Math.min(amount, Math.min(chRemain, totalRemain));
        if (give <= 0L) {
            return 0L;
        }
        state.balance += give;
        state.totalIncome += give;
        state.dailyTotalIncome += give;
        state.dailyChannelIncome.merge(channel, (int) Math.min(Integer.MAX_VALUE, give), Integer::sum);
        appendLedger("收入", channel, detail, give);
        return give;
    }

    /** 跨日重置：清日计数与任务/活动日限次，PVE 奖励次数补充至配置上限（大于等于上限不扣减），钱包与首邮标记保留。 */
    public void nextDay() {
        state.dayIndex++;
        state.dailyChannelIncome.clear();
        state.dailyTotalIncome = 0L;
        state.gamesToday = 0;
        state.spiritUseToday = 0;
        state.atlasOpenToday = 0;
        state.matchFirstWinDone = false;
        state.claimedTasks.clear();
        state.dailyActivityBought.clear();
        state.pveRewardsLeft = Math.max(state.pveRewardsLeft, incomeConfig.intParam("pveDailyRewardMax"));
        state.lastAction = "m8_next_day_" + state.dayIndex;
    }

    /** 跨日同步重置 M7 SpiritState 日限购（gmBuySpiritByVoucher / 礼包每日限买随之重置）。 */
    public void nextDay(SpiritOps spiritOps) {
        if (spiritOps != null) {
            spiritOps.nextDay();
        }
        nextDay();
    }

    /** M7 联动：复用原 gmBuySpiritByVoucher 校验每日限购并发放将灵，但改由 M8 现金钱包 1:1 扣余额。 */
    public boolean buySpiritByVoucher(SpiritOps spiritOps, int baseId, long voucherPrice) {
        if (spiritOps == null || !SpiritConfig.SPIRITS.containsKey(baseId) || voucherPrice < 0L
                || state.balance < voucherPrice) {
            return false;
        }
        long oldGmv = spiritOps.state.gmVouchers;
        boolean oldMode = spiritOps.state.gmMode;
        spiritOps.state.gmVouchers = Math.max(oldGmv, voucherPrice);
        spiritOps.state.gmMode = true;
        boolean ok;
        try {
            ok = spiritOps.gmBuySpiritByVoucher(baseId, voucherPrice);
        } finally {
            spiritOps.state.gmVouchers = oldGmv;
            spiritOps.state.gmMode = oldMode;
        }
        if (!ok) {
            return false;
        }
        if (voucherPrice > 0L) {
            return spend(voucherPrice, EXP_SPIRIT, "gmBuySpiritByVoucher:" + baseId);
        }
        appendLedger("支出", EXP_SPIRIT, "gmBuySpiritByVoucher:" + baseId, 0L);
        return true;
    }

    public long channelIncomeToday(String channel) {
        return state.dailyChannelIncome.getOrDefault(channel, 0);
    }

    private void appendLedger(String direction, String category, String detail, long amount) {
        state.ledger.add(new VoucherLedgerEntry(state.nextLedgerSeq++, direction, category, detail,
                amount, state.balance, state.dayIndex));
    }
}
