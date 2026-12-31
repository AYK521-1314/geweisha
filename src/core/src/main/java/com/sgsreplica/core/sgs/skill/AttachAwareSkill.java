package com.sgsreplica.core.sgs.skill;

/**
 * 可选生命周期接口：武将技能绑定挂接后被 SkillEngine 回调一次（自动注册虚拟防具、技能失效规则或花色修正规则），
 * 无需在 GameEngine 中按 skillId 硬编码分发。
 */
public interface AttachAwareSkill {
    void onAttach(SkillEngine engine, int ownerSeatId);
}
