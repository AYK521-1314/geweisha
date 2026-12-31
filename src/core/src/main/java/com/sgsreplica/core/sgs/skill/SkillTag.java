package com.sgsreplica.core.sgs.skill;

/**
 * 技能类型标签：可叠加集合（如主公技可同时带 LORD_ONLY 与 LOCKED/TRIGGERED），避免互斥枚举无法组合。
 */
public enum SkillTag {
    /** 锁定技（满足条件强制触发）。 */
    LOCKED,
    /** 触发技（满足时机后询问或按规则触发）。 */
    TRIGGERED,
    /** 主动技（出牌阶段主动发动，走 ACTIVE_SKILL 入口）。 */
    ACTIVE,
    /** 主公技（需身份为主公，势力限制由具体技能判定）。 */
    LORD_ONLY,
    /** 限定技（整局限一次，配合 SkillState.usedLimited 使用）。 */
    LIMITED,
    /** 觉醒技（达成条件觉醒，配合 SkillState.awakened 使用）。 */
    AWAKENING
}
