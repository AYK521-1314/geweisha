package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.GameState;

/**
 * 转换技通用阴阳状态机：状态存 GameState.globalMarks（TreeMap 自动进 trace），
 * 阳=1、阴=2，初始阳；按技能独立，每回合限次计数随该角色回合开始清零。
 */
public final class ConversionStateMachine {
    public static final int YANG = 1;
    public static final int YIN = 2;

    private ConversionStateMachine() {
    }

    public static String key(int seatId, int skillId) {
        return "cv:" + seatId + ":" + skillId;
    }

    public static String turnLimitKey(int seatId, int skillId) {
        return "cvt:" + seatId + ":" + skillId;
    }

    public static int getMode(GameState state, int seatId, int skillId) {
        int v = state == null ? 0 : state.getGlobalMark(key(seatId, skillId));
        return v == YIN ? YIN : YANG;
    }

    public static boolean isYang(GameState state, int seatId, int skillId) {
        return getMode(state, seatId, skillId) == YANG;
    }

    public static boolean isYin(GameState state, int seatId, int skillId) {
        return getMode(state, seatId, skillId) == YIN;
    }

    /** 翻转阴阳：阳->阴、阴->阳。 */
    public static int flip(GameState state, int seatId, int skillId) {
        if (state == null) {
            return YANG;
        }
        int next = getMode(state, seatId, skillId) == YANG ? YIN : YANG;
        state.setGlobalMark(key(seatId, skillId), next);
        return next;
    }

    public static void setMode(GameState state, int seatId, int skillId, int mode) {
        if (state != null) {
            state.setGlobalMark(key(seatId, skillId), mode == YIN ? YIN : YANG);
        }
    }

    /** 检查并消耗本角色回合内的转换技发动次数；maxPerTurn<=0 表示不限次。 */
    public static boolean tryConsumeTurnLimit(GameState state, int seatId, int skillId, int maxPerTurn) {
        if (state == null) {
            return false;
        }
        if (maxPerTurn <= 0) {
            return true;
        }
        String k = turnLimitKey(seatId, skillId);
        if (state.getGlobalMark(k) >= maxPerTurn) {
            return false;
        }
        state.addGlobalMark(k, 1);
        return true;
    }

    /** 仅移除指定座位与技能的阴阳/限次标记（removeGeneralSkill 同步调用）。 */
    public static void clearForSkill(GameState state, int seatId, int skillId) {
        if (state == null) {
            return;
        }
        state.removeGlobalMark(key(seatId, skillId));
        state.removeGlobalMark(turnLimitKey(seatId, skillId));
    }

    /** 该角色自己回合开始时清零其所有转换技回合限次标记。 */
    public static void clearTurnLimitsForSeat(GameState state, int seatId) {
        clearPrefixForSeat(state, "cvt:" + seatId + ":");
    }

    static void clearPrefixForSeat(GameState state, String prefix) {
        if (state == null) {
            return;
        }
        for (String k : new java.util.ArrayList<>(state.getGlobalMarks().keySet())) {
            if (k.startsWith(prefix)) {
                state.removeGlobalMark(k);
            }
        }
    }
}
