package com.sgsreplica.core.sgs.skill;

import java.util.List;

/**
 * B2 第 9 包（武庙/隐山之夜/文和乱武/逐鹿天下 31 将）SpellId 注册表。
 * 61 个初始 SpellId 全部新注册工厂 + 派生新工厂 1320 蚕食、2003 手谈
 * （1832 玉殒同时为 53001 初始与 1831 派生，合计新注册工厂 65，与 P01–P08 零重叠）。
 */
public final class B2P09SkillIds {
    /** 本包初始技能新注册的 63 个 SpellId（与 P01–P08 零重叠）。 */
    public static final List<Integer> NEW_FACTORIES = List.of(
            520, 521, 522, 523, 524, 525, 526, 527, 528, 529,
            530, 531, 535, 536, 537, 538, 539, 540, 819, 820,
            821, 822, 823, 824, 825, 834, 835, 836, 837, 840,
            841, 842, 1314, 1316, 1317, 1318, 1319, 1830, 1831, 1832,
            1957, 1958, 2002, 2005, 2454, 2455, 2480, 2481, 2561, 2562,
            2625, 2705, 2756, 2757, 2879, 2880, 2881, 2882, 3740, 3741,
            3943, 3944, 4100);

    /** 本包派生新增的 2 个 SpellId（1320 蚕食、2003 手谈；1832 已计入初始）。 */
    public static final List<Integer> DERIVED_NEW_FACTORIES = List.of(1320, 2003);

    private B2P09SkillIds() {
}

    public static void register() {
        GeneralSkillFactory.register(520, id -> new B2P09SkillsA.JinCuiSkill());
        GeneralSkillFactory.register(521, id -> new B2P09SkillsA.QingShiSkill());
        GeneralSkillFactory.register(522, id -> new B2P09SkillsA.ZhiZheSkill());
        GeneralSkillFactory.register(523, id -> new B2P09SkillsA.XiongMuSkill());
        GeneralSkillFactory.register(524, id -> new B2P09SkillsA.ZhangCaiSkill());
        GeneralSkillFactory.register(525, id -> new B2P09SkillsA.RuXianSkill());
        GeneralSkillFactory.register(526, id -> new B2P09SkillsA.JueWuSkill());
        GeneralSkillFactory.register(527, id -> new B2P09SkillsA.WuYouSkill());
        GeneralSkillFactory.register(528, id -> new B2P09SkillsA.YiXianSkill());
        GeneralSkillFactory.register(529, id -> new B2P09SkillsA.ChaoZhenSkill());
        GeneralSkillFactory.register(530, id -> new B2P09SkillsA.LianJieSkill());
        GeneralSkillFactory.register(531, id -> new B2P09SkillsA.JiangXianSkill());
        GeneralSkillFactory.register(535, id -> new B2P09SkillsA.ShenDuanSkill());
        GeneralSkillFactory.register(536, id -> new B2P09SkillsA.KeGouSkill());
        GeneralSkillFactory.register(537, id -> new B2P09SkillsA.DiXianSkill());
        GeneralSkillFactory.register(538, id -> new B2P09SkillsA.ZiShengSkill());
        GeneralSkillFactory.register(539, id -> new B2P09SkillsA.XianLueSkill());
        GeneralSkillFactory.register(540, id -> new B2P09SkillsA.HaoXianSkill());
        GeneralSkillFactory.register(819, id -> new B2P09SkillsC.LangXiSkill());
        GeneralSkillFactory.register(820, id -> new B2P09SkillsC.YiSuanSkill());
        GeneralSkillFactory.register(821, id -> new B2P09SkillsC.TanBeiSkill());
        GeneralSkillFactory.register(822, id -> new B2P09SkillsC.SiDaoSkill());
        GeneralSkillFactory.register(823, id -> new B2P09SkillsC.XingLuanSkill());
        GeneralSkillFactory.register(824, id -> new B2P09SkillsC.LveMingSkill());
        GeneralSkillFactory.register(825, id -> new B2P09SkillsC.TunJunSkill());
        GeneralSkillFactory.register(834, id -> new B2P09SkillsC.LuLveSkill());
        GeneralSkillFactory.register(835, id -> new B2P09SkillsC.ZhuiXiSkill());
        GeneralSkillFactory.register(836, id -> new B2P09SkillsC.KangGeSkill());
        GeneralSkillFactory.register(837, id -> new B2P09SkillsC.JieLieSkill());
        GeneralSkillFactory.register(840, id -> new B2P09SkillsC.LangMieSkill());
        GeneralSkillFactory.register(841, id -> new B2P09SkillsC.LiangJueSkill());
        GeneralSkillFactory.register(842, id -> new B2P09SkillsC.DangZaiSkill());
        GeneralSkillFactory.register(1314, id -> new B2P09SkillsD.TuNanSkill());
        GeneralSkillFactory.register(1316, id -> new B2P09SkillsD.FuHaiSkill());
        GeneralSkillFactory.register(1317, id -> new B2P09SkillsD.ZongKuiSkill());
        GeneralSkillFactory.register(1318, id -> new B2P09SkillsD.GuJuSkill());
        GeneralSkillFactory.register(1319, id -> new B2P09SkillsD.BaiJiaSkill());
        GeneralSkillFactory.register(1320, id -> new B2P09SkillsD.CanShiSkill());
        GeneralSkillFactory.register(1830, id -> new B2P09SkillsB.ZhuKouSkill());
        GeneralSkillFactory.register(1832, id -> new B2P09SkillsB.YuYunSkill());
        GeneralSkillFactory.register(1957, id -> new B2P09SkillsC.XiaoXiSkill());
        GeneralSkillFactory.register(1958, id -> new B2P09SkillsC.XiongRaoSkill());
        GeneralSkillFactory.register(2002, id -> new B2P09SkillsB.YaoYiSkill());
        GeneralSkillFactory.register(2003, id -> new B2P09SkillsB.ShouTanSkill());
        GeneralSkillFactory.register(2005, id -> new B2P09SkillsB.FuXueSkill());
        GeneralSkillFactory.register(2454, id -> new B2P09SkillsC.JiaoJieSkill());
        GeneralSkillFactory.register(2455, id -> new B2P09SkillsC.HuMeiSkill());
        GeneralSkillFactory.register(2480, id -> new B2P09SkillsB.LingYueSkill());
        GeneralSkillFactory.register(2481, id -> new B2P09SkillsB.PanDiSkill());
        GeneralSkillFactory.register(2561, id -> new B2P09SkillsB.MiYiSkill());
        GeneralSkillFactory.register(2562, id -> new B2P09SkillsB.YinJunSkill());
        GeneralSkillFactory.register(2625, id -> new B2P09SkillsC.XiongSuanSkill());
        GeneralSkillFactory.register(2705, id -> new B2P09SkillsD.BiJingSkill());
        GeneralSkillFactory.register(2756, id -> new B2P09SkillsB.YiTongSkill());
        GeneralSkillFactory.register(2757, id -> new B2P09SkillsB.PeiNiangSkill());
        GeneralSkillFactory.register(2879, id -> new B2P09SkillsD.QianXinOneSkill());
        GeneralSkillFactory.register(2880, id -> new B2P09SkillsD.ZhenXingOneSkill());
        GeneralSkillFactory.register(2881, id -> new B2P09SkillsD.QianXinSkill());
        GeneralSkillFactory.register(2882, id -> new B2P09SkillsD.ZhenXingSkill());
        GeneralSkillFactory.register(3740, id -> new B2P09SkillsB.KanYuSkill());
        GeneralSkillFactory.register(3741, id -> new B2P09SkillsB.ZheESkill());
        GeneralSkillFactory.register(3943, id -> new B2P09SkillsB.XunXiangSkill());
        GeneralSkillFactory.register(3944, id -> new B2P09SkillsB.ZhiYaoSkill());
        GeneralSkillFactory.register(1831, id -> new B2P09SkillsB.MangQingSkill(1831));
        GeneralSkillFactory.register(4100, id -> new B2P09SkillsB.MangQingSkill(4100));
    }
}
