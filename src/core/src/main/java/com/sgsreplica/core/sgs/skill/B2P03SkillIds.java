package com.sgsreplica.core.sgs.skill;

import java.util.List;

/**
 * B2 第 3 包（界包续 40 将）SpellId 注册表。
 * 批内 75 个初始 SpellId 中 70 马术原样复用，另实现 74 个初始 + 2 个派生（1449 排异、1464 荐言）共 76 个工厂。
 */
public final class B2P03SkillIds {
    /** 本包新注册的 76 个 SpellId（含派生 1449/1464；初始 75 个中 74 个在此列）。 */
    public static final List<Integer> REGISTERED_BY_P03 = List.of(
            406, 419, 423, 471, 472, 744, 749, 751, 760, 795, 1419, 1420,
            1421, 1422, 1423, 1424, 1425, 1426, 1427, 1428, 1429, 1430, 1431, 1432,
            1433, 1434, 1435, 1436, 1437, 1438, 1440, 1441, 1442, 1443, 1444, 1445,
            1446, 1447, 1448, 1449, 1450, 1451, 1452, 1453, 1454, 1455, 1456, 1457,
            1458, 1459, 1460, 1462, 1463, 1464, 1465, 1466, 1467, 1468, 1469, 1470,
            1471, 1472, 1473, 1474, 1475, 1476, 1477, 1478, 1479, 1480, 1481, 1482,
            1483, 1484, 1485, 2154);

    /** 复用原有注册未改动的 SpellId。 */
    public static final List<Integer> REUSED_SPELL_IDS = List.of(70);

    private B2P03SkillIds() {
    }

    public static void register() {
        GeneralSkillFactory.register(744, id -> new B2P03SkillsA.ZhaoFuSkill());
        GeneralSkillFactory.register(760, id -> new B2P03SkillsA.QianJuSkill());
        GeneralSkillFactory.register(1419, id -> new B2P03SkillsA.DuoDaoSkill());
        GeneralSkillFactory.register(1420, id -> new B2P03SkillsA.AnJianSkill());
        GeneralSkillFactory.register(1421, id -> new B2P03SkillsA.ShenDuanSkill());
        GeneralSkillFactory.register(1422, id -> new B2P03SkillsA.YongLueSkill());
        GeneralSkillFactory.register(1423, id -> new B2P03SkillsA.QingXiSkill());
        GeneralSkillFactory.register(1424, id -> new B2P03SkillsA.YanZhuSkill());
        GeneralSkillFactory.register(1425, id -> new B2P03SkillsA.XingXueSkill());
        GeneralSkillFactory.register(1426, id -> new B2P03SkillsA.ZiShouSkill());
        GeneralSkillFactory.register(1427, id -> new B2P03SkillsA.ZongShiSkill());
        GeneralSkillFactory.register(1428, id -> new B2P03SkillsA.XuanFengSkill());
        GeneralSkillFactory.register(1429, id -> new B2P03SkillsA.ZhuiKongSkill());
        GeneralSkillFactory.register(1430, id -> new B2P03SkillsA.QiuYuanSkill());
        GeneralSkillFactory.register(2154, id -> new B2P03SkillsA.YongJinSkill());
        GeneralSkillFactory.register(419, id -> new B2P03SkillsB.ShangShiSkill());
        GeneralSkillFactory.register(749, id -> new B2P03SkillsB.ShiFeiSkill());
        GeneralSkillFactory.register(1431, id -> new B2P03SkillsB.EnYuanSkill());
        GeneralSkillFactory.register(1432, id -> new B2P03SkillsB.XuanHuoSkill());
        GeneralSkillFactory.register(1433, id -> new B2P03SkillsB.SiDiSkill());
        GeneralSkillFactory.register(1434, id -> new B2P03SkillsB.HuaiYiSkill());
        GeneralSkillFactory.register(1435, id -> new B2P03SkillsB.JueQingSkill());
        GeneralSkillFactory.register(1436, id -> new B2P03SkillsB.GongQiSkill());
        GeneralSkillFactory.register(1437, id -> new B2P03SkillsB.JieFanSkill());
        GeneralSkillFactory.register(1438, id -> new B2P03SkillsB.ZhongYongSkill());
        GeneralSkillFactory.register(1440, id -> new B2P03SkillsB.JiGongSkill());
        GeneralSkillFactory.register(471, id -> new B2P03SkillsC.ZhenLieSkill());
        GeneralSkillFactory.register(472, id -> new B2P03SkillsC.MiJiSkill());
        GeneralSkillFactory.register(1441, id -> new B2P03SkillsC.JieZhongSkill());
        GeneralSkillFactory.register(1442, id -> new B2P03SkillsC.LongYinSkill());
        GeneralSkillFactory.register(1443, id -> new B2P03SkillsC.QieTingSkill());
        GeneralSkillFactory.register(1444, id -> new B2P03SkillsC.XianZhouSkill());
        GeneralSkillFactory.register(1445, id -> new B2P03SkillsC.ShenXingSkill());
        GeneralSkillFactory.register(1446, id -> new B2P03SkillsC.BingYiSkill());
        GeneralSkillFactory.register(1447, id -> new B2P03SkillsC.QuanJiSkill());
        GeneralSkillFactory.register(1448, id -> new B2P03SkillsC.ZiLiSkill());
        GeneralSkillFactory.register(1449, id -> new B2P03SkillsC.PaiYiSkill());
        GeneralSkillFactory.register(1450, id -> new B2P03SkillsC.ZongXuanSkill());
        GeneralSkillFactory.register(1451, id -> new B2P03SkillsC.ZhiYanSkill());
        GeneralSkillFactory.register(1452, id -> new B2P03SkillsC.QiaoShiSkill());
        GeneralSkillFactory.register(1453, id -> new B2P03SkillsC.YanYuSkill());
        GeneralSkillFactory.register(1454, id -> new B2P03SkillsC.JiaoZhaoSkill());
        GeneralSkillFactory.register(1455, id -> new B2P03SkillsC.DanXinSkill());
        GeneralSkillFactory.register(1456, id -> new B2P03SkillsD.QianXiSkill());
        GeneralSkillFactory.register(1457, id -> new B2P03SkillsD.GanLuSkill());
        GeneralSkillFactory.register(1458, id -> new B2P03SkillsD.BuYiSkill());
        GeneralSkillFactory.register(1459, id -> new B2P03SkillsD.YiCongSkill());
        GeneralSkillFactory.register(1460, id -> new B2P03SkillsD.QiaoMengSkill());
        GeneralSkillFactory.register(1462, id -> new B2P03SkillsD.ZhuHaiSkill());
        GeneralSkillFactory.register(1463, id -> new B2P03SkillsD.QianXinSkill());
        GeneralSkillFactory.register(1464, id -> new B2P03SkillsD.JianYanSkill());
        GeneralSkillFactory.register(1465, id -> new B2P03SkillsD.AnXuSkill());
        GeneralSkillFactory.register(1466, id -> new B2P03SkillsD.ZhuiYiSkill());
        GeneralSkillFactory.register(1467, id -> new B2P03SkillsD.JianYingSkill());
        GeneralSkillFactory.register(1468, id -> new B2P03SkillsD.ShiBeiSkill());
        GeneralSkillFactory.register(1469, id -> new B2P03SkillsD.AnDongSkill());
        GeneralSkillFactory.register(1470, id -> new B2P03SkillsD.YingShiSkill());
        GeneralSkillFactory.register(1471, id -> new B2P03SkillsE1.FuManSkill());
        GeneralSkillFactory.register(1472, id -> new B2P03SkillsE1.ZhanJueSkill());
        GeneralSkillFactory.register(1473, id -> new B2P03SkillsE1.QinWangSkill());
        GeneralSkillFactory.register(1474, id -> new B2P03SkillsE1.XianSiSkill());
        GeneralSkillFactory.register(1475, id -> new B2P03SkillsE1.JiXuSkill());
        GeneralSkillFactory.register(1476, id -> new B2P03SkillsE1.FenLiSkill());
        GeneralSkillFactory.register(1477, id -> new B2P03SkillsE1.PingKouSkill());
        GeneralSkillFactory.register(1478, id -> new B2P03SkillsE1.KuangBiSkill());
        GeneralSkillFactory.register(1479, id -> new B2P03SkillsE1.FenChengSkill());
        GeneralSkillFactory.register(1480, id -> new B2P03SkillsE1.MieJiSkill());
        GeneralSkillFactory.register(406, id -> new B2P03SkillsE2.ZhiChiSkill());
        GeneralSkillFactory.register(423, id -> new B2P03SkillsE2.QiCeSkill());
        GeneralSkillFactory.register(751, id -> new B2P03SkillsE2.JueCeSkill());
        GeneralSkillFactory.register(795, id -> new B2P03SkillsE2.PiZhuanSkill());
        GeneralSkillFactory.register(1481, id -> new B2P03SkillsE2.JunBingSkill());
        GeneralSkillFactory.register(1482, id -> new B2P03SkillsE2.QuJiSkill());
        GeneralSkillFactory.register(1483, id -> new B2P03SkillsE2.MingCeSkill());
        GeneralSkillFactory.register(1484, id -> new B2P03SkillsE2.TongBoSkill());
        GeneralSkillFactory.register(1485, id -> new B2P03SkillsE2.ZhiYuSkill());
    }
}
