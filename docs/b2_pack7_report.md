# B2 第 7 包（天赋/天梁/天机/天同，B2-P07，33 将）验收报告

## 1. 2026 官方对齐表与三方交叉
| 项 | 结论 |
|---|---|
| 主源公告 API | `https://yjcmgg.sanguosha.com/api/list` 103 条，重拉 SHA-256 `e209d11cb2582129d5ab6d175eb2284d585e0f42078cb5851fa91ddc87030894` 不变；6.5.1 现行、6.5.2（index=0 `label=6.5.2版本`）预告 2026-12-30 04:00–09:00 维护 |
| 三方交叉 | datapack `character`/`dianjiang`/`spell_desc`/`general_ui.tsv` + 客户端 `SkillId.lua`/`Skills.lua`/`spell.lua` 映射 + 103 条公告；67 个初始 SpellId 中 **64 个初始新工厂 + 3 个同 ID 精确复用**（51 天妒、70 马术、795 辟撰），另注册派生新工厂 **239 威重、810 展骥**，合计新注册工厂 **66**（均与 P01–P06 零重叠） |
| 三方差集 | 已实装 67/67 初始 SpellId（复用 3 项均已核工厂存在且语义一致）；官网 `x.sanguosha.com/hero/{cid}.html` 实测 302→/404，不混用 OL/十周年口径，0 估算、0 百科补数 |
| 只读披露（不回改） | 6.5.2 正文武将调整仅谋陆逊（体力 3→4/【绽炎】）与向宠（【睦阵】），均不在 P07，留 P20/P22 按 6.5.2 落地，新增运营/UI 功能不实现；`DescModify` 为包内联动修改文本（763【殚心】`ModifySpellId=[762]` 改【矫诏】、794【诫训】`ModifySpellId=[793]` 改【复难】，762 含 `|` 分隔两级文本，103 条公告正文检索「矫诏/复难」0 命中），本批按初始 `Desc` 原文落地、`DescModify` 逐字登记 JSON |
| 资源三分类 | 本批 33 将 `seat/static` 静态将面图本地初始未缓存，按需从官方 CDN 补拉 **32 个不同 PNG**（403 与 1994 同为 `resourceDefault=140301`）覆盖 **33/33** 将，本地文件全部存在且整型 CRC32 与 `version.json` **33/33 一致**（404/428 因前导 0 省略致字符串不等、整型相等）；公开线 0 官方素材，仅登记 M6 四层包元数据与 SHA |

## 2. 逐将原文、字段来源与 Lua 行号（33 将 / 67 初始技能）
| cid | 将名 | hp/势/性 | exType(dj) | SpellId[技能] | Desc 来源与 Lua 行号 |
|---|---|---|---|---|---|
| 400 | 张星彩 | 3/2/2 | GCETTianFu(GCETTianFu) | 226【甚贤】新实现 227【枪舞】新实现 | S226:Skills.lua:314,spell.lua:2045,cls:0; S227:Skills.lua:313,spell.lua:2054,cls:0 |
| 401 | 吴苋 | 3/2/2 | GCETTianFu(GCETTianFu) | 778【福绵】新实现 779【怠宴】新实现 | S778:Skills.lua:301,spell.lua:5322,cls:0; S779:Skills.lua:300,spell.lua:5332,cls:0 |
| 402 | 孙登 | 4/3/1 | GCETTianFu(GCETTianFu) | 766【匡弼】新实现 | S766:Skills.lua:310,spell.lua:5279,cls:0 |
| 403 | 步骘 | 3/3/1 | GCETTianFu(GCETTianFu) | 288【弘德】新实现 289【定叛】新实现 | S288:Skills.lua:298,spell.lua:2589,cls:0; S289:Skills.lua:299,spell.lua:2599,cls:0 |
| 404 | 曹昂 | 4/1/1 | GCETTianFu(GCETTianFu) | 225【慷忾】新实现 | S225:Skills.lua:297,spell.lua:2035,cls:0 |
| 405 | 诸葛诞 | 4/1/1 | GCETTianFu(GCETTianFu) | 232【功獒】新实现 233【举义】新实现 | S232:Skills.lua:320,spell.lua:2083,cls:0; S233:Skills.lua:321,spell.lua:2092,cls:0 |
| 406 | 刘协 | 3/4/1 | GCETTianFu(GCETTianFu) | 604【天命】新实现 605【密诏】新实现 | S604:Skills.lua:312,spell.lua:4515,cls:0; S605:Skills.lua:311,spell.lua:4526,cls:0 |
| 407 | 曹节 | 3/4/2 | GCETTianFu(GCETTianFu) | 782【守玺】新实现 783【惠民】新实现 | S782:Skills.lua:323,spell.lua:5362,cls:0; S783:Skills.lua:324,spell.lua:5373,cls:0 |
| 408 | 董允 | 3/2/1 | GCETTianLiang(GCETTianLiang) | 358【秉正】新实现 359【舍宴】新实现 | S358:Skills.lua:316,spell.lua:3211,cls:0; S359:Skills.lua:317,spell.lua:3221,cls:0 |
| 409 | 诸葛瑾 | 3/3/1 | GCETTianLiang(GCETTianLiang) | 501【缓释】新实现 502【弘援】新实现 503【明哲】新实现 | S501:Skills.lua:307,spell.lua:4339,cls:0; S502:Skills.lua:308,spell.lua:4350,cls:0; S503:Skills.lua:309,spell.lua:4360,cls:0 |
| 410 | 严畯 | 3/3/1 | GCETTianLiang(GCETTianLiang) | 797【观潮】新实现 2706【逊贤】新实现 | S797:Skills.lua:329,spell.lua:5451,cls:0; S2706:Skills.lua:0,spell.lua:17293,cls:0 |
| 411 | 李典 | 3/1/1 | GCETTianLiang(GCETTianLiang) | 725【恂恂】新实现 2704【忘隙】新实现 | S725:Skills.lua:319,spell.lua:4945,cls:0; S2704:Skills.lua:0,spell.lua:17270,cls:0 |
| 412 | 司马朗 | 3/1/1 | GCETTianLiang(GCETTianLiang) | 269【郡兵】新实现 270【去疾】新实现 | S269:Skills.lua:305,spell.lua:2399,cls:0; S270:Skills.lua:306,spell.lua:2409,cls:0 |
| 413 | 杜畿 | 3/1/1 | GCETTianLiang(GCETTianLiang) | 799【安东】新实现 800【应势】新实现 | S799:Skills.lua:325,spell.lua:5470,cls:0; S800:Skills.lua:326,spell.lua:5479,cls:0 |
| 414 | 刘焉 | 3/4/1 | GCETTianLiang(GCETTianLiang) | 801【图射】新实现 802【立牧】新实现 | S801:Skills.lua:327,spell.lua:5489,cls:0; S802:Skills.lua:328,spell.lua:5498,cls:0 |
| 415 | 张鲁 | 3/4/1 | GCETTianLiang(GCETTianLiang) | 259【义舍】新实现 260【布施】新实现 261【米道】新实现 | S259:Skills.lua:302,spell.lua:2303,cls:0; S260:Skills.lua:304,spell.lua:2313,cls:0; S261:Skills.lua:303,spell.lua:2323,cls:0 |
| 416 | 孙乾 | 3/2/1 | GCETTianJi(GCETTianJi) | 378【谦雅】新实现 379【说盟】新实现 | S378:Skills.lua:336,spell.lua:3386,cls:0; S379:Skills.lua:337,spell.lua:3396,cls:0 |
| 417 | 秦宓 | 3/2/1 | GCETTianJi(GCETTianJi) | 790【谏征】新实现 791【专对】新实现 792【天辩】新实现 | S790:Skills.lua:340,spell.lua:5384,cls:0; S791:Skills.lua:341,spell.lua:5394,cls:0; S792:Skills.lua:342,spell.lua:5403,cls:0 |
| 418 | 薛综 | 3/3/1 | GCETTianJi(GCETTianJi) | 793【复难】新实现 794【诫训】新实现 | S793:Skills.lua:343,spell.lua:5412,cls:0; S794:Skills.lua:344,spell.lua:5421,cls:0 |
| 419 | 潘濬 | 3/3/1 | GCETTianJi(GCETTianJi) | 803【观微】新实现 804【公清】新实现 | S803:Skills.lua:331,spell.lua:5508,cls:0; S804:Skills.lua:332,spell.lua:5518,cls:0 |
| 420 | 戏志才 | 3/1/1 | GCETTianJi(GCETTianJi) | 51【天妒】复用 376【先辅】新实现 377【筹策】新实现 | S51:Skills.lua:90,spell.lua:506,cls:0; S376:Skills.lua:338,spell.lua:3366,cls:0; S377:Skills.lua:339,spell.lua:3376,cls:0 |
| 421 | 郭皇后 | 3/1/2 | GCETTianJi(GCETTianJi) | 763【殚心】新实现 762【矫诏】新实现 | S763:Skills.lua:345,spell.lua:5251,cls:0; S762:Skills.lua:346,spell.lua:5241,cls:0 |
| 422 | 王粲 | 3/4/1 | GCETTianJi(GCETTianJi) | 805【散文】新实现 806【七哀】新实现 807【登楼】新实现 | S805:Skills.lua:334,spell.lua:5527,cls:0; S806:Skills.lua:333,spell.lua:5536,cls:0; S807:Skills.lua:335,spell.lua:5546,cls:0 |
| 423 | 蔡邕 | 3/4/1 | GCETTianJi(GCETTianJi) | 795【辟撰】复用 796【通博】新实现 | S795:Skills.lua:347,spell.lua:5431,cls:0; S796:Skills.lua:348,spell.lua:5440,cls:0 |
| 424 | SP孙尚香 | 3/2/2 | GCETTianTong(GCETTianTong) | 250【良助】新实现 251【返乡】新实现 | S250:Skills.lua:361,spell.lua:2220,cls:0; S251:Skills.lua:362,spell.lua:2229,cls:0 |
| 425 | SP徐庶 | 3/2/1 | GCETTianTong(GCETTianTong) | 462【无言】新实现 463【举荐】新实现 | S462:Skills.lua:363,spell.lua:4052,cls:0; S463:Skills.lua:364,spell.lua:4061,cls:0 |
| 426 | SP庞统 | 3/3/1 | GCETTianTong(GCETTianTong) | 808【过论】新实现 809【送丧】新实现 | S808:Skills.lua:370,spell.lua:5556,cls:0; S809:Skills.lua:371,spell.lua:5567,cls:0 |
| 427 | SP庞德 | 4/1/1 | GCETTianTong(GCETTianTong) | 282【决死】新实现 70【马术】复用 | S282:Skills.lua:365,spell.lua:2527,cls:0; S70:Skills.lua:64,spell.lua:689,cls:0 |
| 428 | SP蔡文姬 | 3/1/2 | GCETTianTong(GCETTianTong) | 264【陈情】新实现 265【默识】新实现 | S264:Skills.lua:366,spell.lua:2352,cls:0; S265:Skills.lua:367,spell.lua:2362,cls:0 |
| 429 | SP姜维 | 4/1/1 | GCETTianTong(GCETTianTong) | 255【困奋】新实现 257【逢亮】新实现 | S255:Skills.lua:374,spell.lua:2266,cls:0; S257:Skills.lua:375,spell.lua:2284,cls:0 |
| 430 | SP黄月英 | 3/4/2 | GCETTianTong(GCETTianTong) | 271【机巧】新实现 272【玲珑】新实现 | S271:Skills.lua:368,spell.lua:2418,cls:0; S272:Skills.lua:369,spell.lua:2428,cls:0 |
| 431 | SP太史慈 | 4/4/1 | GCETTianTong(GCETTianTong) | 811【击虚】新实现 | S811:Skills.lua:376,spell.lua:5585,cls:0 |
| 1994 | 步骘 | 3/3/1 | GCETTianFu(GCETTianFu) | 288【弘德】新实现 2536【定叛】新实现 | S288:Skills.lua:298,spell.lua:2589,cls:0; S2536:Skills.lua:0,spell.lua:15614,cls:0 |

> Desc 原文与 `DescModify` 逐字见 `docs/b2_p07_official_alignment.json`（含 `attribute`/`deriveSkill`/`rule`/`luaModule`/`luaClassFile`）；33/33 `character.exType == dianjiang.ExType`，33/33 在 887 身份集与 788 分包计划内，32/33 在 676 图鉴内（仅 403 步骘不在；按与 `in676` 同源的 cid 集合口径，P01–P07 累计去重覆盖 **114/676** = P06 82 + 本批净增 32）。行号口径：`cls:0` 表示本地未落盘对应 Lua 类源文件（67/67 为 0，模块路径已录 JSON）；`Skills.lua` 映射行号 64/67 非 0（2706 逊贤、2704 忘隙、2536 定叛为 0），`spell.lua` 行号 67/67 非 0。

## 3. 框架、单测与全量回归
- **框架与纯净度**：新增 `B2P07Support`、`B2P07SkillIds`（64 初始新工厂 + `DERIVED_NEW_FACTORIES` 239/810，3 复用）、`B2P07SkillsA/B/C/D`、`ai/B2Pack7Heroes`（`pack7All()` 33、`mixedPool317()` = `mixedPool284()` + `pack7All()` = 317）；`GeneralSkillRegistrar` 挂 `B2P07SkillIds.register()`，`B2P04Support.putActiveAttrs` 末尾接 P07 主动技 AI；`MatchSetupView.renderDraft` 授权追加 `pack7All()`。`GameEngine.java` 相对 P06 完成快照 SHA-256 完全一致（`1c0b61a6258dfcc66f079a8959865b918639930cc78fd498b7b74608dbc3e18a`，0 字节改动），代码零 `heroId/getGeneralId` 分支（仅原有注释含该词）。
- **主动技 AI 与硬闸门**：12 个 `ACTIVE_SKILL` 技能全部以 `sn_b2p2_` 前缀动作驱动且 `onTrigger` 写 `handled=true`；非主动技（应势 800、机巧 271、说盟 379、举荐 463 等官方 `Rule=自动发动` 技能）已从主动技 AI 表移除，走各自阶段触发钩子。观潮 797 官方 `Rule=自动发动`、实现以出牌阶段 `sn_b2p2_guanchao7` 选项入口驱动（已如实披露）；威重 239 按阶段末/回合末体力上限差量结算（初始上限基线在举义授予时写入）。
- **单测与回归**：`./gradlew build test :m10:fatJar --offline` 全绿，全量 **1498** 测试（1425+P07 **73**，≥33×2=66；分布 20+20+20+6+7），failures/errors/skipped=0；相对 P06 完成快照内 **87** 个旧 `*Test.java` 逐一比对 SHA **0 改动**（当前共 92 个 `*Test.java`，另新增非测试夹具 `B2P07TestSupport.java`）。73 项单测首轮暴露 18 个失败，已全部修复：其中实现侧补注册派生工厂 239/810、修怠宴首回合无历史标记误判、通博四花色判定与给书/置换链路、矫诏重复加标记、机巧/应势改按官方出牌阶段开始触发、义舍外挂离场字段与米消耗联动、应势死亡收回全部酬；测试侧修正触发时机（`PHASE_DRAW_START`/`PHASE_DRAW`/`PHASE_START`）、`sn_opt:b2p2_` 前缀、`choose_seats` 脚本应答、绝死 cid 427、牌堆弃置前置与七哀他人空手牌等夹具条件。
- **317 池 + 160 军争牌堆 2500 局**（`withLimits(360,200)`，独立 Java 进程内先跑 10 旧池对照、再跑 2500 局新池双跑，5 种子基各 500、步长 13）：实测 `poolSize=317, finished=2499, exception=0, maxRoundsExceeded=1, maxStepsExceeded=0, aiIllegal=0`, `maxObservedRounds=361`，双跑 `traceHash/stateTrace` **5/5 全等**，聚合 SHA-256 **`7ba836b4995f75f5b353ea6d54a9c5bd55d682b4de14b1da616bb8fb9531a759`**。
- **唯一长尾实证归因（与 P07 技能零因果）**：唯一超轮 `seed=106096`（`MAX_ROUNDS_EXCEEDED`，361>360）由 `new Random(seed ^ 0x51A7B11L)` 对 317 池洗牌取前 5 还原阵容为 **张郃(51)、界法正(922)、界曹彰(908)、界顾雍(931)、界马谡(911)**，**本局 0 个 P07 武将在场**；终局检视第 361 轮 5 将全存活（张郃体力 1 手牌 155 张屯牌），放宽至 `withLimits(2000,200)` 仍 `MAX_ROUNDS_EXCEEDED`（2001 轮）且 `aiIllegal=0`。另池开发期 100 局与 1000 局扩展烟测均为 0 异常/0 AI 非法/0 超限（1000 局最大 116 轮）。
- **317 池 5 种子默认 `standard5` 单局 `traceHash`**（双跑全等、5/5 自然终局 `singlesDefaultFinished=true`）：`fd18a08da81fcea621a44225b5222967fe9c10baec5cfabe83e4a2bba09bea3d`、`eb5052860aad810d6c93ab7253959d5aa9728b44523e0ddd877e602b096e9126`、`73716b14310aad6e461d8ac5f2386f9f9cd457243f333e721377692abbfe37b6`、`5df5219361ddca7c67bb0c476b974e28bd735749f735980649878ebd4e256408`、`6158c22bcf1a82d9a03bee2c34afa24413e7315b753c266972f198f84a1ad15e`。
- **历史旧池 10/10 各 5/5 原值不变且双跑全等**：218、182、142、102、100、99、86、74、58、42（与 P06 原哈希逐字一致）；`b2Pack1TraceSha256` 恒完整 64 位 `056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`，m7/m8/m10/b20 独立 trace 恒值全不变：
  - m7TraceSha256 = `187ebc8745905b51827e3131d246c42d61ec5004bf6d7394934c84eda5b2e5aa`
  - m8TraceSha256 = `232dba525445d56d5ff2948bab5206cd587aab6222d9253e2288ea3b5db01f5b`
  - m10TraceSha256 = `ad09e525162f483e37c439e23587aaad2dfade164834cdb6711e515e2008a6d8`
  - b20TraceSha256 = `18365c2404f02a8999a9caed6a1464fa60fdb6bc1e2b9816370b1d86e3b8ce93`
- **实机**：大厅 6/6 MAD=0.0；m10/m8/m7/b20/b2p1_a/b2p1_b 各页 `ok=true`，首帧 798–902ms（m10=827、m8=798、m7=816、b20=816、b2p1_a=840、b2p1_b=902ms，**均 <1s**），avgFps 75.51–90.48（均 ≥55）；M3-3 `M33-AUTO-RESULT] ok=true winner=反贼方胜利 rounds=26 精确立绘=4 回退立绘=1`；配置恢复 `cfgRestored=true`。**披露超 1s**：仅 M2 四页 settings/activity/lottery/ops 首帧 1330–1411ms（分别 1330/1411/1368/1354ms），全部 `ok=true`，属独立资源加载波动。
- **静态与进程**：`check_core_pure.sh` PASS（907 个被检 class、0 libGDX），core `build/classes` 全量 1068 个 `.class` 0 `/workspace` 字符串；受保护 `ALL_PROTECTED.sha256` 10,782 项中不符恰原 8 个授权文件，白名单外 10,774/10,774 OK；四锚点（`data/sk_b1.json` `92176ab6…`、`data/sk_heads.tsv` `e1c75778…`、`data/skills.tsv` `39f2441a…`、`data/version.json` `f5042458…`）与 `SettingsPage.java`=`0cb7a45e8bbb7c03bd9d1103df86bd968a718f7dfaadbc85664d1ac642d24c2f` 未变；`MatchSetupView.java` 现行 SHA-256 `d9e91ea3b4697283e58ec032314dc5c68dd146fc69685d1952fca7b5f57548e9`（接入 317 池）已登 PROGRESS.md §6；P3C `--strict` 16 个新增/修改 Java 文件强制/严重/推荐 0。

## 4. 选将网格、按需素材与公告命中索引
- 317 池动态内框 `[110,1490]`：40/142/182/218/251/284/317/300/676/788 共 10 个布局样本断言全部 x=110.0、right=1490.0 不越界且分页无遗漏（317 池 29 列、pageSize=319、1 页装下；676 池 2 页、788 池 3 页）；截图 `docs/shots/b2_pack7/match_grid_317_pool.png` 已目视复核：317 格全部在框内渲染武将名称与立绘缩略图/将面图标，提示文案显示「选将区已联动 317 将可选」，底部不碰操作按钮，0 首字占位。
- 按需资源与台账：补拉 32 个不同官方 CDN PNG（33 条记录、33/33 本地就绪、整型 CRC32 33/33 全过），逐文件 SHA-256、来源、作者与授权字段均归档 `docs/b2_pack7_portrait_map.json`；公开线仅登记元数据不引入素材。
- 103 条公告中命中本批将名/技能名共 37 条（含泛称词命中，索引与匹配词逐条可查），已归档 `docs/b2_p07_official_alignment.json` 的 `announcementMatches`。

## 5. 边界与续跑点
- 本批 P1–P4 全部验收，无半批交付；完成快照 `handover_dist_m25/handover_b2_p07_done_20261230.zip`（附 `.sha256`，SHA 记入包外 `.ai-memory/handoff.md` 与 `PROGRESS.md`）。下轮发「继续」从 **B2-P08** 整批续跑，P26 全完后再做 M11-2～M11-5，最后出 `docs/b2_m11_full_summary.md`（≤120 行）。
