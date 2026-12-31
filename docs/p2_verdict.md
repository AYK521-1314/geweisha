# P2 逻辑归属判定报告：Lua 是客户端表现逻辑还是完整规则实现？

> 判定方法：全量 9,487 个 `game.zip` Lua 模块已反编译为可读源码（`work/p1/lua/*.lua`）。遵循“参考代码是唯一事实源”原则，所有结论均以**模块名 + 函数名 + 行号**引用反编译源码实证，未凭记忆或猜测下结论。

## 一、三选一最终判定

### ✅ 判定结论：选项 2 —— **规则仍在服务端（走原计划自建规则引擎，Lua 作“效果描述与规则条件”参考）**

**精确限定（避免误读选项 2 字面的“只有 UI”）**：
这批 Lua **不是纯粹的动画/语音播放器**，而是 **“服务端权威结算 + 客户端本地预检规则子集 + 交互选项构造 + UI/状态表现”的混合体**：
- **包含部分本地规则子集（可用于 M3 规则条件参考）**：环形座位距离与攻防距离公式、大量 `canUse` 可用性条件、目标选择合法性判断、判定牌点数/花色条件判断。
- **但不含服务端同构的完整结算链（不满足选项 1）**：伤害结算裁决、摸牌堆洗牌与摸牌发牌、判定牌抽取执行、阶段与回合状态机推进、伤害最终扣血均**依赖服务端协议下发结果**，客户端收到通知后更新数值并分发 UI 事件。
- **也不满足选项 3（不能简单转标准 bytecode 用 LuaJ 直跑省掉重写）**：Lua 模块深度耦合客户端引擎与 UI/网络对象（`cc.*` Cocos 节点、`app.gameManager`、事件分发器 `dispatchEvent`、UI 组件 `GameSeatCcb` 等）以及 **976 个不同的网络协议消息名**（全源码去重统计 `app.netEngine:send("...")`），独立放进 LuaJ 沙箱运行技能会立即因缺少网络响应与 UI/引擎对象而中断。

**对 M3 工作量估算的直接改写**：**必须自建 M3 规则引擎（伤害结算、判定队列、摸牌堆/洗牌、阶段流转），不能照搬客户端 Lua 当现成引擎，也不能靠 LuaJ 托管技能运行。** 但 M3 不必“从零闭门重写规则细节”——可以直接把 Lua 里的 **距离公式、可用性条件（`canUse`）、技能触发参数与效果数值表（`app.config.*`）** 作为逐条对照的规格书（下文给出可直接采信的参考点）。

---

## 二、逐项证据（模块名 + 函数名 + 行号 + 关键源码事实）

### 1. 摸牌堆与洗牌：服务端权威下发，客户端只维护显示计数与缓存通知参数
- `app.manager.game.GameManager.lua:5414-5420`（文件 `app.manager.game.GameManager.lua`，函数 `GameManager:updateCardPileCount(val)`）：
  - 第 5415 行 `self.cardPileCnt = self.cardPileCnt + (val or 0)`：牌堆剩余数仅做增量加减，随后第 5416–5419 行 `self:dispatchEvent({name = self.EVENT_UPDATE_CARDPILE_CNT, ...})` 派发界面刷新事件；**无牌堆数组、无发牌出栈逻辑**。
- `app.manager.game.GameManager.lua:6350-6356`（函数 `GameManager:onModeShuffleDataNotify(event)`）：
  - 第 6351–6352 行直接 `local param = event.param; self.shuffleInfo[param.mode_id] = param` 保存服务端洗牌通知数据，然后派发 UI 事件。
- 全库检索 `shuffle` / `cardPile` 函数定义未见身份局牌堆本地洗牌发牌实现（仅搜索到战斗观战洗牌展示 `onShowModeshuffle`、`GameMenuLayer:onUpdateCardPileCnt(event)` 等 UI 更新函数及副本/非身份玩法工具函数）。

### 2. 伤害与体力结算：数值由服务端消息参数给出，HP 变化由事件驱动 UI
- `app.skill.general.zhilanyushu.JueYan.lua:27-32`（函数 `JueYan:updateRoleDataResponse(msg, srcSeat, CleanSeatState)`）：
  - 第 28 行先调父类响应函数，第 29–30 行 `if srcSeat and msg.is_spell then JueYan.JueYanData = msg.data or {}` 将服务端消息携带的数据数组存为技能数值；随后 `getJueYanData()`（第 58–64 行）从中取出 `damageCnt`、`hpCnt`、`cardCnt` 供界面文案占位替换（第 39–41 行 `string.gsub`）。**客户端技能本身不算伤害公式，只接收并展示数值。**
- `app.skill.general.online.ZhuiJiOne.lua:28`：`local hurtValue = msg.data[idx + 1]`，伤害数值直接取自消息 `msg.data`。
- `app.view.game.GameSeatCcb.lua:3711`（`GameSeatCcb:updateHp(event)`）与 `app.view.game.seat.SelfSeatView.lua:47`（`SelfSeatView:updateHp(event)`）：生命值刷新以 `event`（视图层事件）为入参更新血条组件。
- 全库共检索到 **755 处** `function ...:updateRoleDataResponse(msg, ...)` 定义——这是服务端 `spell`/结算响应消息驱动各技能类更新数据与表现的统一入口模式。

### 3. 判定：本地有“判定条件公式”（可用于 M3 校验与参考），但判牌抽取不由客户端随机执行
- `app.skill.normal.jinnang.ShanDian.lua:13-15`（函数 `ShanDian:isJudgeSuccess(card)`）：
  - 第 14 行 `return self:isJudgeColor(card:getColor()) and card:getNumber() >= 2 and card:getNumber() <= 9` —— **本地明确写出了闪电判定条件（黑桃花色且点数 2–9）**（配合第 8–10 行 `judgeSuccessColor = { CardFlower.Spade }`）。
- `app.skill.general.normal.GuiCai.lua:13`（`GuiCai:isChangeJudge()`）与 `app.skill.general.xinghecuican.DangChen.lua:61`（`isJudgeSkill()`）：提供改判/判定技能标记。
- 而判牌过程展示在视图层处理：`app.view.game.GameSeatCcb.lua:1756` `GameSeatCcb:showJudgeInfo(info)`、`:4386` `onJudgeSucced(event)`，均以事件数据为输入进行展示。这说明客户端知道“判定是否成功”的规则条件，但判哪张牌、判后牌堆流转由服务端决定。

### 4. 距离计算：客户端有完整可用的本地公式（可直接移植到 M3）
- `app.manager.game.GameManager.lua:715-720`（函数 `GameManager:getDistance(seat1, seat2)`）：
  - 第 716 行取基础间隔 `self:getFixSeatGap(seat1, seat2)`，第 717 行取环形较小值 `math.min(dis, self:getAliveCount() - dis)`，第 718 行叠加特殊玩法全局距离修正。
- `app.manager.game.GameManager.lua:721-737`（函数 `GameManager:getFixSeatGap`）：沿 `getActionIndexBySeatId` 顺序环形遍历座位，跳过 `isDead()`、`isEmpty()`、`isHide()` 的座位累加步数直到目标座位。
- `app.module.game.seat.PlayerSeat.lua:2738-2754`（函数 `PlayerSeat:getSeatDistance`）：
  - 第 2743–2745 行标准公式：`基础距离 - 攻击方攻击距离修正(getAttackDistance) + 防守方防御距离修正(getDefensiveDistance)`；
  - 第 2746–2748 行叠加特殊天气效果（`Weather.GWTHeavyFog` 敌对目标距离 +1）；第 2750–2752 行最小截断为 0。
- `PlayerSeat:isInAttackDistance`（`PlayerSeat.lua:2726-2728`）：直接以 `getSeatDistance <= 0` 判断是否在攻击范围内。
- 结论：距离与攻击范围规则客户端实现完整，**可直接作为 M3 规则引擎的移植规格**。

### 5. 出牌合法性预检（`canUse`）：客户端有丰富规则条件，但仅用于可点选/询问交互，非最终裁决
- `app.skill.normal.jinnang.ShanDian.lua:16-42`（`ShanDian:canUse()`）：
  - 第 21 行排除自身已挂同名闪电的座位（`seat:hasJudgeSkill(SkillId.SHANDIAN)`）；
  - 第 24–28 行详细检查卡牌颜色/技能免疫（黑牌锦囊受 `WEI_MU`（帷幕）等技能或状态 `SeatState.DATA_CAISHI`、`SeatState.DATA_JUZHAN` 状态目标列表限制，第 30–39 行）。
- 技能触发模式在 `ctor` 中以声明式配置给出：如 `JueYan.lua:7` `activeMode = SkillActiveMode.ASK`、`ShanDian.lua:7` `activeMode = SkillActiveMode.ACTIVE`。全量 `app.skill.*` 统计到的 `SkillActiveMode` 标签：ASK（询问）1,554 处、ACTIVE（主动）663 处、LOCK（锁定）529 处、PASSIVE（被动）93 处、ZHUGONG（主公）23 处。

### 6. AI 决策：客户端无完整本地规则 AI 决策树，托管走服务端开关协议
- `app.manager.game.GameManager.lua:5421-5425`（`GameManager:reqTuoguan`）：
  - 第 5425 行 `app.netEngine:send("logicmsg.MsgPlayerFlagChange", ...)` 通过发送标志位变更请求服务端开启托管，本地不计算托管出牌决策。
- AI 相关管理器仅 3 个文件（`app.manager.ai.AiHelperManager.lua`、`AIPersonateManager.lua`、`AiHelperStep.lua`），函数以 `addAiHelperStep`（`AiHelperStep.lua:10`）、`setAiHelpActive`（`GameSeatCcb.lua:4486`）为主，定位是**AI 辅助提示步骤与托管开关管理**，未见身份局出牌 AI 搜索/估值/决策树引擎。
- 对比之下全库 `app.netEngine:send("<协议名>")` 去重后共 **976 个协议消息**（如 `logicmsg.MsgPreShowCharacterSpellReq`（`GameManager.lua:5408`）等），印证客户端-服务端高频消息驱动架构。

---

## 三、给后续复刻路线（M 线 / M3 规则引擎）的落地建议（基于上述证据）

1. **M3 规则引擎自建（权威结算层）**：伤害队列、摸牌堆/弃牌堆洗牌与循环、判定队列执行、回合阶段机、死亡奖惩必须由自建引擎实现。
2. **直接移植/对照 Lua 中已验证的规则子集（省时不踩坑）**：
   - 座位与距离公式：`GameManager.lua:715-737`、`PlayerSeat.lua:2738-2754`（含 `-攻击距离 + 防御距离` 与最小 0 截断）；
   - 技能可用性条件与判定条件：参考各 `app.skill.*` 模块的 `canUse` / `isJudgeSuccess` / `getMinTargetCnt`（如 `ShanDian.lua:13-42`），以及 `SkillActiveMode`（ASK/ACTIVE/LOCK/PASSIVE/ZHUGONG）分类建模触发器类型。
3. **技能效果参数的数值来源**：优先从 `config.zip` 的 478 张配置表（道具、武将、卡牌/技能配置模块）提取静态数值；对 `JueYan` 这类数值由服务端 `msg.data` 动态下发的技能，技能效果倍率需结合网页端 30MB 明文 JS 中的服务端协议说明/技能描述文本或配置表（如武将技能描述字段）交叉核对（列为后续 M3 开工前的核对项，不在 P2 猜测）。
4. **不建议走 LuaJ 直跑**：除非只摘取纯计算函数（如距离公式片段）单独重写成 Java，否则整套技能类依赖 `cc`/UI/网络消息与事件循环，硬塞进 LuaJ 需要模拟上千个宿主接口，投入产出比远低于直接读规格写规则引擎。
