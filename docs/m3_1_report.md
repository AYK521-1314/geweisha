# M3-1 单局完整流程、结算栈与简单 AI 报告（2026-12-28）

## 1. 验收总表与红线核对

| 验收项 | 实测结果 | 结论 |
| --- | --- | --- |
| `./gradlew build test --no-daemon`（src 根，默认不跳过集成测） | rc=0，BUILD SUCCESSFUL；全部 XML 汇总 `tests=60, failures=0, errors=0, skipped=0` | PASS |
| 单测数量与构成 | 共 **60**：M3-0 纯单测 27 + M3-1 **新增纯单测 32（≥25）** + 真实 datapack 集成测 1；纯单测合计 59 | PASS |
| C4 显式 skip 开关（不用于刷绿） | `-Psgs.skipDatapackTest=true` 实测 `tests=60, failures=0, skipped=1`；随后重跑默认 `build test` 恢复 XML `skipped=0` 留档 | PASS |
| C5 M3-0 旧单测保持 | 27 个旧单测中除 C3 特批的 1 处胜负断言外全部零改动通过（哈希比对确认测试文件仅 `ShaShanTaoAndModelTest` 变化） | PASS |
| 100 局自对局（`SelfPlayRunner`，无 libGDX） | `finished=100, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, aiIllegal=0`；三方胜率 77%/21%/2% 均非 100% | PASS |
| 跨种子稳定性 | 5 组基种子 ×100 共 **500 局**全部正常结束（0 异常/0 双上限触发/0 AI 非法尝试），合计胜场 374/107/19 | PASS |
| 同种子可复现 | 同种子两次单局与两次 30 局批量的 `traceHash`（事件流+终局状态 SHA-256）及 `stateTrace` 完全一致；AI 包 grep 无 `Random`/时钟源 | PASS |
| `bash scripts/check_core_pure.sh` 与硬编码 | `PASS: core (66 个 class) 无 libGDX 引用`（M3-0 为 46）；`core/src` 全文 grep `/workspace` **0 命中**（datapack 路径经参数或相对路径 canonicalPath 注入） | PASS |
| 大厅 B3 基线（最新 jar，`xvfb-run`+显式 `-D`） | rc=0、`ok:true`、与 `docs/shots/hall/1_hall_t0300ms.png` **MAD=0.000000**、`firstFrameMs=701.1ms`（<1s）、`avgFps=60.00` | PASS |
| `.sk` 屏（`--screen sk --sk-step 0 --auto`） | rc=0、`ok=true`、`firstFrameMs=487.4ms`（<1s）、`avgFps=59.65`（≥55）、`playFps=60.00` | PASS |
| 文件保护与环境 | `sk_b1.json`/`sk_heads.tsv`/`skills.tsv`/`version.json` SHA-256 全 OK；`game/src` 27/27 源文件哈希未变（M1/M2 与 `settings.gradle`/`game`/`tools` 构建脚本零改动）；结束后 `./gradlew --stop`，`ps` 精确匹配 **0 个 Java/Xvfb 进程** | PASS |
| 代码规范与评审技能 | 按 `find-skill` 匹配加载 `ai-code-review` 跑六阶段守门 + `java-coding-standards` 的 `check_java_style.py --strict`：新改 main 文件 P3C **强制项 0 命中**（仅 4 处推荐级 JAVA-017 方法行数提示保留），prescan `secrets=[]` | PASS |

## 2. 模块结构、结算栈与 Request 接口

- 包根 `com.sgsreplica.core.sgs`：新增 `resolution`（`AbstractResolutionFrame`/`ResolutionStack`/`CardFrame`/`WuxieWindowFrame`/`DyingFrame`/`ChainPropagateFrame`/`JudgeCardFrame`/`Request`/`RequestType`/`RequestDecision`/`PlayerController`）与 `ai`（`AiPlayerController`/`StandardDeck`/`SelfPlayRunner`）两包、`rule/TrickRules`；扩展 `GameEngine`/`GameConfig`/`Card`/`TurnFlags`/`Player`（`chained`）/`EventBus`/`EventType`/`DefaultJudgeEffect`。
- 结算栈采用 `ArrayDeque` 栈顶优先（非 Java 递归），父帧先推进 `stage/cursor` 再压子帧；子帧执行时压在其上方先结算，弹栈后回到父帧保留游标精确续跑。铁律：**压了子帧的一帧当步一律返回 `false`**，只有在本帧确为栈顶时才收尾弹栈，避免重复 `finishFrame`/`CARD_RESOLVE` 或二次判定。

```text
SelfPlayRunner / UI(后续 M3-3)                GameEngine.playCard / recastCard / step
            │  respond(state, Request)                    │ 预检(零副作用 TargetPlan)
            ▼                                             ▼ 通过后移除手牌, 发 CARD_USE/CARD_TARGETED
┌───────────────────────────┐   驱动   ┌──────────────────────────────────────────────┐
│ PlayerController (AI 实现)│ ◄─Request│ ResolutionStack.run (maxFrames=512,           │
│ 无状态, 平分 uid/seat 升序│ Request  │                    maxStepsPerRun=200_000)     │
└───────────────────────────┘ Decision└──────────────────────────────────────────────┘
   栈底 → 栈顶:  CardFrame(多目标游标) ─压→ WuxieWindowFrame(链深 N, 每出一张重计一圈 pass)
                                              └─效果结算插入 DyingFrame(濒死求桃/酒自救)
   杀/酒杀/借刀、普通锦囊、AOE 共享 CardFrame；闪电/火杀伤害触发铁索时压 ChainPropagateFrame；
   判定阶段(stack 模式)按逆序入 JudgeCardFrame：判定前无懈窗 → BEFORE → 翻牌 → FLIP → AFTER → 效果。
   EventBus：priority 降序 → seq 升序不变；支持监听器内同步嵌套 publish，深度上限默认 64，超限在写 history 前抛异常。
```

- `Request` 不可变字段：`type`（`PLAY/SHAN/SHA/PEACH/NULLIFICATION/CHOOSE_CARDS/CONFIRM`）、`requesterSeatId`、`sourceSeatId`、`targetSeatId`、`candidates`（不可变牌列表）、`minCount/maxCount`、默认 `timeoutMs=15000`、`timeoutDefault`（`minCount>0` 取前 min 张否则 pass）、`Map<String,String> context`。
- `PlayerController.respond(GameState, Request)` 为 `@FunctionalInterface`（接口已为 M3-3 UI 预留），返回不可变 `RequestDecision(uids, targetSeatIds, action)`（`action` 为 `use/pass/recast`）。`askController` 统一收敛恶意应答：无候选且 `minCount=0` 直接超时默认（不再回调）；剔除候选外 uid、去重、截断至 `maxCount`、不足 `minCount` 按候选顺序补足。

## 3. AI 决策规则与自对局统计

- **AI 模型**：`AiPlayerController.SHARED` 单例**无内部可变状态、零随机源**，平分按 `cardUid` 或 `seatId` 升序 tie-break。出牌优先级：穿更优武器/空槽装备（55–60 分）→ 残血吃桃 → 无中 → 杀（只在 R08 射程内挑敌意高血少者，目标 HP≥2 且酒未用时先喝酒）→ 过河/顺手（顺手预判 `sd<=0` 有牌敌目标）→ 乐不思蜀/兵粮（压制敌方）→ 决斗（己方杀数 ≥ 目标杀数或目标血≤1）→ 南蛮/万箭（`aoeBenefit>0`）→ 桃园（友伤≥敌伤）→ 五谷（手牌≤3 补资源）→ 铁索（有属性杀横置 1–2 敌，否则 `recast` 摸 1）→ 借刀（选 A 拒杀交武器的 A/B 组合）。
- **响应规则**：杀/闪/南蛮/万箭有响应牌即出；借刀仅当持刀者对受害者有敌意才出杀（否则交武器）；无懈只在 `chainDepth=0` 对己方关键锦囊或低血被 AOE 针对且缺响应时打出（不主动抬第 2 层无懈）；求桃自救优先酒再桃，主公由主忠方救，其余仅救己方；弃牌按保留分升序弃最无用牌。
- **敌我简化**：本轮武将技能未做，AI 直接读引擎身份做全知简化（主忠一伙、反贼一伙；内奸先除反贼，只剩主公与内奸存活时敌对主公）。M3-2/M3-3 接身份暗置与武将技能后再改情报接口。
- **保护上限与统计**：`maxRounds=120`（`GameConfig.withLimits` 可调）；`maxStepsPerGame = maxRounds × playerCount × (maxActionsPerTurn+16) = 129600`，超限立即返回 `finishedNormally=false` 与原因（全 pass 僵局在 `withLimits(3,50)` 单测中以 `MAX_ROUNDS_EXCEEDED` 终止）。

| 批次（每组 100 局，HP4 白板 5 人身份局，`StandardDeck`） | finished/异常/超限/AI 非法 | 平均步数 / 最大步数 | 平均轮数 / 最大轮数 | 最大栈深 | 胜场（主忠/反贼/内奸）与胜率 |
| --- | --- | --- | --- | --- | --- |
| 默认基种子 `20261228`（单测与 CLI 实测一致） | 100 / 0 / 0 / 0 | 451.80 / 1410 | 16.79 / 56 | 4 | 77 / 21 / 2（77% / 21% / 2%） |
| `8888` / `12345` / `99999` / `20270101` 四组百局 | 全部 100/0/0/0 | 470.62 / 428.40 / 425.99 / 474.16 | 最大轮数 64 / 62 / 55 / 50 | 3–4 | 内奸胜场分别 8 / 3 / 4 / 2，三方均非 0 |
| 五组合计 500 局 | **500 正常结束，0 异常，0 超限，0 AI 非法** | 平均约 450.19 步 | — | ≤4 | **374 / 107 / 19（74.8% / 21.4% / 3.8%）** |

- 自对局 headless 入口：core 内 `SelfPlayRunner.main(String[] args)`（支持 `--games` / `--seed`，经 `java.util.logging.Logger` 输出汇总，符合 P3C 日志规约，运行参数示例 `--games 100 --seed 20261228`）。

## 4. rule_spec 未覆盖牌的官方来源对照（落实 C2 修正）

- 下文 `lua/` 指 `/workspace/data/lua_src/lua/` 下扁平包名文件；datapack 指 `/workspace/data/datapack/config/`。`app.enum.SkillId.lua` 确认 `SpellId == SkillId`（杀 1/闪 2/桃 3/顺手 4/过河 5/五谷 6/无中 7/决斗 8/南蛮 9/万箭 10/闪电 11/桃园 12/无懈 13/借刀 14/乐不思蜀 15 在 2–16 行；酒 82 在 83 行、兵粮 84 在 85 行、铁索 85 在 86 行）。
- `app.config.spell_desc.json`（约 3.3MB 单行 JSON）统一按 **`SpellId`** 字段定位并核对 `Name/Desc/DescDetail`（不引用物理行号）；`app.config.cards.json`（约 397KB）按 `SpellId/TypeID` 核对装备槽位与属性。

| 牌 / 规则点 | 本实现采用的官方依据（文件:行号 与 datapack SpellId） | 落地口径 |
| --- | --- | --- |
| 酒（次数、自救） | `app.config.spell_desc.json` `SpellId=82` `Desc`（下一张杀伤害+1、每回合限 1 次、濒死对自己回 1）；`lua/app.skill.normal.basic.Jiu.lua:55-58`（`DATA_USE_JIU_TIMES>0` 限用）、`230-234`（`targetIds[1]==seat.seatId` 时才映射 `SkillId.TAO`） | 出牌阶段 `jiuUsed<1` 且仅对自己，设 `shaDamageBonus=1` 在下杀消费；濒死 `DyingFrame` 仅自救者候选追加手牌酒（他人即使持酒也不出酒候选） |
| 无懈可击（对象与链） | `spell_desc` `SpellId=13`（“令 1 张锦囊牌的 1 个目标无效”）；`lua/app.skill.normal.jinnang.WuXieKeJi.lua:23-25`（顺手/过河/借刀/五谷/决斗提示）、`27-28`（乐不思蜀/铁索/闪电**即将判定时**提示）、`29-33`（无懈对无懈）、`35-36`（南蛮/万箭为某角色用无懈） | 按 `(锦囊, 当前目标)` 开窗口；第 k 张无懈抵消第 k-1 层；南蛮/万箭逐目标询问；链长奇数抵消、偶数保留，所有无懈统一入弃牌堆且每张发 `CARD_USE`（`chainDepth`/`counterForCardUid`） |
| 乐不思蜀（判定与禁同名） | `spell_desc` `SpellId=15`（非红桃跳出牌）；`lua/app.skill.normal.jinnang.LeBuSiShu.lua:9`（`targetCanBeSelf=false`）、`13-38`（`judgeSuccessColor={2,3,4}`、`OU_XIANG_XIAO_LE` 优先 false、BOSS 三兽反转一次）；`lua/app.skill.selector.seat.LeBuSiShuTargetSelector.lua:10`（`hasJudgeSkill` 禁同名） | 不能对自己用；判定区禁第二张乐；非红桃写入 `skipPhase(PLAY)` 由阶段机消费一次（红桃不跳）；藕香/BOSS 技能分支已写纯函数供后续武将技能挂载 |
| 兵粮寸断（判定/同名/距离） | `spell_desc` `SpellId=84`（**不为梅花跳过摸牌**、文字写“距离为 1”）；R06（`rule_spec` 非梅花码 1/2/3 为 true）；`lua/app.skill.selector.seat.BingLiangCunDuanTargetSelector.lua:35-36`（禁同名）、`28-29,56-57`（无断粮技能时 `getSeatDistance <= 0`） | R06 true 即跳 DRAW，与官方 Desc“不为梅花跳过摸牌”方向完全一致（消除 M3-0 D3 命名方向疑问）；禁同名、禁自己；距离按 Lua `<=0` 作用于 R02 `dis`，差 1 口径见 §6 待确认项 D2 |
| 顺手 / 过河区域与距离 | `spell_desc` `SpellId=4` `DescDetail`（区域含手牌、装备、判定区，“距离为 1”）、`SpellId=5` `DescDetail`；`lua/app.skill.normal.jinnang.ShunShouQianYang.lua:11`（`distanceLimit=true`）；`lua/app.skill.selector.seat.TargetSelector.lua:523,674`（走 `isInAttackDistance`）；`GuoHeChaiQiao.lua:16`（`DECIDE|EQUIP|NORMAL`） | 过河不限距离但目标 `cardsInAreas` 须非空；顺手默认上限 `shunshouMaxDistance=0`（同 §6 D2 口径差说明）；候选=手牌+按 `EquipSlot` 序 5 装备+判定区，来源 `CHOOSE_CARDS` 选 1，装备被拆发 `EQUIP_CHANGE(removed)` |
| 五谷 / 无中 / 桃园 / 南蛮 / 万箭 / 决斗 / 借刀 | `spell_desc` `SpellId=6`（亮存活数牌、每人选 1）、`7`（自己摸 2）、`12`（全员回 1）、`9/10`（打出杀/闪否则 1 伤、“打出”非使用）、`8`（目标先出杀交替，“打出”类似弃置）、`14`（首目标有武器，min=max=2）；`lua/app.skill.normal.jinnang.JieDaoShaRen.lua:6-8`、`JieDaoShaRenTargetSelector.lua:60` | 五谷 `stage 0` `revealFromDrawPile(aliveCount)` 并逐目标选 1，余牌与五谷入弃牌堆；南蛮/万箭/决斗的“打出”发 `CARD_PLAY(respond=...)` 不占 `shaUsed`；借刀校验 A 有武器、B 在 A 的 R08 射程内，帧只结算 A 一次，`CARD_TARGETED` 仍发 A、B 两人；A 出杀可被 B 出闪抵消，拒杀则武器转给借刀者 |
| 延时锦囊无懈与铁索/闪电 | `spell_desc` `SpellId=11`（黑桃 2–9 受 **3 点雷电伤害**、未中移下家判定区）、`SpellId=85`（1–2 目标横置或重置、可重铸摸 1）；`lua/app.skill.normal.jinnang.TieSuoLianHuan.lua:6-11`（`minTargetCnt=0, maxTargetCnt=2, USE|RESET, targetCanBeSelf=true`）、`28,35`（R07 状态检查）；`TieSuoLianHuan` 铁索目标上限直接复用 R07 | 铁索 `1..tiesuoTargetLimit`（`FU_YAN` 限 1 仍合法，R07 `cardEnable=false` 限 0）；`recastCard` 发 `CARD_RECAST` 摸 1 不发 `CARD_USE`；闪电中 3 血且 `nature="thunder"`，未中发 `JUDGE_CARD_TRANSFER` 移到下一家**存活**座位判定区 |
| 装备范围与坐骑槽位 | `app.config.cards.json`（TypeID 3=武器、4=防具、5=-1 马：赤兔/大宛 SpellId 17/19、6=+1 马：的卢/绝影 SpellId 20/21）；`spell_desc` `SpellId=23/25/28/29/30` 范围 1/2/3/4/5 | `equipSlotOrNull`：3→WEAPON、4→ARMOR、5→HORSE_MINUS、6→HORSE_PLUS；`weaponRangeOf` 按 SpellId 查表；颜色一律 `Suit` 推导不读 datapack `Color` |
| 身份胜负 | 客户端 `lua/app.manager.game.GameManager.lua:4964,5000` 仅解析服务端下发的 `GameResultData`，客户端 Lua 无胜负计算公式 | 按用户 C3 拍板实现官方标准胜负（服务端规则属 C3 需求指定依据） |

## 5. M3-0 接口扩展、C1–C5 与特批断言披露

- **向后兼容策略**：`GameEngine` 只有在 `controllers` 非空（`stackResolutionEnabled=true`）或显式调用 `playCard` 时才走新结算栈。M3-0 无控制器调用的 `useSha/respondShan/declineShan/respondTaoInDying/passPeachInDying/processJudgeArea/step` 保持原行为与事件语义（除下述 C3 胜负规则）。`step` 在阶段主体与栈 drain 后若当前回合角色已死亡（回合内死亡且未触发全局结束），跳过其剩余阶段直接轮转至下一存活座位（新增单测覆盖闪电炸死自己场景）。
- **新增 API 与枚举（均为新增不改原签名语义）**：`GameConfig` 扩展第 8–12 参（旧 7 参委托默认值 1/0/0/120/200，`withLimits` 不可变复制）；`EventType` 在原 17 项后追加 `CARD_RESOLVE/CARD_CANCELLED/DYING_START/DYING_END/EQUIP_CHANGE/CARD_REVEAL/CARD_RECAST/JUDGE_CARD_TRANSFER`（原 ordinal 不变）；`JudgeEffect.JudgeActionContext` 新增 3 个 default 方法（旧自定义实现不破坏）；`Card` 增加锦囊/酒常量与判定方法、`Card.of` 补全 SpellId 与装备 typeId；`Player` 增 `chained`（`toTraceString` 末尾追加 `chained=` 字段，旧事件 trace 不变）。`EventBus` 由布尔锁改为 `depth/maxDepth`（C5），原优先级与 seq 排序不变。
- **C1/C2/C3/C4/C5 落实**：C1 无懈按 R07 原文优先级（座位禁用 0 > FU_YAN 1 > baseMax=1）且不额外收紧锦囊种类；C2 所有 rule_spec 无原文牌均查官方 Lua+datapack 并在 §4 标注来源（仅铁索属性传导数值因官方 Desc/Lua 未展开而按标准通用规则补充并标推定）；C3 胜负按官方标准、C4 默认集成测不跳过、C5 嵌套深度上限 64 全部落实。
- **C3 特批旧断言改动明细（唯一改动的 M3-0 测试方法）**：`ShaShanTaoAndModelTest.soleRebelDiesTriggersRebelWipeWin`（4 人 preset4，内奸存活时杀掉唯一反贼）末尾原先断言 `assertTrue(e.getState().isGameOver())` 且 `winner==Identity.LORD`；现改为先断言 `assertFalse(isGameOver(), "C3 官方标准：内奸仍存活时仅反贼全灭不立即结束")`，再对存活内奸 `dealDamage(traitor, attacker, 20)` 并循环 `passPeachInDying()` 直至死亡，随后断言 `traitor.isDead()`、`isGameOver()`、`winner==Identity.LORD` 及 `GAME_OVER` 事件。其余 26 个旧测试方法与该方法前半段脚本均未改动。

## 6. 与 rule_spec / 官方的差异与待确认项（不悄悄改）

| 编号 | 差异 / 冲突点 | 本实现处理与影响 | 状态 / 建议 |
| --- | --- | --- | --- |
| D1（承 M3-0） | R08 `isInAttackRange` 严格 `<`，相邻无武器 `dis=1, range=1` 时 `1<1=false` | `playCard` 杀与借刀次目标、AI 预判全部严格走 R08 `<`；因此**无武器也无 -1 马时不能杀邻座**，需配武器范围≥2（青釭 2 可杀 dis=1）或 -1 马（dis 降为 0） | **已修**（依官方规则更正为 `dis<=range`，见 `m3_1_fix_report.md`） |
| D2（新增） | **兵粮/顺手距离差 1 口径**：`spell_desc` 写“距离为 1”，但 Lua 用 `getSeatDistance<=0`，而 R02 `seatDistance` 公式 `dis=baseDis-attackDis+defenseDis` 在 5 人邻座无马时为 `1` | `GameConfig` 默认 `shunshouMaxDistance=0`、`bingliangMaxDistance=0` 忠实套 Lua `<=0` 到 R02 `dis` 的结果：**无 -1 马邻座 `dis=1` 不能顺手/兵粮，带 -1 马 `dis=0` 才能用**（单测按此实测断言） | **已修**（确认 Lua 为 0 基；1 基 `dis` 下限 1、顺手/兵粮上限默认 1，见 `m3_1_fix_report.md`） |
| D3（已闭环） | M3-0 R06 `bingliangJudgeSuccess` 非梅花返回 true 的命名方向 | `spell_desc` `SpellId=84 Desc` 明文“判定结果不为梅花，跳过其摸牌阶段”，证实 `isSuccess=true` 对应“生效跳摸牌” | 已按官方 Desc 闭环，无方向偏差（藕香/BOSS 分支同 R06） |
| D4 | 铁索横置/重置指令选择 | `CardFrame` 简化为对目标切换 `setChained(!isChained())`（已横置者再中铁索会重置，未横置者横置）；属性（雷/火）伤害触发其余连环存活者受等量同属性伤害并全部重置连环 | 显式横置/重置选择可后续加 `Request` 动作；**属性伤害传导及重置规则在 `spell_desc` `SpellId=85` 与 Lua 中未展开，按官方通用规则推定实现并在此标注** |
| D5 | 无懈窗口数量与时机 | 普通锦囊按每个目标分别开窗（五谷/桃园被抵消只跳过该目标，未取消完仍发 1 次 `CARD_RESOLVE` 且 `cancelledTargets` 记数；全部被取消不发 `CARD_RESOLVE` 但 `CARD_USE` 已发）。延时锦囊/铁索在使用入区/横置前也开一次窗（遵循 C1“任何锦囊均可被无懈”不收紧），且在延时锦囊**判定前**再开一次（`WuXieKeJi.lua:27`） | **已修**（已删除延时锦囊使用时窗口，仅保留判定前窗口；铁索保留使用窗口，见 `m3_1_fix_report.md`） |
| D6 | 武器/防具技能与特殊锦囊细则未做（留钩子） | 诸葛连弩仍受每回合 1 杀限制（未做武器解锁技能）；八卦阵未做判红当闪；青釭无视防具/贯石斧弃 2 强命/方天额外目标/麒麟弓弃马未做；杀/南蛮/万箭/决斗“打出”统一发 `CARD_PLAY` 未区分“使用”标签（仅影响技能钩子归因）；死亡奖惩（杀反摸3、主公杀忠弃全部手牌与装备）已于回修补齐，武将技能相关奖惩未做 | 属 M3-2 武将/武器技能与完整奖惩范畴；`JudgeEffect`/`EventBus` 优先级与 `SkillCodes`/技能 Set 钩子已预留 |
| D7 | AI 与身份情报简化 | AI 全知身份（内奸仅残局 1v1 主公时才敌对主公，故内奸胜率约 2%–8% 偏低但三方均有胜）；AI 不主动对自己挂闪电；AI 只在无懈链第 0 层出手（引擎链嵌套本身已测至 3 层） | 保证规则合法、0 死循环与三方胜率非垄断优先；身份隐藏与内奸平衡后续调优 |
| D8 | 卡名与 `Desc` 文案微差 | datapack `SpellId=14` `Name` 为“借刀”，代码常量名与测试牌名用“借刀杀人”（`isTrick`/分支按 SpellId=14 判断，名称不参与结算）；`cards.json` 坐骑名为“赤兔-1/的卢+1”，`StandardDeck` 存显示名“赤兔/的卢”但显式给 `typeId=5/6` 与正确 `SpellId` | 结算全部以 SpellId/typeId 为准，不受牌名后缀影响 |

## 7. 新增单测清单与评审闸门结果

- **新增 32 个纯单测（4 个新测试类 + 1 个辅助夹具 `M31Support`，不含测试方法）**，连同 M3-0 27 纯单测 + 1 集成测共 60 项全绿（`failures=0, skipped=0`）：

| 新测试类 | 数量 | 用例名与覆盖点 |
| --- | --- | --- |
| `StackAndWuxieTest` | 8 | `multiTargetNanmanRespectsExplicitOrder`（多目标指定顺序）、`playCardPrechecksEnforceOfficialTargetRules`（乐禁自己/无懈禁主动/无中只摸己/顺手超距无残留帧）、`wuxieNegatesTrickButStillEmitsCardUse`（被抵消仍走 `CARD_USE`）、`wuxieEvenChainKeepsTrickEffect`（无懈打无懈链长 2 偶数保留）、`wuxieOddChainCancelsTrick`（链长 3 奇数抵消 3 张入弃）、`wuxieR07SeatDisableAndTiesuoFuYanAndRecast`（R07 座位禁用 0/FU_YAN 1/铁索重铸）、`dyingFrameRescueReturnsToParentAoeCursor`（濒死救回回父帧原游标）、`dyingMultiplePeachesFromDifferentSeatsAndDeathCleanupContinue`（多人出桃、死亡清三区装备继续结算） |
| `TrickCardsTest` | 8 | `duelTargetStartsAndAlternatesWithoutShaUsedAndLoserTakesDamage`（决斗循环不占杀次）、`guoheAndShunshouSelectAcrossHandEquipAndJudgeAreas`（跨三区选牌/卸装备/取判定牌）、`taoyuanWuzhongEquipReplacementAndJudgeAreaIsolation`（桃园/无中/换装弃旧/判定区非装备槽）、`wuguRevealsAliveCountAndPicksUniqueWithPerTargetWuxie`（五谷亮存活数牌/唯一选牌/目标无懈跳过余牌入堆）、`jiedaoRefusalTransfersWeaponAndConsentDealsShaOnce`（借刀拒杀交刀与出杀单次结算）、`jiuBoostsShaDamageLimitsOnceAndDyingJiuOnlySelf`（酒杀+1/限 1/自救酒他人候选不含酒）、`tiesuoToggleElementalPropagationAndNormalNonPropagation`（铁索切换/雷伤传导重置/普伤不传）、`wanjianUsesShanNotShaAndDiscardsCleanly`（万箭只认闪） |
| `JudgeVictoryEventM31Test` | 9 | `lebuJudgeSuitSkillBranchesAndPhaseSkip`（乐花色/藕香/BOSS 与跳 PLAY）、`bingliangR06ClubMissNonClubSkipAndDistancePrecheck`（兵粮判定跳摸牌与距离同名预检）、`lightningMissTransfersToNextAliveAndHitDyingRescueJudgesOnce`（未中传下家存活座/命中雷电 3 血濒死救回只判一次）、`delayedTrickCancelledByWuxieBeforeJudgeFlip`（判定前无懈抵消无 `JUDGE_FLIP`）、`lightningPlayCardPrecheckRejectsDuplicateInJudgeArea`（R04 重复闪电预检）、`officialVictoryLordTraitorRebelBranches`（C3 三胜负分支）、`askControllerTimeoutDefaultAndMaliciousResponsesConverge`（超时默认与恶意应答收敛/不可变性）、`eventBusNestedPublishDepthLimit64AndCustomLimitRecovery`（嵌套 64 上限/自定义上限/异常恢复）、`currentPlayerDiesDuringOwnJudgeSkipsRemainingPhases`（回合内死亡跳过剩余阶段轮换） |
| `AiSelfPlayAndLimitsTest` | 7 | `aiRawDecisionsAreAlwaysSubsetOfRequestCandidates`（AI 原始应答严格在候选内）、`sameSeedFullSelfPlayProducesIdenticalTraceAndDifferentSeedDiffers`（同种子两次终局哈希全等/异种子不同）、`batch100AllFinishNoExceptionsNoLimitBreachesAndAllCampsWin`（100 局无异常三方均胜）、`batchRepeatabilityHoldsAcrossTwoIndependentRuns`（两次 30 局批量 trace 列表全等）、`allPassStalemateTerminatesByMaxRoundsHardLimit`（全 pass 僵局轮数上限终止）、`resolutionStackGuardsAndAiDiscardLegality`（`maxFrames`/`maxStepsPerRun` 双保护抛错/AI 弃牌合法确定）、`batchSeed8888CompletesAll100IncludingFormer8983Edge`（`seed=8983` 原边界回归 100 局零异常） |

- **评审与修复闭环（ai-code-review 六阶段 + 自对局多基种子扫描）**：确定性 `prescan.py` 在无 `.git` 目录下按全目录返回文件（已按改动范围收敛审 core sgs 生产代码，排除 game/UI、构建产物与测试文件，密钥命中 0）；审查与测试共发现并修复 **5 处真实缺陷**：① `五谷丰登` 漏预检分支落 `else` 抛“不支持牌类型”（补预检+默认目标+AI 五谷策略）；② 父帧压入 `DyingFrame` 后当步返回 `true` 导致栈顶被占未弹出、子帧后重复收尾（统一改为压子帧当步 `return false`，`JudgeCardFrame` 加 `stage=2` 幂等收尾防二次判定/闪电重复入弃牌）；③ 回合内当前角色濒死死亡后 `step` 未检查 `isDead()` 致 DISCARD `0 > -1` 误抛异常（`seed=8983` 实测暴露，补 `rotateAfterCurrentPlayerDeath` 与回归测试）；④ 借刀曾把 `[A,B]` 作帧目标导致跑两次及参数颠倒（已改为单目标 `frameTargets` + `CARD_TARGETED` 仍发双人，并补被杀方出闪响应）；⑤ 预检纯函数拆分时漏读酒加成（单测当场拦截补回只读取值，且现在预检失败保证零副作用）。最终 P3C 强制项 0、60 单测全绿、大厅/sk 与四个哈希红线全部通过。
