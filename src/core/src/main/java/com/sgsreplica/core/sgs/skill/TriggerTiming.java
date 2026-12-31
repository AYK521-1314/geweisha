package com.sgsreplica.core.sgs.skill;

/**
 * 技能触发时机总表：M3-2A 装备技能已接入主要时机，其余时机按 M3-2B/C 预留并完成调度点/入口接线。
 */
public enum TriggerTiming {
    /** 回合开始。 */
    TURN_START,
    /** 回合结束。 */
    TURN_END,
    /** 阶段开始（SkillContext.phase 指明六阶段之一，覆盖 PHASE_*）。 */
    PHASE_START,
    /** 阶段结束（SkillContext.phase 指明六阶段）。 */
    PHASE_END,
    /** 摸牌阶段开始专属时点（突袭/裸衣/英姿预留）。 */
    PHASE_DRAW_START,
    /** 弃牌阶段跳过判定钩子（克己预留；置 skipPhase 属性为 true 生效）。 */
    PHASE_DISCARD_SKIP,
    /** 牌声明使用（可改写牌面属性或转化牌，如朱雀羽扇）。 */
    CARD_USE_DECLARED,
    /** 牌指定目标后（青釭剑无视防具、雌雄双股剑）。 */
    CARD_TARGET_SELECTED,
    /** 牌对当前目标开始结算/目标合法性校验（空城/谦逊等预留）。 */
    CARD_TARGETING,
    /** 目标禁止使用过滤（置 prohibited=true 拒绝指定目标，空城/谦逊预留）。 */
    TARGET_PROHIBIT,
    /** 目标数/目标列表调整（方天画戟最大目标数、流离/额外目标预留）。 */
    TARGET_MODIFY,
    /** 目标开始响应（八卦阵提供视为闪、倾国等转化闪预留）。 */
    TARGET_RESPONSE,
    /** 响应所需张数限制（无双需两张闪预留，读写 responseCount）。 */
    RESPONSE_LIMIT,
    /** 杀被闪/视为闪抵消（贯石斧、青龙偃月刀挂点）。 */
    CARD_DODGED,
    /** 牌对某角色无效时通知（防具免疫等结算后广播）。 */
    CARD_INEFFECTIVE,
    /** 牌使用次数/目标数等限制查询（诸葛连弩写 unlimitedSha=true）。 */
    CARD_LIMIT,
    /** 牌转化候选收集（丈八蛇矛及武圣/龙胆/倾国/国色/奇袭/急救预留）。 */
    CARD_CONVERT,
    /** 伤害结算前：防伤/取消、属性与数值修改（可多次累加 amount）。 */
    DAMAGE_BEFORE,
    /** 伤害结算后（在濒死求桃子帧结算完毕之后）：奸雄/反馈/刚烈/麒麟弓。 */
    DAMAGE_AFTER,
    /** 进入濒死求桃时点（急救/酒池等预留）。 */
    DYING,
    /** 摸牌数量缓冲（读写 numeric key "count"）。 */
    DRAW_BUFFER,
    /** 距离计算修正（马术/飞影预留；GameRuleHooks 回调）。 */
    DISTANCE_CALC,
    /** 攻击范围计算修正（奇才/武器预留；GameRuleHooks 回调）。 */
    ATTACK_RANGE_CALC,
    /** 失去牌（手牌失去或装备区失去，连营/枭姬/仁德预留）。 */
    CARD_LOST,
    /** 获得牌（摸牌/获得装备牌等，连营/枭姬预留）。 */
    CARD_GAINED,
    /** 体力流失（区别于伤害扣减，扣血钩子同步通知）。 */
    HP_LOSE,
    /** 回复体力（结姻/救援/青囊预留）。 */
    RECOVER,
    /** 延时锦囊/技能判定翻开前（延时锦囊仍保留此前置时点供事件/通用监听）。 */
    JUDGE_BEFORE,
    /** 判定牌已翻开、生效前改判窗口（鬼才/鬼道预留，替换判定牌不重翻）。 */
    JUDGE_REPLACE,
    /** 判定结算后。 */
    JUDGE_AFTER,
    /** 装备离开装备区（白银狮子回血挂点；任何离场路径统一触发）。 */
    EQUIP_LOSE,
    /** 主动技能统一发动入口（仁德/制衡/苦肉等预留）。 */
    ACTIVE_SKILL,
    /** 主公技触发时点（激将/护驾通用）。 */
    LORD_SKILL,
    /** 主公技请求响应时点（激将/护驾代理出杀/闪预留）。 */
    LORD_SKILL_REQUEST,
    /** 定向交牌完成后钩子（仁德/遗计等给出后触发回复或其它监听；ctx.cards 为本批给出牌，actor 为给出者）。 */
    CARD_GIVE,
    PLAYER_FLIP,
    /** 杀通过防具无效前置检查后、进入出闪/八卦响应前的时机（铁骑判红置 forbidShan 禁闪）。 */
    CARD_RESPONSE_READY,
    /** 回合内某阶段实际被跳过（PHASE_END skipped=true 后广播，purpose/skipCause 区分巧变/神速/兵粮等来源）。 */
    PHASE_SKIPPED,
    /** 角色死亡时（清区与身份奖惩前广播，ctx target 为死者，numeric killerSeatId 与 flag gameWouldEnd 已填）。 */
    PLAYER_DEATH,
    /** 一张牌完整结算并收尾进入弃牌堆后（巨象等回收南蛮监听；被奸雄等提前拿走的牌不入此列）。 */
    CARD_SETTLED,
    /** AOE 伤害来源调整专用查询（独立时机避免触发藤甲等 CARD_TARGETING 监听产生额外事件）。 */
    AOE_SOURCE_ADJUST,
    /** 无懈窗口范围禁选专用查询（祸首等监听，独立于卡牌目标无效检查）。 */
    WUXIE_SCOPE_PROHIBIT,
    /** 牌移出/移入游戏外挂区（direction=out/in，skillGroup 指定分组，供良姻等监听）。 */
    CARD_OUTSIDE_CHANGE,
    /** 使用或打出的牌进入弃牌堆后（供贞良阴等监听）。 */
    CARD_TO_DISCARD,
    /** 拼点目标禁选专用查询（谦节等监听，无监听不广播）。 */
    PINDIAN_TARGET_PROHIBIT,
    /** 初始手牌分发完成后（七星起始 11 选 4；无武将监听时纯扫描门控不派发）。 */
    INITIAL_DEAL,
    /** 游戏开局事件（狂暴初始 2 枚暴怒；无武将监听时纯扫描门控不派发）。 */
    GAME_START,
    /** B2 专用：一批牌实际进入弃牌堆后（ctx.cards 为本批牌；仅刘徽割圆等新包技能监听，老技能零监听）。 */
    B2_CARD_TO_DISCARD_BATCH,
    /** B2 专用：手牌上限计入牌数修正（ctx.numeric "countedHand" 默认手牌数，供解术非圆环点数豁免）。 */
    B2_HAND_LIMIT_COUNT,
    /** B2 专用：拼点牌亮出后点数修正与最高牌获得（ctx.numeric initiatorPoint / b2GainHighestUid）。 */
    B2_PINDIAN_REVEAL,
    /** B2 专用：使用或响应打出牌（解术摸牌判定，区别于弃置）。 */
    B2_CARD_USE_OR_PLAY,
    /** B2 拼点结果已出且两牌落弃牌堆后（纵适等拼点收益监听；无监听时零广播，老池 trace 不变）。ctx.numeric winnerSeatId=-1 为平。 */
    B2_PINDIAN_RESULT
}
