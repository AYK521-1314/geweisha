package com.sgsreplica.core.m3;

import com.sgsreplica.core.m5.M52NaxianQianOps;

/** B2-0 免费解锁与 150 抽本地仿真操作机（防重复领取、窗口与印记校验、固定 SplitMix64 可复现）。 */
public final class FreeSssUnlockOps {
    private final FreeSssUnlockState s;
    private final FreeSssUnlockConfig cfg;

    public FreeSssUnlockOps(FreeSssUnlockState state, FreeSssUnlockConfig config) {
        this.s = state;
        this.cfg = config;
    }

    /** 首次进入投递未读邮件（结构同 M8 首邮 mailDelivered/mailUnread 字段），幂等。 */
    public void ensureStartupMail() {
        if (!s.mailDelivered) {
            s.mailDelivered = true;
            s.mailUnread = true;
            s.mailTitle = cfg.mailTitle();
            s.lastAction = "mail_delivered";
        }
    }

    public int unreadMailCount() {
        return s.mailUnread ? 1 : 0;
    }

    /**
     * 领取登录礼：永久谋黄盖 + 150 抽（本地仿真数值：发放 150 个 M5-2 纳贤令道具供免费招募消耗，不花假元宝）。
     * 同时登记到 M5-2 ownedGenerals（"cid:1682"）。
     */
    public boolean claimMouHuangGaiGift(long authoritativeNowMs, String clockLabel) {
        ensureStartupMail();
        if (s.mailClaimed || s.mouHuangGaiOwned) {
            s.lastAction = "claim_mouhg_rejected_duplicate";
            return false;
        }
        s.mailClaimed = true;
        s.mailUnread = false;
        s.mouHuangGaiOwned = true;
        s.mouHuangGaiClaimedAtMs = authoritativeNowMs;
        s.recruitTicketsLeft += FreeSssUnlockConfig.FREE_RECRUIT_TOTAL;
        s.sharedItems.merge("recruit_ticket", FreeSssUnlockConfig.FREE_RECRUIT_TOTAL, Integer::sum);
        s.recruitState.items.merge("naxian_ticket", FreeSssUnlockConfig.FREE_RECRUIT_TOTAL, Integer::sum);
        s.recruitState.ownedGenerals.add("cid:1682");
        s.lastClockLabel = clockLabel == null ? s.lastClockLabel : clockLabel;
        s.lastAction = "claim_mouhg_ok@" + authoritativeNowMs;
        return true;
    }

    /**
     * 接入 M5-2 本地仿真招募接口 {@link M52NaxianQianOps#drawNaxianSingle}：预扣额度对应纳贤令走 TICKET 分支，
     * 每张令 1 抽，概率与归属均为本地仿真数值，不冒充官方概率。
     */
    public int runFreeRecruit(int requestedCount, long authoritativeNowMs) {
        int availableTickets = Math.min(s.recruitState.items.getOrDefault("naxian_ticket", 0), s.recruitTicketsLeft);
        int n = Math.min(Math.max(0, requestedCount), Math.max(0, availableTickets));
        if (n <= 0) {
            s.lastAction = "recruit_rejected_no_ticket";
            return 0;
        }
        M52NaxianQianOps naxian = new M52NaxianQianOps(s.recruitState);
        for (int i = 0; i < n; i++) {
            String heroKey = FreeSssUnlockConfig.SIM_RECRUIT_KEYS.get(
                    s.recruitTotalDraws % FreeSssUnlockConfig.SIM_RECRUIT_KEYS.size());
            String result = naxian.drawNaxianSingle(heroKey, false);
            s.recruitTotalDraws++;
            if (result != null && result.startsWith("NEW_GENERAL")) {
                s.recruitNewGenerals++;
            } else if (result != null && result.startsWith("DUP_GENERAL")) {
                s.recruitDupShards++;
            } else {
                s.recruitNormalBoxes++;
            }
        }
        s.recruitTicketsLeft -= n;
        s.sharedItems.merge("recruit_ticket", -n, Integer::sum);
        s.lastRecruitAtMs = authoritativeNowMs;
        s.lastAction = "recruit_" + n + "@" + authoritativeNowMs;
        return n;
    }

    /** 完成本地活跃任务得 1 枚神典韦专属印记（每个任务 ID 限领一次，防刷）。 */
    public boolean completeActiveTask(String taskId) {
        if (!FreeSssUnlockConfig.ACTIVE_TASK_IDS.contains(taskId) || !s.completedTasks.add(taskId)) {
            s.lastAction = "task_rejected_" + taskId;
            return false;
        }
        s.shendianMarks += 1;
        s.lastAction = "task_ok_" + taskId;
        return true;
    }

    public boolean shenDianWindowOpen(long authoritativeNowMs) {
        return authoritativeNowMs >= cfg.windowStartMs() && authoritativeNowMs <= cfg.windowEndMs();
    }

    /** 神典韦免费兑换：窗口内 + 专属印记足额 + 未拥有才发放（6.3.0/6.3.7 活动结构本地仿真）。 */
    public boolean redeemShenDianWei(long authoritativeNowMs, String clockLabel) {
        if (s.shendianOwned) {
            s.lastRedeemResult = "ALREADY_OWNED";
            s.lastAction = "redeem_sdw_rejected_owned";
            return false;
        }
        if (!shenDianWindowOpen(authoritativeNowMs)) {
            s.lastRedeemResult = "WINDOW_CLOSED";
            s.lastAction = "redeem_sdw_rejected_window";
            return false;
        }
        if (s.shendianMarks < cfg.marksCostSim()) {
            s.lastRedeemResult = "MARKS_NOT_ENOUGH";
            s.lastAction = "redeem_sdw_rejected_marks";
            return false;
        }
        s.shendianMarks -= cfg.marksCostSim();
        s.shendianOwned = true;
        s.shendianRedeemedAtMs = authoritativeNowMs;
        s.lastRedeemResult = "OK";
        s.recruitState.ownedGenerals.add("cid:218");
        s.lastClockLabel = clockLabel == null ? s.lastClockLabel : clockLabel;
        s.lastAction = "redeem_sdw_ok@" + authoritativeNowMs;
        return true;
    }
}
