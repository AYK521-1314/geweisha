package com.sgsreplica.core.sgs.event;

/** 规则引擎事件类型：覆盖出牌/打出、伤害、回合与阶段、判定、结算栈与濒死钩子。 */
public enum EventType {
    /** 对局初始化完成。 */
    GAME_INIT,
    /** 回合开始。 */
    TURN_START,
    /** 阶段开始。 */
    PHASE_START,
    /** 阶段结束。 */
    PHASE_END,
    /** 回合结束。 */
    TURN_END,
    /** 摸牌。 */
    CARD_DRAW,
    /** 使用牌（杀/桃/锦囊/无懈等）。 */
    CARD_USE,
    /** 打出牌（响应闪/桃/求桃/弃牌等）。 */
    CARD_PLAY,
    /** 牌指定目标。 */
    CARD_TARGETED,
    /** 造成伤害。 */
    DAMAGE,
    /** 体力变化。 */
    HP_CHANGE,
    /** 判定前。 */
    JUDGE_BEFORE,
    /** 判定翻牌。 */
    JUDGE_FLIP,
    /** 判定结果后。 */
    JUDGE_AFTER,
    /** 角色死亡。 */
    PLAYER_DEATH,
    /** 对局结束。 */
    GAME_OVER,
    /** 结算帧全部效果执行完毕。 */
    CARD_RESOLVE,
    /** 结算帧被无懈抵消（仍已走完 CARD_USE）。 */
    CARD_CANCELLED,
    /** 进入濒死状态（attr.dyingSeatId）。 */
    DYING_START,
    /** 濒死求桃流程结束（attr.saved 表示是否救回）。 */
    DYING_END,
    /** 装备穿脱（attr.slot、attr.action）。 */
    EQUIP_CHANGE,
    /** 亮牌/五谷亮牌（attr.count、attr.cardUids）。 */
    CARD_REVEAL,
    /** 铁索连环重铸。 */
    CARD_RECAST,
    /** 延时锦囊判定牌传递给下家（attr.toSeatId）。 */
    JUDGE_CARD_TRANSFER,
    /** 杀被闪或视为闪抵消（技能 CARD_DODGED 时点同步发出）。 */
    CARD_DODGED,
    /** 牌对当前目标无效（如仁王盾挡黑杀、藤甲挡普通杀/南蛮/万箭；attr.reason）。 */
    CARD_INEFFECTIVE,
    /** 技能触发记录（attr.timing、skillId、skillName）。 */
    SKILL_TRIGGER,
    /** 定向交牌（attr.reason、fromSeat、toSeats、cardUids、count）。 */
    CARD_GIVE,
    /** 牌堆顶重排（attr.topUids、bottomUids）。 */
    CARD_REORDER,
    /** 武将牌翻面/翻回（attr.faceDown、reason）。 */
    PLAYER_FLIP,
    /** 拼点结果（attr.initiatorCardUid、targetCardUid、winnerSeat）。 */
    PINDIAN,
    /** 蛊惑声明与质疑结果（attr.phase、declaredSpell、result）。 */
    GU_HUO
}
