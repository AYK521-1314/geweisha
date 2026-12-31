package com.sgsreplica.core.sgs.skill;

import java.util.List;

/**
 * B2 第 5 包（一将 2013/2014/2015 共 33 将）SpellId 注册表。
 * 批内 59 个初始 SpellId 中 12 个已由 P02/P03/P04 注册且语义完全一致直接复用；
 * 其余 47 个为本包新注册工厂，与 P01–P04 零重叠。
 */
public final class B2P05SkillIds {
    /** 本包新注册的 47 个 SpellId。 */
    public static final List<Integer> REGISTERED_BY_P05 = List.of(
            396, 397, 441, 443, 444, 446, 447, 449, 450, 451, 452, 453, 454,
            455, 456, 477, 478, 479, 480, 482, 483, 485, 486, 487, 489, 490,
            491, 492, 493, 494, 731, 734, 736, 737, 738, 739, 740, 741, 742,
            743, 745, 747, 748, 750, 752, 759, 761);

    /** 复用已注册未改动的 SpellId（同 ID 即同官方技能定义）。 */
    public static final List<Integer> REUSED_SPELL_IDS = List.of(
            442, 445, 448, 481, 484, 730, 732, 735, 744, 749, 751, 760);

    private B2P05SkillIds() {
    }

    public static void register() {
        GeneralSkillFactory.register(441, id -> new B2P05SkillsA.ChengXiangSkill());
        GeneralSkillFactory.register(443, id -> new B2P05SkillsA.JingCeSkill());
        GeneralSkillFactory.register(444, id -> new B2P05SkillsA.JunXingSkill());
        GeneralSkillFactory.register(446, id -> new B2P05SkillsA.LongYinSkill());
        GeneralSkillFactory.register(447, id -> new B2P05SkillsA.QiaoShuoSkill());
        GeneralSkillFactory.register(449, id -> new B2P05SkillsA.XianSiSkill());
        GeneralSkillFactory.register(450, id -> new B2P05SkillsA.DuoDaoSkill());
        GeneralSkillFactory.register(451, id -> new B2P05SkillsA.AnJianSkill());
        GeneralSkillFactory.register(452, id -> new B2P05SkillsA.ZongXuanSkill());
        GeneralSkillFactory.register(453, id -> new B2P05SkillsA.ZhiYanSkill());
        GeneralSkillFactory.register(454, id -> new B2P05SkillsA.DanShouSkill());
        GeneralSkillFactory.register(455, id -> new B2P05SkillsA.ZhuiKongSkill());
        GeneralSkillFactory.register(456, id -> new B2P05SkillsA.QiuYuanSkill());
        GeneralSkillFactory.register(750, id -> new B2P05SkillsA.MieJiSkill());
        GeneralSkillFactory.register(752, id -> new B2P05SkillsA.FenChengSkill());

        GeneralSkillFactory.register(396, id -> new B2P05SkillsB.FenLiSkill());
        GeneralSkillFactory.register(397, id -> new B2P05SkillsB.PingKouSkill());
        GeneralSkillFactory.register(477, id -> new B2P05SkillsB.SiDiSkill());
        GeneralSkillFactory.register(478, id -> new B2P05SkillsB.ShenDuanSkill());
        GeneralSkillFactory.register(479, id -> new B2P05SkillsB.YongLueSkill());
        GeneralSkillFactory.register(480, id -> new B2P05SkillsB.PinDiSkill());
        GeneralSkillFactory.register(482, id -> new B2P05SkillsB.BenXiSkill());
        GeneralSkillFactory.register(483, id -> new B2P05SkillsB.ZhongYongSkill());
        GeneralSkillFactory.register(485, id -> new B2P05SkillsB.XianTuSkill());
        GeneralSkillFactory.register(486, id -> new B2P05SkillsB.ZenHuiSkill());
        GeneralSkillFactory.register(487, id -> new B2P05SkillsB.JiaoJinSkill());
        GeneralSkillFactory.register(489, id -> new B2P05SkillsB.ShenXingSkill());
        GeneralSkillFactory.register(490, id -> new B2P05SkillsB.BingYiSkill());
        GeneralSkillFactory.register(491, id -> new B2P05SkillsB.JianYingSkill());
        GeneralSkillFactory.register(492, id -> new B2P05SkillsB.ShiBeiSkill());

        GeneralSkillFactory.register(493, id -> new B2P05SkillsC.QieTingSkill());
        GeneralSkillFactory.register(494, id -> new B2P05SkillsC.XianZhouSkill());
        GeneralSkillFactory.register(731, id -> new B2P05SkillsC.MingJianSkill());
        GeneralSkillFactory.register(734, id -> new B2P05SkillsC.HuoMoSkill());
        GeneralSkillFactory.register(736, id -> new B2P05SkillsC.ZhanJueSkill());
        GeneralSkillFactory.register(737, id -> new B2P05SkillsC.QinWangSkill());
        GeneralSkillFactory.register(738, id -> new B2P05SkillsC.QiaoShiSkill());
        GeneralSkillFactory.register(739, id -> new B2P05SkillsC.YanYuSkill());
        GeneralSkillFactory.register(740, id -> new B2P05SkillsC.WuRongSkill());
        GeneralSkillFactory.register(741, id -> new B2P05SkillsC.ShiZhiSkill());
        GeneralSkillFactory.register(742, id -> new B2P05SkillsC.YanZhuSkill());
        GeneralSkillFactory.register(743, id -> new B2P05SkillsC.XingXueSkill());
        GeneralSkillFactory.register(745, id -> new B2P05SkillsC.AnGuoSkill());
        GeneralSkillFactory.register(747, id -> new B2P05SkillsC.HuaiYiSkill());
        GeneralSkillFactory.register(748, id -> new B2P05SkillsC.JiGongSkill());
        GeneralSkillFactory.register(759, id -> new B2P05SkillsC.YaoMingSkill());
        GeneralSkillFactory.register(761, id -> new B2P05SkillsC.QingXiSkill());
    }
}
