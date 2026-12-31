package com.sgsreplica.core.sgs.model;

/**
 * 装备离开装备区后的去向：入弃牌堆、交给指定角色手牌，或由调用方接管（DETACHED，不自动入堆）。
 */
public enum EquipDest {
    /** 放入游戏弃牌堆。 */
    DISCARD,
    /** 放入指定接收者的手牌（如顺手牵羊获得白银狮子）。 */
    TO_RECEIVER_HAND,
    /** 仅从装备槽移除并触发失去事件，牌对象由调用方负责后续放置。 */
    DETACHED
}
