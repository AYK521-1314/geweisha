# B2 第 5 包（一将 2013/2014/2015，B2-P05，33 将）验收报告

## 1. 2026 官方对齐表与三方交叉
| 项 | 结论 |
|---|---|
| 主源公告 API | `https://yjcmgg.sanguosha.com/api/list` 103 条，重拉 SHA-256 `e209d11cb2582129d5ab6d175eb2284d585e0f42078cb5851fa91ddc87030894` 不变；6.5.1 现行、6.5.2 于 12-30 04:00–09:00 维护预告 |
| 三方交叉 | datapack `character`/`dianjiang`/`spell_desc`/`general_ui.tsv` + 客户端 `SkillId.lua`/`Skills.lua`/`spell.lua`/`app.skill.general.*.lua` + 103 条公告；59 初始 SpellId，47 新注册工厂、12 同 ID 精确复用，0 估算、0 百科补数 |
| 三方差集 | 已实装 59（本批全落地）；仅残留/未上线：无本批项；官网 `x.sanguosha.com/hero/{cid}.html` 实测 302→/404，不混用 OL/十周年口径 |
| 只读披露（不回改旧批次） | 6.3.7（2026-04-23）界曹冲【称象】措辞调整，本批标准曹冲 441 按 datapack 原文落地，不回改 2716；6.2.2（2025-08-13）修界沮授【矢北】时机，本批标准沮授 492 按 datapack 原文落地；6.5.2 无 P05 武将调整，新增运营/UI 功能仅登记披露不实现 |
| 资源三分类 | 已交接 251/251 真实头像（本批 33 将全部本地命中，按需补拉 0 张，PNG/CRC32 全过）；仅引用未落地/在未解容器内均按 `docs/b2_pack5_portrait_map.json` 登记；公开线 0 官方素材，仅登记 M6 四层包元数据 |

## 2. 逐将原文、字段来源与 Lua 行号（33 将 / 59 技能）
| cid | 将名 | hp/势/性 | exType(dj) | SpellId[技能] | Desc 来源与 Lua 行号 |
|---|---|---|---|---|---|
| 310 | 曹冲 | 3/1/1 | GCETYiJiang2013(GCETYiJiang2013) | 441【称象】新实现 442【仁心】复用 | S441:CHENG_XIANG(SkillId.lua:398),app.skill.general.sanjiang.ChengXiang.lua:3,spell.lua:3874,Skills.lua:258; S442:REN_XIN(SkillId.lua:399),app.skill.general.sanjiang.RenXin.lua:3,spell.lua:3883,Skills.lua:259 |
| 311 | 郭淮 | 4/1/1 | GCETYiJiang2013(GCETYiJiang2013) | 443【精策】新实现 | S443:JING_CE(SkillId.lua:400),app.skill.general.sanjiang.JingCe.lua:3,spell.lua:3893,Skills.lua:257 |
| 312 | 满宠 | 3/1/1 | GCETYiJiang2013(GCETYiJiang2013) | 444【峻刑】新实现 445【御策】复用 | S444:JUN_XING(SkillId.lua:401),app.skill.general.sanjiang.JunXing.lua:5,spell.lua:3902,Skills.lua:261; S445:YU_CE(SkillId.lua:402),app.skill.general.sanjiang.YuCe.lua:5,spell.lua:3913,Skills.lua:262 |
| 313 | 关平 | 4/2/1 | GCETYiJiang2013(GCETYiJiang2013) | 446【龙吟】新实现 | S446:LONG_YIN(SkillId.lua:403),app.skill.general.sanjiang.LongYin.lua:3,spell.lua:3924,Skills.lua:260 |
| 314 | 简雍 | 3/2/1 | GCETYiJiang2013(GCETYiJiang2013) | 447【巧说】新实现 448【纵适】复用 | S447:QIAO_SHUO(SkillId.lua:404),app.skill.general.sanjiang.QiaoShuo.lua:5,spell.lua:3934,Skills.lua:267; S448:ZONG_SHI_2013(SkillId.lua:405),app.skill.general.sanjiang.ZongShiSanJiang.lua:3,spell.lua:3944,Skills.lua:264 |
| 315 | 刘封 | 4/2/1 | GCETYiJiang2013(GCETYiJiang2013) | 449【陷嗣】新实现 | S449:XIAN_SI(SkillId.lua:406),app.skill.general.sanjiang.XianSi.lua:7,spell.lua:3953,Skills.lua:275 |
| 316 | 潘璋马忠 | 4/3/1 | GCETYiJiang2013(GCETYiJiang2013) | 450【夺刀】新实现 451【暗箭】新实现 | S450:DUO_DAO(SkillId.lua:407),app.skill.general.sanjiang.DuoDao.lua:3,spell.lua:3963,Skills.lua:266; S451:AN_JIAN(SkillId.lua:408),app.skill.general.sanjiang.AnJian.lua:3,spell.lua:3973,Skills.lua:265 |
| 317 | 虞翻 | 3/3/1 | GCETYiJiang2013(GCETYiJiang2013) | 452【纵玄】新实现 453【直言】新实现 | S452:ZONG_XUAN(SkillId.lua:409),app.skill.general.sanjiang.ZongXuan.lua:3,spell.lua:3982,Skills.lua:274; S453:ZHI_YAN(SkillId.lua:410),app.skill.general.sanjiang.ZhiYan.lua:3,spell.lua:3991,Skills.lua:273 |
| 318 | 朱然 | 4/3/1 | GCETYiJiang2013(GCETYiJiang2013) | 454【胆守】新实现 | S454:DAN_SHOU(SkillId.lua:411),app.skill.general.sanjiang.DanShou.lua:5,spell.lua:4001,Skills.lua:263 |
| 319 | 伏皇后 | 3/4/2 | GCETYiJiang2013(GCETYiJiang2013) | 455【惴恐】新实现 456【求援】新实现 | S455:ZHUI_KONG(SkillId.lua:412),app.skill.general.sanjiang.ZhuiKong.lua:4,spell.lua:4011,Skills.lua:272; S456:QIU_YUAN(SkillId.lua:413),app.skill.general.sanjiang.QiuYuan.lua:5,spell.lua:4020,Skills.lua:271 |
| 320 | 李儒 | 3/4/1 | GCETYiJiang2013(GCETYiJiang2013) | 750【灭计】新实现 751【绝策】复用 752【焚城】新实现 | S750:MIE_JI_NEW(SkillId.lua:576),app.skill.general.sanjiang.MieJi.lua:5,spell.lua:5163,Skills.lua:268; S751:JUE_CE_NEW(SkillId.lua:577),app.skill.general.sanjiang.JueCe.lua:4,spell.lua:5173,Skills.lua:270; S752:FEN_CHENG_NEW(SkillId.lua:578),app.skill.general.sanjiang.FenCheng.lua:4,spell.lua:5183,Skills.lua:269 |
| 321 | 曹真 | 4/1/1 | GCETYiJiang2014(GCETYiJiang2014) | 477【司敌】新实现 | S477:SI_DI(SkillId.lua:432),app.skill.general.sijiang.SiDi.lua:5,spell.lua:4151,Skills.lua:280 |
| 322 | 韩浩史涣 | 4/1/1 | GCETYiJiang2014(GCETYiJiang2014) | 478【慎断】新实现 479【勇略】新实现 | S478:SHEN_DUAN(SkillId.lua:433),app.skill.general.sijiang.ShenDuan.lua:5,spell.lua:4161,Skills.lua:282; S479:YONG_LUE(SkillId.lua:434),app.skill.general.sijiang.YongLue.lua:3,spell.lua:4171,Skills.lua:283 |
| 323 | 陈群 | 3/1/1 | GCETYiJiang2014(GCETYiJiang2014) | 480【品第】新实现 481【法恩】复用 | S480:PING_DI(SkillId.lua:435),app.skill.general.sijiang.PingDi.lua:6,spell.lua:4180,Skills.lua:287; S481:FA_EN(SkillId.lua:436),app.skill.general.sijiang.FaEn.lua:3,spell.lua:4190,Skills.lua:286 |
| 324 | 吴懿 | 4/2/1 | GCETYiJiang2014(GCETYiJiang2014) | 482【奔袭】新实现 | S482:BEN_XI(SkillId.lua:437),app.skill.general.yijiang.BenXi.lua:5,spell.lua:4199,Skills.lua:218 |
| 325 | 周仓 | 4/2/1 | GCETYiJiang2014(GCETYiJiang2014) | 483【忠勇】新实现 | S483:ZHONG_YONG(SkillId.lua:438),app.skill.general.sijiang.ZhongYong.lua:5,spell.lua:4209,Skills.lua:281 |
| 326 | 张松 | 3/2/1 | GCETYiJiang2014(GCETYiJiang2014) | 484【强识】复用 485【献图】新实现 | S484:QIANG_ZHI(SkillId.lua:439),app.skill.general.yijiang.QiangZhi.lua:4,spell.lua:4220,Skills.lua:219; S485:XIAN_TU(SkillId.lua:440),app.skill.general.yijiang.XianTu.lua:4,spell.lua:4230,Skills.lua:220 |
| 327 | 孙鲁班 | 3/3/2 | GCETYiJiang2014(GCETYiJiang2014) | 486【谮毁】新实现 487【骄矜】新实现 | S486:ZEN_HUI(SkillId.lua:441),app.skill.general.sijiang.ZenHui.lua:5,spell.lua:4240,Skills.lua:276; S487:JIAO_JIN(SkillId.lua:442),app.skill.general.sijiang.JiaoJin.lua:3,spell.lua:4251,Skills.lua:277 |
| 328 | 朱桓 | 4/3/1 | GCETYiJiang2014(GCETYiJiang2014) | 396【奋励】新实现 397【平寇】新实现 | S396:FEN_LI(SkillId.lua:353),app.skill.general.sijiang.FenLi.lua:3,spell.lua:3555,Skills.lua:285; S397:PING_KOU(SkillId.lua:354),app.skill.general.sijiang.PingKou.lua:3,spell.lua:3565,Skills.lua:284 |
| 329 | 顾雍 | 3/3/1 | GCETYiJiang2014(GCETYiJiang2014) | 489【慎行】新实现 490【秉壹】新实现 | S489:SHEN_XING(SkillId.lua:444),app.skill.general.sijiang.ShenXing.lua:3,spell.lua:4271,Skills.lua:278; S490:BING_YI(SkillId.lua:445),app.skill.general.sijiang.BingYi.lua:4,spell.lua:4281,Skills.lua:279 |
| 330 | 沮授 | 3/4/1 | GCETYiJiang2014(GCETYiJiang2014) | 491【渐营】新实现 492【矢北】新实现 | S491:JIAN_YING(SkillId.lua:446),app.skill.general.yijiang.JianYing.lua:3,spell.lua:4291,Skills.lua:223; S492:SHI_BEI(SkillId.lua:447),app.skill.general.yijiang.ShiBei.lua:3,spell.lua:4300,Skills.lua:224 |
| 331 | 蔡夫人 | 3/4/2 | GCETYiJiang2014(GCETYiJiang2014) | 493【窃听】新实现 494【献州】新实现 | S493:QIE_TING(SkillId.lua:448),app.skill.general.yijiang.QieTing.lua:4,spell.lua:4309,Skills.lua:221; S494:XIAN_ZHOU(SkillId.lua:449),app.skill.general.yijiang.XianZhou.lua:6,spell.lua:4319,Skills.lua:222 |
| 332 | 曹叡 | 3/1/1 | GCETYiJiang2015(GCETYiJiang2015) | 730【恢拓】复用 731【明鉴】新实现 732【兴衰】复用 | S730:HUI_TUO(SkillId.lua:470),app.skill.general.wujiang.HuiTuo.lua:4,spell.lua:4983,Skills.lua:293; S731:MING_JIAN(SkillId.lua:471),app.skill.general.wujiang.MingJian.lua:4,spell.lua:4993,Skills.lua:294; S732:XING_SHUAI(SkillId.lua:472),app.skill.general.wujiang.XingShuai.lua:3,spell.lua:5003,Skills.lua:295 |
| 333 | 曹休 | 4/1/1 | GCETYiJiang2015(GCETYiJiang2015) | 760【千驹】复用 761【倾袭】新实现 | S760:QIAN_JU(SkillId.lua:488),app.skill.general.wujiang.QianJu.lua:4,spell.lua:5222,Skills.lua:291; S761:QING_XI(SkillId.lua:489),app.skill.general.wujiang.QingXi.lua:4,spell.lua:5231,Skills.lua:292 |
| 334 | 钟繇 | 3/1/1 | GCETYiJiang2015(GCETYiJiang2015) | 734【活墨】新实现 735【佐定】复用 | S734:HUO_MO(SkillId.lua:473),app.skill.general.yijiang.HuoMo.lua:5,spell.lua:5013,Skills.lua:231; S735:ZUO_DING(SkillId.lua:474),app.skill.general.yijiang.ZuoDing.lua:4,spell.lua:5023,Skills.lua:232 |
| 335 | 刘谌 | 4/2/1 | GCETYiJiang2015(GCETYiJiang2015) | 736【战绝】新实现 737【勤王】新实现 | S736:ZHAN_JUE(SkillId.lua:475),app.skill.general.yijiang.ZhanJue.lua:5,spell.lua:5033,Skills.lua:233; S737:QIN_WANG(SkillId.lua:476),app.skill.general.yijiang.QinWang.lua:7,spell.lua:5043,Skills.lua:234 |
| 336 | 夏侯氏 | 3/2/2 | GCETYiJiang2015(GCETYiJiang2015) | 738【樵拾】新实现 739【燕语】新实现 | S738:QIAO_SHI(SkillId.lua:477),app.skill.general.wujiang.QiaoShi.lua:3,spell.lua:5054,Skills.lua:288; S739:YAN_YU(SkillId.lua:478),app.skill.general.wujiang.YanYu.lua:5,spell.lua:5064,Skills.lua:289 |
| 337 | 张嶷 | 4/2/1 | GCETYiJiang2015(GCETYiJiang2015) | 740【怃戎】新实现 741【矢志】新实现 | S740:WU_RONG(SkillId.lua:479),app.skill.general.yijiang.WuRong.lua:6,spell.lua:5074,Skills.lua:225; S741:SHI_ZHI(SkillId.lua:480),app.skill.general.yijiang.ShiZhi.lua:3,spell.lua:5085,Skills.lua:226 |
| 338 | 孙休 | 3/3/1 | GCETYiJiang2015(GCETYiJiang2015) | 742【宴诛】新实现 743【兴学】新实现 744【诏缚】复用 | S742:YAN_ZHU(SkillId.lua:481),app.skill.general.yijiang.YanZhu.lua:5,spell.lua:5094,Skills.lua:228; S743:XING_XUE(SkillId.lua:482),app.skill.general.yijiang.XingXue.lua:4,spell.lua:5105,Skills.lua:229; S744:ZHAO_FU(SkillId.lua:483),app.skill.general.yijiang.ZhaoFu.lua:3,spell.lua:5116,Skills.lua:230 |
| 339 | 朱治 | 4/3/1 | GCETYiJiang2015(GCETYiJiang2015) | 745【安国】新实现 | S745:AN_GUO(SkillId.lua:484),app.skill.general.wujiang.AnGuo.lua:3,spell.lua:5125,Skills.lua:296 |
| 340 | 全琮 | 4/3/1 | GCETYiJiang2015(GCETYiJiang2015) | 759【邀名】新实现 | S759:YAO_MING(SkillId.lua:584),app.skill.general.yijiang.YaoMing.lua:4,spell.lua:5212,Skills.lua:227 |
| 341 | 公孙渊 | 4/4/1 | GCETYiJiang2015(GCETYiJiang2015) | 747【怀异】新实现 | S747:HUAI_YI(SkillId.lua:485),app.skill.general.wujiang.HuaiYi.lua:5,spell.lua:5134,Skills.lua:290 |
| 342 | 郭图逄纪 | 3/4/1 | GCETYiJiang2015(GCETYiJiang2015) | 748【急攻】新实现 749【饰非】复用 | S748:JI_GONG(SkillId.lua:486),app.skill.general.yijiang.JiGong.lua:4,spell.lua:5144,Skills.lua:235; S749:SHI_FEI(SkillId.lua:487),app.skill.general.yijiang.ShiFei.lua:5,spell.lua:5153,Skills.lua:236 |

> Desc 原文逐字见 `docs/b2_pack5_official_alignment.json`（每技能含 `desc`/`descModify`/`attribute`/`deriveSkill`/`rule` 与来源表字段）；33/33 `character.exType == dianjiang.ExType`，33/33 在 887 身份集与 788 分包计划及 676 图鉴内（累计 676 图鉴将 57/676）。

## 3. 框架、单测与全量回归
- **框架**：新增 `B2P05Support`、`B2P05SkillIds`（47 新工厂；12 复用同 ID）、`B2P05SkillsA/B/C`、`B2Pack5Heroes`（`pack5All()`/`mixedPool251()`）；`GeneralSkillRegistrar` 挂 `B2P05SkillIds.register()`，`B2P04Support.putActiveAttrs` 末尾接 P05 主动技 AI（`sn_b2p2_` 前缀 + `handled`）；`GameEngine` 零改动、零 `heroId/getGeneralId`，拼点前查 `isPindianTargetProhibited`，禁杀/外挂牌/状态标记全进 `stateTrace`。
- **单测**：`./gradlew build test :m10:fatJar` 全绿，全量 **1352** 测试（1279+P05 73，≥33×2=66），failures/errors/skipped=0；79 个旧测试源文件 SHA 0 改动；新增 `B2P05TestSupport`（非测试类）+ `B2Pack5Heroes310to320Test`/`321to330Test`/`331to342Test`/`B2Pack5FrameworkPoolTest`。
- **251 池 + 160 军争牌堆 2500 局**（`withLimits(360,200)`，500×5 种子）：`finished=2500, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, aiIllegal=0`、`maxObservedRounds=311`、双跑 `traceHash/stateTrace` **5/5 全等**，聚合 SHA-256 **`ec40d012745a2729bf2ddaf03ba7cad33b5f7cacbd67a067c69aedfb88a20c87``。
- **251 池 5 种子默认 `standard5` 单局 `traceHash`**（双跑全等、5/5 自然终局）：`a28d972541c1353fb1f1786e2af5e0411fd0a07f54c27225690601c72d1e528c`、`baf7ba25fdfad6938fba5e463d3992e5616593c290a663d3e5d1546ccaae8f1a`、`8efb275bbee009548e61312778e1b443ce64a5888d014ae08f6e2684970c49d8`、`f4fe1906cd394eaa381391b21753058cdd6a9374a2642a4311254f7a6b108274`、`ad888bd1b5194ff299bb9f5f806cc2c2d1e222f38bfb1c856da81b11253dbd94`。
- **历史旧池 10/10 各 5/5 原值不变且双跑全等**：218、182、142、102、100、99、86、74、58、42；`b2Pack1TraceSha256` 恒 **`056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`**（完整 64 位逐字比对），m7/m8/m10/b20 独立 trace 恒值全不变：
  - m7TraceSha256 = `187ebc8745905b51827e3131d246c42d61ec5004bf6d7394934c84eda5b2e5aa`
  - m8TraceSha256 = `232dba525445d56d5ff2948bab5206cd587aab6222d9253e2288ea3b5db01f5b`
  - m10TraceSha256 = `ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8`
  - b20TraceSha256 = `18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`
- **实机**：大厅 6/6 MAD=0.0；m10/m8/m7/b20/b2p1 首帧 816–878ms、FPS 70.36–82.59；M2 四页（settings/activity/lottery/ops）ok=true 首帧 1351–1428ms 超 1s 如实披露；M3-3 第 26 轮反贼胜；配置恢复 `cfgRestored=true`。
- **静态与进程**：`check_core_pure.sh` PASS（764 class、0 libGDX/0 `/workspace`）；受保护 `ALL_PROTECTED.sha256` 10,782 项中不符恰原 8 个授权文件，白名单外 10,774/10,774 OK；`SettingsPage.java`=`0cb7a45e8bbb7c03bd9d1103df86bd968a718f7dfaadbc85664d1ac642d24c2f` 与四锚点未变；`MatchSetupView.java` 现行 SHA-256 `dbeeb2d95be810eee4bdae025ee677d3c70e69862be0d1f145fbb92093957487` 已登 PROGRESS.md §6；无残留 java/Xvfb/Gradle/chrome 进程。

## 4. 选将网格、按需素材与公告命中索引
- 251 池动态内框 `[110,1490]`：40/142/182/218/251/300/676/788 布局断言全部不越界且分页无遗漏（251 池 23 列×11 行，x=110.0..1490.0）；截图 `docs/shots/b2_pack5/match_grid_251_pool.png` 目视复核 251/251 真实立绘、0 首字占位。
- 按需资源：本批 0 张新拉（33/33 头像本地就绪），台账 `docs/b2_pack5_portrait_map.json`；公开线仅登记元数据不引入素材。
- 103 条公告中命中本批将名/技能名共 25 条（多为自走棋/其他玩法同名或 6.3.7 界曹冲/6.2.2 界沮授），已逐条归档于 `docs/b2_pack5_official_alignment.json` 的 `announcementMatches`。

## 5. 边界与续跑点
- 本批 P1–P4 全绿，无半批交付；按整合指令连续推进，下轮从 **B2-P06**（33 将）续跑，P26 全完后再做 M11-2～M11-5，最后出 Stage 3 整合总结。
