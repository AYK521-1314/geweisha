package com.sgsreplica.core.sgs.skill;

/** B1-3a 经典神将 12 将 30 个初始 SpellId + 极略 4 个派生模拟 ID 的统一注册入口。 */
public final class ShenGeneralSkills {
    private ShenGeneralSkills() {
    }

    /** 注册全部经典神将技能；由 GeneralSkillRegistrar.registerAll() 末尾调用。 */
    public static void register() {
        // 201 神关羽 / 202 神吕蒙 / 203 神周瑜 / 204 神诸葛亮
        GeneralSkillFactory.register(ShenSkillIds.WU_SHEN, id -> new ShenOneGeneralSkills.WuShenSkill());
        GeneralSkillFactory.register(ShenSkillIds.WU_HUN, id -> new ShenOneGeneralSkills.WuHunSkill());
        GeneralSkillFactory.register(ShenSkillIds.SHE_LIE, id -> new ShenOneGeneralSkills.SheLieSkill());
        GeneralSkillFactory.register(ShenSkillIds.GONG_XIN, id -> new ShenOneGeneralSkills.GongXinSkill());
        GeneralSkillFactory.register(ShenSkillIds.QIN_YIN, id -> new ShenOneGeneralSkills.QinYinSkill());
        GeneralSkillFactory.register(ShenSkillIds.YE_YAN, id -> new ShenOneGeneralSkills.YeYanSkill());
        GeneralSkillFactory.register(ShenSkillIds.QI_XING, id -> new ShenOneGeneralSkills.QiXingSkill());
        GeneralSkillFactory.register(ShenSkillIds.KUANG_FENG, id -> new ShenOneGeneralSkills.KuangFengSkill());
        GeneralSkillFactory.register(ShenSkillIds.DA_WU, id -> new ShenOneGeneralSkills.DaWuSkill());

        // 205 神曹操 / 206 神吕布 / 207 神赵云 / 208 神司马懿
        GeneralSkillFactory.register(ShenSkillIds.GUI_XIN, id -> new ShenTwoGeneralSkills.GuiXinSkill());
        GeneralSkillFactory.register(ShenSkillIds.FEI_YING, id -> new ShenTwoGeneralSkills.FeiYingSkill());
        GeneralSkillFactory.register(ShenSkillIds.KUANG_BAO, id -> new ShenTwoGeneralSkills.KuangBaoSkill());
        GeneralSkillFactory.register(ShenSkillIds.WU_MOU, id -> new ShenTwoGeneralSkills.WuMouSkill());
        GeneralSkillFactory.register(ShenSkillIds.WU_QIAN, id -> new ShenTwoGeneralSkills.WuQianSkill());
        GeneralSkillFactory.register(ShenSkillIds.SHEN_FEN, id -> new ShenTwoGeneralSkills.ShenFenSkill());
        GeneralSkillFactory.register(ShenSkillIds.JUE_JING, id -> new ShenTwoGeneralSkills.JueJingSkill());
        GeneralSkillFactory.register(ShenSkillIds.LONG_HUN, id -> new ShenTwoGeneralSkills.LongHunSkill());
        GeneralSkillFactory.register(ShenSkillIds.REN_JIE, id -> new ShenTwoGeneralSkills.RenJieSkill());
        GeneralSkillFactory.register(ShenSkillIds.BAI_YIN, id -> new ShenTwoGeneralSkills.BaiYinSkill());
        GeneralSkillFactory.register(ShenSkillIds.LIAN_PO, id -> new ShenTwoGeneralSkills.LianPoSkill());

        // 209 神刘备 / 210 神陆逊 / 211 神张辽 / 212 神甘宁（7/2 与 9/10 官方调整后口径）
        GeneralSkillFactory.register(ShenSkillIds.LONG_NU, id -> new ShenThreeGeneralSkills.LongNuSkill());
        GeneralSkillFactory.register(ShenSkillIds.JIE_YING, id -> new ShenThreeGeneralSkills.JieYingSkill());
        GeneralSkillFactory.register(ShenSkillIds.JUN_LVE, id -> new ShenThreeGeneralSkills.JunLveSkill());
        GeneralSkillFactory.register(ShenSkillIds.CUI_KE, id -> new ShenThreeGeneralSkills.CuiKeSkill());
        GeneralSkillFactory.register(ShenSkillIds.ZHAN_HUO, id -> new ShenThreeGeneralSkills.ZhanHuoSkill());
        GeneralSkillFactory.register(ShenSkillIds.DUO_RUI, id -> new ShenThreeGeneralSkills.DuoRuiSkill());
        GeneralSkillFactory.register(ShenSkillIds.ZHI_TI, id -> new ShenThreeGeneralSkills.ZhiTiSkill());
        GeneralSkillFactory.register(ShenSkillIds.CU_XI, id -> new ShenThreeGeneralSkills.CuXiSkill());
        GeneralSkillFactory.register(ShenSkillIds.PO_XI, id -> new ShenThreeGeneralSkills.PoXiSkill());
        GeneralSkillFactory.register(ShenSkillIds.JIE_YING_NEW,
                id -> new ShenThreeGeneralSkills.JieYingNewSkill());

        // 极略派生模拟技能（321 鬼才/集智/制衡；放逐 106、完杀 117 复用既有注册）
        GeneralSkillFactory.register(ShenSkillSupport.JI_LUE, id -> new ShenDerivedSkills.JiLueSkill());
        GeneralSkillFactory.register(ShenSkillSupport.SIM_GUI_CAI,
                id -> new ShenDerivedSkills.JieGuiCaiSkill());
        GeneralSkillFactory.register(ShenSkillSupport.SIM_JI_ZHI,
                id -> new ShenDerivedSkills.JieJiZhiSkill());
        GeneralSkillFactory.register(ShenSkillSupport.ZHI_HENG_ACTION,
                id -> new ShenDerivedSkills.JieZhiHengSkill());
    }
}
