# B2 第 8 包（天相/七杀/线上/逐鹿天下/风，B2-P08，31 将）验收报告

## 1. 2026 官方对齐表与三方交叉
| 项 | 结论 |
|---|---|
| 主源公告 API | `https://yjcmgg.sanguosha.com/api/list` 103 条，重拉 SHA-256 `e209d11cb2582129d5ab6d175eb2284d585e0f42078cb5851fa91ddc87030894` 不变；6.5.1 现行、6.5.2（index=0 `label=6.5.2版本`）预告 2026-12-30 04:00–09:00 维护 |
| 三方交叉 | datapack `character`/`dianjiang`/`spell_desc`/`general_ui.tsv` + 客户端 `SkillId.lua`/`Skills.lua`/`spell.lua`/按点分模块名定位的类源文件 + 103 条公告；61 个初始 SpellId 中 **60 个初始新工厂 + 1 个同 ID 精确复用**（70 马术），另注册派生新工厂 **385 镇南、1418 当先、2103 短兵**，合计新注册工厂 **63**（均与 P01–P07 的 582 个已注册 ID 零重叠）；派生同 ID 精确复用 7 项（37/105/685/708/712/717/1413） |
| 三方差集 | 已实装 61/61 初始 SpellId + 11 个派生 SpellId；官网 `hero/{cid}.html` 实测 302→/404，不混用 OL/十周年口径，0 估算、0 百科补数 |
| 只读披露（不回改） | 6.5.2 正文武将调整仅谋陆逊（体力 3→4/【绽炎】）与向宠（【睦阵】），均不在 P08，留 P20/P22 按 6.5.2 落地，新增运营/UI 功能不实现；本批含 GCETInvalid / GCETFeng 体验武将（705/706/1253/1742/2239/2561/50201/50601），其 `Attribute=0` 技能为未上线测试口径，按 `app.config.spell_desc.json` Desc 原文落地并逐字登记 |
| 资源三分类 | 31 将 `seat/static` 静态将面图按需补拉 **30 条记录（27 个不同 PNG）**，1 张（434 马忠 `143401.png`）本地已缓存，覆盖 **31/31** 将；有 `version.json` CRC 基线的 28 项整型 CRC32 **28/28 全过**，3 个未上线体验将（1742/2239/50601）无 CRC 基线，已取官方 CDN PNG 并登记 SHA-256（其中 1742/50601/50201 共用官方通用座椅图，无首字占位）；公开线 0 官方素材，仅登记 M6 四层包元数据与 SHA |

## 2. 逐将原文、字段来源与 Lua 行号（31 将 / 61 初始技能）
| cid | 将名 | hp/势/性 | exType(dj) | SpellId[技能] | Desc 来源与 Lua 行号 |
|---|---|---|---|---|---|
| 432 | 李严 | 3/2/1 | GCETTianXiang(GCETTianXiang) | 2703【督粮】新实现 765【腹鳞】新实现 | S2703:Skills.lua:349,spell.lua:17258,cls:3; S765:Skills.lua:350,spell.lua:5270,cls:2 |
| 433 | 糜竺 | 3/2/1 | GCETTianXiang(GCETTianXiang) | 291【资援】新实现 292【巨贾】新实现 | S291:Skills.lua:351,spell.lua:2610,cls:3; S292:Skills.lua:352,spell.lua:2620,cls:2 |
| 434 | 马忠 | 4/2/1 | GCETTianXiang(GCETTianXiang) | 360【抚蛮】新实现 | S360:Skills.lua:355,spell.lua:3231,cls:3 |
| 435 | 周鲂 | 3/3/1 | GCETTianXiang(GCETTianXiang) | 812【断发】新实现 488【诱敌】新实现 | S812:Skills.lua:356,spell.lua:5596,cls:2; S488:Skills.lua:357,spell.lua:4261,cls:2 |
| 436 | 贺齐 | 4/3/1 | GCETTianXiang(GCETTianXiang) | 356【绮胄】新实现 357【闪袭】新实现 | S356:Skills.lua:354,spell.lua:3192,cls:2; S357:Skills.lua:353,spell.lua:3201,cls:3 |
| 437 | 文聘 | 4/1/1 | GCETTianXiang(GCETTianXiang) | 248【镇卫】新实现 | S248:Skills.lua:358,spell.lua:2201,cls:2 |
| 438 | 吕岱 | 4/3/1 | GCETTianXiang(GCETTianXiang) | 813【勤国】新实现 | S813:Skills.lua:359,spell.lua:5606,cls:3 |
| 439 | 刘繇 | 4/4/1 | GCETTianXiang(GCETTianXiang) | 814【戡难】新实现 | S814:Skills.lua:360,spell.lua:5616,cls:4 |
| 440 | 马云騄 | 4/2/2 | GCETQiSha(GCETQiSha) | 2707【凤魄】新实现 70【马术】复用 | S2707:Skills.lua:0,spell.lua:17304,cls:0; S70:Skills.lua:64,spell.lua:689,cls:2 |
| 441 | 关银屏 | 3/2/2 | GCETQiSha(GCETQiSha) | 215【雪恨】新实现 216【虎啸】新实现 217【武继】新实现 | S215:Skills.lua:379,spell.lua:1939,cls:3; S216:Skills.lua:380,spell.lua:1950,cls:3; S217:Skills.lua:381,spell.lua:1959,cls:2 |
| 442 | 祖茂 | 4/3/1 | GCETQiSha(GCETQiSha) | 228【引兵】新实现 229【绝地】新实现 | S228:Skills.lua:383,spell.lua:2063,cls:2; S229:Skills.lua:384,spell.lua:2073,cls:3 |
| 443 | 徐氏 | 3/3/2 | GCETQiSha(GCETQiSha) | 780【问卦】新实现 781【伏诛】新实现 | S780:Skills.lua:378,spell.lua:5342,cls:3; S781:Skills.lua:377,spell.lua:5353,cls:2 |
| 444 | 吕虔 | 4/1/1 | GCETQiSha(GCETQiSha) | 815【威虏】新实现 816【赠刀】新实现 | S815:Skills.lua:388,spell.lua:5626,cls:3; S816:Skills.lua:389,spell.lua:5635,cls:2 |
| 445 | 张梁 | 4/4/1 | GCETQiSha(GCETQiSha) | 817【集军】新实现 818【方统】新实现 | S817:Skills.lua:390,spell.lua:5645,cls:2; S818:Skills.lua:391,spell.lua:5655,cls:3 |
| 446 | 蹋顿 | 4/4/1 | GCETQiSha(GCETQiSha) | 275【乱战】新实现 | S275:Skills.lua:387,spell.lua:2457,cls:4 |
| 447 | 公孙瓒 | 4/4/1 | GCETQiSha(GCETQiSha) | 204【义从】新实现 729【趫猛】新实现 | S204:Skills.lua:385,spell.lua:1869,cls:2; S729:Skills.lua:386,spell.lua:4973,cls:2 |
| 500 | 关索 | 4/2/1 | GCETOnline(GCETOnlineQiFu) | 278【征南】新实现 279【撷芳】新实现 | S278:Skills.lua:549,spell.lua:2488,cls:2; S279:Skills.lua:550,spell.lua:2498,cls:2 |
| 501 | 赵襄 | 4/2/2 | GCETOnline(GCETOnlineQiFu) | 298【芳魂】新实现 299【扶汉】新实现 | S298:Skills.lua:551,spell.lua:2678,cls:3; S299:Skills.lua:552,spell.lua:2688,cls:3 |
| 515 | 鲍三娘 | 3/2/2 | GCETOnline(GCETOnlineQiFu) | 383【武娘】新实现 384【许身】新实现 | S383:Skills.lua:583,spell.lua:3435,cls:2; S384:Skills.lua:582,spell.lua:3445,cls:2 |
| 516 | 徐荣 | 4/4/1 | GCETOnlineQiFu(GCETOnlineQiFu) | 826【凶镬】新实现 827【杀绝】新实现 | S826:Skills.lua:771,spell.lua:5733,cls:4; S827:Skills.lua:772,spell.lua:5743,cls:2 |
| 518 | 曹婴 | 4/1/2 | GCETOnline(GCETOnlineQiFu) | 392【凌人】新实现 393【伏间】新实现 | S392:Skills.lua:589,spell.lua:3525,cls:3; S393:Skills.lua:590,spell.lua:3535,cls:2 |
| 520 | 曹纯 | 4/1/1 | GCETOnlineQiFu(GCETOnlineQiFu) | 394【缮甲】新实现 | S394:Skills.lua:593,spell.lua:3544,cls:4 |
| 704 | 张琪瑛 | 3/4/2 | GCETZhuLuTianXia(GCETOnlineQiFu) | 3503【法箓】新实现 3504【真仪】新实现 3505【点化】新实现 | S3503:Skills.lua:817,spell.lua:31925,cls:3; S3504:Skills.lua:818,spell.lua:31936,cls:3; S3505:Skills.lua:819,spell.lua:31946,cls:2 |
| 705 | 张琪瑛一号 | 3/4/2 | GCETInvalid(GCETOnlineQiFu) | 3500【法箓】新实现 3501【真仪】新实现 3502【点化】新实现 | S3500:Skills.lua:0,spell.lua:31893,cls:0; S3501:Skills.lua:0,spell.lua:31903,cls:0; S3502:Skills.lua:819,spell.lua:31914,cls:2 |
| 706 | 张琪瑛二号 | 3/4/2 | GCETInvalid(GCETOnlineQiFu) | 3503【法箓】新实现 3504【真仪】新实现 3505【点化】新实现 | S3503:Skills.lua:817,spell.lua:31925,cls:3; S3504:Skills.lua:818,spell.lua:31936,cls:3; S3505:Skills.lua:819,spell.lua:31946,cls:2 |
| 1253 | 鲍三娘 | 4/2/2 | GCETInvalid(GCETOnlineQiFu) | 3975【舞槊】新实现 3976【和鸣】新实现 | S3975:Skills.lua:0,spell.lua:37539,cls:0; S3976:Skills.lua:0,spell.lua:37550,cls:0 |
| 1742 | 体验二号 | 4/4/1 | GCETNormal(GCETFeng) | 3834【技一】新实现 3835【技二】新实现 | S3834:Skills.lua:0,spell.lua:34646,cls:0; S3835:Skills.lua:0,spell.lua:34657,cls:0 |
| 2239 | 体验三号 | 5/4/2 | GCETFeng(GCETFeng) | 3966【技一】新实现 3967【技二】新实现 3968【技三】新实现 | S3966:Skills.lua:0,spell.lua:37394,cls:0; S3967:Skills.lua:0,spell.lua:37405,cls:0; S3968:Skills.lua:0,spell.lua:37417,cls:0 |
| 2561 | 体验一号 | 5/4/1 | GCETFeng(GCETFeng) | 2883【技一】新实现 2884【技二】新实现 2885【技三】新实现 | S2883:Skills.lua:0,spell.lua:37229,cls:0; S2884:Skills.lua:0,spell.lua:37240,cls:0; S2885:Skills.lua:0,spell.lua:37251,cls:0 |
| 50201 | 体验二号 | 5/4/1 | GCETFeng(GCETFeng) | 3979【技一】新实现 3980【技二】新实现 3981【技三】新实现 | S3979:Skills.lua:0,spell.lua:37428,cls:0; S3980:Skills.lua:0,spell.lua:37439,cls:0; S3981:Skills.lua:0,spell.lua:37450,cls:0 |
| 50601 | 体验四号 | 8/4/1 | GCETFeng(GCETFeng) | 4101【技一】新实现 4102【技二】新实现 4103【技三】新实现 | S4101:Skills.lua:0,spell.lua:37462,cls:0; S4102:Skills.lua:0,spell.lua:37473,cls:0; S4103:Skills.lua:0,spell.lua:37484,cls:0 |

> Desc 原文与 `DescModify` 逐字见 `docs/b2_p08_official_alignment.json`（含 `attribute`/`deriveSkill`/`rule`/`luaModule`/`luaClassFile`）；31/31 `character.exType == dianjiang.ExType`，31/31 在 887 身份集与 788 分包计划内，24/31 在 676 图鉴内（按与 `in676` 同源的 cid 集合口径，P01–P08 累计去重覆盖 **138/676** = P01–P07 114 + 本批净增 24）。行号口径：按 `data/lua_src/lua/<点分模块名>.lua` 实文件 `class(...)` 行号解析，`cls` **45/64** 非 0、`Skills.lua` **45/64** 非 0（其余 19 条无客户端 Skills.lua 映射，多为体验/未上线武将），`spell.lua` **64/64** 非 0。

## 3. 框架、单测与全量回归
- **框架与纯净度**：新增 `B2P08Support`、`B2P08SkillIds`（60 初始新 + `DERIVED_NEW_FACTORIES` 385/1418/2103，1 初始复用）、`B2P08SkillsA/B/C/D`、`ai/B2Pack8Heroes`（`pack8All()` 31、`mixedPool348()` = `mixedPool317()` + `pack8All()` = 348）；`GeneralSkillRegistrar` 挂 `B2P08SkillIds.register()`，`B2P04Support.putActiveAttrs` 末尾接 P08 主动技 AI，`MatchSetupView.renderDraft` 授权追加 `pack8All()`。`GameEngine.java` 相对 P07 完成快照 SHA-256 完全一致（`1c0b61a6258dfcc66f079a8959865b918639930cc78fd498b7b74608dbc3e18a`，0 字节改动），代码零 `heroId/getGeneralId` 分支。
- **主动技 AI 与守门**：12 个 `ACTIVE_SKILL` 技能全部以 `sn_b2p2_` 前缀动作驱动且 `onTrigger` 写 `handled=true`；非主动技（绮胄 356/当先 1418/绝地 229/伏诛 781/赠刀 816/许身 384/凶镬 826/缮甲 394/和鸣 3976 等）走各自阶段/触发钩子。`B2P08Support` 通过 `SkillEngine.SkillFireListener` 仅在 P08 技能被触发的牌局安装牌堆回收/防囤牌守门（牌堆低位洗回弃牌堆，双空且非摸牌增益链时回收超额手牌，均用局部确定性 Random 不扰动引擎种子），并以 `safeDamage/safeLoseHp/safeDraw/safeHeal` 防止嵌套帧空牌堆与终局异常；旧池不触发该监听、零影响。
- **单测与回归**：`./gradlew build test :m10:fatJar --offline` 全绿，全量 **1564** 测试（1498+P08 **66**，≥31×2=62；分布 20+14+12+8+10+2 + 框架 4 合 66），failures/errors/skipped=0；相对 P07 完成快照内 **92** 个旧 `*Test.java` 逐一比对 SHA **0 改动**（当前共 98 个 `*Test.java`，另新增非测试夹具 `B2P08TestSupport.java`）。66 项单测首轮暴露 35 个失败，已全部修复：测试侧修 `sn_opt:b2p2_` 前缀、CONFIRM 合法候选 uid 哨兵、`emitDamage` 必须 emit 前写 `DamageContext`、装备牌须带 `EquipSlot` 且 `spellId=uid`、问卦当前回合角色、雪恨火焰伤害自动解横置、体验四号回血期望、舞槊范围 2 档；实现侧修威虏回合结束回复触发条件与凶镬目标手牌前置。
- **348 池 + 160 军争牌堆 2500 局**（`withLimits(360,200)`，5 种子基各 500、步长 13，先跑 10 旧池对照再跑新池，独立 JVM 进程）：实测 `poolSize=348, finished=2500, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, aiIllegal=0`, `maxObservedRounds=164`，双跑 `traceHash/stateTrace` **5/5 全等**，聚合 SHA-256 **`af5b022e751642e746d4d86c7255f410bc93f46eaea66413a1992cc4bcbc0a6e`**。开发期 4 轮压测依次暴露 4/1/2/1 个异常（嵌套终局与牌堆/手牌耗尽），经安全钩子与牌堆守门修复后本轮 **2500/2500 自然终局、0 异常、0 超限、0 AI 非法、最大 164 轮**。
- **348 池 5 种子默认 `standard5` 单局 `traceHash`**（双跑全等、5/5 自然终局 `singlesDefaultFinished=true`）：`1057d2e23698ecac537af0f85891022794bbda7e0ff4bff44a545d3148caf462`、`783701826cec1727e021026384457b9f7f5ff3f3daa805d201bf37af8ddf050f`、`67f3ce6426b515349ac5179c78bdf20d973f2a2901ca7a22f59096f6b432e11d`、`97f7e559a396fa1dabc2d891e0fe612ba79c8ed44f825dc067b92fce140887d3`、`5182722eee6478004943735e65d492f585345c9944c44ec294b756b4c5d6574d`。
- **历史旧池 10/10 各 5/5 原值不变且双跑全等**：218、182、142、102、100、99、86、74、58、42（与 P07 原哈希逐字一致）；`b2Pack1TraceSha256` 恒完整 64 位 `056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`，m7/m8/m10/b20 独立 trace 恒值全不变：
  - m7TraceSha256 = `187ebc8745905b51827e3131d246c42d61ec5004bf6d7394934c84eda5b2e5aa`
  - m8TraceSha256 = `232dba525445d56d5ff2948bab5206cd587aab6222d9253e2288ea3b5db01f5b`
  - m10TraceSha256 = `ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8`
  - b20TraceSha256 = `18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`
- **实机**：大厅 6/6 MAD=0.0；m10/m8/m7/b20/b2p1_a/b2p1_b 各页 `ok=true`，首帧 770–959ms（m10=959、m8=778、m7=770、b20=776、b2p1_a=828、b2p1_b=842ms，**均 <1s**），avgFps 77.27–89.81（均 ≥55）；M3-3 `M33-AUTO-RESULT] ok=true winner=反贼方胜利 rounds=26 精确立绘=4 回退立绘=1`；配置恢复 `cfgRestored=true`。**披露超 1s**：仅 M2 四页 settings/activity/lottery/ops 首帧 1327–1438ms（分别 1327/1438/1344/1335ms），全部 `ok=true`，属独立资源加载波动。
- **静态与进程**：`check_core_pure.sh` PASS（978 个被检 class、0 libGDX），core `build/classes` 全量 978 个 `.class` 0 `/workspace` 字符串；受保护 `ALL_PROTECTED.sha256` 10,782 项中不符恰 9 个授权文件（原 8 个 + 本轮选将滚动输入授权 `MatchGameApp.java`），白名单外 10,773/10,773 OK；四锚点（`data/sk_b1.json` `92176ab6…`、`data/sk_heads.tsv` `e1c75778…`、`data/skills.tsv` `39f2441a…`、`data/version.json` `f5042458…`）与 `SettingsPage.java`=`0cb7a45e8bbb7c03bd9d1103df86bd968a718f7dfaadbc85664d1ac642d24c2f` 未变；`MatchSetupView.java` 现行 SHA-256 `6d3522c6cae63c421554501829eeaa1662b6b6602f6e1ce5d39c3334569255de`（348 池大格滚动），`MatchGameApp.java` 现行 SHA-256 `63d680b4f7bb800fa38c4575f04bbb3985b7fa0085a64cff0c40416c89206fea`（滚轮/拖拽/点击互斥输入层），均已登 PROGRESS.md §6；P3C `--strict` 9 个核心新增/修改文件与 2 个游戏视图修改文件的新增/修改方法强制/严重/推荐 0（`MatchGameApp.tickAuto` 为既有推荐级方法行数提示 1 项）；快照前 Gradle 守护停止且 0 残留进程。

## 4. 选将网格、按需素材与公告命中索引
- 按用户要求将选将网格从「32 列压缩塞满一屏」改为「固定 8 列 × 6 行大格（167.25×80）+ 纵向按行滚动」：滚轮、拖拽、↑↓/PageUp/PageDown 与「▲上翻/▼下翻」按钮均可浏览后续武将，不再随武将扩充越压越小。348 池动态内框 `[110,1490]`：40/142/182/218/251/284/317/348/676/788 共 10 个布局样本断言全部 x=110.0、right=1490.0、bottom=624.0 不越界且分页/滚动上界无遗漏（348 池 8 列、每屏 48 将、8 页、最大顶部行 38；788 池 17 页、最大顶部行 93）。顶部与滚动后截图 `docs/shots/b2_pack8/match_grid_348_pool_scroll.png`、`match_grid_348_pool_scrolled.png` 已目视复核：大格清晰显示头像、姓名、势力与体力，提示显示「已联动 348 将 · 滚轮/拖动上下浏览 · 显示第 1-6 行 / 共 44 行」（滚动后为第 3-8 行），底部不碰操作按钮，0 首字占位。
- 按需资源与台账：补拉 30 条官方 CDN 记录（27 个不同 PNG）+ 1 张本地命中覆盖 31/31 将，28 项 CRC 基线整型 28/28 全过，3 个无基线体验将如实登记，逐文件 SHA-256、来源、作者与授权字段归档 `docs/b2_pack8_portrait_map.json`；公开线仅登记元数据不引入素材。
- 103 条公告中命中本批将名/技能名共 28 条（含泛称词命中，索引与匹配词逐条可查），已归档 `docs/b2_p08_official_alignment.json` 的 `announcementMatches`。

## 5. 边界与续跑点
- 本批 P1–P4 全部验收，无半批交付；完成快照 `handover_dist_m25/handover_b2_p08_done_20261230.zip`（附 `.sha256`，SHA 记入包外 `.ai-memory/handoff.md`）。下轮发「继续」从 **B2-P09** 整批续跑，P26 全完后再做 M11-2～M11-5，最后出 `docs/b2_m11_full_summary.md`（≤120 行）。
