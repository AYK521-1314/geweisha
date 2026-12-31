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

/** B2-P08 cid 704–1253 逐将单测（张琪瑛系列／体验鲍三娘，正向＋边界/否定）。 */
class B2Pack8Heroes704to1253Test {
    @Test
    void zhangQiYingFaLu2SameSuitGainsOtherSuits() {
        GameEngine e = scene(704, 70401L);
        Player o = me(e);
        putTop(e, c(704100, "杀", Suit.HEART, 4), c(704101, "闪", Suit.DIAMOND, 8),
                c(704102, "杀", Suit.SPADE, 6));
        SkillContext ctx = emit(e, TriggerTiming.CARD_LOST, o, o, null, Phase.PLAY);
        ctx.setCards(List.of(c(704103, "闪", Suit.HEART, 9), c(704104, "杀", Suit.HEART, 3),
                c(704105, "闪", Suit.HEART, 11)));
        e.getSkillEngine().emit(TriggerTiming.CARD_LOST, ctx);
        assertEquals(Suit.HEART.getCode(), mark(e, B2P08Support.key(3504) + "suit:" + o.getSeatId()));
        assertTrue(mark(e, B2P08Support.key(3503) + "same:" + o.getSeatId()) > 0);
    }

    @Test
    void zhangQiYingDianHua2GainsPeekedCard() {
        GameEngine e = scene(704, 70402L);
        Player o = me(e);
        Card top = c(704106, "杀", Suit.SPADE, 7);
        putTop(e, top);
        script(e, o.getSeatId(), map("b2p8_dianhua", YES,
                "b2p8_dianhua_pick", uids(top.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_dianhua8", List.of(), List.of()));
        assertTrue(o.getHand().contains(top));
        assertTrue(mark(e, B2P08Support.key(3505) + "view:" + o.getSeatId()) > 0);
    }

    @Test
    void zhangQiYingOneFaLu1StartsAndClearsSuit() {
        GameEngine e = scene(705, 70501L);
        Player o = me(e);
        emit(e, TriggerTiming.GAME_START, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(3500) + "suit:" + o.getSeatId() + ":1"));
        emit(e, TriggerTiming.CARD_TO_DISCARD, o, o,
                c(705100, "闪", Suit.HEART, 5), Phase.PLAY);
        assertEquals(0, mark(e, B2P08Support.key(3500) + "suit:" + o.getSeatId() + ":1"));
    }

    @Test
    void zhangQiYingOneDianHua1GainsRecordedSuit() {
        GameEngine e = scene(705, 70502L);
        Player o = me(e);
        e.getState().addGlobalMark(B2P08Support.key(3500) + "suit:" + o.getSeatId()
                + ":" + Suit.HEART.getCode(), 1);
        Card heart = c(705101, "闪", Suit.HEART, 9);
        putTop(e, c(705102, "杀", Suit.SPADE, 4), heart);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_dianhua705", List.of(), List.of()));
        assertTrue(o.getHand().contains(heart));
        assertEquals(1, mark(e, B2P08Support.key(3502) + "gain:" + o.getSeatId()));
    }

    @Test
    void zhangQiYingTwoZhenYi2IgnoresDistanceOnMatch() {
        GameEngine e = scene(706, 70601L);
        Player o = me(e);
        e.getState().addGlobalMark(B2P08Support.key(3504) + "suit:" + o.getSeatId(),
                Suit.HEART.getCode());
        SkillContext ctx = new SkillContext(e, TriggerTiming.DISTANCE_CALC).setActor(o)
                .setTarget(at(e, 1)).setCard(c(706100, "杀", Suit.HEART, 8));
        e.getSkillEngine().emit(TriggerTiming.DISTANCE_CALC, ctx);
        assertEquals(-5, ctx.getNumeric("distance", 0));
    }

    @Test
    void zhangQiYingTwoZhenYi2NoBonusOnOtherSuit() {
        GameEngine e = scene(706, 70602L);
        Player o = me(e);
        e.getState().addGlobalMark(B2P08Support.key(3504) + "suit:" + o.getSeatId(),
                Suit.HEART.getCode());
        SkillContext ctx = new SkillContext(e, TriggerTiming.DISTANCE_CALC).setActor(o)
                .setTarget(at(e, 1)).setCard(c(706101, "杀", Suit.SPADE, 8));
        e.getSkillEngine().emit(TriggerTiming.DISTANCE_CALC, ctx);
        assertEquals(0, ctx.getNumeric("distance", 0));
    }

    @Test
    void baoSanNiangWuShuoDrawsTwoAtRangeOne() {
        GameEngine e = scene(1253, 125301L);
        Player o = me(e), t = at(e, 1);
        script(e, o.getSeatId(), map("b2p8_wushuo", YES,
                "sn_opt:b2p2_b2p8_wushuo_opt", act("plus1")));
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t,
                c(1253100, "杀", Suit.SPADE, 4), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(3975) + "range:" + o.getSeatId()));
        assertEquals(1, mark(e, B2P08Support.key(3975) + "extraSha:" + o.getSeatId()));
    }

    @Test
    void baoSanNiangHeMingChoosesMaleMateAtStart() {
        GameEngine e = scene(1253, 125302L);
        Player o = me(e);
        emit(e, TriggerTiming.GAME_START, o, o, null, Phase.PLAY);
        assertEquals(at(e, 1).getSeatId(),
                mark(e, B2P08Support.key(3976) + "mate:" + o.getSeatId()));
    }
}
