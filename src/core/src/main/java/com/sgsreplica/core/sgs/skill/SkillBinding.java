package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.EquipSlot;

/**
 * 技能与持有者的绑定记录：装备技能随装备槽挂载/摘除，武将技能按座位挂载。
 */
public final class SkillBinding {
    private final Skill skill;
    private final int ownerSeatId;
    private final SkillOrigin origin;
    private final EquipSlot slot;
    private final int equipCardUid;
    private final SkillState state;

    public SkillBinding(Skill skill, int ownerSeatId, SkillOrigin origin,
                        EquipSlot slot, int equipCardUid, SkillState state) {
        this.skill = skill;
        this.ownerSeatId = ownerSeatId;
        this.origin = origin == null ? SkillOrigin.GENERAL : origin;
        this.slot = slot;
        this.equipCardUid = equipCardUid;
        this.state = state == null ? new SkillState() : state;
    }

    public Skill getSkill() {
        return skill;
    }

    public int getOwnerSeatId() {
        return ownerSeatId;
    }

    public SkillOrigin getOrigin() {
        return origin;
    }

    public EquipSlot getSlot() {
        return slot;
    }

    public int getEquipCardUid() {
        return equipCardUid;
    }

    public SkillState getState() {
        return state;
    }
}
