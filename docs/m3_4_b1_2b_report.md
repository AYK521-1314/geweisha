# M3-4 B1-2b（阴包+雷包）交付验收报告
> 验收日期：2026-12-29；基线：B1-2a 450 测试全绿；最终构建：`./gradlew build test :game:jar --no-daemon` BUILD SUCCESSFUL。
> 口径原则：以 datapack `Desc`/`FAQ` 为准，客户端 Lua 仅补构造参数与选择路径。33 技能 `DescDetail` 33/33 全空；`data/datapack/config/app.config.spell_desc.json` 为单行 JSON（所有条目均位于第 1 行，下文以 `spell_desc.json:1(SkillID=…)` 精确指代条目）。

## 1. 范围与红线核对
- 阴包 cid 90–97（严颜/王平/陆绩/孙亮/王基/蒯良蒯越/许攸/卢植）18 SpellId + 雷包 cid 98–105（陈到/诸葛瞻/周妃/陆抗/郝昭/毌丘俭/袁术/张绣）15 SpellId = **16 名普通将 / 33 去重 SpellId**。
- 衍生净增 2 个新 ID：破势授怀柔 **165**、鸿举授清侧 **169**（雷包版，非 3585/3637），合计 **35 个新注册技能 ID**；决堰宝物限时复用已注册集智 **39**。
- 神张辽（cid 211/280）、神甘宁（cid 212）属 `GCETShen` 归 B1-3，未做；未做一将/国战；未回改 `PROGRESS.md` §7 口径（鬼才/鬼道顺序、神速/铁骑）。
- 保护核验：四锚点 SHA 全等；`game` 仅授权改 `MatchSetupView.java`（12×7=74 格及网格提示文案），`m32a` 28 个受保护 game 文件 **28/28 不变**，其余 M1/M2/M3-3 UI 未动；`all_tests_before.sha` **38/38 旧测试零改动**。

## 2. 三处差异裁决与原文行号
- **差异①：类型/FAQ 缺失与转换技限次、切换**
  - `AniType` 与类型不符：兵略 143 `ani=5` 实为锁定、掣政 148 `ani=7` 锁定、整论 146 `ani=7` 非转换、成略 152 `ani=5` 才是转换（均 `spell_desc.json:1` 对应 `SkillID` 条目 `Desc` 原文）。一律按 **Desc 关键词 + Lua `activeMode`** 判定；Lua 仅补模式与选择器参数。
  - 转换状态依据：`SwitchSkill.lua:6-18`（`skillCache` 值 2 为阴、其余为阳，`isYangState/isYinState`）、`SwitchSkill.lua:20-32`（按服务端消息更新阴阳缓存与使用次数）；`Skill.lua:17`（未配 `timeLimitRound` 默认 `MAX_NUMBER`）。
  - 拒战 141：Desc“转换技，阳…阴…”无每回合限次字样（`spell_desc.json:1(SkillID=141)`）→ **无每回合限次，每次成功发动翻转**；`JuZhan.lua:4-11` 仅取 `SwitchSkill` + `ASK` 模式与 `NORMAL|EQUIP` 响应参数。
  - 成略 152：Desc“出牌阶段限一次”（`spell_desc.json:1(SkillID=152)`）→ **整技每回合限 1**，与 `ChengLve.lua:5-10`（`ChengLve.lua:9` `timeLimitRound = 1`）一致，成功发动翻转阴阳。
  - 审时 151：Desc 阳“出牌阶段限一次”、阴为受伤触发技且未写每回合限次（`spell_desc.json:1(SkillID=151)`）→ **阳限 1、阴触发后翻回阳**；Lua 分支见 `ShenShi.lua:23-28`（阴 `ASK`、阳 `ACTIVE`）与 `ShenShi.lua:29-33`（非当前形态/分支 `1` 次，触发分支 `MAX_NUMBER`）。为遵循“阴触发后回阳”，阴发动由状态机直接切回阳（不依赖 `MAX_NUMBER` 连发）。
  - 贞良 156：Desc 阳“出牌阶段限一次”、阴为回合外触发技（`spell_desc.json:1(SkillID=156)`）→ **阳限 1、阴每次发动后回阳**；Lua 见 `ZhenLiang.lua:36-41`（阳 `ACTIVE`、阴 `ASK`）与 `ZhenLiang.lua:60-65`（阳 `1`、阴 `MAX_NUMBER`）。四转换技共用 `ConversionStateMachine`：`cv:` 跨回合存阴阳，`cvt:` 每回合限次在本人回合开始清理，`removeGeneralSkill` 全清。
  - “颜色/类别”术语：贞良颜色代价指红/黑颜色，“类别”指基本/锦囊/装备（`MingRen.lua:88-93` 按阴阳缓存展示提示佐证分支语义）。
- **差异②：废除粒度/清场/恢复与雄乱、怀柔、清侧**
  - 决堰坐骑粒度：Desc“废除你装备区里的一个装备栏”（`spell_desc.json:1(SkillID=163)`），Lua 为 **4 个区域按钮**：`JueYan.lua:20-44`（武器 param=1、防具 param=2、坐骑 param=3、宝物 param=4），其中 `JueYan.lua:34-37` 坐骑按钮以 `hasZone(HORSE_ATT) or hasZone(HORSE_DEF)` 判可用。按拍板 **坐骑 `+1/-1` 同废为同一区域**，`Player.isEquipZoneFullyAbolished()` 查 5 个 `EquipSlot` 全废（坐骑同废后与 4 类全废等价）判破势（Desc `spell_desc.json:1(SkillID=164)`“装备栏均被废除或体力值为1”），内部 trace 仍记具体 5 槽集合。
  - 废除清场与恢复：废除时槽内现装备/判定区现牌移入弃牌堆；本批决堰/雄乱废除**永久有效、不自动回合末恢复**（破势后也不自动恢复）；保留通用恢复 API 供测试与后续批次。
  - 雄乱 170：Desc“限定技…废除你的判定区和装备区…直到回合结束，你对其使用牌无距离和次数限制，其不能使用和打出手牌”（`spell_desc.json:1(SkillID=170)`）→ **废判定区+全部装备栏**，仅距离/次数/禁手牌到回合末；`canUse` 要求自身判定区与装备区均未废（`XiongLuan.lua:14-19` `hasZone(ZONE_EQUIP) and hasZone(ZONE_JUDGE)`），限定技每局限 1（`XiongLuan.lua:10` `timeLimitGame = 1`）。
  - 怀柔 165：按拍板 **仅重铸装备区装备牌**，不允许手牌中装备牌；依据 `HuaiRou.lua:4-10`（`HuaiRou.lua:9-10` `cardUseType = RESET`、`requestCardType = bit.bor(SeatCardType.EQUIP, SeatCardType.EQUIP_NORMAL)` 不含手牌位 `NORMAL`）。重铸后入弃牌堆并摸 1。
  - 清侧 169：按拍板 **仅弃场上装备区/判定区牌且须有“荣”才能发动**，发动移去 1 荣；依据 `QingCe.lua:21-22`（`EQUIP|DECIDE` 不含手牌）与 `QingCe.lua:55-58`（`getSkillOutsideCards(ZHENG_RONG)` 非空校验）、`QingCe.lua:62-71`（场上 `getEquipCardCnt()+getJudgeCardCnt() > 0`）。清侧 ID 取雷包连号 169 而非同名 3585/3637。
- **差异③：贞良代价/数值、往烈 2702 版本与强命、奇制与兵略**
  - 贞良颜色：按 Desc“弃置 x 张与‘任’颜色相同的牌”（`spell_desc.json:1(SkillID=156)`）按红/黑颜色过滤，**不采** `ZhenLiang.lua:42-57` 写死 `{Spade,Club}`（黑桃/梅花）且 `if not isRed or not {...} then end` 空语句的 `getRequestFlowers`；`ZhenLiang.lua:68,71,73,77,80` 调试 `print` 均不引入。
  - 贞良阳 X：按 Desc“之差且至少为 1”实现 `X = max(1, |体力差|)`，与 `ZhenLiang.lua:76-78`（`hpCnt = math.abs(...)`、`hpCnt > 0 and hpCnt or 1`）一致；`DuWuCardSelector.lua:24-36` 只算攻击距离/范围补偿不判颜色，不据其改判色。
  - 贞良阴：Desc“回合外，当你使用或打出的牌进入弃牌堆时，若此牌与‘任’类别相同，则你可令一名角色摸一张牌”（`spell_desc.json:1(SkillID=156)`），接 `CARD_TO_DISCARD` 钩子并每次发动翻回阳。
  - 往烈 2702 版本：陈到 SpellId 为 **2702**（`spell_desc.json:1(SkillID=2702)`）。`SkillId.lua:160` 为 `WANG_LIE = 157`（旧版，`lei/WangLie.lua:5-7` 默认 `skillId or SkillId.WANG_LIE` 对应旧 157）；`SkillId.lua:1588` 为 `WANG_LIE_NEW = 2702`。`lei/WangLie.lua:4-8` 无强命/距离参数（旧 157 逻辑由服务端处理），故 `skills.tsv` 未显式收录 2702 属预期，按 Desc 独立实现。
  - 往烈前两张无距离：按 Desc“对其他角色使用的前两张牌无距离限制”对全部牌生效、仅计对其他角色的牌（自己使用牌不耗额度），与客户端 `JinNangSkill.lua:101-103`（锦囊 `wangLieNewData[1] < 2` 豁免）和 `Sha.lua:233-235`（杀 `2 > wangLieNewData[1]` 豁免）相互印证。
  - 往烈“不能被响应”：按 Desc 字面 **全响应禁止**（闪、南蛮/决斗出杀、无懈等一律拦截，含父荫“无效”不同机制互不覆盖），发动后本出牌阶段不能再对其他角色用牌（阶段末清除）；`lei/WangLie.lua:6-7` `activeMode=ASK` 作为发动询问模式参考。
  - 奇制 273 多目标：按 Desc“当你使用基本牌或锦囊牌指定目标后”（`spell_desc.json:1(SkillID=273)`）在 **每次 `CARD_TARGET_SELECTED`** 触发，目标排除此牌已指定目标（`QiZhi.lua:26-37` 遍历目标排除 `datas`），只弃手牌/装备区牌后其摸 1（`QiZhi.lua:23-25` `NORMAL|EQUIP` 与 `v:getHandCardCnt() + v:getEquipCardCnt() > 0`）。
  - 兵略 143 历史目标：Desc“若目标与你之前指定的目标均不相同”（`spell_desc.json:1(SkillID=143)`）按 **本局累计不同目标座位集合** 判定（非仅上一次目标），历史集合入 trace 且整局不清。

## 3. P1 框架、P2 武将/池/UI 与 AI
- P1（15 项测试先行测绿后再进 P2）：
  - 废除/恢复：`Player` 记录 `abolishedEquipSlots`（`EnumSet<EquipSlot>`）与 `judgeZoneAbolished`，非默认写入 trace；统一拦截装备写入与延时锦囊/闪电置入传递；现牌入弃牌堆；提供通用恢复接口。
  - 转换状态机：`cv:<seat>:<sid>`（1 阳/2 阴）与 `cvt:` 回合限次标记存 `globalMarks` 自动入 trace；`removeGeneralSkill` 同步清两键。
  - 区域/牌堆原语：新增 `CARD_OUTSIDE_CHANGE`（out/in，带技能组）与 `CARD_TO_DISCARD` 时机；`putCardToDrawPileTop`、`drawBottom`（底摸不扰判定顶翻）、装备重铸 `recastOwnedCard`（入弃牌堆+摸 1+`CARD_RECAST`）、跨持有者外置 `putCardOutsideFrom`（保证外置转移总牌数守恒）。
  - 通用钩子：限时用牌禁选/禁对他人用牌、禁出禁打手牌（含转化响应）、指定花色无距离次数、额外杀配额与手牌上限、谦节禁横置/延时锦囊/禁作拼点目标、牌级不能被响应、本回合用牌数与类别统计；查询接口无监听零广播，非默认数据才入 trace。
- P2 武将技能清单（`YinLeiHeroes` 字段照抄 `character.json`，35 个新 ID 全部经 `GeneralSkillFactory` 注册并有测试覆盖）：

| 阴包武将（cid） | 初始 SpellId | 雷包武将（cid） | 初始 SpellId |
|---|---|---|---|
| 严颜（90） | 拒战 141 | 陈到（98） | 往烈 2702 |
| 王平（91） | 飞军 142、兵略 143 | 诸葛瞻（99） | 罪论 158、父荫 159 |
| 陆绩（92） | 怀橘 144、遗礼 145、整论 146 | 周妃（100） | 良姻 160、箜声 161 |
| 孙亮（93） | 溃诛 147、掣政 148、立军 149 | 陆抗（101） | 谦节 162、决堰 163、破势 164（衍生怀柔 165） |
| 王基（94） | 奇制 273、进趋 274 | 郝昭（102） | 镇骨 166 |
| 蒯良蒯越（95） | 荐降 150、审时 151 | 毌丘俭（103） | 征荣 167、鸿举 168（衍生清侧 169） |
| 许攸（96） | 成略 152、恃才 153、寸目 154 | 袁术（104） | 庸肆 202、伪帝 203（主公技） |
| 卢植（97） | 明任 155、贞良 156 | 张绣（105） | 雄乱 170、从谏 171 |

- 卡池与 UI：`YinLeiHeroes.mixedPool74()` = 58+16 精确 74 将（`mixedPool58()` 不动）；`MatchSetup.resolveHeroes` 查找池加入 16 将（随机补满仍走原池）。`MatchSetupView` 仅网格改为 `12×7`（`cols=12, cw=112, ch=68, sx=95, sy=132`，最下沿 y=644 不碰 y=700 按钮区）并同步网格提示文案，SHA-256 更新为 `1c672fe1626a9a47290fa36de603178a125c4766ec91fb73e8e28e3e9c7fdad6`（已登 `PROGRESS.md` §6）。
- AI：`MatchPlaySupport.putYinLeiActiveAttrs` 暴露主动技与代价参数，接入 `AiPlayerController`（`yl_` action；不限次主动技 `attempted` 每回合节流防刷步）；谦节拼点过滤同步接入驱虎/天义预检与烈刃/制霸/天义实现。

## 4. P3 测试规模与覆盖
- 新增 **90 项**（目标 ≥60）：P1 框架 15（`FrameworkP1B12bTest`）+ 阴包 29（`YinHeroesB12bTest`）+ 雷包 26（`LeiHeroesB12bTest`）+ 跨技能/引擎交互 20（`YinLeiInteractionB12bTest`），辅助 `B12bSupport`；450 + 90 = **540 全绿**，旧测试断言零改动。
- 每将专属测试数（均 ≥2）：阴包严颜 3、王平 3、陆绩 3、孙亮 4、王基 3、蒯良蒯越 5、许攸 4、卢植 4；雷包陈到 3、诸葛瞻 3、周妃 3、陆抗 5、郝昭 2、毌丘俭 3、袁术 3、张绣 3（另有 1 项雄乱×清侧跨将测试计入雷包 26 项）。
- 交互 **20 项**（要求 ≥10，亦超计划 14）；新增 5 个测试/辅助文件 SHA-256 已锁存至 artifact `m340b/b12b_tests.sha`。

## 5. P4 验收实测（最终代码）
- 全量测试与构建：`./gradlew build test :game:jar --no-daemon` → `BUILD SUCCESSFUL`，XML 汇总 **`tests=540 failures=0 errors=0 skipped=0`**。
- 74 将池 + 160 军争牌堆（`mixedPool74()` + `StandardDeck.buildWithJunZheng()`）5 种子（`20261228/8888/12345/99999/20270101`）×500=2500 局双跑（每种子批量 500 局两跑 + 单局 `runGame` 两跑）：
  - `SUMMARY_JZ74 total=2500 finished=2500 exception=0 mr=0 ms=0 aiIllegal=0 reproSeeds=5/5`（复跑耗时 66.3s）。
  - 5 种子 `batch500HashStateEq`（500 局 `traceHashes` 与 `stateTraces` 全列表相等）与 `singleTraceStateEq`（单局 `traceHash/stateTrace` 相等）全部 `true`。
- B1-2b 74 池新 `traceHash` 基线（单局 `runGame(GameConfig.standard5(seed), AiPlayerController.SHARED, buildWithJunZheng(), mixedPool74())` 口径，与 B1-1/B1-2a 单局基线口径一致）：
  - `20261228` → `956e6e6a6ef7768514eeda5b7d698bca0c8ee9b4920af0bdf531a22d632fb91d`（主忠 56.60% / 反贼 35.20% / 内奸 8.20%）
  - `8888` → `65b9f0d60cfca33c3eb20c763273d9a394ae8ff6a2b4788cd03764fa1fe84d85`（主忠 59.40% / 反贼 30.60% / 内奸 10.00%）
  - `12345` → `86e4698c322a5125659ce30954d66896c01ed57c22fb09752b4a6a1a6159457c`（主忠 58.20% / 反贼 33.80% / 内奸 8.00%）
  - `99999` → `383303f11e0d3d57fabd919fa8fd76456e65ae672dd3d83ee967a0d4e3850463`（主忠 56.20% / 反贼 34.60% / 内奸 9.20%）
  - `20270101` → `ec55b2b27a7ed297c6163fc3d832176f6591d765db054621733d43c6de449beb`（主忠 55.20% / 反贼 35.80% / 内奸 9.00%）
- 旧哈希保护：同轮程序实测 **B1-2a 58 池 5 个旧 `traceHash` 5/5 原值不变**，**B1-1 42 池 5 个旧 `traceHash` 5/5 原值不变**（58 池数值见 `PROGRESS.md` §8，42 池见 `docs/START_HERE.md` §2.1）。
- UI 实测（`xvfb-run` + `LIBGL_ALWAYS_SOFTWARE=1`）：
  - 大厅 B3：两轮各 3 张截图对比 `docs/shots/hall` **6/6 MAD=0.000000**；热态复跑 `ok=true, firstFrameMs=663.3, avgFps=60.00, p99Ms=16.71`、点击/ESC/intro 全过（首轮冷启动首帧 1074.9ms，MAD 同为 0.0，`avgFps=60.00`，与既往冷态现象一致）。
  - `.sk`（`--screen sk --sk-step 0`）：`ok=true, firstFrameMs=449.8（<1000ms）, loadMs=168.4, avgFps=59.64（≥55）, playFps=60.00, nonFinite=0`。
  - M3-3 入口回归：基线 `--seed 20261240 --generals 16 --viewer-seat 2` 第 26 轮反贼胜（主公阵亡）与阴雷组合 `--generals 90,98` 第 4 轮反贼胜（主公阵亡）均 `ok=true, gameOver=true, illegalAiAttempts=0, fogInvariantHeld=true, startBtnClickPlayDelta=1, sawPlay3Anim=true`（截图存 `/tmp` 未覆盖 `docs/shots` 旧图）。
  - 74 选将网格：实机从配置页点击进入选将页截图 `docs/shots/b12b_setup74_draft.png`，12 列×7 行完整显示刘备至张绣 74 将（末行袁术/张绣），提示文案为 74 将，底部按钮无遮挡。
- 静态守护：`check_core_pure.sh` **PASS**（core 296 个 class 无 libGDX）；core main/test 含 `/workspace` 字面量 **0**；`GameEngine` 含 `heroId/getGeneralId` **0**；AI 包无 `Math.random` 与非确定性随机（仅 `SelfPlayRunner.java:145`、`StandardHeroes.java:66` 两处既有的 `new Random(固定种子^常量)` 确定性洗牌，非本批改动）；本批新增技能/框架文件无 `System.out/err` 调试输出。
- P3C（官方 `check_java_style.py --strict`）：18 个本批相关主/测文件（含 `GameEngine`、`MatchPlaySupport`、`AiPlayerController`、阴/雷/风/林/山技能改动文件、`MatchSetupView` 及全部 B1-2b 新测试）单文件扫描退出码全 0，**强制/严重合计 0**；仅 11 条 `JAVA-017` 方法超 80 行“推荐”提示（`GameEngine` 5、`MatchPlaySupport` 3、`AiPlayerController` 3，其余文件 0）。
- 哈希与锁清单：全量 `.sha` 锁清单去重 **10786 项核验 `missing=0`**，仅 2 项与旧锁值不同且均属已登 §6 白名单：`MilitaryCardsM340Test.java`（`ce38f3ae…` → 已验收 `409bcc57…`，本批未再改）与 `MatchSetupView.java`（→ `1c672fe1…`）。四锚点实测：`data/sk_b1.json=92176ab6…fbcc`、`data/sk_heads.tsv=e1c75778…2571`、`data/skills.tsv=39f2441a…8a5`、`data/version.json=f5042458…8bfd` 全未变。

## 6. P3/P4 定位并修复的真实缺陷（均已配回归测试）
- **征荣跨持有者外置**：原 `putCardOutside` 仅从 owner 自身区域找牌，导致把目标牌置“荣”失败；新增 `GameEngine.putCardOutsideFrom(holder, owner, …)` 并令 `ZhengRongSkill` 调用，征荣外置与良姻联动、全场牌数守恒均测绿。
- **庸肆摸牌阶段门控**：`YongSiSkill.canTrigger` 原 `DRAW_BUFFER` 分支未限定摸牌阶段，会覆盖非摸牌阶段摸牌；已按 Desc 202 加 `Phase.DRAW` 且当前回合为本人限制。
- **谦节拼点边界与候选污染**：Desc 162 为“不能成为…其他角色拼点的目标”，陆抗本人仍可发起拼点（`runPindian` 仅校验目标，配回归测试 `qianJieHolderCanInitiatePindianButCannotBeTargeted`）；74 池 2500 局首验暴露驱虎/天义/烈刃/制霸候选含陆抗引发“拼点目标处于禁止状态”，已在候选与技能入口统一过滤 `isPindianTargetProhibited`（无监听零广播），并同步过滤 UI 主动预检。
- **顺手多花色豁免 AI 选牌**：成略仅解锁部分花色时，74 池首验出现 11 次“许攸顺手牵羊距离超限”。修复中坚持预检原调用序不变（保护 58/42 池哈希），改由 AI 侧 `pickShunshouForTarget` **纯读 globalMarks** 选豁免花色顺手（不调 `DistanceRules`/`isTrickDistanceUnlimited` 广播），修复后 `aiIllegal=0` 且 58/42 池旧 `traceHash` 5/5 复原（配 `multiSuitShunshouAiPickChoosesUnlockedSuitWithoutExtraSkillEvents` 验证决策前后事件历史与 `toTraceString` 零变化）。
- **恃才清理**：删除 `ShiCaiSkill` 开发期多调一次 `putCardToDrawPileTop` 的调试块与全部 `DBG` 输出，恢复 Desc 单次“置于牌堆顶并摸 1”干净逻辑。

## 7. 里程碑与快照
- 开工落盘快照：`handover_dist_m25/handover_b1_2b_start_20261229.zip`（附 `.sha256`）。
- 完成快照：`handover_dist_m25/handover_b1_2b_done_20261229.zip`（附同目录 `.sha256` 校验文件，`PROGRESS.md`、`docs/START_HERE.md` 已同步回填）。
