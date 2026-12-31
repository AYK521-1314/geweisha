package com.sgsreplica.core.m13;

import com.sgsreplica.core.m12.M12AcquisitionOps;
import com.sgsreplica.core.m8.VoucherEconomy;

import java.util.List;

/**
 * M13-1 PVE 活动场操作：复用 M7/M8/M10 状态机与权威时钟，击杀回血或摸 2 张、
 * 每日奖励次数 2 次、武将/将灵特权、关卡进度与战令经验、招募令/将符/转生丹/皮肤包兑换闭环。
 */
public final class M13PveOps {
    public static final int BP_EXP_PER_CLEAR = 20;
    public static final int KILL_HEAL = 1;
    public static final int KILL_DRAW = 2;

    public final M13PveState state;
    public final VoucherEconomy wallet;

    public M13PveOps(M13PveState state, VoucherEconomy wallet) {
        this.state = state;
        this.wallet = wallet;
    }

    public boolean enter(String mode, List<Integer> lineup, int generalPrivilege, int spiritPrivilege) {
        if (!M13PveState.MODE_TEAM.equals(mode) && !M13PveState.MODE_SOLO.equals(mode)) {
            return false;
        }
        if (lineup == null || lineup.isEmpty() || state.dailyRewardLeft <= 0) {
            return false;
        }
        for (int cid : lineup) {
            if (state.bannedGenerals.contains(cid)) {
                return false;
            }
        }
        state.activeMode = mode;
        state.activeLineup.clear();
        state.activeLineup.addAll(lineup);
        state.generalPrivilegeTier = Math.max(0, generalPrivilege);
        state.spiritPrivilegeTier = Math.max(0, spiritPrivilege);
        state.lastAction = "m13_pve_enter_" + mode;
        return true;
    }

    /** 击杀结算：武将/将灵特权决定回血 1 点或摸 2 张（本地仿真表现）。 */
    public String killEffect(String kind) {
        if ("heal".equals(kind)) {
            state.lastKillHeal += KILL_HEAL + state.spiritPrivilegeTier;
            state.lastAction = "m13_pve_kill_heal";
            return "HEAL";
        }
        if ("draw".equals(kind)) {
            state.lastKillDraw += KILL_DRAW + state.generalPrivilegeTier;
            state.lastAction = "m13_pve_kill_draw";
            return "DRAW";
        }
        return "NONE";
    }

    /** 通关结算：消耗 1 次每日奖励，推进关卡、加战令经验、产券与兑换道具。 */
    public String clearStage(String difficulty, long nowMs) {
        if (state.dailyRewardLeft <= 0 || state.activeLineup.isEmpty()) {
            return "NO_REWARD_LEFT";
        }
        state.dailyRewardLeft--;
        state.totalClears++;
        int nextStage = Math.min(M13PveState.STAGE_COUNT, state.stageIndex + 1);
        state.stageIndex = nextStage;
        state.clearedStages.add("stage_" + nextStage);
        state.bpExpGained += BP_EXP_PER_CLEAR;
        state.lastClearMs = nowMs;
        long voucher = wallet.settlePve(difficulty, true);
        String reward = switch (nextStage % 4) {
            case 0 -> "skin_pack";
            case 1 -> "recruit_ticket";
            case 2 -> "jiang_fu";
            default -> "rebirth_dan";
        };
        state.exchangedRewards.add(reward);
        state.lastAction = "m13_pve_clear_" + nextStage + "_v" + voucher + "_" + reward;
        return reward + "|voucher=" + voucher;
    }

    /** 兑换闭环：招募令/将符/转生丹/皮肤包经 M12-4 代金券 1:1 扣减，不凭空加券。 */
    public boolean exchange(String rewardKey, long voucherCost, M12AcquisitionOps acq) {
        return acq.pveExchange(rewardKey, voucherCost);
    }

    /** 复用 M10 权威时钟的北京日号跨日重置，仅补每日奖励次数与日限兑换。 */
    public boolean nextDay(long beijingDay) {
        if (state.lastResetDay == beijingDay) {
            return false;
        }
        state.lastResetDay = beijingDay;
        state.dayIndex++;
        state.dailyRewardLeft = M13PveState.DAILY_REWARD_LIMIT;
        state.exchangedRewards.clear();
        state.lastAction = "m13_pve_next_day_" + beijingDay;
        return true;
    }
}
