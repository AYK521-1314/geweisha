# B2 第 9 包（武庙/隐山之夜/文和乱武/逐鹿天下，B2-P09，31 将）验收报告

## 1. 2026 官方对齐表与三方交叉
| 项 | 结论 |
|---|---|
| 主源公告 API | `https://yjcmgg.sanguosha.com/api/list` 103 条，SHA-256 `e209d11cb2582129d5ab6d175eb2284d585e0f42078cb5851fa91ddc87030894` 不变；6.5.1 现行、6.5.2（index=0 `label=6.5.2版本`）预告 2026-12-30 04:00–09:00 维护 |
| 三方交叉 | datapack `character`/`dianjiang`/`spell_desc`/`general_ui.tsv` + 客户端 `SkillId.lua`/`Skills.lua`/`spell.lua`/按点分模块名定位的类源文件 + 103 条公告；61 个初始 SpellId **全部新注册工厂**，另注册派生新工厂 **1320 蚕食、2003 手谈**（1832 玉殒同时为 53001 初始与 1831 派生，合计新注册工厂 **65**，与 P01–P08 的 645 个零重叠、0 复用） |
| 三方差集 | 已实装 61/61 初始 SpellId + 4 派生 SpellId（1320/1832/2003 中 1832 已在初始集，去重 65）；官网 `hero/{cid}.html` 实测 302→/404，不混用 OL/十周年口径，0 估算、0 百科补数 |
| 只读披露（不回改） | 6.5.2 正文武将调整仅谋陆逊（体力 3→4/【绽炎】）与向宠（【睦阵】），均不在 P09，留 P20/P22 按 6.5.2 落地，新增运营/UI 功能不实现；本批含 GCETInvalid / GCETWuMiao / GCETYinShanZhiYu / 53001 周夷测试等未上线口径，按 `app.config.spell_desc.json` Desc 原文落地 |
| 资源三分类 | 31 将 `seat/static` 按需补拉 30 条官方 CDN PNG 覆盖 31/31 将，有 `version.json` CRC 基线 27 项整型 **27/27 全过**；4 项无基线（232/233/1986/53001）如实登记，其中 53001 周夷测试专属资源 15300101/153001 CDN 均 404，回退官方通用座椅图 `1174201.png`（无首字占位）；公开线 0 官方素材，仅登记 M6 四层包元数据与 SHA |

## 2. 逐将原文、字段来源与 Lua 行号（31 将 / 61 初始技能）
| cid | 将名 | hp/势/性 | exType(dj) | SpellId[技能] | Desc 来源与 Lua 行号 |
|---|---|---|---|---|---|
| 230 | 武诸葛亮 | 7/2/1 | GCETWuMiao(GCETWuMiao) | 520【尽瘁】新实现 521【情势】新实现 522【智哲】新实现 | S520:Skills.lua:0,spell.lua:4369,cls:0; S521:Skills.lua:0,spell.lua:4379,cls:0; S522:Skills.lua:0,spell.lua:4391,cls:0 |
| 231 | 武陆逊 | 3/3/1 | GCETWuMiao(GCETWuMiao) | 523【雄幕】新实现 524【彰才】新实现 525【儒贤】新实现 | S523:Skills.lua:0,spell.lua:4401,cls:0; S524:Skills.lua:0,spell.lua:4411,cls:0; S525:Skills.lua:0,spell.lua:4420,cls:0 |
| 232 | 武关羽 | 5/2/1 | GCETWuMiao(GCETWuMiao) | 526【绝武】新实现 527【武佑】新实现 528【义贤】新实现 | S526:Skills.lua:0,spell.lua:4429,cls:0; S527:Skills.lua:0,spell.lua:4440,cls:0; S528:Skills.lua:0,spell.lua:4451,cls:0 |
| 233 | 武皇甫嵩 | 4/4/1 | GCETWuMiao(GCETWuMiao) | 529【朝镇】新实现 530【连捷】新实现 531【将贤】新实现 | S529:Skills.lua:0,spell.lua:4462,cls:0; S530:Skills.lua:0,spell.lua:4473,cls:0; S531:Skills.lua:0,spell.lua:4484,cls:0 |
| 234 | 武陆抗 | 4/3/1 | GCETWuMiao(GCETWuMiao) | 535【审断】新实现 536【克构】新实现 537【砥贤】新实现 | S535:Skills.lua:0,spell.lua:30565,cls:0; S536:Skills.lua:0,spell.lua:30501,cls:0; S537:Skills.lua:0,spell.lua:30523,cls:0 |
| 235 | 武张飞 | 4/2/1 | GCETInvalid(GCETWuMiao) | 538【恣胜】新实现 539【显略】新实现 540【豪贤】新实现 | S538:Skills.lua:0,spell.lua:30533,cls:0; S539:Skills.lua:0,spell.lua:30544,cls:0; S540:Skills.lua:0,spell.lua:30555,cls:0 |
| 550 | 周夷 | 3/3/2 | GCETYinShanZhiYu(GCETYinShanZhiYu) | 1830【逐寇】新实现 1831【氓情】新实现 | S1830:Skills.lua:1204,spell.lua:10925,cls:2; S1831:Skills.lua:1205,spell.lua:10935,cls:2 |
| 566 | 卢弈 | 3/4/2 | GCETYinShanZhiYu(GCETYinShanZhiYu) | 2005【复学】新实现 2002【邀弈】新实现 | S2005:Skills.lua:0,spell.lua:12641,cls:0; S2002:Skills.lua:0,spell.lua:12611,cls:0 |
| 567 | 孙翎鸾 | 3/3/2 | GCETYinShanZhiYu(GCETYinShanZhiYu) | 2480【聆乐】新实现 2481【盻睇】新实现 | S2480:Skills.lua:0,spell.lua:15090,cls:0; S2481:Skills.lua:0,spell.lua:15099,cls:0 |
| 568 | 曹轶 | 4/1/2 | GCETYinShanZhiYu(GCETYinShanZhiYu) | 2561【蜜饴】新实现 2562【寅君】新实现 | S2561:Skills.lua:0,spell.lua:15872,cls:0; S2562:Skills.lua:0,spell.lua:15882,cls:0 |
| 581 | 庞凤衣 | 3/2/2 | GCETYinShanZhiYu(GCETYinShanZhiYu) | 2756【异瞳】新实现 2757【醅酿】新实现 | S2756:Skills.lua:0,spell.lua:17855,cls:0; S2757:Skills.lua:0,spell.lua:17866,cls:0 |
| 582 | 郭缇萦 | 3/1/2 | GCETYinShanZhiYu(GCETYinShanZhiYu) | 3740【堪舆】新实现 3741【谪厄】新实现 | S3740:Skills.lua:0,spell.lua:32336,cls:0; S3741:Skills.lua:0,spell.lua:32347,cls:0 |
| 583 | 刘盼兮 | 4/2/2 | GCETYinShanZhiYu(GCETYinShanZhiYu) | 3943【寻香】新实现 3944【制肴】新实现 | S3943:Skills.lua:0,spell.lua:36659,cls:0; S3944:Skills.lua:0,spell.lua:36670,cls:0 |
| 600 | 李傕 | 6/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 819【狼袭】新实现 820【亦算】新实现 | S819:Skills.lua:766,spell.lua:5665,cls:3; S820:Skills.lua:767,spell.lua:5675,cls:2 |
| 601 | 郭汜 | 4/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 821【贪狈】新实现 822【伺盗】新实现 | S821:Skills.lua:768,spell.lua:5685,cls:3; S822:Skills.lua:769,spell.lua:5695,cls:3 |
| 602 | 樊稠 | 4/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 823【兴乱】新实现 | S823:Skills.lua:770,spell.lua:5705,cls:2 |
| 603 | 张济 | 4/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 824【掠命】新实现 825【屯军】新实现 | S824:Skills.lua:773,spell.lua:5714,cls:4; S825:Skills.lua:774,spell.lua:5724,cls:3 |
| 604 | 梁兴 | 4/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 834【掳掠】新实现 835【追袭】新实现 | S834:Skills.lua:979,spell.lua:5812,cls:2; S835:Skills.lua:980,spell.lua:5822,cls:2 |
| 605 | 唐姬 | 3/4/2 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 836【抗歌】新实现 837【节烈】新实现 | S836:Skills.lua:981,spell.lua:5831,cls:2; S837:Skills.lua:982,spell.lua:5842,cls:2 |
| 607 | 段煨 | 4/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 840【狼灭】新实现 | S840:Skills.lua:1029,spell.lua:5872,cls:2 |
| 608 | 张横 | 8/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 841【粮绝】新实现 842【挡灾】新实现 | S841:Skills.lua:1030,spell.lua:5884,cls:2; S842:Skills.lua:1031,spell.lua:5893,cls:2 |
| 610 | 牛辅 | 7/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 1957【宵袭】新实现 1958【熊扰】新实现 | S1957:Skills.lua:0,spell.lua:12191,cls:0; S1958:Skills.lua:0,spell.lua:12201,cls:0 |
| 611 | 董翓 | 4/4/2 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 2454【狡黠】新实现 2455【狐魅】新实现 | S2454:Skills.lua:0,spell.lua:14835,cls:0; S2455:Skills.lua:0,spell.lua:14844,cls:0 |
| 700 | 张恭 | 3/1/1 | GCETZhuLuTianXia(GCETZhuLuTianXia) | 2881【遣信】新实现 2882【镇行】新实现 | S2881:Skills.lua:0,spell.lua:8369,cls:0; S2882:Skills.lua:0,spell.lua:8381,cls:0 |
| 701 | 吕凯 | 3/2/1 | GCETZhuLuTianXia(GCETZhuLuTianXia) | 1314【图南】新实现 2705【闭境】新实现 | S1314:Skills.lua:820,spell.lua:8393,cls:3; S2705:Skills.lua:0,spell.lua:17281,cls:0 |
| 702 | 卫温诸葛直 | 4/3/1 | GCETZhuLuTianXia(GCETZhuLuTianXia) | 1316【浮海】新实现 | S1316:Skills.lua:822,spell.lua:8415,cls:3 |
| 703 | 卑弥呼 | 3/4/2 | GCETZhuLuTianXia(GCETZhuLuTianXia) | 1317【纵傀】新实现 1318【骨疽】新实现 1319【拜假】新实现 | S1317:Skills.lua:823,spell.lua:8426,cls:3; S1318:Skills.lua:824,spell.lua:8436,cls:2; S1319:Skills.lua:825,spell.lua:8445,cls:2 |
| 707 | 张恭一号 | 3/1/1 | GCETInvalid(GCETZhuLuTianXia) | 2879【遣信】新实现 2880【镇行】新实现 | S2879:Skills.lua:0,spell.lua:8345,cls:0; S2880:Skills.lua:0,spell.lua:8357,cls:0 |
| 708 | 张恭二号 | 3/1/1 | GCETInvalid(GCETZhuLuTianXia) | 2881【遣信】新实现 2882【镇行】新实现 | S2881:Skills.lua:0,spell.lua:8369,cls:0; S2882:Skills.lua:0,spell.lua:8381,cls:0 |
| 1986 | 李傕郭汜 | 4/4/1 | GCETWenHeLuanWu(GCETWenHeLuanWu) | 2625【凶算】新实现 | S2625:Skills.lua:0,spell.lua:16459,cls:0 |
| 53001 | 周夷 | 4/3/2 | GCETYinShanZhiYu(GCETYinShanZhiYu) | 1830【逐寇】新实现 4100【氓情】新实现 1832【玉殒】新实现 | S1830:Skills.lua:1204,spell.lua:10925,cls:2; S4100:Skills.lua:1206,spell.lua:10944,cls:2; S1832:Skills.lua:1207,spell.lua:10953,cls:2 |

> Desc 原文逐字见 `docs/b2_p09_official_alignment.json`（含 `attribute`/`deriveSkill`/`rule`/`luaModule`/`luaClassFile`）；31/31 `character.exType == dianjiang.ExType`，31/31 在 887 身份集与 788 分包计划内，28/31 在 676 图鉴内（按与 `in676` 同源的 cid 集合口径，P01–P09 累计去重覆盖 **166/676** = P01–P08 138 + 本批净增 28）。行号口径：按 `data/lua_src/lua/<点分模块名>.lua` 实文件 `class(...)` 行号解析，`cls` **24/66** 非 0、`Skills.lua` **24/66** 非 0（武庙/体验等技能客户端未落 Skills.lua 映射），`spell.lua` **66/66** 非 0。

## 3. 框架、单测与全量回归
- **框架与纯净度**：新增 `B2P09Support`、`B2P09SkillIds`（63 初始新 + `DERIVED_NEW_FACTORIES` 1320/2003，0 复用）、`B2P09SkillsA/B/C/D`、`ai/B2Pack9Heroes`（`pack9All()` 31、`mixedPool379()` = `mixedPool348()` + `pack9All()` = 379）；`GeneralSkillRegistrar` 挂 `B2P09SkillIds.register()`，`B2P04Support.putActiveAttrs` 末尾接 P09 主动技 AI，`MatchSetupView.draftPool()` 追加 `pack9All()`（沿用 8 列×6 行大格滚动网格）。`GameEngine.java` 相对 P08 完成快照 SHA-256 完全一致（`1c0b61a6258dfcc66f079a8959865b918639930cc78fd498b7b74608dbc3e18a`，0 字节改动），代码零 `heroId/getGeneralId` 分支。
- **主动技 AI 与守门**：12 个 `ACTIVE_SKILL` 技能全部以 `sn_b2p2_` 前缀动作驱动且 `onTrigger` 写 `handled=true`；其余为阶段/时机触发技。`B2P09Support` 复用 P08 的 SkillEngine 牌堆回收/防囤牌守门与 safeDamage/safeLoseHp/safeDraw/safeHeal，且仅在本批技能触发的牌局安装；`XiaoXiSkill(1957)` 减体力上限前夹紧至至少 1，`LiangJueSkill(841)` 仅响应黑色装备/延时锦囊进出判定区或装备区，避免嵌套帧异常。
- **单测与回归**：`./gradlew build test :m10:fatJar --offline` 全绿，全量 **1633** 测试（1564+P09 **69**，≥31×2=62；分布 18+16+21+14 + 框架 4 合 69），failures/errors/skipped=0；相对 P08 完成快照内 **98** 个旧 `*Test.java` 逐一比对 SHA **0 改动**（当前共 103 个 `*Test.java`，另新增非测试夹具 `B2P09TestSupport.java`）。69 项单测首轮暴露 7 个失败，已全部修复：测试侧修 `sn_opt:b2p2_` 前缀与 CONFIRM 哨兵、Card 引用相等断言、 baggy 触发前置（审断手牌、狐魅伤害记录、蚕食派生授予）、粮绝改传黑色装备；实现侧修伺盗无手牌锚点、粮绝限定装备/判定区、宵袭上限夹紧。
- **379 池 + 160 军争牌堆 2500 局**（`withLimits(360,200)`，5 种子基各 500、步长 13，先跑 10 旧池对照再跑新池，独立 JVM 进程）：实测 `poolSize=379, finished=2500, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, aiIllegal=0`, `maxObservedRounds=319`，双跑 `traceHash/stateTrace` **5/5 全等**，聚合 SHA-256 **`875dd868a5d1c0d631f4bcb6e44a645e70431fad6f2f57231fd84740106a3f3b`**。首轮压测 15 个异常均由 1957 宵袭减上限至 0 触发 `IllegalArgumentException`，夹紧后复测 **2500/2500 自然终局、0 异常、0 超限、0 AI 非法**。
- **379 池 5 种子默认 `standard5` 单局 `traceHash`**（双跑全等、5/5 自然终局 `singlesDefaultFinished=true`）：`49df5e6537240e7c00a4d3ebd3029d990172fac949bcb728c30f758ca25c8f92`、`e69943c9ffad1d24ca46c44fe8fcb9da81ca4a4c6d1134eb5ca42a49a2337f86`、`53cd5c4a48f7942241f3445f36cffcaedd08329fb24f69e42089d156b1c358cd`、`62bbeb21eca44ec2aa8b563bdbc64e8f5f2a012315c89c2d3d1ae2ddbd9c4812`、`d83ec46bcc265e6a5bd992ccd3f5414d90b65a3c8d6c53846a8650220a089d53`。
- **历史旧池 10/10 各 5/5 原值不变且双跑全等**：218、182、142、102、100、99、86、74、58、42（与 P08 原哈希逐字一致）；`b2Pack1TraceSha256` 恒完整 64 位 `056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`，m7/m8/m10/b20 独立 trace 恒值全不变：
  - m7TraceSha256 = `187ebc8745905b51827e3131d246c42d61ec5004bf6d7394934c84eda5b2e5aa`
  - m8TraceSha256 = `232dba525445d56d5ff2948bab5206cd587aab6222d9253e2288ea3b5db01f5b`
  - m10TraceSha256 = `ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8`
  - b20TraceSha256 = `18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`
- **实机**：大厅 6/6 MAD=0.0；m10/m8/m7/b20/b2p1_a/b2p1_b 各页 `ok=true`，首帧 823–983ms（m10=925、m8=834、m7=823、b20=831、b2p1_a=905、b2p1_b=983ms，**均 <1s**），avgFps 62.38–80.25（均 ≥55）；M3-3 `M33-AUTO-RESULT] ok=true winner=反贼方胜利 rounds=26 精确立绘=4 回退立绘=1`；配置恢复 `cfgRestored=true`。**披露超 1s**：仅 M2 四页 settings/activity/lottery/ops 首帧 1339–1374ms（分别 1374/1365/1339/1367ms），全部 `ok=true`，属独立资源加载波动。
- **静态与进程**：`check_core_pure.sh` PASS（1052 个被检 class、0 libGDX），core `build/classes` 全量 1052 个 `.class` 0 `/workspace` 字符串；受保护 `ALL_PROTECTED.sha256` 10,782 项中不符恰 **9** 个授权文件（原 8 个 + 选将滚动授权 `MatchGameApp.java`），白名单外 10,773/10,773 OK；四锚点（`data/sk_b1.json` `92176ab6…`、`data/sk_heads.tsv` `e1c75778…`、`data/skills.tsv` `39f2441a…`、`data/version.json` `f5042458…`）与 `SettingsPage.java`=`0cb7a45e8bbb7c03bd9d1103df86bd968a718f7dfaadbc85664d1ac642d24c2f` 未变；`MatchSetupView.java` 现行 SHA-256 `9feab3c3ac594ca37f1e9a06807f4c4346927d8d0a6fbec4045eaf06cffe2236`（379 池大格滚动），`MatchGameApp.java` 现行 SHA-256 `63d680b4f7bb800fa38c4575f04bbb3985b7fa0085a64cff0c40416c89206fea`（滚轮/拖拽输入层），均已登 PROGRESS.md §6；P3C `--strict` 14 个核心新增/修改文件与 2 个游戏视图修改方法的新增/修改方法强制/严重/推荐 0（`MatchGameApp.tickAuto` 既有推荐级方法行数提示 1 项）；快照前 Gradle 守护停止且 0 活跃残留进程。

## 4. 选将网格、按需素材与公告命中索引
- 选将网格沿用用户要求的 8 列 × 6 行大格（167.25×80）+ 滚轮/拖拽/方向键/▲▼按行滚动：11 个池规模样本断言全部 x=110.0、right=1490.0、bottom=624.0 不越界且分页/滚动上界无遗漏（379 池 8 列、每屏 48 将、8 页、最大顶部行 42；788 池 17 页、最大顶部行 93）；顶部与滚动后截图 `docs/shots/b2_pack9/match_grid_379_pool_scroll.png`、`match_grid_379_pool_scrolled.png` 已目视复核：大格清晰显示头像、姓名、势力与体力，提示「已联动 379 将 · 滚轮/拖动上下浏览 · 显示第 1-6 行 / 共 48 行」，底部不碰操作按钮，0 首字占位。
- 按需资源与台账：补拉 30 条官方 CDN PNG 覆盖 31/31 将，27 项 CRC 基线整型全过，4 项无基线（含 53001 回退官方通用座椅图）如实登记，逐文件 SHA-256、来源、作者与授权字段归档 `docs/b2_pack9_portrait_map.json`；公开线仅登记元数据不引入素材。
- 103 条公告中命中本批将名/技能名共 26 条（含泛称词命中，索引与匹配词逐条可查），已归档 `docs/b2_p09_official_alignment.json` 的 `announcementMatches`。

## 5. 边界与续跑点
- 本批 P1–P4 全部验收，无半批交付；完成快照 `handover_dist_m25/handover_b2_p09_done_20261230.zip`（附 `.sha256`，SHA 记入包外 `.ai-memory/handoff.md`）。下轮发「继续」从 **B2-P10** 整批续跑，P26 全完后再做 M11-2～M11-5，最后出 `docs/b2_m11_full_summary.md`（≤120 行）。
