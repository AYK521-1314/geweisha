package com.sgsreplica.core.sgs.rule;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.SkillCodes;
import com.sgsreplica.core.sgs.model.Player;

/**
 * 锦囊/武器/距离数值规则：参数与描述来源均为官方 Lua（app.skill）与 datapack（app.config.spell_desc.json）。
 */
public final class TrickRules {
    /** 座位状态禁用锦囊/无懈的测试键（对应 R07 checkCardEnableBySeatState 外部注入）。 */
    public static final String STATE_WUXIE_FORBID = "WUXIE_FORBID";

    private TrickRules() {
    }

    /**
     * 无懈可击目标上限：按 C1 指示复用 R07 原文优先级公式（座位状态禁用 0 > FU_YAN 1 > baseMax），
     * 无懈单次只抵消一层对象故 baseMax=1；不额外限制锦囊种类（任何锦囊含无懈本身均可被无懈）。
     */
    public static int wuxieTargetLimit(boolean seatExists, boolean cardEnable, boolean fuYanTriggered) {
        return CardRules.tiesuoMaxTargetCnt(seatExists, cardEnable, fuYanTriggered, 1);
    }

    /** 铁索目标上限（R07，baseMax=2，minTargetCnt 官方为 0 对应重铸）。 */
    public static int tiesuoTargetLimit(Player actor, boolean cardEnable) {
        return CardRules.tiesuoMaxTargetCnt(actor, cardEnable, actor != null && actor.hasSkill(SkillCodes.FU_YAN));
    }

    /**
     * 武器攻击范围（来源 app.config.spell_desc.json：诸葛连弩23=1；雌雄24/青釭25/寒冰201=2；
     * 青龙偃月刀26/丈八蛇矛27/贯石斧28=3；方天画戟29=4；麒麟弓30=5；其余 TypeID=3 自定义武器兜底 2）。
     * 只按 SpellId/武器名查表，不读 Color。
     */
    public static int weaponRangeOf(Card card) {
        if (card == null) {
            return 1;
        }
        return switch (card.getSpellId()) {
            case 23 -> 1;
            case 24, 25, 201 -> 2;
            case 26, 27, 28 -> 3;
            case 29 -> 4;
            case 30 -> 5;
            case 86 -> 2;
            case 87 -> 4;
            default -> weaponRangeByName(card.getName());
        };
    }

    private static int weaponRangeByName(String name) {
        if ("诸葛连弩".equals(name)) {
            return 1;
        }
        if ("青龙偃月刀".equals(name) || "丈八蛇矛".equals(name)) {
            return 3;
        }
        if ("方天画戟".equals(name)) {
            return 4;
        }
        if ("麒麟弓".equals(name)) {
            return 5;
        }
        if ("贯石斧".equals(name)) {
            return 3;
        }
        if ("朱雀羽扇".equals(name)) {
            return 4;
        }
        return 2;
    }

    /** 装备牌构造装备项（TypeID 3/4/5/6 -> 武器/防具/-1马/+1马）。 */
    public static Equipment toEquipment(Card card) {
        EquipSlot slot = card.equipSlotOrNull();
        if (slot == null) {
            throw new IllegalArgumentException("非装备牌不能构造 Equipment: " + card.getName());
        }
        return switch (slot) {
            case WEAPON -> Equipment.weapon(card, weaponRangeOf(card));
            case HORSE_MINUS -> Equipment.horseMinus(card);
            case HORSE_PLUS -> Equipment.horsePlus(card);
            default -> Equipment.simple(card, slot);
        };
    }

    /** 过河/顺手官方可选区域：手牌 + 5 装备槽 + 判定区（GuoHeChaiQiao.lua:15-17、spell_desc DescDetail）。 */
    public static boolean canBeCardAreaTarget(java.util.List<Card> areaCards) {
        return areaCards != null && !areaCards.isEmpty();
    }

    /**
     * 无懈可击只能抵消锦囊牌（含无懈本身），不能抵消杀/闪/桃/酒等基本牌或装备牌。
     * 来源：官方客服《常用卡牌解释》无懈作用效果“抵消目标锦囊对一名角色产生的效果；或抵消另一张无懈可击产生的效果”。
     */
    public static boolean canBeWuxieTarget(Card card) {
        return card != null && card.isTrick();
    }

    /** 距离判据：座位距离 dis <= limit（默认上限 1，Lua 0 基 getSeatDistance<=0 等价于本引擎 1 基 dis<=1）。 */
    public static boolean withinSeatDistance(DistanceRules.SeatDistance sd, int limit) {
        return sd.dis() <= limit;
    }
}
