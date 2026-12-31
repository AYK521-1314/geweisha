package com.sgsreplica.core.sgs.skill;

/**
 * 技能来源大类：同时机生效排序的第二层优先级（主公/身份类 0 -> 装备类 1 -> 武将技能类 2）。
 */
public enum SkillOrigin {
    /** 主公技/身份类技能。 */
    LORD_IDENTITY(0),
    /** 装备区装备带来的技能。 */
    EQUIPMENT(1),
    /** 武将自身技能或外部注入的测试/虚拟技能。 */
    GENERAL(2);

    private final int priorityClass;

    SkillOrigin(int priorityClass) {
        this.priorityClass = priorityClass;
    }

    public int getPriorityClass() {
        return priorityClass;
    }
}
