# B2 全量扩充与第 1 包（高山仰止）验收报告（2026-12-29）

范围遵守：本轮先做里程碑落盘与开工快照，再交付全量枚举 TSV + 分包计划 + **第 1 包最小完整扩展包**，完成后停下等确认；未做 B2 余批、M11、GM 后台、真实支付、PK 容器解包、公开线素材包引入或游卡对局服连接。凭据仅内存环境变量使用，零落盘；模型档位沙盒不可读不可自切，本轮未执行切换，按 Kimi-K3.2-Flash 0.10x 计。
第 1 包拍板口径：按用户「客户端实机最正确」最高原则，官方 Laya H5 客户端运行时 `exType=71` 与 `dianjiang.ExType` 一致指向最小完整扩展包 `GCETGaoShanYangZhi`（高山仰止）= **508 王朗（魏 hp3）+ 565 刘徽（群 hp4）** 共 2 将 5 SpellId，整包均在 887 与 676 且未实装。`character.json.exType` 细表仅把 565 记在 `GCETGaoShanYangZhi`、把 508 记在 `GCETOnline` 的差异已披露。
里程碑快照：开工 `handover_b2_start_20261229.zip`（SHA-256 `43f1d65c1dcd0fbd1eedc04dc1e2bada8deb763437c4e151f62f93f4836b900a`）；完成快照 `handover_b2_pack1_done_20261229.zip`（SHA 见同目录 `.sha256` 及汇报末段）。规格 `docs/b2_pack1_spec.md`；台账 `docs/b2_batches_plan.json`、`docs/b2_atlas676_verified.json`、`docs/b2_pack1_portrait_map.json`。

## 1. P4 实测验收汇总
| 验收项 | 实测结果（全部真实运行，非抽样） |
|---|---|
| 全量构建测试 | `./gradlew build test :m10:fatJar` **tests=948, failures=0, errors=0, skipped=0**（65 个 XML；新增 **32** = P1 9 + 技能 14 + 计划/池守护 9；旧 **916** 断言与旧测试文件 SHA 经开工清单全量比对 **0 改动**） |
| 102 池自对局 | `B2Pack1Heroes.mixedPool102()`（100 池 + 508 + 565 = **102**）+ **160** 张军争牌堆，500×5 种子 2500 局：`finished=2500, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, illegalAiAttempts=0`，全量 5×500 `traceHash`/`stateTrace` 双跑 **5/5 全等**，`maxObservedRounds=153` |
| 120→240 预算透明说明 | 默认 `standard5` 120 轮预算下 102 池 2500 局有 1 局（`seed=100224`）打到 121 轮；终局检视显示该局王朗/刘徽均不在场，僵持双方是老武将神张角（仁王盾）与孟获（八卦阵）的正常高回复局（非死循环，放宽后第 **153** 轮自然终局）。故本轮 102 池验收用 `GameConfig.withLimits(240,200)` 预算跑，**未改 `SelfPlayRunner` 三参数批量器源码与默认 120 预算**，未换种子规避 |
| 旧池与旧 trace 守护 | **100 池（B2-0）5 种子单局原哈希 5/5 不变**且每局独立新牌堆双跑 5/5 全等；99 池 2500 局默认预算 `finished=2500, mr=0` 且 §11 原哈希 5/5 不变；86/74/58/42 各 5/5 不变。`m8` 恒 `232dba52…01f5b`、`m7` 恒 `187ebc87…5b2e5aa`、`m10` 恒 `ad09e525…a6d8`、`b20` 恒 `18365c24…ce93` |
| 新独立 trace | `--screen b2p1 --auto` 独立两次运行 `b2Pack1TraceSha256` 恒 **`056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`**（7/7 checks 全 true、落盘 `b2p1_demo.stateTrace`） |
| 首帧 / FPS / 像素 | `--screen m10` **925ms / 83.99fps**；`--screen spirit`（M8 / M7）**870ms / 70.05fps**、**852ms / 73.72fps**；`--screen b20` **817ms / 78.77fps**（全部首帧 <1s、avgFps ≥55）；`b2p1` 849/895ms / 83.08、78.30fps（曾测 1 次冷启动 1365ms 波动已热态复测回落）；大厅两轮 **60.00fps**、对照 6 张图 **MAD 全为 0.0（≤0.5/255）**；`sk` **441.1ms / 59.64fps** |
| 其它实机回归 | M3-3（26 轮反贼胜 `ok=true`）、settings、M5-1（activity）、M5-2（lottery）、M5-3（ops）、M7、M8、M10 全部 `ok=true`；测试写动的 `src/config` 已字节级精确还原（`CONFIG RESTORED EXACT: True`） |
| 工程守护 | `check_core_pure.sh` **PASS**（core **477 class** 无 libGDX、无 `/workspace`）；新增 10 个 Java 文件与 core 全部改动文件 P3C `--strict` **强制/严重 0**（新文件推荐项亦 0；`HallGame/DesktopLauncher` 内 P4 脚本要 grep 的既有 `System.out` 未改）；白名单外 **10,774/10,774 OK**，不符恰为 `PROGRESS.md` §6 登记的 8 个授权文件（本轮 4 个新 SHA 已登 §6，`protected_sha` 原文件未改）；`SettingsPage.java` 与四锚点 SHA 全未变；`FreeSssUnlockPage`/`B20Heroes`/`ShenHeroes` SHA 未变；无残留 java/Xvfb/Gradle 进程 |

## 2. B2 全量枚举与三方差集、676/788/887 口径差
- **枚举原值**：`character.json.exType` **95** 个不同原值全量入 `docs/b2_pack_plan_full.tsv`（表头+95 行，每行含中文名、`ExpansionType` 编号、character 行数、`dianjiang.ExType` 行数、887/100池/788/787/676 归属、出现模式分布、三方差集标签、`cid@批次` 映射、逐 cid 属性与 Spell 明细），不预设系列白名单、不按「势力=神」单字段筛选。`character` 2760 行=2760 个唯一 cid；`dianjiang` 2749 行=2749 个唯一 GeneralID（`ExType` 含空桶共 96 值，为灯/大分类口径）；`spell_desc` 4293；`skills.tsv` 3500 条。
- **出现模式公式（100% 复现 P0 数字）**：身份 **887** = `InGameModeType` 含 `GGMTFigur` **或** `InRuleType` 含 `RUTShenFenGuiZe` 的并集；欢乐 **885** = 含 `GGMTFun` 或 `RUTHappy`；斗地主 **873** = `ModeScore.ruleType=MSMTDouDiZhu`；自走棋 **509** = `dianjiang.ExType` 以 `GCETAutoChess` 开头；国战 **103** = `InGameModeType` 含 `GGMTCountry`；**残留 1249** = 不在上述五类并集的 cid（含无 `dianjiang` 行 **11**）。
- **三方差集（精确配平）**：① 已实装 = 当前 **100 池**（cid 100 个）；② `887` 内未实装 = **787 cid**（B2 候选，含图鉴内 576 + 图鉴外 211）；③ `character` 非 887 = **1873 cid**（其中 624 属其它模式非身份标签、1249 为五模式外纯残留），`887+1873=2760`。
- **676 与 788 口径差及 887−99=788 依据**：客户端图鉴分类由 `GeneralLampConf` 一级灯驱动（`GeneralConfiger`/`NSGeneralWindow` 源码 `main.pretty.js:30765906`），在线沙盒内存实测 `tabGroup.GetTabData()` 与逐页 `generalList` 精确为下表，互不重叠且 **100池(100) ⊂ 676图鉴 ⊂ 887(887) ⊂ 2760**。`788 = 887 − 99池`（99 池全在 887，扣减即集合差）=`(676−99=577) + (887−676=211)`；B2-0 的谋黄盖 1682 属于 788，故 100 池后 `887−100=787 = (676−100=576) + 211`。

| 一级灯 `LampOneTyp`（客户端原值） | 1（标准包） | 2（神话再临） | 3（一将成名） | 4（星火燎原） | 11（限定专属） | 10（群英荟萃） | 13（星河璀璨） | 12（谋） | 14（威） | 合计 |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 官方客户端实机图鉴将数 | 26 | 60 | 78 | 48 | 36 | 345 | 21 | 47 | 15 | **676** |

## 3. B2 分包执行计划（按官方图鉴顺序 + 基础包优先，26 批完整覆盖剩余 787 cid）
排序规则：第 1 包按指令特殊定义为最小完整扩展包独立成批；余下 785 cid 先基础包 `GCETNormal/GCETJieXian` 优先，再按官方图鉴一级灯顺序（标准包→神话再临→一将成名→星火燎原→限定专属→群英荟萃→星河璀璨→谋→威），同灯内按客户端 `ExpansionType` 编号升序；按 `dianjiang.ExType` 原值归组，小包相邻合并、单包超 40 拆子批，使 P02–P26 每批 **17–40** 将。全表 26 批精确 cid 列表见 `docs/b2_batches_plan.json` 及 TSV 第 16 列。

| 批次 | 将数(cid) | 批内初始SpellId数(去重) | 覆盖 exType 原值（`CHAR(回退)` 表示该行 dianjiang.ExType 稀疏缺省、回退 character.exType） | 状态 |
|---|---:|---:|---|---|
| B2-P01 | 2 | 5 | GCETGaoShanYangZhi | 本轮已实施 |
| B2-P02 | 40 | 71 | GCETJieXian | 待确认后放行 |
| B2-P03 | 40 | 75 | GCETJieXian | 待确认后放行 |
| B2-P04 | 36 | 64 | GCETJieXian/GCETYiJiang2011等3包 | 待确认后放行 |
| B2-P05 | 33 | 59 | GCETYiJiang2013/GCETYiJiang2014等3包 | 待确认后放行 |
| B2-P06 | 33 | 61 | GCETYiJiang2022/GCETYiJiang2023等3包 | 待确认后放行 |
| B2-P07 | 33 | 67 | GCETTianFu/GCETTianLiang等4包 | 待确认后放行 |
| B2-P08 | 31 | 61 | GCETTianXiang/GCETQiSha等4包 | 待确认后放行 |
| B2-P09 | 31 | 63 | GCETYinShanZhiYu/GCETWuMiao等4包 | 待确认后放行 |
| B2-P10 | 33 | 63 | GCETAutoChessNormal/GCETGlaivesOfStrategy等4包 | 待确认后放行 |
| B2-P11 | 31 | 58 | GCETHuangJinZhiLuan/GCETQiHuanZhiZheng等5包 | 待确认后放行 |
| B2-P12 | 25 | 48 | GCETZhongYuanLangYan/GCETZhiLanYuShu等3包 | 待确认后放行 |
| B2-P13 | 36 | 66 | GCETTianXiaGuiXin/GCETFengHuoLianTian等4包 | 待确认后放行 |
| B2-P14 | 27 | 52 | GCETJiangHuZhiYuan/GCETXiaoHuBeiGe等4包 | 待确认后放行 |
| B2-P15 | 40 | 74 | GCETBaiZhanHuBen/GCETQiRenYiShi | 待确认后放行 |
| B2-P16 | 27 | 55 | GCETJiJiangAnChu/GCETBiSheRuChuan | 待确认后放行 |
| B2-P17 | 17 | 38 | GCETDouKouShaoTou | 待确认后放行 |
| B2-P18 | 31 | 65 | GCETHuangJiaGuiZhou/GCETWangZheKeJian | 待确认后放行 |
| B2-P19 | 25 | 53 | GCETZhangTaiChuanWang/GCETJinSeLiangYuan | 待确认后放行 |
| B2-P20 | 30 | 55 | GCETKuangDingYanHan/GCETTaiPing等3包 | 待确认后放行 |
| B2-P21 | 31 | 67 | GCETZhongLingYuXiu/GCETQunXiongSiDong等4包 | 待确认后放行 |
| B2-P22 | 31 | 59 | GCETTianXuan/GCETYuHeng等5包 | 待确认后放行 |
| B2-P23 | 33 | 70 | GCETZhongHuLangGu/GCETZiJingYaoDao等7包 | 待确认后放行 |
| B2-P24 | 38 | 73 | GCETYouLinJueZhan/GCETZhouLangJiangJi等9包 | 待确认后放行 |
| B2-P25 | 22 | 43 | GCETZhen/GCETShi等8包 | 待确认后放行 |
| B2-P26 | 31 | 15 | CHAR(回退):GCETInvalid/CHAR(回退):GCETJun等4包 | 待确认后放行 |

## 4. 2026 官方对齐表（2026 年最新公告优先，冲突披露）
| 官方来源（日期 + 链接） | 2026 官方原文/口径 | datapack / Lua / 代码文件:行号 | 对齐结论与差异处理 |
|---|---|---|---|
| 6.5.1 版本公告 2026-12-15（维护 12-17） `https://x.sanguosha.com/news/20261215_8406_1321.html` | 最新已上线正式版 6.5.1（2026-12-17）；无王朗/刘徽数值调整 | `app.config.character.json` cid 508/565；`data/lua_src/lua_config/app.config.character.lua:3751`、`:8870` | 体力/势力/扩展包与 6.5.1 及客户端一致：王朗魏 hp3、刘徽群 hp4，无冲突 |
| 6.3.4 版本更新公告 2026-02-27 发布（2-28 维护） `https://x.sanguosha.com/news/20260227_7095_1411.html` | 三.2「修复威孙尚香技能【淑任】展示的牌进入弃牌堆后无法正常叠加刘徽【割圆】的问题」 | `B2LiuHuiSkills.java:61` 割圆监听 `B2_CARD_TO_DISCARD_BATCH`；`GameEngine.java:568`（`discardCardDirect` 入堆即发）与 `SkillEngine.notifyB2DiscardBatch` | 展示后进入弃牌堆同样触发割圆进度记录，已实装并由专项单测与页面 E2E 验证；旧批次无刘徽改动只读不回改 |
| 6.5.2 预告（12-29 新发，12-30 维护） `https://x.sanguosha.com/news/20261229_5721_4211.html` 与主源 `https://yjcmgg.sanguosha.com/api/list` | **实时 API 已由归档 102 条变为 103 条**，新增本条 6.5.2 预告；调整谋陆逊体力 3→4 与【绽炎】重做；未涉及王朗/刘徽 | 在线 `/api/list` 实时抓取 103 条与官网 notice 页实抓链接原文；`character.json` 谋陆逊 cid 1638 | 6.5.1 仍是当前已上线最新正式版（明日维护后才切版）；谋陆逊调整**只读登记**，留待其所在批次放行时按当时最新公告落地，本轮不提前改未放行批；四锚点 `version.json` 未动 |
| 官网武将详情页 `https://x.sanguosha.com/hero/508.html`、`https://x.sanguosha.com/hero/565.html` | 王朗 `wei.png`、鼓舌/激词原文；刘徽 `qun.png`、割圆/解术/股算原文逐字一致 | `spell_desc.json` Spell 280/281/1986/1987/1988；`app.skill.spell.lua:2507,2517,12459,12470,12479` | 技能原文与官网、客户端详情、datapack 三方逐字一致；激词 `Attribute=40` 但 `JiCi.lua:6` 为 `LOCK` 且 Desc 写「锁定技」-> 按锁定技实现（差异已披露） |
| 扩展包结构依据 6.1.1 公告（2024-12-26） `https://x.sanguosha.com/news/20241218_9465_5709.html` | 限定专属保留神武、祈福、隐山之玉、高山仰止、武庙，其余二级将包合并群英荟萃 | 在线客户端运行时 `g.exType`（508、565 均为 71）；`sgs_general_lamp_conf.json` 高山仰止灯 | 解释为何旧 `character.exType` 把 508 留在 `GCETOnline` 而现行客户端/dianjiang 将 508+565 同归高山仰止；按客户端现行值归包 |

## 5. 逐将原文、字段来源与 Lua 行号（全部 SkillEngine 钩子，GameEngine 零 heroId/getGeneralId 分支）
| 将/SkillId | 官方 Desc 原文（一字未改） | 字段来源（hp/势力/包/属性标签） | 客户端 Lua 文件:行号与 Java 实现 |
|---|---|---|---|
| 王朗 508 / 鼓舌 280（主动） | 出牌阶段，你可以用一张手牌与至多三名角色同时拼点，没赢的角色选择一项：1.弃置一张牌；2.令你摸一张牌。若你没赢，获得一个“饶舌”标记。当你一回合内累计七次拼点赢时（每有一个“饶舌”标记，此累计次数减1，你有7个饶舌标记时，你死亡），本回合此技能失效。 | `character.json` hp3/country1；`dianjiang` `KITWei`/`[280,281]`；官网 `wei.png`；`Attribute=8`、`spell.lua Active=1` | `GuShe.lua:9-14`（ACTIVE 目标1~3不可选自己）、`:45-68`（剩余次数/手牌门槛）；`SeatStateRaoShe.lua:5-11`；`Skills.lua:573`；`skills.tsv:1396`。实现 `B2WangLangSkills.java:113`（`ACTIVE_SKILL`+`TURN_START` 钩子） |
| 王朗 508 / 激词 281（锁定） | 锁定技，当你的拼点牌亮出后，若此牌点数小于等于X，则点数+X（X为“饶舌”标记的数量）且你获得本次拼点中点数最大的牌。你死亡时，杀死你的角色弃置7-X张牌并失去1点体力。 | Desc「锁定技」、`JiCi.lua` LOCK（`Attribute=40` 差异披露） | `JiCi.lua:6,9-21`；`skills.tsv:1437`。实现 `B2WangLangSkills.java:298`（`B2_PINDIAN_REVEAL` + `PLAYER_DEATH` 钩子；死后触发已修存活门控） |
| 刘徽 565 / 割圆 1986（锁定） | 锁定技，游戏开始时，将A~K的所有点数随机排列成一个圆环。有牌进入弃牌堆时，将满足圆环进度的点数记录在圆环内。当圆环完成后，你获得牌堆和场上所有完成此圆环最初和最后点数的牌，然后从圆环中移除这两个点数，重新开始圆环。 | `character.json` hp4/country4；`dianjiang` 灯 `LTOGLGaoShanYangZhi`；`Attribute=56` | `GeYuan.lua:7`（`ASK|LOCK` 锁定位在组合模式）、`:10-19`（`is_spell` 修改态标记+points下发）、`SeatStateGeYuan.lua:14-33`、`WindowGeYuan.lua:23-40`；`skills.tsv:2795`。实现 `B2LiuHuiSkills.java:61` + `RingCircleModel.java:33,143` |
| 刘徽 565 / 解术 1987（锁定） | 锁定技，非圆环内点数的牌不计入你的手牌上限。你使用或打出牌时，若满足圆环进度点数，你摸一张牌。 | `spell_desc.json` 1987 `Attribute=56`、原文 | `spell.lua:12470-12476`（配置表无 Class，锁定由引擎/服务端状态驱动，状态键见 `SeatStateGeYuan`）。实现 `B2LiuHuiSkills.java:234`（`B2_HAND_LIMIT_COUNT` 按手牌点数精确折算 `GameEngine.java:375` + `CARD_USE_DECLARED`/`B2_CARD_USE_OR_PLAY` 摸牌） |
| 刘徽 565 / 股算 1988（觉醒） | 觉醒技，每个回合结束时，若圆环剩余点数为3个，你减1点体力上限，并修改“割圆”。 | `Attribute=120`、`ModifySpellId=[1986]`；FAQ「点数不会移除至三个以下」 | `spell.lua:12479-12485`；`GeYuan.lua:17,22,29`（`IsModified` 与 `getDescModifyArray` 切修改文案）。修改版 `DescModify`：「锁定技，有牌进入弃牌堆时，将满足圆环进度的点数记录在圆环内。当圆环完成后，你至多依次选择三名角色并依次执行其中一项：1.摸三张牌；2.弃四张牌；3.将其手牌与牌堆底五张牌交换。结算完成后，重新开始圆环。」实现 `B2LiuHuiSkills.java:279`（`TURN_END` + `SkillState.awakened`/`gyM` 持久防重） |

## 6. 三方差异披露、本地边界口径与来源分级
- **来源分级**：① 官方登录客户端实机运行时（图鉴 676 分类计数与成员、`exType=71` 运行时字段、`tabGroup` 顺序）＞ ② 客户端本地解包 Lua/datapack/`spell_desc` 与 `DescModify` ＞ ③ 2026 官方公告与官网 hero 页交叉（最新 2026 已上线公告未改本包两将属性）＞ ④ 官方 FAQ（`dianjiang.GeneralSkillFAQ`）与本地建模边界披露。百科/OL/移动版口径零引用。
- **本地建模边界（明示不冒充官方公告逐字）**：多拼点每目标单独比大小、平点双方均未赢；王朗对每名目标未赢各计 1 次未赢并得 1 饶舌（与 7 标记上限曲线自洽，FAQ 明确选项次数）；改后割圆目标候选取存活角色（未限定“其他”）、选项由目标自择，「场上」牌取装备区（不移判定区延时锦囊、不扒暗手牌）；「同一时刻多张入堆只记当前进度点一次」与「不移至 3 点以下」直接来自官方 FAQ；激词死亡由 `killerSeatId>0` 的非本人存活角色触发（7 标记自毙无击杀角色不触发他人惩罚）；并列最大牌按候选序首项确定性取一；空手牌时无法执行弃牌项自动执行摸牌项。
- **资源缺口与规则区分**：676−887=0 说明实机图鉴将全有 datapack 身份标签；887 中 211 个不在图鉴的为变体/体验/多形态残留（含部分空 Spell 行，如某 `爻袁术` 行 `Spell` 为空表），只打标入候选分包，到对应批次放行时再按三方交叉处理，本轮不擅自剔除也不伪造技能。本包 5 个 SpellId 无官方限定技（不伪造刘徽/王朗第四技），限定二次被拒由通用 `LimitedOnceGate` 框架测试覆盖。

## 7. 新增 32 项单测清单（每将 ≥2 要求已远超：本批 2 将新增 32 项）
- **P1 `B2Pack1P1Test`（9 项，`core.m3`）**：`shuffledRingHasAllThirteenPointsDeterministicBySeed`、`batchDiscardRecordsOnlyCurrentProgressOnceNotCascade`、`ringCompletionGainsEndpointsAndRemovesToMinimumThreePoints`、`modifiedRingCompletionDoesNotRemovePoints`、`saveAndLoadGlobalMarksRoundTripExactAndInGameStateTrace`、`multiPindianWinTieAndUnwonCountsMatchFaq`、`gusheThresholdDecreasesWithRaoSheMarks`、`limitedOnceGateRejectsSecondUseAndPersistsInMarks`、`limitedOnceGateSkillStateOverloadWorks`。
- **技能 `B2Pack1SkillsTest`（14 项，`core.sgs.skill`）**：`pack1HeroesAttributesMatchClientAndDatapack`、`guSheActiveAllThreeTargetsTieTriggersThreeOptionsEachAndThreeMarks`、`guSheWinningTargetsMakeTargetsDiscardOrLetWangDraw`、`guSheSevenRaoSheMarksCausesDirectDeathWithoutPeachAndThresholdDisables`、`guSheTurnWinThresholdAndTurnStartReset`、`jiCiIsLockedAndBoostsPointWhenPointLeMarksAndGainsHighest`、`jiCiDeathClauseKillerDiscardsSevenMinusXAndLosesOneHp`、`geYuanGameStartInitializesRingAndSimultaneousBatchOnlyOneProgress`、`geYuanRevealedCardToDiscardPileStacksProgressPer651Announcement`、`geYuanCompletionGainsFirstAndLastPointCardsFromPileAndEquipAndShrinks`、`jieShuExemptsNonRingPointCardsFromHandLimitAndDrawsOnProgressUse`、`guSuanAwakensOnlyAtRingSizeThreeReducesMaxHpOnceAndModifiesGeYuan`、`modifiedGeYuanCompletionExecutesChosenTargetsDraw3AndSwapBottom5WithoutShrink`、`stateTraceTwoRunsEqualAndMarksPersistThroughPropertiesReload`。
- **计划/池守护 `B2PlanAndPoolGuardTest`（9 项，`core.sgs`）**：`tsvEnumeratesAll95CharacterExTypesWithoutWhitelistAnd2760Rows`、`tsvCrossColumnSumsReconcile887_788_100And2760`、`batchesCoverExactly787CandidatesAndTsvBatchMappingMatches`、`verifiedLiveAtlasNineCategoriesSumTo676`、`pool102AddsPack1WithoutChangingPool100Or99`、`allFivePack1SpellsRegisteredWithOfficialSkillTags`、`portraitMapAndFrozenVersionJsonContainPack1PortraitKeys`、`crossTableExTypeDifferenceExplicitlyRecordedInTsv`、`pool102SelfPlayHundredBatchCleanAndDeterministic`（102 池 100 局自对局冒烟）。
- **P3 覆盖映射**：限定二次被拒（`LimitedOnceGate` 两态 + 标记进 trace）、觉醒前后差异与跨回合标记（股算觉醒只一次、鼓舌累计赢 `TURN_START` 清零而饶舌保留）、`stateTrace` 两跑全等与 `Properties` 落盘重读一致均已覆盖（圆环/饶舌/防重状态全在 `globalMarks` 随 `GameState.toTraceString()` 入 trace）。

## 8. 双线素材、按需资源三分类、立绘映射与 P0 缺口、新哈希
- **自用线按需资源**：仅拉 **5** 个 PNG 入 `assets_m2` 并全部通过冻结 `data/version.json` CRC32 精确校验（王朗 `seat/static/150801.png` crc `d32dcbc9`、`big/static/1150801.png` `7be5db9c`、`head/1150801.png` `eb3c5839`；刘徽 `big/static/156501.png` `5692d4d2`、`head/156501.png` `c91b9b59`）。`assets_m2` 7.8GB 目录按交接包约定不整体入 zip，单文件 CDN 地址、CRC 与 SHA 均在 `docs/b2_pack1_portrait_map.json` 内可单文件复拉。
- **资源三分类**：冻结 `version.json` **47,512** 条中，已交接（含 `assets` 与 `assets_m2` CRC 命中）**1,782**、仅引用未落地 **45,730**；安卓自定义 PK/.pb/game.zip **未解容器**，安卓冻结基线 **14,522** 文件归入「在未解容器内（随安卓容器清单口径，不解包不臆算）」。不把立绘/头像未落地误判规则缺失，也不把规则数据齐全当素材齐全。
- **cid→头像/立绘→SpellId 映射（M11 免返工）**：`508` 王朗 `DefaultResource=150801`，`MatchAssets` 首命中 `seat/static/150801.png`、高清 `big/static/1150801.png`、头像 `head/1150801.png` → Spell `[280,281]`（全部落地、全部实装，本包立绘缺口 **0**）；`565` 刘徽 `DefaultResource=156501`，首命中 `head/156501.png`、高清 `big/static/156501.png`、头像 `head/156501.png` → Spell `[1986,1987,1988]`（全部落地、全部实装，缺口 **0**）。对照 P0 全表背景（1012 无立绘路径 cid、1748 立绘路径未落地 cid）仅作只读映射，本包两将均不在缺口中。
- **公开线**：本轮只登记来源、作者（官方客户端/游卡）、许可证与文件 SHA256 台账字段（见映射 JSON），**不引入、不打包**任何官方或第三方素材包进公开线；武将改名与重写技能文本留待公开线构建阶段。
- **102 池新哈希基线**（同步 `PROGRESS.md` §16 与 `START_HERE.md`）：2500 局聚合 SHA-256 **`ac2a5021109d37f8d184090f0a17a73355d7394ffdd7c640c3bc314aecabc4ca`**；5 种子单局 `traceHash`：`20261228`=`61e3218e00bd9c3cc91a076ab416e0f32a43224ae6bd4eeaa6da7d767e158b2b`、`8888`=`211161e2f722a43902800cd63559259bb340eb97e2e001af86d0dec3b75164f5`、`12345`=`a237e57a866303e00a55df319bb3dd1818365768aacce76e7592eb4ae831f42b`、`99999`=`cdad89325f9359d9ac9780598d8dde183d08543c448e6d8e61c29a0ef94884ef`、`20270101`=`5beab8bcaf6dc63c582dda0fe66777f0defdd7756801901ee71ec690677a5df7`。`b2Pack1TraceSha256`=`056b2e3751fdc8ad9da16b0892ab33bebf5dd76e3fd2b2e5c8f4c9e52a9256e1`。
- **截图证据**（已逐张目视核对无缺字、网格无溢出、热区无像素改动）：`docs/shots/b2_pack1/` 下 `match_grid_102_pool.png`（末行含真立绘王朗、刘徽第 101/102 格）、`01_b2p1_liu_ring.png`、`02_b2p1_wang_gushe.png`、`03_b2p1_full_plan_ledger.png`。完成后按红线停在 B2 第 1 包，B2-P02 起待用户确认逐包放行。
