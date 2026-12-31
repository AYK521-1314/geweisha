# B2 第 6 包（一将 2022/2023/2025，B2-P06，33 将）验收报告

## 1. 2026 官方对齐表与三方交叉
| 项 | 结论 |
|---|---|
| 主源公告 API | `https://yjcmgg.sanguosha.com/api/list` 103 条，重拉 SHA-256 `e209d11cb2582129d5ab6d175eb2284d585e0f42078cb5851fa91ddc87030894` 不变；6.5.1 现行、6.5.2 于 12-30 04:00–09:00 维护预告 |
| 三方交叉 | datapack `character`/`dianjiang`/`spell_desc`/`general_ui.tsv` + 客户端 `SkillId.lua`/`Skills.lua`/`spell.lua`/`app.skill.general.*.lua` + 103 条公告；61 初始 SpellId 全部新注册工厂，0 复用、0 估算、0 百科补数 |
| 三方差集 | 已实装 61（本批全落地）；官网 `x.sanguosha.com/hero/{cid}.html` 实测 302→/404，不混用 OL/十周年口径 |
| 只读披露（不回改旧批次） | 6.4.4 宣公主【齐眉】【追姬】、6.3.7 诸葛尚【三顾】【轶祖】、6.4.0 裴秀【制图】【修爵】公告调整后文本与 datapack Desc 原文一致；6.5.2 无 P06 武将调整，新增运营/UI 功能仅登记披露不实现 |
| 资源三分类 | 已交接 284/284 头像本地就绪（本批 33/33 全部本地命中、按需补拉 0 张，33 个静态立绘 PNG 存在且 CRC32 与 `version.json` 一致）；仅引用未落地/在未解容器内按 `docs/b2_pack6_portrait_map.json` 登记；公开线 0 官方素材，仅登记 M6 四层包元数据 |

## 2. 逐将原文、字段来源与 Lua 行号（33 将 / 61 技能）
| cid | 将名 | hp/势/性 | exType(dj) | SpellId[技能] | Desc 来源与 Lua 行号 |
|---|---|---|---|---|---|
| 1150 | 陆凯 | 4/3/1 | GCETYiJiang2022(GCETYiJiang2022) | 1942【卜筮】新实现 1943【忠壮】新实现 | S1942:app.skill.general.online.BuShi.lua:3,spell.lua:12042; S1943:app.skill.general.online.ZhongZhuang.lua:3,spell.lua:12053 |
| 1151 | 李婉 | 3/1/2 | GCETYiJiang2022(GCETYiJiang2022) | 1944【联对】新实现 1945【别君】新实现 | S1944:app.skill.general.online.LianDui.lua:3,spell.lua:12062; S1945:app.skill.general.online.BieJun.lua:4,spell.lua:12073 |
| 1152 | 轲比能 | 4/4/1 | GCETYiJiang2022(GCETYiJiang2022) | 1961【寇旌】新实现 | S1961:app.skill.general.online.KouJing.lua:3,spell.lua:12228 |
| 1153 | 诸葛尚 | 3/2/1 | GCETYiJiang2022(GCETYiJiang2022) | 1976【三顾】新实现 1977【轶祖】新实现 | S1976:app.skill.general.liujiang.SanGu.lua:3,spell.lua:12354; S1977::0,spell.lua:12365 |
| 1154 | 武安国 | 4/4/1 | GCETYiJiang2022(GCETYiJiang2022) | 2384【叠嶂】新实现 2385【断腕】新实现 | S2384:app.skill.general.liujiang.DieZhang.lua:4,spell.lua:14126; S2385:app.skill.general.liujiang.DuanWan.lua:3,spell.lua:14138 |
| 1155 | 韩龙 | 4/1/1 | GCETYiJiang2022(GCETYiJiang2022) | 2386【独往】新实现 2387【刺北】新实现 | S2386:app.skill.general.liujiang.DuWang.lua:3,spell.lua:14148; S2387:app.skill.general.liujiang.CiBei.lua:3,spell.lua:14158 |
| 1156 | 苏飞 | 4/3/1 | GCETYiJiang2022(GCETYiJiang2022) | 2541【数荐】新实现 | S2541:app.skill.general.online.ShuJian.lua:3,spell.lua:15664 |
| 1157 | 谯周 | 3/2/1 | GCETYiJiang2022(GCETYiJiang2022) | 2546【识命】新实现 2547【将息】新实现 | S2546:app.skill.general.liujiang.ShiMing.lua:3,spell.lua:15713; S2547:app.skill.general.liujiang.JiangXi.lua:3,spell.lua:15724 |
| 1158 | 孙礼 | 4/1/1 | GCETYiJiang2023(GCETYiJiang2023) | 2553【伉厉】新实现 | S2553:app.skill.general.yijiang.KangLi.lua:3,spell.lua:15783 |
| 1159 | 陈式 | 4/2/1 | GCETYiJiang2023(GCETYiJiang2023) | 2552【擎北】新实现 | S2552:app.skill.general.yijiang.QingBei.lua:3,spell.lua:15773 |
| 1171 | 费曜 | 4/1/1 | GCETYiJiang2023(GCETYiJiang2023) | 2554【镇锋】新实现 | S2554:app.skill.general.yijiang.ZhenFeng.lua:3,spell.lua:15794 |
| 1172 | 夏侯楙 | 4/1/1 | GCETYiJiang2023(GCETYiJiang2023) | 2550【统围】新实现 2551【蹙国】新实现 | S2550:app.skill.general.yijiang.TongWei.lua:3,spell.lua:15753; S2551:app.skill.general.yijiang.CuGuo.lua:3,spell.lua:15763 |
| 1690 | 徐琨 | 4/3/1 | GCETYiJiang2023(GCETYiJiang2023) | 2673【筏铸】新实现 | S2673:app.skill.general.qijiang.FaZhu.lua:3,spell.lua:16959 |
| 1691 | 司马孚 | 3/1/1 | GCETYiJiang2023(GCETYiJiang2023) | 2681【备预】新实现 2682【督持】新实现 | S2681:app.skill.general.qijiang.BeiYu.lua:3,spell.lua:17047; S2682:app.skill.NormalAskSkill.lua:3,spell.lua:17058 |
| 1692 | 令狐愚 | 4/1/1 | GCETYiJiang2023(GCETYiJiang2023) | 2691【蓄志】新实现 | S2691:app.skill.general.qijiang.XuZhi.lua:4,spell.lua:17168 |
| 1693 | 宣公主 | 4/1/2 | GCETYiJiang2023(GCETYiJiang2023) | 2742【齐眉】新实现 2743【追姬】新实现 | S2742:app.skill.general.qijiang.QiMei.lua:3,spell.lua:17684; S2743:app.skill.general.qijiang.ZhuiJi.lua:3,spell.lua:17695 |
| 1694 | 奇巧马钧 | 3/1/1 | GCETYiJiang2023(GCETYiJiang2023) | 2762【余料】新实现 2763【奇巧】新实现 2764【研械】新实现 | S2762:app.skill.general.bajiang.YuLiao.lua:3,spell.lua:17922; S2763:app.skill.general.bajiang.QiQiao.lua:3,spell.lua:17934; S2764:app.skill.general.bajiang.YanXie.lua:3,spell.lua:17945 |
| 1695 | 传械马钧 | 3/1/1 | GCETYiJiang2023(GCETYiJiang2023) | 2765【传械】新实现 2766【巧思】新实现 | S2765:app.skill.general.bajiang.ChuanXie.lua:3,spell.lua:17956; S2766:app.skill.general.bajiang.QiaoSi.lua:3,spell.lua:17967 |
| 1696 | 马钧 | 3/1/1 | GCETYiJiang2023(GCETYiJiang2023) | 2767【工巧】新实现 2768【精益】新实现 | S2767:app.skill.general.bajiang.GongQiao.lua:3,spell.lua:17978; S2768:app.skill.general.bajiang.JingYi.lua:4,spell.lua:17989 |
| 1697 | 修爵裴秀 | 3/4/1 | GCETYiJiang2023(GCETYiJiang2023) | 2791【制图】新实现 2792【修爵】新实现 | S2791:app.skill.general.online.XiuJueZhiTu.lua:3,spell.lua:30575; S2792:app.skill.general.online.XiuJue.lua:3,spell.lua:30584 |
| 1698 | 裴秀 | 3/4/1 | GCETYiJiang2023(GCETYiJiang2023) | 2793【制图】新实现 2794【复爵】新实现 | S2793:app.skill.general.online.FuJueZhiTu.lua:3,spell.lua:30594; S2794:app.skill.general.online.FuJue.lua:4,spell.lua:30604 |
| 1721 | 怀刃伍孚 | 3/4/1 | GCETYiJiang2025(GCETYiJiang2025) | 2862【怀刃】新实现 2863【斥贼】新实现 | S2862:app.skill.general.jiujiang.HuaiRen.lua:3,spell.lua:31481; S2863:app.skill.general.jiujiang.ChiZei.lua:4,spell.lua:31492 |
| 1722 | 张燕 | 4/4/1 | GCETYiJiang2025(GCETYiJiang2025) | 2871【趫掠】新实现 2872【悍捷】新实现 | S2871:app.skill.general.jiujiang.QiaoLve.lua:3,spell.lua:31596; S2872:app.skill.general.jiujiang.HanJie.lua:3,spell.lua:31608 |
| 1724 | 伍孚 | 3/4/1 | GCETYiJiang2025(GCETYiJiang2025) | 2864【忠锷】新实现 2865【绝忾】新实现 | S2864:app.skill.general.jiujiang.ZhongE.lua:4,spell.lua:31504; S2865:app.skill.general.jiujiang.JueKai.lua:3,spell.lua:31516 |
| 1725 | 张奂 | 4/4/1 | GCETYiJiang2025(GCETYiJiang2025) | 3708【义拒】新实现 3709【戍国】新实现 | S3708:app.skill.general.jiujiang.YiJu.lua:4,spell.lua:31870; S3709:app.skill.general.jiujiang.ShuGuo.lua:4,spell.lua:31881 |
| 1726 | SP蒲元 | 4/2/1 | GCETYiJiang2025(GCETYiJiang2025) | 3508【辨材】新实现 3509【淬刃】新实现 3510【神锋】新实现 | S3508:app.skill.general.fightlord.BianCai.lua:4,spell.lua:32742; S3509:app.skill.general.fightlord.CuiRen.lua:3,spell.lua:32753; S3510:app.skill.general.fightlord.ShenFeng.lua:3,spell.lua:32764 |
| 1727 | SP蒲元 | 3/2/1 | GCETYiJiang2025(GCETYiJiang2025) | 3511【唤灵】新实现 3512【神锻】新实现 | S3511:app.skill.general.fightlord.HuanLing.lua:3,spell.lua:32775; S3512:app.skill.general.fightlord.ShenDuan.lua:4,spell.lua:32786 |
| 1729 | 荀勖 | 3/1/1 | GCETYiJiang2025(GCETYiJiang2025) | 3600【笛音】新实现 3601【博洽】新实现 | S3600:app.skill.general.online.DiYin.lua:4,spell.lua:35118; S3601:app.skill.general.online.BoQia.lua:3,spell.lua:35129 |
| 1730 | 勘律荀勖 | 3/1/1 | GCETYiJiang2025(GCETYiJiang2025) | 3602【勘律】新实现 3603【慎微】新实现 | S3602:app.skill.general.online.KanLv.lua:3,spell.lua:35141; S3603:app.skill.general.online.ShenWeiTwo.lua:3,spell.lua:35153 |
| 1732 | 于毒 | 5/4/1 | GCETYiJiang2025(GCETYiJiang2025) | 3950【坚垒】新实现 3951【踞峙】新实现 | S3950:app.skill.general.yijiang.JianLei.lua:3,spell.lua:37162; S3951:app.skill.general.yijiang.JuZhi.lua:11,spell.lua:37174 |
| 1733 | 于毒二号 | 4/4/1 | GCETYiJiang2025(GCETYiJiang2025) | 3952【攻郡】新实现 3953【筑寨】新实现 | S3952:app.skill.general.yijiang.GongJun.lua:4,spell.lua:37185; S3953:app.skill.general.yijiang.ZhuZhai.lua:3,spell.lua:37197 |
| 1734 | 舒劭一号 | 4/4/1 | GCETYiJiang2025(GCETYiJiang2025) | 3984【竞殉】新实现 3985【荫嗣】新实现 | S3984:app.skill.NormalAskSkill.lua:3,spell.lua:37697; S3985:app.skill.general.yijiang.YinSi.lua:3,spell.lua:37708 |
| 1735 | 舒劭二号 | 4/4/1 | GCETYiJiang2025(GCETYiJiang2025) | 3986【竞殉】新实现 3987【赈民】新实现 | S3986:app.skill.general.yijiang.JingXun.lua:4,spell.lua:37207; S3987:app.skill.general.yijiang.ZhenMin.lua:3,spell.lua:37218 |

> Desc 原文逐字见 `docs/b2_p06_official_alignment.json`（每技能含 `desc`/`descModify`/`attribute`/`deriveSkill`/`rule` 与 Lua Class 行号）；33/33 `character.exType == dianjiang.ExType`，33/33 在 887 身份集与 788 分包计划内，其中 23/33 在 676 图鉴内；P01–P06 累计去重覆盖 676 图鉴 cid 82/676（按各包 cid 并集重算，含 B2Pack1 王朗 508/刘徽 565，更正 P05 报告 57 漏计该 2 cid 的旧口径）。

## 3. 框架、单测与全量回归
- **框架**：新增 `B2P06Support`、`B2P06SkillIds`（61 新工厂，与 P01–P05 零重叠）、`B2P06SkillsA/B/C/D`、`ai/B2Pack6Heroes`（`pack6All()`/`mixedPool284()`）；`GeneralSkillRegistrar` 挂 `B2P06SkillIds.register()`，`B2P04Support.putActiveAttrs` 末尾接 P06 主动技 AI（`sn_b2p2_` 前缀 + `handled`）；`GameEngine` 零改动、零 `heroId/getGeneralId`；`B2P06Support.dyingSeat` 兼容栈结算（`dyingSeatId=-1` 时取 target/actor）与传统 DYING 两种模式。开发期修 4 处真实缺陷：`BeiYuSkill` 花色枚举 `SPADES→SPADE`、`HuanLingSkill` 补 `handled`、`YuLiaoSkill` 濒死处理改为外挂牌入弃牌堆+摸1避免非出牌阶段 `recastCard` 抛异常、`ChiZeiSkill` 拼点前预检双方手牌与禁拼点。
- **单测**：`./gradlew build test :m10:fatJar` 全绿，全量 **1425** 测试（1352+P06 73，≥33×2=66），failures/errors/skipped=0；83 个旧测试源文件 SHA 0 改动；新增 `B2P06TestSupport`（非测试类）+ `B2Pack6Heroes1150to1172Test`/`1690to1698Test`/`1721to1735Test`/`B2Pack6FrameworkPoolTest`。
- **284 池 + 160 军争牌堆 2500 局**（`withLimits(360,200)`，500×5 种子）：`finished=2499, exception=0, maxRoundsExceeded=1, maxStepsExceeded=0, aiIllegal=2`、`maxObservedRounds=361`，双跑 `traceHash/stateTrace` **5/5 全等**，聚合 SHA-256 **`9b6f499ced657c90a2a461f15cc4285569237f5e49a473497a2bde7c202ba4ef`**。
- **长尾如实披露（与 P06 技能零因果）**：`seed=20263282` 触发 `MAX_ROUNDS_EXCEEDED`（361>360）；该局 P06 唯一在场武将轲比能第 2 轮已阵亡，361 轮僵局由旧将神华佗（343）/张郃（122）/全琮（759）/界朱然（1407）的摸牌与判定拉锯造成。`seed=100935` 出现 `aiIllegal=2`（`CARD_GAINED`/`CARD_LOST` 嵌套触发上限）；该局 5 将全部来自 251 池，纯 251 池按同顺序对照复现**完全一致的 traceHash `4e712285f9583d0e49d3d263be5c457cfa1cdb940f82bed4626eacde9eb7a80b` 与 aiIllegal=2**，证明非 P06 引入；按不回改旧技能/引擎约定如实披露。
- **284 池 5 种子默认 `standard5` 单局 `traceHash`**（双跑全等、5/5 自然终局）：`3d72d4ca2f2a897af40fa9447cde42043b4eec89804c906b650ab35ffc29307c`、`5b6286aac5d051d5ff7d95698a1ebe5003ff25d0f782747cf9e6853072637770`、`685753fbea1394e73b9500311d708f64497a762cd278a254c4bd9e08d4222b27`、`7ceba25d72cdc669dcf13a4d06a894210016ffddef88a5118d87f4e2e598fa8f`、`1e7d2aec34d8d5f053b6ccce99519886151c2ca8e5474e5da1c9cb88616e9461`。
- **历史旧池 10/10 各 5/5 原值不变且双跑全等**：218、182、142、102、100、99、86、74、58、42（与 P05 原哈希逐字一致）；`b2Pack1TraceSha256` 恒 **`056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`**，m7/m8/m10/b20 独立 trace 恒值全不变：
  - m7TraceSha256 = `187ebc8745905b51827e3131d246c42d61ec5004bf6d7394934c84eda5b2e5aa`
  - m8TraceSha256 = `232dba525445d56d5ff2948bab5206cd587aab6222d9253e2288ea3b5db01f5b`
  - m10TraceSha256 = `ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8`
  - b20TraceSha256 = `18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`
- **实机**：大厅 6/6 MAD=0.0；m10/m8/m7/b20/b2p1 各页 `ok=true` 且 avgFps≥55（72.9–82.0），首帧 790–1022ms，其中 `b2p1_a`=853ms、`b2p1_b`=1022ms（超 1s 如实披露，同 trace 两次运行仅首帧资源加载波动）；M2 四页（settings/activity/lottery/ops）ok=true，首帧 1417–1468ms 超 1s 独立资源加载如实披露；M3-3 `ok=true winner=反贼方胜利 rounds=26 精确立绘=4 回退立绘=1`；配置恢复 `cfgRestored=true`。
- **静态与进程**：`check_core_pure.sh` PASS（833 个被检 class、0 libGDX），core `build/classes` 全量 988 个 `.class` 0 `/workspace` 字符串；受保护 `ALL_PROTECTED.sha256` 10,782 项中不符恰原 8 个授权文件，白名单外 10,774/10,774 OK；四锚点与 `SettingsPage.java`=`0cb7a45e8bbb7c03bd9d1103df86bd968a718f7dfaadbc85664d1ac642d24c2f` 未变；`MatchSetupView.java` 现行 SHA-256 `66a93da802c0dfa23cb726979d9543a9e9849c79dfac1a3527eb2f3b9b9a5a21`（接入 284 池）已登 PROGRESS.md §6；P3C `--strict` 15 个新增/修改文件强制/严重/推荐 0；无残留 java/Xvfb/Gradle/chrome 进程。

## 4. 选将网格、按需素材与公告命中索引
- 284 池动态内框 `[110,1490]`：40/142/182/218/251/284/300/676/788 布局断言全部 x=110.0、right=1490.0 不越界且分页无遗漏（284 池 26 列、pageSize=286、1 页装下；676 池 2 页、788 池 3 页）；截图 `docs/shots/b2_pack6/match_grid_284_pool.png` 已目视复核：284 格全部在框内渲染名称与立绘缩略图/默认将印图标（与 P05 一致），0 首字占位。
- 按需资源：本批 0 张新拉，33/33 头像本地就绪，台账 33 个静态立绘 PNG 全部存在且 CRC32 对齐 `version.json`，见 `docs/b2_pack6_portrait_map.json`；公开线仅登记元数据不引入素材。
- 103 条公告中命中本批将名/技能名共 23 条，已逐条归档于 `docs/b2_p06_official_alignment.json` 的 `announcementMatches`。

## 5. 边界与续跑点
- 本批 P1–P4 全部验收，无半批交付；下轮从 **B2-P07** 续跑，P26 全完后再做 M11-2～M11-5，最后出 Stage 3 整合总结。
