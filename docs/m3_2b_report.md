# M3-2B 验收报告：魏 7 将 + 蜀 7 将技能与框架能力补齐

## 1. 结论与范围
- 范围：魏 7 将（曹操、司马懿、夏侯惇、张辽、许褚、郭嘉、甄姬）+ 蜀 7 将（刘备、关羽、张飞、赵云、马超、黄月英、诸葛亮），共 21 个技能挂接 `SkillEngine` 总线；吴群 12 将留 M3-2C（未做）。
- 结果：`./gradlew build test` 通过，**tests=196、failures=0、errors=0、skipped=0**（基线 133 + 新增 63，远超 ≥178 / 新增 ≥45）；17 个既有测试文件哈希零改动、旧断言零改动。
- 架构：全部技能经 `GeneralSkillFactory` / `SkillEngine.syncGeneralSkills`（按 `hero.skillIds` 幂等挂载，`SkillOrigin.GENERAL`）接入钩子；`GameEngine` **无 `heroId` / `getGeneralId()` 分支**，锁定技 `LOCKED` 自动生效不可关，主公技 `LORD_ONLY` 由总线强制校验 `Identity.LORD`。

## 2. 技能文本、钩子映射与字段/Lua 来源（逐将原文照抄 datapack）
- 字段来源：`data/datapack/config/app.config.character.json`（`CharacterId/Name/hp/country/Spell/gender`，均取 `exType="GCETNormal"` 标准行，`CharacterId` 1–26；曹操 16 行含 `[42,43]`）与 `app.config.spell_desc.json`（`SpellId/Name/Desc/DescDetail`）。
- Lua 来源目录均为 `data/lua_src/lua/app.skill.general.normal.*`（21 个脚本全部存在，下表行号已逐一核对）；数值/FAQ 冲突处以线上 datapack `Desc`/`DescDetail` 为准。

| 武将（character.json 字段） | datapack `spell_desc.Desc` 原文与钩子映射 | normal Lua 来源 |
| --- | --- | --- |
| 曹操（`CharacterId=16` hp=`4` country=`1` Spell=`[42, 43]`） | **奸雄(42)**〔DAMAGE_AFTER / 触发〕：当你受到伤害后，你可以获得造成此伤害的牌 | `JianXiong.lua:3-9` |
| 司马懿（`CharacterId=17` hp=`3` country=`1` Spell=`[47, 48]`） | **反馈(47)**〔DAMAGE_AFTER / 触发〕：每当你受到伤害后，你可以获得来源的一张牌<br>**鬼才(48)**〔JUDGE_REPLACE / 触发〕：每当一名角色的判定牌生效前，你可以打出一张手牌代替之 | `FanKui.lua:3-19`、`GuiCai.lua:3-19` |
| 夏侯惇（`CharacterId=18` hp=`4` country=`1` Spell=`[49]`） | **刚烈(49)**〔DAMAGE_AFTER / 触发〕：每当你受到伤害后，你可以进行判定，若结果不为红桃，来源选择一项：1.弃置两张手牌；2.受到你对其造成的1点伤害 | `GangLie.lua:4-21` |
| 张辽（`CharacterId=19` hp=`4` country=`1` Spell=`[44]`） | **突袭(44)**〔PHASE_DRAW_START / 触发〕：摸牌阶段开始时，你可以放弃摸牌并选择一至两名有手牌的其他角色，获得他们的各一张手牌 | `TuXi.lua:4-21` |
| 许褚（`CharacterId=20` hp=`4` country=`1` Spell=`[50]`） | **裸衣(50)**〔PHASE_DRAW_START+DRAW_BUFFER+DAMAGE_BEFORE / 触发〕：摸牌阶段，你可以少摸一张牌，若如此做，每当你于此回合内使用【杀】或【决斗】对目标角色造成伤害时，此伤害+1 | `LuoYi.lua:4-15` |
| 郭嘉（`CharacterId=21` hp=`3` country=`1` Spell=`[51, 52]`） | **天妒(51)**〔JUDGE_AFTER / 触发〕：当你的判定牌生效后，你可以获得此牌<br>**遗计(52)**〔DAMAGE_AFTER / 触发〕：每当你受到1点伤害后，你可以观看牌堆顶的两张牌，然后将其中一张牌交给一名角色，再将另一张牌交给一名角色 | `TianDu.lua:3-9`、`YiJi.lua:5-39` |
| 甄姬（`CharacterId=22` hp=`3` country=`1` Spell=`[45, 46]`） | **洛神(45)**〔PHASE_START(准备) / 触发〕：准备阶段开始时，你可以进行判定，若结果为黑色，你可以再次进行判定，直到出现红色的结果，然后你获得所有生效后的黑色判定牌<br>**倾国(46)**〔CARD_CONVERT / 转化〕：你可以将1张黑色手牌当【闪】使用或打出。 | `LuoShen.lua:3-23`、`QingGuo.lua:3-20` |
| 刘备（`CharacterId=1` hp=`4` country=`2` Spell=`[31, 32]`） | **仁德(31)**〔ACTIVE_SKILL(renDe) / 主动〕：出牌阶段，你可以将任意张手牌交给其他角色，然后若你于此阶段内以此法给出的牌首次达到两张或更多，你回复1点体力<br>**激将(32)**〔LORD_SKILL_REQUEST / 主公技·触发〕：主公技，其他蜀势力角色可代替你使用或打出【杀】。 | `RenDe.lua:3-8`、`JiJiang.lua:6-40` |
| 关羽（`CharacterId=2` hp=`4` country=`2` Spell=`[33]`） | **武圣(33)**〔CARD_CONVERT / 转化〕：你可以将一张红色牌当【杀】使用或打出 | `WuSheng.lua:5-32` |
| 张飞（`CharacterId=3` hp=`4` country=`2` Spell=`[34]`） | **咆哮(34)**〔CARD_LIMIT(sha_limit) / 锁定〕：锁定技，你使用【杀】无次数限制 | `PaoXiao.lua:3-12` |
| 赵云（`CharacterId=5` hp=`4` country=`2` Spell=`[37]`） | **龙胆(37)**〔CARD_CONVERT / 转化〕：你可以将一张【杀】当【闪】、【闪】当【杀】使用或打出。 | `LongDan.lua:4-40` |
| 马超（`CharacterId=6` hp=`4` country=`2` Spell=`[70, 38]`） | **马术(70)**〔DISTANCE_CALC / 锁定〕：锁定技，你与其他角色的距离-1<br>**铁骑(38)**〔CARD_RESPONSE_READY / 触发〕：每当你使用【杀】指定一名目标角色后，你可以进行判定，若结果为红色，该角色不能使用【闪】响应此【杀】 | `MaShu.lua:3-16`、`TieJi.lua:3-16` |
| 黄月英（`CharacterId=7` hp=`3` country=`2` Spell=`[39, 40]`） | **集智(39)**〔CARD_USE_DECLARED / 触发〕：每当你使用普通锦囊牌时，你可以摸一张牌<br>**奇才(40)**〔CARD_LIMIT(trick_distance) / 锁定〕：锁定技，你使用锦囊牌无距离限制 | `JiZhi.lua:3-9`、`QiCai.lua:3-9` |
| 诸葛亮（`CharacterId=4` hp=`3` country=`2` Spell=`[35, 36]`） | **观星(35)**〔PHASE_START(准备) / 触发〕：准备阶段开始时，你可以观看牌堆顶的X张牌（X为全场角色数且至多为5）并改变其中任意数量的牌的顺序并将其余的牌置于牌堆底<br>**空城(36)**〔TARGET_PROHIBIT / 锁定〕：锁定技，你没有手牌时，不能成为【杀】或【决斗】的目标。 | `GuanXing.lua:3-32`、`KongCheng.lua:3-37` |

## 3. 新增框架能力与底座（P1 五项 + 支撑）
1. **定向交牌 `giveCards` + `CARD_GIVE` 时机 / `EventType.CARD_GIVE`**：支持一次给多名角色（按座位号排序确定性执行）、全局 uid 防重；发 `CARD_LOST`/`CARD_GAINED` 批次通知与 `CARD_GIVE` 触发时机（可挂“给出后回复”等钩子），事件含 `reason/count/cardUids/toSeats` 并进入 `traceHash`，手牌变化进入 `stateTrace`。仁德基于它实现“累计首次 ≥2 张回复 1”。
2. **牌堆顶查看与重排**：`Deck.peekTopCards`（顶牌在前只读）、`reorderTop` / `GameEngine.reorderDrawPileTop`（支持放顶/放底、原子校验并集，非法重排零副作用），全程不调用 `random`，不破坏种子化洗牌确定性；观星据此实现。
3. **虚拟/转化牌通用能力（不新建伪造 `Card` 实例）**：`CARD_CONVERT` 时机收集纯元数据 `ConversionRule`；转化时仅在原 `Card` 实例上设置 transient 视图（`applyConvertView/clearConvertView`），结算后清理并把**原实例**（原 uid/花色/点数）放入弃牌堆，事件 trace 记录 `origSpellId/suit/number/converted=true`。`playConvertedCard`（出牌使用）与 `respondWithConvertedCards`（响应打出，请求 purpose 后缀 `_convert`，AI 返回真实候选 uid + `action="convert"`）双路径覆盖武圣/龙胆/倾国。
4. **HP_LOSE 与 DAMAGE 严格分离**：新增 `GameEngine.loseHp` 只发 `HP_CHANGE` 与 `HP_LOSE(nonDamage=true)` 并处理濒死，**绝不发 `DAMAGE`/`DAMAGE_BEFORE`/`DAMAGE_AFTER`**；奸雄/反馈/遗计/刚烈只挂 `DAMAGE_AFTER` 故零误触（有两条钉死单测，含真实四技能测试）。兼容说明：为守住 M3-2A 旧断言，伤害扣血路径仍保留旧 `notifyHpLose` 通知，但所有“受到伤害后”武将技能一律只挂 `DAMAGE_AFTER` 不走 `HP_LOSE`。
5. **决斗双杀 `RESPONSE_LIMIT`**：`applyDuel` 每轮经 `queryResponseCount(..., "juedou_sha", 1)` 取需打出杀数，循环累计自然杀/丈八/激将代打/转化杀，凑齐才换手，否则已打出牌保留消耗并受 1 伤。
- 统一判定 `JudgeRunner` 全程 1 次 `JUDGE_FLIP` → `JUDGE_REPLACE` 窗口（`JudgeContext.replaceJudgeCard` 改判不重翻）→ 1 次结果判定 → 1 次 `JUDGE_AFTER`（已补 `.setJudge(judgeCtx)`，天妒据此拿改判后生效牌）。

## 4. 新增单测清单（共新增 63 项，逐条方法名如下）
- `FrameworkP1M32BTest`（8 项，P1 阶段独立跑通 141 项后再进 P2）：`giveCardsMultiTargetTraceAndThresholdHeal`、`guanXingReorderDeterministicAndBottom`、`conversionPlayKeepsSuitNumberAndMaterials`、`conversionResponseShanAndShaOnceDiscard`、`wushengEquipRedCardTriggersArmorLose`、`loseHpCostNoDamageAfterOrJianXiongTrigger`、`duelResponseLimitTwoShaRequiredAndPassFails`、`conversionAiRawUidAlwaysFromCandidates`
- `WeiGeneralM32BTest`（21 项，魏 10 技能各 ≥2 正向/否定边界 + 总线同步）：
- `jianXiongGainCard`、`jianXiongSkipNoCardOrDead`、`jianXiongZhangbaTwoMaterialsBothGainedOnce`、`fanKuiTakeEquipOrHand`
- `fanKuiSkipEmptySource`、`gangLieDiscardOrDamage`、`gangLieHeartMiss`、`tuXiStealSkipDraw`
- `tuXiNoTargetNoSkip`、`luoYiDrawMinusBonusDamage`、`luoYiTurnResetNoSelfDuelBonus`、`tianDuGainEffectiveAfterReplace`
- `tianDuSkipOtherOwnerJudge`、`yiJiPerDamagePointDistribute`、`yiJiSkipWhenDeadNoDraw`、`qingGuoBlackHandShan`
- `qingGuoBlackEquipNotAllowed`、`luoShenCollectEffectiveBlacks`、`luoShenFirstRedNoCards`、`guiCaiReplacesJudgeCardOnce`
- `generalSkillsAutoSyncOnlyMountsGeneralSkillIds`
- `ShuGeneralM32BTest`（22 项，蜀 11 技能各 ≥2 正向/否定边界）：
- `renDeFirstTwoHealOnce`、`renDeCrossBatchStillOnlyOnce`、`jiJiangShuAllyProxySha`、`jiJiangNonShuAndNonLordRejected`
- `wuShengRedCardShaTrace`、`wuShengBlackCardRejected`、`paoXiaoUnlimitedSha`、`paoXiaoStackLianNuNoLimit`
- `longDanShaShanBothWays`、`longDanRejectEquipCard`、`maShuDistanceMinusOneFloor`、`maShuDefenseDistanceUnchanged`
- `tieQiRedBanShanAndBagua`、`tieQiBlackAllowNormalShan`、`jiZhiDrawNormalTrick`、`jiZhiSkipDelayedTrick`
- `qiCaiIgnoreTrickDistance`、`qiCaiShaRangeUnchanged`、`guanXingReorderAndBottom`、`guanXingXCapFiveByAliveCount`
- `kongChengBlockShaTarget`、`kongChengNotBlockNanmanAoe`
- `GeneralInteractionM32BTest`（12 项，交互 ≥8 项 + 硬约束钉死项）：
- `guicaiChangesTieQiJudgeResult`、`kongChengCannotBeTargetedByShaOrDuel`、`jijiangShuAllyRespondsWeiAllyIgnored`、`paoXiaoPlusLianNuBothUnlimited`
- `wushengRedCardConversionPathArmorCheck`、`tianduGainsJudgeCardAfterGuicaiReplace`、`qicaiShunshouBeyondOneSeatDistance`、`yijiGanglieFeedbackDamageAfterOrderNoCrossTalk`
- `luoshenStopsWhenGuicaiTurnsRed`、`loseHpCostTriggersNoneOfJianXiongFanKuiYijiGanglie`、`luoYiPlusGuDingPlusTengJiaStackStillAdditive`、`wushengRedResponseDuelPath`
- 点名交互覆盖对照：鬼才改铁骑=`guicaiChangesTieQiJudgeResult`；空城不能被指定=`kongChengCannotBeTargetedByShaOrDuel`（另 `kongChengBlockShaTarget`）；激将与同势力队友=`jijiangShuAllyRespondsWeiAllyIgnored`（另 `jiJiangShuAllyProxySha`/`jiJiangNonShuAndNonLordRejected`）；咆哮+诸葛连弩=`paoXiaoPlusLianNuBothUnlimited`（另 `paoXiaoStackLianNuNoLimit`）；武圣红牌转化路径=`wushengRedCardConversionPathArmorCheck`+`wushengRedResponseDuelPath`；天妒获得判定牌=`tianduGainsJudgeCardAfterGuicaiReplace`（另 `tianDuGainEffectiveAfterReplace`）；奇才无视距离=`qicaiShunshouBeyondOneSeatDistance`+`qiCaiIgnoreTrickDistance`；受伤后顺序不串=`yijiGanglieFeedbackDamageAfterOrderNoCrossTalk`（反间属周瑜留 M3-2C，改用刚烈+反馈+遗计同场验证）；HP_LOSE 钉死=`loseHpCostTriggersNoneOfJianXiongFanKuiYijiGanglie`。

## 5. P4 实测验收数据
- 单测：`./gradlew build test --no-daemon` → BUILD SUCCESSFUL，XML 汇总 `tests=196, failures=0, errors=0, skipped=0`。
- 自对局：`SelfPlayRunner` 接入正式 26 将（新建 `StandardHeroes` 取 `character.json` 标准 `GCETNormal` 行 `hp/country/Spell` 字段）及转化杀/仁德/观星等 AI 固定策略；5 个基准种子（20261228、8888、12345、99999、20270101）**各 500 局共 2500 局**：`finished=2500, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, aiIllegal=0`，每种子三阵营均有胜场（主忠 69.8%–74.8%、反贼 19.8%–26.0%、内奸 4.0%–5.4%）；旧测试内 5 种子×100 局同样全绿；同种子两次 `traceHash`/`stateTrace` 全等（含多交牌场景）。
- 自对局五种子 500 局均值步数/最大步数：20261228 avgSteps=304.13 maxSteps=1444；8888 avg=309.12 max=1098；12345 avg=294.80 max=1284；99999 avg=294.41 max=910；20270101 avg=284.34 max=811（保护上限远低于触发阈值）。
- 界面回归（Xvfb 软渲染实测）：大厅 B3 两次 `firstFrameMs=797.4 / 641.9`、`avgFps=60.00`，三张截图与 `docs/shots/hall/` 基线 **MAD=0.000000**（≤0.5/255）；`--screen sk` `firstFrameMs=391.4ms`（<1s）、`avgFps=59.64`（≥55）、`playFps=60.00`。
- 静态与红线：`check_core_pure.sh` **PASS**（132 个 class 无 libGDX 引用）；`core/src/main` 与 `core/src/test` 无 `/workspace` 字符串；24 个新改/新建 Java 文件（含全部 main 改动文件与新测试）P3C 脚本强制/严重命中 **0**、>120 字符行 **0**；`game`（28 项）、`data`（10683 项）、`rule_spec`+build（16 项，含 `docs/rule_spec*.md`）、旧测试（17 项）四组 SHA-256 全部不变。

## 6. 开发中发现并修复的问题
- 跨座位全局时机串扰：初版 `PaoXiao`/`QiCai`/`LuoYi`/`TuXi` 等漏校验上下文 `actor` 为技能主，导致咆哮给全场无限杀、他人摸牌阶段也触发突袭/裸衣；已全部补上 `actor==owner`（反馈/刚烈补 `victim==owner`）并以自对局 2500 局 0 非法/0 超限回归验证。
- `DamageAfterFrame` 重入重发缺陷：原实现 `step()` 内触发 `DAMAGE_AFTER` 后返回 `true`，若技能在 `onTrigger` 内嵌套造成伤害压入新子帧，`ResolutionStack` 会在子帧结算后再次 `step` 同一帧导致 `DAMAGE_AFTER` 被重复触发（刚烈自循环实测复现）；已为 `DamageAfterFrame` 加一次性 `fired` 守卫保证同一帧只触发一次，全部旧测试（含栈帧测试）零断言改动通过。

## 7. 与官方/Lua 差异、待确认与遗留
- **曹操护驾(43)**：`character.json` 曹操标准行 `Spell=[42,43]`，但护驾不在本轮 P2 点名列表内，按已确认大纲默认未实现（遗留存档，建议随群势力主公技或后续补丁处理）；其余吴群 12 将技能（含周瑜反间、吕布无双本体技能 id 66 的正式技能绑定，仅测试了决斗 `RESPONSE_LIMIT` 机制）均留 M3-2C。
- **鬼才替换次数**：当前实现 `!isReplaced()` 限制同一次判定只能被本技能替换一次；datapack FAQ 提到多个改判技并存时“以最后一个改判技能为准”（如鬼道后于鬼才时如何共存涉及 `JUDGE_REPLACE` 座次优先级细化），标 **待确认**。
- **观星排序粒度**：支持将所选牌置于牌堆底、其余观看牌保持原相对顺序放回牌堆顶（未提供对顶部子集任意两两交换 UI，框架层 `reorderDrawPileTop` 已支持任意 `topOrder`）；AI 策略为把价值最低的约一半牌放底。
- **马术作用方向**：当前仅减免马超计算他人距离的进攻向（防御向他人算与马超距离不变，与 `MaShu.lua` `getAttackDistance` 口径一致）；`QiCai` 已同时覆盖顺手牵羊与兵粮寸断距离。
- **激将覆盖范围**：当前在 `LORD_SKILL_REQUEST` 挂接，已被 `applyDuel` 与南蛮 `applyAoeResponse` 调用（即南蛮/决斗的杀响应可激将代打，与官方“使用或打出”范围中的“打出”一致；主动出牌阶段使用杀时的激将入口未单独扩展，标 **待确认** 是否在后续补齐）。
- **洛神/观星准备阶段条件**：均要求本人 `PREPARE` 正常开始（翻面跳过回合自然不触发准备阶段）；天妒/遗计仅在存活且未处濒死（hp>0）时发动，符合 `DescDetail` FAQ。
