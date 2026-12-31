# M3-1 验收回修报告（R1 距离/范围、R2 延时无懈时机、R3 身份奖惩与顺序）

日期：2026-12-28。范围仅限 `core` 规则层与 core 测试，未改 `game`/`tools`/`settings.gradle`，未加积分上限，未做武将/武器技能。本轮所有相关规则冲突均按用户给定的官方口径拍板落地，**D1/D2/D5 一律为“已修”，不再保留待确认**。

## 1. 验收总表

| 验收项 | 实测结果 | 结论 |
| --- | --- | --- |
| `./gradlew build test --no-daemon`（默认注入 datapack 路径） | rc=0；XML 汇总 **`tests=65, failures=0, errors=0, skipped=0`**（未用 skip 刷绿） | PASS |
| 单测构成与新增 | 共 **65**：M3-0 纯单测 27（含依官方规则更正的断言）+ M3-1 纯单测 **37**（原 32 + 新增 `OfficialRuleFixM31Test` **5**）+ 真实 datapack 集成测 1；纯单测 64 | PASS |
| 100 局 × 5 基种子自对局 | 种子 `20261228 / 8888 / 12345 / 99999 / 20270101` 各 100 局：**500/500 正常结束，0 异常、0 轮数超限、0 步数超限、0 AI 非法尝试** | PASS |
| 自对局硬上限 | `maxRounds=120`、`maxStepsPerGame=129600`；本轮 500 局实测最大 47 轮 / 937 步，最大栈深 4 | PASS |
| 同种子可复现 | `sameSeedFullSelfPlayProducesIdenticalTraceAndDifferentSeedDiffers` 与两次独立 30 局批量 `traceHash` 全等测试通过；AI 包仍无 `Random`/时钟源 | PASS |
| 大厅 B3（最新 `game-0.1.0.jar`，`xvfb-run`+显式 `-D`） | rc=0、`ok:true`、与 `docs/shots/hall/1_hall_t0300ms.png` **MAD=0.000000**（≤0.5/255）、`firstFrameMs=677.5ms`、`avgFps=60.00` | PASS |
| `.sk` 屏（`--screen sk --sk-step 0 --auto`） | rc=0、`ok:true`、`firstFrameMs=411.9ms`（<1s）、`avgFps=59.65`（≥55）、`playFps=60.00` | PASS |
| 红线与规范 | `check_core_pure.sh` PASS（66 class 无 libGDX）；`core/src` grep `/workspace` 0 命中；`sk_b1.json`/`sk_heads.tsv`/`skills.tsv`/`version.json` SHA-256 全 OK；`game/src` 27/27 哈希未变；新改 main 文件 P3C 强制项 0；已停 daemon，**0 个 Java/Xvfb 残留进程** | PASS |

## 2. R1 距离与攻击范围统一（D1/D2 已修）

- **官方依据（用户给定《常用卡牌解释》原文口径）**：① 杀“攻击范围不小于距离即可用”；② 顺手/兵粮“距离为 1 以内”且“装备坐骑后结果小于 1 者修正为 1”；③ Lua `getSeatDistance<=0` 为 0 基、等价 1 基 `<=1`。
- **Lua 源码交叉印证（0 基与 1 基换算自洽）**：`data/lua_src/lua/app.module.game.seat.PlayerSeat.lua:2743-2753` 计算 `dis=baseDis-attackDis+defenseDis` 后把返回 `dis` 夹到 `>=0`（0 基）；`2724` 行 `getSeatDistance < getAttackRange` 换成 1 基 `dis=dis0+1` 后严格等价 `dis <= range`；`2727` 行近战 `<=0` 等价 `dis <= 1`；`countRange`（`2768-2772` 行）基础攻击范围 `attRange=1`。datapack `app.config.spell_desc.json`：`SpellId=4/84` `Desc` 均写“距离为1”，`SpellId=1/14` 写“攻击范围内”。
- **代码落地**：
  - `DistanceRules.seatDistance`（`rule/DistanceRules.java`）：对他人 `dis` 下限夹紧改为 `Math.max(dis, 1)`（`realDis` 保留未夹紧原值，`ignoreState` 仍直接返回覆盖值；自身对自己仍夹到 `>=0`）。
  - `DistanceRules.isInAttackRange` 纯函数与 `GameState` 重载（含 `SHI_BIAN` 的 `vDis` 分支）统一由 `<` 改为 **`dis <= range`**；`useSha` 与 `planStackTargets` 的 R08 报错文案改为“攻击范围不小于距离：需 dis <= range”（保留 `R08` 标签）。
  - `GameConfig` 7 参构造器默认参数改为 `defaultJiuLimit=1, shunshouMaxDistance=1, bingliangMaxDistance=1`；顺手预检 `sd<=1`、兵粮预检走 `withinSeatDistance(...,1)`。
  - 借刀次目标继续调用 `DistanceRules.isInAttackRange(state, holder, victim, ...)`，自动同为 `dis<=range`（holder 青釭范围 2 可指定 `dis=2` 的 B，连弩范围 1 不可）。
  - 同步消除隐藏调用方偏差：`AiPlayerController` 顺手 `bestAreaTarget` 上限由 `0` 改 `1`、兵粮预判 `sd>0` 改 `sd>1`；桃园/五谷等共用距离函数处自动生效。

## 3. R2 延时锦囊无懈时机（D5 已修）

- **官方依据（用户给定官方 FAQ 原文）**：“不可以当别人打出延时锦囊时立即无懈，必须到该玩家判定阶段”。与 `WuXieKeJi.lua:27-28` 仅对乐不思蜀/铁索/闪电“即将判定时”给提示相互印证（铁索属普通锦囊，按本轮拍板保留其使用窗口）。
- **代码落地**：`CardFrame.step` 的使用时无懈条件由 `card.isTrick()` 改为 **`card.isTrick() && !card.isDelayedTrick()`**——乐不思蜀/兵粮寸断/闪电打出时直接放入目标判定区、发 `CARD_USE` 与 `CARD_RESOLVE`，不弹 `WuxieWindowFrame`；铁索连环等非延时普通锦囊仍保留使用时窗口。
- **判定阶段窗口不变**：`JudgeCardFrame` 仍在 `JUDGE_BEFORE`/翻牌前压入 `WuxieWindowFrame`，被抵消则发 `CARD_CANCELLED(scope=judge)` 且无 `JUDGE_FLIP`。

## 4. R3 顺手补遗（奖惩、固定顺序、后进先出）

- **身份奖惩**（官方标准身份局奖惩规则；在 `killPlayer(victim, killerSeatId)` 中于死亡清区后、`evaluateVictory` 前结算）：
  - **杀死反贼者摸 3 张**：来源 `killer` 存活且非自杀时 `drawCards(killer, 3)`。
  - **主公杀死忠臣弃全部手牌与装备**：`killer` 为主公且忠臣阵亡时，清空其手牌并逐张入弃牌堆（发 `CARD_PLAY action=kill_loyalist_penalty`）、卸下全部 5 槽装备入弃牌堆（发 `EQUIP_CHANGE action=kill_loyalist_penalty`）；判定区牌不属手牌/装备故保留。
  - **击杀归因**：栈路径 `applyDamageSingle` 把伤害来源座位传入 `DyingFrame(victimSeatId, killerSeatId)`；无控制器手动求桃路径用 `dyingSourceSeatId` 传递并在救回/结算后复位。闪电等无来源伤害（`source=null`）记 `-1`，不触发任何奖惩。`PLAYER_DEATH` 附加 `killerSeatId/rewardDraw/penaltyDiscard` 字段供 UI/测试审计。
- **多目标固定行动顺序**：南蛮/万箭（不含使用者）、桃园/五谷（含使用者且**使用者第一个**）统一经 `fixedSeatRingOrder` 按 `state.getSeats()` 座位环从使用者起排序；即使调用方传乱序目标子集，`CARD_TARGETED`、求杀/求闪/选五谷牌请求顺序仍严格为固定座次。修正了旧 `defaultTargetsFor` 桃园/五谷把使用者排在最后的问题。
- **延时锦囊后进先出（LIFO）核对并修复真实 bug**：原栈路径“逆序遍历 + 逐个 push”经两次反转实际变成 FIFO。现栈路径改为**正序 push**（判定区末尾最后放入者位于栈顶先结算），无控制器旧路径 `processJudgeArea` 改为从末尾向前遍历，两模式一致后进先出。`judgeArea` 末尾即最后放入者（使用入区与闪电传递均 append 到末尾）。

## 5. 修正后自对局统计（HP4 白板 5 人，`StandardDeck`，`AiPlayerController`）

| 基种子（各 100 局） | 正常结束/异常/轮数超限/步数超限/AI 非法 | 平均步数 / 最大步数 | 平均轮数 / 最大轮数 | 最大栈深 | 胜场（主忠/反贼/内奸） | 胜率（主忠/反贼/内奸） |
| --- | --- | --- | --- | --- | --- | --- |
| `20261228`（默认种子） | 100 / 0 / 0 / 0 / 0 | 261.20 / 937 | 9.29 / 47 | 3 | 75 / 22 / 3 | 75% / 22% / 3% |
| `8888` | 100 / 0 / 0 / 0 / 0 | 262.65 / 563 | 9.19 / 24 | 4 | 77 / 21 / 2 | 77% / 21% / 2% |
| `12345` | 100 / 0 / 0 / 0 / 0 | 293.79 / 689 | 10.90 / 28 | 4 | 80 / 13 / 7 | 80% / 13% / 7% |
| `99999` | 100 / 0 / 0 / 0 / 0 | 277.88 / 574 | 10.12 / 25 | 4 | 74 / 23 / 3 | 74% / 23% / 3% |
| `20270101` | 100 / 0 / 0 / 0 / 0 | 289.26 / 565 | 10.14 / 23 | 3 | 85 / 14 / 1 | 85% / 14% / 1% |
| **五组合计 500 局** | **500 / 0 / 0 / 0 / 0** | **平均 276.96 步** | — | **≤4** | **391 / 93 / 16** | **78.2% / 18.6% / 3.2%** |

- 距离/范围更正后无武器也可杀邻座，出杀频率与命中效率上升，平均每局步数由修正前约 451 步降到约 277 步（局时缩短属规则修正的预期结果）。每组 100 局三方胜率均 >0 且 <100%，未出现单一身份垄断或内奸 0 胜。

## 6. 单测变更明细与 D1/D2/D5 状态

- **按“依官方规则更正”修改的既有断言（断言消息或注释均已写明“依官方规则更正”）**：
  1. `ShaShanTaoAndModelTest.shaWithoutWeaponAdjacentRejectedByR08StrictLess` → 改名 `shaWithoutWeaponAdjacentAllowedByOfficialAttackRange`：无武器邻座由拒绝改为可杀，另补 `dis=2` 无武器拒杀断言（M3-0 测试方法总数仍 27）。
  2. `DistanceAndRangeRulesTest`：R02 纯函数下限断言 `0` 改 `1`；R08 `<` 断言改 `<=`（补 `1<=1`、`2<=2` true 与 `2>1` false），原 3 人无武器邻座断言改为区分目标带 `+1` 马 `dis=2` 与无马 `dis=1`。
  3. `StackAndWuxieTest`：原乱序南蛮测试改名 `multiTargetNanmanUsesFixedSeatOrderFromActor`，断言 `CARD_TARGETED` 与求杀顺序均为从使用者起的固定座位顺序；顺手超距预检找 `dis>1` 目标。
  4. `TrickCardsTest`：`-1` 马顺手目标筛选由 `dis<=0` 改 `dis<=1`（下限 1 后不存在 `dis<1`）。
  5. `JudgeVictoryEventM31Test`：兵粮距离预检改为无马邻座 `dis=1` 可直接用，同名禁入断言保留（超距与 `-1` 马及再邻座改由新测试系统覆盖）。
- **新增 `OfficialRuleFixM31Test`（5 个 `@Test`）**：`r1AttackRangeShunshouBingliangAndJiedaoUnifiedDistances`（范围 1/2 与顺手/兵粮/+1 马/-1 马/借刀次目标）、`r2DelayedTricksOnlyOpenWuxieAtJudgePhaseWhileTiesuoKeepsUseWindow`（三张延时锦囊使用时持无懈也零询问、判定前可抵消无翻牌、铁索使用窗保留）、`r3DelayedTricksJudgeLifoInStackAndLegacyModes`（栈与非栈均 LIFO）、`r3IdentityRewardsAndPenaltiesInStackAndManualDying`（摸 3/主公弃手牌装备/手动求桃归因）、`r3NanmanWanjianTaoyuanWuguUseFixedOrderFromActor`（四类牌固定顺序与使用者首位）。

| 编号 | 修正前状态摘要 | 本轮处理 | 状态 |
| --- | --- | --- | --- |
| D1 | R08 严格 `<` 导致无武器邻座不可杀，与“攻击范围不小于距离”冲突 | `isInAttackRange`（含 SHI_BIAN 分支）改 `dis<=range`，同步借刀/AI/旧断言 | **已修** |
| D2 | 兵粮/顺手上限默认 0 叠加 Lua `<=0` 与 `dis` 差 1 口径差 | 确认为 Lua 0 基口径；1 基 `seatDistance` 对他人下限 1，顺手/兵粮默认上限 1（等价 Lua `<=0`），AI 同步 | **已修** |
| D5 | 乐/兵粮/闪电在使用入区与判定前各开一次无懈窗（多一次使用时窗口） | 删除三张延时锦囊使用时窗口，仅判定前开窗；铁索按普通锦囊保留使用窗口 | **已修** |

- 原 D6 中“死亡奖惩未做”子项本轮已补齐（身份局标准两条奖惩）；D3/D4/D6 其余武器防具技能、D7 AI 情报简化、D8 文案微差维持原边界（属后续 M3-2 或明确简化，不影响本轮 R1–R3）。主报告 `docs/m3_1_report.md` 的 D1/D2/D5 状态列已同步标注“已修”。
