# B1-3a 经典神将 12 将 / 30 初始 SpellId 与 P1 神将框架验收报告

> 验收日期/交叉基准日：2026-12-29；最终构建 `./gradlew build test :game:jar --no-daemon` **BUILD SUCCESSFUL**；全量 **606 测试全绿**（基线 540 新增 66，旧断言零改动）。

## 1. 12 将身份与字段来源、2026 官方对齐表
- 字段来源：`data/datapack/config/app.config.character.json`（`CharacterId/Name/hp/InitHP/country/gender/exType/Spell`，12 将统一 `country=5` 神、`gender=1`、`exType=GCETShen`）与 `app.config.dianjiang.json`（`ExType=GCETShen`）一致；官网 `https://x.sanguosha.com/hero/<cid>.html` 与下表公告交叉核对，2026 调整未同步数 **0**。

| cid / 武将 | hp / InitHP | 初始 SpellId | 2026 官方来源（日期 + 链接）与对齐结论 |
| --- | --- | --- | --- |
| 201 神关羽 | 5/5（InitHP=0） | 3645, 3646 | 2026-07-02 6.4.0 官调 [公告](https://x.sanguosha.com/news/20260629_2301_5217.html) + club tid=2331694：hp 5/5、武神伤后摸 1、武魂双向梦魇，已对齐 |
| 202 神吕蒙 | 3/3 | 303, 304 | 2026-05-29 全民赛 club tid=2323173、[07-21 公告](https://x.sanguosha.com/news/20260721_1485_1210.html)、[11-25 公告](https://x.sanguosha.com/news/20261125_8368_0716) 与 hero/202：一致 |
| 203 神周瑜 | 4/4 | 305, 306 | 同上三次官方核对与 hero/203：一致 |
| 204 神诸葛亮 | 3/3 | 307, 308, 309 | 同上三次官方核对与 hero/204：一致 |
| 205 神曹操 | 3/3 | 310, 311 | 同上三次官方核对与 hero/205：一致 |
| 206 神吕布 | 5/5 | 312, 313, 314, 315 | 同上三次官方核对与 hero/206：一致 |
| 207 神赵云 | 2/2 | 316, 317 | 同上三次官方核对与 hero/207：一致 |
| 208 神司马懿 | 4/4 | 318, 319, 320 | 同上三次官方核对与 hero/208：一致 |
| 209 神刘备 | 6/6（InitHP=0） | 3647, 3648 | 2026-07-02 6.4.0 官调 [公告](https://x.sanguosha.com/news/20260629_2301_5217.html) + club tid=2331694：hp 6/6、龙怒阳摸损失体力值/阴摸体力值、结营横置各摸 1，已对齐 |
| 210 神陆逊 | 4/4 | 174, 175, 176 | 同 202–208 三次官方核对与 hero/210：一致 |
| 211 神张辽 | 5/5 | 177, 178, 3932 | 2026-09-10 6.4.3 官调 [公告](https://x.sanguosha.com/news/20260908_9700_1210.html) 与 hero/211：hp 4→5、新增 3932 猝袭、177 限时废栏、178 场上废栏数结算，已对齐（「斥避」属同日崔烈非本将） |
| 212 神甘宁 | hp=6 / **InitHP=3** | 179, 180 | 同 202–208 三次官方核对与 hero/212：InitHP=3 开局体力 3（主公上限 +1 时 4/7），已对齐 |

## 2. 30 初始 SpellId 原文、字段来源、Lua 行号与实现口径
- 原文均取自 `data/datapack/config/app.config.spell_desc.json`（`SpellId/Name/Desc` 字段原样摘录，换行以 `<br>` 表示）；`SkillId.lua` 指 `app.enum.SkillId.lua`，`spell.lua`/`Skills.lua` 指 `app.skill.spell.lua`/`app.skill.Skills.lua`，模块均在 `app.skill.general.shen.*.lua`。客户端 Lua 多为视图/选牌壳，结算由服务端协议驱动，本实现以 Desc + 2026 公告为准并吸收 Lua 构造参数（限次 `timeLimitRound/timeLimitGame`、锁定/被动模式）。

| SpellId / 技能 | spell_desc Desc 原文 | 来源与 Lua 行号 | 引擎钩子与口径 |
| --- | --- | --- | --- |
| 3645 武神 | 锁定技，你的红桃手牌视为【杀】；你使用红桃【杀】无距离和次数限制，且此红桃【杀】造成伤害后，你摸一张牌。 | `SkillId.lua:290`；`spell.lua:2716`；`WuShen.lua:4-15` | `WuShenSkill` CARD_CONVERT/LIMIT/DAMAGE_AFTER；7/2 后无次数+距离+伤后摸 1 已对齐 |
| 3646 武魂 | 锁定技，当你造成/受到1点伤害后，你令受伤角色/来源获得1枚【梦魇】标记；当你死亡时，你令拥有最多该标记的一名其他角色进行判定，若结果不为【桃】或【桃园结义】，则该角色死亡。 | `SkillId.lua:291`；`spell.lua:2726`；`WuHun.lua:6,19-21` | `WuHunSkill` DAMAGE_AFTER/PLAYER_DEATH；`runDirectDeathJudgeOnce` 单次判定跳过濒死，防重入 |
| 303 涉猎 | 摸牌阶段开始时，你可以放弃摸牌，从牌堆顶亮出五张牌，然后获得其中不同花色的牌各一张，将其余的牌置入弃牌堆 | `SkillId.lua:292`；`spell.lua:2737`；`Skills.lua:458`；`SheLie.lua:3-14` | `SheLieSkill` PHASE_DRAW_START 放弃摸牌亮 5 按花色各留 1 |
| 304 攻心 | 出牌阶段限1次，你可以观看1名其他角色的手牌，然后你可以展示其中1张红桃牌，选择1项：<br>1.弃置此牌；<br>2.将此牌置于牌堆顶。 | `SkillId.lua:293`；`spell.lua:2746`；`Skills.lua:459`；`GongXin.lua:6-11` | `GongXinSkill` ACTIVE_SKILL，`as:*:304` 每回合限 1，弃置/置顶 |
| 305 琴音 | 弃牌阶段结束时，若你于此阶段内弃置过你的至少两张手牌，你可以选择一项：1.令所有角色各回复1点体力；2.令所有角色各失去1点体力 | `SkillId.lua:294`；`spell.lua:2756`；`Skills.lua:456`；`QinYin.lua:4-9,32` | `QinYinSkill` PHASE_END(DISCARD) 弃手牌≥2 询问回/失 1 体力 |
| 306 业炎 | 限定技，出牌阶段，你可以选择一至三名角色，对这些角色造成至多共3点火焰伤害（你选择目标时任意分配每名目标角色受到的伤害点数，若你将对一名角色分配的火焰伤害点数大于等于2，你须先弃置四张花色各不相同的手牌并失去3点体力） | `SkillId.lua:295`；`spell.lua:2766`；`Skills.lua:457`；`YeYan.lua:10-21` | `YeYanSkill` ACTIVE_SKILL 限定技 `timeLimitGame=1`（档位化分配见 §4 披露） |
| 307 七星 | 锁定技，分发起始手牌时，共发你十一张牌，你选择其中四张作为手牌，将其余的牌背面朝上置于你的武将牌旁，称为【星】；摸牌阶段结束时，你可以用至少一张手牌替换等量的【星】 | `SkillId.lua:296`；`spell.lua:2776`；`Skills.lua:443`；`QiXing.lua:4-12` | `QiXingSkill` INITIAL_DEAL 11 选 4 余 7 背面朝上入外挂 307；DRAW 末等量换星 |
| 308 狂风 | 结束阶段，你可以将一张【星】置入弃牌堆并选择一名角色，若如此做，你的下回合开始前，每当其受到的火焰伤害结算开始时，此伤害+1 | `SkillId.lua:297`；`spell.lua:2785`；`Skills.lua:451`；`KuangFeng.lua:6-21` | `KuangFengSkill` PHASE_START(END) 移 1 星，`kf:` 火伤+1 至下回合 TURN_START |
| 309 大雾 | 结束阶段，你可以将至少一张【星】置入弃牌堆并选择等量的角色，若如此做，你的下回合开始前，每当这些角色受到的非雷电伤害结算开始时，防止此伤害 | `SkillId.lua:298`；`spell.lua:2795`；`Skills.lua:450`；`DaWu.lua:6-19` | `DaWuSkill` PHASE_START(END) 移≥1 星，`dw:` 防非雷电伤害至下回合 TURN_START |
| 310 归心 | 你每受到1点伤害后，你可以获得每名其他角色区域里的随机一张牌，然后你翻面 | `SkillId.lua:299`；`spell.lua:2805`；`Skills.lua:444`；`GuiXin.lua:4-34` | `GuiXinSkill` DAMAGE_AFTER 按伤害点数逐点取每人区域随机 1 牌并翻面 |
| 311 飞影 | 锁定技，其他角色与你的距离+1 | `SkillId.lua:300`；`spell.lua:2814`；`Skills.lua:445`；`FeiYing.lua:5-10` | `FeiYingSkill` DISTANCE_CALC 他人到 owner +1 |
| 312 狂暴 | 锁定技，游戏开始时，你获得2枚【暴怒】标记；锁定技，每当你造成或受到1点伤害后，你获得1枚【暴怒】标记 | `SkillId.lua:301`；`spell.lua:2823`；`Skills.lua:446`；`KuangBao.lua:4-7` | `KuangBaoSkill` GAME_START +2 暴怒，DAMAGE_AFTER 按造成/受到伤害加暴怒 |
| 313 无谋 | 锁定技，每当你使用非延时类锦囊牌时，你选择一项：1.弃1枚【暴怒】标记；2.失去1点体力 | `SkillId.lua:302`；`spell.lua:2832`；`Skills.lua:447`；`WuMou.lua:5-10` | `WuMouSkill` CARD_USE_DECLARED 非延时锦囊弃暴怒或失 1 体力 |
| 314 无前 | 出牌阶段，你可以弃2枚【暴怒】标记并选择一名角色，直到回合结束，你拥有【无双】且该角色的防具技能无效 | `SkillId.lua:303`；`spell.lua:2842`；`Skills.lua:448`；`WuQian.lua:6-17` | `WuQianSkill` ACTIVE_SKILL 耗 2 暴怒，无双+`tm:wqf` 防具无效至回合末 |
| 315 神愤 | 出牌阶段限一次，你可以弃6枚【暴怒】标记并选择所有其他角色，对这些角色各造成1点伤害，然后这些角色先各弃置其装备区里的所有牌，再各弃置四张手牌，最后你将你的武将牌翻面 | `SkillId.lua:304`；`spell.lua:2852`；`Skills.lua:449`；`ShenFen.lua:5-13` | `ShenFenSkill` ACTIVE_SKILL 耗 6 暴怒每回合限 1，全体伤/弃装/弃至多 4 手牌+翻面 |
| 316 绝境 | 锁定技，你的手牌上限+2；当你进入或脱离濒死状态时，你摸一张牌。 | `SkillId.lua:305`；`spell.lua:2862`；`Skills.lua:461`；`JueJing.lua:4-6` | `JueJingSkill` CARD_LIMIT +2；DYING/RECOVER 进出濒死各摸 1（`jjDying` 防重） |
| 317 龙魂 | 你可以将至多两张同花色的牌按以下规则使用或打出：红桃当【桃】；方块当【火杀】；梅花当【闪】；黑桃当【无懈可击】。若你以此法使用了两张红色牌，则此牌回复值或伤害值+1。若你以此法使用了两张黑色牌，则你弃置当前回合角色一张牌。 | `SkillId.lua:306`；`spell.lua:2871`；`Skills.lua:462`；`LongHun.lua:5-19` | `LongHunSkill` 4 条 1~2 张同花色转化规则；双红 `viewBonusAmount` 伤害/回复+1、双黑弃回合角色 1 牌 |
| 318 忍戒 | 锁定技，当你受到伤害后或于弃牌阶段弃牌后，你获得X枚“忍”标记(X为伤害值或弃置的手牌数)。 | `SkillId.lua:307`；`spell.lua:2880`；`Skills.lua:452`；`RenJie.lua:4-6` | `RenJieSkill` 受伤按伤害值、弃牌阶段按弃牌数获 `ren` |
| 319 拜印 | 觉醒技，准备阶段开始时，若你拥有4个或更多的忍标记，须减少1点体力上限，并获得技能“极略”。 | `SkillId.lua:308`；`spell.lua:2889`；`Skills.lua:453`；`BaiYin.lua:4-6` | `BaiYinSkill` PHASE_START(PREPARE) `ren>=4` 觉醒减 1 上限并 `grantGeneralSkill(321)`，仅一次 |
| 320 连破 | 一名角色的回合结束后，如你于此回合内杀死过任意角色，你可以获得一个额外回合。 | `SkillId.lua:309`；`spell.lua:2898`；`Skills.lua:454`；`LianPo.lua:4-5` | `LianPoSkill` PLAYER_DEATH 记 `lpK`，TURN_END 本回合有击杀可 `scheduleExtraTurn` |
| 3647 龙怒 | 转换技，锁定技，出牌阶段开始时<br>阳：你失去1点体力并摸等同于你损失体力值张牌，然后本回合你的红色手牌均视为【火杀】且无距离限制；<br>阴：你减1点体力上限并摸等同于你体力值张牌，然后本回合你的锦囊牌均视为【雷杀】且无次数限制。 | `SkillId.lua:177`；`spell.lua:1675`；`LongNu.lua:4-18,39-50` | `LongNuSkill` 转换技复用 `ConversionStateMachine`；阳失 1 摸已损体力/红手牌火杀无距，阴减上限摸体力/锦囊雷杀无次（7/2 对齐） |
| 3648 结营 | 锁定技，你始终处于横置状态；已横置的角色手牌上限+2；结束阶段，你横置一名其他角色，然后令任意已横置的角色各摸一张牌。 | `SkillId.lua:178`；`spell.lua:1685`；`JieYing.lua:4-15,58-73` | `JieYingSkill` 始终横置+横置光环上限+2（源死失效）+结束横置并令已横置者各摸 1（7/2 对齐） |
| 174 军略 | 锁定技，当你受到或造成1点伤害后，你获得一个“军略”标记。 | `SkillId.lua:179`；`spell.lua:1696`；`Skills.lua:465`；`JunLve.lua:4-6` | `JunLveSkill` 造成/受到伤害按点加 `junLve` |
| 175 摧克 | 出牌阶段开始时，若“军略”数量为奇数，你可以对一名角色造成1点伤害；若“军略”数量为偶数，你可以横置一名角色并弃置其区域里的一张牌。若“军略”数量超过7个，你可以移去全部“军略”标记并对所有其他角色造成1点伤害。 | `SkillId.lua:180`；`spell.lua:1705`；`Skills.lua:466`；`CuiKe.lua:5-18` | `CuiKeSkill` PLAY 开始奇 1 伤/偶横置+弃区域 1 牌/>7 清全部全体 1 伤 |
| 176 绽火 | 限定技，出牌阶段，你可以移去全部“军略”标记，令至多等量的已横置角色弃置所有装备区里的牌，然后受到1点火焰伤害。 | `SkillId.lua:181`；`spell.lua:1715`；`Skills.lua:467`；`ZhanHuo.lua:6-13` | `ZhanHuoSkill` 限定技清全部军略，至多等量已横置他人弃装备再受 1 火伤 |
| 177 夺锐 | 锁定技，你对其他角色造成伤害时，你废除其一个装备栏直到你的下个出牌阶段开始。 | `SkillId.lua:182`；`spell.lua:1725`；`Skills.lua:468`；`DuoRuiNew.lua:3-12` | `DuoRuiSkill` DAMAGE_BEFORE `abolishEquipSlotTimed` 废槽至神张辽下出牌阶段开始（9/10 对齐） |
| 178 止啼 | 锁定技，摸牌阶段你多摸 X张牌（X 为场上所有被废除的装备栏数，至多为5）；其他角色弃牌阶段结束时，若其有被废除的装备栏，你弃置其区域内等量张牌。 | `SkillId.lua:183`；`spell.lua:1736`；`Skills.lua:469`；`ZhiTiNew.lua:3-12` | `ZhiTiSkill` DRAW_BUFFER 多摸 `min(5,全场废槽)`；弃牌末对有废槽者弃等量区域牌（9/10 对齐） |
| 3932 猝袭 | 其他角色回合开始时，你可以弃置一张牌，然后令其选择一项：1.跳过摸牌阶段并令你摸两张牌；2.其受到你造成的1点伤害。 | `spell.lua:1745`（Class=`general.shen.CuXi`）；`CuXi.lua:3-16` | `CuXiSkill` TURN_START 他人回合弃 1 手牌，目标选跳摸 owner 摸 2 或受 1 伤（9/10 对齐） |
| 179 魄袭 | 出牌阶段限一次，你可以观看一名其他角色的手牌，然后你可以弃置你与其手里共计四张不同花色的牌。若如此做，根据此次弃置你的牌数量执行以下效果：没有，体力上限减1；一张，结束出牌阶段且本回合手牌上限-1；三张，回复1点体力；四张，摸四张牌。 | `SkillId.lua:184`；`spell.lua:1780`；`Skills.lua:470`；`PoXi.lua:6-18` | `PoXiSkill` ACTIVE_SKILL 每回合 1 次弃 4 花色；按自弃 0/1/3/4 执行减上限/结束出牌并上限-1/回 1/摸 4 |
| 180 劫营 | 回合开始时，若全场没有“营”，你获得一个“营”标记。结束阶段，你可以将“营”置于一名其他角色的武将牌旁；有“营”的角色摸牌阶段多摸一张牌、出牌阶段可多使用一张【杀】、手牌上限+1。有“营”的其他角色回合结束后，移去“营”，然后你获得其所有手牌。 | `SkillId.lua:185`；`spell.lua:1790`；`Skills.lua:471`；`JieYingNew.lua:3-12` | `JieYingNewSkill` 营标记流转，摸+1/杀次+1/上限+1，他人回合末移营收全部手牌 |
- 派生极略（Desc `SpellId=321`：「你可以弃置1枚“忍”标记，发动下列一项技能：“鬼才”、“放逐”、“集智”、“制衡”或“完杀”」）：`SkillId.lua:310`、`spell.lua:2907`、`Skills.lua:455`、`JiLue.lua:4-7`；`JiLue.lua:101-128` `getSkillIdByParam/getParamBySkillId` 精确映射 **1↔719 界鬼才、2↔106 放逐、3↔687 界集智、4↔53 标准制衡、5↔117 完杀**（`app.enum.SkillId.lua:514/107/526/54/118`），双向映射已入单测；`ZHI_HENG_ACTION=689` 仅作极略制衡内部主动技绑定 ID，避免覆盖标准 53 工厂（53 制衡用 `ShenSkillSupport` 复用标准制衡结算；719 `JieGuiCaiSkill`、687 `JieJiZhiSkill` 按各自 `spell_desc.json` Desc 实现，319 觉醒授予 321 时 `onAttach` 同步挂载 719/687/689、`onDetach` 回收）。

## 3. P1 框架能力与架构约束落实
- **七星与背牌外挂**：`INITIAL_DEAL` 新时机 + `Player.faceDownOutsideGroups`（入 `toTraceString` `:outFd`），发 11 选 4 余 7 背面朝上入组 307，换星与守恒受测。
- **有时限废除**：`SkillEngine.abolishEquipSlotTimed` 记录 `(victim, slot, anchorSeat, createdSerial)` 并写 `abt:` 全局标记；`onPhaseStarted(Phase.PLAY)` 仅在到达 `anchorSeat` 且跨回合（`createdSerial < turnSerial`）时恢复，覆盖跳摸/翻面直达阶段路径，驱动 177 夺锐「直到你的下个出牌阶段开始」。
- **始终横置与结营光环**：`alwC:` 标记免疫铁索解横置/属性杀解横置；`chAura:` 令所有已横置角色手牌上限 +2（多源不叠加、源死亡失效），进 `queryHandLimit` 与 `stateTrace`。
- **视为牌与多材料转化视图**：`ConversionRule` 扩展 `maxMaterialCount/redPairBonus/blackPairDiscardCurrent` 与 `"trick"` 材料类型；`Card.viewBonusAmount`（进 trace `:bv=`）支撑龙魂双红桃回血/双红杀伤害 +1 与双黑弃当前回合角色 1 牌；`DyingFrame` 用注册期登记的 `hasMultiMaterialConversionRule` 零广播预检，避免多触发 `CARD_CONVERT`（修复了旧将 469 蛊惑多广播导致 42 池哈希漂移，最终 42/58/74 全 5/5 原值）。转化桃回血为 `1+viewBonusAmount`；批量转化闪/双黑无懈按 1 次响应计。
- **死亡单次判定与防重入**：`GameEngine.runDirectDeathJudgeOnce` 以 `djDone:<key>` 全局标记 + 运行中集合防重入，复用 `runSkillJudge`（支持 `JUDGE_REPLACE` 鬼才/界鬼才改判且全程只翻 1 次判定牌），命中非桃/桃园结义后 `killPlayer` 跳过濒死直接死亡；神关羽死亡时自身不再触发梦魇判定。
- **极略映射与无监听零广播**：`INITIAL_DEAL`/`GAME_START` 用 `hasGeneralSkillListenerFor` 纯扫描门控（无监听零 emit、不提前 `onAttach`）；`Hero.initialHp`（6 参旧构造默认 0 不改行为）驱动 212 起始体力；无前 `tm:wqf` 令目标防具失效（纯标记进 trace）。全部技能挂 `SkillEngine` 钩子，`GameEngine` 内 `heroId/getGeneralId` 出现次数实测 **0**；锁定技自动、限定技 `SkillState` 每局一次、觉醒技条件满足自动觉醒；所有主动技按 `purpose` 隔离共存主动技并写 `handled=true`。

## 4. 单测清单、AI 修复披露与适配说明
- **66 个新增测试全绿（总数 606，42 测试文件，failures/errors/skipped=0）**，旧测试文件改动数 **0**：
  - `FrameworkP1B13aTest`（**14**）：11 选 4 与背牌守恒、无监听零广播、InitHP/GAME_START、有时限废除仅锚点下个出牌阶段恢复、始终横置不解链、结营光环+2 与源死/多源、双红/双黑多材料与桃回血 2 进 trace、批量转化闪计 1 次、双黑无懈、死亡判定改判/单次防重入/直死不濒死、极略 5 项双向映射与内部技能可解析、跨两跑 trace 全等。
  - `ShenGeneralsOneFourTest`（**16**，201–204）：武神转化/无距无次/伤后摸 1，武魂双向梦魇/无来源伤害不误标/死亡判定直死，涉猎异色花各 1，攻心弃置与置顶及每回合限 1，琴音回/失，业炎普通 3 目标与四花色扣 3 血爆发+限定二次拒绝，七星开局换星守恒、狂风加火伤并跨回合清除、大雾只防非雷电。
  - `ShenGeneralsFiveEightTest`（**11**，205–208）：归心按伤害点拿牌翻面、飞影单向 +1、狂暴开局 2 且仅自身伤害加、无谋仅非延时锦囊扣暴怒或血、无前扣 2 暴怒无双+防具失效、神愤 6 暴怒全场结算、绝境上限+2 与进出濒死摸牌、龙魂双方块火杀 2 伤与混花色拒绝、忍戒双来源攒忍、拜印 4 忍觉醒授极略仅一次、连破仅同回合有击杀才额外回合。
  - `ShenGeneralsNineTwelveTest`（**13**，209–212）：212 InitHP=3 与主公加成、龙怒阳/阴双态与转化火雷杀、结营横置摸牌与光环、军略仅造成/受伤加、摧克奇偶与 >7 清标全体、绽火限定需横置目标且二次被拒、夺锐废栏到神张辽下出牌阶段恢复+止啼摸 X 与弃牌惩罚、猝袭两分支、魄袭自弃 4/0/1 分支与手牌上限、劫营（180）营流转与回合末收手牌。
  - `ShenInteractionsB13aTest`（**12**）：30 初始+派生 ID 工厂全注册与 12 将表精确、吕布 314/315 及极略 321/689 共存 `purpose` 隔离、极略完杀禁他人桃且回合末失效、极略放逐翻面摸牌并清临时状态、界鬼才改判不重翻、界集智锦囊摸 1 与基本牌弃之临时上限+1、觉醒前后技能差异与限定二次拒绝、**86 池无重复 ID 与 `MatchSetup` 选将解析**、`putShenActiveAttrs` 对非神将零副作用、跨回合状态清理与批量 `stateTrace` 双跑一致、42 旧池哈希锁抽查。
- **P4 暴露并已修复的真实问题（含单测/批量验证）**：①神关羽梦魇把自身算作来源叠标记与无来源伤害误判——按「造成→受伤角色 / 受到→来源」精确归属并补无来源单测；②`GameEngine.askController` 原逻辑对 `selectedCardUids` 为空的请求把 action 强制改写为 `"pass"`，导致无选牌主动技（业炎/摧克/攻心等）经控制器调用被吞——新增仅对 `"sn_"` 前缀保留原 action 的窄分支（旧池无 `sn_` 动作零影响），极略制衡同步校准为 Lua `SkillId.ZHIHENG=53` 标准制衡；③AI 琴音在满血/高血仍回血资敌致 1 局（seed 100223）对蛊惑于吉 121 轮超限——调整为仅自身体力 ≤1 选回血、否则失去体力压制敌方，修复后 2500 局 0 超限。上述改动经全量 606 测试与 74/58/42 旧哈希复验通过。
- **适配点如实说明**：①客户端 Lua 为视图/参数壳，服务端规则未在包内，结算按 Desc 与公告实现；②业炎「至多共 3 点任意分配」在交互/AI 落地为两档：`safe` 对所选 1–3 人各 1 点（满足每点<2 无代价），`burst` 弃 4 花色手牌+失 3 体力（要求体力>3 防自杀）对主目标集中 3 点；③龙怒阳「损失体力值」按失去 1 点后的已损失体力 `maxHp-hp` 计算，阴减 1 上限后按当前体力摸牌；④极略「制衡」在 321 出牌菜单以 1 忍兑换本回合 1 次制衡（放逐复用引擎放逐语义、鬼才走既有 `JUDGE_REPLACE` 询问顺序不改旧口径）；⑤12 将仅做身份局经典口径，不含 PVE/国战/一将成名/体验将。

## 5. P4 全量验收结果与哈希基线
- **全量测试与纯净守护**：`./gradlew clean build test :game:jar --no-daemon` BUILD SUCCESSFUL，XML 汇总 **tests=606 failures=0 errors=0 skipped=0**；`check_core_pure.sh` PASS（core **342** 个 class，B1-2b 为 296，无 libGDX 引用）；core 内 `/workspace` 字面量 0；P3C `check_java_style.py --strict` 对全部 32 个变更/新增 Java 文件 **强制/严重=0**（仅既有长方法 JAVA-017 推荐项）。
- **86 将池自对局双跑**：`ShenHeroes.mixedPool86()`（标准 26+风火 16+林山 16+阴雷 16+经典神将 12，精确 86 将无重复）+ `StandardDeck.buildWithJunZheng()`（160 张），5 种子 `20261228/8888/12345/99999/20270101` 各 500=2500 局双跑：**total=2500 finished=2500 exception=0 mr=0 ms=0 aiIllegal=0**，批量 500 局 `traceHashes/stateTraces` 两跑全等 **5/5**，单局 `runGame` `traceHash/stateTrace` 两跑全等 **5/5**（胜率约主忠 51.8%–54.6%/反贼 35.2%–40.8%/内奸 6.0%–10.4%）。
- **86 将池新基线 `traceHash`**（单局 `runGame(GameConfig.standard5(seed), AiPlayerController.SHARED, buildWithJunZheng(), mixedPool86())` 口径，后续 B1-3b 比对以此为准）：
  - `20261228` → `be6420794de2cc54a2f4fac7d97d8c2d2958822cabe48e5ad8a272845305f500`
  - `8888` → `7274e10700dca07262a55f7b90a2e0c3c5c12868315c0aa3e6a0aecf545b5b06`
  - `12345` → `90e9a49af80ba1506f69444fc3eb54434401d08c6ac3d631e1e9e74ab927e394`
  - `99999` → `79bee849d7c94ee10871d8cd235df72eab26a8316f1d4082e22552460761d65b`
  - `20270101` → `6883b3d5fd5bd18396fe68f5c00e730dcb46461a433220d4472bc8b518ffe894`
- **旧池哈希保护**：同轮最终代码实测 **74 池（对照 PROGRESS §9）5/5、58 池（§8）5/5、42 池（START_HERE §2.1）5/5** 原 `traceHash` 全部原值不变。
- **UI 实机验收（xvfb-run + LIBGL_ALWAYS_SOFTWARE=1）**：大厅 B3 两轮各 3 张对比 `docs/shots/hall` **6/6 MAD=0.000000**，`ok=true, firstFrameMs=728.4, avgFps=60.00, p99Ms=16.7`；`.sk`（`--sk-step 0`）`ok=true, firstFrameMs=413.1（<1000ms）, loadMs=155.4, avgFps=59.52（≥55）, playFps=60.00, nonFinite=0`；M3-3 入口基线（`--seed 20261240 --generals 16 --viewer-seat 2`）第 26 轮反贼胜（主公阵亡）与阴雷组合（`--generals 90,98`）第 4 轮反贼胜均 `ok=true, gameOver=true, illegalAiAttempts=0, fogInvariantHeld=true, startBtnClickPlayDelta=1, sawPlay3Anim=true`（截图存 `/tmp` 未覆盖旧图）；86 选将网格实机截图 `docs/shots/b13a_setup86_draft.png`：12 列×8 行共 86 格（第 7 行 10 将收尾神刘备/神陆逊，第 8 行神张辽/神甘宁），提示文案为 86 将，底部按钮区无遮挡。
- **SHA 与锚点保护**：四锚点 `sk_b1.json/sk_heads.tsv/skills.tsv/version.json` SHA-256 全未变；`m32a/game_before.sha` 28 个受保护 game 文件 **28/28 不变**、`all_tests_before.sha` 旧测试 **38/38 不变**、B1-2b 5 个测试锁 **5/5 不变**、`MilitaryCardsM340Test` 保持 `409bcc57…`；artifact 全部 `.sha` 去重 **10,790 项核验 missing=0**，唯一差异为授权例外 `MatchSetupView.java` 新 SHA **`0bcef321e06829012907c0b26eea0b1bfcc0b6ffac1439a0b386aad028f24895`**（已登 `PROGRESS.md` §6）。本批 6 个新增测试/脚手架文件锁存 artifact `m340b/b13a_tests.sha`。
- **快照**：开工快照 `handover_b1_3a_start_20261229.zip`；完成快照 `handover_b1_3a_done_20261229.zip`（`.sha256` 同目录）。**B1-3a 完成后停下等确认，未开始 B1-3b**（213–224、226 共 13 将 / 35 初始 SpellId 未做，224 官方势力「吴」留 B1-3b 处理）。
