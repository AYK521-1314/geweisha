package com.sgsreplica.core.sgs.resolution;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.event.GameEvent;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipDest;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.skill.EquipmentSkillFactory;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 使用牌结算帧：一张杀或多目标锦囊一次入栈，按目标游标逐个结算。
 *
 * <p>普通锦囊每个目标效果前压入 {@link WuxieWindowFrame} 子帧（延时锦囊仅在判定前开窗）；
 * 杀逐目标挂接：CARD_TARGET_SELECTED（青釭/雌雄）-> 防具无效前置检查 -> TARGET_RESPONSE（八卦等）
 * -> RESPONSE_LIMIT 与出闪响应 -> CARD_DODGED（贯石/青龙）或 dealDamage（内部接 DAMAGE_BEFORE/濒死/DAMAGE_AFTER）。
 */
public final class CardFrame extends AbstractResolutionFrame {
    private final Card card;
    private final int sourceSeatId;
    private final List<Integer> targets;
    private final int bonusDamage;
    private final int secondaryTargetSeatId;
    private final List<Card> materialCards;

    private final List<Card> wuguPool = new ArrayList<>();
    private int cursor;
    private int stage;
    private boolean cancelledTarget;
    private boolean cardMoved;
    private boolean materialsMoved;
    private final java.util.List<Card> b2LastDiscardBatch = new java.util.ArrayList<>();
    private int cancelledCount;
    private int lastRedirectCursor = -1;
    private boolean settledNotified;

    public CardFrame(Card card, int sourceSeatId, List<Integer> targets,
                     int bonusDamage, int secondaryTargetSeatId) {
        this(card, sourceSeatId, targets, bonusDamage, secondaryTargetSeatId, List.of());
    }

    public CardFrame(Card card, int sourceSeatId, List<Integer> targets,
                     int bonusDamage, int secondaryTargetSeatId, List<Card> materialCards) {
        this.card = card;
        this.sourceSeatId = sourceSeatId;
        this.targets = new ArrayList<>(targets);
        this.bonusDamage = bonusDamage;
        this.secondaryTargetSeatId = secondaryTargetSeatId;
        this.materialCards = new ArrayList<>(materialCards == null ? List.of() : materialCards);
    }

    public Card getCard() {
        return card;
    }

    public int getCursor() {
        return cursor;
    }

    @Override
    public String frameKind() {
        return "Card:" + card.getName();
    }

    @Override
    public boolean step(GameEngine engine) {
        if (engine.getState().isGameOver()) {
            moveLeftoversToDiscard(engine.getState());
            return true;
        }
        if (stage == 0) {
            if (card.getSpellId() == Card.SPELL_WUGU) {
                wuguPool.addAll(engine.revealFromDrawPile(engine.getState().getAliveCount()));
            }
            stage = 1;
            return false;
        }
        if (stage == 1) {
            if (cursor >= targets.size()) {
                return finishFrame(engine);
            }
            Player target = engine.getState().getSeatById(targets.get(cursor));
            if (target == null || target.isDead()) {
                cursor++;
                return false;
            }
            if (lastRedirectCursor != cursor) {
                lastRedirectCursor = cursor;
                Player sourcePlayer = engine.getState().getSeatById(sourceSeatId);
                SkillContext tmCtx = new SkillContext(engine, TriggerTiming.TARGET_MODIFY)
                        .setActor(sourcePlayer).setTarget(target).setCard(card)
                        .setPurpose("target_redirect").setTargetSeatIds(targets);
                engine.getSkillEngine().emit(TriggerTiming.TARGET_MODIFY, tmCtx);
                int newSeat = tmCtx.getNumeric("retargetSeatId", -1);
                if (newSeat > 0 && newSeat != target.getSeatId()) {
                    Player newTarget = engine.getState().getSeatById(newSeat);
                    if (newTarget != null && !newTarget.isDead()
                            && (card.isSha() || !engine.isTargetProhibited(sourcePlayer, newTarget, card))
                            && (!card.isHuoGong() || !newTarget.getHand().isEmpty())) {
                        TreeMap<String, String> attrs = new TreeMap<>();
                        attrs.put("retarget", "true");
                        attrs.put("fromSeat", String.valueOf(target.getSeatId()));
                        attrs.put("toSeat", String.valueOf(newSeat));
                        engine.getEventBus().publish(new GameEvent(EventType.CARD_TARGETED, sourceSeatId,
                                newSeat, card, 0, attrs));
                        targets.set(cursor, newSeat);
                        return false;
                    }
                }
            }
            // 按目标逐个开窗（scope=当前目标座位）：仅抵消当前 cursor 目标，其他目标照常结算。
            if (card.isTrick() && !card.isDelayedTrick()) {
                cancelledTarget = false;
                stage = 2;
                engine.getResolutionStack().push(new WuxieWindowFrame(card, sourceSeatId, target.getSeatId(),
                        c -> cancelledTarget = c));
                return false;
            }
            applyTargetEffect(engine, target);
            cursor++;
            return false;
        }
        Player target = engine.getState().getSeatById(targets.get(cursor));
        if (target != null && !target.isDead()) {
            if (cancelledTarget) {
                cancelledCount++;
                engine.getEventBus().publish(new GameEvent(EventType.CARD_CANCELLED, sourceSeatId,
                        target.getSeatId(), card, cancelledCount, Map.of("scope", "target")));
            } else {
                applyTargetEffect(engine, target);
            }
        }
        cursor++;
        stage = 1;
        return false;
    }

    private boolean finishFrame(GameEngine engine) {
        GameState state = engine.getState();
        moveLeftoversToDiscard(state);
        if (engine.getSkillEngine().isResponseForbidden(card)) {
            com.sgsreplica.core.sgs.skill.YinLeiSupport.clearResponseForbidden(state, card);
        }
        engine.getSkillEngine().notifyCardToDiscard(card, state.getSeatById(sourceSeatId), "card_settled");
        engine.getSkillEngine().notifyB2DiscardBatch(b2LastDiscardBatch, state.getSeatById(sourceSeatId),
                "card_frame_leftovers");
        if (!settledNotified) {
            settledNotified = true;
            Player settledSource = state.getSeatById(sourceSeatId);
            engine.getSkillEngine().emit(TriggerTiming.CARD_SETTLED,
                    new SkillContext(engine, TriggerTiming.CARD_SETTLED)
                            .setActor(settledSource).setTarget(settledSource).setCard(card)
                            .setPurpose("card_settled").setNumeric("sourceSeatId", sourceSeatId));
        }
        if (cancelledCount < targets.size()) {
            engine.getEventBus().publish(new GameEvent(EventType.CARD_RESOLVE, sourceSeatId, 0, card,
                    targets.size(), Map.of("cancelledTargets", String.valueOf(cancelledCount))));
        }
        return true;
    }

    private void moveLeftoversToDiscard(GameState state) {
        if (!inAnyJudgeArea(state, card)) {
            card.clearConvertView();
        }
        for (Card m : materialCards) {
            if (!inAnyJudgeArea(state, m)) {
                m.clearConvertView();
            }
        }
        java.util.List<Card> b2AddedDiscard = new java.util.ArrayList<>();
        if (!materialCards.isEmpty()) {
            if (!materialsMoved) {
                for (Card material : materialCards) {
                    if (!inAnyJudgeArea(state, material)
                            && !hasCardUid(state.getDiscardPile(), material.getUid())
                            && !inAnyHandOrEquip(state, material)) {
                        state.getDiscardPile().add(material);
                        b2AddedDiscard.add(material);
                    }
                }
                materialsMoved = true;
            }
        } else if (!cardMoved && card.getUid() >= 0 && !inAnyJudgeArea(state, card)
                && !hasCardUid(state.getDiscardPile(), card.getUid())
                && !inAnyHandOrEquip(state, card)) {
            state.getDiscardPile().add(card);
            b2AddedDiscard.add(card);
        }
        for (Card w : wuguPool) {
            if (w != null && !hasCardUid(state.getDiscardPile(), w.getUid())) {
                b2AddedDiscard.add(w);
            }
        }
        state.getDiscardPile().addAll(wuguPool);
        wuguPool.clear();
        b2LastDiscardBatch.clear();
        b2LastDiscardBatch.addAll(b2AddedDiscard);
    }

    private static boolean inAnyHandOrEquip(GameState state, Card card) {
        for (Player p : state.getSeats()) {
            for (Card h : p.getHand()) {
                if (h == card || h.getUid() == card.getUid()) {
                    return true;
                }
            }
            for (EquipSlot slot : EquipSlot.values()) {
                if (p.getEquipment(slot).map(eq -> eq.getCard().getUid() == card.getUid()).orElse(false)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean inAnyJudgeArea(GameState state, Card card) {
        for (Player p : state.getSeats()) {
            for (Card jc : p.getJudgeArea()) {
                if (jc == card || jc.getUid() == card.getUid()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasCardUid(List<Card> pile, int uid) {
        for (Card c : pile) {
            if (c.getUid() == uid) {
                return true;
            }
        }
        return false;
    }

    private void applyTargetEffect(GameEngine engine, Player target) {
        Player source = engine.getState().getSeatById(sourceSeatId);
        if (source == null || target == null) {
            return;
        }
        SkillContext selectedCtx = new SkillContext(engine, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(source).setTarget(target).setCard(card).setPurpose("card_target")
                .setTargetSeatIds(new ArrayList<>(targets))
                .setCards(sourceCardBundle());
        engine.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, selectedCtx);
        Card effectiveCard = selectedCtx.getCard();
        if (selectedCtx.getBoolean("targetIneffective")) {
            engine.getEventBus().publish(new GameEvent(EventType.CARD_INEFFECTIVE, sourceSeatId,
                    target.getSeatId(), card, 0, Map.of("reason", "skill", "scope", "target")));
            engine.getSkillEngine().emit(TriggerTiming.CARD_INEFFECTIVE, selectedCtx);
            return;
        }
        if (card.isSha()) {
            applyShaOnTarget(engine, source, target, selectedCtx.getBoolean("ignoreArmor"), effectiveCard);
            return;
        }
        if (card.getSpellId() == Card.SPELL_NANMAN || card.getSpellId() == Card.SPELL_WANJIAN) {
            boolean ineffective = notifyIfCardIneffective(engine, source, target, card,
                    card.getSpellId() == Card.SPELL_NANMAN ? "nanman" : "wanjian", false);
            if (ineffective) {
                return;
            }
        }
        switch (card.getSpellId()) {
            case Card.SPELL_JUEDOU -> applyDuel(engine, source, target);
            case Card.SPELL_GUOHE -> applyTakeOrStrip(engine, source, target, false);
            case Card.SPELL_SHUNSHOU -> applyTakeOrStrip(engine, source, target, true);
            case Card.SPELL_WUZHONG -> engine.drawCards(source, 2);
            case Card.SPELL_NANMAN -> applyAoeResponse(engine, source, target, true);
            case Card.SPELL_WANJIAN -> applyAoeResponse(engine, source, target, false);
            case Card.SPELL_TAOYUAN -> engine.healPlayer(target, 1);
            case Card.SPELL_WUGU -> applyWuguPick(engine, target);
            case Card.SPELL_JIEDAO -> applyJieDao(engine, target, source);
            case Card.SPELL_HUOGONG -> applyHuoGong(engine, source, target);
            case Card.SPELL_TAO -> {
                if (card.getConvertSkill() != null && !card.getConvertSkill().isEmpty()) {
                    engine.recoverHp(target, source, 1 + card.getViewBonusAmount(), "converted_tao");
                }
            }
            case Card.SPELL_JIU -> {
                if ((card.getConvertSkill() != null && !card.getConvertSkill().isEmpty())
                        && source.getTurnFlags().getJiuUsed() < engine.getConfig().getDefaultJiuLimit()) {
                    source.getTurnFlags().setJiuUsed(source.getTurnFlags().getJiuUsed() + 1);
                    source.getTurnFlags().setShaDamageBonus(1);
                }
            }
            default -> {
                if (card.isTiesuo()) {
                    engine.trySetChained(target, !target.isChained(), "tiesuo");
                } else if (card.isDelayedTrick()) {
                    if (!engine.isJudgeZoneAbolished(target) && !engine.isTargetProhibited(source, target, card)) {
                        target.getJudgeArea().add(card);
                        cardMoved = true;
                    }
                }
            }
        }
    }

    /** 火攻(83)：目标展示 1 张手牌（留手）→ 来源可弃 1 张同花色手牌（可取消）→ 火焰伤害 1（藤甲+1与铁索传导走 dealDamage）。 */
    private void applyHuoGong(GameEngine engine, Player source, Player target) {
        if (source == null || target == null || target.isDead() || target.getHand().isEmpty()) {
            return;
        }
        Map<String, String> showAttrs = new TreeMap<>();
        showAttrs.put("purpose", "huogong_show");
        showAttrs.put("cardSpell", String.valueOf(card.getSpellId()));
        RequestDecision showDec = engine.askController(target.getSeatId(), Request.of(
                RequestType.CHOOSE_CARDS, target.getSeatId(), sourceSeatId, target.getSeatId(),
                List.copyOf(target.getHand()), 1, 1, showAttrs));
        Card shown = pickHandByUid(target, showDec != null ? showDec.getSelectedCardUids() : List.of());
        if (shown == null) {
            shown = target.getHand().get(0);
        }
        Suit shownSuit = shown.getEffectiveSuit();
        Map<String, String> revealAttrs = new TreeMap<>();
        revealAttrs.put("purpose", "huogong");
        revealAttrs.put("suit", shownSuit == null ? "" : shownSuit.name());
        engine.getEventBus().publish(new GameEvent(EventType.CARD_REVEAL, target.getSeatId(),
                sourceSeatId, shown, 1, revealAttrs));

        if (source.isDead() || shownSuit == null) {
            return;
        }
        List<Card> matching = new ArrayList<>();
        for (Card c : source.getHand()) {
            if (c.getEffectiveSuit() == shownSuit) {
                matching.add(c);
            }
        }
        if (matching.isEmpty()) {
            return;
        }
        Map<String, String> costAttrs = new TreeMap<>();
        costAttrs.put("purpose", "huogong_discard");
        costAttrs.put("showSuit", shownSuit.name());
        RequestDecision costDec = engine.askController(source.getSeatId(), Request.of(
                RequestType.CHOOSE_CARDS, source.getSeatId(), target.getSeatId(), source.getSeatId(),
                List.copyOf(matching), 0, 1, costAttrs));
        Card costCard = costDec == null ? null : pickCardByUid(matching, costDec.getSelectedCardUids());
        if (costCard == null) {
            return;
        }
        if (engine.discardPlayerCard(source, costCard, "huogong_cost") && !target.isDead()) {
            engine.dealDamage(target, source, 1, "fire", card);
        }
    }

    private static Card pickHandByUid(Player p, List<Integer> uids) {
        return uids.isEmpty() ? null : pickCardByUid(p.getHand(), uids);
    }

    private static Card pickCardByUid(List<Card> pool, List<Integer> uids) {
        if (uids == null || uids.isEmpty()) {
            return null;
        }
        int uid = uids.get(0);
        for (Card c : pool) {
            if (c.getUid() == uid) {
                return c;
            }
        }
        return null;
    }

    private List<Card> sourceCardBundle() {
        return materialCards.isEmpty() ? List.of(card) : List.copyOf(materialCards);
    }

    private boolean notifyIfCardIneffective(GameEngine engine, Player source, Player target,
                                            Card cardForCheck, String purpose, boolean ignoreArmor) {
        SkillContext checkCtx = engine.checkCardTargetIneffective(source, target, cardForCheck,
                purpose, ignoreArmor);
        if (!checkCtx.getBoolean("ineffective")) {
            return false;
        }
        String reason = checkCtx.getString("ineffectiveReason", "armor");
        engine.getEventBus().publish(new GameEvent(EventType.CARD_INEFFECTIVE, sourceSeatId, target.getSeatId(),
                cardForCheck, 0, Map.of("reason", reason, "scope", "target")));
        engine.getSkillEngine().emit(TriggerTiming.CARD_INEFFECTIVE, checkCtx);
        return true;
    }

    private com.sgsreplica.core.sgs.skill.DamageContext shaDamageContext(
            Player target, Player source, Card shaToResolve, boolean ignoreArmor) {
        com.sgsreplica.core.sgs.skill.DamageContext dc =
                new com.sgsreplica.core.sgs.skill.DamageContext(target, source, 1 + bonusDamage,
                        shaToResolve.getNature(), shaToResolve, sourceCardBundle(), ignoreArmor);
        dc.getAttributes().put("redSha", shaToResolve.isSha() && shaToResolve.isRed());
        return dc;
    }

    private void applyShaOnTarget(GameEngine engine, Player source, Player target,
                                  boolean ignoreArmor, Card effectiveSha) {
        Card shaToResolve = effectiveSha != null ? effectiveSha : card;
        if (notifyIfCardIneffective(engine, source, target, shaToResolve, "sha", ignoreArmor)) {
            return;
        }
        if (engine.getSkillEngine().consumeShaGivenAway(card, target.getSeatId())) {
            return;
        }
        SkillContext readyCtx = new SkillContext(engine, TriggerTiming.CARD_RESPONSE_READY)
                .setActor(source).setTarget(target).setCard(shaToResolve)
                .setPurpose("sha_response_ready").setFlag("ignoreArmor", ignoreArmor);
        engine.getSkillEngine().emit(TriggerTiming.CARD_RESPONSE_READY, readyCtx);
        if (readyCtx.getBoolean("forbidShan")
                || engine.getSkillEngine().isResponseForbidden(shaToResolve)) {
            engine.dealDamage(shaDamageContext(target, source, shaToResolve, ignoreArmor));
            return;
        }
        int requiredShan = engine.getSkillEngine()
                .queryResponseCount(target, source, shaToResolve, "sha_shan", 1);
        int proxyShan = target.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LORD
                ? engine.performLordProxyCard(target, Card.SPELL_SHAN, "sha", requiredShan, "hujia") : 0;
        int shanCount = proxyShan;
        SkillContext respCtx = new SkillContext(engine, TriggerTiming.TARGET_RESPONSE)
                .setActor(source).setTarget(target).setCard(shaToResolve).setPurpose("sha_shan")
                .setFlag("needsShan", shanCount < requiredShan).setNumeric("shanCount", shanCount)
                .setFlag("ignoreArmor", ignoreArmor);
        engine.getSkillEngine().emit(TriggerTiming.TARGET_RESPONSE, respCtx);
        shanCount = respCtx.getNumeric("shanCount", proxyShan);
        int remaining = requiredShan - shanCount;
        if (remaining == 1) {
            List<Card> shans = filterKind(target.getHand(), "shan");
            Request req = Request.of(RequestType.SHAN, target.getSeatId(), sourceSeatId, target.getSeatId(),
                    shans, 0, 1, Map.of("shaUid", String.valueOf(shaToResolve.getUid()), "purpose", "sha"));
            Card shan = engine.pickFromCandidates(shans,
                    engine.askController(target.getSeatId(), req).getSelectedCardUids());
            if (shan != null && target.getHand().remove(shan)) {
                engine.getState().getDiscardPile().add(shan);
                engine.getSkillEngine().notifyCardToDiscard(shan, target, "respond_shan");
                engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, target.getSeatId(),
                        sourceSeatId, shan, 1, Map.of("respond", "sha")));
                engine.getSkillEngine().notifyCardLost(target, List.of(shan), "respond_shan");
                engine.notifyShanUsedOrPlayed(target, shan, "hand_shan");
                shanCount++;
            }
        } else if (remaining > 1) {
            List<Card> shans = filterKind(target.getHand(), "shan");
            Request req = Request.of(RequestType.SHAN, target.getSeatId(), sourceSeatId, target.getSeatId(),
                    shans, 0, remaining, Map.of("shaUid", String.valueOf(shaToResolve.getUid()),
                            "purpose", "sha", "responseNeed", String.valueOf(remaining)));
            List<Integer> uids = engine.askController(target.getSeatId(), req).getSelectedCardUids();
            for (Integer uid : uids) {
                Card shan = engine.pickFromCandidates(shans, List.of(uid));
                if (shan != null && !engine.getState().getDiscardPile().contains(shan)
                        && target.getHand().remove(shan)) {
                    engine.getState().getDiscardPile().add(shan);
                    engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, target.getSeatId(),
                            sourceSeatId, shan, 1, Map.of("respond", "sha")));
                    engine.getSkillEngine().notifyCardLost(target, List.of(shan), "respond_shan");
                    shanCount++;
                }
            }
        }

        if (shanCount < requiredShan) {
            shanCount += engine.respondWithConvertedCards(target, source, Card.SPELL_SHAN,
                    "sha", "sha_shan_convert", requiredShan - shanCount);
        }
        if (shanCount >= requiredShan) {
            engine.getEventBus().publish(new GameEvent(EventType.CARD_DODGED, sourceSeatId, target.getSeatId(),
                    shaToResolve, 0, Map.of("purpose", "sha")));
            SkillContext dodgedCtx = new SkillContext(engine, TriggerTiming.CARD_DODGED)
                    .setActor(source).setTarget(target).setCard(shaToResolve).setPurpose("sha")
                    .setCards(sourceCardBundle()).setFlag("ignoreArmor", ignoreArmor)
                    .setNumeric("damageAmount", 1 + bonusDamage);
            engine.getSkillEngine().emit(TriggerTiming.CARD_DODGED, dodgedCtx);
            return;
        }
        engine.dealDamage(shaDamageContext(target, source, shaToResolve, ignoreArmor));
    }

    private static List<Card> filterKind(List<Card> hand, String kind) {
        List<Card> out = new ArrayList<>();
        for (Card c : hand) {
            if (("sha".equals(kind) && c.isSha()) || ("shan".equals(kind) && c.isShan())) {
                out.add(c);
            }
        }
        return out;
    }

    private void applyDuel(GameEngine engine, Player source, Player target) {
        if (notifyIfCardIneffective(engine, source, target, card, "juedou", false)) {
            return;
        }
        runDuelLoop(engine, source, target, card);
    }

    /** 公共决斗循环：target 先出杀、双方交替，响应张数走 RESPONSE_LIMIT（无双等），来源为未出满杀者的对手。 */
    public static void runDuelLoop(GameEngine engine, Player source, Player target, Card card) {
        GameState state = engine.getState();
        if (engine.getSkillEngine().isResponseForbidden(card)) {
            engine.dealDamage(target, source, 1, "normal", card);
            return;
        }
        boolean targetTurn = true;
        for (int round = 0; round < 512; round++) {
            Player current = targetTurn ? target : source;
            Player other = targetTurn ? source : target;
            if (current.isDead() || state.isGameOver()) {
                return;
            }
            int needSha = engine.getSkillEngine().queryResponseCount(current, other, card, "juedou_sha", 1);
            int played = 0;
            for (int guard = 0; played < needSha && guard < 32; guard++) {
                int remaining = needSha - played;
                List<Card> shas = filterKind(current.getHand(), "sha");
                Request req = Request.of(RequestType.SHA, current.getSeatId(), source.getSeatId(),
                        target.getSeatId(), shas, 0, 1,
                        Map.of("purpose", "juedou", "round", String.valueOf(round)));
                RequestDecision d = engine.askController(current.getSeatId(), req);
                Card sha = engine.pickFromCandidates(shas, d.getSelectedCardUids());
                if (sha != null) {
                    current.getHand().remove(sha);
                    state.getDiscardPile().add(sha);
                    current.getTurnFlags().setShaUsedOrPlayed(true);
                    engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, current.getSeatId(),
                            other.getSeatId(), sha, 1,
                            Map.of("respond", "juedou", "duelUser", String.valueOf(source.getSeatId()))));
                    engine.getSkillEngine().notifyCardLost(current, List.of(sha), "juedou");
                    played++;
                    continue;
                }
                if (tryZhangbaResponseCard(engine, current, other, "juedou_zhangba", "juedou") != null) {
                    played++;
                    continue;
                }
                int proxied = engine.performLordProxySha(current, "juedou", remaining);
                if (proxied > 0) {
                    played += proxied;
                    continue;
                }
                int conv = engine.respondWithConvertedCards(current, other, Card.SPELL_SHA,
                        "juedou", "juedou_convert", remaining);
                if (conv > 0) {
                    played += conv;
                    continue;
                }
                break;
            }
            if (played >= needSha) {
                targetTurn = !targetTurn;
                continue;
            }
            engine.dealDamage(current, other, 1, "normal", card);
            return;
        }
        throw new IllegalStateException("决斗轮次异常超限");
    }

    private static Card tryZhangbaResponseCard(GameEngine engine, Player responder, Player other,
                                        String purpose, String respondLabel) {
        boolean hasZhangba = responder.getEquipment(EquipSlot.WEAPON)
                .map(e -> e.getCard().getSpellId() == EquipmentSkillFactory.SPELL_ZHANGBA).orElse(false);
        if (!hasZhangba || responder.getHand().size() < 2) {
            return null;
        }
        List<Card> hand = new ArrayList<>(responder.getHand());
        RequestDecision d = engine.askController(responder.getSeatId(),
                Request.of(RequestType.CHOOSE_CARDS, responder.getSeatId(), responder.getSeatId(), other.getSeatId(),
                        hand, 0, 2, Map.of("purpose", purpose)));
        List<Card> pair = new ArrayList<>();
        for (Integer uid : d.getSelectedCardUids()) {
            Card c = engine.pickFromCandidates(hand, List.of(uid));
            if (c != null && !pair.contains(c)) {
                pair.add(c);
            }
        }
        if (pair.size() != 2) {
            return null;
        }
        responder.getHand().remove(pair.get(0));
        responder.getHand().remove(pair.get(1));
        responder.getTurnFlags().setShaUsedOrPlayed(true);
        if (!hasCardUid(engine.getState().getDiscardPile(), pair.get(0).getUid())) {
            engine.getState().getDiscardPile().add(pair.get(0));
        }
        if (!hasCardUid(engine.getState().getDiscardPile(), pair.get(1).getUid())) {
            engine.getState().getDiscardPile().add(pair.get(1));
        }
        Card virtualSha = EquipmentSkillFactory.buildVirtualShaFromMaterials(
                -500000 - pair.get(0).getUid() - pair.get(1).getUid(), pair.get(0), pair.get(1));
        engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, responder.getSeatId(), other.getSeatId(),
                virtualSha, 2, Map.of("respond", respondLabel, "from", "zhangba")));
        engine.getSkillEngine().notifyCardLost(responder, pair, respondLabel + "_zhangba");
        return virtualSha;
    }

    private void applyTakeOrStrip(GameEngine engine, Player source, Player target, boolean takeToHand) {
        List<Card> areaCards = engine.cardsInAreas(target);
        if (areaCards.isEmpty()) {
            return;
        }
        Request req = Request.of(RequestType.CHOOSE_CARDS, source.getSeatId(), source.getSeatId(),
                target.getSeatId(), areaCards, 1, 1, Map.of("purpose", takeToHand ? "shunshou" : "guohe"));
        RequestDecision d = engine.askController(source.getSeatId(), req);
        if (!takeToHand && !engine.getSkillEngine().equipGuardListEmpty()) {
            List<Card> legalDiscard = new ArrayList<>();
            for (Card cand : areaCards) {
                if (!engine.getSkillEngine().isEquipDiscardProtected(target, cand)) {
                    legalDiscard.add(cand);
                }
            }
            if (legalDiscard.isEmpty()) {
                return;
            }
            areaCards = legalDiscard;
            req = Request.of(RequestType.CHOOSE_CARDS, source.getSeatId(), source.getSeatId(),
                    target.getSeatId(), areaCards, 1, 1, Map.of("purpose", "guohe"));
            d = engine.askController(source.getSeatId(), req);
        }
        Card chosen = engine.pickFromCandidates(areaCards, d.getSelectedCardUids());
        if (chosen == null) {
            chosen = areaCards.get(0);
        }
        engine.removeCardFromAreas(target, chosen);
        if (takeToHand) {
            chosen.clearConvertView();
            source.getHand().add(chosen);
            engine.getSkillEngine().notifyCardGained(source, List.of(chosen), "shunshou");
        } else {
            engine.getState().getDiscardPile().add(chosen);
        }
        engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, source.getSeatId(),
                target.getSeatId(), chosen, 1, Map.of("action", takeToHand ? "shunshou" : "guohe")));
    }

    private void applyAoeResponse(GameEngine engine, Player source, Player target, boolean isNanman) {
        String kind = isNanman ? "sha" : "shan";
        String purpose = isNanman ? "nanman" : "wanjian";
        if (engine.getSkillEngine().isResponseForbidden(card)) {
            Player aoeSource = engine.getSkillEngine().resolveAoeDamageSource(source, target, card, purpose);
            engine.dealDamage(target, aoeSource, 1, "normal", card, sourceCardBundle());
            return;
        }
        if (!isNanman) {
            if (target.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LORD
                    && engine.performLordProxyCard(target, Card.SPELL_SHAN, "wanjian", 1, "hujia") > 0) {
                return;
            }
            SkillContext respCtx = new SkillContext(engine, TriggerTiming.TARGET_RESPONSE)
                    .setActor(source).setTarget(target).setCard(card).setPurpose("wanjian_shan")
                    .setFlag("needsShan", true);
            engine.getSkillEngine().emit(TriggerTiming.TARGET_RESPONSE, respCtx);
            if (respCtx.getBoolean("shanProvided")) {
                return;
            }
        }
        List<Card> respCards = filterKind(target.getHand(), kind);
        RequestType type = isNanman ? RequestType.SHA : RequestType.SHAN;
        Map<String, String> ctxMap = new LinkedHashMap<>();
        ctxMap.put("purpose", purpose);
        Request req = Request.of(type, target.getSeatId(), sourceSeatId, target.getSeatId(),
                respCards, 0, 1, ctxMap);
        Card chosen = engine.pickFromCandidates(respCards,
                engine.askController(target.getSeatId(), req).getSelectedCardUids());
        if (chosen != null) {
            target.getHand().remove(chosen);
            engine.getState().getDiscardPile().add(chosen);
            if (isNanman) {
                target.getTurnFlags().setShaUsedOrPlayed(true);
            }
            engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, target.getSeatId(),
                    sourceSeatId, chosen, 1, Map.of("respond", purpose)));
            engine.getSkillEngine().notifyCardLost(target, List.of(chosen), purpose, true, source);
        } else if (isNanman
                && tryZhangbaResponseCard(engine, target, source, "nanman_zhangba", "nanman") != null) {
            // 丈八两张手牌当杀响应南蛮：牌面已入弃牌堆且未累加 shaUsed
        } else if (isNanman && engine.performLordProxySha(target, "nanman", 1) > 0) {
            // 主公技激将：同势力队友代打出杀
        } else if (engine.respondWithConvertedCards(target, source,
                isNanman ? Card.SPELL_SHA : Card.SPELL_SHAN, purpose, purpose + "_convert", 1) > 0) {
            // 武圣/龙胆等原实例转化杀或闪响应南蛮/万箭
        } else {
            Player aoeSource = engine.getSkillEngine().resolveAoeDamageSource(source, target, card, purpose);
            engine.dealDamage(target, aoeSource, 1, "normal", card, sourceCardBundle());
        }
    }

    private void applyWuguPick(GameEngine engine, Player target) {
        if (wuguPool.isEmpty()) {
            return;
        }
        Request req = Request.of(RequestType.CHOOSE_CARDS, target.getSeatId(), sourceSeatId,
                target.getSeatId(), new ArrayList<>(wuguPool), 1, 1, Map.of("purpose", "wugu"));
        RequestDecision d = engine.askController(target.getSeatId(), req);
        Card chosen = engine.pickFromCandidates(wuguPool, d.getSelectedCardUids());
        if (chosen == null) {
            chosen = wuguPool.get(0);
        }
        wuguPool.remove(chosen);
        target.getHand().add(chosen);
        engine.getSkillEngine().notifyCardGained(target, List.of(chosen), "wugu");
        engine.getEventBus().publish(new GameEvent(EventType.CARD_DRAW, target.getSeatId(),
                sourceSeatId, chosen, 1, Map.of("from", "wugu")));
    }

    private void applyJieDao(GameEngine engine, Player holder, Player borrower) {
        Player victim = engine.getState().getSeatById(secondaryTargetSeatId);
        if (victim == null || victim.isDead() || holder.isDead()) {
            return;
        }
        // 借刀出的杀非出牌阶段空闲点使用，不检查也不累加 holder 的 shaUsed
        List<Card> shas = filterKind(holder.getHand(), "sha");
        Request req = Request.of(RequestType.SHA, holder.getSeatId(), sourceSeatId, victim.getSeatId(),
                shas, 0, 1, Map.of("purpose", "jiedao", "weaponUid",
                        String.valueOf(holder.getEquipment(EquipSlot.WEAPON)
                                .map(e -> e.getCard().getUid()).orElse(0))));
        Card sha = engine.pickFromCandidates(shas, engine.askController(holder.getSeatId(), req).getSelectedCardUids());
        if (sha != null) {
            holder.getHand().remove(sha);
            engine.getState().getDiscardPile().add(sha);
            holder.getTurnFlags().setShaUsedOrPlayed(true);
            engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, holder.getSeatId(),
                    victim.getSeatId(), sha, 1, Map.of("respond", "jiedao")));
            engine.getSkillEngine().notifyCardLost(holder, List.of(sha), "jiedao");
            handleBorrowedShaOnVictim(engine, holder, victim, sha);
            return;
        }
        Card zbSha = tryZhangbaResponseCard(engine, holder, victim, "jiedao_zhangba", "jiedao");
        if (zbSha != null) {
            handleBorrowedShaOnVictim(engine, holder, victim, zbSha);
        } else {
            engine.removeEquipment(holder, EquipSlot.WEAPON, "jiedao_take", EquipDest.TO_RECEIVER_HAND, borrower);
        }
    }

    private void handleBorrowedShaOnVictim(GameEngine engine, Player holder, Player victim, Card sha) {
        if (notifyIfCardIneffective(engine, holder, victim, sha, "sha", false)) {
            return;
        }
        int requiredShan = engine.getSkillEngine().queryResponseCount(victim, holder, sha, "sha_shan", 1);
        int shanCount = victim.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LORD
                ? engine.performLordProxyCard(victim, Card.SPELL_SHAN, "jiedao", requiredShan, "hujia") : 0;
        SkillContext respCtx = new SkillContext(engine, TriggerTiming.TARGET_RESPONSE)
                .setActor(holder).setTarget(victim).setCard(sha).setPurpose("jiedao_shan")
                .setFlag("needsShan", shanCount < requiredShan).setNumeric("shanCount", shanCount);
        engine.getSkillEngine().emit(TriggerTiming.TARGET_RESPONSE, respCtx);
        shanCount = respCtx.getNumeric("shanCount", shanCount);
        while (shanCount < requiredShan) {
            List<Card> shans = filterKind(victim.getHand(), "shan");
            Request shanReq = Request.of(RequestType.SHAN, victim.getSeatId(), holder.getSeatId(),
                    victim.getSeatId(), shans, 0, 1,
                    Map.of("purpose", "jiedao", "shaUid", String.valueOf(sha.getUid())));
            Card shan = engine.pickFromCandidates(shans,
                    engine.askController(victim.getSeatId(), shanReq).getSelectedCardUids());
            if (shan == null || !victim.getHand().remove(shan)) {
                break;
            }
            engine.getState().getDiscardPile().add(shan);
            engine.getEventBus().publish(new GameEvent(EventType.CARD_PLAY, victim.getSeatId(),
                    holder.getSeatId(), shan, 1, Map.of("respond", "sha")));
            engine.getSkillEngine().notifyCardLost(victim, List.of(shan), "respond_shan");
            shanCount++;
        }
        if (shanCount < requiredShan) {
            shanCount += engine.respondWithConvertedCards(victim, holder, Card.SPELL_SHAN,
                    "jiedao", "jiedao_shan_convert", requiredShan - shanCount);
        }
        if (shanCount < requiredShan) {
            engine.dealDamage(victim, holder, 1, sha.getNature(), sha);
        }
    }
}
