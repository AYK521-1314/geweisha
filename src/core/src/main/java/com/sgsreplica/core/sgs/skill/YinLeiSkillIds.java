package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Player;

import java.util.Set;

/** 阴/雷包 35 个新增技能 ID（33 个武将技能 + 怀柔 165 + 清侧 169；复用集智 39 不在内）。 */
public final class YinLeiSkillIds {
    public static final Set<Integer> ALL = Set.of(
            141, 142, 143, 144, 145, 146, 147, 148, 149,
            273, 274, 150, 151, 152, 153, 154, 155, 156,
            2702, 158, 159, 160, 161, 162, 163, 164, 165,
            166, 167, 168, 169, 202, 203, 170, 171);

    private YinLeiSkillIds() {
    }

    public static boolean contains(int skillId) {
        return ALL.contains(skillId);
    }

    public static boolean hasAny(Player player) {
        if (player == null) {
            return false;
        }
        for (Integer sid : player.getActiveGeneralSkillIds()) {
            if (sid != null && ALL.contains(sid)) {
                return true;
            }
        }
        return false;
    }
}
