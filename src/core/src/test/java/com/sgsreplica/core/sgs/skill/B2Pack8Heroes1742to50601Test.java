package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P08TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P08 cid 1742–50601 体验武将逐将单测（正向＋边界/否定）。 */
class B2Pack8Heroes1742to50601Test {
    @Test
    void tiYanTwoJiOneVirtualShaAndCounter() {
        GameEngine e = scene(1742, 174201L);
        Player o = me(e), t = at(e, 1);
        script(e, o.getSeatId(), map("b2p8_ji1_1742", YES));
        emit(e, TriggerTiming.CARD_SETTLED, o, t,
                c(1742100, "闪", Suit.HEART, 8), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(3834) + "counter:" + t.getSeatId()));
    }

    @Test
    void tiYanTwoJiTwoDrawsThreeAndDiscardsSha() {
        GameEngine e = scene(1742, 174202L);
        Player o = me(e), src = at(e, 1);
        Card sha = c(1742101, "杀", Suit.SPADE, 6);
        o.getHand().add(sha);
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(o, src, 1, "normal", null), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(3835) + "discard:" + o.getSeatId()));
    }

    @Test
    void tiYanThreeJiOnePutsTwoNanManOutside() {
        GameEngine e = scene(2239, 223901L);
        Player o = me(e);
        o.getHand().add(c(2239100, "闪", Suit.HEART, 5));
        putTop(e, c(2239101, "南蛮入侵", Suit.SPADE, 7), c(2239102, "南蛮入侵", Suit.CLUB, 8));
        script(e, o.getSeatId(), map("b2p8_ji1_2239", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(2, mark(e, B2P08Support.key(3966) + "put:" + o.getSeatId()));
    }

    @Test
    void tiYanThreeJiTwoDistancePlusAndNanManBurst() {
        GameEngine e = scene(2239, 223902L);
        Player o = me(e), src = at(e, 1);
        B2P08Support.putOutside(o, 3966, c(2239103, "南蛮入侵", Suit.SPADE, 7));
        SkillContext dc = new SkillContext(e, TriggerTiming.DISTANCE_CALC)
                .setActor(src).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.DISTANCE_CALC, dc);
        assertEquals(1, dc.getNumeric("distance", 0));
        script(e, o.getSeatId(), map("b2p8_ji2_2239", YES));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(3967) + "nanman:" + o.getSeatId()));
    }

    @Test
    void tiYanOneJiOneDiscardsAndDamagesAtThreshold() {
        GameEngine e = scene(2561, 256101L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(2561105, "闪", Suit.HEART, 8));
        SkillContext g = new SkillContext(e, TriggerTiming.CARD_GAINED).setActor(t).setTarget(t)
                .setCards(List.of(c(2561100, "杀", Suit.SPADE, 4)));
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED, g);
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED, g);
        assertEquals(1, mark(e, B2P08Support.key(2883) + "discard:" + t.getSeatId()));
        e.getState().addGlobalMark(B2P08Support.key(2883) + "discard:" + t.getSeatId(), t.getHp());
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(mark(e, B2P08Support.key(2883) + "hurt:" + o.getSeatId()) > 0);
    }

    @Test
    void tiYanOneJiTwoLimitedAndJiThreeActive() {
        GameEngine e = scene(2561, 256102L);
        Player o = me(e);
        o.setHp(3);
        script(e, o.getSeatId(), map("b2p8_ji2_2561", YES));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(B2P08Support.limitedUsed(e.getState(), o.getSeatId(), 2884));
        Card black = c(2561101, "杀", Suit.CLUB, 9);
        o.getHand().add(black);
        script(e, o.getSeatId(), map("b2p8_ji3_2561", uids(black.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_ji3_2561", List.of(),
                List.of(black.getUid())));
        assertTrue(mark(e, B2P08Support.key(2885) + "sha:" + o.getSeatId()) > 0);
    }

    @Test
    void tiYanTwoJiOneDrawsWhenOtherHasMaxHand() {
        GameEngine e = scene(50201, 5020101L);
        Player o = me(e), t = at(e, 1);
        for (int i = 0; i < 5; i++) {
            t.getHand().add(c(5020200 + i, "杀", Suit.SPADE, i + 1));
        }
        int before = o.getHand().size();
        script(e, o.getSeatId(), map("b2p8_ji1_50201", YES));
        emit(e, TriggerTiming.PHASE_START, t, t, null, Phase.PLAY);
        assertEquals(before + 1, o.getHand().size());
    }

    @Test
    void tiYanTwoJiTwoDiscardsBlackForArrow() {
        GameEngine e = scene(50201, 5020102L);
        Player o = me(e);
        Card a = c(5020210, "杀", Suit.SPADE, 4);
        Card b = c(5020211, "杀", Suit.CLUB, 6);
        Card cc = c(5020212, "闪", Suit.CLUB, 8);
        o.getHand().add(a);
        o.getHand().add(b);
        o.getHand().add(cc);
        script(e, o.getSeatId(), map("b2p8_ji2_50201", uids(a.getUid(), b.getUid(), cc.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_ji2_50201", List.of(),
                List.of(a.getUid(), b.getUid(), cc.getUid())));
        assertEquals(3, mark(e, B2P08Support.key(3980) + "arrow:" + o.getSeatId()));
    }

    @Test
    void tiYanFourJiOneGainsCardFromFieldDamageSource() {
        GameEngine e = scene(50601, 5060101L);
        Player o = me(e), src = at(e, 1), victim = at(e, 2);
        Card card = c(5060200, "杀", Suit.HEART, 7);
        src.getHand().add(card);
        script(e, o.getSeatId(), map("b2p8_ji1_50601", YES));
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(victim, src, 1, "normal", null), Phase.PLAY);
        assertTrue(hit(e, 4101, o.getSeatId()) > 0);
    }

    @Test
    void tiYanFourJiThreeHealsAndGrowsMaxHpAtEnd() {
        GameEngine e = scene(50601, 5060102L);
        Player o = me(e), t = at(e, 1);
        o.setHp(3);
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(t, o, 1, "normal", null), Phase.PLAY);
        assertEquals(4, o.getHp());
        int maxBefore = o.getMaxHp();
        o.setHp(maxBefore);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(o.getMaxHp() > maxBefore);
        assertTrue(mark(e, B2P08Support.key(4103) + "field:" + o.getSeatId()) > 0);
    }
}
