package com.sgsreplica.core.sgs.skill;

/** B2-0 谋黄盖 SpellId 常量与注册入口（烈计 2758、趋舟 2759，客户端 spell.lua:17877-17895）。 */
public final class B20SkillIds {
    public static final int LIE_JI = 2758;
    public static final int QU_ZHOU = 2759;
    /** 趋舟 ACTIVE_SKILL 统一入口 action/purpose 键。 */
    public static final String QU_ZHOU_ACTION = "b20_quzhou";

    private B20SkillIds() {
    }

    public static void register() {
        GeneralSkillFactory.register(LIE_JI, id -> new B20MouHuangGaiSkills.LieJiSkill());
        GeneralSkillFactory.register(QU_ZHOU, id -> new B20MouHuangGaiSkills.QuZhouSkill());
    }
}
