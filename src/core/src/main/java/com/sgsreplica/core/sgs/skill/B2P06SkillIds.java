package com.sgsreplica.core.sgs.skill;

import java.util.List;

/**
 * B2 第 6 包（一将 2022/2023/2025 共 33 将）SpellId 注册表。
 * 批内 61 个初始 SpellId 全部为本包新注册工厂，与 P01–P05 零重叠。
 */
public final class B2P06SkillIds {
    /** 本包新注册的 61 个 SpellId。 */
    public static final List<Integer> REGISTERED_BY_P06 = List.of(
            1942, 1943, 1944, 1945, 1961, 1976, 1977, 2384, 2385, 2386, 2387,
            2541, 2546, 2547, 2550, 2551, 2552, 2553, 2554,
            2673, 2681, 2682, 2691, 2742, 2743, 2762, 2763, 2764, 2765, 2766, 2767, 2768,
            2791, 2792, 2793, 2794, 2862, 2863, 2864, 2865, 2871, 2872,
            3508, 3509, 3510, 3511, 3512, 3600, 3601, 3602, 3603,
            3708, 3709, 3950, 3951, 3952, 3953, 3984, 3985, 3986, 3987);

    private B2P06SkillIds() {
    }

    public static void register() {
        GeneralSkillFactory.register(1942, id -> new B2P06SkillsA.BuShiSkill());
        GeneralSkillFactory.register(1943, id -> new B2P06SkillsA.ZhongZhuangSkill());
        GeneralSkillFactory.register(1944, id -> new B2P06SkillsA.LianDuiSkill());
        GeneralSkillFactory.register(1945, id -> new B2P06SkillsA.BieJunSkill());
        GeneralSkillFactory.register(1961, id -> new B2P06SkillsA.KouJingSkill());
        GeneralSkillFactory.register(1976, id -> new B2P06SkillsA.SanGuSkill());
        GeneralSkillFactory.register(1977, id -> new B2P06SkillsA.YiZuSkill());
        GeneralSkillFactory.register(2384, id -> new B2P06SkillsA.DieZhangSkill());
        GeneralSkillFactory.register(2385, id -> new B2P06SkillsA.DuanWanSkill());
        GeneralSkillFactory.register(2386, id -> new B2P06SkillsA.DuWangSkill());
        GeneralSkillFactory.register(2387, id -> new B2P06SkillsA.CiBeiSkill());
        GeneralSkillFactory.register(2541, id -> new B2P06SkillsA.ShuJianSkill());
        GeneralSkillFactory.register(2546, id -> new B2P06SkillsA.ShiMingSkill());
        GeneralSkillFactory.register(2547, id -> new B2P06SkillsA.JiangXiSkill());
        GeneralSkillFactory.register(2553, id -> new B2P06SkillsA.KangLiSkill());
        GeneralSkillFactory.register(2552, id -> new B2P06SkillsA.QingBeiSkill());

        GeneralSkillFactory.register(2554, id -> new B2P06SkillsB.ZhenFengSkill());
        GeneralSkillFactory.register(2550, id -> new B2P06SkillsB.TongWeiSkill());
        GeneralSkillFactory.register(2551, id -> new B2P06SkillsB.CuGuoSkill());
        GeneralSkillFactory.register(2673, id -> new B2P06SkillsB.FaZhuSkill());
        GeneralSkillFactory.register(2681, id -> new B2P06SkillsB.BeiYuSkill());
        GeneralSkillFactory.register(2682, id -> new B2P06SkillsB.DuChiSkill());
        GeneralSkillFactory.register(2691, id -> new B2P06SkillsB.XuZhiSkill());
        GeneralSkillFactory.register(2742, id -> new B2P06SkillsB.QiMeiSkill());
        GeneralSkillFactory.register(2743, id -> new B2P06SkillsB.ZhuiJiSkill());
        GeneralSkillFactory.register(2762, id -> new B2P06SkillsB.YuLiaoSkill());
        GeneralSkillFactory.register(2763, id -> new B2P06SkillsB.QiQiaoSkill());
        GeneralSkillFactory.register(2764, id -> new B2P06SkillsB.YanXieSkill());
        GeneralSkillFactory.register(2765, id -> new B2P06SkillsB.ChuanXieSkill());
        GeneralSkillFactory.register(2766, id -> new B2P06SkillsB.QiaoSiSkill());
        GeneralSkillFactory.register(2767, id -> new B2P06SkillsB.GongQiaoSkill());
        GeneralSkillFactory.register(2768, id -> new B2P06SkillsB.JingYiSkill());

        GeneralSkillFactory.register(2791, id -> new B2P06SkillsC.ZhiTu1Skill());
        GeneralSkillFactory.register(2792, id -> new B2P06SkillsC.XiuJueSkill());
        GeneralSkillFactory.register(2793, id -> new B2P06SkillsC.ZhiTu2Skill());
        GeneralSkillFactory.register(2794, id -> new B2P06SkillsC.FuJueSkill());
        GeneralSkillFactory.register(2862, id -> new B2P06SkillsC.HuaiRenSkill());
        GeneralSkillFactory.register(2863, id -> new B2P06SkillsC.ChiZeiSkill());
        GeneralSkillFactory.register(2864, id -> new B2P06SkillsC.ZhongESkill());
        GeneralSkillFactory.register(2865, id -> new B2P06SkillsC.JueKaiSkill());
        GeneralSkillFactory.register(2871, id -> new B2P06SkillsC.QiaoLueSkill());
        GeneralSkillFactory.register(2872, id -> new B2P06SkillsC.HanJieSkill());
        GeneralSkillFactory.register(3708, id -> new B2P06SkillsC.YiJuSkill());
        GeneralSkillFactory.register(3709, id -> new B2P06SkillsC.ShuGuoSkill());
        GeneralSkillFactory.register(3508, id -> new B2P06SkillsC.BianCaiSkill());
        GeneralSkillFactory.register(3509, id -> new B2P06SkillsC.CuiRenSkill());
        GeneralSkillFactory.register(3510, id -> new B2P06SkillsC.ShenFengSkill());
        GeneralSkillFactory.register(3511, id -> new B2P06SkillsC.HuanLingSkill());
        GeneralSkillFactory.register(3512, id -> new B2P06SkillsC.ShenDuanSkill());

        GeneralSkillFactory.register(3600, id -> new B2P06SkillsD.DiYinSkill());
        GeneralSkillFactory.register(3601, id -> new B2P06SkillsD.BoQiaSkill());
        GeneralSkillFactory.register(3602, id -> new B2P06SkillsD.KanLvSkill());
        GeneralSkillFactory.register(3603, id -> new B2P06SkillsD.ShenWeiSkill());
        GeneralSkillFactory.register(3950, id -> new B2P06SkillsD.JianLeiSkill());
        GeneralSkillFactory.register(3951, id -> new B2P06SkillsD.JuZhiSkill());
        GeneralSkillFactory.register(3952, id -> new B2P06SkillsD.GongJunSkill());
        GeneralSkillFactory.register(3953, id -> new B2P06SkillsD.ZhuZhaiSkill());
        GeneralSkillFactory.register(3984, id -> new B2P06SkillsD.JingXun1Skill());
        GeneralSkillFactory.register(3985, id -> new B2P06SkillsD.YinSiSkill());
        GeneralSkillFactory.register(3986, id -> new B2P06SkillsD.JingXun2Skill());
        GeneralSkillFactory.register(3987, id -> new B2P06SkillsD.ZhenMinSkill());
    }
}
