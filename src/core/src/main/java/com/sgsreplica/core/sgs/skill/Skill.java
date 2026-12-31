package com.sgsreplica.core.sgs.skill;

import java.util.Set;

/**
 * 通用技能抽象：装备技能与武将技能共用同一接口与同一 SkillEngine 调度器。
 */
public interface Skill {
    /** 技能实例标识（用于兜底排序与注销）。 */
    String id();

    /** 技能中文名（事件与报告展示）。 */
    String name();

    /** datapack SpellId 或武将技能 SkillId。 */
    int skillId();

    /** 技能类型标签集合（可组合）。 */
    Set<SkillTag> tags();

    /** 本技能监听并参与调度的时机集合。 */
    Set<TriggerTiming> timings();

    /** 同一时机内的框架微阶段（数值越小越先执行；防伤默认 10、数值修改默认 20、上限夹紧默认 40）。 */
    default int microPhase() {
        return 20;
    }

    /** 判断当前上下文下本技能是否触发（必须无副作用或仅做可重复判断）。 */
    boolean canTrigger(SkillContext ctx);

    /** 执行技能效果；装备离场类技能可在 canTrigger/onTrigger 中通过 SkillContext 访问引擎。 */
    void onTrigger(SkillContext ctx);
}
