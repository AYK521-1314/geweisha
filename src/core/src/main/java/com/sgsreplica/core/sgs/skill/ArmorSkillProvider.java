package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Player;

/**
 * 虚拟防具技能提供接口（为 M3-2B 八阵“无防具视为八卦”等预留）：
 * 返回的技能以 EQUIPMENT/ARMOR 槽参与排序，青釭剑无视防具窗口同样将其屏蔽。
 */
@FunctionalInterface
public interface ArmorSkillProvider {
    /** 为指定角色提供虚拟防具技能；不提供时返回 null。 */
    Skill provideArmorSkill(Player player);
}
