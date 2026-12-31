package com.sgsreplica.core.sgs.model;

/**
 * 卡牌：牌名、花色（suit）、点数、目标等不可变字段。
 *
 * <p>红黑颜色严格由 suit 推导；suitOverride 对应原版 seat:getFlower 的有效花色改写链。
 */
public final class Card {
    /** 杀 SpellId（见 app.config.cards.json）。 */
    public static final int SPELL_SHA = 1;
    /** 闪 SpellId。 */
    public static final int SPELL_SHAN = 2;
    /** 桃 SpellId。 */
    public static final int SPELL_TAO = 3;
    /** 闪电 SpellId。 */
    public static final int SPELL_LIGHTNING = 11;
    /** 兵粮寸断 SpellId。 */
    public static final int SPELL_BINGLIANG = 84;
    /** 铁索连环 SpellId。 */
    public static final int SPELL_TIESUO = 85;
    /** 顺手牵羊 SpellId。 */
    public static final int SPELL_SHUNSHOU = 4;
    /** 过河拆桥 SpellId。 */
    public static final int SPELL_GUOHE = 5;
    /** 五谷丰登 SpellId。 */
    public static final int SPELL_WUGU = 6;
    /** 无中生有 SpellId。 */
    public static final int SPELL_WUZHONG = 7;
    /** 决斗 SpellId。 */
    public static final int SPELL_JUEDOU = 8;
    /** 南蛮入侵 SpellId。 */
    public static final int SPELL_NANMAN = 9;
    /** 万箭齐发 SpellId。 */
    public static final int SPELL_WANJIAN = 10;
    /** 桃园结义 SpellId。 */
    public static final int SPELL_TAOYUAN = 12;
    /** 无懈可击 SpellId。 */
    public static final int SPELL_WUXIE = 13;
    /** 借刀杀人 SpellId。 */
    public static final int SPELL_JIEDAO = 14;
    /** 乐不思蜀 SpellId。 */
    public static final int SPELL_LEBU = 15;
    /** 酒 SpellId（datapack 实测为 82）。 */
    public static final int SPELL_JIU = 82;

    public static final int SPELL_HUOGONG = 83;

    private final int uid;
    private final int cardId;
    private final int spellId;
    private final String name;
    private final Suit suit;
    private final int number;
    private final int typeId;
    private final int targetSeatId;
    private final boolean generalCard;
    private final Suit suitOverride;
    private final String natureOverride;
    private final java.util.List<Integer> materialUids;
    private transient Suit judgeSuitOverride;
    private transient Integer viewSpellId;
    private transient String viewName;
    private transient String viewNature;
    private transient String viewConvertSkill;
    private transient int viewBonusAmount;

    public Card(int uid, int cardId, int spellId, String name, Suit suit, int number) {
        this(uid, cardId, spellId, name, suit, number, 0, 0, false, null);
    }

    public Card(int uid, int cardId, int spellId, String name, Suit suit, int number,
                int typeId, int targetSeatId, boolean generalCard, Suit suitOverride) {
        this(uid, cardId, spellId, name, suit, number, typeId, targetSeatId, generalCard, suitOverride, null,
                java.util.List.of());
    }

    private Card(int uid, int cardId, int spellId, String name, Suit suit, int number,
                 int typeId, int targetSeatId, boolean generalCard, Suit suitOverride,
                 String natureOverride, java.util.List<Integer> materialUids) {
        this.uid = uid;
        this.cardId = cardId;
        this.spellId = spellId;
        this.name = name == null ? "" : name;
        this.suit = suit == null ? Suit.UNKNOWN : suit;
        this.number = number;
        this.typeId = typeId;
        this.targetSeatId = targetSeatId;
        this.generalCard = generalCard;
        this.suitOverride = suitOverride;
        this.natureOverride = natureOverride;
        this.materialUids = java.util.List.copyOf(materialUids == null ? java.util.List.of() : materialUids);
    }

    /** 在当前原牌实例上启用临时转化视图（不新建 Card 实例，不改 uid/花色/点数与原 spellId/name）。 */
    public void applyConvertView(int targetSpellId, String targetName, String nature, String skillKey) {
        this.viewSpellId = targetSpellId;
        this.viewName = targetName;
        this.viewNature = nature == null ? "normal" : nature;
        this.viewConvertSkill = skillKey == null ? "" : skillKey;
    }

    /** 结算或入弃牌堆前清除临时转化视图，恢复 resting 原牌身份。 */
    public void clearConvertView() {
        this.viewSpellId = null;
        this.viewName = null;
        this.viewNature = null;
        this.viewConvertSkill = null;
        this.viewBonusAmount = 0;
    }

    /** 转化视图附加数值（龙魂双红桃回血+1、双红方块火杀伤害+1）；默认 0 不影响任何既有牌。 */
    public int getViewBonusAmount() {
        return viewBonusAmount;
    }

    public void setViewBonusAmount(int value) {
        this.viewBonusAmount = Math.max(0, value);
    }

    /** 临时调整有效花色视图（如红颜判定修正），不改变原 suit；null 清除覆盖。 */
    public void setTemporarySuitOverride(Suit newSuitOverride) {
        this.judgeSuitOverride = newSuitOverride;
    }

    public boolean hasConvertView() {
        return viewSpellId != null;
    }

    public String getConvertSkill() {
        return viewConvertSkill == null ? "" : viewConvertSkill;
    }

    public int getOriginalSpellId() {
        return spellId;
    }

    public String getOriginalName() {
        return name;
    }

    private void copyViewTo(Card target) {
        if (viewSpellId != null) {
            target.applyConvertView(viewSpellId, viewName, viewNature, viewConvertSkill);
            target.setViewBonusAmount(viewBonusAmount);
        }
    }

    /** 构造虚拟转化杀（丈八蛇矛/武圣等）：uid 用引擎分配的负虚拟 uid，materialUids 记录真实材料牌。 */
    public static Card virtualSha(int virtualUid, Suit suit, String nature, java.util.List<Integer> materialUids) {
        String effNature = nature == null ? "normal" : nature;
        return new Card(virtualUid, SPELL_SHA, SPELL_SHA, "杀", suit == null ? Suit.UNKNOWN : suit, 0,
                0, 0, false, null, effNature, materialUids);
    }

    /** 测试便捷构造：按牌名补常见 SpellId。 */
    public static Card of(int uid, String name, Suit suit, int number) {
        int spell = switch (name) {
            case "杀", "火杀", "雷杀" -> SPELL_SHA;
            case "闪" -> SPELL_SHAN;
            case "桃" -> SPELL_TAO;
            case "闪电" -> SPELL_LIGHTNING;
            case "兵粮寸断" -> SPELL_BINGLIANG;
            case "铁索连环" -> SPELL_TIESUO;
            case "顺手牵羊" -> SPELL_SHUNSHOU;
            case "过河拆桥" -> SPELL_GUOHE;
            case "五谷丰登" -> SPELL_WUGU;
            case "无中生有" -> SPELL_WUZHONG;
            case "决斗" -> SPELL_JUEDOU;
            case "南蛮入侵" -> SPELL_NANMAN;
            case "万箭齐发" -> SPELL_WANJIAN;
            case "桃园结义" -> SPELL_TAOYUAN;
            case "无懈可击" -> SPELL_WUXIE;
            case "借刀杀人" -> SPELL_JIEDAO;
            case "乐不思蜀" -> SPELL_LEBU;
            case "酒" -> SPELL_JIU;
            case "火攻" -> SPELL_HUOGONG;
            case "诸葛连弩" -> 23;
            case "雌雄双股剑" -> 24;
            case "青釭剑" -> 25;
            case "青龙偃月刀" -> 26;
            case "丈八蛇矛" -> 27;
            case "贯石斧" -> 28;
            case "方天画戟" -> 29;
            case "麒麟弓" -> 30;
            case "八卦阵" -> 16;
            case "白银狮子" -> 89;
            case "仁王盾" -> 200;
            case "寒冰剑" -> 201;
            case "古锭刀" -> 86;
            case "朱雀羽扇" -> 87;
            case "藤甲" -> 88;
            case "骅骝" -> 90;
            case "赤兔" -> 17;
            case "紫騂", "紫骍" -> 18;
            case "大宛" -> 19;
            case "的卢" -> 21;
            case "绝影" -> 20;
            case "爪黄飞电" -> 22;
            default -> 0;
        };
        int typeId = switch (name) {
            case "诸葛连弩", "雌雄双股剑", "青釭剑", "青龙偃月刀", "丈八蛇矛",
                    "贯石斧", "方天画戟", "麒麟弓", "寒冰剑", "古锭刀", "朱雀羽扇" -> 3;
            case "八卦阵", "白银狮子", "仁王盾", "藤甲" -> 4;
            case "赤兔", "紫騂", "紫骍", "大宛" -> 5;
            case "的卢", "绝影", "爪黄飞电", "骅骝" -> 6;
            default -> 0;
        };
        return new Card(uid, uid, spell, name, suit, number, typeId, 0, false, null);
    }

    public Card withSuit(Suit newSuit) {
        Card copied = new Card(uid, cardId, spellId, name, newSuit, number, typeId,
                targetSeatId, generalCard, suitOverride, natureOverride, materialUids);
        copyViewTo(copied);
        return copied;
    }

    public Card withTarget(int newTargetSeatId) {
        Card copied = new Card(uid, cardId, spellId, name, suit, number, typeId,
                newTargetSeatId, generalCard, suitOverride, natureOverride, materialUids);
        copyViewTo(copied);
        return copied;
    }

    public Card withSuitOverride(Suit newOverride) {
        Card copied = new Card(uid, cardId, spellId, name, suit, number, typeId,
                targetSeatId, generalCard, newOverride, natureOverride, materialUids);
        copyViewTo(copied);
        return copied;
    }

    public Card asGeneralCard(boolean flag) {
        Card copied = new Card(uid, cardId, spellId, name, suit, number, typeId,
                targetSeatId, flag, suitOverride, natureOverride, materialUids);
        copyViewTo(copied);
        return copied;
    }

    /** 复制本牌并覆写伤害属性（如朱雀羽扇 normal -> fire），保留 uid/花色/材料信息。 */
    public Card withNature(String newNature) {
        Card copied = new Card(uid, cardId, spellId, name, suit, number, typeId,
                targetSeatId, generalCard, suitOverride, newNature, materialUids);
        copyViewTo(copied);
        return copied;
    }

    /** 材料牌 uid 列表（非转化牌为空列表）。 */
    public java.util.List<Integer> getMaterialUids() {
        return materialUids;
    }

    public int getUid() {
        return uid;
    }

    public int getCardId() {
        return cardId;
    }

    public int getSpellId() {
        return viewSpellId != null ? viewSpellId : spellId;
    }

    public String getName() {
        return viewName != null ? viewName : name;
    }

    public Suit getSuit() {
        return suit;
    }

    /** 有效花色：优先返回覆写花色（座位技能改写），否则返回牌面花色。 */
    public Suit getEffectiveSuit() {
        return judgeSuitOverride != null ? judgeSuitOverride : (suitOverride != null ? suitOverride : suit);
    }

    public int getNumber() {
        return number;
    }

    public int getTypeId() {
        return typeId;
    }

    public int getTargetSeatId() {
        return targetSeatId;
    }

    public boolean isGeneralCard() {
        return generalCard;
    }

    public boolean isRed() {
        return getEffectiveSuit().isRed();
    }

    public boolean isBlack() {
        return getEffectiveSuit().isBlack();
    }

    public boolean isSha() {
        return getSpellId() == SPELL_SHA || "杀".equals(getName());
    }

    public boolean isShan() {
        return getSpellId() == SPELL_SHAN || "闪".equals(getName());
    }

    public boolean isTao() {
        return getSpellId() == SPELL_TAO || "桃".equals(getName());
    }

    public boolean isLightning() {
        return getSpellId() == SPELL_LIGHTNING || "闪电".equals(getName());
    }

    public boolean isBingliang() {
        return getSpellId() == SPELL_BINGLIANG || "兵粮寸断".equals(getName());
    }

    public boolean isJiu() {
        return getSpellId() == SPELL_JIU || "酒".equals(getName());
    }

    public boolean isWuxie() {
        return getSpellId() == SPELL_WUXIE || "无懈可击".equals(getName());
    }

    public boolean isLebu() {
        return getSpellId() == SPELL_LEBU || "乐不思蜀".equals(getName());
    }

    public boolean isTiesuo() {
        return getSpellId() == SPELL_TIESUO || "铁索连环".equals(getName());
    }

    /** 火攻（SpellId=83，军争锦囊）。 */
    public boolean isHuoGong() {
        return getSpellId() == SPELL_HUOGONG || "火攻".equals(getName());
    }

    /** 普通锦囊或延时锦囊（按 SpellId/牌名判定，不用 datapack Color/TypeID 猜测）。 */
    public boolean isTrick() {
        return isJinNangSpell(getSpellId()) || isTrickName(getName());
    }

    public boolean isDelayedTrick() {
        return isLightning() || isBingliang() || isLebu();
    }

    public static boolean isJinNangSpell(int spell) {
        return (spell >= SPELL_SHUNSHOU && spell <= SPELL_LEBU) || spell == SPELL_BINGLIANG || spell == SPELL_TIESUO
                || spell == SPELL_HUOGONG;
    }

    private static boolean isTrickName(String n) {
        return switch (n) {
            case "顺手牵羊", "过河拆桥", "五谷丰登", "无中生有", "决斗", "南蛮入侵", "万箭齐发",
                 "桃园结义", "无懈可击", "借刀杀人", "乐不思蜀", "兵粮寸断", "闪电", "铁索连环", "火攻" -> true;
            default -> false;
        };
    }

    /** 伤害属性：雷杀 thunder、火杀 fire（datapack 二者 SpellId 均为 1、Property 7/6），其余 normal。 */
    public String getNature() {
        if (viewNature != null) {
            return viewNature;
        }
        if (natureOverride != null) {
            return natureOverride;
        }
        if ("雷杀".equals(name)) {
            return "thunder";
        }
        if ("火杀".equals(name)) {
            return "fire";
        }
        return "normal";
    }

    /** 装备槽推断：TypeID 3=武器、4=防具、5=-1马、6=+1马、7=宝物（仅留槽）；非装备返回 null。 */
    public EquipSlot equipSlotOrNull() {
        return switch (typeId) {
            case 3 -> EquipSlot.WEAPON;
            case 4 -> EquipSlot.ARMOR;
            case 5 -> EquipSlot.HORSE_MINUS;
            case 6 -> EquipSlot.HORSE_PLUS;
            case 7 -> EquipSlot.TREASURE;
            default -> null;
        };
    }

    /** 确定性摘要（用于同种子一致性断言）。 */
    public String toTraceString() {
        String base = uid + ":" + cardId + ":" + getName() + ":" + getEffectiveSuit().name() + ":" + number;
        if (viewSpellId != null) {
            return base + ":as=" + viewSpellId + ":" + getNature()
                    + (viewBonusAmount != 0 ? ":bv=" + viewBonusAmount : "");
        }
        if (natureOverride != null || !materialUids.isEmpty()) {
            return base + ":" + getNature() + ":" + materialUids;
        }
        return base;
    }
}
