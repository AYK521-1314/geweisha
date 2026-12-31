package com.sgsreplica.core.sgs.skill;

/** B2 第 1 包（高山仰止：王朗 508、刘徽 565）SpellId 常量与注册。 */
public final class B2SkillIds {
    public static final int GU_SHE = 280;
    public static final int JI_CI = 281;
    public static final int GE_YUAN = 1986;
    public static final int JIE_SHU = 1987;
    public static final int GU_SUAN = 1988;

    public static final String GU_SHE_ACTION = "gs_gushe";

    private B2SkillIds() {
    }

    public static void register() {
        GeneralSkillFactory.register(GU_SHE, id -> new B2WangLangSkills.GuSheSkill());
        GeneralSkillFactory.register(JI_CI, id -> new B2WangLangSkills.JiCiSkill());
        GeneralSkillFactory.register(GE_YUAN, id -> new B2LiuHuiSkills.GeYuanSkill());
        GeneralSkillFactory.register(JIE_SHU, id -> new B2LiuHuiSkills.JieShuSkill());
        GeneralSkillFactory.register(GU_SUAN, id -> new B2LiuHuiSkills.GuSuanSkill());
    }
}
