# M3-4-2（B1-2a 林包+山包）验收报告（2026-12-29）
**结论**：林 8 将（cid 43–50，19 SpellId）+ 山 8 将（cid 51–58，17 SpellId）= **16 将 / 36 去重 Spell**，全部按 datapack `character.json` 字段核对，加衍生急袭 **139** 共净新增 **37 个技能 ID**（复用已实现的观星35、英姿55、激将32）；注册 `GeneralSkillFactory` 共 37 项新增映射。测试 **450 全绿**（376 基线 + 新增 **74**），58 将池+160 牌堆 2500 局双跑全等，B1-1 旧 42 池哈希基线 5/5 原值不变。
## 1. 范围、字段来源与左慈候选池精确口径
- 武将来源：`data/datapack/config/app.config.character.json`（紧凑 JSON，以下用 **0 基数组下标 `#idx`** 精确定位）：提供 `CharacterId/Name/hp/country/gender/Spell/exType`；技能名与 `Desc` 原文来自同目录 `app.config.spell_desc.json` 的对应 `SpellId`（同样给 `#sidx` 数组下标）。下表“原文”逐字照抄 `spell_desc.Desc`（无一处删改）。
- Lua 口径：镜像内 `app.skill.general.lin/shan.*` 为**客户端 Lua**（结算多走 `reqRoleSpellOpt` 服务端请求，服务端结算 Lua 不在包内），按裁决①只采构造参数与选择器约束；表内 Lua 列给出真实文件短名与 `skillId =` 所在行号。
- 左慈化身候选：58 将池（标准26+风火16+林山16）**排除左慈自身（cid 57）**，按 `character.json` 精确核对候选为 **57 名武将**（`LinShanHeroes.avatarCandidatePool()` 实测 size=57 且无重复）；开局随机抽 2 张持有、剩余 55 张作候选补充池，新生按受 1 伤 1 点补充，不重复、不含左慈自身。
## 2. 37 个新增技能 ID 覆盖表（Desc 原文 + 字段/行号来源 + SkillEngine 钩子）
| SpellId·名称 | 武将(cid)·hp/势力/性别/exType | spell_desc.Desc 原文 | 来源与 Lua 位置 | 实现钩子 |
|---|---|---|---|---|
| 380 断粮 | 徐晃(43)·4/魏/1/GCETLin | 你可以将一张黑色基本牌或装备牌当做【兵粮寸断】使用；若一名角色的手牌数大于或等于你的手牌数，你对其使用【兵粮寸断】没有距离限制。 | char#42/sp#318；lin.DuanLiang2017.lua:6 | CARD_CONVERT 黑基本/装备→兵粮84（距离仍≤1） |
| 381 截辎 | 徐晃(43)·4/魏/1/GCETLin | 锁定技，一名其他角色跳过摸牌阶段后，你摸一张牌。 | char#42/sp#319；lin.JieZi.lua:5 | PHASE_SKIPPED(DRAW, QIAO_BIAN/SHEN_SU) 摸1 |
| 105 行殇 | 曹丕(44)·3/魏/1/GCETLin | 每当其他角色死亡时，你可以获得其所有牌 | char#43/sp#104；lin.XingShang.lua:5 | PLAYER_DEATH 拿死者手牌+装备（清区/奖惩前） |
| 106 放逐 | 曹丕(44)·3/魏/1/GCETLin | 每当你受到伤害后，你可以令一名其他角色摸X张牌（X为你已损失的体力值），然后其翻面 | char#43/sp#105；lin.FangZhu.lua:5 | DAMAGE_AFTER 摸已损体力并 flipPlayer |
| 107 颂威 | 曹丕(44)·3/魏/1/GCETLin | 主公技，每当其他魏势力角色的黑色判定牌生效后，其可以令你摸一张牌 | char#43/sp#106；lin.SongWei.lua:6 | JUDGE_AFTER + LORD_ONLY 魏势力黑判令主公摸1 |
| 108 英魂 | 孙坚(45)·4/吴/1/GCETLin | 准备阶段开始时，若你已受伤，你可以选择一项：1.令一名其他角色摸X张牌，然后弃置一张牌；2.令一名其他角色摸一张牌，然后弃置X张牌。（X为你已损失的体力值） | char#44/sp#107；lin.YingHun.lua:6 | PHASE_START(PREPARE) 二选一补摸/弃牌 |
| 109 酒池 | 董卓(46)·8/群/1/GCETLin | 你可以将一张黑桃手牌当【酒】使用 | char#45/sp#108；lin.JiuChi.lua:5 | CARD_CONVERT ♠手牌→酒82（回合内限1） |
| 110 肉林 | 董卓(46)·8/群/1/GCETLin | 锁定技，每当你使用【杀】指定一名女性目标角色后，其需依次使用两张【闪】才能抵消；锁定技，每当你成为女性角色使用【杀】的目标后，你需依次使用两张【闪】才能抵消 | char#45/sp#109；lin.RouLin.lua:5 | RESPONSE_LIMIT 双向 responseCount+1 |
| 111 崩坏 | 董卓(46)·8/群/1/GCETLin | 锁定技，结束阶段，若有当前的体力值比你小的角色，你选择一项：1.失去1点体力；2.减1点体力上限。 | char#45/sp#110；lin.BengHuai.lua:5 | PHASE_START(END) 非最小体力锁失去1或减上限 |
| 112 暴虐 | 董卓(46)·8/群/1/GCETLin | 主公技，每当其他群势力角色造成伤害后，其可以进行判定，若结果为黑桃，你回复1点体力 | char#45/sp#111；lin.BaoNue.lua:5 | DAMAGE_AFTER + LORD_ONLY 群来源伤害判♠回血 |
| 113 巨象 | 祝融(47)·4/蜀/2/GCETLin | 锁定技，【南蛮入侵】对你无效；每当其他角色使用的【南蛮入侵】因结算完毕而置入弃牌堆后，你获得之。 | char#46/sp#112；lin.JuXiang.lua:5 | CARD_TARGETING 南蛮无效 + CARD_SETTLED 收南蛮 |
| 114 烈刃 | 祝融(47)·4/蜀/2/GCETLin | 每当你使用【杀】对目标角色造成伤害后，你可以与其拼点，当你赢后，你获得其一张牌 | char#46/sp#113；lin.LieRen.lua:5 | DAMAGE_AFTER 杀伤害后 runPindian 赢拿1牌 |
| 115 祸首 | 孟获(48)·4/蜀/1/GCETLin | 锁定技，【南蛮入侵】对你无效；每当其他角色使用【南蛮入侵】指定目标后，你成为此【南蛮入侵】造成伤害的来源。 | char#47/sp#114；lin.HuoShou.lua:5 | CARD_TARGETING/AOE_SOURCE_ADJUST/WUXIE_SCOPE 免疫换源 |
| 116 再起 | 孟获(48)·4/蜀/1/GCETLin | 摸牌阶段开始时，若你已受伤，你可以放弃摸牌，从牌堆顶亮出X张牌（X为你已损失的体力值），你回复等同于其中红桃牌数量的体力，然后将这些红桃牌置入弃牌堆，最后获得其余的牌 | char#47/sp#115；lin.ZaiQi.lua:5 | PHASE_DRAW_START 放弃摸牌亮X回♥弃♥收余 |
| 117 完杀 | 贾诩(49)·3/群/1/GCETLin | 锁定技，不处于濒死状态的其他角色于你的回合内不能使用【桃】 | char#48/sp#116；lin.WanSha.lua:5 | PeachGuardSkill 回合内非濒死他人禁桃 |
| 118 乱武 | 贾诩(49)·3/群/1/GCETLin | 限定技，出牌阶段，你可以选择所有其他角色，这些角色各需对距离最近的另一名角色使用一张【杀】，否则失去1点体力 | char#48/sp#117；lin.LuanWu.lua:5 | ACTIVE_SKILL LIMITED 环序最近目标杀/失1 |
| 119 帷幕 | 贾诩(49)·3/群/1/GCETLin | 锁定技，你不能被选择为黑色锦囊牌的目标 | char#48/sp#118；lin.WeiMu.lua:6 | TARGET_PROHIBIT + CARD_TARGETING 黑锦囊保护 |
| 120 好施 | 鲁肃(50)·3/吴/1/GCETLin | 摸牌阶段，你可以多摸两张牌，然后若你的手牌数大于5，你将一半的手牌交给一名手牌最少的其他角色（向下取整） | char#49/sp#119；lin.HaoShi.lua:6 | PHASE_DRAW_START+DRAW_BUFFER+CARD_GAINED 好施 |
| 121 缔盟 | 鲁肃(50)·3/吴/1/GCETLin | 出牌阶段限一次，你可以选择两名其他角色并弃置X张牌（X为这两名角色手牌数的差），令这两名角色交换手牌 | char#49/sp#120；lin.DiMeng.lua:6 | ACTIVE_SKILL 弃差值代价换两手牌快照 |
| 122 巧变 | 张郃(51)·4/魏/1/GCETShan | 你可以弃置一张手牌，跳过除准备阶段和结束阶段外的一个阶段，然后若你以此法：跳过摸牌阶段，你可以选择一至两名有手牌的其他角色，然后获得这些角色的各一张手牌；跳过出牌阶段，你可以将一名角色判定区/装备区里的一张牌置入另一名角色的判定区/装备区。 | char#50/sp#121；shan.QiaoBian.lua:8 | PHASE_START 弃1手牌 skipPhase(cause=QIAO_BIAN) |
| 123 屯田 | 邓艾(52)·4/魏/1/GCETShan | 每当你于回合外失去牌时，你可以进行判定，当非红桃的判定牌生效后，你将此牌置于你的武将牌上，称为【田】；锁定技，你与其他角色的距离-X（X为【田】的数量）。 | char#51/sp#122；shan.TunTian.lua:5 | CARD_LOST 回合外本人失去判非♥入田 + DISTANCE_CALC |
| 124 凿险 | 邓艾(52)·4/魏/1/GCETShan | 觉醒技，准备阶段开始时，若【田】的张数大于等于3，你减1点体力上限，然后获得“急袭”（你可以将一张【田】当【顺手牵羊】使用 | char#51/sp#123；shan.ZaoXian.lua:5 | PHASE_START 觉醒：减1上限+grantGeneralSkill(139) |
| 125 挑衅 | 姜维(53)·4/蜀/1/GCETShan | 出牌阶段限一次，你可以选择一名攻击范围内含有你的其他角色，该角色需对你使用一张【杀】，否则你弃置其一张牌 | char#52/sp#124；shan.TiaoXin.lua:6 | ACTIVE_SKILL 要求代打杀否则弃其1牌 |
| 126 志继 | 姜维(53)·4/蜀/1/GCETShan | 觉醒技，准备阶段开始时，若你没有手牌，你选择一项：1.回复1点体力；2.摸两张牌。然后你减1点体力上限，获得“观星”。 | char#52/sp#125；shan.ZhiJi.lua:5 | PHASE_START 觉醒：回血/摸2后减上限+观星35 |
| 127 享乐 | 刘禅(54)·3/蜀/1/GCETShan | 锁定技，当你成为一名角色使用【杀】的目标后，除非该角色弃置一张基本牌，否则此【杀】对你无效。 | char#53/sp#126；shan.XiangLe.lua:6 | CARD_TARGETING(sha, micro=5) 弃基本牌否则无效 |
| 128 放权 | 刘禅(54)·3/蜀/1/GCETShan | 你可以跳过出牌阶段，若如此做，此回合结束时，你可以弃置一张手牌并选择一名其他角色，令其获得一个额外的回合 | char#53/sp#127；shan.FangQuan.lua:5 | PHASE_START(PLAY) 跳过 + TURN_END scheduleExtraTurn |
| 129 若愚 | 刘禅(54)·3/蜀/1/GCETShan | 主公技，觉醒技，准备阶段开始时，若你是当前的体力值最小的角色（或之一），你加1点体力上限，回复1点体力，然后获得“激将” | char#53/sp#128；shan.RuoYu.lua:5 | PHASE_START 主公觉醒：+上限回血+激将32 |
| 130 激昂 | 孙策(55)·4/吴/1/GCETShan | 每当你使用【决斗】或红色【杀】指定目标后，或成为一张【决斗】或红色【杀】的目标后，你可以摸一张牌 | char#54/sp#129；shan.JiAng.lua:5 | CARD_TARGET_SELECTED 决斗/红杀摸1 |
| 131 魂姿 | 孙策(55)·4/吴/1/GCETShan | 觉醒技，准备阶段开始时，若你的体力值为1，你减1点体力上限，然后获得“英姿”和“英魂” | char#54/sp#130；shan.HunZi.lua:5 | PHASE_START 觉醒：减1上限+英姿55/英魂108 |
| 132 制霸 | 孙策(55)·4/吴/1/GCETShan | 主公技，其他吴势力角色的出牌阶段限一次，其可以与你拼点（若你发动过“魂姿”，你可以拒绝此拼点），当其没赢后，你可以获得两张拼点的牌 | char#54/sp#131；shan.ZhiBa.lua:5 | ACTIVE_SKILL/LORD_SKILL 吴势力拼点+魂姿拒绝 |
| 133 直谏 | 张昭张纮(56)·3/吴/1/GCETShan | 出牌阶段，你可以将手牌中的一张装备牌置于一名其他角色的装备区里，摸一张牌 | char#55/sp#132；shan.ZhiJian.lua:6 | ACTIVE_SKILL 手牌装备入空槽+摸1 |
| 134 固政 | 张昭张纮(56)·3/吴/1/GCETShan | 其他角色的弃牌阶段结束时，你可以令该角色获得弃牌堆里的其于此阶段内弃置的一张手牌，若如此做，你可以获得弃牌堆里的其余于此阶段内弃置的牌。 | char#55/sp#133；shan.GuZheng.lua:6 | PHASE_END(DISCARD) 还1张余牌可全/部分取 |
| 135 化身 | 左慈(57)·3/群/1/GCETShan | 游戏开始时，你随机获得两张武将牌作为"化身"牌，然后亮出其中一张，获得该"化身"牌的一个技能。回合开始时或结束后，你可以更改亮出的"化身"牌。你的性别与势力视为与亮出的化身牌相同。 | char#56/sp#134；shan.HuaShen.lua:6 | AttachAwareSkill 初始化身 + TURN_START/END 换装 |
| 136 新生 | 左慈(57)·3/群/1/GCETShan | 每当你受到1点伤害后，你可以随机将一张游戏外的武将牌置入【化身牌堆】 | char#56/sp#135；shan.XinSheng.lua:5 | DAMAGE_AFTER 按受伤点数补化身牌入池 |
| 137 悲歌 | 蔡文姬(58)·3/群/2/GCETShan | 每当一名角色受到【杀】造成的伤害后，若其存活，你可以弃置一张牌，令其判定，若结果为：红桃，其回复1点体力；方块，其摸两张牌；梅花，来源弃置两张牌；黑桃，来源翻面。 | char#57/sp#136；shan.BeiGe.lua:6 | DAMAGE_AFTER 杀伤害脱离濒死判四花色结算 |
| 138 断肠 | 蔡文姬(58)·3/群/2/GCETShan | 锁定技，当你死亡时，你令杀死你的角色失去其所有技能 | char#57/sp#137；shan.DuanChang.lua:6 | PLAYER_DEATH 移除 killer 全部武将技能 |
| 139 急袭 | 邓艾(衍生)(52)·4/魏/1/GCETShan衍生 | 出牌阶段，你可以把任意一张【田】当【顺手牵羊】使用 | spell_desc#138（衍生）；shan.JiXi.lua:6 | CARD_CONVERT 田组1牌→顺手牵羊4（材料入弃牌堆） |
## 3. P1 框架能力与 P2 注册/卡池/UI 联动
- **技能授予/失去与时效**：`SkillEngine.grantGeneralSkillTimed` 支持本回合结束 `EOT` 与指定角色下个回合开始 `NTS`（以引擎单调 `turnSerial` 判定，禁用时钟），到期清扫同时注销绑定；`removeGeneralSkill` 增加 `DetachAwareSkill` 回调并重建武将虚拟防具列表，红颜花色规则与缠怨 veto 规则均随卸载清除，重授不残留；`emit` 跳过同帧已注销绑定。
- **体力上限与已损体力**：`GameEngine.modifyMaxHp` 统一上限下限 1、当前体力截断为 `min(hp,newMax)`、发 `HP_CHANGE`（携带 `maxHp/delta` 属性）；志继按 FAQ 先回血/摸牌再减上限（血量被截断已单测），若愚先加上限再回 1。
- **通用结算钩子**：新增 `TriggerTiming.PLAYER_DEATH`（清区与身份奖惩前发，携带 `killerSeatId` 与 `gameWouldEnd`，行殇/断肠顺序复用总线当前回合座位环 offset 排序）、`CARD_SETTLED`（入弃牌堆收尾后，巨象自然避开奸雄已取牌）、`PHASE_SKIPPED`（`TurnFlags` 带 cause 但默认跳过行为不变，神速/巧变/放权标 cause）；`AOE_SOURCE_ADJUST` 与 `WUXIE_SCOPE_PROHIBIT` 用独立时机避免干扰藤甲等既有 `CARD_TARGETING` 监听（B1-1 哈希实测零漂移）。
- **区域/判定牌/代打杀**：`outsideBySkill` 按技能分组（同步进 `outsideCards` 供总牌数守恒）支撑田(123)与创(466)隔离；屯田在判定牌入弃牌堆后经 `moveDiscardCardToOutside` 收作田（只翻 1 次 `JUDGE_FLIP`、不洗牌）；`ConversionRule.withOutsideSkillId` 使急袭能从田组转化顺手并在结算后把田置入弃牌堆；`useShaInSkill` 支持手牌/转化杀供挑衅、乱武同步结算（`runSkillSubFrames` 防重入）；`modifyMaxHp`、`equipHandCardToEmptySlot`、`moveEquipmentCard` 复用。
- **桃许可/完杀/无懈**：新增 `PeachGuardSkill` 接口接入 `DyingFrame`（桃与急救转化桃候选统一过滤，酒自救不受完杀限制）与非栈 `respondTaoInDying`；酒池在濒死自救走 `consumeConvertedJiuInDying`（按酒回 1，不当桃）；`WuxieWindowFrame` 对祸首南蛮的孟获范围跳过无懈开窗（`WUXIE_SCOPE_PROHIBIT`）。
- **时效/性别势力/额外回合进 stateTrace**：`Player` 增加性别势力覆盖（所有 `getGender/getCountry` 读取生效）与外挂牌分组；`toTraceString` 仅在非默认/非空时追加 `:og/:gc/:texp/:hs` 段，左慈持有/已抽/当前化身与剩余池、技能失效标记（`lostAllSkills`）和放权标记（`marks`）全部入 trace；放权额外回合队列写 `globalMarks`（`et*`），额外回合结束后回放权锚点下家（刘禅下家），目标翻面时按整回合跳过后仍正确回锚点下家。
- **武将表与 UI**：`LinShanHeroes` 精确照抄 16 行；`LinShanHeroes.mixedPool58()`=58 将池，`FengHuoHeroes.mixedPool()` 保持 42 将不变；`MatchSetup.resolveHeroes` 查找池加入林山 16 将（显式可选 cid 43–58，未选满仍按原标准池补满）；`MatchSetupView` 选将网格按拍板授权改为 10×6 共 58 格（新 SHA 已登记 PROGRESS §6 白名单）；`GameEngine` 内零 `heroId`/`getGeneralId`。
## 4. 单测清单（新增 74 项，总数 450；框架≥10、每将≥2、交互≥12 全达标）
- **P1 框架 14 项**（`FrameworkP1B12aTest`）：覆盖回合末/下回合开始三种时效边界、装卸红颜/缠怨常驻规则清理与重授、上限截断、田/创分组隔离、性别势力覆盖清除、PHASE_SKIPPED cause、死亡钩子先于奖惩、CARD_SETTLED 在弃牌堆后、判定区/闪电/无懈禁选、完杀栈与非栈求桃、额外回合回锚点、AOE 来源与技能代打杀同步结算。
- **林包 22 项**（`LinHeroesB12aTest`，每将方法数≥2：徐晃3、曹丕4、孙坚2、董卓4、祝融2、孟获2、贾诩3、鲁肃2）：覆盖断粮转化/兵粮距离≤1否定/截辎 cause，行殇区域与主公死否定/放逐翻回与拒绝/颂威黑白与势力主公，英魂两选项与X=1免选/满血与不足全弃，酒池花色限1与酒自救/肉林双向/崩坏阈值两分支/暴虐♠与来源否定，巨象免疫回收与先拿不收/烈刃赢拿与空手否定，祸首换源/再起红桃与兵粮否定，完杀自救边界/乱武顺序与限定/帷幕黑红与闪电传递，好施强制给与5不交/缔盟装备代价快照与0差。
- **山包 24 项**（`ShanHeroesB12aTest`，每将方法数≥2：张郃2、邓艾3、姜维3、刘禅4、孙策3、张昭张纮2、左慈3、蔡文姬4）：覆盖巧变偷牌与兵粮否定/移装备与跳判定/跳准备否定，屯田保牌距离/批次1判与回合内否定/凿险急袭与田消耗，挑衅两分支与范围否定/志继截断与手牌否定，享乐两分支/放权回锚点与空手否定/若愚条件，激昂红杀决斗丈八与黑否定/魂姿阈值与满血英魂否定/制霸输赢与魂姿拒绝，直谏空槽不限次/固政部分拿与1张只还，左慈57候选/keep与换将田规则/新生点数与池空，悲歌四花色与翻回/1次与濒死否定/断肠清技与保装备及局终否定。
- **交互 14 项**（`LinShanInteractionB12aTest`）：体力上限跨回合保持并改变英魂 X、技能时效与 stateTrace 两跑全等、四觉醒前后技能集差异与一次性、左慈化田-清田-重授、左慈女性化身被断肠复原、乱武×完杀自救边界、祸首南蛮换源×反馈偷孟获牌、放逐翻面×整回合跳过判定区不动、急袭消耗田恢复他人距离与总牌数守恒、放权目标翻面额外回合回锚点、缔盟×连营快照顺序（FAQ 121）、行殇×断肠随当前回合环序变化且先于奖惩、58 池与 MatchSetup 选将、30 局批量双跑 traceHash/stateTrace 全等且 B1-1 42 池单局哈希钉死。
## 5. 差异裁决执行与官方口径差异备案
- **裁决①（Desc+FAQ 为准）**：`HaoShi.lua:43-48` 给牌态 `isEnableCancel=true` 与 Desc 冲突已按 Desc 强制交出（单测在 give 请求投 pass 仍由 minCount 强制交足 floor 半数）；`YingHun.lua:21` 写死 cardCnt 与 FAQ“不足全弃”冲突按 FAQ 全弃（注：指令中 `YingXiong.lua` 系笔误，实为 `app.skill.general.lin.YingHun.lua`）。
- **裁决②（酒池/帷幕通用规则）**：酒池只把 ♠ 手牌当酒（不当桃，`JiuChi.lua:27-34` 的 `JIU/TAO` 并列未采纳），回合内主动限 1 按 `JiuChi.lua:40-46`，濒死自救按酒回 1 结算（酒自救本身与酒转化自救均只回 1）；帷幕按 Desc 通用黑色锦囊保护（使用目标禁选 + 南蛮等无效保护 + 闪电传递跳过贾诩判定区），未扩张 `WeiMu.lua:14-21,31-36` 借刀与双雄颜色特判。**未覆盖特判明列**：借刀首/次目标 Lua 特判、双雄红判定色特判；场上移动延时锦囊入判定区按“移动非使用”口径不触发目标禁选（故未改 `moveJudgeCard` 默认行为）。
- **裁决③（兵粮距离与直谏）**：`兵粮寸断` 距离 ≤1 已验收语义未改，`断粮` 仅做转化不开启 Desc 无距离豁免；`spell_desc` 380 无距离描述、`BingLiangCunDuanTargetSelector.lua:53-59` 分支与 FAQ“徐晃 4 张含将用杀对 4 张不可且不计将用牌”（算术上 3 对 4 可满足 ≥）内部矛盾仅在此披露，待 B1 全部完成后统一复核。直谏按 Desc 手牌任意装备牌+空槽实现（指令中 `EQUIP_WEAPON` 字样与 `ZhiJian.lua:18-23` 的 `EQUIP_NORMAL` 均不据以缩窄为武器，2026 分支亦不采用），FAQ 空槽与必摸 1 满足。
- **其他口径备案**：①左慈换化身时机取左慈自己回合开始/结束（“回合开始时或结束后”主语为左慈），初始揭示 `owned` 排序首将的首个合法技能，换武将才清田/创而换同武将技能保留（FAQ 135），断肠只移除武将技能（`GENERAL`）而保留装备技能、同时清田/创和性别势力覆盖，游戏将结束则不发动；②巧变跳弃牌按标准跳阶段进入后续结束阶段（引擎跳 END 循环不旋转座位，故未吞 END，FAQ“直接结束回合”字面差异列此）；③截辎按已拍板大纲对 `QIAO_BIAN/SHEN_SU` 触发，兵粮 `DEFAULT` 跳过与翻面跳过不触发（与兵粮跳摸是否算截辎的外部常见口径差异在此明示）；④乱武/挑衅代打杀不占出牌 `shaUsed`、设 `shaUsedOrPlayed=true`；⑤鬼道/鬼才顺序、神速/铁骑阶段触发按 PROGRESS §7 维持现状不回改；⑥`spell_desc` 124 原文末尾缺右括号系上游原文如此（表内照抄未补字）。
- **AI 固定策略（不改技能规则）**：主动技能规则层保留各自真实次数（挑衅/缔盟每回合 1、乱武每局 1、直谏不限次、0 差缔盟合法均有单测）；AI 出牌循环用 `attemptedActive` 对单回合重复主动尝试节流（直谏每回合最多主动 1 次，避免装牌摸牌循环刷满 200 步），缔盟 AI 固定选两名敌方角色交换（残局少于 2 敌不与队友互拆以免拖局），放权/巧变/好施等被动询问经 AI `ls_yes`/`ls_seat` 确定性分支作答，保证自对局不卡死。
## 6. P4 验收实测结果
- `./gradlew build test`：**`tests=450, failures=0, errors=0, skipped=0`**（376 基线上新增 **74**：框架 14、林包 22、山包 24、交互 14；每将测试方法 ≥2，旧断言零改动）。
- 58 将池 + 160 牌堆 2500 局（5 种子×500）：`total=2500, finished=2500, exception=0, maxRoundsExceeded=0, maxStepsExceeded=0, aiIllegal=0`；各种子 500 局 `traceHashes` 与 `stateTraces` 全列表两跑相等 **5/5**，单局 `traceHash` 与 `stateTrace` 两跑相等亦 **5/5**。胜率区间：主忠 **56.4%–60.4%**、反贼 **29.8%–34.4%**、内奸 **7.4%–9.8%**。
- 附测：默认 `StandardDeck.build()`（200 张）+ 58 将池 2500 局 `fin=2500/2500, exc=0, exceed=0, aiIllegal=0`；B1-1 42 将池单局 `traceHash` 对 B1-1 基线 **5/5 原值保持**。
- UI（最终 jar 实测）：大厅 B3 两次 `firstFrameMs=656.9/688.1`、`avgFps=60.00`，3 张基线图×2 共 6 组 **MAD 全 0.0**（≤0.5/255）；`--screen sk` `firstFrameMs=408.8ms`（<1s）、`avgFps=59.66`（≥55）。
- M3-3 对局入口回归：`--seed 20261240 --generals 16 --viewer-seat 2` 退出码 0、`ok=true`、第 **26** 轮正常分胜负（反贼方胜）、`illegalAiAttempts=0`、`fogInvariantHeld=true`、保留 `play3` 点击动画（`sawPlay3Anim=true`）；另测 `--generals 43,52` 林山新将经 `MatchDesktopLauncher` 正常完赛（`ok=true, illegal=0, fog=true`）。
- 纯净与 P3C：`check_core_pure.sh` **PASS（core 253 class 无 libGDX）**；core main 无 `/workspace` 字符串；`GameEngine` 无 `heroId/getGeneralId`；P3C 官方脚本 `check_java_style.py --strict`：core `sgs` 主代码 **89 文件强制/严重 0**（退出码 0），新增 5 个测试/辅助文件及 `MatchSetupView.java` 亦分别 **强制/严重 0**（4 个受保护旧测试固有超宽行未改，按 SHA 红线保留）。
- 受保护哈希：四锚点及 `data` 集 **10683/10683**、`game` 28 **28/28**、`rule_spec`+构建 **16/16**、23 旧测试 **23/23**、M3-2C 锁文件 **4/4**、B1-1 测试锁 **5/5** 全过；白名单例外仅两处且均已登记 PROGRESS §6：`MilitaryCardsM340Test`（新 SHA `409bcc57…0eea0cb72b`）与 `MatchSetupView`（新 SHA `6faae6e5…e7770c0`，授权选将网格联动）。B1-2a 新增 5 个测试/辅助文件已另锁于 `b12a_tests.sha` 并全过。
- 进程检查：验收完成后 `java`/`Xvfb` 残留进程 **0**（无头自对局与 Xvfb 均自动退出）。
## 7. B1-2a 新哈希基线（已写入 `PROGRESS.md` 与 `docs/START_HERE.md`）
- **口径**：58 将混合池 `LinShanHeroes.mixedPool58()` + 官方 160 牌堆 `StandardDeck.buildWithJunZheng()`；下表 `traceHash` 取单局 `SelfPlayRunner.runGame(GameConfig.standard5(baseSeed), AiPlayerController.SHARED, deck, pool58).traceHash()`（与 B1-1 基线口径一致）；批量双跑另验证 5 种子各自 500 局的 `traceHashes`/`stateTraces` 全列表两跑相等。
- `seed=20261228` → `traceHash=a8524e1c5e433cf6392bd2800aaddf9abec4c435a8a8572d47ba30b6308f719b`
- `seed=8888` → `traceHash=525c2c182b478398c721fd4be11215c89a6b6c644a1492b7876d666f58035b81`
- `seed=12345` → `traceHash=ecbbdd967724b265a1c7ba963e4c9b2140c7d06fb951233227492fe4c6333a8c`
- `seed=99999` → `traceHash=d3c8c400b9ab910de85743d32d5da2cf4df940f611f43ed9ca40f019e41acad8`
- `seed=20270101` → `traceHash=501a0206bdbdfbde128255097c2f38346e4d2674dd0693f764070e72e3e0c0fe`
后续轮次涉及林山/58 池自对局哈希比对以本节为 B1-2a 新基线；B1-1（42 池）与默认 26 将旧基线继续各自有效（B1-1 基线已实测 5/5 未漂移）。
