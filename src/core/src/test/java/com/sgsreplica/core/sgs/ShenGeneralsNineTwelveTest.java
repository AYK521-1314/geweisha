package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.rule.TrickRules;
import com.sgsreplica.core.sgs.skill.ConversionStateMachine;
import com.sgsreplica.core.sgs.skill.ShenSkillSupport;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3a P3：cid 209-212（神刘备/神陆逊/神张辽/神甘宁）7/2 与 9/10 口径正向/边界测试。 */
class ShenGeneralsNineTwelveTest {
    private static SkillContext playPhase(GameEngine e, Player p) {
        return new SkillContext(e, TriggerTiming.PHASE_START).setActor(p).setTarget(p).setPhase(Phase.PLAY);
    }

    @Test
    void shenGanNingInitHpIsThreeWithLordBonusOnlyOnMaxHp() {
        GameEngine e = ShenTestSupport.scene(150201L,
                ShenTestSupport.hero(212, "神甘宁", 6, 3, 179, 180), false);
        Player p = e.getState().getCurrentPlayer();
        boolean lord = p.getIdentity() == com.sgsreplica.core.sgs.model.Identity.LORD;
        assertEquals(lord ? 7 : 6, p.getMaxHp());
        assertEquals(lord ? 4 : 3, p.getHp());
    }

    @Test
    void longNuYangLosesHpDrawsLostHpAndRedCardsAreFireShaWithoutDistance() {
        GameEngine e = ShenTestSupport.scene(150202L,
                ShenTestSupport.hero(209, "神刘备", 6, 0, 3647, 3648), true);
        Player p = e.getState().getCurrentPlayer();
        p.setHp(4);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, playPhase(e, p));
        assertEquals(1, ShenSkillSupport.getLongNuMode(e.getState(), 1));
        assertEquals(3, p.getHp());
        assertEquals(p.getMaxHp() - 3, p.getHand().size());
        Card heart = ShenTestSupport.card(17101, 0, "红桃牌", Suit.HEART);
        p.getHand().add(heart);
        Player far = e.getState().getSeatById(5);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(heart.getUid()),
                List.of(far.getSeatId())));
        int before = far.getHp();
        e.playConvertedCard(Card.SPELL_SHA, List.of(heart.getUid()), List.of(far.getSeatId()));
        assertEquals(before - 1, far.getHp());
    }

    @Test
    void longNuYinReducesMaxHpDrawsHpAndTricksBecomeUnlimitedThunderSha() {
        GameEngine e = ShenTestSupport.scene(150203L,
                ShenTestSupport.hero(209, "神刘备", 6, 0, 3647), true);
        Player p = e.getState().getCurrentPlayer();
        e.getState().setGlobalMark(ConversionStateMachine.key(1, 3647), ConversionStateMachine.YIN);
        p.setHp(3);
        int maxBefore = p.getMaxHp();
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, playPhase(e, p));
        assertEquals(ConversionStateMachine.YANG, ConversionStateMachine.getMode(e.getState(), 1, 3647));
        assertEquals(ConversionStateMachine.YIN, ShenSkillSupport.getLongNuMode(e.getState(), 1));
        assertEquals(maxBefore - 1, p.getMaxHp());
        assertEquals(3, p.getHand().size());
        Card t1 = Card.of(17201, "无中生有", Suit.HEART, 7);
        Card t2 = Card.of(17202, "过河拆桥", Suit.SPADE, 3);
        p.getHand().addAll(List.of(t1, t2));
        Player far = e.getState().getSeatById(5);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(t1.getUid()), List.of(far.getSeatId())));
        e.playConvertedCard(Card.SPELL_SHA, List.of(t1.getUid()), List.of(far.getSeatId()));
        assertEquals(1, p.getTurnFlags().getShaUsed());
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(t2.getUid()), List.of(far.getSeatId())));
    }

    @Test
    void jieYingAlwaysChainedAndEndPhaseChainsOtherAndDrawsAllChained() {
        GameEngine e = ShenTestSupport.scene(150204L,
                ShenTestSupport.hero(209, "神刘备", 6, 0, 3648), true);
        Player p = e.getState().getCurrentPlayer();
        Player t = e.getState().getSeatById(3);
        assertTrue(p.isChained());
        assertFalse(e.trySetChained(p, false, "probe"));
        assertTrue(p.isChained());
        e.setController(1, (st, req) -> "sn_seat:jieying".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(3), "3") : RequestDecision.pass());
        int pHand = p.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.END));
        assertTrue(t.isChained());
        assertEquals(pHand + 1, p.getHand().size());
    }

    @Test
    void junLveCountsDealtAndReceivedDamageButNotThirdParty() {
        GameEngine e = ShenTestSupport.scene(150205L,
                ShenTestSupport.hero(210, "神陆逊", 4, 0, 174), true);
        Player p = e.getState().getCurrentPlayer();
        e.dealDamage(e.getState().getSeatById(2), p, 2);
        e.dealDamage(p, e.getState().getSeatById(4), 1);
        e.dealDamage(e.getState().getSeatById(2), e.getState().getSeatById(3), 1);
        assertEquals(3, p.getMark("junLve"));
        assertTrue(e.getState().toTraceString().contains("junLve=3"));
    }

    @Test
    void cuiKeOddDamagesEvenChainsAndDiscardsAndOverSevenHitsAll() {
        GameEngine e = ShenTestSupport.scene(150206L,
                ShenTestSupport.hero(210, "神陆逊", 4, 0, 174, 175), true);
        Player p = e.getState().getCurrentPlayer();
        Player t = e.getState().getSeatById(2);
        t.getHand().add(ShenTestSupport.card(17301, 0, "牌", Suit.CLUB));
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.startsWith("sn_cuike")) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (purpose.equals("sn_seat:cuike")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if (purpose.equals("sn_cuike_card")) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        p.setMark("junLve", 1);
        int hpB = t.getHp();
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, playPhase(e, p));
        assertEquals(hpB - 1, t.getHp());
        p.setMark("junLve", 2);
        int cardsB = e.cardsInAreas(t).size();
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, playPhase(e, p));
        assertTrue(t.isChained());
        assertEquals(cardsB - 1, e.cardsInAreas(t).size());
        p.setMark("junLve", 8);
        int[] hpAll = {0, 0, e.getState().getSeatById(2).getHp(), e.getState().getSeatById(3).getHp(),
                e.getState().getSeatById(4).getHp(), e.getState().getSeatById(5).getHp()};
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, playPhase(e, p));
        assertEquals(4, p.getMark("junLve"));
        for (int s = 2; s <= 5; s++) {
            assertEquals(hpAll[s] - 1, e.getState().getSeatById(s).getHp());
        }
    }

    @Test
    void zhanHuoLimitedRequiresChainedOtherAndFiresOnce() {
        GameEngine e = ShenTestSupport.scene(150207L,
                ShenTestSupport.hero(210, "神陆逊", 4, 0, 176), true);
        Player p = e.getState().getCurrentPlayer();
        Player t1 = e.getState().getSeatById(2);
        Player t2 = e.getState().getSeatById(3);
        p.setMark("junLve", 2);
        assertFalse(e.triggerActiveSkill(1, "sn_zhanhuo", List.of(), List.of()));
        assertEquals(2, p.getMark("junLve"));
        e.trySetChained(t1, true, "probe");
        Card armor = ShenTestSupport.equip(17401, 4, "八卦阵", Suit.SPADE);
        t1.equip(TrickRules.toEquipment(armor));
        e.setController(1, (st, req) -> new RequestDecision(List.of(), List.of(2), "2"));
        int hp1 = t1.getHp();
        int hp2 = t2.getHp();
        assertTrue(e.triggerActiveSkill(1, "sn_zhanhuo", List.of(), List.of()));
        assertEquals(0, p.getMark("junLve"));
        assertTrue(t1.getEquipment(EquipSlot.ARMOR).isEmpty());
        assertEquals(hp1 - 1, t1.getHp());
        assertEquals(hp2, t2.getHp());
        p.setMark("junLve", 2);
        assertFalse(e.triggerActiveSkill(1, "sn_zhanhuo", List.of(), List.of()));
    }

    @Test
    void duoRuiAbolishesSlotUntilNextOwnPlayPhaseAndZhiTiCountsIt() {
        GameEngine e = ShenTestSupport.scene(150208L,
                ShenTestSupport.hero(211, "神张辽", 5, 0, 177, 178), true);
        Player p = e.getState().getCurrentPlayer();
        Player victim = e.getState().getSeatById(2);
        e.setController(1, (st, req) -> "sn_opt:duorui".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "ARMOR")
                : RequestDecision.pass());
        e.dealDamage(victim, p, 1);
        assertTrue(victim.isEquipSlotAbolished(EquipSlot.ARMOR));
        assertEquals(1, e.getState().getGlobalMark("abt:2:ARMOR"));
        SkillContext drawCtx = new SkillContext(e, TriggerTiming.DRAW_BUFFER)
                .setActor(p).setTarget(p).setNumeric("count", 2);
        e.getState().setPhase(Phase.DRAW);
        e.getSkillEngine().emit(TriggerTiming.DRAW_BUFFER, drawCtx);
        assertEquals(3, drawCtx.getNumeric("count", 0));
        e.getSkillEngine().onPhaseStarted(p, Phase.PLAY);
        assertTrue(victim.isEquipSlotAbolished(EquipSlot.ARMOR));
        e.getSkillEngine().onTurnStarted(victim);
        e.getSkillEngine().onPhaseStarted(p, Phase.PLAY);
        assertFalse(victim.isEquipSlotAbolished(EquipSlot.ARMOR));
        assertEquals(0, e.getSkillEngine().getTimedAbolitionCount());
    }

    @Test
    void zhiTiDiscardPhasePenaltyDiscardsPerAbolishedSlot() {
        GameEngine e = ShenTestSupport.scene(150209L,
                ShenTestSupport.hero(211, "神张辽", 5, 0, 178), true);
        Player p = e.getState().getCurrentPlayer();
        Player victim = e.getState().getSeatById(3);
        victim.abolishEquipSlot(EquipSlot.WEAPON);
        victim.abolishEquipSlot(EquipSlot.ARMOR);
        victim.getHand().addAll(List.of(
                ShenTestSupport.card(17501, 0, "A", Suit.SPADE),
                ShenTestSupport.card(17502, 0, "B", Suit.HEART),
                ShenTestSupport.card(17503, 0, "C", Suit.CLUB)));
        e.setController(1, (st, req) -> {
            if ("sn_zhiti_discard".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCards(req.getCandidates().subList(0, req.getMinCount()).stream()
                        .map(Card::getUid).toList(), List.of());
            }
            return RequestDecision.pass();
        });
        e.getState().setPhase(Phase.DISCARD);
        e.getSkillEngine().emit(TriggerTiming.PHASE_END, new SkillContext(e, TriggerTiming.PHASE_END)
                .setActor(victim).setTarget(victim).setPhase(Phase.DISCARD));
        assertEquals(1, victim.getHand().size());
    }

    @Test
    void cuXiOffersSkipDrawForTwoCardsOrOneDamage() {
        GameEngine e = ShenTestSupport.scene(150210L,
                ShenTestSupport.hero(211, "神张辽", 5, 0, 3932), true);
        Player p = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        final String[] choice = {"skip_draw"};
        p.getHand().add(ShenTestSupport.card(17601, 0, "A", Suit.SPADE));
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_cuxi")) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (purpose.equals("sn_cuxi_cost")) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        });
        e.setController(2, (st, req) -> "sn_opt:cuxi".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(), choice[0]) : RequestDecision.pass());
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(target).setTarget(target));
        assertTrue(target.getTurnFlags().isPhaseSkipped(Phase.DRAW));
        assertEquals(2, p.getHand().size());
        choice[0] = "damage";
        p.getHand().add(ShenTestSupport.card(17602, 0, "B", Suit.HEART));
        int hpBefore = target.getHp();
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(target).setTarget(target));
        assertEquals(hpBefore - 1, target.getHp());
    }

    @Test
    void poXiFourSelfDrawsFourAndZeroSelfReducesMaxHp() {
        GameEngine e = ShenTestSupport.scene(150211L,
                ShenTestSupport.hero(212, "神甘宁", 6, 0, 179), true);
        Player p = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        p.getHand().addAll(List.of(
                ShenTestSupport.card(17701, 0, "H", Suit.HEART),
                ShenTestSupport.card(17702, 0, "S", Suit.SPADE),
                ShenTestSupport.card(17703, 0, "C", Suit.CLUB),
                ShenTestSupport.card(17704, 0, "D", Suit.DIAMOND)));
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_seat:poxi")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if (purpose.equals("sn_poxi_discard")) {
                return RequestDecision.ofCards(req.getCandidates().subList(0, 4).stream()
                        .map(Card::getUid).toList(), List.of());
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(1, "sn_poxi", List.of(), List.of()));
        assertEquals(4, p.getHand().size());
        assertFalse(e.triggerActiveSkill(1, "sn_poxi", List.of(), List.of()));

        GameEngine e0 = ShenTestSupport.scene(150212L,
                ShenTestSupport.hero(212, "神甘宁", 6, 0, 179), true);
        Player p0 = e0.getState().getCurrentPlayer();
        Player t0 = e0.getState().getSeatById(2);
        t0.getHand().addAll(List.of(
                ShenTestSupport.card(17711, 0, "H", Suit.HEART),
                ShenTestSupport.card(17712, 0, "S", Suit.SPADE),
                ShenTestSupport.card(17713, 0, "C", Suit.CLUB),
                ShenTestSupport.card(17714, 0, "D", Suit.DIAMOND)));
        e0.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_seat:poxi")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if (purpose.equals("sn_poxi_discard")) {
                return RequestDecision.ofCards(req.getCandidates().subList(0, 4).stream()
                        .map(Card::getUid).toList(), List.of());
            }
            return RequestDecision.pass();
        });
        int maxBefore = p0.getMaxHp();
        assertTrue(e0.triggerActiveSkill(1, "sn_poxi", List.of(), List.of()));
        assertEquals(maxBefore - 1, p0.getMaxHp());
    }

    @Test
    void poXiOneSelfEndsPlayPhaseEarlyAndLowersHandLimit() {
        GameEngine e = ShenTestSupport.scene(150213L,
                ShenTestSupport.hero(212, "神甘宁", 6, 0, 179), true);
        Player p = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        Card mine = ShenTestSupport.card(17721, 0, "H", Suit.HEART);
        p.getHand().add(mine);
        target.getHand().addAll(List.of(
                ShenTestSupport.card(17722, 0, "S", Suit.SPADE),
                ShenTestSupport.card(17723, 0, "C", Suit.CLUB),
                ShenTestSupport.card(17724, 0, "D", Suit.DIAMOND)));
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_seat:poxi")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if (purpose.equals("sn_poxi_discard")) {
                return RequestDecision.ofCards(List.of(mine.getUid(), 17722, 17723, 17724), List.of());
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(1, "sn_poxi", List.of(), List.of()));
        assertTrue(e.consumeEndPlayPhaseEarly());
        assertEquals(3, e.getSkillEngine().queryHandLimit(p, 4));
    }

    @Test
    void jieYingNewYingTransfersBuffsAndHarvestsHandAtTurnEnd() {
        GameEngine e = ShenTestSupport.scene(150214L,
                ShenTestSupport.hero(212, "神甘宁", 6, 0, 180), true);
        Player p = e.getState().getCurrentPlayer();
        Player t = e.getState().getSeatById(3);
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(p).setTarget(p));
        assertEquals(1, p.getMark("ying"));
        assertEquals(1, e.getSkillEngine().queryHandLimit(p, 0));
        e.setController(1, (st, req) -> "sn_seat:jieying_new".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(), List.of(3), "3") : RequestDecision.pass());
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.END));
        assertEquals(0, p.getMark("ying"));
        assertEquals(1, t.getMark("ying"));
        t.getHand().addAll(List.of(
                ShenTestSupport.card(17801, 0, "A", Suit.SPADE),
                ShenTestSupport.card(17802, 0, "B", Suit.HEART)));
        int ownerHand = p.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(t).setTarget(t));
        assertEquals(0, t.getMark("ying"));
        assertEquals(0, t.getHand().size());
        assertEquals(ownerHand + 2, p.getHand().size());
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(p).setTarget(p));
        assertEquals(1, p.getMark("ying"));
    }
}
