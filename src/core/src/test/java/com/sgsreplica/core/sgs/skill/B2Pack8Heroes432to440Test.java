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

/** B2-P08 cid 432–440 逐将单测（李严~马云騄，正向＋边界/否定）。 */
class B2Pack8Heroes432to440Test {
    @Test
    void liYanDuLiangMarksNextDraw() {
        GameEngine e = scene(432, 43201L);
        Player o = me(e), t = at(e, 1);
        Card c1 = c(432100, "闪", Suit.HEART, 5);
        t.getHand().add(c1);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p8_duliang_opt", act("draw_next"),
                "b2p8_duliang", uids(c1.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_duliang8",
                List.of(t.getSeatId()), List.of(c1.getUid())));
        assertEquals(1, mark(e, B2P08Support.key(2703) + "draw:" + t.getSeatId()));
    }

    @Test
    void liYanFuLinExemptsGainedCards() {
        GameEngine e = scene(432, 43202L);
        Player o = me(e);
        SkillContext gain = emit(e, TriggerTiming.CARD_GAINED, o, o,
                c(432101, "闪", Suit.HEART, 8), Phase.PLAY);
        gain.setCards(List.of(c(432101, "闪", Suit.HEART, 8), c(432102, "杀", Suit.SPADE, 3)));
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED, gain);
        SkillContext ctx = new SkillContext(e, TriggerTiming.B2_HAND_LIMIT_COUNT).setActor(o);
        ctx.put("countedHand", 2);
        e.getSkillEngine().emit(TriggerTiming.B2_HAND_LIMIT_COUNT, ctx);
        assertEquals(0, ctx.getNumeric("countedHand", -1));
    }

    @Test
    void miZhuZiYuanSum13HealsTarget() {
        GameEngine e = scene(433, 43301L);
        Player o = me(e), t = at(e, 1);
        Card a = c(433100, "杀", Suit.SPADE, 6), b = c(433101, "闪", Suit.HEART, 7);
        o.getHand().add(a);
        o.getHand().add(b);
        t.setHp(2);
        script(e, o.getSeatId(), map("b2p8_ziyuan", uids(a.getUid(), b.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_ziyuan8",
                List.of(t.getSeatId()), List.of(a.getUid(), b.getUid())));
        assertEquals(3, t.getHp());
        assertEquals(1, mark(e, B2P08Support.key(291) + "heal:" + t.getSeatId()));
    }

    @Test
    void miZhuZiYuanRejectsWrongSum() {
        GameEngine e = scene(433, 43302L);
        Player o = me(e), t = at(e, 1);
        Card a = c(433102, "杀", Suit.SPADE, 5);
        o.getHand().add(a);
        t.setHp(2);
        script(e, o.getSeatId(), map("b2p8_ziyuan", uids(a.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_ziyuan8",
                List.of(t.getSeatId()), List.of(a.getUid())));
        assertEquals(2, t.getHp());
        assertEquals(0, hit(e, 291, o.getSeatId()));
    }

    @Test
    void maZhongFuManBondsSha() {
        GameEngine e = scene(434, 43401L);
        Player o = me(e), t = at(e, 1);
        Card sha = c(434100, "杀", Suit.SPADE, 4);
        o.getHand().add(sha);
        script(e, o.getSeatId(), map("b2p8_fuman", uids(sha.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fuman8",
                List.of(t.getSeatId()), List.of(sha.getUid())));
        assertEquals(1, mark(e, B2P08Support.key(360) + "bond:" + sha.getUid()));
    }

    @Test
    void maZhongFuManDrawsOnBondedUse() {
        GameEngine e = scene(434, 43402L);
        Player o = me(e), t = at(e, 1);
        Card sha = c(434101, "杀", Suit.SPADE, 4);
        e.getState().addGlobalMark(B2P08Support.key(360) + "bond:" + sha.getUid(), 1);
        int before = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, t, null, sha, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(360) + "draw:" + o.getSeatId()));
        assertTrue(o.getHand().size() > before);
    }

    @Test
    void zhouFangDuanFaDiscardsBlackAndDraws() {
        GameEngine e = scene(435, 43501L);
        Player o = me(e);
        Card black = c(435100, "杀", Suit.CLUB, 9);
        o.getHand().add(black);
        script(e, o.getSeatId(), map("b2p8_duanfa", uids(black.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_duanfa8",
                List.of(), List.of(black.getUid())));
        assertEquals(1, mark(e, B2P08Support.key(812) + "draw:" + o.getSeatId()));
    }

    @Test
    void zhouFangYouDiDrawsOnRedNonSha() {
        GameEngine e = scene(435, 43502L);
        Player o = me(e);
        Card heart = c(435101, "闪", Suit.HEART, 8);
        o.getHand().add(heart);
        script(e, o.getSeatId(), map("b2p8_youdi", YES,
                "b2p8_youdi_discard", uids(heart.getUid())));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(488) + "draw:" + o.getSeatId()));
    }

    @Test
    void heQiQiZhouGrantsMaShuBySuitCount() {
        GameEngine e = scene(436, 43601L);
        Player o = me(e);
        wear(e, o, eqc(436100, "青釭剑", Suit.HEART, 2));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertTrue(o.getActiveGeneralSkillIds().contains(70));
        assertTrue(hit(e, 356, o.getSeatId()) > 0);
    }

    @Test
    void heQiShanXiMarksShanObservation() {
        GameEngine e = scene(436, 43602L);
        Player o = me(e), t = at(e, 1);
        Card cost = c(436101, "闪", Suit.HEART, 11);
        Card targetCard = c(436102, "闪", Suit.DIAMOND, 9);
        o.getHand().add(cost);
        t.getHand().add(targetCard);
        script(e, o.getSeatId(), map("b2p8_shanxi", seats(List.of(t.getSeatId())),
                "b2p8_shanxi_cost", uids(cost.getUid()),
                "b2p8_shanxi_pick", uids(targetCard.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_shanxi8",
                List.of(t.getSeatId()), List.of(cost.getUid())));
        assertEquals(1, mark(e, B2P08Support.key(357) + "shan:" + o.getSeatId()));
    }

    @Test
    void wenPinZhenWeiNullifiesBlackTrick() {
        GameEngine e = scene(437, 43701L);
        Player o = me(e), t = at(e, 1);
        Card cost = c(437100, "杀", Suit.CLUB, 6);
        Card trick = c(437101, "过河拆桥", Suit.SPADE, 4);
        o.getHand().add(cost);
        t.setHp(2);
        script(e, o.getSeatId(), map("b2p8_zhenwei", YES,
                "sn_opt:b2p2_b2p8_zhenwei_opt", act("nullify"),
                "b2p8_zhenwei_cost", uids(cost.getUid())));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGETING)
                .setActor(t).setTarget(t).setCard(trick).setTargetSeatIds(List.of(t.getSeatId()));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGETING, ctx);
        assertEquals(1, mark(e, B2P08Support.key(248) + "nullify:" + o.getSeatId()));
    }

    @Test
    void wenPinZhenWeiDeclinesWhenTargetHpNotLower() {
        GameEngine e = scene(437, 43702L);
        Player o = me(e), t = at(e, 1);
        Card cost = c(437102, "杀", Suit.CLUB, 6);
        o.getHand().add(cost);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGETING)
                .setActor(t).setTarget(t).setCard(c(437103, "过河拆桥", Suit.SPADE, 4))
                .setTargetSeatIds(List.of(t.getSeatId()));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGETING, ctx);
        assertEquals(0, hit(e, 248, o.getSeatId()));
    }

    @Test
    void lvDaiQinGuoVirtualShaOnEquipSettled() {
        GameEngine e = scene(438, 43801L);
        Player o = me(e), t = at(e, 1);
        script(e, o.getSeatId(), map("b2p8_qinguo", YES));
        emit(e, TriggerTiming.CARD_SETTLED, o, t, eqc(438100, "青釭剑", Suit.HEART, 2), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(813) + "sha:" + o.getSeatId()));
    }

    @Test
    void lvDaiQinGuoHealsWhenEquipCountMatchesHp() {
        GameEngine e = scene(438, 43802L);
        Player o = me(e);
        o.setHp(3);
        wear(e, o, eqc(438101, "青釭剑", Suit.HEART, 2));
        wear(e, o, eqc(438102, "白银狮子", Suit.DIAMOND, 3));
        wear(e, o, eqc(438103, "的卢", Suit.CLUB, 5));
        e.getState().addGlobalMark(B2P08Support.key(813) + "equip:" + o.getSeatId(), 2);
        emit(e, TriggerTiming.CARD_GAINED, o, o, null, Phase.PLAY);
        assertEquals(4, o.getHp());
        assertEquals(1, mark(e, B2P08Support.key(813) + "heal:" + o.getSeatId()));
    }

    @Test
    void liuYaoKanNanPindianGivesWinnerBuff() {
        GameEngine e = scene(439, 43901L);
        Player o = me(e), t = at(e, 1);
        Card high = c(439100, "杀", Suit.SPADE, 10);
        Card low = c(439101, "杀", Suit.CLUB, 4);
        o.getHand().add(high);
        t.getHand().add(low);
        script(e, o.getSeatId(), map("b2p8_kannan", seats(List.of(t.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_kannan8",
                List.of(t.getSeatId()), List.of(high.getUid())));
        assertEquals(1, mark(e, B2P08Support.key(814) + "buff:" + o.getSeatId()));
    }

    @Test
    void liuYaoKanNanRejectsOutsidePlayPhase() {
        GameEngine e = scene(439, 43902L);
        e.getState().setPhase(Phase.DRAW);
        assertFalse(e.triggerActiveSkill(me(e).getSeatId(), "sn_b2p2_kannan8",
                List.of(at(e, 1).getSeatId()), List.of()));
    }

    @Test
    void maYunLuFengPoMarksDamageBonus() {
        GameEngine e = scene(440, 44001L);
        Player o = me(e), t = at(e, 1);
        o.setHp(3);
        t.getHand().add(c(440100, "闪", Suit.DIAMOND, 7));
        Card sha = c(440101, "杀", Suit.SPADE, 5);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p8_fengpo_opt", act("draw_x")));
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t, sha, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(2707) + "bonus:" + sha.getUid()));
        assertEquals(1, mark(e, B2P08Support.key(2707) + "once:" + o.getSeatId()));
    }

    @Test
    void maYunLuMaShuExactReuse() {
        assertTrue(GeneralSkillFactory.supports(70));
        Skill sk = GeneralSkillFactory.create(70);
        assertNotNull(sk);
        assertEquals("马术", sk.name());
    }
}
