package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.ConversionRule;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.ShenSkillIds;
import com.sgsreplica.core.sgs.skill.ShenSkillSupport;
import com.sgsreplica.core.sgs.skill.Skill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3a P1 框架先测：开局时机/七星背牌、有时限废除、始终横置与光环、视为牌视图、死亡单次判定、极略映射。 */
class FrameworkP1B13aTest {
    private static java.util.function.Consumer<SkillContext> initialDealHook = ctx -> { };
    private static java.util.function.Consumer<SkillContext> gameStartHook = ctx -> { };

    @BeforeAll
    static void registerProbeFactorySkills() {
        GeneralSkillFactory.register(901001, id -> new AbstractSkill("test-initial-deal", "七星探针", id,
                Set.of(SkillTag.LOCKED), 10, TriggerTiming.INITIAL_DEAL) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                initialDealHook.accept(ctx);
            }
        });
        GeneralSkillFactory.register(901002, id -> new AbstractSkill("test-game-start", "狂暴探针", id,
                Set.of(SkillTag.LOCKED), 10, TriggerTiming.GAME_START) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                gameStartHook.accept(ctx);
            }
        });
    }

    private static List<Hero> plainHeroes() {
        List<Hero> out = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            out.add(new Hero(600 + i, "将" + i, 4, List.of(), 1, 1));
        }
        return out;
    }

    private static GameEngine clean(long seed) {
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(plainHeroes(), TestSupport.mixedDeck(160));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.getJudgeArea().clear();
            p.setHp(4);
            p.setMaxHp(4);
            p.getTurnFlags().clearAll();
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setPhase(Phase.PLAY);
        return e;
    }

    private static Card card(int uid, int spell, String name, Suit suit) {
        return new Card(uid, uid, spell, name, suit, 5);
    }

    private static Card equip(int uid, int typeId, String name, Suit suit) {
        return new Card(uid, uid, 300 + typeId, name, suit, 5, typeId, 0, false, null);
    }

    private static Skill listener(String id, TriggerTiming timing, java.util.function.Consumer<SkillContext> fn) {
        return new AbstractSkill(id, id, 900001, Set.of(SkillTag.TRIGGERED), 20, timing) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                fn.accept(ctx);
            }
        };
    }

    private static long countEvents(GameEngine e, EventType type) {
        return e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == type).count();
    }

    @Test
    void initialDealListenerSelectsFourOfElevenAndMarksSevenFaceDownStars() {
        GameEngine e = new GameEngine(GameConfig.standard5(140001L));
        e.setController(1, (st, req) -> {
            if ("qixing_keep".equals(req.getContext().get("purpose"))) {
                List<Card> sorted = new ArrayList<>(req.getCandidates());
                sorted.sort(java.util.Comparator.comparingInt(Card::getUid));
                return RequestDecision.ofCards(List.of(sorted.get(0).getUid(), sorted.get(1).getUid(),
                        sorted.get(2).getUid(), sorted.get(3).getUid()), List.of());
            }
            return RequestDecision.pass();
        });
        initialDealHook = ctx -> {
            Player p = ctx.getTarget();
            if (p.getSeatId() != 1) {
                return;
            }
            e.drawCards(p, 7);
            assertEquals(11, p.getHand().size());
            List<Card> kept = ShenSkillSupport.chooseCards(e, 1, "qixing_keep", p.getHand(), 4, 4);
            for (Card c : new ArrayList<>(p.getHand())) {
                if (kept.stream().noneMatch(k -> k.getUid() == c.getUid())) {
                    assertTrue(e.putCardOutside(p, ShenSkillIds.QI_XING, c, "qixing_star"));
                }
            }
            assertTrue(e.setOutsideGroupFaceDown(p, ShenSkillIds.QI_XING, true));
        };
        List<Hero> heroes = plainHeroes();
        heroes.set(0, new Hero(307, "神诸葛亮", 3, List.of(901001), 1, 5));
        int totalBefore = 160;
        try {
            e.initGame(heroes, TestSupport.mixedDeck(160));
        } finally {
            initialDealHook = ctx -> { };
        }
        Player p = e.getState().getSeatById(1);
        assertEquals(4, p.getHand().size());
        assertEquals(7, p.getOutsideCardsForSkill(ShenSkillIds.QI_XING).size());
        assertTrue(p.isOutsideGroupFaceDown(ShenSkillIds.QI_XING));
        assertTrue(p.toTraceString().contains(":outFd=[307]"));
        assertTrue(p.toTraceString().contains(":og={307="));
        assertEquals(totalBefore, e.totalPhysicalCardsInZones());
    }

    @Test
    void initialDealAndGameStartAreNotEmittedWithoutGeneralListener() {
        GameEngine e = new GameEngine(GameConfig.standard5(140002L));
        e.initGame(plainHeroes(), TestSupport.mixedDeck(160));
        long initCount = countEvents(e, EventType.GAME_INIT);
        assertEquals(1, initCount);
        assertFalse(e.getSkillEngine().hasGeneralSkillListenerFor(e.getState(), TriggerTiming.INITIAL_DEAL));
        assertFalse(e.getSkillEngine().hasGeneralSkillListenerFor(e.getState(), TriggerTiming.GAME_START));
        for (Player p : e.getState().getSeats()) {
            assertEquals(4, p.getHand().size());
            assertFalse(p.toTraceString().contains(":outFd="));
        }
    }

    @Test
    void gameStartHookAndInitialHpOverrideWorkWithoutAffectingDefaultHeroes() {
        GameEngine e = new GameEngine(GameConfig.standard5(140003L));
        List<Hero> heroes = plainHeroes();
        heroes.set(0, new Hero(212, "神甘宁", 6, List.of(), 1, 5, 3));
        heroes.set(1, new Hero(206, "神吕布", 5, List.of(901002), 1, 5));
        gameStartHook = ctx -> {
            Player owner = ctx.getOwner();
            if (owner.getSeatId() == 2) {
                owner.addMark(ShenSkillSupport.MARK_BAONU, 2);
            }
        };
        try {
            e.initGame(heroes, TestSupport.mixedDeck(160));
        } finally {
            gameStartHook = ctx -> { };
        }
        Player shen = e.getState().getSeatById(1);
        assertEquals(6, shen.getMaxHp());
        assertEquals(3, shen.getHp());
        assertEquals(2, e.getState().getSeatById(2).getMark(ShenSkillSupport.MARK_BAONU));
        assertTrue(e.getState().toTraceString().contains("baoNu=2"));
        assertEquals(4, e.getState().getSeatById(3).getHp());
    }

    @Test
    void timedAbolitionRestoresOnlyAtAnchorNextPlayPhase() {
        GameEngine e = clean(140004L);
        Player anchor = e.getState().getSeatById(2);
        Player victim = e.getState().getSeatById(3);
        Card weapon = equip(14101, 3, "青釭剑", Suit.SPADE);
        victim.getHand().add(weapon);
        assertTrue(e.equipFromHandDirect(victim, weapon, "test"));
        assertTrue(e.getSkillEngine().abolishEquipSlotTimed(victim, EquipSlot.WEAPON, 2, "duorui"));
        assertTrue(victim.isEquipSlotAbolished(EquipSlot.WEAPON));
        assertTrue(e.getState().toTraceString().contains("abt:3:WEAPON=2"));
        // 锚点本人同回合再次进入 PLAY 不恢复
        e.getSkillEngine().onPhaseStarted(anchor, Phase.PLAY);
        assertTrue(victim.isEquipSlotAbolished(EquipSlot.WEAPON));
        // 他人出牌阶段不恢复
        e.getSkillEngine().onTurnStarted(e.getState().getSeatById(4));
        e.getSkillEngine().onPhaseStarted(e.getState().getSeatById(4), Phase.PLAY);
        assertTrue(victim.isEquipSlotAbolished(EquipSlot.WEAPON));
        // 锚点下个回合出牌阶段自动恢复
        e.getSkillEngine().onTurnStarted(anchor);
        e.getSkillEngine().onPhaseStarted(anchor, Phase.PLAY);
        assertFalse(victim.isEquipSlotAbolished(EquipSlot.WEAPON));
        assertEquals(0, e.getSkillEngine().getTimedAbolitionCount());
        assertFalse(e.getState().toTraceString().contains("abt:"));
    }

    @Test
    void alwaysChainedBlocksUnchainAndElementalChainBreak() {
        GameEngine e = clean(140005L);
        Player shen = e.getState().getSeatById(1);
        Player other = e.getState().getSeatById(3);
        ShenSkillSupport.markAlwaysChained(e.getState(), 1);
        assertTrue(shen.isChained());
        assertFalse(e.trySetChained(shen, false, "unchain"));
        assertTrue(shen.isChained());
        other.setChained(true);
        e.dealDamage(shen, e.getState().getSeatById(2), 1, "fire", null);
        assertTrue(shen.isChained());
        assertFalse(other.isChained());
        assertTrue(e.getState().toTraceString().contains("alwC:1=1"));
    }

    @Test
    void chainedHandLimitAuraAppliesPlusTwoOnceAndDiesWithSource() {
        GameEngine e = clean(140006L);
        Player source = e.getState().getSeatById(1);
        Player chained = e.getState().getSeatById(2);
        Player normal = e.getState().getSeatById(3);
        ShenSkillSupport.setChainHandAura(e.getState(), 1, true);
        ShenSkillSupport.setChainHandAura(e.getState(), 4, true);
        chained.setChained(true);
        assertEquals(6, e.getSkillEngine().queryHandLimit(chained, 4));
        assertEquals(4, e.getSkillEngine().queryHandLimit(normal, 4));
        e.killPlayer(source, 2);
        assertEquals(6, e.getSkillEngine().queryHandLimit(chained, 4));
        e.killPlayer(e.getState().getSeatById(4), 2);
        assertEquals(4, e.getSkillEngine().queryHandLimit(chained, 4));
    }

    @Test
    void multiMaterialConversionRedPairBonusAndBlackPairDiscard() {
        GameEngine e = clean(140007L);
        Player actor = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        e.getSkillEngine().registerSkill(actor.getSeatId(),
                listener("dragon_soul_probe", TriggerTiming.CARD_CONVERT, ctx -> {
                    if (ctx.getOwnerSeatId() != actor.getSeatId()) {
                        return;
                    }
                    List<ConversionRule> rules = new ArrayList<>();
                    rules.add(new ConversionRule(317, "longhun_fire", actor.getSeatId(), Card.SPELL_SHA, "火杀",
                                    "fire", true, null, null, 1, Suit.DIAMOND, true)
                                    .withMaxMaterialCount(2).withRedPairBonus(1)
                                    .withBlackPairDiscardCurrent(true));
                    rules.add(new ConversionRule(317, "longhun_black_sha", actor.getSeatId(), Card.SPELL_SHA, "杀",
                                    "normal", true, null, null, 1, Suit.SPADE, true)
                                    .withMaxMaterialCount(2).withBlackPairDiscardCurrent(true));
                    ctx.put("conversionRules", rules);
                }));
        Card d1 = card(14201, 0, "方块牌", Suit.DIAMOND);
        Card d2 = card(14202, 0, "方块牌", Suit.DIAMOND);
        actor.getHand().addAll(List.of(d1, d2));
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(d1.getUid(), d2.getUid()),
                List.of(target.getSeatId())));
        e.playConvertedCard(Card.SPELL_SHA, List.of(d1.getUid(), d2.getUid()), List.of(target.getSeatId()));
        assertEquals(2, target.getHp());
        assertTrue(e.getState().getDiscardPile().contains(d1));
        assertTrue(e.getState().getDiscardPile().contains(d2));
        // 双黑材料：使用后弃当前回合角色一张牌（三张牌从 actor 区域消失）
        actor.getTurnFlags().setShaUsed(0);
        Card s1 = card(14203, 0, "黑桃牌", Suit.SPADE);
        Card s2 = card(14204, 0, "黑桃牌", Suit.SPADE);
        Card extra = card(14205, 0, "弃置牌", Suit.CLUB);
        actor.getHand().addAll(List.of(s1, s2, extra));
        e.playConvertedCard(Card.SPELL_SHA, List.of(s1.getUid(), s2.getUid()), List.of(target.getSeatId()));
        assertEquals(1, target.getHp());
        assertTrue(e.getState().getDiscardPile().contains(extra));
    }

    @Test
    void convertedTaoDoubleRedHeartHealsTwoAndViewBonusAppearsInTrace() {
        GameEngine e = clean(140008L);
        Player actor = e.getState().getCurrentPlayer();
        actor.setHp(2);
        e.getSkillEngine().registerSkill(actor.getSeatId(),
                listener("longhun_tao_probe", TriggerTiming.CARD_CONVERT, ctx -> {
                    if (ctx.getOwnerSeatId() != actor.getSeatId()) {
                        return;
                    }
                    ctx.put("conversionRules", List.of(new ConversionRule(317, "longhun_tao", actor.getSeatId(),
                        Card.SPELL_TAO, "桃",
                                    "normal", true, null, null, 1, Suit.HEART, true)
                                    .withMaxMaterialCount(2).withRedPairBonus(1)));
                }));
        Card h1 = card(14301, 0, "红桃牌", Suit.HEART);
        Card h2 = card(14302, 0, "红桃牌", Suit.HEART);
        actor.getHand().addAll(List.of(h1, h2));
        assertTrue(e.canPlayConvertedCard(Card.SPELL_TAO, List.of(h1.getUid(), h2.getUid()), List.of()));
        e.playConvertedCard(Card.SPELL_TAO, List.of(h1.getUid(), h2.getUid()), List.of());
        assertEquals(4, actor.getHp());
        assertTrue(e.getEventBus().getHistory().stream()
                .anyMatch(ev -> ev.getType() == EventType.HP_CHANGE && ev.getValue() == 4));
    }

    @Test
    void batchConvertedShanResponseConsumesTwoCardsAsOneResponse() {
        GameEngine e = clean(140009L);
        Player responder = e.getState().getSeatById(2);
        Player current = e.getState().getCurrentPlayer();
        e.getSkillEngine().registerSkill(responder.getSeatId(),
                listener("longhun_shan_probe", TriggerTiming.CARD_CONVERT, ctx -> {
                    if (ctx.getOwnerSeatId() != responder.getSeatId()) {
                        return;
                    }
                    ctx.put("conversionRules", List.of(new ConversionRule(317, "longhun_shan", responder.getSeatId(),
                        Card.SPELL_SHAN, "闪",
                                    "normal", true, null, null, 1, Suit.CLUB, true)
                                    .withMaxMaterialCount(2).withBlackPairDiscardCurrent(true)));
                }));
        Card c1 = card(14401, 0, "梅花牌", Suit.CLUB);
        Card c2 = card(14402, 0, "梅花牌", Suit.CLUB);
        Card currentCard = card(14403, 1, "杀", Suit.HEART);
        responder.getHand().addAll(List.of(c1, c2));
        current.getHand().add(currentCard);
        e.setController(responder.getSeatId(), (st, req) -> {
            if ("sha_shan_convert".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCards(List.of(c1.getUid(), c2.getUid()), List.of());
            }
            return RequestDecision.pass();
        });
        assertEquals(1, e.respondWithConvertedCards(responder, current, Card.SPELL_SHAN,
                "sha", "sha_shan_convert", 1));
        assertTrue(e.getState().getDiscardPile().contains(c1));
        assertTrue(e.getState().getDiscardPile().contains(c2));
        assertTrue(e.getState().getDiscardPile().contains(currentCard));
    }

    @Test
    void wuxieTwoSpadesConsumeTwoMaterialsAsOneChainCard() {
        GameEngine e = clean(140010L);
        Player p = e.getState().getSeatById(2);
        e.getSkillEngine().registerSkill(p.getSeatId(),
                listener("longhun_wuxie_probe", TriggerTiming.CARD_CONVERT, ctx -> {
                    if (ctx.getOwnerSeatId() != p.getSeatId()) {
                        return;
                    }
                    ctx.put("conversionRules", List.of(new ConversionRule(317, "longhun_wuxie", p.getSeatId(),
                        Card.SPELL_WUXIE, "无懈可击",
                                    "normal", true, null, null, 1, Suit.SPADE, true)
                                    .withMaxMaterialCount(2)));
                }));
        Card s1 = card(14501, 0, "黑桃牌", Suit.SPADE);
        Card s2 = card(14502, 0, "黑桃牌", Suit.SPADE);
        p.getHand().addAll(List.of(s1, s2));
        Card main = e.consumeConvertedWuxieMaterials(p, List.of(s1.getUid(), s2.getUid()), List.of(s1, s2));
        assertNotNull(main);
        assertEquals(Card.SPELL_WUXIE, main.getSpellId());
        assertTrue(e.getState().getDiscardPile().contains(s2));
        assertFalse(p.getHand().contains(s1));
        assertFalse(p.getHand().contains(s2));
    }

    @Test
    void directDeathJudgeOnceFlipsOnceAllowsReplaceAndBlocksSecondJudge() {
        GameEngine e = clean(140011L);
        Player target = e.getState().getSeatById(2);
        Card peach = card(14601, Card.SPELL_TAO, "桃", Suit.HEART);
        e.getState().getSeatById(3).getHand().add(peach);
        e.getSkillEngine().registerSkill(3, listener("huicai_probe", TriggerTiming.JUDGE_REPLACE, ctx -> {
            if (ctx.getJudge() != null && "wuhun".equals(ctx.getJudge().getJudgeKind())) {
                ctx.getJudge().replaceJudgeCard(peach, 3);
            }
        }));
        assertFalse(e.runDirectDeathJudgeOnce("wuhun:1", target, null, "wuhun", 1,
                (flip, p) -> !flip.isTao() && !"桃园结义".equals(flip.getName())));
        assertFalse(target.isDead());
        assertEquals(1, countEvents(e, EventType.JUDGE_FLIP));
        assertTrue(e.getSkillEngine().hasListenerFor(TriggerTiming.JUDGE_REPLACE));
        assertTrue(e.getState().toTraceString().contains("djDone:wuhun:1=1"));
        assertFalse(e.runDirectDeathJudgeOnce("wuhun:1", target, null, "wuhun", 1, (flip, p) -> true));
        assertEquals(1, countEvents(e, EventType.JUDGE_FLIP));
    }

    @Test
    void directDeathJudgeOnceLethalKillsWithoutDyingAndReentranceIsRefused() {
        GameEngine e = clean(140012L);
        Player target = e.getState().getSeatById(2);
        AtomicInteger reentrant = new AtomicInteger();
        e.getSkillEngine().registerSkill(1, listener("reentry_probe", TriggerTiming.JUDGE_AFTER, ctx -> {
            if ("wuhun".equals(ctx.getPurpose())) {
                reentrant.set(e.runDirectDeathJudgeOnce("wuhun:1", target, null, "wuhun", 1,
                        (flip, p) -> true) ? 1 : -1);
            }
        }));
        assertTrue(e.runDirectDeathJudgeOnce("wuhun:1", target, null, "wuhun", 1, (flip, p) -> true));
        assertTrue(target.isDead());
        assertEquals(-1, reentrant.get());
        assertEquals(1, countEvents(e, EventType.JUDGE_FLIP));
        assertEquals(0, countEvents(e, EventType.DYING_START));
    }

    @Test
    void jiLueSimulationMappingIsBijectiveAndResolvesToRegisteredInternalSkills() {
        int[] simIds = {719, 106, 687, 53, 117};
        int[] internalIds = {48, 106, 39, 53, 117};
        for (int param = 1; param <= 5; param++) {
            int sim = ShenSkillSupport.jiLueSimSkillByParam(param);
            assertEquals(simIds[param - 1], sim);
            assertEquals(param, ShenSkillSupport.jiLueParamOfSimSkill(sim));
            assertEquals(internalIds[param - 1], ShenSkillSupport.jiLueInternalSkillId(sim));
            assertTrue(GeneralSkillFactory.supports(ShenSkillSupport.jiLueInternalSkillId(sim)));
        }
        assertEquals(-1, ShenSkillSupport.jiLueSimSkillByParam(0));
        assertEquals(-1, ShenSkillSupport.jiLueParamOfSimSkill(999));
        assertTrue(ShenSkillIds.contains(ShenSkillIds.QI_XING));
    }

    @Test
    void p1StateAndEventTraceDeterministicAcrossTwoIdenticalRuns() {
        String first = runDeterministicScript(140013L);
        String second = runDeterministicScript(140013L);
        assertEquals(first, second);
        assertNotEquals("", first);
    }

    private static String runDeterministicScript(long seed) {
        GameEngine e = clean(seed);
        Player p = e.getState().getCurrentPlayer();
        ShenSkillSupport.markAlwaysChained(e.getState(), 1);
        ShenSkillSupport.setChainHandAura(e.getState(), 1, true);
        e.getSkillEngine().abolishEquipSlotTimed(e.getState().getSeatById(3), EquipSlot.WEAPON, 2, "duorui");
        p.getHand().add(equip(14701, 3, "青釭剑", Suit.SPADE));
        e.equipFromHandDirect(p, p.getHand().get(0), "test");
        e.runDirectDeathJudgeOnce("wuhun:test", e.getState().getSeatById(2), null, "wuhun", 1,
                (flip, t) -> flip.getNumber() > 12);
        return e.getState().toTraceString() + "\n===\n" + String.join("\n", e.getEventBus().getTraceLines());
    }
}
