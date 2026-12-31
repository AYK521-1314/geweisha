package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.ShenHeroes;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.session.MatchPlaySupport;
import com.sgsreplica.core.sgs.session.MatchSetup;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.ShenSkillIds;
import com.sgsreplica.core.sgs.skill.ShenSkillSupport;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3a P3：12 将跨技能交互、限定/觉醒差异、极略派生、86 池联动与跨回合可复现性测试。 */
class ShenInteractionsB13aTest {
    private static void awakenSima(GameEngine e) {
        Player p = e.getState().getSeatById(1);
        p.setMark("ren", 4);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.PREPARE));
    }

    @Test
    void allThirtyInitialAndDerivedSpellIdsRegisteredAndHeroTableExact() {
        assertEquals(30, ShenSkillIds.INITIAL.size());
        assertEquals(4, ShenSkillIds.DERIVED.size());
        assertEquals(34, ShenSkillIds.ALL.size());
        for (Integer id : ShenSkillIds.ALL) {
            assertTrue(GeneralSkillFactory.supports(id), "SpellId 未注册: " + id);
        }
        Set<Integer> fromHeroes = new java.util.TreeSet<>();
        for (var h : ShenHeroes.all()) {
            assertEquals(5, h.getCountry());
            fromHeroes.addAll(h.getSkillIds());
        }
        assertEquals(ShenSkillIds.INITIAL, fromHeroes);
        assertEquals(86, ShenHeroes.mixedPool86().size());
        assertEquals(6, ShenHeroes.byId(212).getHpLimit());
        assertEquals(3, ShenHeroes.byId(212).getInitialHp());
        assertEquals(List.of(177, 178, 3932), ShenHeroes.byId(211).getSkillIds());
    }

    @Test
    void activeSkillPurposeIsolatesCoexistingLvBuActives() {
        GameEngine e = ShenTestSupport.scene(150301L,
                ShenTestSupport.hero(206, "神吕布", 5, 0, 314, 315), true);
        Player p = e.getState().getCurrentPlayer();
        p.setMark("baoNu", 8);
        e.setController(1, (st, req) -> new RequestDecision(
                req.getCandidates().isEmpty() ? List.of() : List.of(req.getCandidates().get(0).getUid()),
                List.of(2), "2"));
        assertTrue(e.triggerActiveSkill(1, "sn_wuqian", List.of(2), List.of()));
        assertEquals(6, p.getMark("baoNu"));
        assertFalse(p.isFaceDown());
        assertEquals(0, e.getState().getGlobalMark("as:1:315"));
        assertEquals(1, e.getState().getGlobalMark("tm:ws:1"));
    }

    @Test
    void activeSkillPurposeIsolatesJiLueAndJieZhiHeng() {
        GameEngine e = ShenTestSupport.scene(150302L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 318, 319), true);
        Player p = e.getState().getCurrentPlayer();
        awakenSima(e);
        p.setMark("ren", 3);
        p.getHand().addAll(List.of(
                ShenTestSupport.card(18001, 0, "A", Suit.SPADE),
                ShenTestSupport.card(18002, 0, "B", Suit.HEART)));
        e.setController(1, (st, req) -> {
            if ("sn_jlzhiheng_cards".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCard(18001);
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(1, "sn_jlzhiheng", List.of(), List.of()));
        assertEquals(2, p.getMark("ren"));
        assertEquals(0, e.getState().getGlobalMark("as:1:321"));
        assertEquals(1, e.getState().getGlobalMark("as:1:689"));
    }

    @Test
    void jiLueWanshaBlocksOtherFeedingPeachAndExpiresAtTurnEnd() {
        GameEngine e = ShenTestSupport.scene(150303L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 318, 319), true);
        Player p = e.getState().getCurrentPlayer();
        awakenSima(e);
        Player victim = e.getState().getSeatById(3);
        Player other = e.getState().getSeatById(4);
        victim.setHp(0);
        e.setController(1, (st, req) -> "sn_opt:jilue".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(), "wansha") : RequestDecision.pass());
        assertTrue(e.triggerActiveSkill(1, "sn_jilue", List.of(), List.of()));
        assertEquals(1, e.getState().getGlobalMark("tm:jlWansha:1"));
        assertTrue(e.getSkillEngine().canUsePeachInDying(p, victim));
        assertTrue(e.getSkillEngine().canUsePeachInDying(victim, victim));
        assertFalse(e.getSkillEngine().canUsePeachInDying(other, victim));
        assertFalse(e.triggerActiveSkill(1, "sn_jilue", List.of(), List.of()));
        e.getSkillEngine().onTurnEnded(p);
        assertEquals(0, e.getState().getGlobalMark("tm:jlWansha:1"));
        assertTrue(e.getSkillEngine().canUsePeachInDying(other, victim));
    }

    @Test
    void jiLueFangZhuFlipsTargetAndDrawsLostHpAndRemovesCleanly() {
        GameEngine e = ShenTestSupport.scene(150304L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 318, 319), true);
        Player p = e.getState().getCurrentPlayer();
        awakenSima(e);
        Player target = e.getState().getSeatById(2);
        p.setHp(Math.max(1, p.getMaxHp() - 2));
        int drawExpect = p.getMaxHp() - p.getHp();
        int renBefore = p.getMark("ren");
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_opt:jilue")) {
                return new RequestDecision(List.of(), List.of(), "fangzhu");
            }
            if (purpose.equals("sn_seat:fangzhu")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(1, "sn_jilue", List.of(), List.of()));
        assertTrue(target.isFaceDown());
        assertEquals(drawExpect, target.getHand().size());
        assertEquals(renBefore - 1, p.getMark("ren"));
        e.getSkillEngine().removeGeneralSkill(1, 321);
        for (int id : List.of(321, 719, 687, 689)) {
            assertFalse(p.getActiveGeneralSkillIds().contains(id), "移除极略后残留 " + id);
        }
        assertFalse(e.triggerActiveSkill(1, "sn_jilue", List.of(), List.of()));
    }

    @Test
    void jieGuiCaiReplacesJudgeWithCardWithoutReflip() {
        GameEngine e = ShenTestSupport.scene(150305L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 318, 319), true);
        Player p = e.getState().getCurrentPlayer();
        awakenSima(e);
        p.setMark("ren", 3);
        Card redCard = ShenTestSupport.card(18101, Card.SPELL_TAO, "桃", Suit.HEART);
        p.getHand().add(redCard);
        e.setController(1, (st, req) -> "sn_jilue_guicai".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(redCard.getUid()) : RequestDecision.pass());
        e.getState().getDrawPile().addTop(ShenTestSupport.card(18102, Card.SPELL_SHA, "杀", Suit.SPADE));
        long flipsBefore = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count();
        var result = e.runSkillJudge(p, null, "b13a_jilue_guicai", (flip, o) -> flip.getEffectiveSuit() == Suit.HEART);
        long flipsAfter = e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count();
        assertNotNull(result);
        assertTrue(result.success());
        assertEquals(1, flipsAfter - flipsBefore);
        assertEquals(2, p.getMark("ren"));
    }

    @Test
    void jieJiZhiDrawsOnTrickAndBasicDiscardHandLimitExpiresNextTurn() {
        GameEngine e = ShenTestSupport.scene(150306L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 318, 319), true);
        Player p = e.getState().getCurrentPlayer();
        awakenSima(e);
        p.setMark("ren", 3);
        Card basicTop = ShenTestSupport.card(18201, Card.SPELL_SHA, "杀", Suit.DIAMOND);
        e.getState().getDrawPile().addTop(basicTop);
        int baseLimit = 4;
        int handBefore = p.getHand().size();
        e.setController(1, (st, req) -> "sn_jilue_jizhi".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass());
        Card trick = Card.of(18202, "无中生有", Suit.HEART, 8);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED, new SkillContext(e, TriggerTiming.CARD_USE_DECLARED)
                .setActor(p).setTarget(p).setCard(trick));
        assertEquals(2, p.getMark("ren"));
        assertEquals(handBefore, p.getHand().size());
        assertEquals(1, e.getState().getGlobalMark("tm:jlJzHl:1"));
        assertEquals(baseLimit + 1, e.getSkillEngine().queryHandLimit(p, baseLimit));
        e.getSkillEngine().onTurnEnded(p);
        assertEquals(baseLimit, e.getSkillEngine().queryHandLimit(p, baseLimit));
    }

    @Test
    void awakenedSkillDifferenceAndLimitedSecondUseRejectedTogether() {
        GameEngine e = ShenTestSupport.scene(150307L,
                ShenTestSupport.hero(203, "神周瑜", 4, 0, 306), true);
        Player p = e.getState().getCurrentPlayer();
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.startsWith("sn_multiSeat:")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if (purpose.startsWith("sn_opt:")) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "safe");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(1, "sn_yeyan", List.of(), List.of()));
        assertFalse(e.triggerActiveSkill(1, "sn_yeyan", List.of(), List.of()));
        // 觉醒前后差异已由 BaiYin 测试覆盖：未觉醒（ren<4）时无 321，触发后极略每回合限 1
        GameEngine e2 = ShenTestSupport.scene(150308L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 318, 319), true);
        assertFalse(e2.triggerActiveSkill(1, "sn_jilue", List.of(), List.of()));
        awakenSima(e2);
        e2.getState().getSeatById(1).setMark("ren", 2);
        assertTrue(e2.triggerActiveSkill(1, "sn_jilue", List.of(), List.of()));
        assertFalse(e2.triggerActiveSkill(1, "sn_jilue", List.of(), List.of()));
    }

    @Test
    void matchSetupResolvesPickedShenCidsAndMixedPool86HasNoDuplicateIds() {
        List<Integer> ids = new ArrayList<>();
        for (int cid = 201; cid <= 212; cid++) {
            ids.add(cid);
        }
        List<Hero> resolved5 = MatchSetup.resolveHeroes(ids.subList(0, 5), 5, 20261229L);
        for (int i = 0; i < 5; i++) {
            assertEquals(201 + i, resolved5.get(i).getGeneralId());
        }
        List<Hero> pool = ShenHeroes.mixedPool86();
        Set<Integer> unique = new HashSet<>();
        for (Hero h : pool) {
            assertTrue(unique.add(h.getGeneralId()), "86 池重复 cid=" + h.getGeneralId());
        }
    }

    @Test
    void putShenActiveAttrsHasZeroSideEffectForNonShenGeneral() {
        GameEngine e = ShenTestSupport.scene(150309L,
                ShenTestSupport.hero(888, "旧将探针", 4, 0, 53), true);
        Player p = e.getState().getCurrentPlayer();
        p.getHand().add(ShenTestSupport.card(18301, 0, "牌", Suit.HEART));
        Map<String, String> attrs = new LinkedHashMap<>();
        attrs.put("existing", "1");
        Set<String> attempted = new HashSet<>();
        String stateBefore = e.getState().toTraceString();
        int traceBefore = e.getEventBus().getTraceLines().size();
        MatchPlaySupport.putShenActiveAttrs(e, p, attrs, attempted);
        assertEquals(Map.of("existing", "1"), attrs);
        assertTrue(attempted.isEmpty());
        assertEquals(stateBefore, e.getState().toTraceString());
        assertEquals(traceBefore, e.getEventBus().getTraceLines().size());
    }

    @Test
    void crossTurnShenStatusesCleanAndBatchStateTraceReproducible() {
        GameEngine e = ShenTestSupport.scene(150310L,
                ShenTestSupport.hero(209, "神刘备", 6, 0, 3647), true);
        Player p = e.getState().getCurrentPlayer();
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.PLAY));
        assertEquals(1, ShenSkillSupport.getLongNuMode(e.getState(), 1));
        e.getSkillEngine().onTurnEnded(p);
        assertEquals(0, e.getState().getGlobalMark("tm:lnMode:1"));

        var a = SelfPlayRunner.runJunZhengBatch(30, 20261228L, ShenHeroes.mixedPool86());
        var b = SelfPlayRunner.runJunZhengBatch(30, 20261228L, ShenHeroes.mixedPool86());
        assertEquals(a.traceHashes, b.traceHashes);
        assertEquals(a.stateTraces, b.stateTraces);
        assertEquals(30, a.finishedNormallyCount);
        assertEquals(0, a.exceptionCount);
        assertEquals(0, a.illegalAiAttemptsTotal);
    }

    @Test
    void oldFengHuoPoolSingleHashBaselineStillHeldAfterB13a() {
        var old = SelfPlayRunner.runGame(com.sgsreplica.core.sgs.flow.GameConfig.standard5(20261228L),
                AiPlayerController.SHARED,
                com.sgsreplica.core.sgs.ai.StandardDeck.buildWithJunZheng(),
                com.sgsreplica.core.sgs.ai.FengHuoHeroes.mixedPool());
        assertEquals("7acc7464a97fea5cf8be6af6742d2e5a4b823579e8aed7db47a2865c58b7fbce", old.traceHash());
    }
}
