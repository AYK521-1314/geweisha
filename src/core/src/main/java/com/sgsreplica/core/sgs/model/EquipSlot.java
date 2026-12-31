package com.sgsreplica.core.sgs.model;

/** 装备槽固定五项：武器、防具、+1 马、-1 马、宝物（宝物槽本轮仅预留穿脱接口）。 */
public enum EquipSlot {
    /** 武器（提供攻击范围）。 */
    WEAPON,
    /** 防具。 */
    ARMOR,
    /** +1 马（提供防御距离修正）。 */
    HORSE_PLUS,
    /** -1 马（提供进攻距离修正）。 */
    HORSE_MINUS,
    /** 宝物槽（预留，标准包无宝物牌时保持空）。 */
    TREASURE
}
