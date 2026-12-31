package com.sgsreplica.core.m3;

import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.skill.SkillState;

/** 限定技「整局限一次」通用闸门：基于 globalMarks（入 stateTrace）或 SkillState.usedLimited，二次发动直接拒绝。 */
public final class LimitedOnceGate {
    private LimitedOnceGate() {
    }

    public static boolean canUse(GameState st, String markKey) {
        return st != null && st.getGlobalMark(markKey) == 0;
    }

    public static boolean tryConsume(GameState st, String markKey) {
        if (!canUse(st, markKey)) {
            return false;
        }
        st.setGlobalMark(markKey, 1);
        return true;
    }

    public static boolean canUse(SkillState state) {
        return state != null && !state.isLimitedUsed();
    }

    public static boolean tryConsume(SkillState state) {
        if (!canUse(state)) {
            return false;
        }
        state.setLimitedUsed(true);
        return true;
    }
}
