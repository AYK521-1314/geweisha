# M3-3 验收报告：规则内核接入游戏 UI 完整打一局

## 1. 结论与范围
- 结果：**完成 T1–T5，能从大厅 startBtn 点击进入身份局配置与选将，并用标准包 26 将完整打完一局**（含装备、判定、无懈、濒死、技能触发、胜负结算与身份揭示）。
- 测试：`./gradlew build test` BUILD SUCCESSFUL，`tests=300, failures=0, errors=0, skipped=0`（M3-2C 基线 **284** + 本轮新增 **16** 项会话/意图/暗置单测 `MatchSessionM33Test`，旧断言零改动）。
- 严格红线落实：`game` 模块既有 28 个受保护文件（含 `HallGame`/`HallScene`/`DesktopLauncher`/`LaunchOptions`/B3 `.sk` 相关类）SHA-256 **全部不变**，M3-3 采用**纯新增 6 个 game 类 + 新启动器**实现；`data`（10683 项，含 `sk_b1.json`/`sk_heads.tsv`/`skills.tsv`/`version.json` 四锚点）与 `rule_spec`/build（16 项）SHA-256 不变；不改 `core` 已验收规则语义、不做扩展包与 PVE、不引外部框架。

## 2. 界面结构与资源回退（T1 / T2）
- **为何旧 `DesktopLauncher` 与 `HallScene` 一行未改也能接入**：`game` 既有 28 文件全在 `game_before.sha` 保护清单内且红线禁改 M1/M2 代码。因此新增 `MatchDesktopLauncher`（新入口 main）+ `MatchGameApp`（新宿主壳）：内部直接构造原 `HallScene`（同一图集、背景、字体、布局参数，大厅渲染像素与 M1 完全一致），在其 `startBtn` 上**追加** `ChangeListener`（关闭 M1 占位面板，延迟 0.38s 进配置页）。原监听器链照常先执行，真实 touch 点击实测 `playClick` 次数增量 `+1`、播放 `.sk` 姿态为 `play3` 后回 `play2`，B3 动画与点击语义完整保留；`--hall-b3` 等旧路径走原类字节码零改动，故大厅 MAD=0.0。
- **T1 流程**：大厅点击 `startBtn`（或 `--screen flow` 直达配置）→ 身份局配置（人数 **4/5/6/8** 按钮，默认 **5 人**；身份牌预设 4 人 1主1忠1反1内、5 人标准、6 人 1主1忠3反1内、8 人 1主2忠4反1内；种子可调/恢复）→ 选将页（标准 26 将 7×4 网格卡片选自己的武将，其余按种子确定性补满并固定将玩家所选武将放在真人座位）→ 开局。
- **对局界面（`MatchTableView`，1600×900 顶左分区）**：顶部轮次/阶段/当前行动武将/当前请求提示横幅与“返回大厅”；其余座位卡横排（立绘、势力、体力条与数值、**身份标签（暗置/明示）**、手牌张数、5 装备槽缩略与判定区标签，候选装备/判定牌高亮可点）；左栏战报日志（最近 13 条事件中文格式化）；中栏出牌与选中预览；右栏牌堆剩余与弃牌堆数量+顶牌、资源统计与快捷键说明；本人大座位卡（大立绘、体力、**你的身份**、技能名、装备 5 槽、判定区）；按钮面板（`出牌/确定`、`响应出牌`、`取消`、`结束阶段` + 动态上下文主动技/国色/奇袭/武圣/反间/结姻/青囊/离间/苦肉/激将按钮、反间四花色按钮、耀武回血/摸牌按钮、红色提示 notice）；底部手牌区（序号、花色点数红黑字、选中上抬金框，响应类请求非候选牌自动加暗罩）。
- **结束结算**：全屏结算层显示胜方阵营（`主忠方胜利`/`反贼方胜利`/`内奸胜利`）、胜负判定原因（如“主公阵亡”）、你的身份、回合数与 AI 非法数，**揭示全部座位真实身份**（座位·武将·势力·身份·生死状态），并提供“再来一局 / 返回大厅”（键盘 R / Esc 同效）。
- **资源与回退链（复用 `M2TextureCache` 与 `GeneralPage` 卡片立绘回退顺序）**：`head` → `seat/static` → `window` → `big/static` 查找，`M2TextureCache` 本身 `assets_m2` 优先、`assets/web` 兜底，图片加载异常不绘制坏图而回退色块+首字占位。按本局首次解析的武将去重统计：实测 **精确命中 `head` 25、回退命中 `seat/static` 1（黄月英 resource `100701` 缺 `head/100701.png`，与 M2.5 已查上游口径一致）、纯占位兜底 0**，贴图缓存命中 480+ / 未命中 0；界面右上角实时显示精确命中/回退/占位统计。
- **两张对局截图（已存 `docs/shots/`，最终 jar 在 Xvfb 软渲染实测生成）**：`docs/shots/m33_match_play.png`（陆逊主公首次出牌阶段，展示选中的过河拆桥高亮与预览、他人身份全为“暗置”、他人身上已装武/防/马装备、战报有【谦逊】触发与伤害记录、弃牌堆 11 张）；`docs/shots/m33_match_end.png`（第 11 轮反贼方胜利结算页，全部 5 人身份揭示，AI 非法 0）。同一命令复跑两次结果 JSON（胜负、回合、精确/回退数、`fogInvariantHeld`）完全一致。

## 3. 操作意图接口与输入统一（T3）
- **`OperationIntent`（core 纯 Java，包 `com.sgsreplica.core.sgs.session`）**：六种 `Kind` = `SELECT_CARD`（选牌 toggle）、`SELECT_TARGET`（选目标座位）、`RESPOND_CARD`（响应出牌立即提交）、`CONFIRM`（确认，可带 `option` 作动作/花色/回血摸牌标识）、`CANCEL`（取消：PLAY/选牌中清草稿、响应/确认类中放弃响应）、`END_PHASE`（结束阶段/跳过响应提交 pass）。支持单点构造与一次批量草稿提交 `submit(uids, targets, option)`（仍走 `CONFIRM` 状态机）。
- **`IntentMachine`**：纯状态机（不依赖引擎/线程，可直接单测），把意图序列翻成 `RequestDecision`；未选够 `minCount` 或未选牌点出牌时返回 null 并给中文提示不提交，防误操作卡死或空转。非牌选项（`fanjian_suit`、`yaoWu_choice`、`liuli_target`）全部经意图生成 `askRawDecision` 兼容的 action/target，无需伪造候选牌。
- **`UiPlayerController`（实现 core `PlayerController`）**：后台引擎线程进入 `respond(GameState, Request)` 后把请求挂到 `activeRequest` 并阻塞轮询 `BlockingQueue<OperationIntent>`，每个意图交 `IntentMachine` 处理，只有完整决策形成才返回引擎；`close()` 立即唤醒解除挂起返回超时默认。新请求进入时清空残留意图队列防上一请求多击误答下一请求。
- **`MatchSession`**：后台 `ThreadPoolExecutor(1,1)`（P3C 合规）驱动 `GameEngine` 六阶段与 `ResolutionStack`，出牌阶段经 `MatchPlaySupport` 预检合法目标/主动技属性后合成 `PLAY` 请求统一交给当前座位 controller（真人与 AI 走同一 driver 执行分支），真人误点被引擎拒绝时只弹提示留在当前阶段重选、**不计 AI 非法、不跳过阶段**。
- **UI 物理隔离与键鼠映射**：`MatchTableView` **不持有 `GameEngine` 或 `MatchSession` 引用**，构造只收 `Consumer<OperationIntent>` 意图出口与导航回调（重开/回大厅属生命周期非规则调用），渲染只读不可变 `MatchSnapshot`。键盘：数字 `1-9/0` 选第 1–10 张手牌、`Enter/Space` 确认、`Esc` 取消、`E` 结束阶段（结算页 `R` 重开/`Esc` 回大厅）；鼠标左键按钮与牌/座位/装备/判定区均命中预生成的 `OperationIntent`，**鼠标右键手牌映射为 `RESPOND_CARD` 快捷响应出牌意图**。所有动作按钮的意图在绘制时即实例化为 `OperationIntent` 放入命中矩形，点击处理器只做 `intentSink.accept(intent)`。
- **自动演示也走同一意图管道**：自动模式由暗置 AI 给出建议决策后，翻译成 `END_PHASE` 或 `CONFIRM(submit)` **投入同一意图队列**由 `IntentMachine` 解释返回，不直接向引擎塞答案。

## 4. 暗置身份实现与 AI 胜率变化（T4）
- **玩家视图暗置**：`MatchSession` 构造 `MatchSnapshot` 时，只要对局未结束（含阵亡角色），非 viewer 座位一律 `identity=null`、`identityHidden=true`、显示文案固定为“暗置”，且 `handCards`（手牌牌面列表）恒为空列表只给 `handCount`；战报 `formatEventLine` 按事件类型白名单格式化，显式不输出 `PLAYER_DEATH` 事件里的 `identity` 属性。对局结束（`gameOver=true`）快照才把全部座位 `identity` 填入并置 `identityHidden=false` 供结算揭示。UI 自动实测运行期每帧校验该不变量，结果 `fogInvariantHeld=true`（多场候选对局全部成立）。
- **AI 暗置**：新增无状态确定性 `FogAiPolicy`（源码**零 `getIdentity()` 调用**，连自身与主公身份标签都不读，只靠自身手牌/体力、公开 `country` 势力、装备/手牌数、距离与预检合法目标 CSV，主公技代打/求救只按公开 `country` 或自救判断）；`AiPlayerController` 新增 `hiddenIdentity` 构造分支，默认无参构造与 `SHARED` **保持原全知策略不变**（故旧测试、默认自对局行为与哈希完全不变）。
- **不泄露证明**：单测 `fogAiDecisionsUnchangedWhenOthersIdentitiesPermuted` 构造 PLAY/护驾/激将/求桃/流离等 6 类请求，循环 4 次轮换所有非自身座位 `Identity` 排列，断言暗置 AI 每次决策签名（选中 uid、目标座位、action）**与基线完全相等**。
- **胜率变化实测（同 5 基准种子各 500 局共 2500 局）**：
  - **全知默认 AI（原策略）**：正常终局 **2500/2500**（0 异常 0 超限 0 AI 非法）；主忠方 **73.88%**（1847 局）、反贼方 **22.16%**（554 局）、内奸 **3.96%**（99 局）。
  - **暗置 AI（`AiPlayerController(true)`，对双方均暗置）**：在 120 轮内正常分出胜负 **2439/2500（97.56%）**，0 异常、0 步数超限、0 AI 非法；正常终局内胜率五种子均值约 **主忠 41.90% / 反贼 52.40% / 内奸 5.70%**（五种子区间：主忠 39.38%–45.17%、反贼 48.87%–54.51%、内奸 4.90%–6.80%）；较全知**主忠胜率约降 32 个百分点、反贼升约 30 个百分点、内奸升约 1.7 个百分点**。原因：全知 AI 让主忠精确抱团集火反贼，暗置 AI 只能按公开手牌/装备/残血评分选目标，主忠方失去协同保护与集火能力，反贼天然人多收益放大。
  - **剩余 61 局（2.44%）触发 120 轮保护自动终局**：集中于身份不明导致的 1v1 残局双方互留闪桃互磨场景；均**正常退出 worker 线程而非死循环卡死**、0 异常 0 非法，`MatchSession` 同样内置轮数/步数/单阶段动作上限与 `close()` 打断机制保证 UI 不挂起。暗置模式同种子 3/3 抽查 `traceHash`/`stateTrace` 全等。

## 5. P4 / T5 实测验收数据
- 单测：`./gradlew build test` BUILD SUCCESSFUL，`tests=300 failures=0 errors=0 skipped=0`；新增 16 项方法：`intentSelectCardToggleAndMaxCountClamp`, `intentRespondCardSubmitsImmediatelyWithOption`, `intentCancelConfirmEndPhaseSemanticsByRequestType`, `intentConfirmPlayRequiresCardUnlessSkillAction`, `intentChooseCardsMinCountGuardAndBatchSubmit`, `intentNonCardOptionPromptsForFanJianYaoWuLiuLi`, `uiPlayerControllerBridgesWorkerThreadViaIntentsOnly`, `uiPlayerControllerCloseUnblocksWithoutHang`, `fogAiDecisionsUnchangedWhenOthersIdentitiesPermuted`, `sessionSnapshotHidesOthersIdentityAndHandsUntilGameOver`, `playerCountPresetsAndHeroSelectionDeterministic`, `pickedHeroPlacedAtViewerSeatIndex`, `autoIntentSessionCompletesAllSupportedPlayerCounts`, `sameSeedAutoIntentSessionReproducesIdenticalFinalState`, `uiControllerWorksThroughRealEngineAskRawAndAsk`, `fogAiProxyHelpUsesPublicCountryOnly`。
- headless 自对局 2500 局（默认全知标准 `SelfPlayRunner.runBatch`）：`finished=2500, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, aiIllegal=0`；5 个基准种子 `traceHash/stateTrace` 两次独立运行全等，且 `traceHash` 与 M3-2C 已验收 5 个哈希 **5/5 完全相同**（证明 core 默认行为零语义改动）。
- 大厅 B3 基线（原 jar `DesktopLauncher --hall-b3`，两次）：`firstFrameMs=651.2 / 673.6`、`avgFps=60.00`、`ok=true`、点击与 ESC 全通过，6 张截图与 `docs/shots/hall/` 基线 **MAD 全部 0.0**（≤0.5/255）。
- `.sk` 基线（原 jar `--screen sk --sk-step 0`）：`firstFrameMs=393.6ms`（<1s）、`avgFps=59.65`（≥55）、`playFps=60.00`、`ok=true`。M3-3 新对局启动器自动流程进程退出码 **0**（后台 `ThreadPoolExecutor` 正常关闭不阻塞 JVM 退出）。
- 静态与纯净：`scripts/check_core_pure.sh` **PASS**（core **172 个 class** 无 libGDX 引用，含全部新增 session 类）；`core/src/main` 与 `core/src/test` 无 `/workspace` 字符串；`GameEngine` 无 `heroId`/`getGeneralId()`；本轮新改/新建 17 个 main 与测试 Java 文件 P3C **强制/严重命中 0**（无 >120 字符行、无 `System.out`、线程全部显式 `ThreadPoolExecutor`）。
- SHA-256 与进程：`game` 既有 28 项（M1/M2/B3 代码零改动）、`data` 10683 项、`rule_spec`+build 16 项、M3-2C 锁定 23 项旧测试 + M3-2C 新增 4 项测试 SHA-256 **全部不变**；四锚点 `sk_b1.json=92176ab6…fbcc`、`sk_heads.tsv=e1c75778…d2571`、`skills.tsv=39f2441a…ea8a5`、`version.json=f5042458…cbfd` 未动；结束已停 Gradle daemon 且 `ps` 确认**无残留 Java/Xvfb/Gradle 进程**。

## 6. 运行方式与遗留
- 构建后新对局入口（原 jar 内含新增类，直接 `-cp` 指定新启动器即可，无需改 jar manifest）：
```bash
JAR=src/game/build/libs/game-0.1.0.jar
# 手动游玩：进入大厅，点 startBtn（播放 .sk play3 点击动画）→ 身份局配置 → 选将 → 开局
java -Dsgs.workspace=/workspace -cp "$JAR" com.sgsreplica.game.MatchDesktopLauncher --screen hall
# 直达配置页 / 直接按参数开局（可选 --players 4|5|6|8 --seed S --generals 8 --viewer-seat 2）
java -Dsgs.workspace=/workspace -cp "$JAR" com.sgsreplica.game.MatchDesktopLauncher --screen setup
java -Dsgs.workspace=/workspace -cp "$JAR" com.sgsreplica.game.MatchDesktopLauncher --screen match --players 6 --seed 20261230
```
- 一键自动复现两张截图与结果 JSON（无头加 `xvfb-run -a -s "-screen 0 1600x900x24" env LIBGL_ALWAYS_SOFTWARE=1`）：`MatchDesktopLauncher --screen hall --seed 20261235 --generals 14 --viewer-seat 3 --auto <输出目录> --shots-dir docs/shots`，输出 `m33_auto_result.json`（`ok=true`）与两张截图。
- **里程碑快照**：按开工指令先更新 `docs/PROGRESS.md` 与 `docs/START_HERE.md` 后执行了 `repack.sh`，产出新快照 `handover_dist_m25/handover_m33_20261228.zip`（198MB，SHA-256 `6c4743c4641a3de4851f23b25211b68bb7b0ccfaf9ae28f263adf6263cbc8dee`，不覆盖 M2.5 原快照），记录的是 M3-3 开工落盘状态（M3-2C 收口 + M3-3 待办）。
- **入口说明（遗留）**：因 `DesktopLauncher` 与 jar `Main-Class` 受保护 SHA 不可改，直接 `java -jar game-0.1.0.jar` 仍走原 M1 大厅占位流程；M3-3 对局体验需使用上方 `MatchDesktopLauncher` 命令（`docs/START_HERE.md` 已写明）。
- **身份与选将口径（待确认）**：①按“只能看到自身身份”严格要求，阵亡的非自身角色在结算前仍显示“暗置”（传统规则常亮出阵亡者身份；若需改仅调整快照一处条件）；②选将页为玩家选 1 名自己操控的武将（重复点击替换），其余 AI 武将按种子补满，若需国战式“选将组合/选多将”属后续扩展。
- **暗置 AI 表现（遗留）**：暗置策略为无状态确定性启发式，约 2.44% 批量局在 1v1 残局拖到 120 轮保护自动停止（不卡死但影响这 2.44% 局分出胜负）；后续可继续丰富暗置行为记忆/威胁模型降低拖局比例。
