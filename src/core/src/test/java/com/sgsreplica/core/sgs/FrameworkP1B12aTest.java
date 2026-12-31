package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.PeachGuardSkill;
import com.sgsreplica.core.sgs.skill.Skill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillEngine;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-2a P1 框架能力单测：时效授予/失去清理、体力上限、外挂牌分组、性别势力覆盖、死亡/跳过/结算完钩子、桃限制、额外回合。 */
class FrameworkP1B12aTest {

    private static GameEngine clean(long seed) {
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            heroes.add(new Hero(500 + i, "将" + i, 4, List.of(), 1, 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, TestSupport.mixedDeck(160));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.getJudgeArea().clear();
            p.setHp(4);
            p.setMaxHp(4);
            p.setFaceDown(false);
            p.getOutsideCards().clear();
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setPhase(Phase.PREPARE);
        return e;
    }

    private static Card card(int uid, int spell, String name, Suit suit) {
        return new Card(uid, uid, spell, name, suit, 5);
    }

    private static Skill callbackSkill(String id, int sid, TriggerTiming timing,
                                       java.util.function.Consumer<SkillContext> fn) {
        return new AbstractSkill(id, id, sid, Set.of(SkillTag.TRIGGERED), 20, timing) {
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

    @Test
    void timedSkillTurnEndExpiresAndTraceRecordsGrantAndExpiry() {
        GameEngine e = clean(120101L);
        Player p = e.getState().getSeats().get(0);
        String baseTrace = p.toTraceString();
        SkillEngine se = e.getSkillEngine();
        se.grantGeneralSkillTimed(p.getSeatId(), 35, SkillEngine.EXPIRY_TURN_END, p.getSeatId());
        assertTrue(p.getActiveGeneralSkillIds().contains(35));
        assertFalse(p.getTimedSkillExpiries().isEmpty());
        assertTrue(p.toTraceString().contains(":texp="));
        assertNotEquals(baseTrace, p.toTraceString());
        se.onTurnEnded(p);
        assertFalse(p.getActiveGeneralSkillIds().contains(35));
        assertTrue(p.getTimedSkillExpiries().isEmpty());
        assertEquals(baseTrace, p.toTraceString());
    }

    @Test
    void timedSkillNextTurnStartExpiresOnlyAtAnchorNextTurn() {
        GameEngine e = clean(120102L);
        Player p1 = e.getState().getSeats().get(0);
        Player p2 = e.getState().getSeats().get(1);
        SkillEngine se = e.getSkillEngine();
        se.grantGeneralSkillTimed(p1.getSeatId(), 55, SkillEngine.EXPIRY_NEXT_TURN_START, p2.getSeatId());
        for (int i = 0; i < 6; i++) {
            e.step();
        }
        assertEquals(p2.getSeatId(), e.getState().getCurrentPlayer().getSeatId());
        assertFalse(p1.getActiveGeneralSkillIds().contains(55));
        assertTrue(p1.getTimedSkillExpiries().isEmpty());
    }

    @Test
    void timedSkillSurvivesUnrelatedPlayerTurnStartAndExpiresAtOwnNextTurn() {
        GameEngine e = clean(120103L);
        Player p1 = e.getState().getSeats().get(1);
        e.getState().setCurrentPlayerIndex(0);
        SkillEngine se = e.getSkillEngine();
        se.grantGeneralSkillTimed(p1.getSeatId(), 55, SkillEngine.EXPIRY_NEXT_TURN_START, p1.getSeatId());
        for (int i = 0; i < 6; i++) {
            e.step();
        }
        assertEquals(p1.getSeatId(), e.getState().getCurrentPlayer().getSeatId());
        assertFalse(p1.getActiveGeneralSkillIds().contains(55));
    }

    @Test
    void removeGeneralSkillDetachesSuitAndVetoRulesAndSupportsRegrant() {
        GameEngine e = clean(120104L);
        Player p = e.getState().getSeats().get(2);
        SkillEngine se = e.getSkillEngine();
        Card spade = card(77001, 1, "杀", Suit.SPADE);
        se.grantGeneralSkill(p.getSeatId(), 76);
        assertEquals(Suit.HEART, se.effectiveSuitOf(p, spade));
        se.removeGeneralSkill(p.getSeatId(), 76);
        assertEquals(Suit.SPADE, se.effectiveSuitOf(p, spade));
        se.grantGeneralSkill(p.getSeatId(), 76);
        assertEquals(Suit.HEART, se.effectiveSuitOf(p, spade));

        se.grantGeneralSkill(p.getSeatId(), 470);
        se.grantGeneralSkill(p.getSeatId(), 35);
        p.setHp(1);
        se.syncEquipmentSkills();
        var otherBinding = se.getRegistry().getBindingsSnapshot().stream()
                .filter(b -> b.getOwnerSeatId() == p.getSeatId() && b.getSkill().skillId() == 35)
                .findFirst().orElseThrow();
        assertTrue(se.isSkillVetoed(otherBinding));
        se.removeGeneralSkill(p.getSeatId(), 470);
        assertFalse(se.isSkillVetoed(otherBinding));
        se.removeGeneralSkill(p.getSeatId(), 76);
        assertEquals(Suit.SPADE, se.effectiveSuitOf(p, spade));
    }

    @Test
    void modifyMaxHpClampsHpAndKeepsLostHpInSync() {
        GameEngine e = clean(120105L);
        Player p = e.getState().getSeats().get(0);
        p.setHp(3);
        e.modifyMaxHp(p, -1, "test_down");
        assertEquals(3, p.getMaxHp());
        assertEquals(3, p.getHp());
        e.modifyMaxHp(p, 1, "test_up");
        assertEquals(4, p.getMaxHp());
        assertEquals(3, p.getHp());
        assertEquals(1, p.getMaxHp() - p.getHp());
        p.setHp(4);
        e.modifyMaxHp(p, -5, "test_floor");
        assertEquals(1, p.getMaxHp());
        assertEquals(1, p.getHp());
        assertTrue(p.toTraceString().contains("1/1"));
    }

    @Test
    void outsideCardsBySkillGroupsAreIsolatedAndDeterministicInTrace() {
        GameEngine e = clean(120106L);
        Player p = e.getState().getSeats().get(1);
        Card tian1 = card(88001, 1, "杀", Suit.CLUB);
        Card tian2 = card(88002, 9, "南蛮入侵", Suit.SPADE);
        Card chuang = card(88003, 3, "桃", Suit.HEART);
        p.addOutsideCard(123, tian1);
        p.addOutsideCard(123, tian2);
        p.addOutsideCard(466, chuang);
        assertEquals(3, p.getOutsideCards().size());
        assertEquals(2, p.getOutsideCardsForSkill(123).size());
        assertEquals(1, p.getOutsideCardsForSkill(466).size());
        assertTrue(p.removeOutsideCard(123, tian1));
        assertEquals(2, p.getOutsideCards().size());
        assertTrue(p.toTraceString().contains(":og="));

        GameEngine e2 = clean(120106L);
        Player q = e2.getState().getSeats().get(1);
        q.addOutsideCard(123, card(88002, 9, "南蛮入侵", Suit.SPADE));
        q.addOutsideCard(123, tian2);
        assertEquals(q.getOutsideCardsForSkill(123).size(), 1);
        assertEquals(1, p.removeOutsideGroup(123).size());
        assertEquals(1, p.getOutsideCards().size());
    }

    @Test
    void genderAndCountryOverrideAffectGettersAndTraceAndClearCleanly() {
        GameEngine e = clean(120107L);
        Player p = e.getState().getSeats().get(0);
        String before = p.toTraceString();
        p.setGenderCountryOverride(2, 4);
        assertEquals(2, p.getGender());
        assertEquals(4, p.getCountry());
        assertTrue(p.toTraceString().contains(":gc=2,4"));
        p.clearGenderCountryOverride();
        assertEquals(1, p.getGender());
        assertEquals(1, p.getCountry());
        assertEquals(before, p.toTraceString());
    }

    @Test
    void phaseSkippedBroadcastsCauseForSkillAndDefaultSkips() {
        GameEngine e = clean(120108L);
        Player p = e.getState().getSeats().get(0);
        List<String> causes = new ArrayList<>();
        e.getSkillEngine().registerSkill(p.getSeatId(),
                callbackSkill("skip_probe", 9901, TriggerTiming.PHASE_SKIPPED, ctx -> {
                    causes.add(ctx.getPhase() + ":" + ctx.getPurpose());
                }));
        p.getTurnFlags().skipPhase(Phase.DRAW, "QIAO_BIAN");
        p.getTurnFlags().skipPhase(Phase.DISCARD);
        for (int i = 0; i < 6; i++) {
            e.step();
        }
        assertTrue(causes.contains("DRAW:QIAO_BIAN"), causes.toString());
        assertTrue(causes.contains("DISCARD:DEFAULT"), causes.toString());
        assertFalse(causes.stream().anyMatch(s -> s.startsWith("PLAY:")));
    }

    @Test
    void playerDeathHookSeesCardsBeforeCleanupAndRunsBeforeReward() {
        GameEngine e = clean(120109L);
        List<Player> s = e.getState().getSeats();
        s.get(0).setIdentity(Identity.LORD);
        s.get(1).setIdentity(Identity.REBEL);
        s.get(2).setIdentity(Identity.TRAITOR);
        s.get(3).setIdentity(Identity.REBEL);
        s.get(4).setIdentity(Identity.LOYALIST);
        Player killer = s.get(0);
        Player victim = s.get(1);
        victim.getHand().add(card(77101, 3, "桃", Suit.HEART));
        victim.getHand().add(card(77102, 1, "杀", Suit.CLUB));
        int killerHandBefore = killer.getHand().size();
        List<Integer> observedVictimHand = new ArrayList<>();
        List<Integer> observedKillerHand = new ArrayList<>();
        e.getSkillEngine().registerSkill(victim.getSeatId(),
                callbackSkill("death_probe", 9902, TriggerTiming.PLAYER_DEATH, ctx -> {
                    assertFalse(ctx.getBoolean("gameWouldEnd"));
                    assertEquals(killer.getSeatId(), ctx.getNumeric("killerSeatId", -1));
                    observedVictimHand.add(ctx.getTarget().getHand().size());
                    observedKillerHand.add(killer.getHand().size());
                }));
        e.killPlayer(victim, killer.getSeatId());
        assertEquals(List.of(2), observedVictimHand);
        assertEquals(List.of(killerHandBefore), observedKillerHand);
        assertEquals(killerHandBefore + 3, killer.getHand().size());
        assertEquals(0, victim.getHand().size());
    }

    @Test
    void cardSettledFiresAfterCardLandsInDiscardPile() {
        GameEngine e = clean(120110L);
        Player p = e.getState().getSeats().get(0);
        Card wz = card(77201, Card.SPELL_WUZHONG, "无中生有", Suit.HEART);
        p.getHand().add(wz);
        AtomicBoolean sawInDiscard = new AtomicBoolean(false);
        e.getSkillEngine().registerSkill(p.getSeatId(),
                callbackSkill("settle_probe", 9903, TriggerTiming.CARD_SETTLED, ctx -> {
                    sawInDiscard.set(ctx.getCard().getUid() == wz.getUid()
                            && ctx.getState().getDiscardPile().contains(wz));
                }));
        e.getState().setPhase(Phase.PLAY);
        e.playCard(wz.getUid(), List.of());
        assertTrue(sawInDiscard.get());
        assertEquals(2, p.getHand().size());
    }

    @Test
    void wuxieScopeProhibitAndDelayedPlacementRespectTargetHooks() {
        GameEngine e = clean(120111L);
        Player jiaxuLike = e.getState().getSeats().get(2);
        Player holder = e.getState().getSeats().get(0);
        Skill wumu = callbackSkill("black_guard", 9904, TriggerTiming.TARGET_PROHIBIT, ctx -> {
            if (ctx.getTarget() != null && ctx.getTarget().getSeatId() == jiaxuLike.getSeatId()
                    && ctx.getCard() != null && ctx.getCard().isTrick() && ctx.getCard().isBlack()) {
                ctx.setFlag("prohibited", true);
            }
        });
        e.getSkillEngine().registerSkill(jiaxuLike.getSeatId(), wumu);
        e.getSkillEngine().registerSkill(jiaxuLike.getSeatId(),
                callbackSkill("wuxie_guard", 9905, TriggerTiming.WUXIE_SCOPE_PROHIBIT, ctx -> {
                    if ("wuxie_scope".equals(ctx.getPurpose()) && ctx.getCard() != null
                            && ctx.getCard().getSpellId() == Card.SPELL_NANMAN) {
                        ctx.setFlag("prohibited", true);
                    }
                }));
        Card blackLebu = card(77301, Card.SPELL_LEBU, "乐不思蜀", Suit.SPADE);
        holder.getJudgeArea().add(blackLebu);
        assertTrue(e.isTargetProhibited(holder, jiaxuLike, blackLebu, true));
        assertTrue(e.moveJudgeCard(holder, jiaxuLike, blackLebu, "test_move"));
        assertTrue(e.isWuxieProhibitedOnScope(jiaxuLike, card(77302, Card.SPELL_NANMAN, "南蛮入侵", Suit.SPADE)));

        Card lightning = new Card(77303, 95, 11, "闪电", Suit.SPADE, 1);
        holder.getJudgeArea().add(lightning);
        e.passLightningToNext(holder, lightning);
        assertFalse(jiaxuLike.getJudgeArea().contains(lightning));
    }

    @Test
    void peachGuardBlocksRescuersInBothDyingFrameAndManualPath() {
        GameEngine e = clean(120112L);
        Player victim = e.getState().getSeats().get(1);
        Player rescuer = e.getState().getSeats().get(0);
        victim.setHp(1);
        Card tao = card(77401, 3, "桃", Suit.HEART);
        rescuer.getHand().add(tao);
        PeachGuardSkill peachRule = ctx -> ctx.getActor() != null && ctx.getTarget() != null
                && ctx.getActor().getSeatId() == ctx.getTarget().getSeatId();
        class GuardSkill extends AbstractSkill implements PeachGuardSkill {
            GuardSkill() {
                super("peach_guard_impl", "完杀实现", 9907, Set.of(SkillTag.LOCKED), 20, TriggerTiming.DYING);
            }

            @Override
            public boolean canTrigger(SkillContext ctx) {
                return false;
            }

            @Override
            public void onTrigger(SkillContext ctx) { }

            @Override
            public boolean allowPeach(SkillContext ctx) {
                return peachRule.allowPeach(ctx);
            }
        }
        e.getSkillEngine().registerSkill(guardOwnerSeat(e), new GuardSkill());
        for (Player p : e.getState().getSeats()) {
            e.setController(p.getSeatId(), (st, req) -> {
                if (req.getType() == com.sgsreplica.core.sgs.resolution.RequestType.PEACH
                        && !req.getCandidates().isEmpty()) {
                    return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
                }
                return RequestDecision.pass();
            });
        }
        e.dealDamage(victim, null, 1, "normal", null);
        e.drainResolutionStack();
        assertTrue(victim.isDead());
        assertTrue(rescuer.getHand().contains(tao));

        GameEngine manual = clean(120113L);
        manual.clearControllers();
        Player mv = manual.getState().getSeats().get(1);
        Player mr = manual.getState().getSeats().get(0);
        mv.setHp(1);
        Card mt = card(77402, 3, "桃", Suit.HEART);
        mr.getHand().add(mt);
        manual.getSkillEngine().registerSkill(mr.getSeatId(), new GuardSkill());
        manual.dealDamage(mv, null, 1, "normal", null);
        assertTrue(manual.isDying());
        assertThrows(IllegalStateException.class, manual::respondTaoInDying);
        assertTrue(mr.getHand().contains(mt));
    }

    private static int guardOwnerSeat(GameEngine e) {
        return e.getState().getSeats().get(4).getSeatId();
    }

    @Test
    void extraTurnReturnsToAnchorNextPlayerAndMirrorsTraceMarks() {
        GameEngine e = clean(120114L);
        Player p4 = e.getState().getSeats().get(3);
        Player p2 = e.getState().getSeats().get(1);
        for (int i = 0; i < 5; i++) {
            e.step();
        }
        assertEquals(Phase.END, e.getState().getPhase());
        e.scheduleExtraTurn(p4.getSeatId(), 0);
        e.step();
        assertEquals(p4.getSeatId(), e.getState().getCurrentPlayer().getSeatId());
        assertEquals(p4.getSeatId(), e.getState().getGlobalMark("etAct"));
        for (int i = 0; i < 6; i++) {
            e.step();
        }
        assertEquals(p2.getSeatId(), e.getState().getCurrentPlayer().getSeatId());
        assertEquals(0, e.getState().getGlobalMark("etAct"));
    }

    @Test
    void aoeSourceResolverAndUseShaInSkillWorkSynchronously() {
        GameEngine e = clean(120115L);
        Player attacker = e.getState().getSeats().get(0);
        Player aoeVictim = e.getState().getSeats().get(1);
        Player overrideSource = e.getState().getSeats().get(3);
        e.getSkillEngine().registerSkill(overrideSource.getSeatId(),
                callbackSkill("aoe_src", 9908, TriggerTiming.AOE_SOURCE_ADJUST,
                        ctx -> ctx.setNumeric("damageSourceSeatId", overrideSource.getSeatId())));
        Card nm = card(77501, Card.SPELL_NANMAN, "南蛮入侵", Suit.SPADE);
        assertEquals(overrideSource,
                e.getSkillEngine().resolveAoeDamageSource(attacker, aoeVictim, nm, "nanman"));

        Player target = e.getState().getSeats().get(1);
        int hpBefore = target.getHp();
        Card sha = card(77502, 1, "杀", Suit.CLUB);
        attacker.getHand().add(sha);
        e.setController(attacker.getSeatId(), (st, req) ->
                req.getType() == com.sgsreplica.core.sgs.resolution.RequestType.SHA
                        ? RequestDecision.ofCard(sha.getUid()) : RequestDecision.pass());
        assertTrue(e.useShaInSkill(attacker, target, "test_sha", true));
        assertEquals(hpBefore - 1, target.getHp());
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(c -> c.getUid() == sha.getUid()));
        Card sha2 = card(77503, 1, "杀", Suit.CLUB);
        attacker.getHand().add(sha2);
        e.setController(attacker.getSeatId(), (st, req) -> RequestDecision.pass());
        assertFalse(e.useShaInSkill(attacker, target, "test_sha", true));
    }
}
