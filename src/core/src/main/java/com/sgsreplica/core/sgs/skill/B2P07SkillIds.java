package com.sgsreplica.core.sgs.skill;

import java.util.List;

/**
 * B2 第 7 包（天赋/天梁/天机/天同 33 将）SpellId 注册表。
 * 批内 67 个初始 SpellId 中 64 个为本包新注册工厂，3 个同 ID 精确复用（51 天妒、70 马术、795 辟撰）；
 * 另注册觉醒/限定派生新工厂 239 威重与 810 展骥（合计新工厂 66 个，均与 P01–P06 零重叠）。
 */
public final class B2P07SkillIds {
    /** 本包初始技能新注册的 64 个 SpellId（与 P01–P06 零重叠）。 */
    public static final List<Integer> NEW_FACTORIES = List.of(
            225, 226, 227, 232, 233, 250, 251, 255, 257, 259, 260, 261, 264, 265, 269,
            270, 271, 272, 282, 288, 289, 358, 359, 376, 377, 378, 379, 462, 463,
            501, 502, 503, 604, 605, 725, 762, 763, 766, 778, 779, 782, 783, 790,
            791, 792, 793, 794, 796, 797, 799, 800, 801, 802, 803, 804, 805, 806,
            807, 808, 809, 811, 2536, 2704, 2706);

    /** 本包派生技能新注册的 2 个 SpellId（239 举义派生威重、810 送丧派生展骥）。 */
    public static final List<Integer> DERIVED_NEW_FACTORIES = List.of(239, 810);

    /** 精确复用已有工厂的 3 个同 ID 技能。 */
    public static final List<Integer> REUSED_IDENTICAL = List.of(51, 70, 795);

    private B2P07SkillIds() {
    }

    public static void register() {
        GeneralSkillFactory.register(226, id -> new B2P07SkillsA.ShenXianSkill());
        GeneralSkillFactory.register(227, id -> new B2P07SkillsA.QiangWuSkill());
        GeneralSkillFactory.register(778, id -> new B2P07SkillsA.FuMianSkill());
        GeneralSkillFactory.register(779, id -> new B2P07SkillsA.DaiYanSkill());
        GeneralSkillFactory.register(766, id -> new B2P07SkillsA.KuangBiSkill());
        GeneralSkillFactory.register(288, id -> new B2P07SkillsA.HongDeSkill());
        GeneralSkillFactory.register(289, id -> new B2P07SkillsA.DingPanSkill());
        GeneralSkillFactory.register(225, id -> new B2P07SkillsA.KangKaiSkill());
        GeneralSkillFactory.register(232, id -> new B2P07SkillsA.GongAoSkill());
        GeneralSkillFactory.register(233, id -> new B2P07SkillsA.JuYiSkill());
        GeneralSkillFactory.register(604, id -> new B2P07SkillsA.TianMingSkill());
        GeneralSkillFactory.register(605, id -> new B2P07SkillsA.MiZhaoSkill());
        GeneralSkillFactory.register(782, id -> new B2P07SkillsA.ShouXiSkill());
        GeneralSkillFactory.register(783, id -> new B2P07SkillsA.HuiMinSkill());
        GeneralSkillFactory.register(358, id -> new B2P07SkillsA.BingZhengSkill());
        GeneralSkillFactory.register(359, id -> new B2P07SkillsA.SheYanSkill());
        GeneralSkillFactory.register(501, id -> new B2P07SkillsA.HuanShiSkill());
        GeneralSkillFactory.register(502, id -> new B2P07SkillsA.HongYuanSkill());
        GeneralSkillFactory.register(503, id -> new B2P07SkillsA.MingZheSkill());

        GeneralSkillFactory.register(797, id -> new B2P07SkillsB.GuanChaoSkill());
        GeneralSkillFactory.register(2706, id -> new B2P07SkillsB.XunXianSkill());
        GeneralSkillFactory.register(725, id -> new B2P07SkillsB.XunXunSkill());
        GeneralSkillFactory.register(2704, id -> new B2P07SkillsB.WangXiSkill());
        GeneralSkillFactory.register(269, id -> new B2P07SkillsB.JunBingSkill());
        GeneralSkillFactory.register(270, id -> new B2P07SkillsB.QuJiSkill());
        GeneralSkillFactory.register(799, id -> new B2P07SkillsB.AnDongSkill());
        GeneralSkillFactory.register(800, id -> new B2P07SkillsB.YingShiSkill());
        GeneralSkillFactory.register(801, id -> new B2P07SkillsB.TuSheSkill());
        GeneralSkillFactory.register(802, id -> new B2P07SkillsB.LiMuSkill());
        GeneralSkillFactory.register(259, id -> new B2P07SkillsB.YiSheSkill());
        GeneralSkillFactory.register(260, id -> new B2P07SkillsB.BuShi7Skill());
        GeneralSkillFactory.register(261, id -> new B2P07SkillsB.MiDaoSkill());
        GeneralSkillFactory.register(378, id -> new B2P07SkillsB.QianYaSkill());
        GeneralSkillFactory.register(379, id -> new B2P07SkillsB.ShuiMengSkill());
        GeneralSkillFactory.register(790, id -> new B2P07SkillsB.JianZhengSkill());
        GeneralSkillFactory.register(791, id -> new B2P07SkillsB.ZhuanDuiSkill());
        GeneralSkillFactory.register(792, id -> new B2P07SkillsB.TianBianSkill());
        GeneralSkillFactory.register(793, id -> new B2P07SkillsB.FuNanSkill());
        GeneralSkillFactory.register(794, id -> new B2P07SkillsB.JieXunSkill());
        GeneralSkillFactory.register(803, id -> new B2P07SkillsB.GuanWeiSkill());
        GeneralSkillFactory.register(804, id -> new B2P07SkillsB.GongQingSkill());

        GeneralSkillFactory.register(376, id -> new B2P07SkillsC.XianFuSkill());
        GeneralSkillFactory.register(377, id -> new B2P07SkillsC.ChouCeSkill());
        GeneralSkillFactory.register(763, id -> new B2P07SkillsC.DanXinSkill());
        GeneralSkillFactory.register(762, id -> new B2P07SkillsC.JiaoZhaoSkill());
        GeneralSkillFactory.register(805, id -> new B2P07SkillsC.SanWenSkill());
        GeneralSkillFactory.register(806, id -> new B2P07SkillsC.QiAiSkill());
        GeneralSkillFactory.register(807, id -> new B2P07SkillsC.DengLouSkill());
        GeneralSkillFactory.register(796, id -> new B2P07SkillsC.TongBoSkill());
        GeneralSkillFactory.register(250, id -> new B2P07SkillsC.LiangZhuSkill());
        GeneralSkillFactory.register(251, id -> new B2P07SkillsC.FanXiangSkill());
        GeneralSkillFactory.register(462, id -> new B2P07SkillsC.WuYan7Skill());
        GeneralSkillFactory.register(463, id -> new B2P07SkillsC.JuJianSkill());
        GeneralSkillFactory.register(808, id -> new B2P07SkillsC.GuoLunSkill());
        GeneralSkillFactory.register(809, id -> new B2P07SkillsC.SongSangSkill());
        GeneralSkillFactory.register(282, id -> new B2P07SkillsC.JueSiSkill());
        GeneralSkillFactory.register(264, id -> new B2P07SkillsC.ChenQingSkill());
        GeneralSkillFactory.register(265, id -> new B2P07SkillsC.MoShiSkill());
        GeneralSkillFactory.register(255, id -> new B2P07SkillsC.KunFenSkill());
        GeneralSkillFactory.register(257, id -> new B2P07SkillsC.FengLiangSkill());

        GeneralSkillFactory.register(271, id -> new B2P07SkillsD.JiQiaoSkill());
        GeneralSkillFactory.register(272, id -> new B2P07SkillsD.LingLongSkill());
        GeneralSkillFactory.register(811, id -> new B2P07SkillsD.JiXuSkill());
        GeneralSkillFactory.register(2536, id -> new B2P07SkillsD.DingPan1994Skill());

        GeneralSkillFactory.register(239, id -> new B2P07SkillsA.WeiZhongSkill());
        GeneralSkillFactory.register(810, id -> new B2P07SkillsC.ZhanJiSkill());
    }
}
