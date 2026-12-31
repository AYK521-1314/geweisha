package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 可变伤害上下文：DAMAGE_BEFORE 各技能按固定顺序修改 amount/nature/source 或标记 prevented。
 *
 * <p>数值修改用 {@link #addAmount(int)} 累加（可叠加裸衣、古锭刀、藤甲等多个修正项），
 * 由白银狮子等上限技能在后续微阶段统一夹紧。
 */
public final class DamageContext {
    private Player victim;
    private Player source;
    private int amount;
    private String nature;
    private Card sourceCard;
    private final List<Card> sourceCards;
    private boolean prevented;
    private boolean ignoreArmor;
    private final Map<String, Object> attributes = new LinkedHashMap<>();

    public DamageContext(Player victim, Player source, int amount, String nature, Card sourceCard) {
        this(victim, source, amount, nature, sourceCard,
                sourceCard == null ? List.of() : List.of(sourceCard), false);
    }

    public DamageContext(Player victim, Player source, int amount, String nature, Card sourceCard,
                         List<Card> sourceCards, boolean ignoreArmor) {
        this.victim = victim;
        this.source = source;
        this.amount = amount;
        this.nature = nature == null ? "normal" : nature;
        this.sourceCard = sourceCard;
        this.sourceCards = List.copyOf(sourceCards == null ? List.of() : sourceCards);
        this.ignoreArmor = ignoreArmor;
    }

    public Player getVictim() {
        return victim;
    }

    public void setVictim(Player victim) {
        this.victim = victim;
    }

    public Player getSource() {
        return source;
    }

    public void setSource(Player source) {
        this.source = source;
    }

    public int getAmount() {
        return amount;
    }

    public void setAmount(int amount) {
        this.amount = amount;
    }

    /** 累加伤害修正值（正数加伤、负数减伤）。 */
    public void addAmount(int delta) {
        this.amount += delta;
    }

    public String getNature() {
        return nature;
    }

    public void setNature(String nature) {
        this.nature = nature == null ? "normal" : nature;
    }

    public Card getSourceCard() {
        return sourceCard;
    }

    public void setSourceCard(Card sourceCard) {
        this.sourceCard = sourceCard;
    }

    /** 造成伤害的实体源牌集合：普通杀为 [sourceCard]；丈八转化杀为两张材料牌（供奸雄等 M3-2B 使用）。 */
    public List<Card> getSourceCards() {
        return sourceCards;
    }

    public List<Integer> getSourceMaterialUids() {
        List<Integer> uids = new ArrayList<>();
        for (Card c : sourceCards) {
            uids.add(c.getUid());
        }
        return uids;
    }

    public boolean isPrevented() {
        return prevented;
    }

    /** 防止本次伤害（伤害值不再扣减、不触发铁索传导与濒死）。 */
    public void prevent() {
        this.prevented = true;
    }

    public boolean isIgnoreArmor() {
        return ignoreArmor;
    }

    public void setIgnoreArmor(boolean ignoreArmor) {
        this.ignoreArmor = ignoreArmor;
    }

    public Map<String, Object> getAttributes() {
        return attributes;
    }
}
