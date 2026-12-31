package com.sgsreplica.core.sgs.skill;

/**
 * 濒死求桃许可规则接口（如完杀）：由当前仍挂载且未被技能失效规则拦截的 GENERAL 绑定实现。
 */
public interface PeachGuardSkill {
    /** ctx 经 forBinding 绑定本技能归属，actor 为求桃响应者，target 为濒死角色。 */
    boolean allowPeach(SkillContext ctx);
}
