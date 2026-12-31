# M3-2A 验收报告：通用技能触发框架 + 装备系统

范围遵守拍板：本轮只做通用技能触发框架与装备系统，不做武将技能本体（26 将技能仅出清单与时机预留）、不做火攻牌本体；未改 `game` 模块、`rule_spec`、构建脚本与既有包结构，未引入外部框架。

## 1. 通用技能触发框架
- 6 类 `SkillTag`：`LOCKED`（锁定）、`TRIGGERED`（触发）、`ACTIVE`（主动）、`LORD_ONLY`（主公）、`LIMITED`（限定，配 `SkillState.usedLimited`）、`AWAKENING`（觉醒，配 `SkillState.awakened`）；标签为可叠加集合。
- 装备与武将技能共用 `SkillEngine` 同步总线与 `SkillBinding`/`SkillState`；装备绑定按 `seatId:slot:cardUid` 幂等同步/摘除，`SkillContext` 共享 `values` 并支持 `addNumeric` 数值累加。
- 34 个 `TriggerTiming`（全部枚举齐备）：
  - 回合/阶段：`TURN_START`、`TURN_END`、`PHASE_START`、`PHASE_END`、`PHASE_DRAW_START`✓、`PHASE_DISCARD_SKIP`✓
  - 用牌/目标/响应：`CARD_USE_DECLARED`✓、`CARD_TARGET_SELECTED`✓、`CARD_TARGETING`✓、`TARGET_PROHIBIT`✓、`TARGET_MODIFY`✓、`TARGET_RESPONSE`✓、`RESPONSE_LIMIT`✓、`CARD_DODGED`✓、`CARD_INEFFECTIVE`✓、`CARD_LIMIT`✓、`CARD_CONVERT`✓
  - 伤害/体力/摸牌/距离：`DAMAGE_BEFORE`✓、`DAMAGE_AFTER`✓、`DYING`✓、`DRAW_BUFFER`✓、`DISTANCE_CALC`✓、`ATTACK_RANGE_CALC`✓、`CARD_LOST`✓、`CARD_GAINED`✓、`HP_LOSE`✓、`RECOVER`✓
  - 判定/装备/主被动入口：`JUDGE_BEFORE`✓、`JUDGE_REPLACE`✓、`JUDGE_AFTER`✓、`EQUIP_LOSE`✓、`ACTIVE_SKILL`✓、`LORD_SKILL`✓、`LORD_SKILL_REQUEST`✓（✓=本轮调度点/查询入口已接线并有单测覆盖；未标✓的 `TURN_START`/`TURN_END`/`PHASE_START`/`PHASE_END` 均已有发射点，作为状态通知时机预留）。
- 同时机固定排序链（可复现）：`microPhase` → `origin` 优先级（`LORD_IDENTITY(0)` < `EQUIPMENT(1)` < `GENERAL(2)`）→ `EquipSlot.ordinal`（无槽排 99）→ 相对当前回合角色座位环偏移 → `ownerSeatId` → `skillId` → `skill.id`。
- 微阶段与改值累加：防具/防伤类微阶段 10（青釭在 `CARD_TARGET_SELECTED` 置 `ignoreArmor`、寒冰 `prevent()` 防伤）；加伤/改值微阶段 20（`DamageContext.addAmount` 累加：古锭+1、藤甲火伤+1、裸衣替身+1，1+1+1+1=4 已实测）；白银夹紧微阶段 40（>1 夹为 1，古锭与藤甲先加后夹）。
- 补充 B 青釭防前置跳过双保险：① `SkillEngine` 在候选过滤及逐个绑定回调前均跳过 `origin==EQUIPMENT && slot==ARMOR` 的技能（含 `ArmorSkillProvider` 虚拟防具/八阵预留，绑定先于装备同步亦不生效）；② `RenWang`/`TengJia`/`BaiYin` 的 `canTrigger` 显式判 `!ctx.isIgnoreArmor()`；单测覆盖青釭+仁王盾、青釭+藤甲、青釭压八卦与白银上限。
- 结算语义闭环：目标无效（`CARD_TARGETING` 判定后广播 `CARD_INEFFECTIVE` 时机与事件）不请响应、不掉血、不发 `CARD_DODGED`；`DAMAGE_AFTER` 严格在 `DyingFrame` 自救之后（濒死队列在 DamageAfterFrame 上方先执行）；铁索把源目标修正后的 `finalAmount` 与属性传给下家，下家各自跑 `dealDamage` 触发自身藤甲+1/白银≤1；`CARD_LOST`/`CARD_GAINED` 按批次各发 1 次时机（`ctx.getCards()` 为整批牌）。
- 对 `GameEngine` 只新增不改语义的公开接口（旧方法签名未改；移除装备统一为 **5 参**）：
  - `removeEquipment(Player, EquipSlot, String reason, EquipDest, Player receiver)`（先 `unequip`→`EQUIP_CHANGE`→`notifyEquipLose` 触发白银回血→按 `DISCARD`/`TO_RECEIVER_HAND`/`DETACHED` 放置；覆盖替换、过河拆、顺手牵、贯石代价、死亡清装与主公惩罚，判定区 `judgeArea` 不动）、`cardsInHandAndEquip(Player)`、`discardPlayerCard(Player, Card, String)`
  - `checkCardTargetIneffective(Player, Player, Card, String)`（emit `CARD_TARGETING` 返回上下文）、`runBaguaJudge(Player, Card)`（走 `JudgeRunner`）、`pushChaseSha(Player, Player, Card)`（青龙追刀非重入压栈）
  - `playVirtualSha(List<Integer> uids, List<Integer> targetIds[, String natureOverride])`（丈八 2 牌转化杀，预检全过才动状态，违规零副作用）、`queryConversions(Player, int)`（emit `CARD_CONVERT` 收集候选）、`triggerActiveSkill(int seatId, String skillKey, List<Integer> targetIds)`、`requestLordSkill(int seatId, String skillKey, List<Integer> targetIds)`
  - 既有流程内新增挂点：摸牌 `PHASE_DRAW_START`（`skipDraw=true` 跳过摸牌）与 `DRAW_BUFFER`、弃牌 `PHASE_DISCARD_SKIP`（`skipPhase=true` 跳过弃牌）、`useSha` 杀次数走 `queryShaLimit`（`unlimitedSha`/`shaLimit`）、`planStackTargets` 走 `queryMaxTargets` 与 `TARGET_PROHIBIT`（`prohibited=true`）、`RESPONSE_LIMIT`（`queryResponseCount` 需 N 张闪）、`CARD_LOST`/`CARD_GAINED`/`HP_LOSE`/`RECOVER` 通知；非重入 `stackDriving` 保持不变。

## 2. 装备系统结论、来源与 AI
- 模型与槽位：`EquipSlot` 5 槽（WEAPON/ARMOR/HORSE_MINUS/HORSE_PLUS/TREASURE）；`cards.json` TypeID 3→武器、4→防具、5→-1 马、6→+1 马、7→TREASURE。距离经 `DISTANCE_CALC`/`GameRuleHooks` 修正且最小距离夹为 1。
- 数据来源：`app.config.cards.json`（SpellId/TypeID/CardExtend，取有效行排除 `CETInvalid`）与 `app.config.spell_desc.json`（攻击范围取自 **`Desc`/`FirstUseTips`**，技能正文取自 `Desc`）。标准牌堆 `StandardDeck` 已补入下列装备与坐骑（uid 按 10001+idx 确定性递增），不含 700 与 83。

| 装备（SpellId） | TypeID / 槽位 | 攻击范围 | CardExtend（有效行） | 实现要点与挂点 |
| --- | --- | --- | --- | --- |
| 诸葛连弩(23) | 3 / WEAPON | 1 | CETNormal | `CARD_LIMIT`（unlimitedSha），出牌阶段杀不限次 |
| 雌雄双股剑(24) | 3 / WEAPON | 2 | CETNormal | `CARD_TARGET_SELECTED`，异性目标：守方弃 1 或攻方摸 1（可取消） |
| 青釭剑(25) | 3 / WEAPON | 2 | CETNormal | `CARD_TARGET_SELECTED` micro=10 置 ignoreArmor，无视防具 |
| 青龙偃月刀(26) | 3 / WEAPON | 3 | CETNormal | `CARD_DODGED` 追问追刀杀，走 `pushChaseSha` 不占 shaUsed |
| 丈八蛇矛(27) | 3 / WEAPON | 3 | CETNormal | `CARD_CONVERT` + `playVirtualSha`，两张手牌当杀（主动/响应） |
| 贯石斧(28) | 3 / WEAPON | 3 | CETNormal | `CARD_DODGED` 弃满 2 张强制命中（不可弃贯石自身） |
| 方天画戟(29) | 3 / WEAPON | 4 | CETNormal | `TARGET_MODIFY` 最后手牌杀目标上限 3，多目标按座位环序固定 |
| 麒麟弓(30) | 3 / WEAPON | 5 | CETNormal | `DAMAGE_AFTER` 命中后可弃目标 1 张坐骑（无马不触发） |
| 寒冰剑(201) | 3 / WEAPON | 2 | CETExCard | `DAMAGE_BEFORE` micro=10 选 0..2 张弃牌防伤（与古锭叠加防伤优先） |
| 古锭刀(86) | 3 / WEAPON | 2 | CETJunZheng | `DAMAGE_BEFORE` micro=20 锁定：目标无手牌伤害+1（未防伤时） |
| 朱雀羽扇(87) | 3 / WEAPON | 4 | CETJunZheng | `CARD_USE_DECLARED` 询问普通杀转火杀（可拒绝），火伤接藤甲/铁索 |
| 八卦阵(16) | 4 / ARMOR | — | CETNormal（另有 Invalid 行） | `TARGET_RESPONSE` 需闪时判定，红色视为闪（不入弃牌堆）；青釭跳过 |
| 仁王盾(200) | 4 / ARMOR | — | CETExCard | 黑杀无效（无色/红杀有效）；`!isIgnoreArmor()` 前置判断 |
| 藤甲(88) | 4 / ARMOR | — | CETJunZheng | 南蛮/万箭/普通杀无效；每次火伤（含直伤与铁索传导）伤害+1 |
| 白银狮子(89) | 4 / ARMOR | — | CETJunZheng | `DAMAGE_BEFORE` micro=40 伤害≤1（青釭无视）；失去时回 1（满血回 0、死亡跳过） |
- 坐骑：-1 马赤兔(17)/紫骍(18)/大宛(19)（TypeID=5，`CETNormal`）；+1 马绝影(20)/的卢(21)/爪黄飞电(22)（TypeID=6，`CETNormal`）与骅骝(90)（TypeID=6，`CETJunZheng`）。注：实测 17–22 首行均为 `CETNormal` 而非 `CETInvalid`，仅过滤 Invalid 行。
- 木牛流马(700)：TypeID=7 `CETInvalid`（SpellId 700 非标准包），只留 `TREASURE` 槽与 TypeID=7→`TREASURE` 映射，**不入牌堆、不实现技能**；火攻(83)：TypeID=1 `CETJunZheng`，牌本体留 M3-2B/军争补全，本轮用直伤 `nature="fire"` 覆盖藤甲与铁索。
- Lua 依据（根目录 `data/lua_src/lua/`，行号逐一核对）：`app.skill.normal.equip.BaGuaZhen.lua:6-21`；`GuanShiFu.lua:8-15` + `selector.card.GuanShiFuCardSelector.lua:6-16`（排除贯石自身）；`ZhangBaSheMao.lua:9-25`（ACTIVE+PASSIVE，min/max=2）
  - `CiXiongShuangGuJian.lua:11-18`（守方选择器、可取消）、`QiLinGong.lua:5-12`、`HanBingJian.lua:5-9`、`GuDingDao.lua:5-7`（LOCK）、`ZhuQueYuShan.lua:5-10`（ASK 转火杀）、`QingLongYanYueDao.lua:6-8` + `basic.Sha.lua:14`
  - 方天 `basic.Sha.lua:60-77`（`handCnt - selectedCntWithoutMuNiu == 0` 时上限 3）与 `selector.seat.FangTianTargetSelector.lua:6-22`；仁王/藤甲/白银各自 `.lua:5-7`（均 LOCK）；青釭 `QingGangJian.lua:5` + `module.game.seat.PlayerSeat.lua:3213-3220`（防具效果前判忽略）
- 官方文本依据：藤甲 `spell_desc` SpellId=88 `Desc` 原文「防具效果：锁定技，【南蛮入侵】、【万箭齐发】和普通【杀】对你无效。每次受到火焰伤害时，该伤害+1」（`DescDetail` 为空）；铁索传导参考官方 FAQ <https://bug.sanguosha.com/?mod=view&id=29277>（传修正后伤害与属性，后续目标各自结算修正）；耀武 495 正文与 `DescDetail`（红杀伤害后来源选回血或摸牌，满血不能选回血）。
- AI 适配（`AiPlayerController`/`SelfPlayRunner`，不硬编码新身份逻辑）：优先穿装备（连弩在手牌杀≥2 时 85 分，武器按新射程加分 `60+range*3` 且优于旧射程，空防具槽 55 分）；贯石按保留价值排序选最低 2 张且总价值≤68（目标体力≤2 放宽至≤90）才发动；丈八在手牌≥2 且有射程内敌目标时选最低价值 2 张以 `action="zhangba"` 交由 `SelfPlayRunner` 调 `engine.playVirtualSha`（PLAY 请求 `maxCount=2`）。

## 3. 标准包 26 将清单与“26 将 → 触发时机”简表（技能本体本轮均不实现）
- 筛选口径：`character.json` 中 `exType="GCETNormal"` 原始共 **27 行**（魏 7、蜀 7、吴 8、群 5），剔除 `CharacterId=1742` 后正式 **26 将**（魏 7、蜀 7、吴 8、群 4）。
- 文本来源字段（全表统一，数据逐行取自 datapack）：`app.config.character.json.Spell` 基础 SpellId → `app.config.spell_desc.json` 的 **`Name`（技能名）与 `Desc`（正文）**，FAQ 在 **`DescDetail`**（26 将对应行 `DescModify` 均为 `""`，不取 685+ 界突破同族 ID）；`country` 1魏/2蜀/3吴/4群。主公技判定：`Desc` 含“主公技”仅刘备激将、孙权救援、曹操护驾三项。
- 下表“本轮状态”指武将技能本体：全部为**仅枚举预留**；时机后 `✓` 含义同 §1（框架调度点已接线并实测），故框架入口状态均为“框架已通/可复用装备同机制验证”。

| CharacterId | 武将 | 势力 | 体力 | 技能名(SpellId) | 主公技 | 所需触发时机 | 本轮状态 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | 刘备 | 蜀 | 4 | 仁德(31)、激将(32) | 是(激将) | ACTIVE_SKILL✓（仁德）、LORD_SKILL✓/LORD_SKILL_REQUEST✓（激将） | 仅枚举预留 |
| 2 | 关羽 | 蜀 | 4 | 武圣(33) | 否 | CARD_CONVERT✓ | 仅枚举预留 |
| 3 | 张飞 | 蜀 | 4 | 咆哮(34) | 否 | CARD_LIMIT✓ | 仅枚举预留 |
| 4 | 诸葛亮 | 蜀 | 3 | 观星(35)、空城(36) | 否 | ACTIVE_SKILL✓（观星）、TARGET_PROHIBIT✓（空城） | 仅枚举预留 |
| 5 | 赵云 | 蜀 | 4 | 龙胆(37) | 否 | CARD_CONVERT✓ | 仅枚举预留 |
| 6 | 马超 | 蜀 | 4 | 马术(70)、铁骑(38) | 否 | DISTANCE_CALC✓（马术）、CARD_TARGETING✓/TARGET_RESPONSE✓（铁骑） | 仅枚举预留 |
| 7 | 黄月英 | 蜀 | 3 | 集智(39)、奇才(40) | 否 | CARD_USE_DECLARED✓（集智）、ATTACK_RANGE_CALC✓（奇才） | 仅枚举预留 |
| 8 | 孙权 | 吴 | 4 | 制衡(53)、救援(54) | 是(救援) | ACTIVE_SKILL✓/CARD_LOST✓（制衡）、RECOVER✓/LORD_SKILL✓（救援） | 仅枚举预留 |
| 9 | 甘宁 | 吴 | 4 | 奇袭(57) | 否 | CARD_CONVERT✓ | 仅枚举预留 |
| 10 | 吕蒙 | 吴 | 4 | 克己(63) | 否 | PHASE_DISCARD_SKIP✓ | 仅枚举预留 |
| 11 | 黄盖 | 吴 | 4 | 苦肉(62) | 否 | ACTIVE_SKILL✓、HP_LOSE✓（非伤害失去体力） | 仅枚举预留 |
| 12 | 周瑜 | 吴 | 3 | 英姿(55)、反间(56) | 否 | DRAW_BUFFER✓/PHASE_DRAW_START✓（英姿）、ACTIVE_SKILL✓（反间） | 仅枚举预留 |
| 13 | 大乔 | 吴 | 3 | 国色(60)、流离(61) | 否 | CARD_CONVERT✓（国色）、TARGET_MODIFY✓（流离上限） | 仅枚举预留 |
| 14 | 陆逊 | 吴 | 3 | 谦逊(58)、连营(59) | 否 | TARGET_PROHIBIT✓（谦逊）、CARD_LOST✓（连营） | 仅枚举预留 |
| 15 | 孙尚香 | 吴 | 3 | 枭姬(41)、结姻(69) | 否 | EQUIP_LOSE✓/CARD_LOST✓（枭姬）、ACTIVE_SKILL✓/RECOVER✓（结姻） | 仅枚举预留 |
| 16 | 曹操 | 魏 | 4 | 奸雄(42)、护驾(43) | 是(护驾) | DAMAGE_AFTER✓（奸雄）、LORD_SKILL✓/LORD_SKILL_REQUEST✓（护驾） | 仅枚举预留 |
| 17 | 司马懿 | 魏 | 3 | 反馈(47)、鬼才(48) | 否 | DAMAGE_AFTER✓（反馈）、JUDGE_REPLACE✓（鬼才） | 仅枚举预留 |
| 18 | 夏侯惇 | 魏 | 4 | 刚烈(49) | 否 | DAMAGE_AFTER✓、JUDGE_BEFORE✓/JUDGE_AFTER✓（刚烈） | 仅枚举预留 |
| 19 | 张辽 | 魏 | 4 | 突袭(44) | 否 | PHASE_DRAW_START✓（skipDraw） | 仅枚举预留 |
| 20 | 许褚 | 魏 | 4 | 裸衣(50) | 否 | PHASE_DRAW_START✓/DRAW_BUFFER✓、DAMAGE_BEFORE✓（加伤累加已测） | 仅枚举预留 |
| 21 | 郭嘉 | 魏 | 3 | 天妒(51)、遗计(52) | 否 | JUDGE_AFTER✓（天妒）、DAMAGE_AFTER✓（遗计） | 仅枚举预留 |
| 22 | 甄姬 | 魏 | 3 | 洛神(45)、倾国(46) | 否 | JUDGE_BEFORE✓/JUDGE_AFTER✓（洛神）、CARD_CONVERT✓（倾国） | 仅枚举预留 |
| 23 | 华佗 | 群 | 3 | 急救(64)、青囊(65) | 否 | CARD_CONVERT✓（急救）、ACTIVE_SKILL✓/RECOVER✓（青囊） | 仅枚举预留 |
| 24 | 吕布 | 群 | 4 | 无双(66) | 否 | RESPONSE_LIMIT✓（出闪需 2 张已通；决斗需 2 杀见 §4） | 仅枚举预留 |
| 25 | 貂蝉 | 群 | 3 | 闭月(67)、离间(68) | 否 | TURN_END（闭月，枚举预留）、ACTIVE_SKILL✓（离间） | 仅枚举预留 |
| 26 | 华雄 | 群 | 6 | 耀武(495) | 否 | DAMAGE_AFTER✓（红杀属性/来源上下文已通） | 仅枚举预留 |

- **1742 排除说明**：原始第 27 行为 `CharacterId=1742, Name="体验二号", exType="GCETNormal", hp=4, gender=1, country=4, Spell=[3834,3835]`（技能名 `技一`/`技二`），属测试占位武将/占位技能名，按拍板 2 排除并单列。
- **袁术不加入依据**：`character.json` 中袁术（CharacterId=104）`exType="GCETLei"`（另有 CharacterId=2102 `GCETQuan` 等版本），均非 `GCETNormal`，不在标准包 `GCETNormal` 筛选集内。
- **官网交叉核对**：2026-12 官网 <https://x.sanguosha.com/hero> 内嵌 `const heros`（687 条）按 `level_one_general_lamp_txt=="标准"` 恰得 26 人（gid 1–26），与上表武将名/体力逐项 0 差异（含 26 号华雄 6 体力耀武，见 `/hero/26.html`）。

## 4. 与官方/Lua 差异、TODO 接口与遗留
- 藤甲按拍板 1/3：无火伤免疫，只有火伤+1；青釭+火杀可命中藤甲且不+1（防具被无视）。火攻牌本体留 M3-2B/军争补全。
- 丈八转化杀颜色：两红取红杀、两黑取黑杀、红黑混色取 `Suit.UNKNOWN` 无色杀（不被仁王盾挡）；主动杀 `shaUsed+1`，南蛮/决斗/借刀/青龙响应走子帧不占 `shaUsed`；材料牌各入弃牌堆恰好 1 次，虚拟牌本体不入弃牌堆（`CardFrame.moveLeftoversToDiscard` 按 `materialUids` 清理）。
- 无双：`RESPONSE_LIMIT` 需 2 张闪已接入杀出闪链路并实测通过；决斗中需 2 张杀未改 `applyDuel`（保留 M3-1 每次 1 杀闭环），列 M3-2B 接入项。
- 判定：栈路径 `JudgeCardFrame` 与八卦统一走 `JudgeRunner`（`JUDGE_BEFORE`→抽 1 张 1 次 `JUDGE_FLIP`→`JUDGE_REPLACE` 替换 `effectiveFlipped` 不重翻→原判与替换/生效牌各入弃牌堆 1 次→1 次结果→1 次 `JUDGE_AFTER`）；旧手动非栈 `processJudgeArea` 保留 M3-1 原逻辑未改。
- 铁索传导与直伤：铁索只传修正后数值与火/雷属性，下家各自跑 `dealDamage`；坐骑首行 `CETNormal` 已按实测定；AI 敌我判断沿用既有身份可读简化（未新增身份推断规则）。
- `SkillCapabilityTodo`（纯接口、不实现不调用，M3-2B 按需实现，本轮不为它重构结算）：① `reorderDrawPileTop(Player, List<Card>)`（观星看/重排牌堆顶）② `giveCardsToTarget(Player from, Player to, List<Card>)`（仁德/遗计/结姻定向交牌）③ `loseHpByCost(Player, int)`（苦肉非伤害失去体力）④ `redirectOrTransferTargetCards(SkillContext, Player toSeat)`（流离/反馈/刚烈区域选牌流转）⑤ `retargetSkillUse(SkillContext, List<Integer> newTargetSeatIds)`（流离把本次目标座位整体改写；本轮 `TARGET_MODIFY` 仅接 `maxTargets` 上限数值）。决斗需 2 杀亦列 M3-2B TODO。

## 5. 单测清单（基线 87 → 实测 133，新增 46 ≥ 32，旧断言零改动）
- `EquipmentSkillM32ATest`（29 项，覆盖每件装备正向+边界与补充 B 点名项）：
  - `weaponRangesAndSlotMappingsCoverAllElevenWeapons`、`lianNuAllowsMultipleShaAndBoundaryWithoutIt`、`ciXiongTargetDiscardBranchAndOwnerDrawBranch`、`ciXiongBoundarySameGenderDoesNotTrigger`、`qingGangPlusRenWangIgnoresArmorBlackShaHits`、`renWangBlocksBlackShaButNotRedOrColorless`
  - `qingGangPlusTengJiaNormalBypassAndFireNoBonus`、`tengJiaNormalShaAndAoeImmunity`、`tengJiaFirePlusOneAndChainPropagationAndDirectFire`、`zhuQueConvertsNormalShaToFireAndBoundaryDecline`、`fangTianLastHandCardHitsThreeTargetsAndBoundaryExtraCard`、`qiLinDiscardsChosenHorseAfterDamageAndBoundary`
  - `guanShiDiscardsTwoCardsAfterDodgeAndBoundaryWeaponExcluded`、`hanBingDiscardsUpToTwoCardsPreventDamageAndPassBoundary`、`baiYinClampsDamageToOneAndQingGangBypassesCap`、`baiYinHealsOnReplaceGuoHeShunShouAndBoundaryFullHp`、`baiYinDyingOrDeathCleanupDoesNotReviveOrHealDead`、`guanShiDiscardingBaiYinArmorTriggersBaiYinHeal`
  - `qingLongChaseShaUsesHandShaWithoutExtraShaUsedCount`、`baguaRedJudgeDodgesWithoutHandCardAndBlackJudgeStillAllowsHandShan`、`qingGangSuppressesBaguaJudgeEntirely`、`zhangBaActiveTwoCardsVirtualShaMaterialOnceAndColorRules`、`zhangBaInvalidPrecheckHasZeroSideEffects`、`zhangBaResponseToNanmanConsumesPairWithoutShaUsed`
  - `horsePlusAndMinusSeatDistanceAndFloorOne`、`treasureSlotTypeId7AndNoMuniuOrHuogongInStandardDeck`、`mountCardOfSpellIdsAndBaiYinDamageAfterDyingOrder`、`baguaBlackJudgeAloneFailsAndNoDodgeNoDamageShield`、`guDingBonusOnlyWhenVictimHandEmptyStandalone`
- `SkillFrameworkM32ATest`（17 项，覆盖 6 标签/34 时机、排序链、累加改值、青釭前置防跳过、各预留入口、AI 与自对局）：
  - `allRequiredTriggerTimingsAndSkillTagsExist`、`sameTimingOrderIsDeterministicByMicroPhaseOriginSlotRingSeatSkill`、`luoYiStubPlusGuDingPlusTengJiaAdditiveDamageAndBaiYinClamp`、`qingGangIgnoreArmorCheckedBeforeArmorSkillInSameTimingAndProvider`、`distanceCalcAndAttackRangeCalcReservedHooksWorkWithFloor`
  - `targetProhibitAndGeneralTargetModifyHooksAffectPlayCard`、`responseLimitSupportsTwoShanRequirementForWushuang`、`cardLostCardGainedHpLoseRecoverAndTurnScopedStateWork`、`phaseDrawStartSkipDrawAndDrawBufferAndKejiDiscardSkip`、`cardConvertActiveSkillLordSkillAndLordOnlyTagWork`
  - `judgeRunnerReplaceDoesNotReFlipAndDiscardsEachCardOnce`、`skillStateLimitedAwakeningFlagsAndSkillCardTraceStability`、`aiPrioritizesWeaponArmorAndScoresGuanShiAndZhangba`、`selfPlayUsesEquipmentInAiHandsAndSameSeedReproducesTrace`、`fiveSeedsBatch100EachAllFinishNoExceptionsNoLimitsNoIllegalAi`
  - `generalAndEquipmentSkillsShareBusOnCardConvert`、`cardIneffectiveTimingSkipsDamageDyingAndDodgedEvents`
- 旧测试保护：既有 13 个测试类 87 项原断言未删改，`oldtests_before.sha` 15 个测试文件 SHA-256 校验全部不变。

## 6. 验收实测汇总
- 全量单测：`./gradlew build test --no-daemon` → `BUILD SUCCESSFUL`；JUnit XML 汇总 **`tests=133, failures=0, errors=0, skipped=0`**（15 个测试类 = 旧 13 类 87 项 + 新 29 + 新 17），133 ≥ 119。
- 500 局自对局（JUnit 内 5×100 + 外部 CLI `--games 100` 5 种子均跑通）：合计 500/500 正常结束，`exception=0`、`maxRoundsExceeded=0`、`maxStepsExceeded=0`、`aiIllegal=0`，三阵营胜率均 >0。CLI 5 种子明细：
  - `20261228`：avgSteps=352.38/max=846，avgRounds=13.02/max=44，maxStack=5，主忠83/反15/内2；`8888`：351.36/789，12.54/41，maxStack=5，82/17/1
  - `12345`：300.26/662，10.94/26，maxStack=5，80/17/3；`99999`：318.79/977，11.63/45，maxStack=6，80/18/2；`20270101`：361.76/861，13.13/37，maxStack=5，85/12/3（字段依次同首项 avg/maxSteps、avg/maxRounds）
- 同种子可复现：同种子两次完整自对局 `traceHash` 与 `stateTrace` 全等（单测断言），且样本内 AI 主动穿装备 >20 次；同时机假绑定顺序测试与旧 `AiSelfPlayAndLimitsTest` 同种子测试均通过。
- 界面回归（Xvfb 软渲染实测）：大厅 B3 两次 `firstFrameMs=638.9 / 650.7`、`avgFps=60.00`（p99Ms=16.71），截图与 `docs/shots/hall/1_hall_t0300ms.png` **MAD=0.000000**（≤0.5/255）；`--screen sk` 首帧 `firstFrameMs=432.0ms`（<1s）、`avgFps=59.65`（≥55）、`playFps=60.00`。
- 静态与红线：`check_core_pure.sh` → **PASS**（core 102 个 class 无 libGDX 引用）；`core/src` main/test 无 `/workspace` 字符串；P3C 自检本轮新改文件强制项 0（4 处超宽行已折行清零，main+新测试无 >120 字符行）；`game`（28 项）、`data`（10683 项）、rules/build（16 项）、旧测试（15 项）四组 SHA-256 全部不变；收尾已停 Gradle daemon 并确认无残留 Java/Xvfb 进程。
