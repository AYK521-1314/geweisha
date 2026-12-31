package com.sgsreplica.core.m5;

import java.util.List;
import java.util.Map;

/**
 * M5-1 离线运营规则引擎（不接支付、不连服务端、不改 core 规则语义）：
 * 签到/每日重置/累计登录奖励防重/公告已读/固定种子 SplitMix64 抽奖。
 * 奖励表为本地离线仿真数值（非官方公告数值，不冒充线上配置）。
 */
public final class LobbyOpsEngine {
    /** 累计登录奖励档位（本地仿真数值）。 */
    public static final List<Integer> MILESTONES = List.of(3, 7, 14);
    private final LobbySimState state;

    public LobbyOpsEngine(LobbySimState state) {
        this.state = state;
    }

    public LobbySimState state() { return state; }

    public boolean openActivity() { state.activityOpen = true; return true; }
    public boolean closeActivity() { state.activityOpen = false; return false; }

    public boolean isActivityOpen() { return state.activityOpen; }

    public boolean signedToday() { return state.lastSignDay == state.dayIndex; }

    /**
     * 当日签到：同日重复签到拒绝（不重复加奖励、不加天数）；成功后累计登录天数 +1 并发放当日假奖励。
     */
    public boolean signIn() {
        if (signedToday()) return false;
        state.lastSignDay = state.dayIndex;
        state.totalLoginDays++;
        int cycleIdx = ((state.totalLoginDays - 1) % 7) + 1;
        state.yuanbao += 50L + 10L * cycleIdx;
        state.bindYuan += 30L;
        state.activityTicket += 2L;
        state.items.merge("signin_pack_" + cycleIdx, 1, Integer::sum);
        return true;
    }

    /** 每日重置（推进到指定逻辑日）：跨日后新日未签到，累计登录天数保留；同日调用幂等不变。 */
    public boolean advanceDay(int newDayIndex) {
        if (newDayIndex <= state.dayIndex) return false;
        state.dayIndex = newDayIndex;
        return true;
    }

    public boolean nextDay() { return advanceDay(state.dayIndex + 1); }

    /** 累计登录奖励领取：需累计天数达标且未领过该档位；重复领取拒绝且货币不变。 */
    public boolean claimMilestone(int milestoneDay) {
        if (!MILESTONES.contains(milestoneDay)) return false;
        if (state.totalLoginDays < milestoneDay) return false;
        if (!state.claimedMilestones.add(milestoneDay)) return false;
        switch (milestoneDay) {
            case 3 -> { state.yuanbao += 100L; state.activityTicket += 5L; }
            case 7 -> {
                state.yuanbao += 200L; state.bindYuan += 100L;
                state.activityTicket += 10L; state.items.merge("login_box_7d", 1, Integer::sum);
            }
            case 14 -> {
                state.yuanbao += 400L; state.bindYuan += 200L;
                state.activityTicket += 20L; state.items.merge("login_box_14d", 1, Integer::sum);
            }
            default -> { }
        }
        return true;
    }

    /** 公告标记已读：首次标记返回 true，重复返回 false（幂等）。 */
    public boolean markNoticeRead(String noticeId) {
        if (noticeId == null || noticeId.isBlank()) return false;
        return state.readNotices.add(noticeId);
    }

    public boolean isNoticeRead(String noticeId) { return state.readNotices.contains(noticeId); }

    public int unreadCount(List<String> allNoticeIds) {
        if (allNoticeIds == null) return 0;
        int n = 0;
        for (String id : allNoticeIds) if (id != null && !state.readNotices.contains(id)) n++;
        return n;
    }

    /** 固定种子 PRNG（SplitMix64）：抽取离线假活动券 1–3 张，结果确定且状态可恢复。 */
    public long drawCouponActivity() {
        long next = nextSplitMix();
        int n = (int) Math.floorMod(next, 3L) + 1;
        state.activityTicket += n;
        state.items.merge("coupon_ticket_draw", n, Integer::sum);
        return n;
    }

    public long nextSplitMix() {
        long z = (state.rngState += 0x9e3779b97f4a7c15L);
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    /** 领取记录快照（供 UI 展示）。 */
    public Map<String, Object> summary() {
        return Map.of("day", state.dayIndex, "signedToday", signedToday(), "totalLoginDays", state.totalLoginDays,
                "yuanbao", state.yuanbao, "bindYuan", state.bindYuan, "activityTicket", state.activityTicket);
    }
}
