package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一次触发事件的上下文：各技能间通过共享 values 传递本次事件内的判定/修改结果（可累加数值、布尔标记等）。
 *
 * <p>SkillEngine 在逐个技能回调时使用 {@link #forBinding(SkillBinding)} 生成轻量视图，避免重入触发时 owner 被覆盖。
 */
public final class SkillContext {
    private static final String INTERNAL_CARD_KEY = "__internal.card";

    private final GameEngine engine;
    private final GameState state;
    private TriggerTiming timing;
    private Player actor;
    private Player target;
    private Card card;
    private DamageContext damage;
    private JudgeContext judge;
    private Phase phase;
    private EquipSlot equipSlot;
    private Equipment equipment;
    private String purpose = "";
    private List<Card> cards = new ArrayList<>();
    private final List<Integer> targetSeatIds;
    private final Map<String, Object> values;
    private SkillBinding binding;

    public SkillContext(GameEngine engine, TriggerTiming timing) {
        this.engine = engine;
        this.state = engine != null ? engine.getState() : null;
        this.timing = timing;
        this.targetSeatIds = new ArrayList<>();
        this.values = new LinkedHashMap<>();
    }

    private SkillContext(SkillContext base, SkillBinding binding) {
        this.engine = base.engine;
        this.state = base.state;
        this.timing = base.timing;
        this.actor = base.actor;
        this.target = base.target;
        this.card = base.card;
        this.damage = base.damage;
        this.judge = base.judge;
        this.phase = base.phase;
        this.equipSlot = base.equipSlot;
        this.equipment = base.equipment;
        this.purpose = base.purpose;
        this.cards = base.cards;
        this.targetSeatIds = base.targetSeatIds;
        this.values = base.values;
        this.binding = binding;
    }

    public SkillContext forBinding(SkillBinding b) {
        return new SkillContext(this, b);
    }

    public GameEngine getEngine() {
        return engine;
    }

    public GameState getState() {
        return state;
    }

    public TriggerTiming getTiming() {
        return timing;
    }

    /** 由 SkillEngine.emitInternal 同步当前派发的时机，确保复用同一 SkillContext 时 getTiming() 准确。 */
    void updateTiming(TriggerTiming newTiming) {
        if (newTiming != null) {
            this.timing = newTiming;
        }
    }

    /** 当前正在回调的技能所属角色（非绑定场景下返回 actor）。 */
    public Player getOwner() {
        if (binding != null && state != null) {
            return state.getSeatById(binding.getOwnerSeatId());
        }
        return actor;
    }

    public int getOwnerSeatId() {
        return binding != null ? binding.getOwnerSeatId() : (actor != null ? actor.getSeatId() : 0);
    }

    public SkillBinding getBinding() {
        return binding;
    }

    public SkillState getSkillState() {
        return binding != null ? binding.getState() : null;
    }

    public Player getActor() {
        return actor;
    }

    public SkillContext setActor(Player actor) {
        this.actor = actor;
        return this;
    }

    public Player getTarget() {
        return target;
    }

    public SkillContext setTarget(Player target) {
        this.target = target;
        return this;
    }

    public Card getCard() {
        Object override = values.get(INTERNAL_CARD_KEY);
        return override instanceof Card ? (Card) override : card;
    }

    /** 改写本次声明/结算使用的牌对象（如朱雀羽扇把普通杀改为火杀）。 */
    public SkillContext setCard(Card newCard) {
        this.card = newCard;
        this.values.put(INTERNAL_CARD_KEY, newCard);
        return this;
    }

    public DamageContext getDamage() {
        return damage;
    }

    public SkillContext setDamage(DamageContext damage) {
        this.damage = damage;
        return this;
    }

    public JudgeContext getJudge() {
        return judge;
    }

    public SkillContext setJudge(JudgeContext judge) {
        this.judge = judge;
        return this;
    }

    public Phase getPhase() {
        return phase;
    }

    public SkillContext setPhase(Phase phase) {
        this.phase = phase;
        return this;
    }

    public EquipSlot getEquipSlot() {
        return equipSlot;
    }

    public SkillContext setEquipSlot(EquipSlot equipSlot) {
        this.equipSlot = equipSlot;
        return this;
    }

    public Equipment getEquipment() {
        return equipment;
    }

    public SkillContext setEquipment(Equipment equipment) {
        this.equipment = equipment;
        return this;
    }

    public String getPurpose() {
        return purpose;
    }

    public SkillContext setPurpose(String purpose) {
        this.purpose = purpose == null ? "" : purpose;
        return this;
    }

    public List<Card> getCards() {
        return cards;
    }

    public SkillContext setCards(List<Card> cards) {
        this.cards = cards == null ? new ArrayList<>() : cards;
        return this;
    }

    public List<Integer> getTargetSeatIds() {
        return targetSeatIds;
    }

    public SkillContext setTargetSeatIds(List<Integer> ids) {
        this.targetSeatIds.clear();
        if (ids != null) {
            this.targetSeatIds.addAll(ids);
        }
        return this;
    }

    public Map<String, Object> getValues() {
        return values;
    }

    public SkillContext put(String key, Object value) {
        values.put(key, value);
        return this;
    }

    public Object get(String key) {
        return values.get(key);
    }

    public int getNumeric(String key, int defaultValue) {
        Object v = values.get(key);
        return v instanceof Number ? ((Number) v).intValue() : defaultValue;
    }

    /** 数值累加：供同一时机多个改值技能叠加修正（如裸衣+古锭刀+藤甲）。 */
    public SkillContext addNumeric(String key, int delta) {
        values.put(key, getNumeric(key, 0) + delta);
        return this;
    }

    public SkillContext setNumeric(String key, int value) {
        values.put(key, value);
        return this;
    }

    public boolean getBoolean(String key) {
        Object v = values.get(key);
        return v instanceof Boolean && (Boolean) v;
    }

    public SkillContext setFlag(String key, boolean value) {
        values.put(key, value);
        return this;
    }

    public String getString(String key, String defaultValue) {
        Object v = values.get(key);
        return v instanceof String ? (String) v : defaultValue;
    }

    /** 当前事件是否处于青釭剑“无视防具”窗口。 */
    public boolean isIgnoreArmor() {
        return getBoolean("ignoreArmor") || (damage != null && damage.isIgnoreArmor());
    }

    /** 转换技当前阴阳模式：1=阳、2=阴（默认阳，状态存 GameState.globalMarks 自动进 trace）。 */
    public int getActiveMode(int skillId) {
        return state == null || ownerOfSeat() < 0
                ? ConversionStateMachine.YANG
                : ConversionStateMachine.getMode(state, ownerOfSeat(), skillId);
    }

    private int ownerOfSeat() {
        if (binding != null) {
            return binding.getOwnerSeatId();
        }
        return actor != null ? actor.getSeatId() : -1;
    }
}
