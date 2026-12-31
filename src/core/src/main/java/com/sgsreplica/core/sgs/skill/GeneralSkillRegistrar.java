package com.sgsreplica.core.sgs.skill;

/** 武将技能注册表：标准包 26 将全部 41 个武将技能 ID 注册。 */
final class GeneralSkillRegistrar {
    private GeneralSkillRegistrar() {
    }

    static void registerAll() {
        // 魏 7 将（含曹操护驾 43）
        GeneralSkillFactory.register(42, id -> new WeiGeneralSkills.JianXiongSkill());
        GeneralSkillFactory.register(47, id -> new WeiGeneralSkills.FanKuiSkill());
        GeneralSkillFactory.register(48, id -> new WeiGeneralSkills.GuiCaiSkill());
        GeneralSkillFactory.register(49, id -> new WeiGeneralSkills.GangLieSkill());
        GeneralSkillFactory.register(44, id -> new WeiGeneralSkills.TuXiSkill());
        GeneralSkillFactory.register(50, id -> new WeiGeneralSkills.LuoYiSkill());
        GeneralSkillFactory.register(51, id -> new WeiGeneralSkills.TianDuSkill());
        GeneralSkillFactory.register(52, id -> new WeiGeneralSkills.YiJiSkill());
        GeneralSkillFactory.register(45, id -> new WeiGeneralSkills.LuoShenSkill());
        GeneralSkillFactory.register(46, id -> new WeiGeneralSkills.QingGuoSkill());
        GeneralSkillFactory.register(43, id -> new WeiGeneralSkills.HuJiaSkill());

        // 蜀 7 将
        GeneralSkillFactory.register(31, id -> new ShuGeneralSkills.RenDeSkill());
        GeneralSkillFactory.register(32, id -> new ShuGeneralSkills.JiJiangSkill());
        GeneralSkillFactory.register(33, id -> new ShuGeneralSkills.WuShengSkill());
        GeneralSkillFactory.register(34, id -> new ShuGeneralSkills.PaoXiaoSkill());
        GeneralSkillFactory.register(37, id -> new ShuGeneralSkills.LongDanSkill());
        GeneralSkillFactory.register(70, id -> new ShuGeneralSkills.MaShuSkill());
        GeneralSkillFactory.register(38, id -> new ShuGeneralSkills.TieQiSkill());
        GeneralSkillFactory.register(39, id -> new ShuGeneralSkills.JiZhiSkill());
        GeneralSkillFactory.register(40, id -> new ShuGeneralSkills.QiCaiSkill());
        GeneralSkillFactory.register(35, id -> new ShuGeneralSkills.GuanXingSkill());
        GeneralSkillFactory.register(36, id -> new ShuGeneralSkills.KongChengSkill());

        // 吴 8 将
        GeneralSkillFactory.register(53, id -> new WuGeneralSkills.ZhiHengSkill());
        GeneralSkillFactory.register(54, id -> new WuGeneralSkills.JiuYuanSkill());
        GeneralSkillFactory.register(57, id -> new WuGeneralSkills.QiXiSkill());
        GeneralSkillFactory.register(63, id -> new WuGeneralSkills.KeJiSkill());
        GeneralSkillFactory.register(62, id -> new WuGeneralSkills.KuRouSkill());
        GeneralSkillFactory.register(55, id -> new WuGeneralSkills.YingZiSkill());
        GeneralSkillFactory.register(56, id -> new WuGeneralSkills.FanJianSkill());
        GeneralSkillFactory.register(60, id -> new WuGeneralSkills.GuoSeSkill());
        GeneralSkillFactory.register(61, id -> new WuGeneralSkills.LiuLiSkill());
        GeneralSkillFactory.register(58, id -> new WuGeneralSkills.QianXunSkill());
        GeneralSkillFactory.register(59, id -> new WuGeneralSkills.LianYingSkill());
        GeneralSkillFactory.register(41, id -> new WuGeneralSkills.XiaoJiSkill());
        GeneralSkillFactory.register(69, id -> new WuGeneralSkills.JieYinSkill());

        // 风 8 将（14 技能）与火包剩余（13 技能，70 马术已注册）及蛊惑派生缠怨 470
        GeneralSkillFactory.register(297, id -> new FengGeneralSkills.LieGongSkill());
        GeneralSkillFactory.register(295, id -> new FengGeneralSkills.KuangGuSkill());
        GeneralSkillFactory.register(296, id -> new FengGeneralSkills.QiMouSkill());
        GeneralSkillFactory.register(363, id -> new FengGeneralSkills.ShenSuSkill());
        GeneralSkillFactory.register(370, id -> new FengGeneralSkills.JuShouSkill());
        GeneralSkillFactory.register(371, id -> new FengGeneralSkills.JieWeiSkill());
        GeneralSkillFactory.register(382, id -> new FengGeneralSkills.TianXiangSkill());
        GeneralSkillFactory.register(76, id -> new FengGeneralSkills.HongYanSkill());
        GeneralSkillFactory.register(466, id -> new FengGeneralSkills.BuQuSkill());
        GeneralSkillFactory.register(467, id -> new FengGeneralSkills.FenJiSkill());
        GeneralSkillFactory.register(755, id -> new FengGeneralSkills.LeiJiSkill());
        GeneralSkillFactory.register(79, id -> new FengGeneralSkills.GuiDaoSkill());
        GeneralSkillFactory.register(80, id -> new FengGeneralSkills.HuangTianSkill());
        GeneralSkillFactory.register(469, id -> new FengGeneralSkills.GuHuoSkill());
        GeneralSkillFactory.register(470, id -> new FengGeneralSkills.ChanyuanSkill());

        GeneralSkillFactory.register(91, id -> new HuoGeneralSkills.QiangXiSkill());
        GeneralSkillFactory.register(92, id -> new HuoGeneralSkills.QuHuSkill());
        GeneralSkillFactory.register(93, id -> new HuoGeneralSkills.JieMingSkill());
        GeneralSkillFactory.register(94, id -> new HuoGeneralSkills.LianHuanSkill());
        GeneralSkillFactory.register(95, id -> new HuoGeneralSkills.NiePanSkill());
        GeneralSkillFactory.register(96, id -> new HuoGeneralSkills.BaZhenSkill());
        GeneralSkillFactory.register(97, id -> new HuoGeneralSkills.HuoJiSkill());
        GeneralSkillFactory.register(98, id -> new HuoGeneralSkills.KanPoSkill());
        GeneralSkillFactory.register(99, id -> new HuoGeneralSkills.TianYiSkill());
        GeneralSkillFactory.register(364, id -> new HuoGeneralSkills.JianChuSkill());
        GeneralSkillFactory.register(101, id -> new HuoGeneralSkills.ShuangXiongSkill());
        GeneralSkillFactory.register(102, id -> new HuoGeneralSkills.LuanJiSkill());
        GeneralSkillFactory.register(103, id -> new HuoGeneralSkills.XueYiSkill());

        // B1-2a 林包 19 + 山包 17 + 急袭衍生 139（共 37 个新增 SpellId）
        GeneralSkillFactory.register(380, id -> new LinGeneralSkills.DuanLiangSkill());
        GeneralSkillFactory.register(381, id -> new LinGeneralSkills.JieZiSkill());
        GeneralSkillFactory.register(105, id -> new LinGeneralSkills.XingShangSkill());
        GeneralSkillFactory.register(106, id -> new LinGeneralSkills.FangZhuSkill());
        GeneralSkillFactory.register(107, id -> new LinGeneralSkills.SongWeiSkill());
        GeneralSkillFactory.register(108, id -> new LinGeneralSkills.YingHunSkill());
        GeneralSkillFactory.register(109, id -> new LinGeneralSkills.JiuChiSkill());
        GeneralSkillFactory.register(110, id -> new LinGeneralSkills.RouLinSkill());
        GeneralSkillFactory.register(111, id -> new LinGeneralSkills.BengHuaiSkill());
        GeneralSkillFactory.register(112, id -> new LinGeneralSkills.BaoNueSkill());
        GeneralSkillFactory.register(113, id -> new LinGeneralSkills.JuXiangSkill());
        GeneralSkillFactory.register(114, id -> new LinGeneralSkills.LieRenSkill());
        GeneralSkillFactory.register(115, id -> new LinGeneralSkills.HuoShouSkill());
        GeneralSkillFactory.register(116, id -> new LinGeneralSkills.ZaiQiSkill());
        GeneralSkillFactory.register(117, id -> new LinGeneralSkills.WanShaSkill());
        GeneralSkillFactory.register(118, id -> new LinGeneralSkills.LuanWuSkill());
        GeneralSkillFactory.register(119, id -> new LinGeneralSkills.WeiMuSkill());
        GeneralSkillFactory.register(120, id -> new LinGeneralSkills.HaoShiSkill());
        GeneralSkillFactory.register(121, id -> new LinGeneralSkills.DiMengSkill());

        GeneralSkillFactory.register(122, id -> new ShanGeneralSkills.QiaoBianSkill());
        GeneralSkillFactory.register(123, id -> new ShanGeneralSkills.TunTianSkill());
        GeneralSkillFactory.register(124, id -> new ShanGeneralSkills.ZaoXianSkill());
        GeneralSkillFactory.register(139, id -> new ShanGeneralSkills.JiXiSkill());
        GeneralSkillFactory.register(125, id -> new ShanGeneralSkills.TiaoXinSkill());
        GeneralSkillFactory.register(126, id -> new ShanGeneralSkills.ZhiJiSkill());
        GeneralSkillFactory.register(127, id -> new ShanGeneralSkills.XiangLeSkill());
        GeneralSkillFactory.register(128, id -> new ShanGeneralSkills.FangQuanSkill());
        GeneralSkillFactory.register(129, id -> new ShanGeneralSkills.RuoYuSkill());
        GeneralSkillFactory.register(130, id -> new ShanGeneralSkills.JiAngSkill());
        GeneralSkillFactory.register(131, id -> new ShanGeneralSkills.HunZiSkill());
        GeneralSkillFactory.register(132, id -> new ShanGeneralSkills.ZhiBaSkill());
        GeneralSkillFactory.register(133, id -> new ShanGeneralSkills.ZhiJianSkill());
        GeneralSkillFactory.register(134, id -> new ShanGeneralSkills.GuZhengSkill());
        GeneralSkillFactory.register(135, id -> new ShanGeneralSkills.HuaShenSkill());
        GeneralSkillFactory.register(136, id -> new ShanGeneralSkills.XinShengSkill());
        GeneralSkillFactory.register(137, id -> new ShanGeneralSkills.BeiGeSkill());
        GeneralSkillFactory.register(138, id -> new ShanGeneralSkills.DuanChangSkill());

        // B1-2b 阴包 18 + 雷包 15 + 怀柔165/清侧169（共 35 个新增 SpellId）
        GeneralSkillFactory.register(141, id -> new YinGeneralSkills.JuZhanSkill());
        GeneralSkillFactory.register(142, id -> new YinGeneralSkills.FeiJunSkill());
        GeneralSkillFactory.register(143, id -> new YinGeneralSkills.BingLveSkill());
        GeneralSkillFactory.register(144, id -> new YinGeneralSkills.HuaiJuSkill());
        GeneralSkillFactory.register(145, id -> new YinGeneralSkills.YiLiSkill());
        GeneralSkillFactory.register(146, id -> new YinGeneralSkills.ZhengLunSkill());
        GeneralSkillFactory.register(147, id -> new YinGeneralSkills.KuiZhuSkill());
        GeneralSkillFactory.register(148, id -> new YinGeneralSkills.CheZhengSkill());
        GeneralSkillFactory.register(149, id -> new YinGeneralSkills.LiJunSkill());
        GeneralSkillFactory.register(273, id -> new YinGeneralSkills.QiZhiSkill());
        GeneralSkillFactory.register(274, id -> new YinGeneralSkills.JinQuSkill());
        GeneralSkillFactory.register(150, id -> new YinGeneralSkills.JianJiangSkill());
        GeneralSkillFactory.register(151, id -> new YinGeneralSkills.ShenShiSkill());
        GeneralSkillFactory.register(152, id -> new YinGeneralSkills.ChengLveSkill());
        GeneralSkillFactory.register(153, id -> new YinGeneralSkills.ShiCaiSkill());
        GeneralSkillFactory.register(154, id -> new YinGeneralSkills.CunMuSkill());
        GeneralSkillFactory.register(155, id -> new YinGeneralSkills.MingRenSkill());
        GeneralSkillFactory.register(156, id -> new YinGeneralSkills.ZhenLiangSkill());

        GeneralSkillFactory.register(2702, id -> new LeiGeneralSkills.WangLieSkill());
        GeneralSkillFactory.register(158, id -> new LeiGeneralSkills.ZuiLunSkill());
        GeneralSkillFactory.register(159, id -> new LeiGeneralSkills.FuYinSkill());
        GeneralSkillFactory.register(160, id -> new LeiGeneralSkills.LiangYinSkill());
        GeneralSkillFactory.register(161, id -> new LeiGeneralSkills.KongShengSkill());
        GeneralSkillFactory.register(162, id -> new LeiGeneralSkills.QianJieSkill());
        GeneralSkillFactory.register(163, id -> new LeiGeneralSkills.JueYanSkill());
        GeneralSkillFactory.register(164, id -> new LeiGeneralSkills.PoShiSkill());
        GeneralSkillFactory.register(165, id -> new LeiGeneralSkills.HuaiRouSkill());
        GeneralSkillFactory.register(166, id -> new LeiGeneralSkills.ZhenGuSkill());
        GeneralSkillFactory.register(167, id -> new LeiGeneralSkills.ZhengRongSkill());
        GeneralSkillFactory.register(168, id -> new LeiGeneralSkills.HongJuSkill());
        GeneralSkillFactory.register(169, id -> new LeiGeneralSkills.QingCeSkill());
        GeneralSkillFactory.register(202, id -> new LeiGeneralSkills.YongSiSkill());
        GeneralSkillFactory.register(203, id -> new LeiGeneralSkills.WeiDiSkill());
        GeneralSkillFactory.register(170, id -> new LeiGeneralSkills.XiongLuanSkill());
        GeneralSkillFactory.register(171, id -> new LeiGeneralSkills.CongJianSkill());

        // 群 4 将
        GeneralSkillFactory.register(64, id -> new QunGeneralSkills.JiJiuSkill());
        GeneralSkillFactory.register(65, id -> new QunGeneralSkills.QingNangSkill());
        GeneralSkillFactory.register(66, id -> new QunGeneralSkills.WuShuangSkill());
        GeneralSkillFactory.register(67, id -> new QunGeneralSkills.BiYueSkill());
        GeneralSkillFactory.register(68, id -> new QunGeneralSkills.LiJianSkill());
        GeneralSkillFactory.register(495, id -> new QunGeneralSkills.YaoWuSkill());

        // B1-3a 经典神将 12 将（30 初始 SpellId + 极略 4 派生模拟 ID）
        ShenGeneralSkills.register();

        // B1-3b 线上神武 13 将 35 初始 SpellId + 336/511 派生
        ShenFourGeneralSkills.register();
        // B2-0 谋黄盖 2 初始 SpellId（2758 烈计、2759 趋舟）
        B20SkillIds.register();
        // B2 第 1 包（王朗 280/281、刘徽 1986/1987/1988）5 初始 SpellId
        B2SkillIds.register();
        // B2 第 2 包（界包 40 将）新增 SpellId
        B2P02SkillIds.register();
        B2P03SkillIds.register();
        B2P04SkillIds.register();
        B2P05SkillIds.register();
        // B2 第 6 包（一将 2022/2023/2025 33 将）61 初始 SpellId
        B2P06SkillIds.register();
        // B2 第 7 包（天赋/天梁/天机/天同 33 将）64 新工厂 + 3 同 ID 精确复用
        B2P07SkillIds.register();
        // B2 第 8 包（天相/七杀/线上/逐鹿天下/风 31 将）60 初始新 + 3 派生新工厂 + 1 同 ID 精确复用
        B2P08SkillIds.register();
        // B2 第 9 包（武庙/隐山之夜/文和乱武/逐鹿天下 31 将）63 初始新 + 2 派生新工厂
        B2P09SkillIds.register();
    }
}
