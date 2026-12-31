package com.sgsreplica.core.sgs.model;

/**
 * 装备项：绑定一张装备牌，并携带攻防距离/攻击范围修正值。
 *
 * <p>修正值由外部按装备表显式给定，不在本类硬编码具体武器名。
 */
public final class Equipment {
    private final Card card;
    private final EquipSlot slot;
    private final int attackRange;
    private final int attackDistance;
    private final int defenseDistance;

    public Equipment(Card card, EquipSlot slot, int attackRange, int attackDistance, int defenseDistance) {
        this.card = card;
        this.slot = slot;
        this.attackRange = attackRange;
        this.attackDistance = attackDistance;
        this.defenseDistance = defenseDistance;
    }

    public static Equipment weapon(Card card, int attackRange) {
        return new Equipment(card, EquipSlot.WEAPON, attackRange, 0, 0);
    }

    public static Equipment simple(Card card, EquipSlot slot) {
        return new Equipment(card, slot, 0, 0, 0);
    }

    public static Equipment horseMinus(Card card) {
        return new Equipment(card, EquipSlot.HORSE_MINUS, 0, 1, 0);
    }

    public static Equipment horsePlus(Card card) {
        return new Equipment(card, EquipSlot.HORSE_PLUS, 0, 0, 1);
    }

    public Card getCard() {
        return card;
    }

    public EquipSlot getSlot() {
        return slot;
    }

    public int getAttackRange() {
        return attackRange;
    }

    public int getAttackDistance() {
        return attackDistance;
    }

    public int getDefenseDistance() {
        return defenseDistance;
    }
}
