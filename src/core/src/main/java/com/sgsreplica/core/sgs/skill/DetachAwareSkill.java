package com.sgsreplica.core.sgs.skill;

/**
 * 可选生命周期接口：动态移除武将技能时回调，清理 onAttach 阶段注册的常驻规则（花色、失效谓词等）。
 */
public interface DetachAwareSkill {
    void onDetach(SkillEngine engine, int ownerSeatId);
}
