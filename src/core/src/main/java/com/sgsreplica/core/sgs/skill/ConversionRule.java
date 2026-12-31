package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;

/**
 * 转化牌规则描述（纯元数据，不预先创建任何 Card 实例）：
 * 描述某技能如何把符合条件的原牌转化为目标牌（武圣、龙胆、倾国等）。
 */
public final class ConversionRule {
    private final int skillId;
    private final String skillKey;
    private final int ownerSeatId;
    private final int targetSpellId;
    private final String targetName;
    private final String nature;
    private final boolean allowEquip;
    private final String requiredColor;
    private final String requiredKind;
    private final int materialCount;
    private final com.sgsreplica.core.sgs.model.Suit requiredSuit;
    private final boolean sameMaterialSuit;
    private boolean equipOnly;
    private int outsideSkillId = -1;
    private int maxMaterialCount;
    private int redPairBonus;
    private boolean blackPairDiscardCurrent;
    private java.util.function.Predicate<Card> cardPredicate;

    public ConversionRule(int skillId, String skillKey, int ownerSeatId, int targetSpellId, String targetName,
                          String nature, boolean allowEquip, String requiredColor, String requiredKind,
                          int materialCount) {
        this(skillId, skillKey, ownerSeatId, targetSpellId, targetName, nature, allowEquip, requiredColor,
                requiredKind, materialCount, null);
    }

    public ConversionRule(int skillId, String skillKey, int ownerSeatId, int targetSpellId, String targetName,
                          String nature, boolean allowEquip, String requiredColor, String requiredKind,
                          int materialCount, com.sgsreplica.core.sgs.model.Suit requiredSuit) {
        this.requiredSuit = requiredSuit;
        this.sameMaterialSuit = false;
        this.skillId = skillId;
        this.skillKey = skillKey == null ? "" : skillKey;
        this.ownerSeatId = ownerSeatId;
        this.targetSpellId = targetSpellId;
        this.targetName = targetName == null ? (targetSpellId == Card.SPELL_SHAN ? "闪" : "杀") : targetName;
        this.nature = nature == null ? "normal" : nature;
        this.allowEquip = allowEquip;
        this.requiredColor = requiredColor;
        this.requiredKind = requiredKind;
        this.materialCount = materialCount <= 0 ? 1 : materialCount;
        this.maxMaterialCount = this.materialCount;
    }

    /** 扩展构造：sameMaterialSuit=true 要求多材料花色一致（乱击 2 张同花色手牌）。 */
    public ConversionRule(int skillId, String skillKey, int ownerSeatId, int targetSpellId, String targetName,
                          String nature, boolean allowEquip, String requiredColor, String requiredKind,
                          int materialCount, com.sgsreplica.core.sgs.model.Suit requiredSuit,
            boolean sameMaterialSuit) {
        this.requiredSuit = requiredSuit;
        this.sameMaterialSuit = sameMaterialSuit;
        this.skillId = skillId;
        this.skillKey = skillKey == null ? "" : skillKey;
        this.ownerSeatId = ownerSeatId;
        this.targetSpellId = targetSpellId;
        this.targetName = targetName == null ? (targetSpellId == Card.SPELL_SHAN ? "闪" : "杀") : targetName;
        this.nature = nature == null ? "normal" : nature;
        this.allowEquip = allowEquip;
        this.requiredColor = requiredColor;
        this.requiredKind = requiredKind;
        this.materialCount = materialCount <= 0 ? 1 : materialCount;
        this.maxMaterialCount = this.materialCount;
    }

    /** 判定一张原牌是否符合本规则的颜色与类别条件（区域限制由引擎按 allowEquip 另判）。 */
    public boolean matches(Card card) {
        if (card == null) {
            return false;
        }
        if ("red".equals(requiredColor) && !card.isRed()) {
            return false;
        }
        if ("black".equals(requiredColor) && !card.isBlack()) {
            return false;
        }
        if (requiredSuit != null && card.getEffectiveSuit() != requiredSuit) {
            return false;
        }
        if ("sha".equals(requiredKind) && !card.isSha()) {
            return false;
        }
        if ("shan".equals(requiredKind) && !card.isShan()) {
            return false;
        }
        if ("trick".equals(requiredKind) && !card.isTrick()) {
            return false;
        }
        if ("basic_or_equip".equals(requiredKind) && !(card.isSha() || card.isShan() || card.isTao()
                || card.isJiu() || card.equipSlotOrNull() != null)) {
            return false;
        }
        return cardPredicate == null || cardPredicate.test(card);
    }

    /** 叠加自定义材料谓词（默认 null 不影响任何既有规则）。 */
    public ConversionRule withCardPredicate(java.util.function.Predicate<Card> predicate) {
        this.cardPredicate = predicate;
        return this;
    }

    public int getSkillId() {
        return skillId;
    }

    public String getSkillKey() {
        return skillKey;
    }

    public int getOwnerSeatId() {
        return ownerSeatId;
    }

    public int getTargetSpellId() {
        return targetSpellId;
    }

    public String getTargetName() {
        return targetName;
    }

    public String getNature() {
        return nature;
    }

    public boolean isAllowEquip() {
        return allowEquip;
    }

    public String getRequiredColor() {
        return requiredColor;
    }

    public String getRequiredKind() {
        return requiredKind;
    }

    public int getMaterialCount() {
        return materialCount;
    }

    public com.sgsreplica.core.sgs.model.Suit getRequiredSuit() {
        return requiredSuit;
    }

    public boolean isSameMaterialSuit() {
        return sameMaterialSuit;
    }

    public boolean isEquipOnly() {
        return equipOnly;
    }

    /** 链式限定仅装备槽装备可作转化材料（曹仁解围）。 */
    public ConversionRule withEquipOnly(boolean value) {
        this.equipOnly = value;
        return this;
    }

    public int getOutsideSkillId() {
        return outsideSkillId;
    }

    /** 链式限定材料来自某技能的外挂牌组（如急袭仅取屯田 123 的田牌）。 */
    public ConversionRule withOutsideSkillId(int skillGroupId) {
        this.outsideSkillId = skillGroupId;
        return this;
    }

    /** 链式设置材料最大张数（龙魂 1~2 张同花色牌）；默认等于 materialCount。 */
    public ConversionRule withMaxMaterialCount(int maxCount) {
        this.maxMaterialCount = Math.max(this.materialCount, maxCount);
        return this;
    }

    public int getMaxMaterialCount() {
        return Math.max(materialCount, maxMaterialCount);
    }

    /** 是否支持 n 张材料（旧规则 max==min 时与原先严格等值判断完全一致）。 */
    public boolean supportsMaterialCount(int count) {
        return count >= materialCount && count <= getMaxMaterialCount();
    }

    /** 链式设置双红材料增益（龙魂红桃桃回复+1 / 方块火杀伤害+1）。 */
    public ConversionRule withRedPairBonus(int bonus) {
        this.redPairBonus = Math.max(0, bonus);
        return this;
    }

    public int getRedPairBonus() {
        return redPairBonus;
    }

    /** 链式设置双黑材料附加效果（龙魂两黑使用后弃当前回合角色一张牌）。 */
    public ConversionRule withBlackPairDiscardCurrent(boolean value) {
        this.blackPairDiscardCurrent = value;
        return this;
    }

    public boolean isBlackPairDiscardCurrent() {
        return blackPairDiscardCurrent;
    }

    /** 多材料整组匹配：张数区间、同花色要求与每张牌条件一次校验。 */
    public boolean matchesMaterials(java.util.List<Card> materials) {
        if (materials == null || !supportsMaterialCount(materials.size())) {
            return false;
        }
        if (sameMaterialSuit && materials.size() > 1) {
            com.sgsreplica.core.sgs.model.Suit first = materials.get(0).getEffectiveSuit();
            for (Card m : materials) {
                if (m.getEffectiveSuit() != first) {
                    return false;
                }
            }
        }
        for (Card m : materials) {
            if (!matches(m)) {
                return false;
            }
        }
        return true;
    }
}
