package com.sgsreplica.core.sgs.model;

/**
 * 静态规则类（DistanceRules）调用的可选技能钩子桥接：由 SkillEngine 注入到 GameState。
 */
public interface GameRuleHooks {
    /** 对基础座位距离做技能修正（DISTANCE_CALC）；无技能时返回原值。 */
    int adjustSeatDistance(Player self, Player target, int baseDis);

    /** 对基础攻击范围做技能修正（ATTACK_RANGE_CALC）；无技能时返回原值。 */
    int adjustAttackRange(Player self, int baseRange);
}
