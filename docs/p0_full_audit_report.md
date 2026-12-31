# P0 只读全量对账报告（2026-12-29；纯只读、不编码、不回改已验收语义）
> 官方源（6.5.1 基准更新）：主源 `https://yjcmgg.sanguosha.com/api/list`（归档基准 97 条含 6.5.1 / 2026-12-17，实时交叉 102 条），x.sanguosha.com（一将成名）为辅；sanguosha.com（三国杀 OL）口径独立不混用；不估算、不按百科补数。

## A1 扩展包全量枚举与三方交叉（95 包逐行见 `docs/roadmap_pack_plan.tsv`）
- 全表：`character.json` 2760 将/95 exType；`dianjiang.json` 2749 行（ExType 96 含空桶）；`spell_desc.json` 4293；`skills.tsv` 3500 条；规则引擎实测接入 86 cid / 141 注册 SpellId（95 包中已接入 5、部分接入 3、未接入 87，其中 11 仅通用 SpellId 命中）。
- 出现模式打标（按 `InGameModeType/InRuleType/ModeScore/ExType` 原值，可多标签）：身份模式 887、欢乐成双 885、斗地主 873、自走棋 509、国战 103、残留 1249（含无 dianjiang 行 11）；2v2 排位/PVE/限时体验在 datapack 无独立原值桶（0），不硬凑；主模式唯一归属 86 身份 / 7 国战 / 1 自走棋 / 1 残留。
- 身份模式已实装精确总数：规则引擎 86 将（74 旧池 + 经典神将 12）；2026 官方线上身份神将 25 将（cid 201–224、226），**74+25=99 覆盖完整**，B1-3b 缺口 13 将/35 初始 SpellId。
- 口径澄清（补充行）：上一行的 **86 指当前规则引擎已接入池（74+12 经典神将）**，并非身份模式线上已实装全量总数；datapack 身份模式字段标签集合共 **887 cid**（含多模式/未核残留，非官方线上已实装精确数，不估算）。99 池（74+25）全部含于该 887 cid（`99池−887=0`）；`887 身份标签集合 − 99 池 = 788 cid`（非神身份模式扩展包候选，明细差集口径按 `roadmap_pack_plan.tsv` 逐包推进）；若仅算神将线上口径，99 池 − 已接入 86 池 = **B1-3b 13 将（213–224、226）/35 SpellId**。
- 同口径漏项与残留：`225` 空壳、`227` 神貂蝉（命题/体验）、`280/281/282`（体验重复条目）；`country=5` 共 103 将中 74 条为 `GCETInvalid` 活动/PVE 残留，禁止只按「势力=神」筛选；`218` 神典韦 `character.json=GCETInvalid` vs `dianjiang.json=GCETShenTwo`；`224` 神孙权官方势力「吴」vs datapack `country=5`。

## 2026 官方对齐表（157 篇公告 / 65 将 / 36 个扩展包原值）
| 三方差集 | 精确数 | 证据与差异（公告日期+链接 vs datapack/Lua 位置） |
| --- | --- | --- |
| 线上已实装（公告表＋客户端表双命中） | 60 将；26 包名精确匹配 | 例：羊徽瑜（章台春望）、蒋琬（匡鼎炎汉）2026-12-19 [公告](https://x.sanguosha.com/news/20261218_8832_5814.html) vs `app.config.character.json#cid=1533,1534`；规则引擎已接入 0/60 |
| 仅 Lua/皮肤或包名别名残留 | 10 个官方包无 enumStr 原值；5 将无 character 条目 | 「一将2025」vs「一将成名2025」、「片羽威风/威凤」、「谋定天下-奇佐论胜」vs「奇佐论胜」、「幼麟决战」vs「幼麟绝战」、「冥」；`app.enum.enumStr.lua:728` 起 |
| 线下产品或尚未上线 | 线下桌游包另列、不计线上；彩蛋 4 豆人+冥赵云 | 彩蛋专属 4 将、冥赵云仅公告无 character.json 表项；钟灵毓秀实体/蚀心入魔/搜神记/雁翎耀光/春秋演墨仅归线下 |
- 包字段冲突逐条（以 2026 官方为准，只读披露不回改）：威孙尚香 `2236` 官方「片羽威凤」vs `character.json#2236` 君威盖世；SP蒲元 `1726/1727` 官方「限时地主」vs 一将成名2025；张世平 `1956` 官方「江湖之远」vs 太平甲子；费祎 `1534`/蒋琬 `1533` 官方「匡鼎炎汉」vs enumStr 未收录。JSON 为单行压缩，以 `#cid` 定位，Lua 以文件:行号定位。

## A2 资源交接三分类与 cid→立绘→SpellId 缺口
- `version.json` 47,512 条：**已交接 1,320**（CRC32 命中本地 1,428 文件，含 `general/big` 837、动态 dress 26 等）、**仅引用未落地 46,192**。
- 安卓 `entries.tsv` 实测 15,694 行（较冻结基准 14,522 多 1,172 行，如实披露）：ccz 4,433、ccz@alpha 4,356、skel 2,148、atlas 2,147、mp3 532、显式 .pb/.pk 28；**在未解 PK 容器/.pb/game.zip 内**按 14,522 冻结基准与实测差集并列，`data/android_zips` 仅解出 class/配置索引，未解美术容器。
- 全表 2,760 cid：**无立绘路径 1,012**；**有路径但文件未落地 1,748**；**立绘已落地但 SpellId 未接入 0**（本包无落地立绘 PNG）；86 已接入将子集：无路径 77、路径未落地 9、已落地 0。
- 规则实现缺口不误判为美术缺失：86 cid/141 SpellId 已接入 vs `skills.tsv` 3,500 条；资源按需拉取遵循 `tools/fetch_m2_assets.py` + 冻结 `version.json`。

## A3 82 Scene 运营盘点（`data/web_scenes.tsv` + `main.pretty.js`；资源路径取自 `version.json`）
| 入口 | Scene 类名（JS 行号） | 资源路径 / 配置表 | 状态与配置缺口 |
| --- | --- | --- | --- |
| 活动中心 | NSActivityHallScene:253180 / NSActivityRoomScene:467082 | `runtime/window/activity/`；`app.config.activity_conf.json` | 仅静态入口；活动配置未接 UI |
| 祈福 | NSActivityHallScene 子面板 | `runtime/window/pray/`（11 条落地） | 未实现；祈福奖池/概率表 |
| 纳贤令 | NSActivityHallScene:253180 | `runtime/window/activity/newNaHsien/`（219） | 未实现；纳贤进度/掉落表 |
| 传世宝玉宝箱 | NSActivityHallScene | `runtime/window/activity/` | 未实现；宝箱道具/奖池表 |
| 锦绣霓裳/琳琅绘卷 | NSActivityHallScene | `runtime/window/activity/`；`skin_catalog.tsv` | 未实现；绘卷兑换配置（SkinPage 换装已实现） |
| 夺宝/如意签 | NSActivityHallScene | `runtime/window/activity/draw/`（13） | 未实现；签筒/夺宝概率与兑换表 |
| 战令/月卡 | NewAthleticsScene:271918 / ModeScene:276601 | `runtime/window/activity/monthlyActivity/`（15）；`app.config.sgs_bp.json` | 未实现；战令等级与月卡奖励表 |
| 商城 | HallScene 占位面板 / NSHallScene:442764 | `main.pretty.js:183875`；`app.config.sgs_cardstore.json` | 仅静态入口；商品表未接 |
| 充值/模拟充值 | HallScene 占位面板 | `main.pretty.js:12730,12769` | 未实现；档位与离线仿真订单表 |
| PVE 入口 | RoguelikeHallScene:16942 / NewStoryScene:260955 / TowerDefenceHallScene:350794 / WuMiaoScene:419487 | `runtime/towerDefence/`、`runtime/newStory/` | 仅静态入口；关卡/奖励/战斗配置 |
| 武将图鉴/收藏册/皮肤换装 | GeneralPage / CollectPage / SkinPage（已实现）；大厅 generalBtn/wukuBtn 占位 | `general_catalog.tsv`、`skin_catalog.tsv` | 已实现；立绘按需拉取，大厅按钮仍占位 |
- **实机 6.5.1 基准补充（只读登记）**：B2 对外目标修正为客户端图鉴 **676 将**（标准26/神话再临60/一将成名78/星火燎原48/限定专属36/群英荟萃345/星河璀璨21/谋47/威15），实现清单仍按 788 cid；口径差：676 为客户端图鉴分类展示身份将数，887 cid 为 datapack 身份字段全集（含变体/多形态/活动残留），788 = 887 − 99 池。
- **6.4.1–6.5.1 官方对齐变更披露**：武将练习（6.5.1）、神奇黄豆年（6.5.0）、界限形态切换（6.4.6）、SP赵云3→4（6.4.5）、宣公主3→4（6.4.4）、神张角/崔烈3→4（6.4.3）、神许褚改版（6.4.2）、五品质/先享购/乐大乔4/4（6.4.1）已登 `docs/realtime_6_5_1/README.md` 与 `ROADMAP_NEXT.md` §I；已验收批次只读披露不回改、旧 traceHash 不动。
