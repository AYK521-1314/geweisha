package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.rule.TrickRules;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillEngine;
import com.sgsreplica.core.sgs.skill.ShenSkillSupport;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3a P3：cid 205-208（神曹操/神吕布/神赵云/神司马懿）正向与边界测试。 */
class ShenGeneralsFiveEightTest {
    private static void equipOn(GameEngine e, Player p, Card card) {
        p.getHand().removeIf(c -> c.getUid() == card.getUid());
        p.equip(TrickRules.toEquipment(card));
        e.getSkillEngine().syncEquipmentSkills();
    }

    @Test
    void guiXinTakesOnePerOtherPerPointAndFlipsEachPoint() {
        GameEngine e = ShenTestSupport.scene(150101L,
                ShenTestSupport.hero(205, "神曹操", 4, 0, 310, 311), true);
        Player p = e.getState().getCurrentPlayer();
        for (int seat = 2; seat <= 5; seat++) {
            e.getState().getSeatById(seat).getHand()
                    .add(ShenTestSupport.card(16100 + seat, 0, "牌", Suit.SPADE));
        }
        e.dealDamage(e.getState().getSeatById(3), e.getState().getSeatById(2), 1);
        assertEquals(0, p.getHand().size());
        assertFalse(p.isFaceDown());
        e.dealDamage(p, e.getState().getSeatById(2), 1);
        assertEquals(4, p.getHand().size());
        assertTrue(p.isFaceDown());
        e.dealDamage(p, e.getState().getSeatById(2), 2);
        assertEquals(4, p.getHand().size());
        assertTrue(p.isFaceDown());
        assertEquals(3, p.getFlipCount());
    }

    @Test
    void feiYingIncreasesDistanceOfOthersToOwnerOnly() {
        GameEngine e = ShenTestSupport.scene(150102L,
                ShenTestSupport.hero(205, "神曹操", 4, 0, 310, 311), true);
        Player p = e.getState().getCurrentPlayer();
        Player other = e.getState().getSeatById(2);
        SkillEngine se = e.getSkillEngine();
        assertEquals(2, se.adjustSeatDistance(other, p, 1));
        assertEquals(1, se.adjustSeatDistance(p, other, 1));
        e.killPlayer(p, 2);
        assertEquals(1, se.adjustSeatDistance(other, p, 1));
    }

    @Test
    void kuangBaoGameStartGivesTwoAndOnlyOwnDamageGainsMore() {
        GameEngine e = ShenTestSupport.scene(150103L,
                ShenTestSupport.hero(206, "神吕布", 4, 0, 312, 313, 314, 315), false);
        Player p = e.getState().getCurrentPlayer();
        assertEquals(2, p.getMark("baoNu"));
        e.dealDamage(e.getState().getSeatById(2), e.getState().getSeatById(3), 1);
        assertEquals(2, p.getMark("baoNu"));
        e.dealDamage(e.getState().getSeatById(2), p, 2);
        assertEquals(4, p.getMark("baoNu"));
    }

    @Test
    void wuMouCostsBaoNuOrHpOnNonDelayedTrickOnly() {
        GameEngine e = ShenTestSupport.scene(150104L,
                ShenTestSupport.hero(206, "神吕布", 4, 0, 313), true);
        Player p = e.getState().getCurrentPlayer();
        p.setMark("baoNu", 2);
        final String[] choice = {"discard"};
        e.setController(1, (st, req) -> "sn_opt:wumou".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), choice[0])
                : RequestDecision.pass());
        Card juedou = Card.of(16201, "决斗", Suit.CLUB, 1);
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(p).setTarget(p).setCard(juedou));
        assertEquals(1, p.getMark("baoNu"));
        assertEquals(p.getMaxHp(), p.getHp());
        Card lebu = Card.of(16202, "乐不思蜀", Suit.CLUB, 6);
        choice[0] = "hp";
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(p).setTarget(p).setCard(lebu));
        assertEquals(1, p.getMark("baoNu"));
        assertEquals(p.getMaxHp(), p.getHp());
        e.getSkillEngine().emit(TriggerTiming.CARD_USE_DECLARED,
                new SkillContext(e, TriggerTiming.CARD_USE_DECLARED).setActor(p).setTarget(p).setCard(juedou));
        assertEquals(1, p.getMark("baoNu"));
        assertEquals(p.getMaxHp() - 1, p.getHp());
    }

    @Test
    void wuQianCostsTwoBaoNuSuppressesArmorAndGrantsWushuang() {
        GameEngine e = ShenTestSupport.scene(150105L,
                ShenTestSupport.hero(206, "神吕布", 4, 0, 312, 314), true);
        Player p = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        p.setMark("baoNu", 3);
        equipOn(e, target, ShenTestSupport.equip(16301, 4, "八卦阵", Suit.SPADE));
        assertTrue(e.triggerActiveSkill(1, "sn_wuqian", List.of(), List.of()));
        assertEquals(1, p.getMark("baoNu"));
        assertTrue(ShenSkillSupport.isArmorSuppressed(e.getState(), target));
        SkillContext targetCtx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(p).setTarget(target);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, targetCtx);
        assertTrue(targetCtx.getBoolean("ignoreArmor"));
        SkillContext resCtx = new SkillContext(e, TriggerTiming.RESPONSE_LIMIT)
                .setActor(p).setTarget(target).setPurpose("sha_shan")
                .setCard(Card.of(16302, "杀", Suit.SPADE, 7)).setNumeric("responseCount", 1);
        e.getSkillEngine().emit(TriggerTiming.RESPONSE_LIMIT, resCtx);
        assertEquals(2, resCtx.getNumeric("responseCount", 1));
        assertFalse(e.triggerActiveSkill(1, "sn_wuqian", List.of(), List.of()));
    }

    @Test
    void shenFenCostsSixBaoNuDamagesAllAndDiscardsEquipmentAndHand() {
        GameEngine e = ShenTestSupport.scene(150106L,
                ShenTestSupport.hero(206, "神吕布", 4, 0, 315), true);
        Player p = e.getState().getCurrentPlayer();
        p.setMark("baoNu", 6);
        Player victim = e.getState().getSeatById(2);
        equipOn(e, victim, ShenTestSupport.equip(16401, 3, "青釭剑", Suit.SPADE));
        for (int i = 0; i < 5; i++) {
            victim.getHand().add(ShenTestSupport.card(16410 + i, 0, "牌", Suit.CLUB));
        }
        e.setController(1, (st, req) -> {
            if ("sn_shenfen_discard".equals(req.getContext().get("purpose"))) {
                return RequestDecision.ofCards(req.getCandidates().subList(0, 4).stream()
                        .map(Card::getUid).toList(), List.of());
            }
            return RequestDecision.pass();
        });
        int[] hpBefore = new int[6];
        for (Player q : e.getState().getSeats()) {
            hpBefore[q.getSeatId()] = q.getHp();
        }
        assertTrue(e.triggerActiveSkill(1, "sn_shenfen", List.of(), List.of()));
        assertEquals(0, p.getMark("baoNu"));
        assertTrue(p.isFaceDown());
        assertTrue(victim.getEquipment(EquipSlot.WEAPON).isEmpty());
        assertTrue(victim.getHand().size() <= 4);
        for (int seat = 2; seat <= 5; seat++) {
            assertEquals(hpBefore[seat] - 1, e.getState().getSeatById(seat).getHp());
        }
        assertFalse(e.triggerActiveSkill(1, "sn_shenfen", List.of(), List.of()));
    }

    @Test
    void jueJingHandLimitPlusTwoAndDyingRecoverEachDrawOne() {
        GameEngine e = ShenTestSupport.scene(150107L,
                ShenTestSupport.hero(207, "神赵云", 2, 0, 316, 317), true);
        Player p = e.getState().getCurrentPlayer();
        assertEquals(5, e.getSkillEngine().queryHandLimit(p, 3));
        e.getSkillEngine().emit(TriggerTiming.DYING, new SkillContext(e, TriggerTiming.DYING)
                .setActor(p).setTarget(p));
        assertEquals(1, p.getHand().size());
        assertEquals(1, p.getMark("jjDying"));
        p.setHp(1);
        e.getSkillEngine().emit(TriggerTiming.RECOVER, new SkillContext(e, TriggerTiming.RECOVER)
                .setActor(p).setTarget(p));
        assertEquals(2, p.getHand().size());
        assertEquals(0, p.getMark("jjDying"));
        e.getSkillEngine().emit(TriggerTiming.RECOVER, new SkillContext(e, TriggerTiming.RECOVER)
                .setActor(p).setTarget(p));
        assertEquals(2, p.getHand().size());
    }

    @Test
    void longHunDoubleDiamondFireShaDealsTwoAndMixedSuitsRejected() {
        GameEngine e = ShenTestSupport.scene(150108L,
                ShenTestSupport.hero(207, "神赵云", 2, 0, 316, 317), true);
        Player p = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        Card d1 = ShenTestSupport.card(16501, 0, "方块牌", Suit.DIAMOND);
        Card d2 = ShenTestSupport.card(16502, 0, "方块牌", Suit.DIAMOND);
        Card h1 = ShenTestSupport.card(16503, 0, "红桃牌", Suit.HEART);
        p.getHand().addAll(List.of(d1, d2, h1));
        assertFalse(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(d1.getUid(), h1.getUid()),
                List.of(target.getSeatId())));
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(d1.getUid(), d2.getUid()),
                List.of(target.getSeatId())));
        int hpBefore = target.getHp();
        e.playConvertedCard(Card.SPELL_SHA, List.of(d1.getUid(), d2.getUid()), List.of(target.getSeatId()));
        assertEquals(hpBefore - 2, target.getHp());
        assertTrue(e.getState().getDiscardPile().contains(d1));
        assertTrue(e.getState().getDiscardPile().contains(d2));
    }

    @Test
    void renJieGainsRenFromDamageAndDiscardPhaseCards() {
        GameEngine e = ShenTestSupport.scene(150109L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 318, 319, 320), true);
        Player p = e.getState().getCurrentPlayer();
        e.dealDamage(p, e.getState().getSeatById(2), 2);
        assertEquals(2, p.getMark("ren"));
        Card c1 = ShenTestSupport.card(16601, 0, "A", Suit.CLUB);
        Card c2 = ShenTestSupport.card(16602, 0, "B", Suit.HEART);
        Card c3 = ShenTestSupport.card(16603, 0, "C", Suit.SPADE);
        p.getHand().addAll(List.of(c1, c2, c3));
        e.getState().setPhase(Phase.DISCARD);
        e.discard(List.of(c1.getUid(), c2.getUid(), c3.getUid()));
        e.step();
        assertEquals(5, p.getMark("ren"));
    }

    @Test
    void baiYinAwakensAtFourRenGrantsJiLueFamilyOnlyOnce() {
        GameEngine e = ShenTestSupport.scene(150110L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 318, 319, 320), true);
        Player p = e.getState().getCurrentPlayer();
        int maxBefore = p.getMaxHp();
        p.setMark("ren", 3);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.PREPARE));
        assertFalse(p.getActiveGeneralSkillIds().contains(321));
        p.setMark("ren", 4);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.PREPARE));
        assertEquals(maxBefore - 1, p.getMaxHp());
        for (int id : List.of(321, 719, 687, 689)) {
            assertTrue(p.getActiveGeneralSkillIds().contains(id), "缺少派生技能 " + id);
        }
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.PREPARE));
        assertEquals(maxBefore - 1, p.getMaxHp());
    }

    @Test
    void lianPoSchedulesExtraTurnOnlyAfterOwnKillInSameTurn() {
        GameEngine e = ShenTestSupport.scene(150111L,
                ShenTestSupport.hero(208, "神司马懿", 4, 0, 320), true);
        Player p = e.getState().getCurrentPlayer();
        e.setController(1, (st, req) -> RequestDecision.ofCard(req.getCandidates().get(0).getUid()));
        e.getSkillEngine().emit(TriggerTiming.PLAYER_DEATH, new SkillContext(e, TriggerTiming.PLAYER_DEATH)
                .setActor(p).setTarget(e.getState().getSeatById(3)).setNumeric("killerSeatId", 2));
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(p).setTarget(p));
        assertTrue(e.getState().getGlobalMarks().entrySet().stream()
                .noneMatch(en -> en.getKey().startsWith("et") && en.getValue() > 0));
        e.getSkillEngine().emit(TriggerTiming.PLAYER_DEATH, new SkillContext(e, TriggerTiming.PLAYER_DEATH)
                .setActor(p).setTarget(e.getState().getSeatById(3)).setNumeric("killerSeatId", 1));
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(p).setTarget(p));
        assertTrue(e.getState().getGlobalMarks().entrySet().stream()
                .anyMatch(en -> en.getKey().startsWith("et") && en.getValue() > 0));
    }
}
