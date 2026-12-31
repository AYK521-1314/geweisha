package com.sgsreplica.core.sgs.skill;

import java.util.List;

/**
 * B2 第 4 包（一将 2011/2012 + 界包续 14 将，共 36 将）SpellId 注册表。
 * 批内 64 个初始 SpellId 中 6 个原样复用（70 马术、406 智迟、419 伤逝、423 奇策、471 贞烈、472 秘计），
 * 其余 58 个初始技能 + 2715 威重（2714 举义觉醒派生）= 59 个新工厂。
 */
public final class B2P04SkillIds {
    /** 本包新注册的 59 个 SpellId。 */
    public static final List<Integer> REGISTERED_BY_P04 = List.of(
            236, 237, 238, 401, 402, 403, 404, 405, 409, 412, 413, 414,
            418, 420, 424, 426, 427, 429, 430, 431, 432, 433, 434, 436,
            437, 438, 439, 442, 445, 460, 461, 473, 474, 481, 484, 705,
            706, 730, 732, 735, 1486, 1487, 1488, 1489, 1490, 1491, 1492, 1493,
            2709, 2710, 2711, 2712, 2713, 2714, 2715, 2716, 2718, 2719, 2720    );

    /** 复用已注册未改动的 SpellId。 */
    public static final List<Integer> REUSED_SPELL_IDS = List.of(70, 406, 419, 423, 471, 472);

    private B2P04SkillIds() {
    }

    public static void register() {
        GeneralSkillFactory.register(236, id -> new B2P04SkillsA.SanYaoSkill());
        GeneralSkillFactory.register(237, id -> new B2P04SkillsA.ZhiManSkill());
        GeneralSkillFactory.register(238, id -> new B2P04SkillsA.ZhenJunSkill());
        GeneralSkillFactory.register(401, id -> new B2P04SkillsA.LuoYingSkill());
        GeneralSkillFactory.register(402, id -> new B2P04SkillsA.JiuShiSkill());
        GeneralSkillFactory.register(403, id -> new B2P04SkillsA.XianZhenSkill());
        GeneralSkillFactory.register(404, id -> new B2P04SkillsA.JinJiuSkill());
        GeneralSkillFactory.register(405, id -> new B2P04SkillsA.MingCeSkill());
        GeneralSkillFactory.register(409, id -> new B2P04SkillsA.XuanFengSkill());
        GeneralSkillFactory.register(412, id -> new B2P04SkillsA.GanLuSkill());
        GeneralSkillFactory.register(413, id -> new B2P04SkillsA.BuYiSkill());
        GeneralSkillFactory.register(414, id -> new B2P04SkillsA.PoJunSkill());
        GeneralSkillFactory.register(418, id -> new B2P04SkillsA.JueQingSkill());
        GeneralSkillFactory.register(460, id -> new B2P04SkillsA.EnYuanSkill());
        GeneralSkillFactory.register(461, id -> new B2P04SkillsA.XuanHuoSkill());
        GeneralSkillFactory.register(705, id -> new B2P04SkillsA.ZhuHaiSkill());
        GeneralSkillFactory.register(706, id -> new B2P04SkillsA.QianXinSkill());
        GeneralSkillFactory.register(420, id -> new B2P04SkillsB.JiangChiSkill());
        GeneralSkillFactory.register(424, id -> new B2P04SkillsB.ZhiYuSkill());
        GeneralSkillFactory.register(426, id -> new B2P04SkillsB.DangXianSkill());
        GeneralSkillFactory.register(427, id -> new B2P04SkillsB.FuLiSkill());
        GeneralSkillFactory.register(429, id -> new B2P04SkillsB.AnXuSkill());
        GeneralSkillFactory.register(430, id -> new B2P04SkillsB.ZhuiYiSkill());
        GeneralSkillFactory.register(431, id -> new B2P04SkillsB.LiHuoSkill());
        GeneralSkillFactory.register(432, id -> new B2P04SkillsB.ChunLaoSkill());
        GeneralSkillFactory.register(433, id -> new B2P04SkillsB.GongQiSkill());
        GeneralSkillFactory.register(434, id -> new B2P04SkillsB.JieFanSkill());
        GeneralSkillFactory.register(436, id -> new B2P04SkillsB.ZiShouSkill());
        GeneralSkillFactory.register(437, id -> new B2P04SkillsB.ZongShiSkill());
        GeneralSkillFactory.register(438, id -> new B2P04SkillsB.QuanJiSkill());
        GeneralSkillFactory.register(439, id -> new B2P04SkillsB.ZiLiSkill());
        GeneralSkillFactory.register(473, id -> new B2P04SkillsB.FuHunSkill());
        GeneralSkillFactory.register(474, id -> new B2P04SkillsB.QianXiSkill());
        GeneralSkillFactory.register(481, id -> new B2P04SkillsC.FaEnSkill());
        GeneralSkillFactory.register(1486, id -> new B2P04SkillsC.JiQiaoSkill());
        GeneralSkillFactory.register(1487, id -> new B2P04SkillsC.LingLongSkill());
        GeneralSkillFactory.register(1488, id -> new B2P04SkillsC.JiuShiSkill());
        GeneralSkillFactory.register(1489, id -> new B2P04SkillsC.PinDiSkill());
        GeneralSkillFactory.register(1490, id -> new B2P04SkillsC.TongXinSkill());
        GeneralSkillFactory.register(1491, id -> new B2P04SkillsC.ZhenWeiSkill());
        GeneralSkillFactory.register(2709, id -> new B2P04SkillsC.JiJunSkill());
        GeneralSkillFactory.register(2710, id -> new B2P04SkillsC.FangTongSkill());
        GeneralSkillFactory.register(2711, id -> new B2P04SkillsC.AnGuoSkill());
        GeneralSkillFactory.register(442, id -> new B2P04SkillsD.RenXinSkill());
        GeneralSkillFactory.register(445, id -> new B2P04SkillsD.YuCeSkill());
        GeneralSkillFactory.register(484, id -> new B2P04SkillsD.QiangZhiSkill());
        GeneralSkillFactory.register(730, id -> new B2P04SkillsD.HuiTuoSkill());
        GeneralSkillFactory.register(732, id -> new B2P04SkillsD.XingShuaiSkill());
        GeneralSkillFactory.register(735, id -> new B2P04SkillsD.ZuoDingSkill());
        GeneralSkillFactory.register(1492, id -> new B2P04SkillsD.ShouXiSkill());
        GeneralSkillFactory.register(1493, id -> new B2P04SkillsD.HuiMinSkill());
        GeneralSkillFactory.register(2712, id -> new B2P04SkillsD.XianTuSkill());
        GeneralSkillFactory.register(2713, id -> new B2P04SkillsD.GongAoSkill());
        GeneralSkillFactory.register(2714, id -> new B2P04SkillsD.JuYiSkill());
        GeneralSkillFactory.register(2715, id -> new B2P04SkillsD.WeiZhongSkill());
        GeneralSkillFactory.register(2716, id -> new B2P04SkillsD.ChengXiangSkill());
        GeneralSkillFactory.register(2718, id -> new B2P04SkillsD.HuoMoSkill());
        GeneralSkillFactory.register(2719, id -> new B2P04SkillsD.JunXingSkill());
        GeneralSkillFactory.register(2720, id -> new B2P04SkillsD.MingJianSkill());
    }
}
