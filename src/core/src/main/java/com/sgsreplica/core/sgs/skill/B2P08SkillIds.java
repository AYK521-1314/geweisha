package com.sgsreplica.core.sgs.skill;

import java.util.List;

/**
 * B2 第 8 包（天相/七杀/线上/逐鹿天下/风 31 将）SpellId 注册表。
 * 批内 61 个初始 SpellId 中 60 个为本包新注册工厂，1 个同 ID 精确复用（70 马术）；
 * 另注册派生新工厂 385 镇南、1418 当先、2103 短兵（合计新工厂 63 个，与 P01–P07 零重叠）。
 */
public final class B2P08SkillIds {
    /** 本包初始技能新注册的 60 个 SpellId（与 P01–P07 零重叠）。 */
    public static final List<Integer> NEW_FACTORIES = List.of(
            204, 215, 216, 217, 228, 229, 248, 275, 278, 279,
            291, 292, 298, 299, 356, 357, 360, 383, 384, 392,
            393, 394, 488, 729, 765, 780, 781, 812, 813, 814,
            815, 816, 817, 818, 826, 827, 2703, 2707, 2883, 2884,
            2885, 3500, 3501, 3502, 3503, 3504, 3505, 3834, 3835, 3966,
            3967, 3968, 3975, 3976, 3979, 3980, 3981, 4101, 4102, 4103);

    /** 本包派生技能新注册的 3 个 SpellId（385 许身派生镇南、1418 征南派生当先、2103 绮胄派生短兵）。 */
    public static final List<Integer> DERIVED_NEW_FACTORIES = List.of(385, 1418, 2103);

    /** 精确复用已有工厂的 1 个初始同 ID 技能。 */
    public static final List<Integer> REUSED_IDENTICAL = List.of(70);

    /** 精确复用已有工厂的 7 个派生同 ID 技能。 */
    public static final List<Integer> REUSED_DERIVED = List.of(37, 105, 685, 708, 712, 717, 1413);

    private B2P08SkillIds() {
    }

    public static void register() {
        GeneralSkillFactory.register(2703, id -> new B2P08SkillsA.DuLiangSkill());
        GeneralSkillFactory.register(765, id -> new B2P08SkillsA.FuLinSkill());
        GeneralSkillFactory.register(291, id -> new B2P08SkillsA.ZiYuanSkill());
        GeneralSkillFactory.register(292, id -> new B2P08SkillsA.JuJiaSkill());
        GeneralSkillFactory.register(360, id -> new B2P08SkillsA.FuManSkill());
        GeneralSkillFactory.register(812, id -> new B2P08SkillsA.DuanFaSkill());
        GeneralSkillFactory.register(488, id -> new B2P08SkillsA.YouDiSkill());
        GeneralSkillFactory.register(356, id -> new B2P08SkillsA.QiZhouSkill());
        GeneralSkillFactory.register(1418, id -> new B2P08SkillsA.DangXianSkill());
        GeneralSkillFactory.register(2103, id -> new B2P08SkillsA.DuanBingSkill());
        GeneralSkillFactory.register(357, id -> new B2P08SkillsA.ShanXiSkill());
        GeneralSkillFactory.register(248, id -> new B2P08SkillsA.ZhenWeiSkill());
        GeneralSkillFactory.register(813, id -> new B2P08SkillsA.QinGuoSkill());
        GeneralSkillFactory.register(814, id -> new B2P08SkillsA.KanNanSkill());
        GeneralSkillFactory.register(2707, id -> new B2P08SkillsA.FengPoSkill());

        GeneralSkillFactory.register(215, id -> new B2P08SkillsB.XueHenSkill());
        GeneralSkillFactory.register(216, id -> new B2P08SkillsB.HuXiaoSkill());
        GeneralSkillFactory.register(217, id -> new B2P08SkillsB.WuJiSkill());
        GeneralSkillFactory.register(228, id -> new B2P08SkillsB.YinBingSkill());
        GeneralSkillFactory.register(229, id -> new B2P08SkillsB.JueDiSkill());
        GeneralSkillFactory.register(780, id -> new B2P08SkillsB.WenGuaSkill());
        GeneralSkillFactory.register(781, id -> new B2P08SkillsB.FuZhuSkill());
        GeneralSkillFactory.register(815, id -> new B2P08SkillsB.WeiLuSkill());
        GeneralSkillFactory.register(816, id -> new B2P08SkillsB.ZengDaoSkill());
        GeneralSkillFactory.register(817, id -> new B2P08SkillsB.JiJunSkill());
        GeneralSkillFactory.register(818, id -> new B2P08SkillsB.FangTongSkill());
        GeneralSkillFactory.register(275, id -> new B2P08SkillsB.LuanZhanSkill());
        GeneralSkillFactory.register(204, id -> new B2P08SkillsB.YiCongSkill());
        GeneralSkillFactory.register(729, id -> new B2P08SkillsB.QiaoMengSkill());

        GeneralSkillFactory.register(278, id -> new B2P08SkillsC.ZhengNanSkill());
        GeneralSkillFactory.register(279, id -> new B2P08SkillsC.XieFangSkill());
        GeneralSkillFactory.register(298, id -> new B2P08SkillsC.FangHunSkill());
        GeneralSkillFactory.register(299, id -> new B2P08SkillsC.FuHanSkill());
        GeneralSkillFactory.register(383, id -> new B2P08SkillsC.WuNiangSkill());
        GeneralSkillFactory.register(384, id -> new B2P08SkillsC.XuShenSkill());
        GeneralSkillFactory.register(385, id -> new B2P08SkillsC.ZhenNanSkill());
        GeneralSkillFactory.register(826, id -> new B2P08SkillsC.XiongHuoSkill());
        GeneralSkillFactory.register(827, id -> new B2P08SkillsC.ShaJueSkill());
        GeneralSkillFactory.register(392, id -> new B2P08SkillsC.LingRenSkill());
        GeneralSkillFactory.register(393, id -> new B2P08SkillsC.FuJianSkill());
        GeneralSkillFactory.register(394, id -> new B2P08SkillsC.ShanJiaSkill());
        GeneralSkillFactory.register(3503, id -> new B2P08SkillsC.FaLu2Skill());
        GeneralSkillFactory.register(3504, id -> new B2P08SkillsC.ZhenYi2Skill());
        GeneralSkillFactory.register(3505, id -> new B2P08SkillsC.DianHua2Skill());

        GeneralSkillFactory.register(3500, id -> new B2P08SkillsD.FaLu1Skill());
        GeneralSkillFactory.register(3501, id -> new B2P08SkillsD.ZhenYi1Skill());
        GeneralSkillFactory.register(3502, id -> new B2P08SkillsD.DianHua1Skill());
        GeneralSkillFactory.register(3975, id -> new B2P08SkillsD.WuShuoSkill());
        GeneralSkillFactory.register(3976, id -> new B2P08SkillsD.HeMingSkill());
        GeneralSkillFactory.register(3834, id -> new B2P08SkillsD.JiOne1742Skill());
        GeneralSkillFactory.register(3835, id -> new B2P08SkillsD.JiTwo1742Skill());
        GeneralSkillFactory.register(3966, id -> new B2P08SkillsD.JiOne2239Skill());
        GeneralSkillFactory.register(3967, id -> new B2P08SkillsD.JiTwo2239Skill());
        GeneralSkillFactory.register(3968, id -> new B2P08SkillsD.JiThree2239Skill());
        GeneralSkillFactory.register(2883, id -> new B2P08SkillsD.JiOne2561Skill());
        GeneralSkillFactory.register(2884, id -> new B2P08SkillsD.JiTwo2561Skill());
        GeneralSkillFactory.register(2885, id -> new B2P08SkillsD.JiThree2561Skill());
        GeneralSkillFactory.register(3979, id -> new B2P08SkillsD.JiOne50201Skill());
        GeneralSkillFactory.register(3980, id -> new B2P08SkillsD.JiTwo50201Skill());
        GeneralSkillFactory.register(3981, id -> new B2P08SkillsD.JiThree50201Skill());
        GeneralSkillFactory.register(4101, id -> new B2P08SkillsD.JiOne50601Skill());
        GeneralSkillFactory.register(4102, id -> new B2P08SkillsD.JiTwo50601Skill());
        GeneralSkillFactory.register(4103, id -> new B2P08SkillsD.JiThree50601Skill());
    }
}
