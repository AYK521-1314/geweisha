package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameRuleHooks;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 同步技能触发总线：装备技能与武将技能共用一套触发时机与确定性排序。
 *
 * <p>同时机生效顺序固定（写进报告）：微阶段 microPhase -> 来源优先级 LORD_IDENTITY(0)/EQUIPMENT(1)/GENERAL(2)
 * -> 装备槽 EquipSlot 枚举序（无槽位排后）-> 相对当前回合角色的座位环偏移 -> ownerSeatId -> skillId -> skill.id。
 * 全程使用排序后的快照 List 遍历，不依赖 Hash 表迭代顺序，同种子完全可复现。
 */
public final class SkillEngine implements GameRuleHooks {
    private static final int MAX_DISPATCH_DEPTH = 128;

    private final GameEngine engine;
    private final SkillRegistry registry = new SkillRegistry();
    private final List<ArmorSkillProvider> armorSkillProviders = new ArrayList<>();
    private final Map<String, SkillState> virtualArmorStates = new TreeMap<>();
    private int dispatchDepth;
    private final List<DeclaredPlayGuard> declaredPlayGuards = new ArrayList<>();

    public void addDeclaredPlayGuard(DeclaredPlayGuard guard) {
        if (guard != null && !declaredPlayGuards.contains(guard)) {
            declaredPlayGuards.add(guard);
        }
    }

    public boolean runDeclaredPlayGuards(GameEngine eng, Player actor, Card mainCard,
                                         List<Card> materials, String stage) {
        for (DeclaredPlayGuard g : new ArrayList<>(declaredPlayGuards)) {
            if (!g.beforeResolve(eng, actor, mainCard, materials, stage)) {
                return false;
            }
        }
        return true;
    }

    /** 将限定技已用与觉醒标记同步到 GameState.globalMarks（自动进 toTraceString，默认 0 时不占字段）。 */
    public void syncSkillTagsToTrace() {
        GameState st = engine.getState();
        if (st == null) {
            return;
        }
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getOrigin() != SkillOrigin.GENERAL) {
                continue;
            }
            int sid = b.getSkill().skillId();
            st.setGlobalMark("lim:" + b.getOwnerSeatId() + ":" + sid, b.getState().isLimitedUsed() ? 1 : 0);
            st.setGlobalMark("awk:" + b.getOwnerSeatId() + ":" + sid, b.getState().isAwakened() ? 1 : 0);
        }
    }

    public SkillEngine(GameEngine engine) {
        this.engine = engine;
    }

    /** 所属 GameEngine 只读引用（供 AttachAwareSkill 注册的失效/守卫规则读取座位状态）。 */
    public GameEngine gameEngine() {
        return engine;
    }

    /** 对局初始化后绑定到当前 GameState 的距离/攻击范围规则钩子。 */
    public void attachToState(GameState state) {
        if (state != null) {
            state.setRuleHooks(this);
        }
    }

    private final java.util.Set<Skill> attachedOnce =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final List<java.util.function.Predicate<SkillBinding>> skillVetoRules = new ArrayList<>();
    private final Map<Integer, Map<String, java.util.function.BiFunction<Card, Suit, Suit>>> suitRules =
            new java.util.HashMap<>();
    private final java.util.Set<ArmorSkillProvider> generalArmorProviders =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final java.util.Set<SkillBinding> detachedBindings =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private long suitRuleSeq;
    private long turnSerial;

    /** 有时限废除记录（key = victimSeat:slotName，值为锚点座位与创建时 turnSerial；同步写 abt: 全局标记进 trace）。 */
    private record TimedAbolition(int victimSeatId, EquipSlot slot, int anchorSeatId, long createdSerial) {
    }

    private final Map<String, TimedAbolition> timedAbolitions = new TreeMap<>();

    /** 有时限废除：废除 target 的指定装备栏，直到 anchorSeatId 的下个出牌阶段开始自动恢复。 */
    public boolean abolishEquipSlotTimed(Player target, EquipSlot slot, int anchorSeatId, String reason) {
        if (target == null || slot == null || target.isDead() || anchorSeatId <= 0 || engine.getState() == null) {
            return false;
        }
        String key = target.getSeatId() + ":" + slot.name();
        boolean existed = timedAbolitions.containsKey(key);
        boolean changed = engine.abolishEquipSlot(target, slot, reason == null ? "timed_abolish" : reason);
        if (!changed && !existed && !target.isEquipSlotAbolished(slot)) {
            return false;
        }
        timedAbolitions.put(key, new TimedAbolition(target.getSeatId(), slot, anchorSeatId, turnSerial));
        engine.getState().setGlobalMark("abt:" + key, anchorSeatId);
        return true;
    }

    public int getTimedAbolitionCount() {
        return timedAbolitions.size();
    }

    /** 出牌阶段实际进入（未被跳过）时恢复锚点为本角色且非本回合创建的时限废除。 */
    public void onPhaseStarted(Player current, Phase phase) {
        if (current == null || phase != Phase.PLAY || engine.getState() == null || timedAbolitions.isEmpty()) {
            return;
        }
        List<String> keys = new ArrayList<>(timedAbolitions.keySet());
        for (String key : keys) {
            TimedAbolition entry = timedAbolitions.get(key);
            if (entry == null || entry.anchorSeatId() != current.getSeatId()
                    || entry.createdSerial() >= turnSerial) {
                continue;
            }
            timedAbolitions.remove(key);
            engine.getState().setGlobalMark("abt:" + key, 0);
            Player victim = engine.getState().getSeatById(entry.victimSeatId());
            if (victim != null) {
                engine.restoreEquipSlot(victim, entry.slot(), "timed_abolition_restore");
            }
        }
    }

    public static final String EXPIRY_TURN_END = "TURN_END";
    public static final String EXPIRY_NEXT_TURN_START = "NEXT_TURN_START";

    public void reset() {
        registry.clear();
        armorSkillProviders.clear();
        generalArmorProviders.clear();
        detachedBindings.clear();
        virtualArmorStates.clear();
        attachedOnce.clear();
        skillVetoRules.clear();
        suitRules.clear();
        declaredPlayGuards.clear();
        shaGivenAwayKeys.clear();
        suitRuleSeq = 0;
        turnSerial = 0;
        dispatchDepth = 0;
        timedAbolitions.clear();
    }

    /** 当前回合流水号（仅单调递增，供时限状态判定创建回合与跨回合比较）。 */
    public long getTurnSerial() {
        return turnSerial;
    }

    /** 通用技能失效规则（如缠怨体力 1 封其他技能）：返回 true 的绑定在 emit 与转化查询中跳过。 */
    public void addSkillVetoRule(java.util.function.Predicate<SkillBinding> rule) {
        if (rule != null && !skillVetoRules.contains(rule)) {
            skillVetoRules.add(rule);
        }
    }

    public void removeSkillVetoRule(java.util.function.Predicate<SkillBinding> rule) {
        skillVetoRules.remove(rule);
    }

    public boolean isSkillVetoed(SkillBinding b) {
        for (java.util.function.Predicate<SkillBinding> r : skillVetoRules) {
            if (r.test(b)) {
                return true;
            }
        }
        return false;
    }

    /** 注册某角色的有效花色修正（默认匿名键；动态移除技能请用带 key 重载并 removeSuitRule）。 */
    public void registerSuitRule(int ownerSeatId, java.util.function.BiFunction<Card, Suit, Suit> rule) {
        suitRuleSeq++;
        registerSuitRule(ownerSeatId, "legacy:" + suitRuleSeq, rule);
    }

    public void registerSuitRule(int ownerSeatId, String ruleKey,
                                 java.util.function.BiFunction<Card, Suit, Suit> rule) {
        if (rule != null) {
            suitRules.computeIfAbsent(ownerSeatId, k -> new TreeMap<>()).put(ruleKey, rule);
        }
    }

    public void removeSuitRule(int ownerSeatId, String ruleKey) {
        Map<String, java.util.function.BiFunction<Card, Suit, Suit>> inner = suitRules.get(ownerSeatId);
        if (inner != null) {
            inner.remove(ruleKey);
            if (inner.isEmpty()) {
                suitRules.remove(ownerSeatId);
            }
        }
    }

    public Suit effectiveSuitOf(Player owner, Card card) {
        Suit base = card == null ? Suit.UNKNOWN : card.getEffectiveSuit();
        if (owner == null || card == null) {
            return base;
        }
        Suit cur = base;
        Map<String, java.util.function.BiFunction<Card, Suit, Suit>> inner =
                suitRules.getOrDefault(owner.getSeatId(), Map.of());
        for (java.util.function.BiFunction<Card, Suit, Suit> r
                : new TreeMap<>(inner).values()) {
            Suit next = r.apply(card, cur);
            if (next != null) {
                cur = next;
            }
        }
        return cur;
    }

    private void trackAttachments() {
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getOrigin() == SkillOrigin.GENERAL && attachedOnce.add(b.getSkill())) {
                if (b.getSkill() instanceof ArmorSkillProvider ap) {
                    addArmorSkillProvider(ap);
                    if (b.getOrigin() == SkillOrigin.GENERAL) {
                        generalArmorProviders.add(ap);
                    }
                }
                if (b.getSkill() instanceof AttachAwareSkill aware) {
                    aware.onAttach(this, b.getOwnerSeatId());
                }
            }
        }
    }

    /** 动态授予武将技能（缠怨/觉醒）：同步更新玩家当前技能列表并注册 GENERAL 绑定。 */
    public void grantGeneralSkill(int ownerSeatId, int skillId) {
        Player p = engine.getState() == null ? null : engine.getState().getSeatById(ownerSeatId);
        if (p == null || skillId <= 0 || !GeneralSkillFactory.supports(skillId)) {
            return;
        }
        if (!p.getActiveGeneralSkillIds().contains(skillId)) {
            p.getActiveGeneralSkillIds().add(skillId);
        }
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getOwnerSeatId() == ownerSeatId && b.getOrigin() == SkillOrigin.GENERAL
                    && b.getSkill().skillId() == skillId) {
                return;
            }
        }
        Skill sk = GeneralSkillFactory.create(skillId);
        if (sk != null) {
            registry.register(ownerSeatId, sk, SkillOrigin.GENERAL, null, 0);
            trackAttachments();
        }
    }

    /** 动态移除武将技能：更新列表、注销 GENERAL 绑定并回调 onDetach 清理常驻规则与虚拟防具。 */
    public void removeGeneralSkill(int ownerSeatId, int skillId) {
        Player p = engine.getState() == null ? null : engine.getState().getSeatById(ownerSeatId);
        if (p != null) {
            p.getActiveGeneralSkillIds().remove(Integer.valueOf(skillId));
            p.getTimedSkillExpiries().remove(Integer.valueOf(skillId));
        }
        ConversionStateMachine.clearForSkill(engine.getState(), ownerSeatId, skillId);
        List<Skill> removedSkills = new ArrayList<>();
        for (SkillBinding b : new ArrayList<>(registry.getBindingsSnapshot())) {
            if (b.getOwnerSeatId() == ownerSeatId && b.getOrigin() == SkillOrigin.GENERAL
                    && b.getSkill().skillId() == skillId) {
                removedSkills.add(b.getSkill());
                detachedBindings.add(b);
                registry.unregister(ownerSeatId, b.getSkill().id());
            }
        }
        for (Skill s : removedSkills) {
            if (s instanceof DetachAwareSkill d) {
                d.onDetach(this, ownerSeatId);
            }
        }
        if (!removedSkills.isEmpty()) {
            rebuildGeneralArmorProviders();
        }
        syncSkillTagsToTrace();
    }

    private void rebuildGeneralArmorProviders() {
        armorSkillProviders.removeAll(generalArmorProviders);
        generalArmorProviders.clear();
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getOrigin() == SkillOrigin.GENERAL && b.getSkill() instanceof ArmorSkillProvider ap) {
                addArmorSkillProvider(ap);
                generalArmorProviders.add(ap);
            }
        }
    }

    /** 授予带时效的武将技能：EOT 当前回合结束失效；NTS 指定 anchorSeatId 的下个回合开始失效。 */
    public void grantGeneralSkillTimed(int seatId, int skillId, String expiryKind, int anchorSeatId) {
        grantGeneralSkill(seatId, skillId);
        Player p = engine.getState() == null ? null : engine.getState().getSeatById(seatId);
        if (p == null || !p.getActiveGeneralSkillIds().contains(skillId)) {
            return;
        }
        String spec = EXPIRY_TURN_END.equals(expiryKind)
                ? "EOT:" + turnSerial : "NTS:" + anchorSeatId + ":" + turnSerial;
        p.getTimedSkillExpiries().put(skillId, spec);
        syncSkillTagsToTrace();
    }

    private void sweepTimedExpiries(boolean turnStart, Player current) {
        if (engine.getState() == null) {
            return;
        }
        for (Player p : engine.getState().getSeats()) {
            for (Integer sid : new ArrayList<>(p.getTimedSkillExpiries().keySet())) {
                String spec = p.getTimedSkillExpiries().get(sid);
                if (spec == null) {
                    continue;
                }
                boolean expire = false;
                try {
                    if (spec.startsWith("EOT:")) {
                        long serial = Long.parseLong(spec.substring(4));
                        expire = turnStart ? turnSerial > serial : serial == turnSerial;
                    } else if (spec.startsWith("NTS:") && turnStart) {
                        int colon = spec.indexOf(':', 4);
                        int anchorSeat = Integer.parseInt(spec.substring(4, colon));
                        long serial = Long.parseLong(spec.substring(colon + 1));
                        expire = current != null && current.getSeatId() == anchorSeat
                                && turnSerial > serial;
                    }
                } catch (NumberFormatException ex) {
                    expire = false;
                }
                if (expire) {
                    removeGeneralSkill(p.getSeatId(), sid);
                }
            }
        }
    }

    /** 濒死求桃许可查询：所有仍挂载的 PeachGuardSkill 均同意才可出桃。 */
    public boolean canUsePeachInDying(Player responder, Player victim) {
        if (engine.getState() == null || responder == null || victim == null) {
            return true;
        }
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getOrigin() != SkillOrigin.GENERAL || !(b.getSkill() instanceof PeachGuardSkill guard)) {
                continue;
            }
            if (detachedBindings.contains(b) || isSkillVetoed(b)) {
                continue;
            }
            Player owner = engine.getState().getSeatById(b.getOwnerSeatId());
            if (owner == null || owner.isDead()) {
                continue;
            }
            SkillContext ctx = new SkillContext(engine, TriggerTiming.DYING)
                    .setActor(responder).setTarget(victim).setPurpose("peach_guard").forBinding(b);
            if (!guard.allowPeach(ctx)) {
                return false;
            }
        }
        return true;
    }

    /** AOE 伤害来源调整（祸首等监听 CARD_TARGETING 写 damageSourceSeatId），默认保持原来源。 */
    public Player resolveAoeDamageSource(Player source, Player target, Card card, String purpose) {
        if (!hasListenerFor(TriggerTiming.AOE_SOURCE_ADJUST)) {
            return source;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.AOE_SOURCE_ADJUST)
                .setActor(source).setTarget(target).setCard(card)
                .setPurpose(purpose == null ? "aoe" : purpose);
        emit(TriggerTiming.AOE_SOURCE_ADJUST, ctx);
        int seatId = ctx.getNumeric("damageSourceSeatId",
                source != null ? source.getSeatId() : -1);
        Player replaced = seatId > 0 && engine.getState() != null
                ? engine.getState().getSeatById(seatId) : null;
        return replaced != null && !replaced.isDead() ? replaced : source;
    }

    /** 查询手牌上限（默认体力，血裔加 X、不屈有创时覆盖为创数；决堰防具栏额外 +3）。 */
    public int queryHandLimit(Player player, int baseLimit) {
        if (player == null) {
            return Math.max(0, baseLimit);
        }
        int effective = Math.max(0, baseLimit) + YinLeiSupport.getExtraHandLimit(engine.getState(), player)
                + ShenSkillSupport.chainedHandLimitBonus(engine.getState(), player);
        if (!hasListenerFor(TriggerTiming.CARD_LIMIT)) {
            return effective;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_LIMIT)
                .setActor(player).setTarget(player).setPurpose("hand_limit")
                .setNumeric("handLimit", effective);
        emit(TriggerTiming.CARD_LIMIT, ctx);
        return Math.max(0, ctx.getNumeric("handLimit", effective));
    }

    /** 杀是否无视距离限制（天义赢 CARD_LIMIT purpose="sha_distance" 写 shaDistanceUnlimited）。 */
    public boolean isShaDistanceUnlimited(Player actor, Card card) {
        if (YinLeiSupport.isDistanceUnlimited(engine.getState(), actor)
                || YinLeiSupport.isSuitUnlimited(engine.getState(), actor, card)) {
            return true;
        }
        if (!hasListenerFor(TriggerTiming.CARD_LIMIT)) {
            return false;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_LIMIT)
                .setActor(actor).setTarget(actor).setCard(card).setPurpose("sha_distance");
        emit(TriggerTiming.CARD_LIMIT, ctx);
        return ctx.getBoolean("shaDistanceUnlimited");
    }

    /** 杀目标数额外偏移（天义目标上限+1 用 TARGET_MODIFY 已可，此方法兼容 CARD_LIMIT purpose="sha_target_bonus"）。 */
    public int queryShaTargetBonus(Player actor, Card card) {
        if (!hasListenerFor(TriggerTiming.CARD_LIMIT)) {
            return 0;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_LIMIT)
                .setActor(actor).setCard(card).setPurpose("sha_target_bonus").setNumeric("bonus", 0);
        emit(TriggerTiming.CARD_LIMIT, ctx);
        return ctx.getNumeric("bonus", 0);
    }

    /** 消耗指定杀已被转交给目标的一次性标记（鞬出给杀），默认 false。 */
    private final Map<String, Integer> shaGivenAwayKeys = new java.util.HashMap<>();

    public void markShaGivenAway(Card card, int toSeatId) {
        if (card != null) {
            shaGivenAwayKeys.put(card.getUid() + ":" + toSeatId, toSeatId);
        }
    }

    public boolean consumeShaGivenAway(Card card, int targetSeatId) {
        if (card == null) {
            return false;
        }
        String k = card.getUid() + ":" + targetSeatId;
        if (shaGivenAwayKeys.containsKey(k)) {
            shaGivenAwayKeys.remove(k);
            return true;
        }
        return false;
    }

    public SkillRegistry getRegistry() {
        return registry;
    }

    public void syncEquipmentSkills() {
        GameState state = engine.getState();
        if (state != null) {
            registry.syncEquipmentSkills(state, EquipmentSkillFactory::create);
            syncGeneralSkills(state);
        }
    }

    /** 按各座位 hero.skillIds 幂等挂载武将技能绑定；只新增缺失绑定，绝不移除手动注册的 GENERAL 技能。 */
    public void syncGeneralSkills(GameState state) {
        if (state == null) {
            return;
        }
        java.util.Set<String> existing = new java.util.HashSet<>();
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getOrigin() == SkillOrigin.GENERAL) {
                existing.add(b.getOwnerSeatId() + ":" + b.getSkill().id());
            }
        }
        for (Player p : state.getSeats()) {
            if (p.isDead() || p.getHero() == null) {
                continue;
            }
            for (Integer skillId : p.getActiveGeneralSkillIds()) {
                if (skillId == null || !GeneralSkillFactory.supports(skillId)) {
                    continue;
                }
                Skill sk = GeneralSkillFactory.create(skillId);
                if (sk == null) {
                    continue;
                }
                String key = p.getSeatId() + ":" + sk.id();
                if (!existing.contains(key)) {
                    registry.register(p.getSeatId(), sk, SkillOrigin.GENERAL, null, 0);
                    existing.add(key);
                }
            }
        }
        trackAttachments();
    }

    public SkillBinding registerSkill(int ownerSeatId, Skill skill) {
        return registry.register(ownerSeatId, skill, SkillOrigin.GENERAL, null, 0);
    }

    public SkillBinding registerSkill(int ownerSeatId, Skill skill, SkillOrigin origin) {
        return registry.register(ownerSeatId, skill, origin, null, 0);
    }

    public boolean unregisterSkill(int ownerSeatId, String skillInstanceId) {
        return registry.unregister(ownerSeatId, skillInstanceId);
    }

    public void addArmorSkillProvider(ArmorSkillProvider provider) {
        if (provider != null && !armorSkillProviders.contains(provider)) {
            armorSkillProviders.add(provider);
        }
    }

    public void removeArmorSkillProvider(ArmorSkillProvider provider) {
        armorSkillProviders.remove(provider);
    }

    /** 同步派发一个触发时机；装备槽自动同步后按固定优先级快照执行。 */
    public void emit(TriggerTiming timing, SkillContext ctx) {
        emitInternal(timing, ctx, true);
    }

    private void emitInternal(TriggerTiming timing, SkillContext ctx, boolean autoSync) {
        if (timing == null || ctx == null || engine.getState() == null) {
            return;
        }
        ctx.updateTiming(timing);
        if (autoSync) {
            syncEquipmentSkills();
        }
        trackAttachments();
        List<SkillBinding> candidates = new ArrayList<>(registry.getBindingsSnapshot());
        addVirtualArmorBindings(candidates);
        boolean armorIgnored = ctx.isIgnoreArmor()
                || (ctx.getTarget() != null
                && engine.getState().getGlobalMark("tm:wqf:" + ctx.getTarget().getSeatId()) > 0);
        candidates.removeIf(b -> !b.getSkill().timings().contains(timing)
                || (armorIgnored && b.getOrigin() == SkillOrigin.EQUIPMENT && b.getSlot() == EquipSlot.ARMOR));
        if (candidates.isEmpty()) {
            return;
        }
        candidates.sort(buildComparator(engine.getState()));
        if (dispatchDepth >= MAX_DISPATCH_DEPTH) {
            throw new IllegalStateException("技能触发嵌套层数超过保护上限: " + timing);
        }
        dispatchDepth++;
        try {
            for (SkillBinding b : candidates) {
                if (detachedBindings.contains(b) || isSkillVetoed(b)) {
                    continue;
                }
                if (b.getOrigin() == SkillOrigin.EQUIPMENT && b.getSlot() == EquipSlot.ARMOR
                        && ctx.isIgnoreArmor()) {
                    continue;
                }
                SkillContext sc = ctx.forBinding(b);
                if (b.getSkill().tags().contains(SkillTag.LORD_ONLY)) {
                    Player owner = engine.getState().getSeatById(b.getOwnerSeatId());
                    if (owner == null || owner.getIdentity() != Identity.LORD) {
                        continue;
                    }
                }
                if (b.getSkill().canTrigger(sc)) {
                    List<SkillFireListener> fireLs = skillFireListeners.isEmpty()
                            ? List.of() : List.copyOf(skillFireListeners);
                    for (SkillFireListener l : fireLs) {
                        l.beforeSkill(b, sc);
                    }
                    b.getSkill().onTrigger(sc);
                    for (SkillFireListener l : fireLs) {
                        l.afterSkill(b, sc);
                    }
                    if (!ctx.getBoolean("probeOnly")) {
                        Map<String, String> attrs = new TreeMap<>();
                        attrs.put("timing", timing.name());
                        attrs.put("skillId", String.valueOf(b.getSkill().skillId()));
                        attrs.put("skillName", b.getSkill().name());
                        engine.getEventBus().publish(new GameEvent(EventType.SKILL_TRIGGER, b.getOwnerSeatId(),
                                sc.getTarget() != null ? sc.getTarget().getSeatId() : 0,
                                sc.getCard(), b.getSkill().skillId(), attrs));
                    }
                }
            }
        } finally {
            dispatchDepth--;
            syncSkillTagsToTrace();
        }
    }

    private void addVirtualArmorBindings(List<SkillBinding> target) {
        if (armorSkillProviders.isEmpty()) {
            return;
        }
        for (Player p : engine.getState().getSeats()) {
            if (p.isDead()) {
                continue;
            }
            for (ArmorSkillProvider provider : armorSkillProviders) {
                Skill skill = provider.provideArmorSkill(p);
                if (skill != null) {
                    String stateKey = p.getSeatId() + ":" + skill.id();
                    SkillState state = virtualArmorStates.computeIfAbsent(stateKey, k -> new SkillState());
                    target.add(new SkillBinding(skill, p.getSeatId(), SkillOrigin.EQUIPMENT,
                            EquipSlot.ARMOR, -200000 - p.getSeatId(), state));
                }
            }
        }
    }

    private static Comparator<SkillBinding> buildComparator(GameState state) {
        int n = state.getSeats().size();
        int currentIdx = Math.max(0, Math.min(n - 1, state.getCurrentPlayerIndex()));
        Map<Integer, Integer> indexBySeat = new HashMap<>();
        for (int i = 0; i < n; i++) {
            indexBySeat.put(state.getSeats().get(i).getSeatId(), i);
        }
        return Comparator.comparingInt((SkillBinding b) -> b.getSkill().microPhase())
                .thenComparingInt(b -> b.getOrigin().getPriorityClass())
                .thenComparingInt(b -> b.getSlot() == null ? 99 : b.getSlot().ordinal())
                .thenComparingInt(b -> {
                    Integer idx = indexBySeat.get(b.getOwnerSeatId());
                    return idx == null ? n : Math.floorMod(idx - currentIdx, n);
                })
                .thenComparingInt(SkillBinding::getOwnerSeatId)
                .thenComparingInt(b -> b.getSkill().skillId())
                .thenComparing(b -> b.getSkill().id());
    }

    public boolean hasListenerFor(TriggerTiming timing) {
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getSkill().timings().contains(timing)) {
                return true;
            }
        }
        return false;
    }

    /** 单技能执行前后监听（仅由本批新技能按需注册；列表为空时零拷贝零广播，旧池哈希不变）。 */
    public interface SkillFireListener {
        default void beforeSkill(SkillBinding binding, SkillContext ctx) { }
        default void afterSkill(SkillBinding binding, SkillContext ctx) { }
    }

    /** 死亡复活拦截器（349 鹍浴专用；返回 true 表示已复活并取消本次死亡流程）。 */
    @FunctionalInterface
    public interface DeathReviveHandler {
        boolean tryRevive(Player victim, int killerSeatId);
    }

    private final List<SkillFireListener> skillFireListeners = new ArrayList<>();
    private final List<DeathReviveHandler> deathReviveHandlers = new ArrayList<>();
    private final List<java.util.function.Consumer<GameState>> deckShuffleListeners = new ArrayList<>();
    private boolean replayInProgress;

    public void addSkillFireListener(SkillFireListener l) {
        if (l != null && !skillFireListeners.contains(l)) skillFireListeners.add(l);
    }

    public void removeSkillFireListener(SkillFireListener l) {
        skillFireListeners.remove(l);
    }

    public void addDeathReviveHandler(DeathReviveHandler h) {
        if (h != null && !deathReviveHandlers.contains(h)) deathReviveHandlers.add(h);
    }

    public void removeDeathReviveHandler(DeathReviveHandler h) {
        deathReviveHandlers.remove(h);
    }

    public void addDeckShuffleListener(java.util.function.Consumer<GameState> l) {
        if (l != null && !deckShuffleListeners.contains(l)) deckShuffleListeners.add(l);
    }

    public void removeDeckShuffleListener(java.util.function.Consumer<GameState> l) {
        deckShuffleListeners.remove(l);
    }

    /** 牌堆洗回后通知：无监听时直接返回，不写标记不发事件。 */
    public void notifyDeckShuffled() {
        if (deckShuffleListeners.isEmpty()) return;
        for (var l : List.copyOf(deckShuffleListeners)) l.accept(engine.getState());
    }

    /** 由 GameEngine.killPlayer 调用：无复活处理器时立即 false，不影响任何旧流程。 */
    public boolean tryDeathRevive(Player victim, int killerSeatId) {
        if (deathReviveHandlers.isEmpty()) return false;
        for (DeathReviveHandler h : List.copyOf(deathReviveHandlers)) {
            if (h.tryRevive(victim, killerSeatId)) return true;
        }
        return false;
    }

    public boolean isReplayInProgress() {
        return replayInProgress;
    }

    /** 精确触发指定座位的一个已挂载技能（供刻名等回放技能，不重复广播全局时机）。 */
    public boolean fireGeneralSkillOnceForSeat(int ownerSeatId, int skillId, SkillContext template) {
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getOwnerSeatId() == ownerSeatId && b.getOrigin() == SkillOrigin.GENERAL
                    && b.getSkill().skillId() == skillId && !detachedBindings.contains(b) && !isSkillVetoed(b)) {
                SkillContext sc = template.forBinding(b);
                if (b.getSkill().canTrigger(sc)) {
                    replayInProgress = true;
                    try {
                        b.getSkill().onTrigger(sc);
                    } finally {
                        replayInProgress = false;
                    }
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 纯预检（零副作用）：不触发 syncGeneralSkills/onAttach，仅扫描已注册 GENERAL 绑定与各座位 activeGeneralSkillIds
     * 的工厂实例 timings()。供 initGame 在无监听时绝不 emit 新开局时机，避免左慈化身等 AttachAwareSkill 提前挂载改变旧池哈希。
     */
    public boolean hasGeneralSkillListenerFor(GameState state, TriggerTiming timing) {
        if (state == null || timing == null) {
            return false;
        }
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            if (b.getOrigin() == SkillOrigin.GENERAL && b.getSkill().timings().contains(timing)) {
                return true;
            }
        }
        for (Player p : state.getSeats()) {
            if (p.isDead()) {
                continue;
            }
            for (Integer sid : p.getActiveGeneralSkillIds()) {
                if (sid == null || !GeneralSkillFactory.supports(sid)) {
                    continue;
                }
                Skill sk = GeneralSkillFactory.create(sid);
                if (sk != null && sk.timings().contains(timing)) {
                    return true;
                }
            }
        }
        return false;
    }

    public int queryShaLimit(Player actor, Card card, int defaultLimit) {
        syncEquipmentSkills();
        int base = defaultLimit + YinLeiSupport.getExtraShaLimit(engine.getState(), actor);
        if (YinLeiSupport.isUseCountUnlimited(engine.getState(), actor)
                || YinLeiSupport.isSuitUnlimited(engine.getState(), actor, card)) {
            return Integer.MAX_VALUE;
        }
        if (!hasListenerFor(TriggerTiming.CARD_LIMIT)) {
            return base;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_LIMIT)
                .setActor(actor).setTarget(actor).setCard(card).setPurpose("sha_limit")
                .setNumeric("shaLimit", base);
        emit(TriggerTiming.CARD_LIMIT, ctx);
        return ctx.getBoolean("unlimitedSha") ? Integer.MAX_VALUE
                : Math.max(0, ctx.getNumeric("shaLimit", base));
    }

    public int queryMaxTargets(Player actor, Card card, int defaultMax, String purpose) {
        SkillContext ctx = new SkillContext(engine, TriggerTiming.TARGET_MODIFY)
                .setActor(actor).setCard(card).setPurpose(purpose).setNumeric("maxTargets", defaultMax);
        emit(TriggerTiming.TARGET_MODIFY, ctx);
        return Math.max(1, ctx.getNumeric("maxTargets", defaultMax));
    }

    public int queryResponseCount(Player responder, Player source, Card card, String purpose, int defaultCount) {
        syncEquipmentSkills();
        if (!hasListenerFor(TriggerTiming.RESPONSE_LIMIT)) {
            return defaultCount;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.RESPONSE_LIMIT)
                .setActor(source).setTarget(responder).setCard(card).setPurpose(purpose)
                .setNumeric("responseCount", defaultCount);
        emit(TriggerTiming.RESPONSE_LIMIT, ctx);
        return Math.max(1, ctx.getNumeric("responseCount", defaultCount));
    }

    public void notifyCardLost(Player owner, List<Card> cards, String reason) {
        notifyCardLost(owner, cards, reason, true);
    }

    /** 失去牌通知：fromHand 区分手牌失去与装备槽失去（连营仅对手牌失去最后一张响应，枭姬走 EQUIP_LOSE）。 */
    public void notifyCardLost(Player owner, List<Card> cards, String reason, boolean fromHand) {
        notifyCardLost(owner, cards, reason, fromHand, null);
    }

    /** 带操作者的失去手牌通知：byPlayer 非空且非本人时标 causedByOther（供周泰奋激区分自己打出与他人弃拿）。 */
    public void notifyCardLost(Player owner, List<Card> cards, String reason, boolean fromHand, Player byPlayer) {
        if (owner == null || cards == null || cards.isEmpty()) {
            return;
        }
        boolean byOther = byPlayer != null && byPlayer.getSeatId() != owner.getSeatId();
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_LOST)
                .setActor(owner).setTarget(owner).setCards(List.copyOf(cards)).setPurpose(reason)
                .setFlag("fromHand", fromHand).setFlag("causedByOther", byOther)
                .setNumeric("bySeatId", byPlayer != null ? byPlayer.getSeatId() : owner.getSeatId())
                .setNumeric("afterHandSize", owner.getHand().size());
        ctx.setCard(cards.get(0));
        emit(TriggerTiming.CARD_LOST, ctx);
    }

    public void notifyCardGained(Player owner, List<Card> cards, String reason) {
        notifyCardGained(owner, cards, reason, null);
    }

    /** 带来源获得者的获得牌通知（bySeatId 仅在 from 非空时写入，供恩怨等区分他人交牌与摸牌）。 */
    public void notifyCardGained(Player owner, List<Card> cards, String reason, Player from) {
        if (cards == null || cards.isEmpty()) {
            return;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_GAINED)
                .setActor(owner).setTarget(owner).setCards(List.copyOf(cards)).setPurpose(reason);
        if (from != null) {
            ctx.setNumeric("bySeatId", from.getSeatId());
        }
        ctx.setCard(cards.get(0));
        emit(TriggerTiming.CARD_GAINED, ctx);
    }

    /** 装备离场通知：在装备绑定摘除前调用（autoSync=false），随后由调用方执行 syncEquipmentSkills。 */
    public void notifyEquipLose(Player owner, Equipment lost, String reason) {
        if (lost == null) {
            return;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.EQUIP_LOSE)
                .setActor(owner).setTarget(owner).setEquipment(lost).setCard(lost.getCard())
                .setEquipSlot(lost.getSlot()).setPurpose(reason).setFlag("ignoreArmor", false);
        emitInternal(TriggerTiming.EQUIP_LOSE, ctx, false);
        syncEquipmentSkills();
    }

    public void notifyHpLose(Player victim, Player source, int amount, Card sourceCard) {
        if (hasListenerFor(TriggerTiming.HP_LOSE)) {
            emit(TriggerTiming.HP_LOSE, new SkillContext(engine, TriggerTiming.HP_LOSE)
                    .setTarget(victim).setActor(source).setCard(sourceCard)
                    .setNumeric("amount", amount));
        }
    }

    public void notifyRecover(Player target, int amount, String reason) {
        if (hasListenerFor(TriggerTiming.RECOVER)) {
            emit(TriggerTiming.RECOVER, new SkillContext(engine, TriggerTiming.RECOVER)
                    .setTarget(target).setActor(target).setPurpose(reason)
                    .setNumeric("amount", amount));
        }
    }

    public void onTurnStarted(Player player) {
        turnSerial++;
        ConversionStateMachine.clearTurnLimitsForSeat(engine.getState(), player.getSeatId());
        sweepTimedExpiries(true, player);
        for (SkillBinding b : registry.getBindingsSnapshot()) {
            b.getState().onTurnStart();
        }
        emit(TriggerTiming.TURN_START,
                new SkillContext(engine, TriggerTiming.TURN_START).setActor(player).setTarget(player));
    }

    /** 回合结束结算后调用：清理本回合结束失效的临时技能与时效限制，不占用武将技能时机。 */
    public void onTurnEnded(Player player) {
        sweepTimedExpiries(false, player);
        YinLeiSupport.clearTurnRestrictions(engine.getState());
        syncSkillTagsToTrace();
    }

    @Override
    public int adjustSeatDistance(Player self, Player target, int baseDis) {
        syncEquipmentSkills();
        if (!hasListenerFor(TriggerTiming.DISTANCE_CALC)) {
            return baseDis;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.DISTANCE_CALC)
                .setActor(self).setTarget(target).setNumeric("distance", baseDis);
        emit(TriggerTiming.DISTANCE_CALC, ctx);
        return ctx.getNumeric("distance", baseDis);
    }

    @Override
    public int adjustAttackRange(Player self, int baseRange) {
        syncEquipmentSkills();
        if (!hasListenerFor(TriggerTiming.ATTACK_RANGE_CALC)) {
            return baseRange;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.ATTACK_RANGE_CALC)
                .setActor(self).setTarget(self).setNumeric("attackRange", baseRange);
        emit(TriggerTiming.ATTACK_RANGE_CALC, ctx);
        return Math.max(1, ctx.getNumeric("attackRange", baseRange));
    }

    /** 收集指定目标牌 SpellId 的转化规则（武圣/龙胆/倾国等武将转化，纯元数据不造牌）。 */
    public java.util.List<ConversionRule> queryConversionRules(Player actor, int targetSpellId, String purpose) {
        syncEquipmentSkills();
        java.util.List<ConversionRule> out = new java.util.ArrayList<>();
        if (!hasListenerFor(TriggerTiming.CARD_CONVERT)) {
            return out;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_CONVERT)
                .setActor(actor).setTarget(actor).setPurpose(purpose == null ? "play" : purpose)
                .setNumeric("convertSpellId", targetSpellId);
        emit(TriggerTiming.CARD_CONVERT, ctx);
        Object raw = ctx.get("conversionRules");
        if (raw instanceof java.util.List<?> list) {
            for (Object o : list) {
                if (o instanceof ConversionRule r && r.getTargetSpellId() == targetSpellId) {
                    out.add(r);
                }
            }
        }
        out.sort(java.util.Comparator.comparingInt(ConversionRule::getSkillId)
                .thenComparing(ConversionRule::getSkillKey));
        return out;
    }

    /** 锦囊是否无视距离限制（奇才挂 CARD_LIMIT purpose="trick_distance" 写 flag）。 */
    public boolean isTrickDistanceUnlimited(Player actor, Card card) {
        if (YinLeiSupport.isDistanceUnlimited(engine.getState(), actor)
                || YinLeiSupport.isSuitUnlimited(engine.getState(), actor, card)) {
            return true;
        }
        syncEquipmentSkills();
        if (!hasListenerFor(TriggerTiming.CARD_LIMIT)) {
            return false;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_LIMIT)
                .setActor(actor).setTarget(actor).setCard(card).setPurpose("trick_distance");
        emit(TriggerTiming.CARD_LIMIT, ctx);
        return ctx.getBoolean("unlimitedTrickDistance");
    }

    /** B2 通用本回合禁止打出【杀】标记键（仅该座位禁打出杀时使用，tm: 前缀回合末自动清理）。 */
    public static String noShaPlayKey(int seatId) {
        return "tm:b2NoShaPlay:" + seatId;
    }

    /** 武将装备防弃保护规则（默认空表：无 688 界奇才在局时零开销、零行为变化）。 */
    private final java.util.List<java.util.function.BiPredicate<Player,
            com.sgsreplica.core.sgs.model.Card>> equipDiscardGuards = new java.util.ArrayList<>();

    public boolean equipGuardListEmpty() {
        return equipDiscardGuards.isEmpty();
    }

    public void addEquipDiscardGuard(java.util.function.BiPredicate<Player, com.sgsreplica.core.sgs.model.Card> g) {
        if (g != null && !equipDiscardGuards.contains(g)) {
            equipDiscardGuards.add(g);
        }
    }

    public boolean isEquipDiscardProtected(Player holder, com.sgsreplica.core.sgs.model.Card card) {
        if (holder == null || card == null || equipDiscardGuards.isEmpty()) {
            return false;
        }
        for (java.util.function.BiPredicate<Player, com.sgsreplica.core.sgs.model.Card> g : equipDiscardGuards) {
            if (g.test(holder, card)) {
                return true;
            }
        }
        return false;
    }

    /** 禁酒规则纯查询：高顺(1461)回合内其他角色不能使用【酒】（无状态读取，零事件副作用）。 */
    public boolean isB2JiuUseBanned(Player actor) {
        return B2P02Support.isJiuUseBanned(engine.getState(), actor);
    }

    /** 打出【杀】请求候选过滤：本座位被禁打出杀时返回空表，其余原样返回。 */
    public java.util.List<com.sgsreplica.core.sgs.model.Card> filterShaPlayCandidates(int seatId,
            java.util.List<com.sgsreplica.core.sgs.model.Card> cards) {
        if (state() != null && state().getGlobalMark(noShaPlayKey(seatId)) > 0) {
            return java.util.List.of();
        }
        return cards;
    }

    private com.sgsreplica.core.sgs.model.GameState state() {
        return engine.getState();
    }

    /** 手牌禁用查询（雄乱目标不能使用/打出手牌），无标记直接 false。 */
    public boolean isHandUseBanned(int seatId) {
        return YinLeiSupport.isHandUseBanned(engine.getState(), seatId);
    }

    /** 牌级“不能被响应”查询（往烈），无标记直接 false。 */
    public boolean isResponseForbidden(Card card) {
        return YinLeiSupport.isResponseForbidden(engine.getState(), card);
    }

    /** 谦节不能被横置（仅拦截 false->true 横置），无监听不广播。 */
    public boolean isChainProhibited(Player target) {
        if (target == null || !hasListenerFor(TriggerTiming.PINDIAN_TARGET_PROHIBIT)) {
            return false;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.PINDIAN_TARGET_PROHIBIT)
                .setActor(target).setTarget(target).setPurpose("chain_prohibit")
                .setFlag("probeOnly", true);
        emit(TriggerTiming.PINDIAN_TARGET_PROHIBIT, ctx);
        return ctx.getBoolean("prohibited");
    }

    /** 拼点目标禁选（谦节），无监听不广播。 */
    public boolean isPindianTargetProhibited(Player target) {
        if (target == null || !hasListenerFor(TriggerTiming.PINDIAN_TARGET_PROHIBIT)) {
            return false;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.PINDIAN_TARGET_PROHIBIT)
                .setActor(target).setTarget(target).setPurpose("pindian_prohibit")
                .setFlag("probeOnly", true);
        emit(TriggerTiming.PINDIAN_TARGET_PROHIBIT, ctx);
        return ctx.getBoolean("prohibited");
    }

    /** 牌移出/移入游戏外挂区广播（direction=out/in），无监听直接返回。 */
    public void notifyCardOutsideChange(Player owner, int skillGroup, Card card,
                                        String direction, String reason) {
        if (owner == null || card == null || !hasListenerFor(TriggerTiming.CARD_OUTSIDE_CHANGE)) {
            return;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_OUTSIDE_CHANGE)
                .setActor(owner).setTarget(owner).setCard(card).setPurpose(reason == null ? "" : reason)
                .setNumeric("skillGroup", skillGroup)
                .setFlag("out", "out".equals(direction));
        emit(TriggerTiming.CARD_OUTSIDE_CHANGE, ctx);
    }

    /** 使用/打出的牌进入弃牌堆广播（贞良阴），无监听直接返回。 */
    public void notifyCardToDiscard(Card card, Player owner, String reason) {
        if (card == null || !hasListenerFor(TriggerTiming.CARD_TO_DISCARD)) {
            return;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.CARD_TO_DISCARD)
                .setActor(owner).setTarget(owner).setCard(card)
                .setPurpose(reason == null ? "" : reason);
        emit(TriggerTiming.CARD_TO_DISCARD, ctx);
    }

    /** 非伤害失去体力通知：走 HP_LOSE 并带 nonDamage=true 标记，不进入任何伤害钩子。 */
    public void notifyNonDamageHpLose(Player victim, int amount, String reason) {
        emit(TriggerTiming.HP_LOSE, new SkillContext(engine, TriggerTiming.HP_LOSE)
                .setTarget(victim).setActor(victim)
                .setPurpose(reason == null ? "hp_lose" : reason)
                .setFlag("nonDamage", true).setNumeric("amount", amount));
    }

    /** B2 专用：通知一批牌实际进入弃牌堆（无监听直接返回，老池零开销零副作用）。 */
    public void notifyB2DiscardBatch(java.util.List<com.sgsreplica.core.sgs.model.Card> cards,
            Player actor, String reason) {
        if (cards == null || cards.isEmpty() || !hasListenerFor(TriggerTiming.B2_CARD_TO_DISCARD_BATCH)) {
            return;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.B2_CARD_TO_DISCARD_BATCH)
                .setActor(actor).setTarget(actor).setCards(java.util.List.copyOf(cards))
                .setPurpose(reason == null ? "b2_discard" : reason);
        emit(TriggerTiming.B2_CARD_TO_DISCARD_BATCH, ctx);
    }

    /** B2 专用：计算计入弃牌阶段上限检查的手牌张数（默认=手牌总数；解术豁免非圆环点数牌）。 */
    public int queryB2HandCardsCounted(Player player) {
        if (player == null || !hasListenerFor(TriggerTiming.B2_HAND_LIMIT_COUNT)) {
            return player == null ? 0 : player.getHand().size();
        }
        int base = player.getHand().size();
        SkillContext ctx = new SkillContext(engine, TriggerTiming.B2_HAND_LIMIT_COUNT)
                .setActor(player).setTarget(player).setCards(java.util.List.copyOf(player.getHand()))
                .setPurpose("b2_hand_limit_count").setNumeric("countedHand", base);
        emit(TriggerTiming.B2_HAND_LIMIT_COUNT, ctx);
        return Math.max(0, Math.min(base, ctx.getNumeric("countedHand", base)));
    }

    /** B2 专用：使用或响应打出牌通知（解术摸牌判定用）。 */
    public void notifyB2CardUseOrPlay(Player actor, com.sgsreplica.core.sgs.model.Card card, String kind) {
        if (actor == null || card == null || !hasListenerFor(TriggerTiming.B2_CARD_USE_OR_PLAY)) {
            return;
        }
        SkillContext ctx = new SkillContext(engine, TriggerTiming.B2_CARD_USE_OR_PLAY)
                .setActor(actor).setTarget(actor).setCard(card)
                .setCards(java.util.List.of(card)).setPurpose(kind == null ? "use_or_play" : kind);
        emit(TriggerTiming.B2_CARD_USE_OR_PLAY, ctx);
    }
}
