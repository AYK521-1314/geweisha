package com.sgsreplica.core.sgs.flow;

import com.sgsreplica.core.sgs.event.EventBus;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.judge.DefaultJudgeEffect;
import com.sgsreplica.core.sgs.judge.JudgeEffect;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Deck;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.rule.TrickRules;
import com.sgsreplica.core.sgs.resolution.CardFrame;
import com.sgsreplica.core.sgs.resolution.ChainPropagateFrame;
import com.sgsreplica.core.sgs.resolution.DamageAfterFrame;
import com.sgsreplica.core.sgs.resolution.DyingFrame;
import com.sgsreplica.core.sgs.resolution.JudgeCardFrame;
import com.sgsreplica.core.sgs.resolution.JudgeRunner;
import com.sgsreplica.core.sgs.resolution.PlayerController;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.resolution.ResolutionStack;
import com.sgsreplica.core.sgs.skill.CardOffer;
import com.sgsreplica.core.sgs.skill.ConversionRule;
import com.sgsreplica.core.sgs.skill.DamageContext;
import com.sgsreplica.core.sgs.skill.EquipmentSkillFactory;
import com.sgsreplica.core.sgs.skill.ShenSkillSupport;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillEngine;
import com.sgsreplica.core.sgs.skill.TriggerTiming;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/**
 * M3-0 流程骨架引擎：对局初始化、六阶段机（含 skipPhase）、杀/闪/桃最小闭环、濒死求桃、判定挂接与身份胜负。
 *
 * <p>驱动方式：initGame 后当前处于 PREPARE（已发 PHASE_START）；每次 step() 执行“当前阶段主体”并发
 * PHASE_END，随后进入下一个未跳过的阶段并发 PHASE_START（跳过阶段发 skipped=true 的 PHASE_START/PHASE_END
 * 且不执行阶段主体）。正常一回合从 PREPARE 到下一玩家 PREPARE 恰需 6 次 step()。
 */
public final class GameEngine implements JudgeEffect.JudgeActionContext {
    private static final class PendingSha {
        private final int sourceSeatId;
        private final int targetSeatId;
        private final Card card;

        PendingSha(int sourceSeatId, int targetSeatId, Card card) {
            this.sourceSeatId = sourceSeatId;
            this.targetSeatId = targetSeatId;
            this.card = card;
        }
    }

    private final GameConfig config;
    private final JudgeEffect judgeEffect;
    private GameState state;
    private EventBus eventBus;
    private Random random;
    private boolean initialized;
    private PendingSha pendingSha;
    private int dyingSeatId = -1;
    private int dyingSourceSeatId = -1;
    private int peachCursorIndex;
    private int remainingPeachResponders;

    private final Map<Integer, PlayerController> controllers = new TreeMap<>();
    private final ResolutionStack resolutionStack = new ResolutionStack();
    private boolean stackResolutionEnabled;
    private boolean stackDriving;
    private final SkillEngine skillEngine;
    private final JudgeRunner judgeRunner = new JudgeRunner();
    private final List<DamageContext> pendingManualDamageAfter = new ArrayList<>();
    private int virtualCardSeq = 1;
    private record ExtraTurnEntry(int targetSeatId, int anchorIndex) { }
    private final Deque<ExtraTurnEntry> pendingExtraTurns = new ArrayDeque<>();
    private final Deque<Integer> extraTurnResumeStack = new ArrayDeque<>();
    private boolean inExtraTurn;
    private final List<Card> discardPhaseCardsLog = new ArrayList<>();
    /** 死亡判定致死单次保护进行中集合（防 JUDGE_REPLACE/PLAYER_DEATH 重入同一判定）。 */
    private final Set<String> directDeathJudgesRunning = Collections.newSetFromMap(new java.util.HashMap<>());
    /** 魄袭等技能请求提前结束当前出牌阶段（DISCARD 阶段照常进行）。 */
    private boolean endPlayPhaseEarlyRequested;
    private boolean extraPlayRunning;
    /** 当前对局登记过 1~N 张多材料转化规则的目标 SpellId（避免无关时机空转 queryConversionRules 广播）。 */
    private final Set<Integer> multiMaterialConvertTargets = Collections.newSetFromMap(new java.util.HashMap<>());

    public GameEngine(GameConfig config) {
        this(config, new DefaultJudgeEffect());
    }

    public GameEngine(GameConfig config, JudgeEffect judgeEffect) {
        this.config = config;
        this.judgeEffect = judgeEffect == null ? new DefaultJudgeEffect() : judgeEffect;
        this.skillEngine = new SkillEngine(this);
    }

    public SkillEngine getSkillEngine() {
        return skillEngine;
    }

    public GameConfig getConfig() {
        return config;
    }

    public JudgeRunner getJudgeRunner() {
        return judgeRunner;
    }

    /** 对局初始化：分配身份（种子洗牌）、发初始手牌、设置主公体力加成并进入首回合 PREPARE。 */
    public void initGame(List<Hero> heroes, List<Card> deckCards) {
        if (heroes == null || heroes.size() != config.getPlayerCount()) {
            throw new IllegalArgumentException("武将数量必须等于配置人数: " + config.getPlayerCount());
        }
        int needed = config.getPlayerCount() * config.getInitialHandSize();
        if (deckCards == null || deckCards.size() < needed) {
            throw new IllegalArgumentException("初始牌堆牌数不足，至少需要 " + needed);
        }
        random = new Random(config.getSeed());
        List<Player> players = new ArrayList<>();
        List<Identity> identities = new ArrayList<>(config.getIdentityPreset());
        Collections.shuffle(identities, random);
        for (int i = 0; i < heroes.size(); i++) {
            Hero hero = heroes.get(i);
            int maxHp = hero.getHpLimit();
            players.add(new Player(i + 1, i + 1, hero, maxHp));
        }
        Deck deck = new Deck(deckCards);
        deck.shuffle(random);
        state = new GameState(players, deck);
        eventBus = new EventBus(state);
        skillEngine.reset();
        skillEngine.attachToState(state);
        virtualCardSeq = 1;
        pendingManualDamageAfter.clear();
        pendingExtraTurns.clear();
        extraTurnResumeStack.clear();
        inExtraTurn = false;
        discardPhaseCardsLog.clear();
        directDeathJudgesRunning.clear();
        endPlayPhaseEarlyRequested = false;
        extraPlayRunning = false;
        multiMaterialConvertTargets.clear();
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            p.setIdentity(identities.get(i));
            int maxHp = p.getIdentity() == Identity.LORD ? p.getHero().getHpLimit() + config.getLordHpBonus()
                    : p.getHero().getHpLimit();
            p.setMaxHp(maxHp);
            int initHp = p.getHero().getInitialHp();
            p.setHp(initHp > 0 ? Math.min(maxHp, initHp + (maxHp - p.getHero().getHpLimit())) : maxHp);
        }
        for (int roundIdx = 0; roundIdx < config.getInitialHandSize(); roundIdx++) {
            for (Player p : players) {
                p.getHand().addAll(deck.draw(1));
            }
        }
        state.setCurrentPlayerIndex(0);
        state.setRound(1);
        state.setPhase(Phase.PREPARE);
        initialized = true;
        pendingSha = null;
        dyingSeatId = -1;
        eventBus.publish(new GameEvent(EventType.GAME_INIT, state.getCurrentPlayer().getSeatId(), 0, null,
                players.size(), Map.of("seed", String.valueOf(config.getSeed()))));
        // 纯扫描门控：无对应武将监听时绝不 emit、绝不 syncGeneralSkills，保证旧池 traceHash 不变
        if (skillEngine.hasGeneralSkillListenerFor(state, TriggerTiming.INITIAL_DEAL)) {
            for (Player p : players) {
                skillEngine.emit(TriggerTiming.INITIAL_DEAL, new SkillContext(this, TriggerTiming.INITIAL_DEAL)
                        .setActor(p).setTarget(p).setPurpose("initial_deal"));
            }
        }
        if (skillEngine.hasGeneralSkillListenerFor(state, TriggerTiming.GAME_START)) {
            Player first = state.getCurrentPlayer();
            skillEngine.emit(TriggerTiming.GAME_START, new SkillContext(this, TriggerTiming.GAME_START)
                    .setActor(first).setTarget(first).setPurpose("game_start"));
        }
        beginTurnFlagsAndEvents(state.getCurrentPlayer());
    }

    private void beginTurnFlagsAndEvents(Player player) {
        player.getTurnFlags().onTurnStart();
        eventBus.publish(GameEvent.of(EventType.TURN_START, player.getSeatId()));
        eventBus.publish(phaseEvent(EventType.PHASE_START, Phase.PREPARE, false));
        skillEngine.onTurnStarted(player);
    }

    private GameEvent phaseEvent(EventType type, Phase phase, boolean skipped) {
        int seat = state.getCurrentPlayer().getSeatId();
        return new GameEvent(type, seat, 0, null, 0,
                Map.of("phase", phase.name(), "skipped", String.valueOf(skipped)));
    }

    /**
     * 推进当前阶段：执行当前阶段主体 -> PHASE_END -> 进入下一个未跳过阶段（发 PHASE_START）。
     */
    public Phase step() {
        ensureRunning();
        if (!resolutionStack.isEmpty()) {
            drainResolutionStack();
        }
        ensureNoPendingResolution();
        Player current = state.getCurrentPlayer();
        if (current.isDead()) {
            return rotateAfterCurrentPlayerDeath(current, state.getPhase());
        }
        if (current.isFaceDown()) {
            return stepFaceDownSkippedTurn(current);
        }
        Phase currentPhase = state.getPhase();
        int handLimit = getHandLimit(current);
        int countedHandCards = countHandCardsForLimit(current);
        if (currentPhase == Phase.DISCARD && !current.getTurnFlags().isPhaseSkipped(Phase.DISCARD)
                && countedHandCards > handLimit) {
            throw new IllegalStateException("弃牌阶段手牌数(" + current.getHand().size() + ")超过手牌上限("
                    + handLimit + ")，请先调用 discard");
        }
        runPhaseBody(current, currentPhase);
        if (!resolutionStack.isEmpty()) {
            drainResolutionStack();
        }
        if (state.isGameOver() || isDying()) {
            return state.getPhase();
        }
        if (current.isDead()) {
            return rotateAfterCurrentPlayerDeath(current, currentPhase);
        }
        eventBus.publish(phaseEvent(EventType.PHASE_END, currentPhase, false));
        skillEngine.emit(TriggerTiming.PHASE_END, new SkillContext(this, TriggerTiming.PHASE_END)
                .setActor(current).setTarget(current).setPhase(currentPhase)
                .setCards(currentPhase == Phase.DISCARD ? List.copyOf(discardPhaseCardsLog) : List.of()));
        discardPhaseCardsLog.clear();
        if (currentPhase == Phase.PLAY) {
            com.sgsreplica.core.sgs.skill.YinLeiSupport.clearPhaseRestrictions(state);
        }

        if (currentPhase == Phase.END) {
            eventBus.publish(GameEvent.of(EventType.TURN_END, current.getSeatId()));
            skillEngine.emit(TriggerTiming.TURN_END, new SkillContext(this, TriggerTiming.TURN_END)
                    .setActor(current).setTarget(current));
            skillEngine.onTurnEnded(current);
            if (!advanceCurrentPlayerForNextTurn(state.getCurrentPlayerIndex())) {
                return state.getPhase();
            }
        }

        Phase nextPhase = nextPhase(currentPhase);
        while (true) {
            state.setPhase(nextPhase);
            String skipCause = current.getTurnFlags().getSkipCause(nextPhase);
            boolean skipped = current.getTurnFlags().consumeSkip(nextPhase);
            if (!skipped && nextPhase == Phase.DISCARD) {
                SkillContext discHook = new SkillContext(this, TriggerTiming.PHASE_DISCARD_SKIP)
                        .setActor(current).setTarget(current).setPhase(nextPhase);
                skillEngine.emit(TriggerTiming.PHASE_DISCARD_SKIP, discHook);
                skipped = discHook.getBoolean("skipPhase");
                if (skipped) {
                    skipCause = discHook.getString("skipCause", "SKILL");
                }
            }
            eventBus.publish(phaseEvent(EventType.PHASE_START, nextPhase, skipped));
            if (!skipped) {
                skillEngine.onPhaseStarted(current, nextPhase);
                SkillContext psHook = new SkillContext(this, TriggerTiming.PHASE_START)
                        .setActor(current).setTarget(current).setPhase(nextPhase);
                skillEngine.emit(TriggerTiming.PHASE_START, psHook);
                if (psHook.getBoolean("skipPhase")) {
                    skipped = true;
                    skipCause = psHook.getString("skipCause", "SKILL");
                }
            }
            if (!skipped) {
                break;
            }
            eventBus.publish(phaseEvent(EventType.PHASE_END, nextPhase, true));
            skillEngine.emit(TriggerTiming.PHASE_SKIPPED, new SkillContext(this, TriggerTiming.PHASE_SKIPPED)
                    .setActor(current).setTarget(current).setPhase(nextPhase).setPurpose(skipCause)
                    .setFlag("skipped", true));
            nextPhase = nextPhase(nextPhase);
        }
        return state.getPhase();
    }

    /** 统一推进到下一回合：优先消费放权等额外回合队列，否则从续接锚点或原索引正常推进。 */
    private boolean advanceCurrentPlayerForNextTurn(int fallbackOldIdx) {
        Integer extraTargetIdx = null;
        while (!pendingExtraTurns.isEmpty()) {
            ExtraTurnEntry entry = pendingExtraTurns.pollFirst();
            Player t = state.getSeatById(entry.targetSeatId());
            if (t != null && !t.isDead()) {
                extraTurnResumeStack.addLast(entry.anchorIndex() >= 0 ? entry.anchorIndex() : fallbackOldIdx);
                inExtraTurn = true;
                extraTargetIdx = state.getSeats().indexOf(t);
                break;
            }
        }
        if (extraTargetIdx != null) {
            state.setCurrentPlayerIndex(extraTargetIdx);
        } else {
            int baseIdx = fallbackOldIdx;
            if (!extraTurnResumeStack.isEmpty()) {
                baseIdx = extraTurnResumeStack.removeLast();
                inExtraTurn = !extraTurnResumeStack.isEmpty();
            }
            int nextIdx = state.nextAliveIndexFrom((baseIdx + 1) % state.getSeats().size());
            if (nextIdx < 0) {
                syncExtraTurnTrace();
                return false;
            }
            if (nextIdx <= baseIdx) {
                state.setRound(state.getRound() + 1);
            }
            state.setCurrentPlayerIndex(nextIdx);
        }
        syncExtraTurnTrace();
        Player nextPlayer = state.getCurrentPlayer();
        nextPlayer.getTurnFlags().onTurnStart();
        nextPlayer.clearTurnUsedCardStats();
        eventBus.publish(GameEvent.of(EventType.TURN_START, nextPlayer.getSeatId()));
        skillEngine.onTurnStarted(nextPlayer);
        return true;
    }

    /** 登记额外回合（放权）：anchorIndex 为正常顺序锚点（放权者回合索引），额外回合结束后回到其下家。 */
    public void scheduleExtraTurn(int targetSeatId, int anchorIndex) {
        if (state == null || state.isGameOver()) {
            return;
        }
        pendingExtraTurns.addLast(new ExtraTurnEntry(targetSeatId, anchorIndex));
        syncExtraTurnTrace();
        eventBus.publish(new GameEvent(EventType.CARD_REORDER, anchorIndex, targetSeatId, null, 1,
                Map.of("action", "extra_turn_schedule", "targetSeat", String.valueOf(targetSeatId))));
    }

    private void syncExtraTurnTrace() {
        if (state == null) {
            return;
        }
        for (String key : new ArrayList<>(state.getGlobalMarks().keySet())) {
            if (key.startsWith("et")) {
                state.setGlobalMark(key, 0);
            }
        }
        if (inExtraTurn) {
            state.setGlobalMark("etAct", state.getCurrentPlayer().getSeatId());
            state.setGlobalMark("etDepth", extraTurnResumeStack.size());
        }
        int idx = 0;
        for (ExtraTurnEntry e : pendingExtraTurns) {
            state.setGlobalMark("etQ" + idx, e.targetSeatId());
            idx++;
        }
    }

    /** 玩家手牌上限：默认体力，经 SkillEngine CARD_LIMIT(hand_limit) 修正（血裔、不屈等）。 */
    public int getHandLimit(Player player) {
        return player == null ? 0 : skillEngine.queryHandLimit(player, player.getHp());
    }

    /** B2 专用：计入手牌上限的手牌张数（无解术监听时与 hand.size() 完全一致）。 */
    public int countHandCardsForLimit(Player player) {
        return player == null ? 0 : skillEngine.queryB2HandCardsCounted(player);
    }

    public com.sgsreplica.core.sgs.model.Suit effectiveSuitOf(Player owner, Card card) {
        return skillEngine.effectiveSuitOf(owner, card);
    }

    /** 翻转武将牌朝向并广播翻面事件与 PLAYER_FLIP 技能钩子（供据守翻面、神速翻面、复原等调用）。 */
    public void flipPlayer(Player target, String reason) {
        if (target == null) {
            return;
        }
        target.setFaceDown(!target.isFaceDown());
        target.incFlipCount();
        eventBus.publish(new GameEvent(EventType.PLAYER_FLIP, target.getSeatId(), target.getSeatId(), null,
                target.getFlipCount(), Map.of("faceDown", String.valueOf(target.isFaceDown()),
                        "reason", reason == null ? "flip" : reason)));
        skillEngine.emit(TriggerTiming.PLAYER_FLIP, new SkillContext(this, TriggerTiming.PLAYER_FLIP)
                .setActor(target).setTarget(target).setPurpose(reason == null ? "flip" : reason)
                .setFlag("toFront", !target.isFaceDown()));
    }

    /**
     * 翻面整回合跳过（拍板③）：判定/摸牌/出牌/弃牌全跳，判定区延时锦囊不判定不移动，
     * 不触发被跳过玩家的任何回合阶段技能；仅记录各阶段 skipped 事件，在该回合结束时翻回正面并切至下一存活座位。
     */
    private Phase stepFaceDownSkippedTurn(Player current) {
        Phase startPhase = state.getPhase();
        for (Phase ph : Phase.values()) {
            eventBus.publish(phaseEvent(EventType.PHASE_START, ph, true));
            eventBus.publish(phaseEvent(EventType.PHASE_END, ph, true));
        }
        // 在该被跳过回合结束时翻回正面（恢复朝向并触发翻面监听如解围，不触发回合阶段技能）
        flipPlayer(current, "skip_turn_end_flip_back");
        eventBus.publish(GameEvent.of(EventType.TURN_END, current.getSeatId()));
        skillEngine.onTurnEnded(current);
        eventBus.publish(new GameEvent(EventType.CARD_REORDER, current.getSeatId(), 0, null,
                state.getDrawPile().size(), Map.of("skipTurnDrawSize", String.valueOf(state.getDrawPile().size()),
                        "discardSize", String.valueOf(state.getDiscardPile().size()),
                        "fromPhase", startPhase.name())));
        if (!advanceCurrentPlayerForNextTurn(state.getCurrentPlayerIndex())) {
            return state.getPhase();
        }
        Player nextPlayer = state.getCurrentPlayer();
        Phase nextPhase = nextPhase(Phase.END);
        state.setPhase(nextPhase);
        boolean skipped = nextPlayer.getTurnFlags().consumeSkip(nextPhase);
        eventBus.publish(phaseEvent(EventType.PHASE_START, nextPhase, skipped));
        if (!skipped) {
            skillEngine.onPhaseStarted(nextPlayer, nextPhase);
        }
        return state.getPhase();
    }

    /** 拼点结果：winnerSeatId 为胜方座位，平点 winnerSeatId=-1 且 draw=true。 */
    public record PindianOutcome(int winnerSeatId, boolean draw, Card initiatorCard, Card targetCard) {
    }

    /** 通用拼点底座：双方各选 1 张手牌同时亮出比点数（K 最大 A 最小，平点发起者未赢），两牌入弃牌堆。 */
    public PindianOutcome runPindian(Player initiator, Player target, String purpose) {
        if (initiator == null || target == null || initiator.isDead() || target.isDead()
                || initiator.getHand().isEmpty() || target.getHand().isEmpty()) {
            throw new IllegalStateException("拼点双方必须存活且各有至少 1 张手牌");
        }
        if (skillEngine.isPindianTargetProhibited(target)) {
            throw new IllegalStateException("拼点目标处于禁止状态（谦节）");
        }
        Card c1 = choosePindianCard(initiator, target, purpose, "initiator");
        Card c2 = choosePindianCard(target, initiator, purpose, "target");
        initiator.getHand().remove(c1);
        target.getHand().remove(c2);
        skillEngine.notifyCardLost(initiator, List.of(c1), "pindian");
        skillEngine.notifyCardLost(target, List.of(c2), "pindian");
        eventBus.publish(new GameEvent(EventType.CARD_REVEAL, initiator.getSeatId(), target.getSeatId(), c1,
            c1.getNumber(),
                Map.of("purpose", "pindian")));
        eventBus.publish(new GameEvent(EventType.CARD_REVEAL, target.getSeatId(), initiator.getSeatId(), c2,
            c2.getNumber(),
                Map.of("purpose", "pindian")));
        int p1Point = c1.getNumber();
        if (skillEngine.hasListenerFor(TriggerTiming.B2_PINDIAN_REVEAL)) {
            SkillContext pdCtx = new SkillContext(this, TriggerTiming.B2_PINDIAN_REVEAL)
                    .setActor(initiator).setTarget(initiator).setCard(c1).setCards(List.of(c1, c2))
                    .setPurpose(purpose == null ? "pindian" : purpose)
                    .setNumeric("initiatorPoint", p1Point).setNumeric("b2GainHighestUid", -1);
            skillEngine.emit(TriggerTiming.B2_PINDIAN_REVEAL, pdCtx);
            p1Point = pdCtx.getNumeric("initiatorPoint", p1Point);
            int gainUid = pdCtx.getNumeric("b2GainHighestUid", -1);
            if (gainUid >= 0) {
                for (Card cand : List.of(c1, c2)) {
                    if (cand.getUid() == gainUid
                            && initiator.getHand().stream().noneMatch(h -> h.getUid() == cand.getUid())) {
                        initiator.getHand().add(cand);
                    }
                }
            }
        }
        boolean draw = p1Point == c2.getNumber();
        Player winner = draw ? null : (p1Point > c2.getNumber() ? initiator : target);
        int winnerSeat = winner != null ? winner.getSeatId() : -1;
        eventBus.publish(new GameEvent(EventType.PINDIAN, initiator.getSeatId(), target.getSeatId(), c1, 1,
                Map.of("purpose", purpose == null ? "pindian" : purpose,
                        "initiatorCardUid", String.valueOf(c1.getUid()),
                        "targetCardUid", String.valueOf(c2.getUid()),
                        "initiatorPoint", String.valueOf(c1.getNumber()),
                        "targetPoint", String.valueOf(c2.getNumber()),
                        "winnerSeat", String.valueOf(winnerSeat))));
        if (!state.getDiscardPile().contains(c1) && !initiator.getHand().contains(c1)) {
            state.getDiscardPile().add(c1);
        }
        if (!state.getDiscardPile().contains(c2) && !initiator.getHand().contains(c2)
                && !target.getHand().contains(c2)) {
            state.getDiscardPile().add(c2);
        }
        List<Card> pdDiscarded = new ArrayList<>();
        if (state.getDiscardPile().contains(c1)) {
            pdDiscarded.add(c1);
        }
        if (state.getDiscardPile().contains(c2)) {
            pdDiscarded.add(c2);
        }
        skillEngine.notifyB2DiscardBatch(pdDiscarded, initiator, "pindian");
        if (skillEngine.hasListenerFor(TriggerTiming.B2_PINDIAN_RESULT)) {
            skillEngine.emit(TriggerTiming.B2_PINDIAN_RESULT,
                    new SkillContext(this, TriggerTiming.B2_PINDIAN_RESULT)
                            .setActor(initiator).setTarget(target).setCard(c1).setCards(List.of(c1, c2))
                            .setPurpose(purpose == null ? "pindian" : purpose)
                            .setNumeric("winnerSeatId", winnerSeat));
        }
        return new PindianOutcome(winnerSeat, draw, c1, c2);
    }

    private Card choosePindianCard(Player chooser, Player opponent, String purpose, String side) {
        Request req = Request.of(RequestType.CHOOSE_CARDS, chooser.getSeatId(), chooser.getSeatId(),
                opponent.getSeatId(), List.copyOf(chooser.getHand()), 1, 1,
                Map.of("purpose", "pindian_card", "pindianKind", purpose == null ? "pindian" : purpose, "side",
                        side));
        RequestDecision d = askController(chooser.getSeatId(), req);
        if (d != null && !d.getSelectedCardUids().isEmpty()) {
            Integer uid = d.getSelectedCardUids().get(0);
            for (Card c : chooser.getHand()) {
                if (c.getUid() == uid) {
                    return c;
                }
            }
        }
        return chooser.getHand().get(0);
    }

    /** 技能视为使用的虚拟无距离杀（神速等）：走完整 CardFrame 响应链，不消耗 shaUsed 杀配额、无实体材料入弃牌。 */
    public void playExtraVirtualSha(List<Integer> targetSeatIds, String skillKey) {
        if (state == null || state.isGameOver()) {
            return;
        }
        Player actor = state.getCurrentPlayer();
        if (!resolutionStack.isEmpty()) {
            drainResolutionStack();
        }
        List<Integer> raw = targetSeatIds == null ? List.of() : targetSeatIds;
        if (raw.size() != 1) {
            throw new IllegalArgumentException("技能虚拟杀须指定 1 名目标");
        }
        Player t = checkAliveSeat(raw.get(0), "虚拟杀目标");
        if (t.getSeatId() == actor.getSeatId()) {
            throw new IllegalArgumentException("杀不能对自己使用");
        }
        Card probe = new Card(0, 0, Card.SPELL_SHA, "杀", com.sgsreplica.core.sgs.model.Suit.CLUB, 0);
        if (isTargetProhibited(actor, t, probe)) {
            throw new IllegalStateException("目标禁止成为该杀目标: " + t.getSeatId());
        }
        Card vSha = new Card(-880000 - (virtualCardSeq++), 0, Card.SPELL_SHA, "杀",
            com.sgsreplica.core.sgs.model.Suit.CLUB, 0);
        int bonus = actor.getTurnFlags().consumeShaDamageBonus();
        actor.getTurnFlags().setShaUsedOrPlayed(true);
        eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(), t.getSeatId(), vSha, 1,
                Map.of("skill", skillKey == null ? "" : skillKey, "noCount", "true")));
        eventBus.publish(new GameEvent(EventType.CARD_TARGETED, actor.getSeatId(), t.getSeatId(), vSha, 0, Map.of()));
        resolutionStack.push(new CardFrame(vSha, actor.getSeatId(), List.of(t.getSeatId()), bonus, -1, List.of()));
        drainResolutionStack();
    }

    public boolean runDeclaredPlayGuards(Player actor, Card mainCard, List<Card> materials, String stage) {
        return skillEngine.runDeclaredPlayGuards(this, actor, mainCard, materials, stage);
    }

    /** 强制将一张牌清理视图后放入弃牌堆（已不在手牌/装备时），供作废牌与技能代价统一去向。 */
    public void discardCardDirect(Card card, String tag) {
        if (card == null || state == null) {
            return;
        }
        for (Player p : state.getSeats()) {
            p.getHand().remove(card);
        }
        card.clearConvertView();
        if (!state.getDiscardPile().contains(card)) {
            state.getDiscardPile().add(card);
        }
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, state.getCurrentPlayer().getSeatId(), 0, card, 1,
                Map.of("action", tag == null ? "skill_discard" : tag)));
        skillEngine.notifyB2DiscardBatch(List.of(card), state.getCurrentPlayer(), tag == null ? "skill_discard" : tag);
    }

    /** 周泰不屈等专用：从摸牌堆顶取 1 张实体牌（自动走既有耗尽重洗，不发摸牌事件不触发英姿 DRAW_BUFFER）。 */
    public Card drawTopCardRaw() {
        ensureDeckDrawable(1);
        return state.getDrawPile().size() > 0 ? state.getDrawPile().draw(1).get(0) : null;
    }

    /** 抽入玩家手牌并通知 CARD_LOST/GAINED 语义的技能产牌（不触发摸牌阶段 DRAW_BUFFER）。 */
    public void putCardsToHandFromDeck(Player target, int count) {
        if (target == null || target.isDead() || count <= 0) {
            return;
        }
        ensureDeckDrawable(count);
        int n = Math.min(count, state.getDrawPile().size());
        List<Card> cards = state.getDrawPile().draw(n);
        target.getHand().addAll(cards);
        for (Card c : cards) {
            eventBus.publish(new GameEvent(EventType.CARD_DRAW, target.getSeatId(), target.getSeatId(), c, 1,
            Map.of()));
        }
    }

    /** 结束阶段据守使用手牌装备等：复用 playCard 装备分支同一装备替换/绑定/事件顺序。 */
    public boolean equipFromHandDirect(Player owner, Card card, String reason) {
        if (owner == null || card == null || !owner.getHand().contains(card)) {
            return false;
        }
        EquipSlot equipSlot = card.equipSlotOrNull();
        if (equipSlot == null || owner.isEquipSlotAbolished(equipSlot)) {
            return false;
        }
        owner.getHand().remove(card);
        removeEquipment(owner, equipSlot, "replace", EquipDest.DISCARD, null);
        Equipment prev = owner.equip(TrickRules.toEquipment(card)).orElse(null);
        if (prev != null) {
            state.getDiscardPile().add(prev.getCard());
        }
        skillEngine.syncEquipmentSkills();
        skillEngine.notifyCardLost(owner, List.of(card), reason == null ? "equip" : reason);
        eventBus.publish(new GameEvent(EventType.CARD_USE, owner.getSeatId(), owner.getSeatId(), card, 1,
                Map.of("kind", "equip")));
        eventBus.publish(new GameEvent(EventType.EQUIP_CHANGE, owner.getSeatId(), owner.getSeatId(), card, 0,
                Map.of("slot", equipSlot.name(), "action", reason == null ? "equip" : reason)));
        return true;
    }

    /** 弃置指定角色手牌并标记由他人操作（奋激判定来源）。 */
    public boolean discardHandCardBy(Player owner, Card card, Player byPlayer, String reason) {
        if (owner == null || card == null || !owner.getHand().contains(card)) {
            return false;
        }
        owner.getHand().remove(card);
        state.getDiscardPile().add(card);
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, byPlayer != null ? byPlayer.getSeatId() :
                owner.getSeatId(),
                owner.getSeatId(), card, 1, Map.of("action", reason == null ? "discard" : reason)));
        skillEngine.notifyCardLost(owner, List.of(card), reason == null ? "discard" : reason, true, byPlayer);
        skillEngine.notifyB2DiscardBatch(List.of(card), owner, reason == null ? "discard" : reason);
        return true;
    }

    /** 移动场上一张装备牌到另一角色的空装备槽（禁止交换/替换）：返回是否移动成功。 */
    public boolean moveEquipmentCard(Player from, Player to, Card card, String reason) {
        if (from == null || to == null || card == null || from.getSeatId() == to.getSeatId() || to.isDead()) {
            return false;
        }
        EquipSlot slot = slotOfEquippedCard(from, card);
        if (slot == null || to.getEquipment(slot).isPresent() || to.isEquipSlotAbolished(slot)) {
            return false;
        }
        Equipment oldEq = from.getEquipment(slot).orElse(null);
        removeEquipment(from, slot, reason == null ? "move" : reason, EquipDest.DETACHED, to);
        Equipment eq = oldEq != null ? new Equipment(card, slot, oldEq.getAttackRange(),
                oldEq.getAttackDistance(), oldEq.getDefenseDistance()) : new Equipment(card, slot, 0, 0, 0);
        to.equip(eq);
        card.clearConvertView();
        skillEngine.syncEquipmentSkills();
        eventBus.publish(new GameEvent(EventType.EQUIP_CHANGE, to.getSeatId(), from.getSeatId(), card, 0,
                Map.of("action", "move_equip", "fromSeat", String.valueOf(from.getSeatId()),
                        "slot", slot.name())));
        return true;
    }

    /** 移动判定区延时锦囊到另一角色判定区（目标无同名延时牌且不判本次）。 */
    public boolean moveJudgeCard(Player from, Player to, Card card, String reason) {
        if (from == null || to == null || card == null || !from.getJudgeArea().contains(card)
                || to.isDead() || to.isJudgeZoneAbolished() || !card.isDelayedTrick()) {
            return false;
        }
        boolean dup = to.getJudgeArea().stream().anyMatch(c -> c.getSpellId() == card.getSpellId());
        if (dup) {
            return false;
        }
        from.getJudgeArea().remove(card);
        to.getJudgeArea().add(card);
        eventBus.publish(new GameEvent(EventType.JUDGE_CARD_TRANSFER, from.getSeatId(), to.getSeatId(), card, 1,
                Map.of("action", reason == null ? "move_judge" : reason, "toSeatId", String.valueOf(to.getSeatId(
                        )))));
        return true;
    }

    /** 主公技请求总线（如黄天由其他群势力角色出牌阶段请求）：走 LORD_SKILL 钩子返回是否处理成功。 */
    public boolean triggerLordSkillAction(Player actor, String purpose) {
        if (actor == null || state == null || state.isGameOver()) {
            return false;
        }
        SkillContext ctx = new SkillContext(this, TriggerTiming.LORD_SKILL)
                .setActor(actor).setTarget(actor).setPurpose(purpose == null ? "lord_action" : purpose);
        skillEngine.emit(TriggerTiming.LORD_SKILL, ctx);
        return ctx.getBoolean("handled");
    }

    /** 牌堆真实总数（摸牌堆 + 弃牌堆 + 所有玩家手牌/装备/判定/武将牌上牌），供牌堆计数与闭环核对。 */
    public int totalPhysicalCardsInZones() {
        int n = state.getDrawPile().size() + state.getDiscardPile().size();
        for (Player p : state.getSeats()) {
            n += p.getHand().size() + p.getJudgeArea().size() + p.getOutsideCards().size();
            for (EquipSlot s : EquipSlot.values()) {
                if (p.getEquipment(s).isPresent()) {
                    n++;
                }
            }
        }
        return n;
    }

    /** 当前回合角色在回合内死亡（非全局胜负结束）：结束当前阶段与回合，直接轮到下一存活座位。 */
    private Phase rotateAfterCurrentPlayerDeath(Player deadCurrent, Phase endedPhase) {
        eventBus.publish(phaseEvent(EventType.PHASE_END, endedPhase, false));
        eventBus.publish(GameEvent.of(EventType.TURN_END, deadCurrent.getSeatId()));
        skillEngine.emit(TriggerTiming.TURN_END, new SkillContext(this, TriggerTiming.TURN_END)
                .setActor(deadCurrent).setTarget(deadCurrent));
        skillEngine.onTurnEnded(deadCurrent);
        if (!advanceCurrentPlayerForNextTurn(state.getCurrentPlayerIndex())) {
            return state.getPhase();
        }
        Player nextPlayer = state.getCurrentPlayer();
        Phase nextPhase = nextPhase(Phase.END);
        state.setPhase(nextPhase);
        nextPlayer.getTurnFlags().consumeSkip(nextPhase);
        eventBus.publish(phaseEvent(EventType.PHASE_START, nextPhase, false));
        skillEngine.onPhaseStarted(nextPlayer, nextPhase);
        return state.getPhase();
    }

    private void runPhaseBody(Player player, Phase phase) {
        switch (phase) {
            case JUDGE -> {
                if (stackResolutionEnabled) {
                    List<Card> pending = new ArrayList<>(player.getJudgeArea());
                    // 依官方后进先出：判定区末尾为最后放入者；正序压栈使末尾者位于栈顶先判定
                    for (int i = 0; i < pending.size(); i++) {
                        resolutionStack.push(new JudgeCardFrame(player.getSeatId(), pending.get(i)));
                    }
                } else {
                    processJudgeArea(player);
                }
            }
            case DRAW -> {
                SkillContext drawStart = new SkillContext(this, TriggerTiming.PHASE_DRAW_START)
                        .setActor(player).setTarget(player).setPhase(Phase.DRAW);
                skillEngine.emit(TriggerTiming.PHASE_DRAW_START, drawStart);
                if (!drawStart.getBoolean("skipDraw")) {
                    drawCards(player, config.getDrawCount());
                }
            }
            default -> {
                // PREPARE / PLAY / DISCARD / END 在 M3-0 无自动阶段主体，由外部 API 驱动或后续技能挂接。
            }
        }
    }

    private static Phase nextPhase(Phase p) {
        Phase[] all = Phase.values();
        return all[(p.ordinal() + 1) % all.length];
    }

    /** 判定阶段主体：逐张处理当前玩家 judgeArea 中的延时锦囊，触发完整 JUDGE_* 事件链。 */
    public void processJudgeArea(Player player) {
        List<Card> pending = new ArrayList<>(player.getJudgeArea());
        // 依官方后进先出：从判定区末尾（最后放入）向前依次判定
        for (int i = pending.size() - 1; i >= 0; i--) {
            Card judgeCard = pending.get(i);
            if (state.isGameOver() || isDying()) {
                break;
            }
            player.getJudgeArea().remove(judgeCard);
            eventBus.publish(new GameEvent(EventType.JUDGE_BEFORE, player.getSeatId(), 0, judgeCard, 0, Map.of()));
            Card flipped = drawOneForJudge();
            eventBus.publish(new GameEvent(EventType.JUDGE_FLIP, player.getSeatId(), 0, flipped, 0, Map.of()));
            state.getDiscardPile().add(judgeCard);
            state.getDiscardPile().add(flipped);
            boolean success = judgeEffect.isSuccess(judgeCard, flipped, player);
            eventBus.publish(new GameEvent(EventType.JUDGE_AFTER, player.getSeatId(), 0, judgeCard,
                    success ? 1 : 0, Map.of("result", String.valueOf(success))));
            judgeEffect.applyEffect(this, player, judgeCard, success);
            judgeCard.clearConvertView();
        }
    }

    private Card drawOneForJudge() {
        ensureDeckDrawable(1);
        return state.getDrawPile().draw(1).get(0);
    }

    private void ensureDeckDrawable(int count) {
        if (state.getDrawPile().size() >= count) {
            return;
        }
        if (!state.getDiscardPile().isEmpty()) {
            state.getDrawPile().addBottomAll(new ArrayList<>(state.getDiscardPile()));
            state.getDiscardPile().clear();
            state.getDrawPile().shuffle(random);
            skillEngine.notifyDeckShuffled();
        }
    }

    /** 摸牌（含弃牌堆洗回重抽），发布 CARD_DRAW。 */
    public List<Card> drawCards(Player player, int count) {
        SkillContext drawCtx = new SkillContext(this, TriggerTiming.DRAW_BUFFER)
                .setActor(player).setTarget(player).setNumeric("count", count);
        skillEngine.emit(TriggerTiming.DRAW_BUFFER, drawCtx);
        int effectiveCount = Math.max(0, drawCtx.getNumeric("count", count));
        ensureDeckDrawable(effectiveCount);
        int actual = Math.min(effectiveCount, state.getDrawPile().size());
        List<Card> drawn = drawCtx.getBoolean("drawFromBottom")
                ? state.getDrawPile().drawBottom(actual) : state.getDrawPile().draw(actual);
        player.getHand().addAll(drawn);
        eventBus.publish(new GameEvent(EventType.CARD_DRAW, player.getSeatId(), 0,
                drawn.isEmpty() ? null : drawn.get(0), actual, Map.of("requested", String.valueOf(effectiveCount))));
        skillEngine.notifyCardGained(player, drawn, "draw");
        return drawn;
    }

    /** 使用杀（出牌阶段最小闭环第一步）：依官方规则更正按 dis<=range 校验范围并挂起等待闪响应。 */
    public void useSha(int targetSeatId) {
        if (skillEngine.isHandUseBanned(state.getCurrentPlayer().getSeatId())) {
            throw new IllegalStateException("当前角色手牌被禁止使用");
        }
        ensureCanPlayCard();
        Player actor = state.getCurrentPlayer();
        Card shaPreview = findCard(actor.getHand(), "sha");
        int limit = skillEngine.queryShaLimit(actor, shaPreview, config.getDefaultShaLimit());
        if (actor.getTurnFlags().getShaUsed() >= limit) {
            throw new IllegalStateException("本回合出杀次数已达上限: " + limit);
        }
        Player target = state.getSeatById(targetSeatId);
        if (target == null || target.isDead() || target.getSeatId() == actor.getSeatId()) {
            throw new IllegalArgumentException("杀的目标座位非法或已死亡: " + targetSeatId);
        }
        if (!DistanceRules.isInAttackRange(state, actor, target, true)) {
            throw new IllegalStateException("目标不在攻击范围内（R08 攻击范围不小于距离）：需 dis <= range");
        }
        Card sha = findCard(actor.getHand(), "sha");
        if (sha == null) {
            throw new IllegalStateException("手牌中没有杀");
        }
        actor.getHand().remove(sha);
        actor.getTurnFlags().setShaUsed(actor.getTurnFlags().getShaUsed() + 1);
        actor.getTurnFlags().setShaUsedOrPlayed(true);
        pendingSha = new PendingSha(actor.getSeatId(), targetSeatId, sha);
        eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(), targetSeatId, sha, 1, Map.of()));
        eventBus.publish(new GameEvent(EventType.CARD_TARGETED, actor.getSeatId(), targetSeatId, sha, 0, Map.of()));
    }

    /** 杀目标打出闪响应：消耗目标一张闪，杀与闪均入弃牌堆，不造成伤害。 */
    public void respondShan() {
        ensurePendingSha();
        Player target = state.getSeatById(pendingSha.targetSeatId);
        Card shan = findCard(target.getHand(), "shan");
        if (shan == null) {
            throw new IllegalStateException("目标手牌没有闪，无法 respondShan");
        }
        Card respondedShaCard = pendingSha.card;
        target.getHand().remove(shan);
        state.getDiscardPile().add(shan);
        state.getDiscardPile().add(respondedShaCard);
        pendingSha = null;
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, target.getSeatId(), 0, shan, 1, Map.of("respond",
                "sha")));
        skillEngine.notifyB2CardUseOrPlay(target, shan, "respond_shan");
        skillEngine.notifyB2DiscardBatch(List.of(shan, respondedShaCard), target, "respond_shan");
    }

    /** 杀目标不闪/无闪：结算 1 点伤害并进入可能的濒死流程。 */
    public void declineShan() {
        ensurePendingSha();
        Player source = state.getSeatById(pendingSha.sourceSeatId);
        Player target = state.getSeatById(pendingSha.targetSeatId);
        state.getDiscardPile().add(pendingSha.card);
        pendingSha = null;
        dealDamage(target, source, 1);
    }

    /** 出牌阶段吃桃：回 1 点体力，不超过上限；满血拒绝。 */
    public void useTao() {
        ensureCanPlayCard();
        Player actor = state.getCurrentPlayer();
        if (actor.getHp() >= actor.getMaxHp()) {
            throw new IllegalStateException("体力已满，不能在出牌阶段吃桃");
        }
        Card tao = findCard(actor.getHand(), "tao");
        if (tao == null) {
            throw new IllegalStateException("手牌中没有桃");
        }
        actor.getHand().remove(tao);
        state.getDiscardPile().add(tao);
        actor.setHp(Math.min(actor.getMaxHp(), actor.getHp() + 1));
        eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(), actor.getSeatId(), tao, 1, Map.of()));
        eventBus.publish(new GameEvent(EventType.HP_CHANGE, actor.getSeatId(), actor.getSeatId(), null,
                actor.getHp(), Map.of()));
        skillEngine.notifyRecover(actor, 1, "use_tao");
    }

    /** 濒死求桃：当前被询问座位打出一张桃（须是手牌中的桃），被救者回 1 血；>0 即脱离濒死。 */
    public void respondTaoInDying() {
        ensureDying();
        Player responder = state.getSeats().get(peachCursorIndex);
        Player dyingVictim = state.getSeatById(dyingSeatId);
        if (!skillEngine.canUsePeachInDying(responder, dyingVictim)) {
            throw new IllegalStateException("当前角色受完杀类规则限制不可使用桃");
        }
        if (skillEngine.isHandUseBanned(responder.getSeatId())) {
            throw new IllegalStateException("当前角色手牌被雄乱禁止使用: seat=" + responder.getSeatId());
        }
        Card tao = findCard(responder.getHand(), "tao");
        if (tao == null) {
            throw new IllegalStateException("当前求桃座位手牌无桃: seat=" + responder.getSeatId());
        }
        responder.getHand().remove(tao);
        state.getDiscardPile().add(tao);
        Player victim = state.getSeatById(dyingSeatId);
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, responder.getSeatId(), victim.getSeatId(), tao, 1,
                Map.of("respond", "dying_peach")));
        skillEngine.notifyB2CardUseOrPlay(responder, tao, "respond_tao");
        skillEngine.notifyB2DiscardBatch(List.of(tao), responder, "respond_tao");
        recoverHp(victim, responder, 1, "dying_tao");
        if (victim.getHp() > 0) {
            dyingSeatId = -1;
            dyingSourceSeatId = -1;
            flushManualDamageAfter();
        } else {
            advanceDyingCursor();
        }
    }

    /** 濒死求桃：当前被询问座位放弃出桃，轮到下一家；问满一圈仍 <=0 则死亡并结算胜负。 */
    public void passPeachInDying() {
        ensureDying();
        advanceDyingCursor();
    }

    private void advanceDyingCursor() {
        remainingPeachResponders--;
        if (remainingPeachResponders <= 0) {
            Player victim = state.getSeatById(dyingSeatId);
            int killerSeatId = dyingSourceSeatId;
            dyingSeatId = -1;
            dyingSourceSeatId = -1;
            killPlayer(victim, killerSeatId);
            flushManualDamageAfter();
            return;
        }
        int idx = peachCursorIndex;
        for (int k = 1; k <= state.getSeats().size(); k++) {
            int candidate = (idx + k) % state.getSeats().size();
            if (!state.getSeats().get(candidate).isDead()) {
                peachCursorIndex = candidate;
                return;
            }
        }
    }

    /** 造成伤害并发布 DAMAGE/HP_CHANGE（普通伤害）；体力 <=0 时开启濒死求桃。 */
    public void dealDamage(Player victim, Player source, int amount) {
        dealDamage(victim, source, amount, "normal", null);
    }

    /**
     * 带属性伤害入口：火/雷电属性伤害触发铁索传导（其他连环存活角色在各自 DAMAGE_BEFORE 独立结算修正）。
     */
    public void dealDamage(Player victim, Player source, int amount, String nature, Card sourceCard) {
        dealDamage(new DamageContext(victim, source, amount, nature, sourceCard));
    }

    /** 带源材料集合的伤害入口（多材料转化锦囊如乱击两张牌供奸雄完整获得）：默认单材料行为完全不变。 */
    public void dealDamage(Player victim, Player source, int amount, String nature, Card sourceCard,
                           List<Card> sourceCards) {
        dealDamage(new DamageContext(victim, source, amount, nature, sourceCard, sourceCards, false));
    }

    /**
     * DamageContext 统一伤害管线：DAMAGE_BEFORE（可防伤取消或多次累加 amount/nature）-> 扣血与铁索传导
     * -> DyingFrame（栈模式）-> DamageAfterFrame（DAMAGE_AFTER 在濒死结算完之后）。
     */
    public void dealDamage(DamageContext ctx) {
        if (ctx == null || ctx.getVictim() == null || ctx.getAmount() <= 0
                || ctx.getVictim().isDead() || state == null || state.isGameOver()) {
            return;
        }
        Player victim = ctx.getVictim();
        Player source = ctx.getSource();
        SkillContext dmgHook = new SkillContext(this, TriggerTiming.DAMAGE_BEFORE)
                .setActor(source).setTarget(victim).setCard(ctx.getSourceCard()).setDamage(ctx)
                .setPurpose("damage").setFlag("ignoreArmor", ctx.isIgnoreArmor());
        skillEngine.emit(TriggerTiming.DAMAGE_BEFORE, dmgHook);
        if (ctx.isPrevented() || ctx.getAmount() <= 0) {
            return;
        }
        String effectiveNature = ctx.getNature();
        boolean elemental = "fire".equals(effectiveNature) || "thunder".equals(effectiveNature);
        int finalAmount = ctx.getAmount();
        List<Integer> propagateSeats = new ArrayList<>();
        if (elemental) {
            List<Player> seats = state.getSeats();
            int n = seats.size();
            int start = state.getCurrentPlayerIndex();
            for (int k = 0; k < n; k++) {
                Player p = seats.get((start + k) % n);
                if (p.getSeatId() != victim.getSeatId() && !p.isDead() && p.isChained()) {
                    if (!ShenSkillSupport.isAlwaysChained(state, p)) {
                        p.setChained(false);
                    }
                    propagateSeats.add(p.getSeatId());
                }
            }
            if (victim.isChained() && !ShenSkillSupport.isAlwaysChained(state, victim)) {
                victim.setChained(false);
            }
        }
        if (stackResolutionEnabled || stackDriving) {
            resolutionStack.push(new DamageAfterFrame(ctx));
            applyDamageSingle(victim, source, finalAmount, effectiveNature, ctx.getSourceCard(), true);
            if (elemental && !propagateSeats.isEmpty() && !state.isGameOver()) {
                int srcSeat = source != null ? source.getSeatId() : 0;
                resolutionStack.push(new ChainPropagateFrame(
                        propagateSeats, srcSeat, finalAmount, effectiveNature, ctx.getSourceCard()));
            }
            if (!stackDriving) {
                drainResolutionStack();
            }
        } else {
            applyDamageSingle(victim, source, finalAmount, effectiveNature, ctx.getSourceCard(), false);
            if (victim.getHp() > 0 || victim.isDead()) {
                fireDamageAfter(ctx);
            } else {
                pendingManualDamageAfter.add(ctx);
            }
            for (Integer seatId : propagateSeats) {
                Player other = state.getSeatById(seatId);
                if (other != null && !other.isDead() && !state.isGameOver()) {
                    dealDamage(new DamageContext(other, source, finalAmount, effectiveNature, ctx.getSourceCard()));
                }
            }
        }
    }

    private void applyDamageSingle(Player victim, Player source, int amount, String nature,
                                   Card sourceCard, boolean stackMode) {
        victim.setHp(victim.getHp() - amount);
        int srcSeat = source != null ? source.getSeatId() : 0;
        eventBus.publish(new GameEvent(EventType.DAMAGE, srcSeat, victim.getSeatId(), sourceCard, amount,
                Map.of("nature", nature)));
        eventBus.publish(new GameEvent(EventType.HP_CHANGE, victim.getSeatId(), victim.getSeatId(), null,
                victim.getHp(), Map.of()));
        skillEngine.notifyHpLose(victim, source, amount, sourceCard);
        if (victim.getHp() <= 0) {
            if (stackMode) {
                if (!resolutionStack.hasDyingFrameFor(victim.getSeatId())) {
                    resolutionStack.push(new DyingFrame(victim.getSeatId(),
                            source == null ? -1 : source.getSeatId()));
                }
            } else if (dyingSeatId == -1) {
                dyingSeatId = victim.getSeatId();
                dyingSourceSeatId = source == null ? -1 : source.getSeatId();
                peachCursorIndex = state.getCurrentPlayerIndex();
                if (state.getSeats().get(peachCursorIndex).isDead()) {
                    peachCursorIndex = state.nextAliveIndexFrom(peachCursorIndex);
                }
                remainingPeachResponders = state.getAliveCount();
            }
        }
    }

    /** 触发 DAMAGE_AFTER（供 DamageAfterFrame 与非栈路径调用）。 */
    public void fireDamageAfter(DamageContext damage) {
        if (damage == null || state == null) {
            return;
        }
        skillEngine.emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(this, TriggerTiming.DAMAGE_AFTER)
                .setActor(damage.getSource()).setTarget(damage.getVictim()).setCard(damage.getSourceCard())
                .setDamage(damage).setPurpose("damage_after").setFlag("ignoreArmor", damage.isIgnoreArmor()));
    }

    private void flushManualDamageAfter() {
        if (pendingManualDamageAfter.isEmpty()) {
            return;
        }
        List<DamageContext> copy = new ArrayList<>(pendingManualDamageAfter);
        pendingManualDamageAfter.clear();
        for (DamageContext dc : copy) {
            fireDamageAfter(dc);
        }
    }

    public void killPlayer(Player victim) {
        killPlayer(victim, -1);
    }

    /**
     * 身份奖惩（官方标准身份局规则）：杀死反贼者摸 3 张牌；主公杀死忠臣弃全部手牌与装备。
     * 奖惩在死亡清区后、胜负判定前结算；无伤害来源（如闪电）不触发奖惩。
     */
    public void killPlayer(Player victim, int killerSeatId) {
        if (victim.isDead()) {
            return;
        }
        if (skillEngine != null && skillEngine.tryDeathRevive(victim, killerSeatId)) {
            return;
        }
        victim.setDead(true);
        if (!victim.getExtraWeapons().isEmpty()) {
            removeAllExtraWeapons(victim, "death");
        }
        victim.setChained(false);
        boolean gameWouldEnd = justDiedWouldEndGame(victim);
        skillEngine.emit(TriggerTiming.PLAYER_DEATH, new SkillContext(this, TriggerTiming.PLAYER_DEATH)
                .setActor(victim).setTarget(victim).setPurpose("player_death")
                .setNumeric("killerSeatId", killerSeatId).setFlag("gameWouldEnd", gameWouldEnd));
        pendingExtraTurns.removeIf(e -> e.targetSeatId() == victim.getSeatId());
        syncExtraTurnTrace();
        List<Card> deathHand = new ArrayList<>(victim.getHand());
        state.getDiscardPile().addAll(victim.getHand());
        victim.getHand().clear();
        for (Card jc : victim.getJudgeArea()) {
            jc.clearConvertView();
        }
        List<Card> deathDiscardBatch = new ArrayList<>(deathHand);
        deathDiscardBatch.addAll(victim.getJudgeArea());
        state.getDiscardPile().addAll(victim.getJudgeArea());
        victim.getJudgeArea().clear();
        skillEngine.notifyB2DiscardBatch(deathDiscardBatch, victim, "player_death");
        for (EquipSlot slot : EquipSlot.values()) {
            removeEquipment(victim, slot, "death", EquipDest.DISCARD, null);
        }
        skillEngine.notifyCardLost(victim, deathHand, "death");
        skillEngine.syncEquipmentSkills();
        Player killer = killerSeatId == -1 ? null : state.getSeatById(killerSeatId);
        int rewardDraw = 0;
        int penaltyDiscard = 0;
        if (victim.getIdentity() == Identity.REBEL && killer != null && !killer.isDead()
                && killer.getSeatId() != victim.getSeatId()) {
            drawCards(killer, 3);
            rewardDraw = 3;
        }
        if (victim.getIdentity() == Identity.LOYALIST && killer != null && !killer.isDead()
                && killer.getIdentity() == Identity.LORD) {
            penaltyDiscard = discardAllHandAndEquip(killer);
        }
        eventBus.publish(new GameEvent(EventType.PLAYER_DEATH, victim.getSeatId(), victim.getSeatId(), null, 0,
                Map.of("identity", String.valueOf(victim.getIdentity()),
                        "killerSeatId", String.valueOf(killerSeatId),
                        "rewardDraw", String.valueOf(rewardDraw),
                        "penaltyDiscard", String.valueOf(penaltyDiscard))));
        evaluateVictory(victim);
    }

    private int discardAllHandAndEquip(Player p) {
        int count = 0;
        for (Card c : new ArrayList<>(p.getHand())) {
            if (p.getHand().remove(c)) {
                state.getDiscardPile().add(c);
                eventBus.publish(new GameEvent(EventType.CARD_PLAY, p.getSeatId(), 0, c, 1,
                        Map.of("action", "kill_loyalist_penalty")));
                count++;
            }
        }
        for (EquipSlot slot : EquipSlot.values()) {
            if (removeEquipment(p, slot, "kill_loyalist_penalty", EquipDest.DISCARD, null).isPresent()) {
                count++;
            }
        }
        return count;
    }

    /** C3 官方标准身份胜负：主公阵亡 -> 仅内奸存活则内奸胜否则反贼胜；主公存活且反贼与内奸全灭 -> 主忠胜。 */
    private boolean justDiedWouldEndGame(Player justDied) {
        if (state.isGameOver() || justDied.getIdentity() == Identity.LORD) {
            return true;
        }
        return aliveCountOf(Identity.REBEL) == 0 && aliveCountOf(Identity.TRAITOR) == 0
                && aliveCountOf(Identity.LORD) > 0;
    }

    public void evaluateVictory(Player justDied) {
        if (state.isGameOver()) {
            return;
        }
        if (justDied != null && justDied.getIdentity() == Identity.LORD) {
            int aliveNonTraitor = 0;
            int aliveTraitor = 0;
            for (Player p : state.getSeats()) {
                if (!p.isDead()) {
                    if (p.getIdentity() == Identity.TRAITOR) {
                        aliveTraitor++;
                    } else {
                        aliveNonTraitor++;
                    }
                }
            }
            state.setWinner(aliveTraitor == 1 && aliveNonTraitor == 0 ? Identity.TRAITOR : Identity.REBEL);
            state.setGameOverReason(aliveTraitor == 1 && aliveNonTraitor == 0 ? "主公阵亡且仅内奸存活" : "主公阵亡");
        } else if (aliveCountOf(Identity.REBEL) == 0 && aliveCountOf(Identity.TRAITOR) == 0
                && aliveCountOf(Identity.LORD) > 0) {
            state.setWinner(Identity.LORD);
            state.setGameOverReason("反贼内奸全部阵亡，主忠存活");
        } else {
            return;
        }
        state.setGameOver(true);
        resolutionStack.clear();
        eventBus.publish(new GameEvent(EventType.GAME_OVER, state.getCurrentPlayer().getSeatId(), 0, null, 0,
                Map.of("winner", state.getWinner().name(), "reason", state.getGameOverReason())));
    }

    private int aliveCountOf(Identity identity) {
        int n = 0;
        for (Player p : state.getSeats()) {
            if (!p.isDead() && p.getIdentity() == identity) {
                n++;
            }
        }
        return n;
    }

    /** 弃牌阶段弃牌：按 uid 移除当前玩家手牌并放入弃牌堆。 */
    public int discard(List<Integer> cardUids) {
        ensureRunning();
        if (state.getPhase() != Phase.DISCARD) {
            throw new IllegalStateException("只能在弃牌阶段调用 discard");
        }
        Player current = state.getCurrentPlayer();
        List<Card> removed = new ArrayList<>();
        for (Integer uid : cardUids) {
            for (Card c : new ArrayList<>(current.getHand())) {
                if (c.getUid() == uid) {
                    current.getHand().remove(c);
                    removed.add(c);
                    break;
                }
            }
        }
        state.getDiscardPile().addAll(removed);
        for (Card c : removed) {
            eventBus.publish(new GameEvent(EventType.CARD_PLAY, current.getSeatId(), 0, c, 1,
                    Map.of("action", "discard")));
        }
        if (!removed.isEmpty()) {
            discardPhaseCardsLog.addAll(removed);
        }
        skillEngine.notifyCardLost(current, removed, "discard");
        skillEngine.notifyB2DiscardBatch(removed, current, "phase_discard");
        return removed.size();
    }

    /** 穿上装备到 5 槽之一（宝物槽同样仅走此接口；判定区不受影响）；旧装备入弃牌堆并触发 EQUIP_LOSE。 */
    public Optional<Equipment> equipCard(Equipment item) {
        Player p = state.getCurrentPlayer();
        if (item == null || p.isEquipSlotAbolished(item.getSlot())) {
            return Optional.empty();
        }
        removeEquipment(p, item.getSlot(), "replace", EquipDest.DISCARD, null);
        Optional<Equipment> prev = p.equip(item);
        skillEngine.syncEquipmentSkills();
        return prev;
    }

    /** 卸下当前玩家指定槽装备（统一走 removeEquipment，入弃牌堆并触发 EQUIP_LOSE）。 */
    public Optional<Equipment> unequipCard(EquipSlot slot) {
        return removeEquipment(state.getCurrentPlayer(), slot, "unequip", EquipDest.DISCARD, null);
    }

    private static Card findCard(List<Card> hand, String kind) {
        for (Card c : hand) {
            if (("sha".equals(kind) && c.isSha()) || ("shan".equals(kind) && c.isShan())
                    || ("tao".equals(kind) && c.isTao())) {
                return c;
            }
        }
        return null;
    }

    public boolean isDying() {
        return dyingSeatId != -1;
    }

    public int getDyingSeatId() {
        return dyingSeatId;
    }

    public int getCurrentPeachResponderSeatId() {
        if (!isDying()) {
            return 0;
        }
        return state.getSeats().get(peachCursorIndex).getSeatId();
    }

    public boolean hasPendingSha() {
        return pendingSha != null;
    }

    public GameState getState() {
        return state;
    }

    public EventBus getEventBus() {
        return eventBus;
    }

    private void ensureRunning() {
        if (!initialized || state == null) {
            throw new IllegalStateException("对局尚未初始化");
        }
        if (state.isGameOver()) {
            throw new IllegalStateException("对局已结束: winner=" + state.getWinner());
        }
    }

    private void ensureNoPendingResolution() {
        if (pendingSha != null) {
            throw new IllegalStateException("杀结算尚未响应完毕，请先 respondShan/declineShan");
        }
        if (isDying()) {
            throw new IllegalStateException("处于濒死求桃中，请先 respondTaoInDying/passPeachInDying");
        }
    }

    private void ensureCanPlayCard() {
        ensureRunning();
        ensureNoPendingResolution();
        if (state.getPhase() != Phase.PLAY) {
            throw new IllegalStateException("当前阶段不是出牌阶段: " + state.getPhase());
        }
    }

    private void ensurePendingSha() {
        if (pendingSha == null) {
            throw new IllegalStateException("当前没有待响应的杀");
        }
    }

    private void ensureDying() {
        if (!isDying()) {
            throw new IllegalStateException("当前没有濒死求桃流程");
        }
    }

    @Override
    public void dealLightningDamage(Player target, int damage) {
        dealDamage(target, null, damage, "thunder", null);
    }

    @Override
    public void skipDrawPhase(Player target) {
        target.getTurnFlags().skipPhase(Phase.DRAW);
    }

    @Override
    public void discardJudgeCard(Card judgeCard) {
        if (judgeCard != null && !state.getDiscardPile().contains(judgeCard)) {
            state.getDiscardPile().add(judgeCard);
        }
    }

    @Override
    public void passLightningToNext(Player target, Card lightning) {
        state.getDiscardPile().remove(lightning);
        int size = state.getSeats().size();
        int targetIdx = Math.max(0, state.getSeats().indexOf(target));
        Player next = null;
        // 官方 FAQ：按行动顺序跳过已死亡座位与判定区已有闪电的座位，传给再下一家（不回传给自身）
        for (int k = 1; k < size; k++) {
            Player cand = state.getSeats().get((targetIdx + k) % size);
            if (!cand.isDead() && !cand.isJudgeZoneAbolished()
                    && cand.getJudgeArea().stream().noneMatch(Card::isLightning)
                    && !isTargetProhibited(target, cand, lightning, true)) {
                next = cand;
                break;
            }
        }
        if (next == null) {
            state.getDiscardPile().add(lightning);
            return;
        }
        next.getJudgeArea().add(lightning);
        eventBus.publish(new GameEvent(EventType.JUDGE_CARD_TRANSFER, target.getSeatId(), next.getSeatId(),
                lightning, 0, Map.of("toSeatId", String.valueOf(next.getSeatId()))));
    }

    @Override
    public void skipPlayPhase(Player target) {
        target.getTurnFlags().skipPhase(Phase.PLAY);
    }

    // ===== M3-1：控制器、Request 与结算栈扩展 API（均为新增，不改变 M3-0 手动方法语义） =====

    public void setController(int seatId, PlayerController controller) {
        if (controller == null) {
            controllers.remove(seatId);
        } else {
            controllers.put(seatId, controller);
        }
        stackResolutionEnabled = !controllers.isEmpty();
    }

    public void clearControllers() {
        controllers.clear();
        stackResolutionEnabled = false;
        resolutionStack.clear();
    }

    public Map<Integer, PlayerController> getControllers() {
        return Collections.unmodifiableMap(controllers);
    }

    public boolean isStackResolutionEnabled() {
        return stackResolutionEnabled;
    }

    public ResolutionStack getResolutionStack() {
        return resolutionStack;
    }

    public JudgeEffect getJudgeEffect() {
        return judgeEffect;
    }

    public boolean hasActiveResolution() {
        return pendingSha != null || isDying() || !resolutionStack.isEmpty();
    }

    /** 非重入驱动结算栈：栈内帧执行时不重复进入 run，由外层 run 循环自然回到父帧。 */
    public void drainResolutionStack() {
        if (stackDriving || resolutionStack.isEmpty()) {
            return;
        }
        boolean prevEnabled = stackResolutionEnabled;
        stackDriving = true;
        stackResolutionEnabled = true;
        try {
            resolutionStack.run(this);
        } finally {
            stackDriving = false;
            stackResolutionEnabled = prevEnabled;
        }
    }

    /** 向指定座位控制器发送请求并做合法性收敛；无候选且 minCount=0 时直接走超时默认（pass）。 */
    public RequestDecision askController(int seatId, Request request) {
        if (request != null && request.getType() == RequestType.SHA) {
            java.util.List<Card> allow = skillEngine.filterShaPlayCandidates(seatId, request.getCandidates());
            if (allow.size() != request.getCandidates().size()) {
                request = request.withCandidates(allow);
            }
        }
        if (skillEngine.isHandUseBanned(seatId)
                && request.getType() != com.sgsreplica.core.sgs.resolution.RequestType.CONFIRM
                && !"pindian_card".equals(request.getContext().get("purpose"))
                && !"huogong_show".equals(request.getContext().get("purpose"))) {
            Player p = state.getSeatById(seatId);
            if (p != null) {
                List<Card> kept = new ArrayList<>();
                for (Card c : request.getCandidates()) {
                    boolean inHand = p.getHand().stream().anyMatch(h -> h.getUid() == c.getUid());
                    if (!inHand) {
                        kept.add(c);
                    }
                }
                if (kept.size() != request.getCandidates().size()) {
                    request = request.withCandidates(kept);
                }
            }
        }
        if (!request.getCandidates().isEmpty()) {
            Player rp = state.getSeatById(seatId);
            List<Card> spKept = new ArrayList<>();
            for (Card c : request.getCandidates()) {
                boolean inHand = rp != null && rp.getHand().stream().anyMatch(h -> h.getUid() == c.getUid());
                if (!inHand) {
                    spKept.add(c);
                    continue;
                }
                if (state.getGlobalMark("suitBan:" + seatId + ":" + c.getEffectiveSuit().ordinal()) > 0) {
                    continue;
                }
                if (state.getGlobalMark("lshiPlayLim:" + seatId) > 0) {
                    int ck = "BASIC".equals(com.sgsreplica.core.sgs.skill.YinLeiSupport.cardKind(c)) ? 1
                            : "TRICK".equals(com.sgsreplica.core.sgs.skill.YinLeiSupport.cardKind(c)) ? 2 : 3;
                    if (state.getGlobalMark("lshiKind:" + seatId + ":" + ck) > 0) {
                        continue;
                    }
                }
                if (request.getType() != com.sgsreplica.core.sgs.resolution.RequestType.CONFIRM
                        && state.getGlobalMark("yzOnlyGain:" + seatId) > 0
                        && state.getGlobalMark("yzOkCard:" + seatId + ":" + c.getUid()) == 0) {
                    continue;
                }
                spKept.add(c);
            }
            if (spKept.size() != request.getCandidates().size()) {
                request = request.withCandidates(spKept);
            }
        }
        List<Card> candidates = request.getCandidates();
        if (candidates.isEmpty() && request.getMinCount() == 0) {
            return RequestDecision.pass();
        }
        PlayerController controller = controllers.get(seatId);
        RequestDecision raw = controller != null ? controller.respond(state, request) : null;
        if (raw == null) {
            raw = request.getTimeoutDefault();
        }
        List<Integer> chosenUids = new ArrayList<>();
        if (!raw.getSelectedCardUids().isEmpty() && !"pass".equals(raw.getAction())) {
            for (Integer uid : raw.getSelectedCardUids()) {
                if (uid != null && !chosenUids.contains(uid) && pickFromCandidates(candidates, List.of(uid)) !=
                        null) {
                    chosenUids.add(uid);
                    if (chosenUids.size() >= request.getMaxCount()) {
                        break;
                    }
                }
            }
        }
        if (chosenUids.size() < request.getMinCount()) {
            for (Card c : candidates) {
                if (!chosenUids.contains(c.getUid())) {
                    chosenUids.add(c.getUid());
                    if (chosenUids.size() >= request.getMinCount()) {
                        break;
                    }
                }
            }
        }
        String action = chosenUids.isEmpty()
                && (raw.getAction() == null || !raw.getAction().startsWith("sn_"))
                ? "pass" : raw.getAction();
        return new RequestDecision(chosenUids, raw.getTargetSeatIds(), action);
    }

    public Card pickFromCandidates(List<Card> candidates, List<Integer> uids) {
        if (candidates == null || uids == null) {
            return null;
        }
        for (Integer uid : uids) {
            if (uid == null) {
                continue;
            }
            for (Card c : candidates) {
                if (c.getUid() == uid) {
                    return c;
                }
            }
        }
        return null;
    }

    public List<Card> cardsInAreas(Player player) {
        List<Card> out = new ArrayList<>(player.getHand());
        for (EquipSlot slot : EquipSlot.values()) {
            player.getEquipment(slot).ifPresent(eq -> out.add(eq.getCard()));
        }
        out.addAll(player.getJudgeArea());
        return out;
    }

    public boolean removeCardFromAreas(Player player, Card card) {
        if (player.getHand().remove(card)) {
            skillEngine.notifyCardLost(player, List.of(card), "remove_from_areas");
            return true;
        }
        for (EquipSlot slot : EquipSlot.values()) {
            Optional<Equipment> eq = player.getEquipment(slot);
            if (eq.isPresent() && eq.get().getCard().getUid() == card.getUid()) {
                return removeEquipment(player, slot, "removed", EquipDest.DETACHED, null).isPresent();
            }
        }
        return player.getJudgeArea().remove(card);
    }

    public void healPlayer(Player target, int amount) {
        if (target == null || amount <= 0 || target.isDead()) {
            return;
        }
        int actual = Math.min(amount, target.getMaxHp() - target.getHp());
        if (actual <= 0) {
            return;
        }
        target.setHp(target.getHp() + actual);
        eventBus.publish(new GameEvent(EventType.HP_CHANGE, target.getSeatId(), target.getSeatId(), null,
                target.getHp(), Map.of("heal", String.valueOf(actual))));
        skillEngine.notifyRecover(target, actual, "heal");
    }

    public List<Card> revealFromDrawPile(int count) {
        if (count <= 0) {
            return List.of();
        }
        ensureDeckDrawable(count);
        int actual = Math.min(count, state.getDrawPile().size());
        List<Card> drawn = state.getDrawPile().draw(actual);
        StringBuilder uids = new StringBuilder();
        for (int i = 0; i < drawn.size(); i++) {
            if (i > 0) {
                uids.append(',');
            }
            uids.append(drawn.get(i).getUid());
        }
        eventBus.publish(new GameEvent(EventType.CARD_REVEAL, state.getCurrentPlayer().getSeatId(), 0,
                drawn.isEmpty() ? null : drawn.get(0), actual, Map.of("cardUids", uids.toString())));
        return drawn;
    }

    public Card drawOneForJudgeCard() {
        return drawOneForJudge();
    }

    /** 铁索重铸：铁索入弃牌堆、摸 1 张、发 CARD_RECAST（不发 CARD_USE，符合重铸非使用语义）。 */
    public void recastCard(int cardUid) {
        ensureCanPlayCard();
        Player actor = state.getCurrentPlayer();
        Card card = findHandCardByUid(actor, cardUid);
        if (card == null) {
            throw new IllegalArgumentException("重铸仅支持当前手牌中的铁索连环: " + cardUid);
        }
        if (!card.isTiesuo()) {
            List<ConversionRule> recastRules = queryConversionRules(actor, Card.SPELL_TIESUO, "recast");
            for (ConversionRule rule : recastRules) {
                if (rule.getMaterialCount() == 1 && rule.matches(card) && ruleZoneMatches(actor, rule, card)) {
                    actor.getHand().remove(card);
                    card.applyConvertView(rule.getTargetSpellId(), rule.getTargetName(), rule.getNature(),
            rule.getSkillKey());
                    card.clearConvertView();
                    state.getDiscardPile().add(card);
                    eventBus.publish(new GameEvent(EventType.CARD_RECAST, actor.getSeatId(), actor.getSeatId(),
                            card, 1,
                            Map.of("converted", "true", "skill", rule.getSkillKey())));
                    skillEngine.notifyCardLost(actor, List.of(card), "recast_convert");
                    drawCards(actor, 1);
                    return;
                }
            }
            throw new IllegalArgumentException("重铸仅支持当前手牌中的铁索连环或可连环转化牌: " + cardUid);
        }
        actor.getHand().remove(card);
        state.getDiscardPile().add(card);
        eventBus.publish(new GameEvent(EventType.CARD_RECAST, actor.getSeatId(), actor.getSeatId(), card, 1, Map.of(
                )));
        drawCards(actor, 1);
    }

    public void playCard(int cardUid) {
        playCard(cardUid, List.of());
    }

    /** 结算栈统一主动出牌入口（出牌阶段）：预检失败抛异常，合法则入栈并驱动至结算完成。 */
    public void playCard(int cardUid, List<Integer> targetSeatIds) {
        Player curActor = state.getCurrentPlayer();
        if (curActor != null && skillEngine.isHandUseBanned(curActor.getSeatId())) {
            for (Card hc : curActor.getHand()) {
                if (hc.getUid() == cardUid) {
                    throw new IllegalStateException("当前角色手牌被禁止使用: " + cardUid);
                }
            }
        }
        ensureCanPlayCard();
        if (!resolutionStack.isEmpty()) {
            drainResolutionStack();
        }
        Player actor = state.getCurrentPlayer();
        Card card = findHandCardByUid(actor, cardUid);
        if (card == null) {
            throw new IllegalArgumentException("手牌中不存在 cardUid: " + cardUid);
        }
        List<Integer> requestedTargets = targetSeatIds == null ? List.of() : targetSeatIds;

        if (card.isJiu()) {
            // 出牌阶段酒加伤害每回合限 1 次（SpellId=82 Desc / Jiu.lua）；濒死自救由 DyingFrame 处理且不受此计数限制
            if (actor.getTurnFlags().getJiuUsed() >= config.getDefaultJiuLimit()) {
                throw new IllegalStateException("本回合酒使用次数已达上限: " + config.getDefaultJiuLimit());
            }
            if (!requestedTargets.isEmpty() && !(requestedTargets.size() == 1
                    && requestedTargets.get(0) == actor.getSeatId())) {
                throw new IllegalArgumentException("出牌阶段酒只能对自己使用（官方 spell_desc/Jiu.lua）");
            }
            actor.getHand().remove(card);
            state.getDiscardPile().add(card);
            actor.getTurnFlags().setJiuUsed(actor.getTurnFlags().getJiuUsed() + 1);
            actor.getTurnFlags().setShaDamageBonus(1);
            recordTurnUsedCard(actor, card);
            eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(), actor.getSeatId(), card, 1,
                    Map.of("effect", "sha_damage_plus_1")));
            return;
        }
        if (card.isTao()) {
            if (!requestedTargets.isEmpty() && !(requestedTargets.size() == 1
                    && requestedTargets.get(0) == actor.getSeatId())) {
                throw new IllegalArgumentException("出牌阶段桃只能对自己使用");
            }
            recordTurnUsedCard(actor, card);
            useTao();
            return;
        }
        EquipSlot equipSlot = card.equipSlotOrNull();
        if (equipSlot != null) {
            if (actor.isEquipSlotAbolished(equipSlot)) {
                throw new IllegalStateException("装备栏已废除，无法置入装备: " + equipSlot);
            }
            actor.getHand().remove(card);
            removeEquipment(actor, equipSlot, "replace", EquipDest.DISCARD, null);
            Equipment prev = actor.equip(TrickRules.toEquipment(card)).orElse(null);
            if (prev != null) {
                state.getDiscardPile().add(prev.getCard());
            }
            skillEngine.syncEquipmentSkills();
            skillEngine.notifyCardLost(actor, List.of(card), "equip");
            eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(), actor.getSeatId(), card, 1,
                    Map.of("kind", "equip")));
            eventBus.publish(new GameEvent(EventType.EQUIP_CHANGE, actor.getSeatId(), actor.getSeatId(), card, 0,
                    Map.of("slot", equipSlot.name(), "action", "equip")));
            recordTurnUsedCard(actor, card);
            return;
        }
        if (card.isWuxie()) {
            throw new IllegalStateException("无懈可击只能在无懈窗口通过 Request 打出，不能主动空出");
        }

        TargetPlan plan = planStackTargets(actor, card, requestedTargets);
        SkillContext declaredCtx = new SkillContext(this, TriggerTiming.CARD_USE_DECLARED)
                .setActor(actor).setTarget(actor).setCard(card).setCards(List.of(card))
                .setTargetSeatIds(plan.targets()).setPurpose("play_card");
        skillEngine.emit(TriggerTiming.CARD_USE_DECLARED, declaredCtx);
        Card effectiveCard = declaredCtx.getCard() != null ? declaredCtx.getCard() : card;
        if (declaredCtx.getBoolean("forbidResponse")) {
            com.sgsreplica.core.sgs.skill.YinLeiSupport.markResponseForbidden(state, effectiveCard);
        }
        recordTurnUsedCard(actor, effectiveCard);
        if (card.isSha()) {
            actor.getTurnFlags().consumeShaDamageBonus();
            actor.getTurnFlags().setShaUsed(actor.getTurnFlags().getShaUsed() + 1);
            actor.getTurnFlags().setShaUsedOrPlayed(true);
        }
        List<Integer> targets = new ArrayList<>(plan.targets());
        if (declaredCtx.get("b2TargetSeatOverride") instanceof List<?> ovrList && !ovrList.isEmpty()) {
            List<Integer> extraT = new ArrayList<>();
            for (Object o : ovrList) {
                if (o instanceof Integer si && !extraT.contains(si)) {
                    extraT.add(si);
                }
            }
            if (!extraT.isEmpty()) {
                targets = extraT;
            }
        }
        Player overrideUser = null;
        Object uoObj = declaredCtx.get("b2UserSeatOverride");
        if (uoObj instanceof Integer uoInt && uoInt > 0) {
            Player cand = state.getSeatById(uoInt);
            if (cand != null && !cand.isDead()) {
                overrideUser = cand;
            }
        }
        final int frameSourceSeat = overrideUser != null ? overrideUser.getSeatId() : actor.getSeatId();
        List<Integer> frameTargets = effectiveCard.getSpellId() == Card.SPELL_JIEDAO
                ? new ArrayList<>(List.of(targets.get(0))) : targets;
        actor.getHand().remove(card);
        eventBus.publish(new GameEvent(EventType.CARD_USE, frameSourceSeat,
                targets.isEmpty() ? 0 : targets.get(0), effectiveCard, 1, Map.of("stack", "true")));
        for (Integer sid : targets) {
            eventBus.publish(new GameEvent(EventType.CARD_TARGETED, frameSourceSeat, sid, effectiveCard, 0,
                    Map.of()));
        }
        skillEngine.notifyCardLost(actor, List.of(card), "play_card");
        resolutionStack.push(new CardFrame(effectiveCard, frameSourceSeat, frameTargets, plan.bonusDamage(),
                plan.secondaryTarget()));
        drainResolutionStack();
    }

    private record TargetPlan(List<Integer> targets, int bonusDamage, int secondaryTarget) {
    }

    /** 纯预检与目标归一化（零副作用）：合法时返回目标计划，非法时抛异常且不改动回合标记或手牌。 */
    private TargetPlan planStackTargets(Player actor, Card card, List<Integer> requestedTargets) {
        List<Integer> targets = new ArrayList<>(
                requestedTargets.isEmpty() ? defaultTargetsFor(actor, card) : requestedTargets);
        if (com.sgsreplica.core.sgs.skill.YinLeiSupport.isPhaseUseBanOthers(state, actor)) {
            for (Integer sid : targets) {
                if (sid != actor.getSeatId()) {
                    throw new IllegalStateException("本阶段不能再对其他角色使用牌: " + sid);
                }
            }
        }
        int bonusDamage = 0;
        int secondaryTarget = -1;

        if (card.isSha()) {
            if (state.getGlobalMark("tm:b2NoShaUse:" + actor.getSeatId()) > 0) {
                throw new IllegalStateException("当前处于不能使用【杀】的状态");
            }
            int maxTargets = skillEngine.queryMaxTargets(actor, card, 1, "sha_target_limit");
            if (targets.isEmpty() && maxTargets > 1) {
                targets = autoShaTargets(actor, maxTargets);
            }
            if (maxTargets == 1) {
                requireTargetCount(targets, 1, "杀");
            } else if (targets.isEmpty() || targets.size() > maxTargets || hasDuplicate(targets)) {
                throw new IllegalArgumentException("杀目标数需 1.." + maxTargets + " 且不可重复");
            }
            int shaLimit = skillEngine.queryShaLimit(actor, card, config.getDefaultShaLimit());
            boolean targetUnlimited = targets.size() == 1
                    && com.sgsreplica.core.sgs.skill.YinLeiSupport.isTargetUnlimited(state, actor,
                            state.getSeatById(targets.get(0)));
            if (actor.getTurnFlags().getShaUsed() >= shaLimit && !targetUnlimited) {
                throw new IllegalStateException("本回合出杀次数已达上限: " + shaLimit);
            }
            for (Integer sid : targets) {
                Player t = checkAliveSeat(sid, "杀目标");
                if (t.getSeatId() == actor.getSeatId()) {
                    throw new IllegalArgumentException("杀不能对自己使用");
                }
                if (!skillEngine.isShaDistanceUnlimited(actor, card)
                        && !com.sgsreplica.core.sgs.skill.YinLeiSupport.isTargetUnlimited(state, actor, t)
                        && !isShaTargetInRange(actor, t, card)) {
                    throw new IllegalStateException("目标不在攻击范围内（R08 攻击范围不小于距离）：需 dis <= range");
                }
                if (isTargetProhibited(actor, t, card)) {
                    throw new IllegalStateException("目标处于禁止选为目标状态: " + sid);
                }
            }
            targets = maxTargets > 1 ? fixedSeatRingOrder(actor, targets) : targets;
            bonusDamage = actor.getTurnFlags().getShaDamageBonus();
        } else if (card.isLightning()) {
            targets = new ArrayList<>(List.of(actor.getSeatId()));
            if (actor.isJudgeZoneAbolished()) {
                throw new IllegalStateException("判定区已废除，无法置入延时锦囊");
            }
            boolean hasSd = actor.getJudgeArea().stream().anyMatch(Card::isLightning);
            if (!com.sgsreplica.core.sgs.rule.CardRules.shandianCanUse(
                    com.sgsreplica.core.sgs.rule.CardRules.contextOf(actor, true, hasSd, card))) {
                throw new IllegalStateException("闪电不满足 R04 canUse 条件");
            }
        } else if (card.isLebu()) {
            // 依当前 datapack SpellId=15 Desc/DescDetail“对一名其他角色使用”与 LeBuSiShuTargetSelector：可对主公，仅排除自己与同名判定区
            requireTargetCount(targets, 1, "乐不思蜀");
            Player t = checkOtherAliveTarget(actor, targets.get(0), "乐不思蜀目标");
            if (t.isJudgeZoneAbolished()) {
                throw new IllegalStateException("目标判定区已废除，无法置入乐不思蜀");
            }
            boolean dup = t.getJudgeArea().stream().anyMatch(Card::isLebu);
            if (dup) {
                throw new IllegalStateException("目标判定区已有乐不思蜀（LeBuSiShuTargetSelector）");
            }
            if (isTargetProhibited(actor, t, card)) {
                throw new IllegalStateException("目标处于禁止选为目标状态: " + t.getSeatId());
            }
        } else if (card.isBingliang()) {
            requireTargetCount(targets, 1, "兵粮寸断");
            Player t = checkOtherAliveTarget(actor, targets.get(0), "兵粮寸断目标");
            if (t.isJudgeZoneAbolished()) {
                throw new IllegalStateException("目标判定区已废除，无法置入兵粮寸断");
            }
            boolean dup = t.getJudgeArea().stream().anyMatch(Card::isBingliang);
            if (dup) {
                throw new IllegalStateException("目标判定区已有兵粮寸断（BingLiangCunDuanTargetSelector）");
            }
            if (isTargetProhibited(actor, t, card)) {
                throw new IllegalStateException("目标处于禁止选为目标状态: " + t.getSeatId());
            }
            int sd = DistanceRules.seatDistance(state, actor, t, true, false, 0, 0).dis();
            if (!TrickRules.withinSeatDistance(
                    new DistanceRules.SeatDistance(sd, sd), config.getBingliangMaxDistance())
                    && !skillEngine.isTrickDistanceUnlimited(actor, card)
                    && !com.sgsreplica.core.sgs.skill.YinLeiSupport.isTargetUnlimited(state, actor, t)) {
                throw new IllegalStateException(
                    "兵粮寸断目标距离超限（当前默认上限 " + config.getBingliangMaxDistance() + "）");
            }
        } else if (card.isTiesuo()) {
            int maxT = TrickRules.tiesuoTargetLimit(actor, true);
            if (targets.isEmpty() || targets.size() > maxT || hasDuplicate(targets)) {
                throw new IllegalArgumentException("铁索目标数需 1.." + maxT + "（重铸请调 recastCard），不可重复");
            }
            for (Integer sid : targets) {
                checkAliveSeat(sid, "铁索目标");
            }
        } else if (card.getSpellId() == Card.SPELL_NANMAN || card.getSpellId() == Card.SPELL_WANJIAN
                || card.getSpellId() == Card.SPELL_TAOYUAN) {
            if (targets.isEmpty()) {
                throw new IllegalStateException("南蛮/万箭/桃园无可用目标");
            }
            if (card.getSpellId() != Card.SPELL_TAOYUAN) {
                for (Integer sid : targets) {
                    checkOtherAliveTarget(actor, sid, "多目标锦囊目标");
                }
                if (hasDuplicate(targets)) {
                    throw new IllegalArgumentException("多目标列表不可重复");
                }
            } else {
                for (Integer sid : targets) {
                    checkAliveSeat(sid, "桃园目标");
                }
            }
            if (hasDuplicate(targets)) {
                throw new IllegalArgumentException("多目标列表不可重复");
            }
            targets = fixedSeatRingOrder(actor, targets);
        } else if (card.getSpellId() == Card.SPELL_WUZHONG) {
            targets = new ArrayList<>(List.of(actor.getSeatId()));
        } else if (card.getSpellId() == Card.SPELL_WUGU) {
            if (requestedTargets.isEmpty()) {
                targets = defaultTargetsFor(actor, card);
            }
            if (hasDuplicate(targets)) {
                throw new IllegalArgumentException("五谷丰登目标列表不可重复");
            }
            for (Integer sid : targets) {
                checkAliveSeat(sid, "五谷目标");
            }
            targets = fixedSeatRingOrder(actor, targets);
        } else if (card.getSpellId() == Card.SPELL_JIEDAO) {
            // 记法固定：A=holderA 被借刀者，B=victimB 被杀目标，actor 借刀使用者。
            // A 须为 actor 以外有武器者（B 可等于 actor）；B 不得等于 A（禁止 A 杀自己）。
            // 官方 FAQ“不能要求被借刀者对其自己使用杀”与 JieDaoShaRen.lua isTargetCanBeSelf=getTargetCnt()>0 一致。
            requireTargetCount(targets, 2, "借刀杀人");
            Player holderA = checkOtherAliveTarget(actor, targets.get(0), "借刀首目标A（被借刀者）");
            if (holderA.getEquipment(EquipSlot.WEAPON).isEmpty()) {
                throw new IllegalArgumentException("借刀首目标A装备区必须有武器（JieDaoShaRenTargetSelector）");
            }
            Player victimB = checkAliveSeat(targets.get(1), "借刀次目标B（被杀目标）");
            if (victimB.getSeatId() == holderA.getSeatId()) {
                throw new IllegalArgumentException("借刀次目标B不能与持刀者A相同（不可要求A杀自己）");
            }
            if (!DistanceRules.isInAttackRange(state, holderA, victimB, true)) {
                throw new IllegalStateException("借刀次目标B不在持刀者A攻击范围内（R08）");
            }
            secondaryTarget = victimB.getSeatId();
        } else if (card.getSpellId() == Card.SPELL_JUEDOU || card.getSpellId() == Card.SPELL_GUOHE
                || card.getSpellId() == Card.SPELL_SHUNSHOU) {
            requireTargetCount(targets, 1, card.getName());
            Player t = checkOtherAliveTarget(actor, targets.get(0), card.getName() + "目标");
            if (isTargetProhibited(actor, t, card)) {
                throw new IllegalStateException("目标处于禁止选为目标状态: " + t.getSeatId());
            }
            if (card.getSpellId() == Card.SPELL_GUOHE || card.getSpellId() == Card.SPELL_SHUNSHOU) {
                if (cardsInAreas(t).isEmpty()) {
                    throw new IllegalStateException("目标区域内无牌（spell_desc Desc：区域内有牌）");
                }
            }
            if (card.getSpellId() == Card.SPELL_SHUNSHOU) {
                int sd = DistanceRules.seatDistance(state, actor, t, true, false, 0, 0).dis();
                if (sd > config.getShunshouMaxDistance()
                        && !skillEngine.isTrickDistanceUnlimited(actor, card)
                        && !com.sgsreplica.core.sgs.skill.YinLeiSupport.isTargetUnlimited(state, actor, t)) {
                    throw new IllegalStateException("顺手牵羊距离超限（当前默认上限 " + config.getShunshouMaxDistance() + "）");
                }
            }
        } else if (card.isHuoGong()) {
            // 火攻(83)：1 名有手牌的角色（可对己，HuoGong.lua:16-25；手牌>=1，HuoGongTargetSelector.lua:10-12）
            requireTargetCount(targets, 1, "火攻");
            Player t = checkAliveSeat(targets.get(0), "火攻目标");
            if (t.getHand().isEmpty()) {
                throw new IllegalStateException("火攻目标须至少有 1 张手牌: " + t.getSeatId());
            }
            if (isTargetProhibited(actor, t, card)) {
                throw new IllegalStateException("目标处于禁止选为目标状态: " + t.getSeatId());
            }
        } else if (card.isTao() || card.isJiu()) {
            if (card.isJiu() && skillEngine.isB2JiuUseBanned(actor)) {
                throw new IllegalStateException("当前回合内不能使用【酒】");
            }
            if (!targets.isEmpty() && !(targets.size() == 1 && targets.get(0) == actor.getSeatId())) {
                throw new IllegalArgumentException("转化桃/酒只能对自己使用");
            }
            targets = new ArrayList<>(List.of(actor.getSeatId()));
        } else {
            throw new IllegalArgumentException("暂不支持的牌类型: " + card.getName());
        }

        return new TargetPlan(targets, bonusDamage, secondaryTarget);
    }

    private boolean isShaTargetInRange(Player actor, Player target, Card card) {
        int dis = DistanceRules.seatDistance(state, actor, target, true, false, 0, 0).dis();
        int baseRange = skillEngine.adjustAttackRange(actor, actor.getAttackRange());
        SkillContext rangeCtx = new SkillContext(this, TriggerTiming.CARD_LIMIT)
                .setActor(actor).setTarget(target).setCard(card).setPurpose("sha_range_min").setNumeric("minRange",
                        1);
        skillEngine.emit(TriggerTiming.CARD_LIMIT, rangeCtx);
        int effRange = Math.max(baseRange, rangeCtx.getNumeric("minRange", 1));
        return dis <= effRange;
    }

    private List<Integer> defaultTargetsFor(Player actor, Card card) {
        List<Integer> out = new ArrayList<>();
        if (card.getSpellId() == Card.SPELL_WUZHONG || card.isLightning()) {
            out.add(actor.getSeatId());
            return out;
        }
        if (card.getSpellId() == Card.SPELL_NANMAN || card.getSpellId() == Card.SPELL_WANJIAN
                || card.getSpellId() == Card.SPELL_TAOYUAN || card.getSpellId() == Card.SPELL_WUGU) {
            boolean includeSelf = card.getSpellId() == Card.SPELL_TAOYUAN
                    || card.getSpellId() == Card.SPELL_WUGU;
            List<Player> seats = state.getSeats();
            int n = seats.size();
            int start = Math.max(0, seats.indexOf(actor));
            for (int k = 0; k < n; k++) {
                Player p = seats.get((start + k) % n);
                if (!p.isDead() && (includeSelf || p.getSeatId() != actor.getSeatId())) {
                    out.add(p.getSeatId());
                }
            }
        }
        return out;
    }

    /** 南蛮/万箭/桃园/五谷固定从使用者起按座位环顺序排列（忽略调用方乱序传参，子集成员不变）。 */
    private List<Integer> fixedSeatRingOrder(Player actor, List<Integer> targetIds) {
        List<Player> seats = state.getSeats();
        int n = seats.size();
        int start = Math.max(0, seats.indexOf(actor));
        List<Integer> ordered = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            Integer sid = seats.get((start + k) % n).getSeatId();
            if (targetIds.contains(sid)) {
                ordered.add(sid);
            }
        }
        return ordered;
    }

    private static void requireTargetCount(List<Integer> targets, int expected, String label) {
        if (targets.size() != expected) {
            throw new IllegalArgumentException(label + "目标数量必须为 " + expected);
        }
    }

    private static boolean hasDuplicate(List<Integer> ids) {
        return Set.copyOf(ids).size() != ids.size();
    }

    private Player checkAliveSeat(int seatId, String label) {
        Player p = state.getSeatById(seatId);
        if (p == null || p.isDead()) {
            throw new IllegalArgumentException(label + "不存在或已死亡: " + seatId);
        }
        return p;
    }

    private Player checkOtherAliveTarget(Player self, int seatId, String label) {
        Player p = checkAliveSeat(seatId, label);
        if (p.getSeatId() == self.getSeatId()) {
            throw new IllegalArgumentException(label + "不能是自己");
        }
        return p;
    }

    private static Card findHandCardByUid(Player p, int uid) {
        for (Card c : p.getHand()) {
            if (c.getUid() == uid) {
                return c;
            }
        }
        return null;
    }

    private List<Integer> autoShaTargets(Player actor, int maxTargets) {
        List<Integer> out = new ArrayList<>();
        List<Player> seats = state.getSeats();
        int n = seats.size();
        int start = Math.max(0, seats.indexOf(actor));
        for (int k = 0; k < n && out.size() < maxTargets; k++) {
            Player p = seats.get((start + k) % n);
            if (p.getSeatId() != actor.getSeatId() && !p.isDead()
                    && DistanceRules.isInAttackRange(state, actor, p, true) && !isTargetProhibited(actor, p, null)) {
                out.add(p.getSeatId());
            }
        }
        return out;
    }

    public boolean isTargetProhibited(Player source, Player target, Card card) {
        return isTargetProhibited(source, target, card, false);
    }

    /** 目标禁选查询：probeOnly=true 为纯预检，仅返回禁选结果不广播 SKILL_TRIGGER（防 UI 预检伪触发战报）。 */
    public boolean isTargetProhibited(Player source, Player target, Card card, boolean probeOnly) {
        SkillContext ctx = new SkillContext(this, TriggerTiming.TARGET_PROHIBIT)
                .setActor(source).setTarget(target).setCard(card).setPurpose("target_prohibit")
                .setFlag("probeOnly", probeOnly);
        skillEngine.emit(TriggerTiming.TARGET_PROHIBIT, ctx);
        return ctx.getBoolean("prohibited")
                || (card != null && card.isDelayedTrick() && target != null && target.isJudgeZoneAbolished())
                || com.sgsreplica.core.sgs.skill.YinLeiSupport.isUseBanned(state, source, target)
                || (com.sgsreplica.core.sgs.skill.YinLeiSupport.isPhaseUseBanOthers(state, source)
                    && source != null && target != null && source.getSeatId() != target.getSeatId());
    }

    /** 自对局驱动层弃牌兜底：正常弃牌询问多轮仍因连锁摸牌超限时直接把手牌多余部分移入弃牌堆（旧池正常收敛时不触发）。 */
    public int forceTrimOverflowHand(Player player, String reason) {
        if (player == null || state == null) {
            return 0;
        }
        int excess = countHandCardsForLimit(player) - getHandLimit(player);
        if (excess <= 0) {
            return 0;
        }
        List<Card> removed = new ArrayList<>();
        for (Card c : new ArrayList<>(player.getHand())) {
            if (removed.size() >= excess) {
                break;
            }
            if (player.getHand().remove(c)) {
                removed.add(c);
            }
        }
        if (!removed.isEmpty()) {
            state.getDiscardPile().addAll(removed);
            for (Card c : removed) {
                c.clearConvertView();
                eventBus.publish(new GameEvent(EventType.CARD_PLAY, player.getSeatId(), 0, c, 1,
                        Map.of("action", reason == null ? "discard_driver_trim" : reason)));
            }
            skillEngine.notifyB2DiscardBatch(removed, player, reason);
        }
        return removed.size();
    }

    /** 指定操作者弃置他人一张牌：受 688 奇才类防弃保护的装备直接拒绝（其它路径完全等同 discardPlayerCard）。 */
    public boolean discardPlayerCardBy(Player operator, Player owner, Card card, String reason) {
        if (operator != null && owner != null && operator.getSeatId() != owner.getSeatId()
                && skillEngine.isEquipDiscardProtected(owner, card)) {
            return false;
        }
        return discardPlayerCard(owner, card, reason);
    }

    /** 装备统一离场入口：卸槽 -> EQUIP_CHANGE -> EQUIP_LOSE（摘除绑定前触发白银回血等）-> 按去向放置。 */
    public Optional<Equipment> removeEquipment(Player owner, EquipSlot slot, String reason,
                                               EquipDest dest, Player receiver) {
        if (owner == null || slot == null) {
            return Optional.empty();
        }
        Optional<Equipment> removed = owner.unequip(slot);
        if (removed.isEmpty()) {
            return Optional.empty();
        }
        Equipment lost = removed.get();
        Card lostCard = lost.getCard();
        Map<String, String> attrs = new TreeMap<>();
        attrs.put("slot", slot.name());
        attrs.put("action", reason == null ? "remove" : reason);
        eventBus.publish(new GameEvent(EventType.EQUIP_CHANGE, owner.getSeatId(),
                receiver != null ? receiver.getSeatId() : 0, lostCard, 0, attrs));
        skillEngine.notifyEquipLose(owner, lost, reason);
        if (dest == null || dest == EquipDest.DISCARD) {
            state.getDiscardPile().add(lostCard);
        } else if (dest == EquipDest.TO_RECEIVER_HAND) {
            Player to = receiver != null ? receiver : owner;
            if (!to.isDead()) {
                to.getHand().add(lostCard);
                skillEngine.notifyCardGained(to, List.of(lostCard), reason);
            } else {
                state.getDiscardPile().add(lostCard);
            }
        }
        skillEngine.notifyCardLost(owner, List.of(lostCard), reason, false);
        return Optional.of(lost);
    }

    /** 手牌 + 5 装备槽装备牌（不含判定区牌）。 */
    public List<Card> cardsInHandAndEquip(Player player) {
        List<Card> out = new ArrayList<>();
        if (player == null) {
            return out;
        }
        out.addAll(player.getHand());
        for (EquipSlot slot : EquipSlot.values()) {
            player.getEquipment(slot).ifPresent(e -> out.add(e.getCard()));
        }
        return out;
    }

    /** 弃置指定角色的一张牌（手牌或装备）：手牌入弃牌堆，装备走 removeEquipment。 */
    public boolean discardPlayerCard(Player owner, Card card, String reason) {
        if (owner == null || card == null) {
            return false;
        }
        if (state.getGlobalMark("noHdDiscard:" + owner.getSeatId()) > 0
                && owner.getHand().stream().anyMatch(c -> c.getUid() == card.getUid())) {
            return false;
        }
        for (Card c : new ArrayList<>(owner.getHand())) {
            if (c.getUid() == card.getUid() && owner.getHand().remove(c)) {
                state.getDiscardPile().add(c);
                eventBus.publish(new GameEvent(EventType.CARD_PLAY, owner.getSeatId(), 0, c, 1,
                        Map.of("action", reason == null ? "discard" : reason)));
                skillEngine.notifyCardLost(owner, List.of(c), reason);
                return true;
            }
        }
        for (EquipSlot slot : EquipSlot.values()) {
            Optional<Equipment> eq = owner.getEquipment(slot);
            if (eq.isPresent() && eq.get().getCard().getUid() == card.getUid()) {
                return removeEquipment(owner, slot, reason, EquipDest.DISCARD, null).isPresent();
            }
        }
        return false;
    }

    /** 防具/牌无效前置检查：统一发 CARD_TARGETING（青釭/无前 ignoreArmor 时总线跳过所有防具技能）。 */
    public SkillContext checkCardTargetIneffective(Player source, Player target, Card card,
                                                   String purpose, boolean ignoreArmor) {
        ignoreArmor = ignoreArmor || ShenSkillSupport.isArmorSuppressed(state, target);
        SkillContext ctx = new SkillContext(this, TriggerTiming.CARD_TARGETING)
                .setActor(source).setTarget(target).setCard(card).setPurpose(purpose)
                .setFlag("ignoreArmor", ignoreArmor);
        skillEngine.emit(TriggerTiming.CARD_TARGETING, ctx);
        return ctx;
    }

    /** 八卦阵判定：装备本体不入弃牌堆，红牌返回 true。 */
    public boolean runBaguaJudge(Player target, Card baguaCard) {
        boolean ok = judgeRunner.run(this, target, baguaCard, "bagua", false,
                (flip, o) -> flip != null && flip.isRed()).success();
        if (ok) {
            notifyShanUsedOrPlayed(target, baguaCard, "bagua");
        }
        return ok;
    }

    /** 使用或打出【闪】统一钩子（手牌闪、转化闪、八卦判红视为闪），供张角雷击等监听 purpose="play_shan"。 */
    public void notifyShanUsedOrPlayed(Player user, Card card, String sourceKind) {
        if (user == null || state == null) {
            return;
        }
        skillEngine.emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(this, TriggerTiming.CARD_USE_DECLARED)
                .setActor(user).setTarget(user).setCard(card).setPurpose("play_shan")
                .setCards(card != null ? List.of(card) : List.of()).put("shanSource",
            sourceKind == null ? "" : sourceKind));
    }

    /** 青龙偃月刀追杀等：将手牌杀压入结算栈尾追使用（不占 shaUsed，非出牌阶段次数）。 */
    public void pushChaseSha(Player source, Player target, Card shaCard) {
        if (source == null || target == null || target.isDead() || shaCard == null
                || !source.getHand().remove(shaCard)) {
            return;
        }
        skillEngine.notifyCardLost(source, List.of(shaCard), "chase_sha");
        eventBus.publish(new GameEvent(EventType.CARD_USE, source.getSeatId(), target.getSeatId(), shaCard, 1,
                Map.of("purpose", "qinglong_chase")));
        eventBus.publish(new GameEvent(EventType.CARD_TARGETED, source.getSeatId(), target.getSeatId(), shaCard, 0,
                Map.of("purpose", "qinglong_chase")));
        resolutionStack.push(new CardFrame(shaCard, source.getSeatId(), List.of(target.getSeatId()), 0, -1, List.of(
                )));
        drainResolutionStack();
    }

    /** 丈八蛇矛主动两张手牌当杀（零副作用预检通过后才消耗材料、计 shaUsed 并入栈）。 */
    public void playVirtualSha(List<Integer> materialCardUids, List<Integer> targetSeatIds) {
        playVirtualSha(materialCardUids, targetSeatIds, null);
    }

    public void playVirtualSha(List<Integer> materialCardUids, List<Integer> targetSeatIds, String natureOverride) {
        ensureCanPlayCard();
        Player actor = state.getCurrentPlayer();
        boolean hasZhangba = actor.getEquipment(EquipSlot.WEAPON)
                .map(e -> e.getCard().getSpellId() == EquipmentSkillFactory.SPELL_ZHANGBA).orElse(false);
        if (!hasZhangba) {
            throw new IllegalStateException("未装备丈八蛇矛，不能使用丈八转化杀");
        }
        if (materialCardUids == null || materialCardUids.size() != 2
                || materialCardUids.get(0).equals(materialCardUids.get(1))) {
            throw new IllegalArgumentException("丈八转化杀必须选择 2 张不同的手牌");
        }
        Card m1 = findHandCardByUid(actor, materialCardUids.get(0));
        Card m2 = findHandCardByUid(actor, materialCardUids.get(1));
        if (m1 == null || m2 == null) {
            throw new IllegalArgumentException("丈八材料牌必须都在当前手牌中");
        }
        int virtualUid = -900000 - virtualCardSeq;
        Card virtualCard = EquipmentSkillFactory.buildVirtualShaFromMaterials(virtualUid, m1, m2);
        if (natureOverride != null) {
            virtualCard = virtualCard.withNature(natureOverride);
        }
        TargetPlan plan = planStackTargets(actor, virtualCard, targetSeatIds);
        SkillContext declaredCtx = new SkillContext(this, TriggerTiming.CARD_USE_DECLARED)
                .setActor(actor).setTarget(actor).setCard(virtualCard).setCards(List.of(m1, m2))
                .setTargetSeatIds(plan.targets()).setPurpose("zhangba_sha");
        skillEngine.emit(TriggerTiming.CARD_USE_DECLARED, declaredCtx);
        Card finalCard = declaredCtx.getCard() != null ? declaredCtx.getCard() : virtualCard;

        virtualCardSeq++;
        List<Card> materials = List.of(m1, m2);
        actor.getHand().remove(m1);
        actor.getHand().remove(m2);
        for (Card material : materials) {
            if (!state.getDiscardPile().contains(material)) {
                state.getDiscardPile().add(material);
            }
        }
        actor.getTurnFlags().consumeShaDamageBonus();
        actor.getTurnFlags().setShaUsed(actor.getTurnFlags().getShaUsed() + 1);
        actor.getTurnFlags().setShaUsedOrPlayed(true);
        List<Integer> targets = plan.targets();
        eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(), targets.get(0), finalCard, 2,
                Map.of("from", "zhangba", "materialUids", materialCardUids.get(0) + "," + materialCardUids.get(1))));
        for (Integer sid : targets) {
            eventBus.publish(new GameEvent(EventType.CARD_TARGETED, actor.getSeatId(), sid, finalCard, 0,
                    Map.of("from", "zhangba")));
        }
        skillEngine.notifyCardLost(actor, materials, "zhangba_convert");
        resolutionStack.push(new CardFrame(finalCard, actor.getSeatId(), targets, plan.bonusDamage(),
                plan.secondaryTarget(), materials));
        drainResolutionStack();
    }

    /** CARD_CONVERT 主动查询入口（丈八等转化技能在此汇总候选）。 */
    public List<Card> queryConversions(Player actor, int convertSpellId) {
        SkillContext ctx = new SkillContext(this, TriggerTiming.CARD_CONVERT)
                .setActor(actor).setTarget(actor).setPurpose("card_convert")
                .setNumeric("convertSpellId", convertSpellId);
        skillEngine.emit(TriggerTiming.CARD_CONVERT, ctx);
        Object raw = ctx.get("conversions");
        if (raw instanceof List<?> list) {
            List<Card> out = new ArrayList<>();
            for (Object o : list) {
                if (o instanceof Card c) {
                    out.add(c);
                }
            }
            return out;
        }
        return List.of();
    }

    /** ACTIVE_SKILL 统一入口：武将主动技能（M3-2B/C）挂载点。 */
    public boolean triggerActiveSkill(int seatId, String skillKey, List<Integer> targetIds) {
        return triggerActiveSkill(seatId, skillKey, targetIds, null);
    }

    /** 主动技能统一入口（带主动选择的牌 uid 列表，如仁德给出牌列表），供 AI 出牌阶段动作与测试调用。 */
    public boolean triggerActiveSkill(int seatId, String skillKey, List<Integer> targetIds, List<Integer> cardUids) {
        Player owner = state.getSeatById(seatId);
        SkillContext ctx = new SkillContext(this, TriggerTiming.ACTIVE_SKILL)
                .setActor(owner).setTarget(owner).setPurpose(skillKey).setTargetSeatIds(targetIds);
        if (cardUids != null) {
            ctx.put("activeCardUids", List.copyOf(cardUids));
        }
        skillEngine.emit(TriggerTiming.ACTIVE_SKILL, ctx);
        return ctx.getBoolean("handled");
    }

    /** 技能内视为使用虚拟【杀】（支持火/雷属性，不占出牌次数；供平襄等纯虚拟出杀调用）。 */
    public boolean playSkillVirtualSha(Player attacker, Player victim, String nature, String skillKey) {
        if (attacker == null || victim == null || attacker.isDead() || victim.isDead() || state == null
                || state.isGameOver() || attacker.getSeatId() == victim.getSeatId()) {
            return false;
        }
        Card vSha = new Card(-970000 - (virtualCardSeq++), 0, Card.SPELL_SHA, "杀",
                com.sgsreplica.core.sgs.model.Suit.CLUB, 0);
        if (nature != null && !nature.isBlank() && !"normal".equals(nature)) {
            vSha = vSha.withNature(nature);
        }
        if (isTargetProhibited(attacker, victim, vSha)) {
            return false;
        }
        if (!resolutionStack.isEmpty() && !stackDriving) {
            drainResolutionStack();
        }
        eventBus.publish(new GameEvent(EventType.CARD_USE, attacker.getSeatId(), victim.getSeatId(), vSha, 1,
                Map.of("skill", skillKey == null ? "" : skillKey, "virtualSha", "true")));
        eventBus.publish(new GameEvent(EventType.CARD_TARGETED, attacker.getSeatId(), victim.getSeatId(), vSha, 0,
                Map.of("skill", skillKey == null ? "" : skillKey)));
        int depthBefore = resolutionStack.size();
        resolutionStack.push(new CardFrame(vSha, attacker.getSeatId(), List.of(victim.getSeatId()), 0, -1, List.of(
                )));
        runSkillSubFrames(depthBefore);
        return true;
    }

    /**
     * B2 通用技能实体材料转化牌（奇策/战绝/矫诏/慎断兵粮等）：材料可为手牌/装备区/弃牌堆中的实体牌，
     * 走 CardFrame 主结算（含延时锦囊入判定区、材料入弃牌堆与清转化视图），不占普通出牌流程。
     * 仅由技能显式调用，旧池零调用零 trace 影响。
     */
    public boolean playSkillMaterialsCard(Player actor, List<Card> materials, int targetSpellId,
                                          String targetName, String nature, List<Integer> targetSeatIds,
                                          String skillKey) {
        if (actor == null || materials == null || materials.isEmpty() || state == null || state.isGameOver()
                || actor.isDead()) {
            return false;
        }
        List<Card> mats = new ArrayList<>();
        for (Card m : materials) {
            if (m != null && mats.stream().noneMatch(x -> x.getUid() == m.getUid())) {
                mats.add(m);
            }
        }
        if (mats.isEmpty()) {
            return false;
        }
        List<Card> handMats = new ArrayList<>();
        for (Card m : mats) {
            if (actor.getHand().remove(m)) {
                handMats.add(m);
            } else {
                EquipSlot slot = slotOfEquippedCard(actor, m);
                if (slot != null) {
                    removeEquipment(actor, slot, "b2_mat_convert", EquipDest.DETACHED, null);
                } else {
                    state.getDiscardPile().remove(m);
                }
            }
        }
        for (Card m : mats) {
            m.applyConvertView(targetSpellId, targetName, nature, skillKey);
        }
        Card mainCard = mats.get(0);
        List<Integer> ts = new ArrayList<>();
        for (Integer sid : targetSeatIds == null ? List.<Integer>of() : targetSeatIds) {
            Player t = sid == null ? null : state.getSeatById(sid);
            if (t != null && !t.isDead() && !isTargetProhibited(actor, t, mainCard, true)) {
                ts.add(sid);
            }
        }
        if (ts.isEmpty() && targetSeatIds != null && !targetSeatIds.isEmpty()) {
            for (Card m : mats) {
                m.clearConvertView();
                discardCardDirect(m, "b2_mat_no_target");
            }
            return false;
        }
        if (!handMats.isEmpty()) {
            skillEngine.notifyCardLost(actor, List.copyOf(handMats), "b2_mat_convert");
        }
        if (!resolutionStack.isEmpty() && !stackDriving) {
            drainResolutionStack();
        }
        eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(),
                ts.isEmpty() ? 0 : ts.get(0), mainCard, mats.size(),
                Map.of("skill", skillKey == null ? "b2_mat" : skillKey, "convertPlay", "true")));
        for (Integer sid : ts) {
            eventBus.publish(new GameEvent(EventType.CARD_TARGETED, actor.getSeatId(), sid, mainCard, 0,
                    Map.of("skill", skillKey == null ? "b2_mat" : skillKey)));
        }
        int depthBefore = resolutionStack.size();
        resolutionStack.push(new CardFrame(mainCard, actor.getSeatId(), ts, 0, -1, List.copyOf(mats)));
        runSkillSubFrames(depthBefore);
        return true;
    }

    /** B2 通用技能虚拟非延时锦囊（如过河拆桥）：负 uid 元数据牌，结算后不入弃牌堆。 */
    public boolean playSkillVirtualTrick(Player actor, int spellId, String name,
                                         List<Integer> targetSeatIds, String skillKey) {
        if (actor == null || targetSeatIds == null || targetSeatIds.isEmpty() || state == null
                || state.isGameOver() || actor.isDead()) {
            return false;
        }
        List<Integer> ts = new ArrayList<>();
        Card v = newVirtualCardMeta(spellId, name);
        for (Integer sid : targetSeatIds) {
            Player t = sid == null ? null : state.getSeatById(sid);
            if (t != null && !t.isDead() && !isTargetProhibited(actor, t, v, true)) {
                ts.add(sid);
            }
        }
        if (ts.isEmpty()) {
            return false;
        }
        if (!resolutionStack.isEmpty() && !stackDriving) {
            drainResolutionStack();
        }
        eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(), ts.get(0), v, 1,
                Map.of("skill", skillKey == null ? "b2_vtrick" : skillKey, "virtualTrick", "true")));
        for (Integer sid : ts) {
            eventBus.publish(new GameEvent(EventType.CARD_TARGETED, actor.getSeatId(), sid, v, 0, Map.of()));
        }
        int depthBefore = resolutionStack.size();
        resolutionStack.push(new CardFrame(v, actor.getSeatId(), ts, 0, -1, List.of()));
        runSkillSubFrames(depthBefore);
        return true;
    }

    /** 以指定转化规则与原牌材料执行一次出牌（筹汐等动态目标转化）；不合法时恢复原牌并返回 false。 */
    public boolean playCustomConvertedCard(Player actor, Card material, ConversionRule rule,
                                           List<Integer> targetSeatIds) {
        if (actor == null || material == null || rule == null || state == null) {
            return false;
        }
        boolean inHand = actor.getHand().contains(material);
        boolean inOutside = actor.getOutsideCards().contains(material);
        EquipSlot slot = slotOfEquippedCard(actor, material);
        if (!inHand && !inOutside && slot == null) {
            return false;
        }
        TargetPlan plan;
        material.applyConvertView(rule.getTargetSpellId(), rule.getTargetName(), rule.getNature(), rule.getSkillKey(
                ));
        try {
            plan = planStackTargets(actor, material, targetSeatIds == null ? List.of() : targetSeatIds);
        } catch (RuntimeException ex) {
            material.clearConvertView();
            return false;
        }
        if (inHand) {
            actor.getHand().remove(material);
        } else if (slot != null) {
            removeEquipment(actor, slot, "custom_convert", EquipDest.DETACHED, null);
        } else {
            actor.removeOutsideCardAnyGroup(material);
        }
        List<Card> mats = List.of(material);
        if (!runDeclaredPlayGuards(actor, material, mats, "play")) {
            material.clearConvertView();
            discardCardDirect(material, "declared_void");
            return true;
        }
        if (material.isSha()) {
            actor.getTurnFlags().setShaUsed(actor.getTurnFlags().getShaUsed() + 1);
            actor.getTurnFlags().setShaUsedOrPlayed(true);
        }
        eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(),
                plan.targets().isEmpty() ? 0 : plan.targets().get(0), material, 1,
                convertTraceAttrs(material, rule.getSkillKey(), "custom_convert")));
        for (Integer sid : plan.targets()) {
            eventBus.publish(new GameEvent(EventType.CARD_TARGETED, actor.getSeatId(), sid, material, 0,
                    Map.of("converted", "true")));
        }
        if (inHand) {
            skillEngine.notifyCardLost(actor, mats, "custom_convert");
        }
        int depthBefore = resolutionStack.size();
        resolutionStack.push(new CardFrame(material, actor.getSeatId(), plan.targets(), plan.bonusDamage(),
                plan.secondaryTarget(), mats));
        runSkillSubFrames(depthBefore);
        return true;
    }

    /** 将一张虚拟武器牌置入额外武器栏（337/338 神典韦），记录其范围与授予技能 ID。 */
    public Card equipExtraWeapon(Player owner, String name, int range, int grantedSkillId) {
        if (owner == null || state == null) return null;
        Card w = new Card(-960000 - (virtualCardSeq++), 0, 0, name == null ? "武器" : name,
                com.sgsreplica.core.sgs.model.Suit.UNKNOWN, 0);
        owner.getExtraWeapons().add(w);
        state.setGlobalMark("xwpR:" + owner.getSeatId() + ":" + w.getUid(), Math.max(1, range));
        state.setGlobalMark("xwpS:" + owner.getSeatId() + ":" + w.getUid(), Math.max(0, grantedSkillId));
        if (grantedSkillId > 0 && skillEngine != null) {
            skillEngine.grantGeneralSkill(owner.getSeatId(), grantedSkillId);
        }
        eventBus.publish(new GameEvent(EventType.CARD_DRAW, owner.getSeatId(), owner.getSeatId(), w, 1,
                Map.of("action", "extra_weapon_equip")));
        return w;
    }

    /** 移除并销毁指定额外武器牌（不进弃牌堆）；若无其它额外武器授予同技能则回收该技能。 */
    public boolean removeExtraWeapon(Player owner, int cardUid, String reason) {
        if (owner == null || state == null) return false;
        Card found = null;
        for (Card c : owner.getExtraWeapons()) {
            if (c.getUid() == cardUid) { found = c; break; }
        }
        if (found == null) return false;
        owner.getExtraWeapons().remove(found);
        int seat = owner.getSeatId();
        int gs = state.getGlobalMark("xwpS:" + seat + ":" + cardUid);
        state.removeGlobalMark("xwpR:" + seat + ":" + cardUid);
        state.removeGlobalMark("xwpS:" + seat + ":" + cardUid);
        if (gs > 0 && skillEngine != null && !hasExtraWeaponSkillMark(seat, gs)) {
            skillEngine.removeGeneralSkill(seat, gs);
        }
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, owner.getSeatId(), owner.getSeatId(), found, 0,
                Map.of("action", reason == null ? "extra_weapon_destroy" : reason)));
        return true;
    }

    private boolean hasExtraWeaponSkillMark(int seat, int skillId) {
        for (var en : state.getGlobalMarks().entrySet()) {
            if (en.getKey().startsWith("xwpS:" + seat + ":") && en.getValue() != null && en.getValue() == skillId) {
                return true;
            }
        }
        return false;
    }

    /** 销毁角色全部额外武器牌（离场/死亡时调用）。 */
    public int removeAllExtraWeapons(Player owner, String reason) {
        if (owner == null || owner.getExtraWeapons().isEmpty()) return 0;
        int n = 0;
        for (Card c : new ArrayList<>(owner.getExtraWeapons())) {
            if (removeExtraWeapon(owner, c.getUid(), reason)) n++;
        }
        return n;
    }

    /** 弃置玩家区域（手牌/装备区/判定区）里所有牌：供涅槃等“弃置区域里所有的牌”技能复用。 */
    public int clearAllCardsInZones(Player p, String reason) {
        if (p == null || state == null) {
            return 0;
        }
        String tag = reason == null ? "clear_zones" : reason;
        List<Card> handCopy = new ArrayList<>(p.getHand());
        List<Card> judgeCopy = new ArrayList<>(p.getJudgeArea());
        p.getHand().clear();
        p.getJudgeArea().clear();
        for (Card c : handCopy) {
            c.clearConvertView();
            if (!state.getDiscardPile().contains(c)) {
                state.getDiscardPile().add(c);
            }
        }
        for (Card c : judgeCopy) {
            c.clearConvertView();
            if (!state.getDiscardPile().contains(c)) {
                state.getDiscardPile().add(c);
            }
        }
        int equipCount = 0;
        for (EquipSlot slot : EquipSlot.values()) {
            if (p.getEquipment(slot).isPresent()) {
                equipCount++;
                removeEquipment(p, slot, tag, EquipDest.DISCARD, null);
            }
        }
        if (!handCopy.isEmpty()) {
            skillEngine.notifyCardLost(p, List.copyOf(handCopy), tag, true);
        }
        skillEngine.syncEquipmentSkills();
        eventBus.publish(new GameEvent(EventType.CARD_GIVE, p.getSeatId(), 0, null, handCopy.size() + equipCount,
                Map.of("action", tag)));
        return handCopy.size() + judgeCopy.size() + equipCount;
    }

    /** 指定角色的手牌弃置工具（如刚烈来源弃 2 手牌）：移除入弃牌堆、发批次 CARD_LOST 并记事件 trace。 */
    public int discardCardsOf(Player owner, List<Card> cards, String reason) {
        if (owner == null || cards == null || cards.isEmpty() || state == null) {
            return 0;
        }
        List<Card> dropped = new ArrayList<>();
        for (Card c : cards) {
            if (c != null && owner.getHand().remove(c)) {
                discardCardOnce(c);
                dropped.add(c);
            }
        }
        if (!dropped.isEmpty()) {
            skillEngine.notifyCardLost(owner, List.copyOf(dropped), reason == null ? "discard_skill" : reason);
        }
        return dropped.size();
    }

    /** LORD_SKILL / LORD_SKILL_REQUEST 入口（激将/护驾等主公技请求响应挂载点）。 */
    public boolean requestLordSkill(int seatId, String skillKey, List<Integer> targetIds) {
        Player lord = state.getSeatById(seatId);
        SkillContext ctx = new SkillContext(this, TriggerTiming.LORD_SKILL)
                .setActor(lord).setTarget(lord).setPurpose(skillKey).setTargetSeatIds(targetIds);
        skillEngine.emit(TriggerTiming.LORD_SKILL, ctx);
        skillEngine.emit(TriggerTiming.LORD_SKILL_REQUEST, ctx);
        return ctx.getBoolean("handled");
    }

    // ---------- M3-2B P1 通用框架能力：定向交牌 / 观星重排 / 原实例转化 / 非伤害失去体力 / 判定入口 ----------

    /** 定向交牌：把 from 的手牌按目标座位表交给其他存活角色或自己，触发批次失去/获得与 CARD_GIVE 钩子并记 trace。 */
    public int giveCards(Player from, Map<Integer, List<Integer>> giveBySeat, String reason) {
        if (from == null || giveBySeat == null || giveBySeat.isEmpty() || state == null) {
            return 0;
        }
        String tag = reason == null ? "give_cards" : reason;
        TreeMap<Integer, List<Integer>> ordered = new TreeMap<>(giveBySeat);
        Set<Integer> claimedUids = new java.util.HashSet<>();
        Map<Integer, List<Card>> moved = new TreeMap<>();
        List<Card> allGiven = new ArrayList<>();
        for (Map.Entry<Integer, List<Integer>> e : ordered.entrySet()) {
            Player to = state.getSeatById(e.getKey());
            if (to == null || to.isDead() || e.getValue() == null) {
                continue;
            }
            List<Card> got = new ArrayList<>();
            for (Integer uid : e.getValue()) {
                if (uid == null || claimedUids.contains(uid)) {
                    continue;
                }
                Card c = findHandCardByUid(from, uid);
                if (c != null && from.getHand().remove(c)) {
                    claimedUids.add(uid);
                    got.add(c);
                    allGiven.add(c);
                }
            }
            if (!got.isEmpty()) {
                to.getHand().addAll(got);
                moved.put(to.getSeatId(), got);
            }
        }
        if (allGiven.isEmpty()) {
            return 0;
        }
        skillEngine.notifyCardLost(from, List.copyOf(allGiven), tag);
        for (Map.Entry<Integer, List<Card>> e : moved.entrySet()) {
            skillEngine.notifyCardGained(state.getSeatById(e.getKey()), List.copyOf(e.getValue()), tag);
        }
        List<Integer> targetSeats = new ArrayList<>(moved.keySet());
        SkillContext giveCtx = new SkillContext(this, TriggerTiming.CARD_GIVE)
                .setActor(from).setTarget(state.getSeatById(targetSeats.get(0)))
                .setCards(List.copyOf(allGiven)).setTargetSeatIds(targetSeats).setPurpose(tag);
        skillEngine.emit(TriggerTiming.CARD_GIVE, giveCtx);
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("reason", tag);
        attrs.put("count", String.valueOf(allGiven.size()));
        attrs.put("cardUids", joinUids(allGiven));
        attrs.put("toSeats", joinInts(targetSeats));
        eventBus.publish(new GameEvent(EventType.CARD_GIVE, from.getSeatId(), targetSeats.get(0),
                allGiven.get(0), allGiven.size(), attrs));
        return allGiven.size();
    }

    /** 单目标交牌便捷入口。 */
    public int giveCards(Player from, Player to, List<Card> cards, String reason) {
        if (to == null || cards == null) {
            return 0;
        }
        List<Integer> uids = new ArrayList<>();
        for (Card c : cards) {
            if (c != null) {
                uids.add(c.getUid());
            }
        }
        Map<Integer, List<Integer>> map = new TreeMap<>();
        map.put(to.getSeatId(), uids);
        return giveCards(from, map, reason);
    }

    /** 查看牌堆顶 count 张（顶牌在前，只读不改牌堆与随机源）。 */
    public List<Card> peekDrawPileTop(int count) {
        if (state == null || count <= 0) {
            return List.of();
        }
        return state.getDrawPile().peekTopCards(count);
    }

    /**
     * B2-0 亮牌堆顶：从摸牌堆顶取 1 张实体牌（耗尽沿用既有弃牌洗回规则），不触发 DRAW_BUFFER 摸牌数修正，
     * 只发布 CARD_REVEAL 事件；返回 null 表示牌堆与弃牌堆均空。
     */
    public Card takeTopForReveal() {
        if (state == null) {
            return null;
        }
        ensureDeckDrawable(1);
        if (state.getDrawPile().isEmpty()) {
            return null;
        }
        Card c = state.getDrawPile().draw(1).get(0);
        eventBus.publish(new GameEvent(EventType.CARD_REVEAL, state.getCurrentPlayer().getSeatId(), 0, c, 1,
                Map.of("reason", "reveal_top")));
        return c;
    }

    /** B2-0 亮牌获得：把临时亮出的牌放入目标手牌（去重防已在手牌），广播获得牌钩子。 */
    public void giveRevealedToHand(Player target, List<Card> cards) {
        if (target == null || cards == null || state == null) {
            return;
        }
        List<Card> gained = new ArrayList<>();
        for (Card c : cards) {
            if (c != null && target.getHand().stream().noneMatch(h -> h.getUid() == c.getUid())) {
                target.getHand().add(c);
                gained.add(c);
            }
        }
        if (!gained.isEmpty()) {
            eventBus.publish(new GameEvent(EventType.CARD_DRAW, target.getSeatId(), 0, gained.get(0),
                    gained.size(), Map.of("source", "reveal_gain")));
            skillEngine.notifyCardGained(target, gained, "reveal_gain");
        }
    }

    /** B2-0 外部实体牌纯预检可用目标列表（零副作用）：逐座位复用 planStackTargets 校验。 */
    public List<Integer> legalTargetsForExternalCard(Player actor, Card card) {
        List<Integer> out = new ArrayList<>();
        if (actor == null || card == null || state == null || actor.isDead() || state.isGameOver()) {
            return out;
        }
        for (Player p : state.getSeats()) {
            if (p == null || p.isDead()) {
                continue;
            }
            try {
                planStackTargets(actor, card, List.of(p.getSeatId()));
                out.add(p.getSeatId());
            } catch (RuntimeException ignored) {
                // 该座位非合法目标，跳过
            }
        }
        return out;
    }

    /**
     * B2-0 使用一张非手牌区（已由亮牌从牌堆取出）的实体牌：复用 playCard 主结算栈（含范围/出杀次数预检、
     * CARD_USE_DECLARED 钩子、CardFrame 目标结算与收尾入弃牌堆）；预检失败返回 false 且不改动手牌。
     */
    public boolean playExternalCard(Player actor, Card card, List<Integer> targetSeatIds, String sourceTag) {
        if (actor == null || card == null || state == null || actor.isDead() || state.isGameOver()) {
            return false;
        }
        try {
            ensureCanPlayCard();
            if (!resolutionStack.isEmpty() && !stackDriving) {
                drainResolutionStack();
            }
            TargetPlan plan = planStackTargets(actor, card,
                    targetSeatIds == null ? List.of() : targetSeatIds);
            SkillContext declaredCtx = new SkillContext(this, TriggerTiming.CARD_USE_DECLARED)
                    .setActor(actor).setTarget(actor).setCard(card).setCards(List.of(card))
                    .setTargetSeatIds(plan.targets()).setPurpose("play_external_card");
            skillEngine.emit(TriggerTiming.CARD_USE_DECLARED, declaredCtx);
            Card effectiveCard = declaredCtx.getCard() != null ? declaredCtx.getCard() : card;
            recordTurnUsedCard(actor, effectiveCard);
            if (card.isSha()) {
                actor.getTurnFlags().consumeShaDamageBonus();
                actor.getTurnFlags().setShaUsed(actor.getTurnFlags().getShaUsed() + 1);
                actor.getTurnFlags().setShaUsedOrPlayed(true);
            }
            List<Integer> targets = plan.targets();
            List<Integer> frameTargets = effectiveCard.getSpellId() == Card.SPELL_JIEDAO
                    ? new ArrayList<>(List.of(targets.get(0))) : targets;
            Map<String, String> attrs = sourceTag == null || sourceTag.isBlank()
                    ? Map.of("stack", "true") : Map.of("stack", "true", "source", sourceTag);
            eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(),
                    targets.isEmpty() ? 0 : targets.get(0), effectiveCard, 1, attrs));
            for (Integer sid : targets) {
                eventBus.publish(new GameEvent(EventType.CARD_TARGETED, actor.getSeatId(), sid, effectiveCard, 0,
                        Map.of()));
            }
            resolutionStack.push(new CardFrame(effectiveCard, actor.getSeatId(), frameTargets, plan.bonusDamage(),
                    plan.secondaryTarget()));
            drainResolutionStack();
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /** 把指定牌按给定顺序放到牌堆顶，其余牌相对顺序不变（观星保留部分场景；不动 random）。 */
    public void reorderDrawPileTop(Player owner, List<Card> newTopOrder) {
        List<Card> deckNow = state.getDrawPile().snapshot();
        Set<Integer> seen = new java.util.HashSet<>();
        List<Card> resolved = new ArrayList<>();
        if (newTopOrder == null) {
            throw new IllegalArgumentException("牌堆顶重排列表不能为空");
        }
        for (Card c : newTopOrder) {
            if (c == null || !seen.add(c.getUid())) {
                throw new IllegalArgumentException("牌堆顶重排包含空牌或重复 uid");
            }
            Card found = findInListByUid(deckNow, c.getUid());
            if (found == null) {
                throw new IllegalArgumentException("牌堆顶重排包含不在牌堆的牌: " + c.getUid());
            }
            resolved.add(found);
        }
        state.getDrawPile().moveToTopOrder(resolved);
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("topUids", joinUids(resolved));
        attrs.put("bottomUids", "");
        eventBus.publish(new GameEvent(EventType.CARD_REORDER, owner != null ? owner.getSeatId() : 0, 0,
                resolved.isEmpty() ? null : resolved.get(0), resolved.size(), attrs));
    }

    /** 观星整组重排：topOrder 依序放回顶，bottomOrder 放回牌堆底；两者并集必须与 viewed 完全一致。 */
    public void reorderDrawPileTop(Player owner, List<Card> viewed, List<Card> topOrder, List<Card> bottomOrder) {
        List<Card> top = topOrder == null ? List.of() : topOrder;
        List<Card> bottom = bottomOrder == null ? List.of() : bottomOrder;
        List<Card> view = viewed == null ? List.of() : viewed;
        if (top.size() + bottom.size() != view.size()) {
            throw new IllegalArgumentException("观星重排牌数与查看牌数不一致");
        }
        Set<Integer> viewUids = new java.util.HashSet<>();
        for (Card c : view) {
            viewUids.add(c.getUid());
        }
        Set<Integer> placedUids = new java.util.HashSet<>();
        List<Card> realTop = new ArrayList<>();
        List<Card> realBottom = new ArrayList<>();
        List<Card> deckTopNow = state.getDrawPile().peekTopCards(view.size());
        if (deckTopNow.size() != view.size()) {
            throw new IllegalStateException("牌堆顶牌数不足，无法按原查看结果重排");
        }
        for (int i = 0; i < view.size(); i++) {
            if (deckTopNow.get(i).getUid() != view.get(i).getUid()) {
                throw new IllegalStateException("牌堆顶已变化，拒绝过期观星重排");
            }
        }
        for (Card c : top) {
            if (c == null || !viewUids.contains(c.getUid()) || !placedUids.add(c.getUid())) {
                throw new IllegalArgumentException("观星顶部牌列表非法或重复");
            }
            realTop.add(findInListByUid(deckTopNow, c.getUid()));
        }
        for (Card c : bottom) {
            if (c == null || !viewUids.contains(c.getUid()) || !placedUids.add(c.getUid())) {
                throw new IllegalArgumentException("观星底部牌列表非法或重复");
            }
            realBottom.add(findInListByUid(deckTopNow, c.getUid()));
        }
        state.getDrawPile().reorderTop(realTop, realBottom);
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("topUids", joinUids(realTop));
        attrs.put("bottomUids", joinUids(realBottom));
        eventBus.publish(new GameEvent(EventType.CARD_REORDER, owner != null ? owner.getSeatId() : 0, 0,
                realTop.isEmpty() ? null : realTop.get(0), view.size(), attrs));
    }

    private static Card findInListByUid(List<Card> list, int uid) {
        for (Card c : list) {
            if (c != null && c.getUid() == uid) {
                return c;
            }
        }
        return null;
    }

    private static String joinUids(List<Card> cards) {
        List<Integer> uids = new ArrayList<>();
        for (Card c : cards) {
            uids.add(c.getUid());
        }
        return joinInts(uids);
    }

    private static String joinInts(List<Integer> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(values.get(i));
        }
        return sb.toString();
    }

    /** 查询指定角色在当前目标牌与用途下可用的转化规则列表（不创建任何 Card 实例）。 */
    /** 技能声明一条多材料转化规则时登记目标牌（无监听的旧池永不登记，保证零额外事件）。 */
    public void markMultiMaterialConversionRule(int targetSpellId) {
        multiMaterialConvertTargets.add(targetSpellId);
    }

    public boolean hasMultiMaterialConversionRule(int targetSpellId) {
        return multiMaterialConvertTargets.contains(targetSpellId);
    }

    public List<ConversionRule> queryConversionRules(Player actor, int targetSpellId, String purpose) {
        return skillEngine.queryConversionRules(actor, targetSpellId, purpose);
    }

    /** 查询可用于转化的真实原牌列表（手牌优先，按规则允许含装备区牌，去重返回原 Card 实例）。 */
    public List<Card> queryConvertibleMaterials(Player actor, int targetSpellId, String purpose) {
        List<ConversionRule> rules = queryConversionRules(actor, targetSpellId, purpose);
        List<Card> out = new ArrayList<>();
        if (actor == null || rules.isEmpty()) {
            return out;
        }
        List<Card> pool = new ArrayList<>(actor.getHand());
        boolean anyEquip = false;
        for (ConversionRule r : rules) {
            if (r.isAllowEquip()) {
                anyEquip = true;
                break;
            }
        }
        if (anyEquip) {
            for (EquipSlot slot : EquipSlot.values()) {
                actor.getEquipment(slot).ifPresent(eq -> pool.add(eq.getCard()));
            }
        }
        for (Card oc : actor.getOutsideCards()) {
            if (pool.stream().noneMatch(x -> x.getUid() == oc.getUid())) {
                pool.add(oc);
            }
        }
        Set<Integer> seen = new java.util.HashSet<>();
        for (Card c : pool) {
            if (c == null || !seen.add(c.getUid()) || c.hasConvertView()) {
                continue;
            }
            if (findMatchingRule(actor, c, rules) != null) {
                out.add(c);
            }
        }
        return out;
    }

    private static ConversionRule findMatchingRule(Player actor, Card card, List<ConversionRule> rules) {
        for (ConversionRule r : rules) {
            if (!ruleZoneMatches(actor, r, card)) {
                continue;
            }
            if (r.supportsMaterialCount(1) && r.matches(card)) {
                return r;
            }
        }
        return null;
    }

    private static boolean ruleZoneMatches(Player actor, ConversionRule rule, Card card) {
        if (rule.getOutsideSkillId() > 0) {
            return actor.getOutsideCardsForSkill(rule.getOutsideSkillId()).stream()
                    .anyMatch(c -> c.getUid() == card.getUid());
        }
        if (rule.isEquipOnly()) {
            return slotOfEquippedCard(actor, card) != null;
        }
        if (findInListByUid(actor.getHand(), card.getUid()) != null) {
            return true;
        }
        return rule.isAllowEquip() && slotOfEquippedCard(actor, card) != null;
    }

    /** 预检能否用给定原牌转化出牌（零副作用，失败返回 false）。 */
    public boolean canPlayConvertedCard(int targetSpellId, List<Integer> materialCardUids,
                                        List<Integer> targetSeatIds) {
        try {
            validateConvertedPlay(targetSpellId, materialCardUids, targetSeatIds);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void playConvertedCard(List<Integer> materialCardUids, List<Integer> targetSeatIds) {
        playConvertedCard(Card.SPELL_SHA, materialCardUids, targetSeatIds);
    }

    /** 原实例转化主动出牌：不新建 Card 实例，直接给材料原牌启用临时视图并在入弃牌堆时恢复。 */
    public void playConvertedCard(int targetSpellId, List<Integer> materialCardUids, List<Integer> targetSeatIds) {
        TargetPlan plan = validateConvertedPlay(targetSpellId, materialCardUids, targetSeatIds);
        Player actor = state.getCurrentPlayer();
        if (!resolutionStack.isEmpty()) {
            drainResolutionStack();
        }
        List<ConversionRule> rules = queryConversionRules(actor, targetSpellId, "play");
        ConversionRule rule = findSinglePlayRule(actor, materialCardUids, rules);
        List<Card> materials = resolveMaterialsForRule(actor, materialCardUids, rule);
        Card mainCard = materials.get(0);

        List<Card> handMaterials = new ArrayList<>();
        for (Card m : materials) {
            if (actor.getHand().remove(m)) {
                handMaterials.add(m);
            } else {
                EquipSlot slot = slotOfEquippedCard(actor, m);
                if (slot != null) {
                    removeEquipment(actor, slot, "convert_play", EquipDest.DETACHED, null);
                } else {
                    actor.removeOutsideCardAnyGroup(m);
                }
            }
        }
        boolean redPair = materialsArePairOfColor(rule, materials, true);
        int pairBonus = redPair ? rule.getRedPairBonus() : 0;
        if (pairBonus > 0) {
            mainCard.setViewBonusAmount(pairBonus);
            plan = new TargetPlan(plan.targets(), plan.bonusDamage() + pairBonus, plan.secondaryTarget());
        }
        for (Card m : materials) {
            m.applyConvertView(rule.getTargetSpellId(), rule.getTargetName(), rule.getNature(), rule.getSkillKey());
        }
        if (!runDeclaredPlayGuards(actor, mainCard, materials, "play")) {
            for (Card m : materials) {
                discardCardDirect(m, "declared_void");
            }
            if (!handMaterials.isEmpty()) {
                skillEngine.notifyCardLost(actor, List.copyOf(handMaterials), "declared_void");
            }
            return;
        }
        SkillContext declaredCtx = new SkillContext(this, TriggerTiming.CARD_USE_DECLARED)
                .setActor(actor).setTarget(actor).setCard(mainCard).setCards(List.copyOf(materials))
                .setTargetSeatIds(plan.targets()).setPurpose("convert_play");
        skillEngine.emit(TriggerTiming.CARD_USE_DECLARED, declaredCtx);
        Card finalCard = declaredCtx.getCard() != null ? declaredCtx.getCard() : mainCard;
        if (mainCard.isSha()) {
            actor.getTurnFlags().consumeShaDamageBonus();
            actor.getTurnFlags().setShaUsed(actor.getTurnFlags().getShaUsed() + 1);
            actor.getTurnFlags().setShaUsedOrPlayed(true);
        }
        TreeMap<String, String> attrs = convertTraceAttrs(mainCard, rule.getSkillKey(), "play");
        eventBus.publish(new GameEvent(EventType.CARD_USE, actor.getSeatId(),
                plan.targets().isEmpty() ? 0 : plan.targets().get(0), mainCard, materials.size(), attrs));
        for (Integer sid : plan.targets()) {
            eventBus.publish(new GameEvent(EventType.CARD_TARGETED, actor.getSeatId(), sid, mainCard, 0,
                    Map.of("converted", "true", "suit", mainCard.getSuit().name())));
        }
        if (!handMaterials.isEmpty()) {
            skillEngine.notifyCardLost(actor, handMaterials, "convert_play");
        }
        List<Integer> convTargets = new ArrayList<>(plan.targets());
        if (declaredCtx.get("b2TargetSeatOverride") instanceof List<?> ovr2 && !ovr2.isEmpty()) {
            List<Integer> tmpT = new ArrayList<>();
            for (Object o : ovr2) {
                if (o instanceof Integer si && !tmpT.contains(si)) {
                    tmpT.add(si);
                }
            }
            if (!tmpT.isEmpty()) {
                convTargets = tmpT;
            }
        }
        int convSourceSeat = actor.getSeatId();
        if (declaredCtx.get("b2UserSeatOverride") instanceof Integer uoInt2 && uoInt2 > 0) {
            Player candU = state.getSeatById(uoInt2);
            if (candU != null && !candU.isDead()) {
                convSourceSeat = candU.getSeatId();
            }
        }
        List<Integer> frameTargets = finalCard.getSpellId() == Card.SPELL_JIEDAO
                ? new ArrayList<>(List.of(convTargets.get(0))) : convTargets;
        resolutionStack.push(new CardFrame(finalCard, convSourceSeat, frameTargets, plan.bonusDamage(),
                plan.secondaryTarget(), materials));
        drainResolutionStack();
        if (rule.isBlackPairDiscardCurrent() && materialsArePairOfColor(rule, materials, false)
                && !state.isGameOver()) {
            Player cur = state.getCurrentPlayer();
            if (cur != null && !cur.isDead()) {
                discardOneCardFromCurrentTurn(actor, cur, "longhun_black_pair");
            }
        }
    }

    private static boolean materialsArePairOfColor(ConversionRule rule, List<Card> materials, boolean red) {
        if (rule == null || materials == null || materials.size() != 2) {
            return false;
        }
        return red ? (materials.get(0).isRed() && materials.get(1).isRed())
                : (materials.get(0).isBlack() && materials.get(1).isBlack());
    }

    private TargetPlan validateConvertedPlay(int targetSpellId, List<Integer> materialCardUids,
                                       List<Integer> targetSeatIds) {
        ensureCanPlayCard();
        Player actor = state.getCurrentPlayer();
        List<ConversionRule> rules = queryConversionRules(actor, targetSpellId, "play");
        ConversionRule rule = findSinglePlayRule(actor, materialCardUids, rules);
        List<Card> materials = resolveMaterialsForRule(actor, materialCardUids, rule);
        Card mainCard = materials.get(0);
        mainCard.applyConvertView(rule.getTargetSpellId(), rule.getTargetName(), rule.getNature(), rule.getSkillKey(
                ));
        try {
            return planStackTargets(actor, mainCard, targetSeatIds == null ? List.of() : targetSeatIds);
        } finally {
            for (Card m : materials) {
                m.clearConvertView();
            }
        }
    }

    private ConversionRule findSinglePlayRule(Player actor, List<Integer> uids, List<ConversionRule> rules) {
        if (uids == null || uids.isEmpty() || hasDuplicate(uids)) {
            throw new IllegalArgumentException("转化材料张数非法或 uid 重复");
        }
        List<Card> raw = new ArrayList<>();
        for (Integer uid : uids) {
            Card c = findMaterialCardByUid(actor, uid);
            if (c == null) {
                throw new IllegalArgumentException("转化材料不在本人手牌/装备/允许外挂牌区: " + uid);
            }
            raw.add(c);
        }
        for (ConversionRule r : rules) {
            if (!r.supportsMaterialCount(uids.size())) {
                continue;
            }
            if (r.isSameMaterialSuit() && raw.stream()
                    .anyMatch(m -> m.getEffectiveSuit() != raw.get(0).getEffectiveSuit())) {
                continue;
            }
            boolean allMatch = true;
            for (Card m : raw) {
                if (!r.matches(m) || !ruleZoneMatches(actor, r, m)) {
                    allMatch = false;
                    break;
                }
            }
            if (allMatch) {
                return r;
            }
        }
        throw new IllegalArgumentException("没有匹配材料条件的转化规则");
    }

    private List<Card> resolveMaterialsForRule(Player actor, List<Integer> uids, ConversionRule rule) {
        List<Card> out = new ArrayList<>();
        for (Integer uid : uids) {
            Card c = findMaterialCardByUid(actor, uid);
            if (c == null || !ruleZoneMatches(actor, rule, c) || !rule.matches(c)) {
                throw new IllegalArgumentException("转化材料不在允许区域或不符合规则: " + uid);
            }
            out.add(c);
        }
        return out;
    }

    private static EquipSlot slotOfEquippedCard(Player owner, Card card) {
        for (EquipSlot slot : EquipSlot.values()) {
            Optional<Equipment> eq = owner.getEquipment(slot);
            if (eq.isPresent() && eq.get().getCard().getUid() == card.getUid()) {
                return slot;
            }
        }
        return null;
    }

    private static TreeMap<String, String> convertTraceAttrs(Card card, String skillKey, String stage) {
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("converted", "true");
        attrs.put("stage", stage);
        attrs.put("skill", skillKey == null ? "" : skillKey);
        attrs.put("origSpellId", String.valueOf(card.getOriginalSpellId()));
        attrs.put("origName", card.getOriginalName());
        attrs.put("suit", card.getSuit().name());
        attrs.put("number", String.valueOf(card.getNumber()));
        return attrs;
    }

    /** 统一响应转化消耗口：龙胆杀当闪/闪当杀、倾国黑牌当闪、武圣红牌当杀在杀闪/决斗/南蛮等响应中共用。 */
    public int respondWithConvertedCards(Player responder, Player other, int targetSpellId,
                                         String responseKind, String reqPurpose, int maxNeeded) {
        if (responder == null || responder.isDead() || maxNeeded <= 0 || state == null) {
            return 0;
        }
        List<ConversionRule> rules = queryConversionRules(responder, targetSpellId, responseKind);
        List<Card> pool = new ArrayList<>();
        for (Card c : queryConvertibleMaterials(responder, targetSpellId, responseKind)) {
            if (findMatchingRule(responder, c, rules) != null) {
                pool.add(c);
            }
        }
        if (pool.isEmpty()) {
            return 0;
        }
        if (maxNeeded == 1 && rules.stream().anyMatch(r -> r.getMaxMaterialCount() > 1)) {
            return respondWithConvertedMaterials(responder, other, targetSpellId,
                    responseKind, reqPurpose, pool, rules);
        }
        int maxPick = Math.min(maxNeeded, pool.size());
        RequestType reqType = targetSpellId == Card.SPELL_SHA ? RequestType.SHA
                : (targetSpellId == Card.SPELL_TAO ? RequestType.PEACH : RequestType.SHAN);
        TreeMap<String, String> reqAttrs = new TreeMap<>();
        reqAttrs.put("purpose", reqPurpose == null ? responseKind + "_convert" : reqPurpose);
        reqAttrs.put("convertTarget", String.valueOf(targetSpellId));
        reqAttrs.put("needCount", String.valueOf(maxNeeded));
        Request req = Request.of(reqType, responder.getSeatId(),
                other != null ? other.getSeatId() : responder.getSeatId(), responder.getSeatId(),
                pool, 0, maxPick, reqAttrs);
        RequestDecision d = askController(responder.getSeatId(), req);
        List<Integer> uids = d.getSelectedCardUids();
        if (uids == null || uids.isEmpty() || "pass".equals(d.getAction())) {
            return 0;
        }
        List<Card> used = new ArrayList<>();
        List<Card> handUsed = new ArrayList<>();
        Set<Integer> seen = new java.util.HashSet<>();
        for (Integer uid : uids) {
            if (uid == null || !seen.add(uid) || used.size() >= maxPick) {
                continue;
            }
            Card m = findInListByUid(pool, uid);
            if (m == null || !responder.getHand().contains(m)
                    && slotOfEquippedCard(responder, m) == null) {
                continue;
            }
            ConversionRule rule = findMatchingRule(responder, m, rules);
            if (rule == null) {
                continue;
            }
            if (responder.getHand().remove(m)) {
                handUsed.add(m);
            } else {
                EquipSlot slot = slotOfEquippedCard(responder, m);
                if (slot != null) {
                    removeEquipment(responder, slot, "convert_response", EquipDest.DETACHED, null);
                } else {
                    continue;
                }
            }
            m.applyConvertView(targetSpellId, rule.getTargetName(), rule.getNature(), rule.getSkillKey());
            if (!runDeclaredPlayGuards(responder, m, List.of(m), responseKind)) {
                discardCardDirect(m, "declared_void");
                if (handUsed.remove(m)) {
                    skillEngine.notifyCardLost(responder, List.of(m), "declared_void");
                }
                continue;
            }
            if (targetSpellId == Card.SPELL_SHAN) {
                notifyShanUsedOrPlayed(responder, m, "convert_shan");
            }
            TreeMap<String, String> attrs = convertTraceAttrs(m, rule.getSkillKey(), "respond");
            attrs.put("respond", responseKind == null ? "" : responseKind);
            eventBus.publish(new GameEvent(EventType.CARD_PLAY, responder.getSeatId(),
                    other != null ? other.getSeatId() : 0, m, 1, attrs));
            m.clearConvertView();
            discardCardOnce(m);
            skillEngine.notifyB2CardUseOrPlay(responder, m, "respond_convert");
            used.add(m);
        }
        if (!handUsed.isEmpty()) {
            skillEngine.notifyCardLost(responder, List.copyOf(handUsed), "convert_response");
        }
        if (!used.isEmpty() && targetSpellId == Card.SPELL_SHA) {
            responder.getTurnFlags().setShaUsedOrPlayed(true);
        }
        return used.size();
    }

    /** 龙魂式 1~2 张同花色材料视为单次响应牌：多材料只计 1 张响应，双黑附加弃当前回合角色一张牌。 */
    private int respondWithConvertedMaterials(Player responder, Player other, int targetSpellId,
                                              String responseKind, String reqPurpose,
                                              List<Card> pool, List<ConversionRule> rules) {
        TreeMap<String, String> reqAttrs = new TreeMap<>();
        reqAttrs.put("purpose", reqPurpose == null ? responseKind + "_convert" : reqPurpose);
        reqAttrs.put("convertTarget", String.valueOf(targetSpellId));
        reqAttrs.put("needCount", "1");
        RequestType reqType = targetSpellId == Card.SPELL_SHA ? RequestType.SHA
                : (targetSpellId == Card.SPELL_TAO ? RequestType.PEACH : RequestType.SHAN);
        Request req = Request.of(reqType, responder.getSeatId(),
                other != null ? other.getSeatId() : responder.getSeatId(), responder.getSeatId(),
                pool, 1, Math.min(2, pool.size()), reqAttrs);
        RequestDecision d = askController(responder.getSeatId(), req);
        List<Integer> uids = d.getSelectedCardUids();
        ConversionRule rule = null;
        try {
            rule = findSinglePlayRule(responder, uids, rules);
        } catch (RuntimeException ignored) {
            // 控制器选择非法时退回首张单材料合法牌
        }
        if (rule == null) {
            for (Card c : pool) {
                ConversionRule one = findMatchingRule(responder, c, rules);
                if (one != null) {
                    uids = List.of(c.getUid());
                    rule = one;
                    break;
                }
            }
        }
        if (rule == null) {
            return 0;
        }
        List<Card> materials = new ArrayList<>();
        List<Card> handUsed = new ArrayList<>();
        Set<Integer> seen = new java.util.HashSet<>();
        for (Integer uid : uids) {
            if (uid == null || !seen.add(uid)) {
                continue;
            }
            Card m = findInListByUid(pool, uid);
            if (m == null) {
                continue;
            }
            if (responder.getHand().remove(m)) {
                handUsed.add(m);
                materials.add(m);
            } else {
                EquipSlot slot = slotOfEquippedCard(responder, m);
                if (slot != null && removeEquipment(responder, slot, "convert_response",
                        EquipDest.DETACHED, null).isPresent()) {
                    materials.add(m);
                }
            }
        }
        if (materials.isEmpty()) {
            return 0;
        }
        Card main = materials.get(0);
        int pairBonus = materialsArePairOfColor(rule, materials, true) ? rule.getRedPairBonus() : 0;
        main.setViewBonusAmount(pairBonus);
        for (Card m : materials) {
            m.applyConvertView(targetSpellId, rule.getTargetName(), rule.getNature(), rule.getSkillKey());
        }
        if (!runDeclaredPlayGuards(responder, main, materials, responseKind)) {
            for (Card m : materials) {
                discardCardDirect(m, "declared_void");
            }
            if (!handUsed.isEmpty()) {
                skillEngine.notifyCardLost(responder, handUsed, "declared_void");
            }
            return 0;
        }
        if (targetSpellId == Card.SPELL_SHAN) {
            notifyShanUsedOrPlayed(responder, main, "convert_shan");
        }
        TreeMap<String, String> attrs = convertTraceAttrs(main, rule.getSkillKey(), "respond");
        attrs.put("respond", responseKind == null ? "" : responseKind);
        attrs.put("materialCount", String.valueOf(materials.size()));
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, responder.getSeatId(),
                other != null ? other.getSeatId() : 0, main, materials.size(), attrs));
        for (Card m : materials) {
            m.clearConvertView();
            discardCardOnce(m);
        }
        if (!handUsed.isEmpty()) {
            skillEngine.notifyCardLost(responder, handUsed, "convert_response");
        }
        if (rule.isBlackPairDiscardCurrent() && materialsArePairOfColor(rule, materials, false)
                && !state.isGameOver()) {
            Player cur = state.getCurrentPlayer();
            if (cur != null && !cur.isDead()) {
                discardOneCardFromCurrentTurn(responder, cur, "longhun_black_pair");
            }
        }
        if (targetSpellId == Card.SPELL_SHA) {
            responder.getTurnFlags().setShaUsedOrPlayed(true);
        }
        return 1;
    }

    private void discardCardOnce(Card card) {
        if (card == null || hasCardUidInList(state.getDiscardPile(), card.getUid())) {
            return;
        }
        for (Player p : state.getSeats()) {
            if (p.getHand().contains(card) || slotOfEquippedCard(p, card) != null) {
                return;
            }
        }
        state.getDiscardPile().add(card);
        skillEngine.notifyB2DiscardBatch(List.of(card), null, "discard_once");
    }

    private static boolean hasCardUidInList(List<Card> list, int uid) {
        for (Card c : list) {
            if (c != null && c.getUid() == uid) {
                return true;
            }
        }
        return false;
    }

    /** 主公技代打杀入口：发 LORD_SKILL_REQUEST 收集 CardOffer，消耗提供者手牌杀并广播代打事件。 */
    public int performLordProxySha(Player lord, String responsePurpose, int needed) {
        return performLordProxyCard(lord, Card.SPELL_SHA, responsePurpose, needed, "jijiang");
    }

    /** 主公技代打通用入口：按 targetSpellId 区分杀/闪并走 LORD_SKILL_REQUEST 收集盟友原手牌，返回实际代打张数。 */
    public int performLordProxyCard(Player lord, int targetSpellId, String responsePurpose, int needed,
                                    String proxyKey) {
        if (lord == null || lord.isDead() || needed <= 0 || state == null) {
            return 0;
        }
        String tag = proxyKey == null ? "proxy" : proxyKey;
        String purpose = targetSpellId == Card.SPELL_SHAN ? "proxy_shan" : "proxy_sha";
        SkillContext ctx = new SkillContext(this, TriggerTiming.LORD_SKILL_REQUEST)
                .setActor(lord).setTarget(lord).setPurpose(purpose)
                .setNumeric("needed", needed).setNumeric("targetSpellId", targetSpellId)
                .setFlag("proxyRequest", true).put("responsePurpose",
                        responsePurpose == null ? "sha" : responsePurpose);
        skillEngine.emit(TriggerTiming.LORD_SKILL_REQUEST, ctx);
        Object raw = ctx.get("proxyOffers");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (Object o : list) {
            if (count >= needed || !(o instanceof CardOffer offer)) {
                continue;
            }
            Card c = offer.card();
            Player owner = offer.owner();
            if (owner == null || c == null || owner.isDead() || !matchesLordProxyCard(c, targetSpellId)
                    || !owner.getHand().remove(c)) {
                continue;
            }
            discardCardOnce(c);
            skillEngine.notifyB2CardUseOrPlay(owner, c, "respond_proxy");
            TreeMap<String, String> attrs = new TreeMap<>();
            attrs.put("respond", responsePurpose == null ? "sha" : responsePurpose);
            attrs.put("proxy", tag);
            attrs.put("proxySeat", String.valueOf(owner.getSeatId()));
            attrs.put("lordSeat", String.valueOf(lord.getSeatId()));
            eventBus.publish(new GameEvent(EventType.CARD_PLAY, owner.getSeatId(), lord.getSeatId(), c, 1, attrs));
            skillEngine.notifyCardLost(owner, List.of(c), tag);
            count++;
        }
        if (count > 0 && targetSpellId == Card.SPELL_SHA) {
            lord.getTurnFlags().setShaUsedOrPlayed(true);
        }
        return count;
    }

    private static boolean matchesLordProxyCard(Card c, int targetSpellId) {
        if (targetSpellId == Card.SPELL_SHAN) {
            return c.getOriginalSpellId() == Card.SPELL_SHAN && !c.hasConvertView();
        }
        if (targetSpellId == Card.SPELL_TAO) {
            return c.getOriginalSpellId() == Card.SPELL_TAO && !c.hasConvertView();
        }
        return c.getOriginalSpellId() == Card.SPELL_SHA && !c.hasConvertView();
    }

    /** 主动激将出杀（刘备回合内主动入口）：预检目标与杀次数，蜀势力盟友代出 1 张手牌杀并计刘备 shaUsed。 */
    public void playLordProxySha(List<Integer> targetSeatIds) {
        if (!tryPlayLordProxySha(targetSeatIds)) {
            throw new IllegalStateException("激将未获得蜀势力角色代打杀或当前条件不满足");
        }
    }

    /** 尝试主动激将出杀：目标/次数非法抛异常；无盟友代打时返回 false 且零消耗。 */
    public boolean tryPlayLordProxySha(List<Integer> targetSeatIds) {
        ensureCanPlayCard();
        if (!resolutionStack.isEmpty()) {
            drainResolutionStack();
        }
        Player lord = state.getCurrentPlayer();
        if (lord.getIdentity() != com.sgsreplica.core.sgs.model.Identity.LORD) {
            return false;
        }
        Card probe = new Card(0, 0, Card.SPELL_SHA, "杀",
                com.sgsreplica.core.sgs.model.Suit.CLUB, 7);
        TargetPlan plan;
        try {
            plan = planStackTargets(lord, probe, targetSeatIds == null ? List.of() : targetSeatIds);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            return false;
        }
        SkillContext probeCtx = new SkillContext(this, TriggerTiming.LORD_SKILL_REQUEST)
                .setActor(lord).setTarget(lord).setPurpose("proxy_sha_play")
                .setNumeric("needed", 1).setNumeric("targetSpellId", Card.SPELL_SHA)
                .setFlag("proxyRequest", true).setFlag("probeOnly", true);
        skillEngine.emit(TriggerTiming.LORD_SKILL_REQUEST, probeCtx);
        if (!probeCtx.getBoolean("canProxy")) {
            return false;
        }
        SkillContext askCtx = new SkillContext(this, TriggerTiming.LORD_SKILL_REQUEST)
                .setActor(lord).setTarget(lord).setPurpose("proxy_sha_play")
                .setNumeric("needed", 1).setNumeric("targetSpellId", Card.SPELL_SHA)
                .setFlag("proxyRequest", true).put("responsePurpose", "active_play");
        skillEngine.emit(TriggerTiming.LORD_SKILL_REQUEST, askCtx);
        Object raw = askCtx.get("proxyOffers");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            return false;
        }
        for (Object o : list) {
            if (!(o instanceof CardOffer offer)) {
                continue;
            }
            Card c = offer.card();
            Player ally = offer.owner();
            if (ally == null || c == null || ally.isDead()
                    || !matchesLordProxyCard(c, Card.SPELL_SHA) || !ally.getHand().remove(c)) {
                continue;
            }
            lord.getTurnFlags().consumeShaDamageBonus();
            lord.getTurnFlags().setShaUsed(lord.getTurnFlags().getShaUsed() + 1);
            lord.getTurnFlags().setShaUsedOrPlayed(true);
            SkillContext declaredCtx = new SkillContext(this, TriggerTiming.CARD_USE_DECLARED)
                    .setActor(lord).setTarget(lord).setCard(c).setCards(List.of(c))
                    .setTargetSeatIds(plan.targets()).setPurpose("jijiang_play");
            skillEngine.emit(TriggerTiming.CARD_USE_DECLARED, declaredCtx);
            Card finalCard = declaredCtx.getCard() != null ? declaredCtx.getCard() : c;
            TreeMap<String, String> attrs = convertTraceAttrs(c, "jijiang", "play");
            attrs.put("proxy", "jijiang");
            attrs.put("proxySeat", String.valueOf(ally.getSeatId()));
            attrs.put("lordSeat", String.valueOf(lord.getSeatId()));
            eventBus.publish(new GameEvent(EventType.CARD_USE, lord.getSeatId(), plan.targets().get(0),
                    finalCard, 1, attrs));
            for (Integer sid : plan.targets()) {
                eventBus.publish(new GameEvent(EventType.CARD_TARGETED, lord.getSeatId(), sid, finalCard, 0,
                        Map.of("proxy", "jijiang", "proxySeat", String.valueOf(ally.getSeatId()))));
            }
            skillEngine.notifyCardLost(ally, List.of(c), "jijiang_play");
            List<Integer> frameTargets = new ArrayList<>(plan.targets());
            resolutionStack.push(new CardFrame(finalCard, lord.getSeatId(), frameTargets, plan.bonusDamage(),
                    plan.secondaryTarget()));
            drainResolutionStack();
            return true;
        }
        return false;
    }

    /** 濒死急救转化桃消耗：对原实例启用临时桃视图、记录原花色点数 trace、入弃牌堆并回复体力。 */
    public boolean consumeConvertedTaoInDying(Player responder, Player victim, Card chosen) {
        if (responder == null || victim == null || chosen == null || state == null) {
            return false;
        }
        List<ConversionRule> rules = queryConversionRules(responder, Card.SPELL_TAO, "dying_peach");
        ConversionRule rule = findMatchingRule(responder, chosen, rules);
        if (rule == null) {
            return false;
        }
        boolean fromHand = responder.getHand().remove(chosen);
        if (!fromHand) {
            EquipSlot slot = slotOfEquippedCard(responder, chosen);
            if (slot == null) {
                return false;
            }
            removeEquipment(responder, slot, "ji_jiu", EquipDest.DETACHED, null);
        }
        chosen.applyConvertView(rule.getTargetSpellId(), rule.getTargetName(), rule.getNature(), rule.getSkillKey());
        if (!runDeclaredPlayGuards(responder, chosen, List.of(chosen), "dying_peach")) {
            discardCardDirect(chosen, "declared_void");
            if (fromHand) {
                skillEngine.notifyCardLost(responder, List.of(chosen), "declared_void");
            }
            return false;
        }
        TreeMap<String, String> attrs = convertTraceAttrs(chosen, rule.getSkillKey(), "respond");
        attrs.put("respond", "dying_peach");
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, responder.getSeatId(),
                victim.getSeatId(), chosen, 1, attrs));
        chosen.clearConvertView();
        discardCardOnce(chosen);
        if (fromHand) {
            skillEngine.notifyCardLost(responder, List.of(chosen), "ji_jiu");
        }
        recoverHp(victim, responder, 1, "dying_save");
        return true;
    }

    /** 濒死多材料转化桃（龙魂双红桃回复值 +1）：1~2 张同花色牌只算一次求桃响应。 */
    public boolean consumeConvertedTaoInDying(Player responder, Player victim,
                                              List<Integer> uids, List<Card> candidates) {
        if (responder == null || victim == null || uids == null || uids.isEmpty() || candidates == null) {
            return false;
        }
        List<ConversionRule> rules = queryConversionRules(responder, Card.SPELL_TAO, "dying_peach");
        ConversionRule rule = null;
        try {
            rule = findSinglePlayRule(responder, uids, rules);
        } catch (RuntimeException ignored) {
            // 退回单张匹配
        }
        if (rule == null) {
            for (Integer uid : uids) {
                Card c = findInListByUid(candidates, uid);
                if (c != null) {
                    rule = findMatchingRule(responder, c, rules);
                    if (rule != null) {
                        uids = List.of(uid);
                        break;
                    }
                }
            }
        }
        if (rule == null) {
            return false;
        }
        List<Card> materials = new ArrayList<>();
        for (Integer uid : uids) {
            Card c = findInListByUid(candidates, uid);
            if (c == null) {
                continue;
            }
            if (responder.getHand().remove(c)) {
                materials.add(c);
            } else {
                EquipSlot slot = slotOfEquippedCard(responder, c);
                if (slot != null && removeEquipment(responder, slot, "dying_peach_convert",
                        EquipDest.DETACHED, null).isPresent()) {
                    materials.add(c);
                }
            }
        }
        if (materials.isEmpty()) {
            return false;
        }
        Card chosen = materials.get(0);
        int bonus = materialsArePairOfColor(rule, materials, true) ? rule.getRedPairBonus() : 0;
        chosen.setViewBonusAmount(bonus);
        for (Card m : materials) {
            m.applyConvertView(rule.getTargetSpellId(), rule.getTargetName(), rule.getNature(), rule.getSkillKey());
        }
        if (!runDeclaredPlayGuards(responder, chosen, materials, "dying_peach")) {
            for (Card m : materials) {
                discardCardDirect(m, "declared_void");
            }
            return false;
        }
        TreeMap<String, String> attrs = convertTraceAttrs(chosen, rule.getSkillKey(), "respond");
        attrs.put("respond", "dying_peach");
        attrs.put("materialCount", String.valueOf(materials.size()));
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, responder.getSeatId(), victim.getSeatId(),
                chosen, materials.size(), attrs));
        for (Card m : materials) {
            m.clearConvertView();
            discardCardOnce(m);
        }
        skillEngine.notifyCardLost(responder, materials, "dying_peach_convert");
        recoverHp(victim, responder, 1 + bonus, "dying_save");
        return true;
    }

    /** 体力回复统一修正入口：先广播 RECOVER 供救援等技能修改 amount，再按体力上限一次加血并发 HP_CHANGE。 */
    public int recoverHp(Player target, Player responder, int baseAmount, String reason) {
        if (target == null || target.isDead() || baseAmount <= 0 || state == null) {
            return 0;
        }
        Player actor = responder != null ? responder : target;
        SkillContext rc = new SkillContext(this, TriggerTiming.RECOVER)
                .setTarget(target).setActor(actor).setPurpose(reason == null ? "recover" : reason)
                .setNumeric("amount", baseAmount);
        skillEngine.emit(TriggerTiming.RECOVER, rc);
        int want = Math.max(0, rc.getNumeric("amount", baseAmount));
        int actual = Math.max(0, Math.min(want, target.getMaxHp() - target.getHp()));
        if (actual <= 0) {
            return 0;
        }
        target.setHp(target.getHp() + actual);
        eventBus.publish(new GameEvent(EventType.HP_CHANGE, target.getSeatId(), target.getSeatId(), null,
                target.getHp(), Map.of("heal", String.valueOf(actual))));
        return actual;
    }

    /**
     * 原子批次失去手牌与装备：先从手牌与装备槽一次性移除并入弃牌堆，再按 CARD_LOST(手牌批次) -> EQUIP_LOSE 顺序
     * 广播钩子，供“同时失去最后手牌与装备”时连营与枭姬同批触发不串扰。
     */
    public int loseCardsAtomically(Player owner, List<Card> cards, String reason) {
        if (owner == null || cards == null || cards.isEmpty() || state == null) {
            return 0;
        }
        String tag = reason == null ? "batch_lose" : reason;
        List<Card> removedHand = new ArrayList<>();
        List<Equipment> removedEquips = new ArrayList<>();
        Set<Integer> seen = new java.util.HashSet<>();
        for (Card c : cards) {
            if (c == null || !seen.add(c.getUid())) {
                continue;
            }
            Card inHand = findHandCardByUid(owner, c.getUid());
            if (inHand != null && owner.getHand().remove(inHand)) {
                removedHand.add(inHand);
                discardCardOnce(inHand);
                continue;
            }
            EquipSlot slot = slotOfEquippedCard(owner, c);
            if (slot != null) {
                removedEquips.add(new Equipment(c, slot, 0, 0, 0));
            }
        }
        if (removedHand.isEmpty() && removedEquips.isEmpty()) {
            return 0;
        }
        if (!removedHand.isEmpty()) {
            skillEngine.notifyCardLost(owner, List.copyOf(removedHand), tag, true);
        }
        for (Equipment eq : removedEquips) {
            removeEquipment(owner, eq.getSlot(), tag, EquipDest.DISCARD, null);
        }
        return removedHand.size() + removedEquips.size();
    }

    /** 分配仅作技能标记用的虚拟牌元数据（如离间决斗牌），负 uid，不进入任何手牌/装备/判定/弃牌区。 */
    public Card newVirtualCardMeta(int spellId, String name) {
        int uid = -700000 - virtualCardSeq;
        virtualCardSeq++;
        return new Card(uid, spellId, spellId, name, com.sgsreplica.core.sgs.model.Suit.UNKNOWN, 1);
    }

    /** 非牌选项原样决策：不经过 askController 的候选牌 uid 过滤，用于选花色/选座位/选动作项。 */
    public RequestDecision askRawDecision(int seatId, Request request) {
        PlayerController controller = controllers.get(seatId);
        RequestDecision raw = controller != null ? controller.respond(state, request) : null;
        return raw != null ? raw : request.getTimeoutDefault();
    }

    /** 引擎种子化随机源取 [0,bound) 整数（供反间等随机抽牌使用，同种子可复现）。 */
    public int nextRandomInt(int bound) {
        return random.nextInt(bound);
    }

    /** 非伤害失去体力：与 DAMAGE 流程严格分离，只发 HP_CHANGE/HP_LOSE(nonDamage) 并处理濒死，不发伤害前后钩子。 */
    public void loseHp(Player target, int amount, String reason) {
        if (target == null || amount <= 0 || target.isDead() || state == null || state.isGameOver()) {
            return;
        }
        String tag = reason == null ? "hp_lose_cost" : reason;
        target.setHp(target.getHp() - amount);
        TreeMap<String, String> attrs = new TreeMap<>();
        attrs.put("reason", tag);
        attrs.put("hpLose", String.valueOf(amount));
        attrs.put("nonDamage", "true");
        eventBus.publish(new GameEvent(EventType.HP_CHANGE, target.getSeatId(), target.getSeatId(),
                null, target.getHp(), attrs));
        skillEngine.notifyNonDamageHpLose(target, amount, tag);
        if (target.getHp() <= 0) {
            if (stackResolutionEnabled) {
                if (!resolutionStack.hasDyingFrameFor(target.getSeatId())) {
                    resolutionStack.push(new DyingFrame(target.getSeatId(), -1));
                }
                drainResolutionStack();
            } else if (dyingSeatId == -1) {
                dyingSeatId = target.getSeatId();
                dyingSourceSeatId = -1;
                peachCursorIndex = state.getCurrentPlayerIndex();
                if (state.getSeats().get(peachCursorIndex).isDead()) {
                    peachCursorIndex = state.nextAliveIndexFrom(peachCursorIndex);
                }
                remainingPeachResponders = state.getAliveCount();
            }
        }
    }

    /** 武将技能统一判定入口：委托 JudgeRunner 保证只翻 1 张、走 JUDGE_REPLACE 窗口、只结算 1 次。 */
    public JudgeRunner.Result runSkillJudge(Player owner, Card sourceCard, String judgeKind,
                                            java.util.function.BiFunction<Card, Player, Boolean> predicate) {
        return judgeRunner.run(this, owner, sourceCard, judgeKind, false,
                predicate != null ? predicate : (flip, o) -> false);
    }

    private static Card findMaterialCardByUid(Player actor, int uid) {
        Card hand = findHandCardByUid(actor, uid);
        if (hand != null) {
            return hand;
        }
        for (EquipSlot slot : EquipSlot.values()) {
            Optional<Equipment> eq = actor.getEquipment(slot);
            if (eq.isPresent() && eq.get().getCard().getUid() == uid) {
                return eq.get().getCard();
            }
        }
        for (Card oc : actor.getOutsideCards()) {
            if (oc.getUid() == uid) {
                return oc;
            }
        }
        return null;
    }

    /** 体力上限统一变动：下限 1，当前体力同步截断为 min(hp,newMax)，发 HP_CHANGE 携带 maxHp/delta 属性。 */
    public boolean modifyMaxHp(Player target, int delta, String reason) {
        if (target == null || state == null || target.isDead()) {
            return false;
        }
        int newMax = Math.max(1, target.getMaxHp() + delta);
        int actualDelta = newMax - target.getMaxHp();
        target.setMaxHp(newMax);
        if (target.getHp() > newMax) {
            target.setHp(newMax);
        }
        Map<String, String> attrs = new TreeMap<>();
        attrs.put("reason", reason == null ? "max_hp" : reason);
        attrs.put("maxHpDelta", String.valueOf(actualDelta));
        attrs.put("maxHp", String.valueOf(newMax));
        eventBus.publish(new GameEvent(EventType.HP_CHANGE, target.getSeatId(), target.getSeatId(),
                null, target.getHp(), attrs));
        return true;
    }

    /** 把仍在弃牌堆的判定牌移入指定技能外挂牌组（屯田“田”），返回是否成功。 */
    public boolean moveDiscardCardToOutside(Card card, Player owner, int skillGroup, String reason) {
        if (card == null || owner == null || !state.getDiscardPile().contains(card)) {
            return false;
        }
        state.getDiscardPile().remove(card);
        card.clearConvertView();
        owner.addOutsideCard(skillGroup, card);
        eventBus.publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(), owner.getSeatId(), card, 1,
                Map.of("action", reason == null ? "outside_gain" : reason,
                        "skillGroup", String.valueOf(skillGroup))));
        return true;
    }

    /** 把某技能外挂牌组中的牌置入弃牌堆（左慈换化身清田、断肠清技能外挂牌）。 */
    public int discardOutsideGroup(Player owner, int skillGroup, String reason) {
        if (owner == null || state == null) {
            return 0;
        }
        List<Card> removed = owner.removeOutsideGroup(skillGroup);
        for (Card c : removed) {
            c.clearConvertView();
            if (!state.getDiscardPile().contains(c)) {
                state.getDiscardPile().add(c);
            }
        }
        if (!removed.isEmpty()) {
            eventBus.publish(new GameEvent(EventType.CARD_PLAY, owner.getSeatId(), 0, removed.get(0),
                    removed.size(), Map.of("action", reason == null ? "outside_discard" : reason)));
        }
        return removed.size();
    }

    /** 直谏：把手牌装备置入其他角色空装备槽（非空拒绝），来源触发批次 CARD_LOST，装备绑定同步。 */
    public boolean equipHandCardToEmptySlot(Player from, Player to, Card card, String reason) {
        if (from == null || to == null || card == null || to.isDead() || !from.getHand().contains(card)) {
            return false;
        }
        EquipSlot slot = card.equipSlotOrNull();
        if (slot == null || to.isEquipSlotAbolished(slot) || to.getEquipment(slot).isPresent()) {
            return false;
        }
        from.getHand().remove(card);
        to.equip(TrickRules.toEquipment(card));
        skillEngine.syncEquipmentSkills();
        skillEngine.notifyCardLost(from, List.of(card), reason == null ? "zhi_jian" : reason, true);
        eventBus.publish(new GameEvent(EventType.EQUIP_CHANGE, from.getSeatId(), to.getSeatId(), card, 1,
                Map.of("slot", slot.name(), "action", reason == null ? "zhi_jian" : reason)));
        return true;
    }

    public boolean isWuxieProhibitedOnScope(Player scopeTarget, Card card) {
        if (scopeTarget == null || card == null || state == null) {
            return false;
        }
        if (!skillEngine.hasListenerFor(TriggerTiming.WUXIE_SCOPE_PROHIBIT)) {
            return false;
        }
        SkillContext ctx = new SkillContext(this, TriggerTiming.WUXIE_SCOPE_PROHIBIT)
                .setActor(scopeTarget).setTarget(scopeTarget).setCard(card).setPurpose("wuxie_scope");
        skillEngine.emit(TriggerTiming.WUXIE_SCOPE_PROHIBIT, ctx);
        return ctx.getBoolean("prohibited");
    }

    /**
     * 技能迫使某角色对指定目标使用 1 张杀（挑衅、乱武等）：支持手牌真杀与单材料转化杀，走正常 CardFrame 链。
     * enforceRange=true 时要求攻击范围可达；返回是否实际使用了一张杀（同步结算完子帧后返回）。
     */
    public boolean useShaInSkill(Player attacker, Player victim, String purpose, boolean enforceRange) {
        if (attacker == null || victim == null || attacker.isDead() || victim.isDead() || state == null) {
            return false;
        }
        List<Card> pool = new ArrayList<>();
        for (Card c : attacker.getHand()) {
            if (c.isSha() && !pool.contains(c)) {
                pool.add(c);
            }
        }
        for (Card cc : queryConvertibleMaterials(attacker, Card.SPELL_SHA, purpose)) {
            if (pool.stream().noneMatch(x -> x.getUid() == cc.getUid())) {
                pool.add(cc);
            }
        }
        List<Card> legal = new ArrayList<>();
        for (Card c : pool) {
            if (canSkillShaTarget(attacker, victim, c, enforceRange)) {
                legal.add(c);
            }
        }
        if (legal.isEmpty()) {
            return false;
        }
        Map<String, String> attrs = new TreeMap<>();
        attrs.put("purpose", purpose == null ? "skill_sha" : purpose);
        Request req = Request.of(RequestType.SHA, attacker.getSeatId(), attacker.getSeatId(),
                victim.getSeatId(), legal, 0, 1, attrs);
        RequestDecision d = askController(attacker.getSeatId(), req);
        Card chosen = pickFromCandidates(legal, d.getSelectedCardUids());
        if (chosen == null) {
            return false;
        }
        int depthBefore = resolutionStack.size();
        if (attacker.getHand().contains(chosen) && !chosen.hasConvertView() && chosen.isSha()) {
            int bonus = attacker.getTurnFlags().consumeShaDamageBonus();
            attacker.getTurnFlags().setShaUsedOrPlayed(true);
            attacker.getHand().remove(chosen);
            eventBus.publish(new GameEvent(EventType.CARD_USE, attacker.getSeatId(), victim.getSeatId(),
                    chosen, 1, Map.of("skillSha", purpose == null ? "" : purpose)));
            eventBus.publish(new GameEvent(EventType.CARD_TARGETED, attacker.getSeatId(), victim.getSeatId(),
                    chosen, 0, Map.of("skillSha", "true")));
            skillEngine.notifyCardLost(attacker, List.of(chosen), "skill_sha");
            resolutionStack.push(new CardFrame(chosen, attacker.getSeatId(), List.of(victim.getSeatId()),
                    bonus, -1, List.of()));
            runSkillSubFrames(depthBefore);
            return true;
        }
        List<ConversionRule> rules = queryConversionRules(attacker, Card.SPELL_SHA, purpose);
        ConversionRule rule = null;
        for (ConversionRule r : rules) {
            if (r.getMaterialCount() == 1 && r.matches(chosen) && ruleZoneMatches(attacker, r, chosen)) {
                rule = r;
                break;
            }
        }
        if (rule == null) {
            return false;
        }
        if (attacker.getHand().remove(chosen)) {
            // 手牌材料已移除
        } else {
            EquipSlot slot = slotOfEquippedCard(attacker, chosen);
            if (slot != null) {
                removeEquipment(attacker, slot, "skill_sha_convert", EquipDest.DETACHED, null);
            }
        }
        chosen.applyConvertView(Card.SPELL_SHA, rule.getTargetName(), rule.getNature(), rule.getSkillKey());
        int bonus = attacker.getTurnFlags().consumeShaDamageBonus();
        attacker.getTurnFlags().setShaUsedOrPlayed(true);
        if (!runDeclaredPlayGuards(attacker, chosen, List.of(chosen), purpose)) {
            discardCardDirect(chosen, "declared_void");
            return false;
        }
        eventBus.publish(new GameEvent(EventType.CARD_USE, attacker.getSeatId(), victim.getSeatId(),
                chosen, 1, convertTraceAttrs(chosen, rule.getSkillKey(), "skill_sha")));
        eventBus.publish(new GameEvent(EventType.CARD_TARGETED, attacker.getSeatId(), victim.getSeatId(),
                chosen, 0, Map.of("skillSha", "true")));
        skillEngine.notifyCardLost(attacker, List.of(chosen), "skill_sha_convert");
        resolutionStack.push(new CardFrame(chosen, attacker.getSeatId(), List.of(victim.getSeatId()),
                bonus, -1, List.of(chosen)));
        runSkillSubFrames(depthBefore);
        return true;
    }

    private void runSkillSubFrames(int depthBefore) {
        boolean prevDriving = stackDriving;
        stackDriving = true;
        try {
            resolutionStack.runUntilDepth(this, depthBefore);
        } finally {
            stackDriving = prevDriving;
        }
    }

    private boolean canSkillShaTarget(Player attacker, Player victim, Card cardForRange, boolean enforceRange) {
        if (isTargetProhibited(attacker, victim, cardForRange, true)) {
            return false;
        }
        return !enforceRange || skillEngine.isShaDistanceUnlimited(attacker, cardForRange)
                || isShaTargetInRange(attacker, victim, cardForRange);
    }

    /** 濒死自救：转化酒材料（酒池等）消耗、回 1 体力并清视图入弃牌堆。 */
    public boolean consumeConvertedJiuInDying(Player responder, Player victim, Card material) {
        if (responder == null || victim == null || material == null || responder.isDead()
                || responder.getSeatId() != victim.getSeatId()) {
            return false;
        }
        List<ConversionRule> rules = queryConversionRules(responder, Card.SPELL_JIU, "dying_jiu");
        ConversionRule rule = null;
        for (ConversionRule r : rules) {
            if (r.getMaterialCount() == 1 && r.matches(material) && ruleZoneMatches(responder, r, material)) {
                rule = r;
                break;
            }
        }
        if (rule == null) {
            return false;
        }
        boolean fromHand = responder.getHand().remove(material);
        if (!fromHand) {
            EquipSlot slot = slotOfEquippedCard(responder, material);
            if (slot != null) {
                removeEquipment(responder, slot, "dying_jiu_convert", EquipDest.DETACHED, null);
            }
        }
        material.applyConvertView(Card.SPELL_JIU, "酒", "normal", rule.getSkillKey());
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, responder.getSeatId(), victim.getSeatId(),
                material, 1, Map.of("respond", "dying_jiu_convert")));
        material.clearConvertView();
        discardCardOnce(material);
        if (fromHand) {
            skillEngine.notifyCardLost(responder, List.of(material), "dying_jiu_convert");
        }
        recoverHp(victim, responder, 1, "dying_jiu_save");
        return victim.getHp() > 0;
    }

    // ==================== B1-2b P1 通用原语：废除/恢复、移出游戏、置顶、重铸、横置守卫 ====================

    /** 废除指定装备栏：槽内现有装备入弃牌堆，废除后所有置入路径拒绝；永久至对局结束或显式恢复。 */
    public boolean abolishEquipSlot(Player owner, EquipSlot slot, String reason) {
        if (owner == null || slot == null || owner.isDead() || owner.isEquipSlotAbolished(slot)) {
            return false;
        }
        removeEquipment(owner, slot, reason == null ? "abolish_slot" : reason, EquipDest.DISCARD, null);
        owner.abolishEquipSlot(slot);
        eventBus.publish(new GameEvent(EventType.EQUIP_CHANGE, owner.getSeatId(), owner.getSeatId(), null, 0,
                Map.of("slot", slot.name(), "action", "abolish")));
        return true;
    }

    /** 恢复已废除的装备栏，恢复后可正常置入装备。 */
    public boolean restoreEquipSlot(Player owner, EquipSlot slot, String reason) {
        if (owner == null || slot == null || !owner.isEquipSlotAbolished(slot)) {
            return false;
        }
        owner.restoreEquipSlot(slot);
        eventBus.publish(new GameEvent(EventType.EQUIP_CHANGE, owner.getSeatId(), owner.getSeatId(), null, 0,
                Map.of("slot", slot.name(), "action", reason == null ? "restore" : reason)));
        return true;
    }

    /** 废除判定区：现有延时锦囊入弃牌堆，废除后乐/兵粮/闪电均不可置入或传递。 */
    public boolean abolishJudgeZone(Player owner, String reason) {
        if (owner == null || owner.isDead() || owner.isJudgeZoneAbolished()) {
            return false;
        }
        List<Card> pending = new ArrayList<>(owner.getJudgeArea());
        owner.getJudgeArea().clear();
        for (Card c : pending) {
            c.clearConvertView();
            state.getDiscardPile().add(c);
            eventBus.publish(new GameEvent(EventType.CARD_PLAY, owner.getSeatId(), 0, c, 1,
                    Map.of("action", reason == null ? "abolish_judge" : reason)));
        }
        owner.setJudgeZoneAbolished(true);
        return true;
    }

    /** 恢复已废除的判定区。 */
    public boolean restoreJudgeZone(Player owner, String reason) {
        if (owner == null || !owner.isJudgeZoneAbolished()) {
            return false;
        }
        owner.setJudgeZoneAbolished(false);
        return true;
    }

    public boolean isEquipSlotAbolished(Player owner, EquipSlot slot) {
        return owner != null && owner.isEquipSlotAbolished(slot);
    }

    public boolean isJudgeZoneAbolished(Player owner) {
        return owner != null && owner.isJudgeZoneAbolished();
    }

    /** 横置守卫：谦节等效果可拦截 false->true 横置；解横置不受影响。 */
    public boolean trySetChained(Player target, boolean chained, String reason) {
        if (target == null) {
            return false;
        }
        if (!chained && ShenSkillSupport.isAlwaysChained(state, target)) {
            return false;
        }
        if (chained && !target.isChained() && skillEngine.isChainProhibited(target)) {
            return false;
        }
        target.setChained(chained);
        return true;
    }

    /** 从手牌/装备/判定区统一弃置一张牌并入弃牌堆（摧克/止啼/魄袭/龙魂双黑等通用原语）。 */
    public boolean discardFromAreas(Player holder, Card card, String reason) {
        if (holder == null || card == null || holder.isDead() || state == null) {
            return false;
        }
        if (discardPlayerCard(holder, card, reason)) {
            return true;
        }
        boolean removed = holder.getJudgeArea().removeIf(c -> c.getUid() == card.getUid());
        if (!removed) {
            return false;
        }
        card.clearConvertView();
        state.getDiscardPile().add(card);
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, holder.getSeatId(), 0, card, 1,
                Map.of("action", reason == null ? "discard_area" : reason)));
        return true;
    }

    /** 由 chooser 从 holder 区域选 1 张牌弃置（无候选或无效选择时确定性取首张）。 */
    public boolean discardOneCardFromCurrentTurn(Player chooser, Player holder, String reason) {
        if (holder == null || state == null) {
            return false;
        }
        List<Card> pool = cardsInAreas(holder);
        if (chooser != null && chooser.getSeatId() != holder.getSeatId() && !skillEngine.equipGuardListEmpty()) {
            List<Card> kept = new ArrayList<>();
            for (Card c : pool) {
                if (!skillEngine.isEquipDiscardProtected(holder, c)) {
                    kept.add(c);
                }
            }
            pool = kept;
        }
        if (pool.isEmpty()) {
            return false;
        }
        List<Card> picked = ShenSkillSupport.chooseCards(this,
                chooser != null ? chooser.getSeatId() : state.getCurrentPlayer().getSeatId(),
                "sn_discard_one", pool, 1, 1);
        Card target = picked.isEmpty() ? pool.get(0) : picked.get(0);
        return discardFromAreas(holder, target, reason);
    }

    /** 设置武将牌旁外挂组的背面朝向（七星【星】；状态自动进 Player.toTraceString）。 */
    public boolean setOutsideGroupFaceDown(Player owner, int skillGroup, boolean faceDown) {
        if (owner == null || skillGroup <= 0 || owner.getOutsideCardsForSkill(skillGroup).isEmpty()) {
            return false;
        }
        owner.setOutsideGroupFaceDown(skillGroup, faceDown);
        eventBus.publish(new GameEvent(EventType.CARD_REVEAL, owner.getSeatId(), owner.getSeatId(), null,
                owner.getOutsideCardsForSkill(skillGroup).size(),
                Map.of("action", faceDown ? "outside_face_down" : "outside_face_up",
                        "skillGroup", String.valueOf(skillGroup))));
        return true;
    }

    /** 龙魂双黑桃无懈消耗：1~2 张同花色材料只入无懈链一次，第二张直接入弃牌堆。 */
    public Card consumeConvertedWuxieMaterials(Player p, List<Integer> uids, List<Card> candidates) {
        if (p == null || uids == null || uids.isEmpty() || candidates == null) {
            return null;
        }
        ConversionRule rule = null;
        try {
            rule = findSinglePlayRule(p, uids, queryConversionRules(p, Card.SPELL_WUXIE, "wuxie"));
        } catch (RuntimeException ignored) {
            return null;
        }
        List<Card> materials = new ArrayList<>();
        for (Integer uid : uids) {
            Card c = findInListByUid(candidates, uid);
            if (c == null) {
                return null;
            }
            if (p.getHand().remove(c)) {
                materials.add(c);
            } else {
                EquipSlot slot = slotOfEquippedCard(p, c);
                if (slot == null || removeEquipment(p, slot, "wuxie_convert", EquipDest.DETACHED, null).isEmpty()) {
                    return null;
                }
                materials.add(c);
            }
        }
        Card chosen = materials.get(0);
        chosen.setViewBonusAmount(0);
        for (Card m : materials) {
            m.applyConvertView(Card.SPELL_WUXIE, "无懈可击", "normal", rule.getSkillKey());
        }
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, p.getSeatId(), 0, chosen, materials.size(),
                Map.of("respond", "wuxie_convert", "origSpellId",
                        String.valueOf(chosen.getOriginalSpellId()), "suit", chosen.getSuit().name())));
        skillEngine.notifyCardLost(p, materials, "wuxie_convert");
        for (int i = 1; i < materials.size(); i++) {
            materials.get(i).clearConvertView();
            discardCardOnce(materials.get(i));
        }
        return chosen;
    }

    /**
     * 死亡单次判定致死原语（武魂 3646）：全程只翻 1 张判定牌、只走一次 JUDGE_REPLACE，
     * 命中致死条件时直接 killPlayer 跳过濒死求桃；onceKey 已执行或正在执行时直接拒绝，防重入连锁。
     */
    public boolean runDirectDeathJudgeOnce(String onceKey, Player target, Card sourceCard, String judgeKind,
                                           int killerSeatId,
                                           java.util.function.BiFunction<Card, Player, Boolean> lethalPredicate) {
        if (state == null || state.isGameOver() || target == null || target.isDead()
                || onceKey == null || lethalPredicate == null) {
            return false;
        }
        String key = "djDone:" + onceKey;
        if (state.getGlobalMark(key) > 0 || !directDeathJudgesRunning.add(onceKey)) {
            return false;
        }
        try {
            state.setGlobalMark(key, 1);
            JudgeRunner.Result result = runSkillJudge(target, sourceCard, judgeKind, lethalPredicate);
            if (result.success() && !state.isGameOver() && !target.isDead()) {
                killPlayer(target, killerSeatId);
            }
            return result.success();
        } finally {
            directDeathJudgesRunning.remove(onceKey);
        }
    }

    /** 魄袭等主动技请求提前结束当前出牌阶段（DISCARD 阶段仍正常进入）。 */
    public boolean requestEndPlayPhaseEarly(Player owner) {
        if (state == null || owner == null || state.isGameOver()
                || state.getPhase() != Phase.PLAY || state.getCurrentPlayer() != owner) {
            return false;
        }
        endPlayPhaseEarlyRequested = true;
        return true;
    }

    public boolean consumeEndPlayPhaseEarly() {
        boolean v = endPlayPhaseEarlyRequested;
        endPlayPhaseEarlyRequested = false;
        return v;
    }

    /** 执行当前回合角色的一个额外出牌阶段（B2 当先/精策通用阶段驱动；无 heroId 分支，阶段结束后恢复原阶段）。 */
    public boolean runExtraPlayPhase(Player owner, String reason) {
        if (owner == null || owner.isDead() || state == null || state.isGameOver() || extraPlayRunning
                || state.getCurrentPlayer() != owner) {
            return false;
        }
        Phase prev = state.getPhase();
        extraPlayRunning = true;
        try {
            state.setPhase(Phase.PLAY);
            skillEngine.onPhaseStarted(owner, Phase.PLAY);
            skillEngine.emit(TriggerTiming.PHASE_START, new SkillContext(this, TriggerTiming.PHASE_START)
                    .setActor(owner).setTarget(owner).setPhase(Phase.PLAY));
            java.util.Set<String> attempted = new java.util.HashSet<>();
            int stalls = 0;
            for (int i = 0; i < 80 && !state.isGameOver() && !owner.isDead(); i++) {
                if (consumeEndPlayPhaseEarly()) {
                    break;
                }
                Request req = com.sgsreplica.core.sgs.session.MatchPlaySupport.withAttemptedFiltered(this,
                        owner, com.sgsreplica.core.sgs.session.MatchPlaySupport.buildPlayRequest(this, owner),
                        attempted);
                RequestDecision d = askController(owner.getSeatId(), req);
                if (d == null || com.sgsreplica.core.sgs.session.MatchPlaySupport.isPassDecision(d)) {
                    break;
                }
                String act = d.getAction() == null ? "" : d.getAction();
                int handBefore = owner.getHand().size();
                boolean ok = com.sgsreplica.core.sgs.session.MatchPlaySupport.executePlay(this, owner, d, null);
                if (!resolutionStack.isEmpty()) {
                    drainResolutionStack();
                }
                if (consumeEndPlayPhaseEarly()) {
                    break;
                }
                if (!ok) {
                    attempted.add(act);
                    stalls++;
                    if (stalls >= 3) {
                        break;
                    }
                } else {
                    stalls = 0;
                    if (owner.getHand().size() == handBefore && act.startsWith("b2p2_")) {
                        attempted.add(act);
                    }
                }
            }
            skillEngine.emit(TriggerTiming.PHASE_END, new SkillContext(this, TriggerTiming.PHASE_END)
                    .setActor(owner).setTarget(owner).setPhase(Phase.PLAY));
        } finally {
            state.setPhase(prev);
            extraPlayRunning = false;
        }
        return true;
    }

    /** 执行当前回合角色的一个额外摸牌阶段（B2 精策通用；按标准摸牌数走 DRAW_BUFFER）。 */
    public boolean runExtraDrawPhase(Player owner, String reason) {
        if (owner == null || owner.isDead() || state == null || state.isGameOver() || extraPlayRunning
                || state.getCurrentPlayer() != owner) {
            return false;
        }
        Phase prev = state.getPhase();
        extraPlayRunning = true;
        try {
            state.setPhase(Phase.DRAW);
            SkillContext drawStart = new SkillContext(this, TriggerTiming.PHASE_DRAW_START)
                    .setActor(owner).setTarget(owner).setPhase(Phase.DRAW);
            skillEngine.emit(TriggerTiming.PHASE_DRAW_START, drawStart);
            if (!drawStart.getBoolean("skipDraw")) {
                drawCards(owner, config.getDrawCount());
            }
        } finally {
            state.setPhase(prev);
            extraPlayRunning = false;
        }
        return true;
    }

    /** 牌移出游戏到武将牌外挂组（统一走 CARD_OUTSIDE_CHANGE 供良姻等监听）。 */
    public boolean putCardOutside(Player owner, int skillGroup, Card card, String reason) {
        return putCardOutsideFrom(owner, owner, skillGroup, card, reason);
    }

    /** 跨持有者移出游戏：从 holder 的手牌/装备/判定区移出并放到 owner 的指定外挂组（征荣等）。 */
    public boolean putCardOutsideFrom(Player holder, Player owner, int skillGroup, Card card, String reason) {
        if (holder == null || owner == null || card == null || owner.isDead()) {
            return false;
        }
        boolean removed = holder.getHand().remove(card);
        if (!removed) {
            EquipSlot slot = slotOfEquippedCard(holder, card);
            if (slot != null) {
                removed = removeEquipment(holder, slot, reason, EquipDest.DETACHED, null).isPresent();
            }
        }
        if (!removed) {
            removed = holder.getJudgeArea().remove(card);
        }
        if (!removed && holder == owner) {
            removed = state.getDiscardPile().remove(card);
        }
        if (!removed && holder == owner
                && owner.getOutsideCards().stream().anyMatch(c -> c.getUid() == card.getUid())) {
            owner.removeOutsideCardAnyGroup(card);
            removed = true;
        }
        if (!removed) {
            return false;
        }
        card.clearConvertView();
        owner.addOutsideCard(skillGroup, card);
        eventBus.publish(new GameEvent(EventType.CARD_RECAST, holder.getSeatId(), owner.getSeatId(), card, 1,
                Map.of("action", reason == null ? "outside" : reason, "skillGroup", String.valueOf(skillGroup))));
        skillEngine.notifyCardOutsideChange(owner, skillGroup, card, "out", reason);
        return true;
    }

    /** 将指定外挂牌组中的一张牌置入弃牌堆（狂风/大雾消耗单枚【星】）。 */
    public boolean discardOutsideCard(Player owner, int skillGroup, Card card, String reason) {
        if (owner == null || card == null || state == null || !owner.removeOutsideCard(skillGroup, card)) {
            return false;
        }
        card.clearConvertView();
        if (!state.getDiscardPile().contains(card)) {
            state.getDiscardPile().add(card);
        }
        eventBus.publish(new GameEvent(EventType.CARD_PLAY, owner.getSeatId(), 0, card, 1,
                Map.of("action", reason == null ? "outside_discard" : reason,
                        "skillGroup", String.valueOf(skillGroup))));
        return true;
    }

    /** 牌从游戏外挂组回到手牌（统一走 CARD_OUTSIDE_CHANGE direction=in）。 */
    public boolean takeCardFromOutside(Player owner, int skillGroup, Card card, String reason) {
        if (owner == null || card == null || owner.isDead()) {
            return false;
        }
        boolean removed = owner.removeOutsideCard(skillGroup, card);
        if (!removed) {
            return false;
        }
        card.clearConvertView();
        owner.getHand().add(card);
        eventBus.publish(new GameEvent(EventType.CARD_DRAW, owner.getSeatId(), owner.getSeatId(), card, 1,
                Map.of("from", "outside")));
        skillEngine.notifyCardOutsideChange(owner, skillGroup, card, "in", reason);
        return true;
    }

    /** 从当前任意区域精确移除一张牌并置于摸牌堆顶（恃才等）。 */
    public boolean putCardToDrawPileTop(Card card, Player actor, String reason) {
        if (card == null || state == null) {
            return false;
        }
        boolean removed = state.getDiscardPile().remove(card);
        if (!removed) {
            for (Player p : state.getSeats()) {
                if (p.getHand().remove(card)) {
                    removed = true;
                    break;
                }
                EquipSlot slot = slotOfEquippedCard(p, card);
                if (slot != null) {
                    removed = removeEquipment(p, slot, reason, EquipDest.DETACHED, null).isPresent();
                    break;
                }
                if (p.getJudgeArea().remove(card)) {
                    removed = true;
                    break;
                }
                if (p.getOutsideCards().stream().anyMatch(c -> c.getUid() == card.getUid())) {
                    p.removeOutsideCardAnyGroup(card);
                    removed = true;
                    break;
                }
            }
        }
        if (!removed) {
            return false;
        }
        card.clearConvertView();
        state.getDrawPile().addTop(card);
        eventBus.publish(new GameEvent(EventType.CARD_REORDER,
                actor != null ? actor.getSeatId() : 0, actor != null ? actor.getSeatId() : 0, card, 1,
                Map.of("action", reason == null ? "to_top" : reason)));
        return true;
    }

    /** 重铸自有牌：移除入弃牌堆并摸 1（怀柔等，不改铁索重铸分支）。 */
    public boolean recastOwnedCard(Player owner, Card card, String reason) {
        if (owner == null || card == null || owner.isDead()) {
            return false;
        }
        boolean removed = owner.getHand().remove(card);
        if (!removed) {
            EquipSlot slot = slotOfEquippedCard(owner, card);
            if (slot != null) {
                removed = removeEquipment(owner, slot, reason, EquipDest.DISCARD, null).isPresent();
            }
        }
        if (!removed) {
            return false;
        }
        card.clearConvertView();
        discardCardOnce(card);
        eventBus.publish(new GameEvent(EventType.CARD_RECAST, owner.getSeatId(), owner.getSeatId(), card, 1,
                Map.of("action", reason == null ? "recast" : reason)));
        drawCards(owner, 1);
        return true;
    }

    /** 记录本回合已使用牌类别与张数（进 Player.traceString，非默认才输出）。 */
    public void recordTurnUsedCard(Player actor, Card card) {
        if (actor != null && card != null
                && com.sgsreplica.core.sgs.skill.YinLeiSkillIds.hasAny(actor)) {
            actor.recordTurnUsedCard(com.sgsreplica.core.sgs.skill.YinLeiSupport.cardKind(card));
        }
    }
}
