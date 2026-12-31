package com.sgsreplica.core.sgs.skill;

/** B1-3b 线上神武 13 将 35 个初始 SpellId + 2 个派生 SpellId（336/511）统一注册入口。 */
public final class ShenFourGeneralSkills {
    private ShenFourGeneralSkills() {
    }

    public static void register() {
        // 213 神姜维 / 214 神马超 / 215 神张飞 / 216 神张角
        GeneralSkillFactory.register(ShenFourSkillIds.TIAN_REN, id -> new ShenFourOneSkills.TianRenSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.JIU_FA, id -> new ShenFourOneSkills.JiuFaSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.PING_XIANG, id -> new ShenFourOneSkills.PingXiangSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.SHOU_LI, id -> new ShenFourOneSkills.ShouLiSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.HENG_WU, id -> new ShenFourOneSkills.HengWuSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.SHEN_CAI, id -> new ShenFourOneSkills.ShenCaiSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.XUN_SHI, id -> new ShenFourOneSkills.XunShiSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.YI_ZHAO, id -> new ShenFourOneSkills.YiZhaoSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.SAN_SHOU, id -> new ShenFourOneSkills.SanShouSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.SI_JUN, id -> new ShenFourOneSkills.SiJunSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.TIAN_JIE, id -> new ShenFourOneSkills.TianJieSkill());
        // 217 神邓艾 / 218 神典韦 / 219 神许褚
        GeneralSkillFactory.register(ShenFourSkillIds.TUO_YU, id -> new ShenFourTwoSkills.TuoYuSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.XIAN_JIN, id -> new ShenFourTwoSkills.XianJinSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.QI_JING, id -> new ShenFourTwoSkills.QiJingSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.JUAN_JIA, id -> new ShenFourTwoSkills.JuanJiaSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.QIE_XIE, id -> new ShenFourTwoSkills.QieXieSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.CUI_JUE, id -> new ShenFourTwoSkills.CuiJueSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.ZHENG_QING, id -> new ShenFourTwoSkills.ZhengQingSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.ZHUANG_PO, id -> new ShenFourTwoSkills.ZhuangPoSkill());
        // 220 神华佗 / 221 神黄忠 / 222 神庞统
        GeneralSkillFactory.register(ShenFourSkillIds.JING_YU, id -> new ShenFourThreeSkills.JingYuSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.LV_XIN, id -> new ShenFourThreeSkills.LvXinSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.HUAN_DAO, id -> new ShenFourThreeSkills.HuanDaoSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.LIE_QIONG, id -> new ShenFourThreeSkills.LieQiongSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.ZHAN_JUE, id -> new ShenFourThreeSkills.ZhanJueSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.LUAN_SUO, id -> new ShenFourThreeSkills.LuanSuoSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.FENG_LIAO, id -> new ShenFourThreeSkills.FengLiaoSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.KUN_YU, id -> new ShenFourThreeSkills.KunYuSkill());
        // 223 神钟会 / 224 神孙权 / 226 神曹丕
        GeneralSkillFactory.register(ShenFourSkillIds.LIN_JIE, id -> new ShenFourFourSkills.LinJieSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.DU_ZHANG, id -> new ShenFourFourSkills.DuZhangSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.JIANG_HUO, id -> new ShenFourFourSkills.JiangHuoSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.CANG_MING, id -> new ShenFourFourSkills.CangMingSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.CHOU_XI, id -> new ShenFourFourSkills.ChouXiSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.JI_CHAO, id -> new ShenFourFourSkills.JiChaoSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.YIN_ZHI, id -> new ShenFourFourSkills.YinZhiSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.KE_MING, id -> new ShenFourFourSkills.KeMingSkill());
        // 派生技能（335 奇径获 336 摧心、510 降祸获 511 立世）
        GeneralSkillFactory.register(ShenFourSkillIds.CUI_XIN_DERIVED, id -> new ShenFourTwoSkills.CuiXinSkill());
        GeneralSkillFactory.register(ShenFourSkillIds.LI_SHI_DERIVED, id -> new ShenFourFourSkills.LiShiSkill());
    }
}
