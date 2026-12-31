package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.List;

/**
 * 阴/雷包通用限制与状态标记查询：纯读 GameState.globalMarks（TreeMap 进 trace），
 * 无相关标记时全部返回默认值，不广播任何事件，保证旧池 traceHash 逐字节不变。
 */
public final class YinLeiSupport {
    public static final String KIND_BASIC = "BASIC";
    public static final String KIND_TRICK = "TRICK";
    public static final String KIND_EQUIP = "EQUIP";

    private YinLeiSupport() {
    }

    private static final List<String> TURN_PREFIXES = List.of(
            "ub:", "ubp:", "hu:", "fr:", "su:", "es:", "eh:", "du:", "ui:", "wl:", "tm:", "as:", "fy:", "ys_override:");

    public static void markUseBan(GameState state, int srcSeat, int dstSeat) {
        if (state != null && srcSeat != dstSeat) {
            state.setGlobalMark("ub:" + srcSeat + ":" + dstSeat, 1);
        }
    }

    public static boolean isUseBanned(GameState state, Player src, Player dst) {
        if (state == null || src == null || dst == null || src.getSeatId() == dst.getSeatId()) {
            return false;
        }
        return state.getGlobalMark("ub:" + src.getSeatId() + ":" + dst.getSeatId()) > 0;
    }

    public static void markPhaseUseBanOthers(GameState state, int srcSeat) {
        if (state != null) {
            state.setGlobalMark("ubp:" + srcSeat, 1);
        }
    }

    public static boolean isPhaseUseBanOthers(GameState state, Player src) {
        return state != null && src != null
                && state.getGlobalMark("ubp:" + src.getSeatId()) > 0;
    }

    public static void markHandUseBan(GameState state, int seatId) {
        if (state != null) {
            state.setGlobalMark("hu:" + seatId, 1);
        }
    }

    public static boolean isHandUseBanned(GameState state, int seatId) {
        return state != null && state.getGlobalMark("hu:" + seatId) > 0;
    }

    public static void markResponseForbidden(GameState state, Card card) {
        if (state != null && card != null) {
            state.setGlobalMark("fr:" + card.getUid(), 1);
        }
    }

    public static boolean isResponseForbidden(GameState state, Card card) {
        return state != null && card != null && state.getGlobalMark("fr:" + card.getUid()) > 0;
    }

    public static void clearResponseForbidden(GameState state, Card card) {
        if (state != null && card != null) {
            state.removeGlobalMark("fr:" + card.getUid());
        }
    }

    public static void markSuitUnlimited(GameState state, int seatId, Suit suit) {
        if (state != null && suit != null && suit != Suit.UNKNOWN) {
            state.setGlobalMark("su:" + seatId + ":" + suit.ordinal(), 1);
        }
    }

    public static boolean isSuitUnlimited(GameState state, Player actor, Card card) {
        if (state == null || actor == null || card == null) {
            return false;
        }
        Suit suit = card.getEffectiveSuit();
        return suit != null && suit != Suit.UNKNOWN
                && state.getGlobalMark("su:" + actor.getSeatId() + ":" + suit.ordinal()) > 0;
    }

    public static void addExtraShaLimit(GameState state, int seatId, int delta) {
        if (state != null && delta != 0) {
            state.addGlobalMark("es:" + seatId, delta);
        }
    }

    public static int getExtraShaLimit(GameState state, Player actor) {
        return state == null || actor == null ? 0 : state.getGlobalMark("es:" + actor.getSeatId());
    }

    public static void addExtraHandLimit(GameState state, int seatId, int delta) {
        if (state != null && delta != 0) {
            state.addGlobalMark("eh:" + seatId, delta);
        }
    }

    public static int getExtraHandLimit(GameState state, Player actor) {
        return state == null || actor == null ? 0 : state.getGlobalMark("eh:" + actor.getSeatId());
    }

    public static void markDistanceUnlimited(GameState state, int seatId) {
        if (state != null) {
            state.setGlobalMark("du:" + seatId, 1);
        }
    }

    public static boolean isDistanceUnlimited(GameState state, Player actor) {
        return state != null && actor != null && state.getGlobalMark("du:" + actor.getSeatId()) > 0;
    }

    public static void markUseCountUnlimited(GameState state, int seatId) {
        if (state != null) {
            state.setGlobalMark("ui:" + seatId, 1);
        }
    }

    public static boolean isUseCountUnlimited(GameState state, Player actor) {
        return state != null && actor != null && state.getGlobalMark("ui:" + actor.getSeatId()) > 0;
    }

    public static void markTargetUnlimited(GameState state, int srcSeat, int dstSeat) {
        if (state != null && srcSeat != dstSeat) {
            state.setGlobalMark("wl:" + srcSeat + ":" + dstSeat, 1);
        }
    }

    public static boolean isTargetUnlimited(GameState state, Player src, Player dst) {
        return state != null && src != null && dst != null
                && state.getGlobalMark("wl:" + src.getSeatId() + ":" + dst.getSeatId()) > 0;
    }

    public static String cardKind(Card card) {
        if (card == null) {
            return "";
        }
        if (card.isTrick()) {
            return KIND_TRICK;
        }
        if (card.equipSlotOrNull() != null) {
            return KIND_EQUIP;
        }
        return KIND_BASIC;
    }

    /** 阴雷技能通用本回合计数器（进 trace，回合末自动清零）。 */
    public static int getTurnMark(GameState state, String key) {
        return state == null ? 0 : state.getGlobalMark("tm:" + key);
    }

    public static int addTurnMark(GameState state, String key, int delta) {
        return state == null ? 0 : state.addGlobalMark("tm:" + key, delta);
    }

    /** 出牌阶段限一次主动技门控：成功时返回 true 并置位。 */
    public static boolean tryActiveOnce(GameState state, int seatId, int skillId) {
        if (state == null) {
            return false;
        }
        String k = "as:" + seatId + ":" + skillId;
        if (state.getGlobalMark(k) > 0) {
            return false;
        }
        state.setGlobalMark(k, 1);
        return true;
    }

    /** 出牌阶段结束时清理阶段级禁目标（往烈）。 */
    public static void clearPhaseRestrictions(GameState state) {
        if (state == null) {
            return;
        }
        for (String k : new ArrayList<>(state.getGlobalMarks().keySet())) {
            if (k.startsWith("ubp:")) {
                state.removeGlobalMark(k);
            }
        }
    }

    /** 回合结束后统一清理所有本回合时效限制（保留 cv:/lim:/awk: 等持久状态）。 */
    public static void clearTurnRestrictions(GameState state) {
        if (state == null) {
            return;
        }
        for (String k : new ArrayList<>(state.getGlobalMarks().keySet())) {
            for (String p : TURN_PREFIXES) {
                if (k.startsWith(p)) {
                    state.removeGlobalMark(k);
                    break;
                }
            }
        }
    }

    public static boolean hasAnyRestriction(GameState state) {
        if (state == null || state.getGlobalMarks().isEmpty()) {
            return false;
        }
        for (String k : state.getGlobalMarks().keySet()) {
            for (String p : TURN_PREFIXES) {
                if (k.startsWith(p)) {
                    return true;
                }
            }
        }
        return false;
    }
}
