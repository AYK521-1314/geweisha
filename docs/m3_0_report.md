# M3-0 纯 Java 规则引擎内核骨架报告（2026-12-28）

## 1. 结论与验收总表

- **范围**：仅写纯 Java 规则层，不接 UI、不做卡牌渲染、不实现具体武将技能脚本；**未改 M1/M2 页面与动画代码**，未触碰 `settings.gradle` 与 `game`/`tools` 构建脚本。
- **测试框架**：src 原有代码无 `src/test` 与 JUnit 依赖（仅有 UI 手测屏），经确认新增 JUnit 5（5.10.2，仅 `core/build.gradle` 的 `testImplementation` / `testRuntimeOnly`）。Gradle 9 需显式 `testRuntimeOnly 'org.junit.platform:junit-platform-launcher'`（首次缺它报加载失败，补上后通过；非依赖下载失败）。

| 验收项                                                                                   | 实测结果                                                                                                                                                                                                | 结论   |
| ------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---- |
| `./gradlew build test --no-daemon`                                                    | rc=0，BUILD SUCCESSFUL；XML：tests=28, failures=0, errors=0, skipped=1（27 个纯单测全过 + 1 个可选集成测默认跳过）                                                                                                       | PASS |
| 可选真实 datapack 集成测 `./gradlew test -Psgs.datapack.dir=/workspace/data/datapack/config` | rc=0；XML：tests=28, failures=0, errors=0, skipped=0（**28/28 全执行全过**）                                                                                                                                 | PASS |
| 单测数量（要求 ≥12）                                                                          | 纯单测 **27** 个；含可选集成测共 **28** 个                                                                                                                                                                       | PASS |
| `bash scripts/check_core_pure.sh`                                                     | `PASS: core (46 个 class) 无 libGDX 引用`                                                                                                                                                               | PASS |
| 依赖拉取失败纪律                                                                              | JUnit 从 Maven Central 实下成功；全程未用 `-x test` 或忽略测试失败                                                                                                                                                   | 遵守   |
| 大厅基线（要求 MAD ≤ 0.5/255）                                                                | 与 `docs/shots/hall/1_hall_t0300ms.png` **MAD=0.000000**；热态 `ok:true`、`firstFrameMs=699.4ms`、`avgFps=60.00`；冷态首轮 `firstFrameMs=1151.9ms`（触发其内部 1s 自检 `ok:false`，但 MAD 仍 0.000000、点击/ESC 全 true、rc=0） | PASS |
| `.sk` 屏（`--screen sk --sk-step 0`，首帧<1s、avgFps≥55）                                    | rc=0、`ok=true`、`firstFrameMs=392.7ms`、`avgFps=59.62`、`playFps=60.0`、`p99Ms=16.74`                                                                                                                   | PASS |
| 红线与不变量                                                                                | `sk_b1.json` / `sk_heads.tsv` / `skills.tsv` SHA-256 不变；`game` 模块全部源码与既有 7 个 core 类 SHA-256 前后一致；`core/src` 全文 grep 无 `/workspace`；结束后无残留 java/Xvfb 进程                                              | PASS |
| 代码规范（技能辅助）                                                                            | `find-skill` 匹配后加载 `java-coding-standards`；按其 `check_java_style.py` 检查 25 个新 main 文件 **0 命中**（修复 4 处 >120 字符行后复检为 0）                                                                                | PASS |

## 2. 模块清单（根包 `com.sgsreplica.core.sgs`，main 25 个新类）

| 包       | 类                                                                      | 职责                                                                                                                   |
| ------- | ---------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------- |
| `model` | `Suit` / `Identity` / `Phase` / `Weather` / `EquipSlot` / `SkillCodes` | 花色码（对齐 CardFlower）、身份、6 阶段、天气、5 装备槽枚举、技能/状态常量键                                                                       |
| `model` | `Card` / `Hero` / `Equipment` / `TurnFlags`                            | 牌（uid/cardId/spellId/牌名/suit/点数/typeId/目标/武将牌/有效花色覆写）、武将（技能 id 列表）、装备项（范围与攻防距离修正）、回合标记（shaUsed/jiuUsed + skipPhase）  |
| `model` | `Player` / `Deck` / `GameState`                                        | 玩家座位（5 槽 `equipment` + 独立 `judgeArea`）、种子洗牌牌堆、对局总状态与存活/可出座位查询                                                        |
| `event` | `EventType` / `GameEvent` / `Trigger` / `TriggerContext` / `EventBus`  | 17 种事件、不可变事件载荷、触发器接口（priority/supports/onEvent）、上下文、同步事件总线                                                           |
| `rule`  | `DistanceRules`                                                        | R01 `getDistance`/`getFixSeatGap`、R02 `seatDistance`（双值 record）、R05 位置环距离、R08 `isInAttackRange`/`isInAttackDistance` |
| `rule`  | `CardRules`                                                            | R03 闪电判定、R04 闪电 canUse、R06 兵粮判定、R07 铁索目标上限（均有纯参数重载与 Player/Card 重载）                                                  |
| `flow`  | `GameConfig` / `GameEngine`                                            | 初始化配置（身份配比/初始手牌/主公加成/摸牌数/出杀上限/种子）与阶段机、杀闪桃、濒死求桃、胜负驱动                                                                  |
| `judge` | `JudgeEffect` / `DefaultJudgeEffect`                                   | 判定成功判定与效果解耦挂接点；M3-0 默认实现（闪电伤害、兵粮跳摸牌）                                                                                 |
| `data`  | `DataPackLoader`                                                       | 通过参数注入 `Path` 读 `cards.json`/`character.json`（复用 `core.util.Json`），路径可移植、零硬编码                                        |

## 3. 五项修正 + 中途追加落实明细

1. **装备槽与判定区（以最新指令 5 槽为准）**：`EquipSlot` 恰为 `WEAPON / ARMOR / HORSE_PLUS / HORSE_MINUS / TREASURE` 五项；`treasure` 本轮仅有字段与 `equip`/`unequip` 接口（`unequip` 空槽返回 `Optional.empty()`），标准包无宝物牌时保持空。判定区为独立字段 `judgeArea`，绝不进入装备 Map。
2. **turnFlags 与 skipPhase**：记录 `shaUsed`、`jiuUsed`，在新回合进入 PREPARE 前清零；`skipPhase` 在回合开始**不清除**，供判定阶段写入（如兵粮），在目标阶段被跳过时消费一次移除，避免永久跳过后续回合。
3. **suit 与红黑推导**：`Card` 存 `Suit`，红黑由 `getEffectiveSuit()` 推导（支持 R03 要求的座位花色改写覆写 `suitOverride`，原始 `getSuit()` 不变）。`DataPackLoader` **完全不读取 `Color` 字段**，加载出的牌 `suit` 一律 `Suit.UNKNOWN`。
4. **花色映射表（进报告备查）**：`HEART(1, 红桃, 红)`、`DIAMOND(2, 方块, 红)`、`SPADE(3, 黑桃, 黑)`、`CLUB(4, 梅花, 黑)`、`UNKNOWN(0, 未知, 非红非黑)`；`CardRules` 用的 `CardFlower` 码即 1/2/3/4（R03 黑桃=3；R06 {1,2,3} 即非梅花）。
   - datapack `Color` 原始实测分布（仅统计报告，不用于代码映射）：`1:449、2:395、3:437、4:413、0:39、-1:4`。实测样例：`闪` 多为 `Color=2`、`杀` 多为 `Color=2` 也有 `Color=1`、`桃` 同时有 `Color=1` 和 `Color=2`（标准桃在红桃/方块两色皆有，反证 `Color` 不能直接当红黑或花色用），故明确禁止反推。
5. **路径注入与可选集成测**：`DataPackLoader.loadCards(Path, Set<Integer> spellFilter)` / `loadHeroes(Path, Set<Integer>)` 全部路径参数传入；测试源码同样无 `/workspace` 字面量，通过 `-Psgs.datapack.dir=...` 开启。
6. **事件排序与同种子确定性**：`EventBus` 排序键为 `priority 降序 → 注册序号 seq 升序`（稳定确定），支持按 `EventType` 过滤与 `Trigger.supports` 过滤；单测验证 `[10,10]` 同优先级保持注册先后。`sameSeedTwoScriptedRuns...` 单测跑两轮 3 回合完整脚本，断言事件流 trace 与终局状态 trace **逐字符相等**。

## 4. 事件表（EventBus 同步派发并留存 history/trace）

| 事件                                            | 触发点                                            | 关键载荷（card/value/attributes）                               | 预留给后续             |
| --------------------------------------------- | ---------------------------------------------- | --------------------------------------------------------- | ----------------- |
| `GAME_INIT`                                   | 初始化发牌完成、进入首轮 PREPARE 前                         | value=人数，attr.seed                                        | 开局技能、将灵入场         |
| `TURN_START` / `TURN_END`                     | 回合开始标记清零后 / END 主体后                            | actorSeatId                                               | 回合外技能、将灵时机        |
| `PHASE_START` / `PHASE_END`                   | 进入阶段 / 当前阶段主体完成                                | attr.phase、attr.skipped                                   | 阶段控制技（乐不思蜀/兵粮后续）  |
| `CARD_DRAW`                                   | 摸牌阶段或主动摸牌 API                                  | value=实摸张数，card=首张                                        | 摸牌数改写             |
| `CARD_USE`                                    | `useSha` / 出牌阶段 `useTao` 使用牌时                  | card、targetSeatId、value                                   | 使用牌预检/抵消（无懈等）     |
| `CARD_PLAY`                                   | `respondShan`、濒死 `respondTaoInDying`、`discard` | card、attr.respond 或 attr.action=discard                   | 打出牌时机（非“使用”语义）    |
| `CARD_TARGETED`                               | `useSha` 指定目标后                                 | actor=来源，target=目标，card                                   | 目标增减、防具/技能响应（八卦等） |
| `DAMAGE`                                      | `dealDamage` 扣血时（含闪电伤害）                        | value=伤害值，actor=来源(可0)，target                             | 伤害增减/属性伤害后续       |
| `HP_CHANGE`                                   | 受伤、吃桃、濒死回桃后                                    | target、value=变化后体力                                        | 体力变化监听            |
| `JUDGE_BEFORE` / `JUDGE_FLIP` / `JUDGE_AFTER` | 判定前 / 翻出判定牌后 / 算得结果并置入弃牌堆后                     | judgeCard 或 flipped card；AFTER 带 value(1/0) 与 attr.result | 改判、天妒、延时锦囊挂接      |
| `PLAYER_DEATH` / `GAME_OVER`                  | 濒死救不回死亡 / 身份胜负判定成立                             | 死亡 attr.identity；结束 attr.winner/reason                    | 死亡奖惩后续、战绩结算       |

## 5. 阶段图与驱动语义

```text
initGame: 身份种子洗牌 -> 主公HP上限+N(默认1) -> 每人轮发4张 -> 首座 TURN_START -> PHASE_START(PREPARE)
        ┌─────────────────────────────────────────────────────────────────────┐
        v                                                                     │
  PREPARE -> JUDGE -> DRAW -> PLAY -> DISCARD -> END                            │
   (空主体) (judgeArea (摸2张) (外部API (外部discard (外部step)                   │
             判定)           杀/闪/桃)  至<=当前HP)                              │
                  └──────────── skipPhase(P) 命中 ────────────┘                 │
                    跳过 P：发 PHASE_START(skipped=true) + PHASE_END(skipped=true)， │
                    不执行 P 主体，直接推进下一未跳过阶段，消费该标记               │
  END 完成：TURN_END -> 找下一存活槽位(跳过 dead，环绕则 round+1) -> onTurnStart 清零计数 -> 回 PREPARE
  旁路状态（阻塞 step 直至处理完）：pendingSha(useSha -> respondShan/declineShan)、dying(求桃/passPeach 一圈)
```

- 正常从 PREPARE 到下一玩家 PREPARE 恰 **6 次 `step()`**；弃牌阶段手牌 > 当前体力时 `step()` 抛 `IllegalStateException` 并停留在 DISCARD。
- 濒死从当前回合行动者起按座位环顺序询问存活者，`passPeach` 问满一圈仍 HP≤0 则 `killPlayer`（手牌/判定区/装备入弃牌堆）并触发胜负检查。

## 6. 单测清单（27 个纯单测 + 1 个可选集成测）

| 测试类                             | 数量    | 覆盖用例                                                                                                                                                                                             |
| ------------------------------- | ----- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `EngineInitAndPhaseTest`        | 6     | 身份配比/主公HP+1/初始4手牌；同种子洗牌复现与异种子区分；6 阶段顺序与环绕 round 递增；shaUsed/jiuUsed 回合开始清零与 skipPhase 消费一次；摸 2 牌与空堆洗回弃牌堆；弃牌上限拦截与弃牌入堆                                                                              |
| `ShaShanTaoAndModelTest`        | 8     | 相邻无武器 R08 `<` 拒杀；带武器杀命中-1血/杀入堆/回合限 1 杀与 pending 阻塞；出闪抵消与 `CARD_PLAY`；桃回血与满血拒绝；濒死被桃救回与濒死禁 step；唯一反贼死亡触发反贼全灭主忠胜；主公死亡反贼胜与仅剩内奸存活内奸胜两分支；5 装备槽/宝物穿脱/独立 judgeArea 不混入装备                                 |
| `DistanceAndRangeRulesTest`     | 5     | R01 按 actionIndex 槽环与最短距离/全局钩子；R01 目标隐藏扫满一圈与纯函数 `aliveCount` 口径差产生负值不夹紧；R02 浓雾敌对与/OR 与负 realDis 夹紧及 ignore 覆盖；R05 环最短/空参/同座/哨兵 n；R08 严格 `<`、近战 `<=0`、SHI_BIAN 用 v 距离与 v 范围扩展及马修正                 |
| `JudgeAndCardRulesTest`         | 5     | R03 黑桃 2/9 闭区间与花色覆写/红黑推导；R04 天幕 GDT1 括号、帷幕不受 GDT1、红色/武将牌豁免、迁界/彩石/酒战 targets、判定区已有闪电与 `contextOf` 实测；R06 花色/藕香优先/BOSS 单次反转/座位缺失与 R07 三档优先级；闪电判定黑桃中扣 3 与红桃不中及 BEFORE→FLIP→AFTER 顺序；兵粮成功跳 DRAW 手牌不增 |
| `EventBusAndDeterminismTest`    | 3     | 优先级降序+同级注册顺序稳定与按事件类型过滤；监听器异常后 `dispatching` 在 finally 复位；同种子两轮完整脚本事件流+终局状态全等（异种子不同）                                                                                                              |
| `DataPackLoaderIntegrationTest` | 1（可选） | 注入真实 `cards.json`(1,737 行) 与 `character.json` 读取；断言全部 Card `suit==UNKNOWN`（未用 Color 反推）与刘备 hp=4/Spell=[31,32]                                                                                    |

## 7. 与 rule_spec 的差异与待确认项（不悄悄改规则，均如实列出）

| 编号 | 来源/冲突点                                                                                                                | 本实现处理                                                                                                                         | 状态/待确认                                                                   |
| -- | --------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------ |
| D1 | **R08 `<` 与常规杀范围直觉冲突**：R08 `isInAttackRange` 为严格 `<`，而近战 `isInAttackDistance` 为 `<=0`；按 `<` 相邻（dist=1、无武器 range=1）不可杀 | 按大纲确认**方案 A**：R08 函数与 `useSha` 预检都严格用 `<`（单测已断言相邻无武器拒杀、配 range=2 武器可杀）                                                        | 已确认方案 A；建议 M3-1 前核对服务端真实 `getAttackRange` 数值语义                           |
| D2 | R01 `seatCnt` 总槽位数 vs `getAliveCount()` 口径差，目标死/隐藏时不 break 扫满一圈，且 `min(dis, aliveCount-dis)` 可能为负                     | 忠实实现且 R01 自身不夹负；槽环从 `actionIdex1` 的**下一槽**起扫（对应 Lua `idx=i+1` 再取模）                                                            | 待确认 `getAliveCount` 服务端精确口径（本实现 `getAliveCount` 按 `!dead` 计，含 hidden 座位） |
| D3 | R06 `judgeSuccessColor={Heart,Diamond,Spade}` 返回 `isJudgeSuccess`：花色非梅花为 true                                         | 严格按原文实现（梅花=4 时 `base=false`，藕香 false 优先于 BOSS 反转，BOSS 只反一次）                                                                   | **待确认命名方向**：这等价“非梅花判定为成功”，对应原版兵粮“非梅花生效、梅花天过”还是反向命名需服务端语义核对               |
| D4 | R04 `canUse` 的 `super.canUse`、R07 的 `checkCardEnableBySeatState`、R08 `getCanUseSeats`/`getAttackRange` 均为外部调用         | M3-0 用参数（`superOk`/`cardEnable`）或显式座位接口（`isCanUseSeat`、装备武器范围默认 1）注入；`getAttackRange` 未含武器牌名表（测试用 `Equipment.weapon` 显式给范围）   | 待 M3-1 接武器/技能表时核对数值来源                                                    |
| D5 | R08 原文 Lua 循环还含 `v:isSelf()`，rule_spec 纯函数摘要未列；本实现同时排除 `v==self` 与 `v==target`                                        | 两者都排除（满足 `v` 非自己且 `v.seatId != seat.seatId`）                                                                                  | 已按 rule_spec 文字说明处理                                                      |
| D6 | 规则空白（rule_spec 只管条件公式不管流程数值）                                                                                          | 采用已确认默认：5人/4人身份配比、初始手牌 4、主公上限+1、摸 2、每回合杀限 1、弃至当前体力；判定默认效果：闪电中扣 3 未中仅记录、兵粮成功跳 DRAW                                             | **待确认偏离原版的简化**：原版闪电未中通常移至下家判定区、主公手牌/起始座位、濒死奖励与内奸单挑细则均未做                  |
| D7 | 杀目标距离计算的参数（`enemyInActivity` 等）                                                                                       | `useSha` 预检调用 `isInAttackRange(state, actor, target, true)`（浓雾敌对传 true，M3-0 默认天气 NORMAL 不影响）                                  | 待活动模式天气/阵营系统接入                                                           |
| D8 | 架构边界                                                                                                                  | EventBus 为同步非递归（回调内再 publish 抛 `IllegalStateException`，防递归重入；监听器自身抛异常后状态复位已测）；`Card.isSha` 等同时认 `SpellId`(1/2/3/11/84/85) 或牌名 | M3-1 做完整响应栈时改为队列式事件派发                                                    |
