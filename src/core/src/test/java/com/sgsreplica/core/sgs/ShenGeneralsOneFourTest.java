package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.skill.ShenSkillIds;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3a P3：cid 201-204（神关羽/神吕蒙/神周瑜/神诸葛亮）逐将正向与边界测试。 */
class ShenGeneralsOneFourTest {
    private static Hero guanYu() {
        return ShenTestSupport.hero(201, "神关羽", 5, 0, 3645, 3646);
    }

    @Test
    void wuShenHeartHandCardsAreUnlimitedDistanceAndCountSha() {
        GameEngine e = ShenTestSupport.scene(150001L, guanYu(), true);
        Player p = e.getState().getSeatById(1);
        Player t = e.getState().getSeatById(5);
        Card h1 = ShenTestSupport.card(15001, 0, "红桃", Suit.HEART);
        Card h2 = ShenTestSupport.card(15002, 0, "红桃", Suit.HEART);
        Card h3 = ShenTestSupport.card(15003, 0, "红桃", Suit.HEART);
        p.getHand().addAll(List.of(h1, h2, h3));
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(p, h1));
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(p, h1, 1));
        assertFalse(e.getSkillEngine().isShaDistanceUnlimited(p,
                ShenTestSupport.card(15004, 1, "杀", Suit.SPADE)));
        int before = t.getHp();
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHA, List.of(h1.getUid()), List.of(t.getSeatId())));
        e.playConvertedCard(Card.SPELL_SHA, List.of(h1.getUid()), List.of(t.getSeatId()));
        e.playConvertedCard(Card.SPELL_SHA, List.of(h2.getUid()), List.of(t.getSeatId()));
        e.playConvertedCard(Card.SPELL_SHA, List.of(h3.getUid()), List.of(t.getSeatId()));
        assertEquals(before - 3, t.getHp());
        assertEquals(3, p.getHand().size()); // 武神伤害后每次摸 1
    }

    @Test
    void wuShenHeartShaDrawsOneAfterDealingDamage() {
        GameEngine e = ShenTestSupport.scene(150002L, guanYu(), true);
        Player p = e.getState().getCurrentPlayer();
        Card h = ShenTestSupport.card(15011, 0, "红桃", Suit.HEART);
        p.getHand().add(h);
        e.playConvertedCard(Card.SPELL_SHA, List.of(h.getUid()), List.of(2));
        assertEquals(1, p.getHand().size());
    }

    @Test
    void wuHunAccumulatesMengYanForCausedAndReceivedDamage() {
        GameEngine e = ShenTestSupport.scene(150003L, guanYu(), true);
        Player p = e.getState().getCurrentPlayer();
        e.dealDamage(e.getState().getSeatById(2), p, 2);
        e.dealDamage(p, e.getState().getSeatById(3), 1);
        assertEquals(2, e.getState().getSeatById(2).getMark("mengYan"));
        assertEquals(1, e.getState().getSeatById(3).getMark("mengYan"));
        assertTrue(e.getState().toTraceString().contains("mengYan=2"));
    }

    @Test
    void wuHunNullSourceDamageDoesNotThrowOrMisassignMark() {
        GameEngine e = ShenTestSupport.scene(150014L, guanYu(), true);
        Player p = e.getState().getCurrentPlayer();
        e.dealDamage(p, null, 1);
        assertEquals(0, p.getMark("mengYan"));
        for (int s = 2; s <= 5; s++) {
            assertEquals(0, e.getState().getSeatById(s).getMark("mengYan"));
        }
    }

    @Test
    void wuHunDeathJudgeDirectlyKillsMaxMengYanTargetOnce() {
        GameEngine e = ShenTestSupport.scene(150004L, guanYu(), true);
        Player p = e.getState().getCurrentPlayer();
        Player victim = e.getState().getSeatById(4);
        victim.addMark("mengYan", 3);
        e.getState().getDrawPile().addTop(ShenTestSupport.card(15021, Card.SPELL_SHA, "杀", Suit.SPADE));
        e.killPlayer(p, 2);
        assertTrue(victim.isDead());
        assertEquals(1, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count());
        assertTrue(e.getState().toTraceString().contains("djDone:wuhun:1=1"));
    }

    @Test
    void sheLieTakesOneCardOfEachSuitAndDiscardsRest() {
        GameEngine e = ShenTestSupport.scene(150005L,
                ShenTestSupport.hero(202, "神吕蒙", 3, 0, 303, 304), false);
        Player p = e.getState().getCurrentPlayer();
        e.setController(1, (st, req) -> "sn_shelie".equals(req.getContext().get("purpose"))
                ? RequestDecision.ofCard(req.getCandidates().get(0).getUid())
                : RequestDecision.pass());
        int before = p.getHand().size();
        Card[] five = {
                ShenTestSupport.card(15101, 0, "A", Suit.HEART),
                ShenTestSupport.card(15102, 0, "B", Suit.HEART),
                ShenTestSupport.card(15103, 0, "C", Suit.SPADE),
                ShenTestSupport.card(15104, 0, "D", Suit.CLUB),
                ShenTestSupport.card(15105, 0, "E", Suit.DIAMOND)
        };
        for (int i = five.length - 1; i >= 0; i--) {
            e.getState().getDrawPile().addTop(five[i]);
        }
        e.getSkillEngine().emit(TriggerTiming.PHASE_DRAW_START,
                new SkillContext(e, TriggerTiming.PHASE_DRAW_START)
                        .setActor(p).setTarget(p).setPhase(Phase.DRAW));
        assertTrue(p.getHand().contains(five[0]) || p.getHand().contains(five[1]));
        assertTrue(p.getHand().contains(five[2]));
        assertTrue(p.getHand().contains(five[3]));
        assertTrue(p.getHand().contains(five[4]));
        assertEquals(before + 4, p.getHand().size());
        assertTrue(e.getState().getDiscardPile().contains(five[0])
                || e.getState().getDiscardPile().contains(five[1]));
    }

    @Test
    void gongXinDiscardsShownHeartAndIsOncePerTurn() {
        GameEngine e = ShenTestSupport.scene(150006L,
                ShenTestSupport.hero(202, "神吕蒙", 3, 0, 303, 304), true);
        Player target = e.getState().getSeatById(2);
        Card heart = ShenTestSupport.card(15201, 0, "红桃", Suit.HEART);
        Card spade = ShenTestSupport.card(15202, 0, "黑桃", Suit.SPADE);
        target.getHand().addAll(List.of(heart, spade));
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_seat:gongxin")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if (purpose.equals("sn_gongxin_show")) {
                return RequestDecision.ofCard(heart.getUid());
            }
            if (purpose.equals("sn_opt:gongxin")) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "discard");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(1, "sn_gongxin", List.of(2), List.of()));
        assertFalse(target.getHand().contains(heart));
        assertTrue(e.getState().getGlobalMark("as:1:304") > 0);
        assertFalse(e.triggerActiveSkill(1, "sn_gongxin", List.of(2), List.of()));
    }

    @Test
    void gongXinPutsShownHeartOnDrawPileTop() {
        GameEngine e = ShenTestSupport.scene(150007L,
                ShenTestSupport.hero(202, "神吕蒙", 3, 0, 303, 304), true);
        Player target = e.getState().getSeatById(2);
        Card heart = ShenTestSupport.card(15211, 0, "红桃", Suit.HEART);
        target.getHand().add(heart);
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_seat:gongxin")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if (purpose.equals("sn_gongxin_show")) {
                return RequestDecision.ofCard(heart.getUid());
            }
            if (purpose.equals("sn_opt:gongxin")) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "top");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(1, "sn_gongxin", List.of(2), List.of()));
        assertEquals(heart.getUid(), e.getState().getDrawPile().peekTop().getUid());
    }

    @Test
    void qinYinHealsAllAfterDiscardingAtLeastTwoHandCards() {
        GameEngine e = ShenTestSupport.scene(150008L,
                ShenTestSupport.hero(203, "神周瑜", 4, 0, 305, 306), true);
        Player p = e.getState().getCurrentPlayer();
        p.getHand().addAll(List.of(
                ShenTestSupport.card(15301, 0, "A", Suit.CLUB),
                ShenTestSupport.card(15302, 0, "B", Suit.CLUB),
                ShenTestSupport.card(15303, 0, "C", Suit.CLUB)));
        for (Player q : e.getState().getSeats()) {
            q.setHp(2);
        }
        e.setController(1, (st, req) -> "sn_opt:qinyin".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "heal")
                : RequestDecision.pass());
        e.getState().setPhase(Phase.DISCARD);
        e.discard(List.of(15301, 15302));
        e.step();
        for (Player q : e.getState().getSeats()) {
            assertEquals(3, q.getHp());
        }
    }

    @Test
    void qinYinLosesHpWhenChoosingDamageOption() {
        GameEngine e = ShenTestSupport.scene(150009L,
                ShenTestSupport.hero(203, "神周瑜", 4, 0, 305, 306), true);
        Player p = e.getState().getCurrentPlayer();
        p.getHand().addAll(List.of(
                ShenTestSupport.card(15311, 0, "A", Suit.CLUB),
                ShenTestSupport.card(15312, 0, "B", Suit.CLUB)));
        e.setController(1, (st, req) -> "sn_opt:qinyin".equals(req.getContext().get("purpose"))
                ? new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "lose")
                : RequestDecision.pass());
        e.getState().setPhase(Phase.DISCARD);
        e.discard(List.of(15311, 15312));
        e.step();
        assertEquals(3, p.getHp());
        assertEquals(3, e.getState().getSeatById(2).getHp());
    }

    @Test
    void yeYanIsLimitedAndDealsFireDamageToThreeTargets() {
        GameEngine e = ShenTestSupport.scene(150010L,
                ShenTestSupport.hero(203, "神周瑜", 4, 0, 305, 306), true);
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_multiSeat:yeyan")) {
                return new RequestDecision(List.of(), List.of(2, 3, 4), "ok");
            }
            if (purpose.equals("sn_opt:yeyan")) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "safe");
            }
            return RequestDecision.pass();
        });
        int[] beforeHp = new int[5];
        for (int seat : List.of(2, 3, 4)) {
            beforeHp[seat] = e.getState().getSeatById(seat).getHp();
        }
        assertTrue(e.triggerActiveSkill(1, "sn_yeyan", List.of(), List.of()));
        for (int seat : List.of(2, 3, 4)) {
            assertEquals(beforeHp[seat] - 1, e.getState().getSeatById(seat).getHp());
        }
        assertEquals(1, e.getState().getGlobalMark("lim:1:306"));
        assertFalse(e.triggerActiveSkill(1, "sn_yeyan", List.of(), List.of()));
    }

    @Test
    void yeYanBurstCostDiscardsFourSuitsAndLosesThreeHp() {
        GameEngine e = ShenTestSupport.scene(150011L,
                ShenTestSupport.hero(203, "神周瑜", 4, 0, 305, 306), true);
        Player p = e.getState().getCurrentPlayer();
        p.getHand().addAll(List.of(
                ShenTestSupport.card(15331, 0, "H", Suit.HEART),
                ShenTestSupport.card(15332, 0, "S", Suit.SPADE),
                ShenTestSupport.card(15333, 0, "C", Suit.CLUB),
                ShenTestSupport.card(15334, 0, "D", Suit.DIAMOND)));
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if (purpose.equals("sn_multiSeat:yeyan")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            if (purpose.equals("sn_opt:yeyan")) {
                return new RequestDecision(List.of(req.getCandidates().get(0).getUid()), List.of(), "burst");
            }
            return RequestDecision.pass();
        });
        assertTrue(e.triggerActiveSkill(1, "sn_yeyan", List.of(), List.of()));
        assertEquals(0, p.getHand().size());
        assertEquals(1, p.getHp());
        assertEquals(1, e.getState().getSeatById(2).getHp());
    }

    @Test
    void qiXingInitialDealKeepsFourAndSevenFaceDownStars() {
        GameEngine e = ShenTestSupport.scene(150012L,
                ShenTestSupport.hero(204, "神诸葛亮", 3, 0, 307, 308, 309), false);
        Player p = e.getState().getCurrentPlayer();
        assertEquals(4, p.getHand().size());
        assertEquals(7, p.getOutsideCardsForSkill(ShenSkillIds.QI_XING).size());
        assertTrue(p.isOutsideGroupFaceDown(ShenSkillIds.QI_XING));
        assertTrue(p.toTraceString().contains(":outFd=[307]"));
        assertEquals(160, e.totalPhysicalCardsInZones());
    }

    @Test
    void qiXingDrawPhaseEndSwapsHandCardsWithStars() {
        GameEngine e = ShenTestSupport.scene(150013L,
                ShenTestSupport.hero(204, "神诸葛亮", 3, 0, 307, 308, 309), false);
        Player p = e.getState().getCurrentPlayer();
        Card h1 = p.getHand().get(0);
        Card h2 = p.getHand().get(1);
        Card s1 = p.getOutsideCardsForSkill(307).get(0);
        Card s2 = p.getOutsideCardsForSkill(307).get(1);
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if ("sn_qixing_swap".equals(purpose)) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if ("sn_qixing_hand".equals(purpose)) {
                return RequestDecision.ofCards(List.of(h1.getUid(), h2.getUid()), List.of());
            }
            if ("sn_qixing_star".equals(purpose)) {
                return RequestDecision.ofCards(List.of(s1.getUid(), s2.getUid()), List.of());
            }
            return RequestDecision.pass();
        });
        e.getSkillEngine().emit(TriggerTiming.PHASE_END, new SkillContext(e, TriggerTiming.PHASE_END)
                .setActor(p).setTarget(p).setPhase(Phase.DRAW));
        assertTrue(p.getHand().contains(s1));
        assertTrue(p.getHand().contains(s2));
        assertFalse(p.getHand().contains(h1));
        assertTrue(p.getOutsideCardsForSkill(307).contains(h1));
        assertEquals(7, p.getOutsideCardsForSkill(307).size());
        assertTrue(p.isOutsideGroupFaceDown(307));
        assertEquals(160, e.totalPhysicalCardsInZones());
    }

    @Test
    void kuangFengBoostsFireDamageUntilOwnerNextTurnStart() {
        GameEngine e = ShenTestSupport.scene(150014L,
                ShenTestSupport.hero(204, "神诸葛亮", 3, 0, 307, 308), false);
        Player p = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if ("sn_kuangfeng".equals(purpose)) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if ("sn_kuangfeng_star".equals(purpose)) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (purpose.startsWith("sn_seat:kuangfeng")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            return RequestDecision.pass();
        });
        e.getState().setPhase(Phase.END);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.END));
        assertEquals(1, e.getState().getGlobalMark("kf:1:2"));
        int hp = target.getHp();
        e.dealDamage(target, e.getState().getSeatById(3), 1, "fire", null);
        assertEquals(hp - 2, target.getHp());
        e.getSkillEngine().onTurnStarted(p);
        assertEquals(0, e.getState().getGlobalMark("kf:1:2"));
        e.dealDamage(target, e.getState().getSeatById(3), 1, "fire", null);
        assertEquals(hp - 3, target.getHp());
    }

    @Test
    void daWuPreventsNonThunderDamageOnly() {
        GameEngine e = ShenTestSupport.scene(150015L,
                ShenTestSupport.hero(204, "神诸葛亮", 3, 0, 307, 309), false);
        Player p = e.getState().getCurrentPlayer();
        Player target = e.getState().getSeatById(2);
        e.setController(1, (st, req) -> {
            String purpose = req.getContext().getOrDefault("purpose", "");
            if ("sn_dawu".equals(purpose)) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if ("sn_dawu_star".equals(purpose)) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            if (purpose.startsWith("sn_multiSeat:dawu")) {
                return new RequestDecision(List.of(), List.of(2), "2");
            }
            return RequestDecision.pass();
        });
        e.getState().setPhase(Phase.END);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(p).setTarget(p).setPhase(Phase.END));
        assertEquals(1, e.getState().getGlobalMark("dw:1:2"));
        int hp = target.getHp();
        e.dealDamage(target, e.getState().getSeatById(3), 1, "normal", null);
        assertEquals(hp, target.getHp());
        e.dealDamage(target, e.getState().getSeatById(3), 1, "thunder", null);
        assertEquals(hp - 1, target.getHp());
        e.getSkillEngine().onTurnStarted(p);
        assertEquals(0, e.getState().getGlobalMark("dw:1:2"));
    }
}
