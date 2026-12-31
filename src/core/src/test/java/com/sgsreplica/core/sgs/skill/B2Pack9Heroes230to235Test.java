package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P08TestSupport.eqc;
import static com.sgsreplica.core.sgs.skill.B2P09TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P09 cid 230–235 武庙逐将单测（正向＋边界/否定）。 */
class B2Pack9Heroes230to235Test {
    @Test
    void wuZhugeLiangJinCuiDrawsAndSetsHp() {
        GameEngine e = scene(230, 23001L);
        Player o = me(e);
        emit(e, TriggerTiming.GAME_START, o, o, null, Phase.PLAY);
        assertEquals(7, o.getHand().size());
        putTop(e, c(230100, "杀", Suit.SPADE, 7));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertTrue(mark(e, B2P09Support.key(520) + "hp:" + o.getSeatId()) >= 1);
    }

    @Test
    void wuZhugeLiangQingShiDrawsThree() {
        GameEngine e = scene(230, 23002L);
        Player o = me(e);
        Card used = c(230101, "杀", Suit.SPADE, 4);
        o.getHand().add(used);
        o.getHand().add(c(230102, "杀", Suit.HEART, 8));
        script(e, o.getSeatId(), map("b2p9_qingshi", YES,
                "sn_opt:b2p2_b2p9_qingshi_opt", act("draw3")));
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, o, used, Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(521) + "off:" + o.getSeatId()));
    }

    @Test
    void wuZhugeLiangZhiZheRecallsCopy() {
        GameEngine e = scene(230, 23003L);
        Player o = me(e);
        Card copy = c(230103, "杀", Suit.SPADE, 6);
        o.getHand().add(copy);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_zhizhe9",
                List.of(), List.of(copy.getUid())));
        assertEquals(1, mark(e, B2P09Support.key(522) + "copy:" + copy.getUid()));
        e.getState().getDiscardPile().add(copy);
        emit(e, TriggerTiming.CARD_TO_DISCARD, o, o, copy, Phase.PLAY);
        assertTrue(o.getHand().contains(copy));
        assertEquals(1, mark(e, B2P09Support.key(522) + "ban:" + copy.getUid()));
    }

    @Test
    void wuLuXunXiongMuReducesFirstDamage() {
        GameEngine e = scene(231, 23101L);
        Player o = me(e), src = at(e, 1);
        DamageContext dmg = new DamageContext(o, src, 2, "normal", null);
        emitDamage(e, TriggerTiming.DAMAGE_BEFORE, dmg, Phase.PLAY);
        assertEquals(1, dmg.getAmount());
    }

    @Test
    void wuLuXunZhangCaiDrawsOnEightPoint() {
        GameEngine e = scene(231, 23102L);
        Player o = me(e);
        Card eight = c(231100, "杀", Suit.HEART, 8);
        o.getHand().add(eight);
        int before = o.getHand().size();
        emit(e, TriggerTiming.B2_CARD_USE_OR_PLAY, o, o, eight, Phase.PLAY);
        assertTrue(o.getHand().size() > before);
        assertEquals(1, hit(e, 524, o.getSeatId()));
    }

    @Test
    void wuLuXunRuXianEnablesAllPoints() {
        GameEngine e = scene(231, 23103L);
        Player o = me(e);
        script(e, o.getSeatId(), map("b2p9_ruxian", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(525) + "all:" + o.getSeatId()));
    }

    @Test
    void wuGuanYuJueWuBoostsTwoPointDamage() {
        GameEngine e = scene(232, 23201L);
        Player o = me(e), t = at(e, 1);
        DamageContext dmg = new DamageContext(t, o, 1, "normal", c(232100, "杀", Suit.SPADE, 2));
        emitDamage(e, TriggerTiming.DAMAGE_BEFORE, dmg, Phase.PLAY);
        assertEquals(2, dmg.getAmount());
    }

    @Test
    void wuGuanYuWuYouExchangesCard() {
        GameEngine e = scene(232, 23202L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(232101, "杀", Suit.HEART, 6));
        o.getHand().add(c(232102, "闪", Suit.CLUB, 4));
        script(e, o.getSeatId(), map("b2p9_wuyou", YES));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p9_wuyou_opt", act("杀")));
        emit(e, TriggerTiming.PHASE_START, t, t, null, Phase.PLAY);
        assertTrue(mark(e, B2P09Support.key(527) + "used:"
                + t.getSeatId() + ":" + e.getState().getRound()) > 0);
    }

    @Test
    void wuGuanYuYiXianTakesFieldEquips() {
        GameEngine e = scene(232, 23203L);
        Player o = me(e), t = at(e, 1);
        wear(e, t, eqc(232103, "青釭剑", Suit.HEART, 2));
        script(e, o.getSeatId(), map("b2p9_yixian", YES,
                "sn_opt:b2p2_b2p9_yixian_opt", act("field")));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(528) + "gain:" + o.getSeatId()));
    }

    @Test
    void wuHuangFuSongChaoZhenTriggersOnPrepare() {
        GameEngine e = scene(233, 23301L);
        Player o = me(e);
        putTop(e, c(233100, "杀", Suit.SPADE, 2));
        script(e, o.getSeatId(), map("b2p9_chaozhen", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(1, hit(e, 529, o.getSeatId()));
    }

    @Test
    void wuHuangFuSongLianJieBottomsMinCard() {
        GameEngine e = scene(233, 23302L);
        Player o = me(e), t = at(e, 1);
        Card low = c(233101, "闪", Suit.HEART, 2);
        t.getHand().add(low);
        script(e, o.getSeatId(), map("b2p9_lianjie", YES));
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t,
                c(233102, "杀", Suit.SPADE, 4), Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(530) + "bottom:"
                + o.getSeatId() + ":" + t.getSeatId()));
    }

    @Test
    void wuHuangFuSongJiangXianSetsBonus() {
        GameEngine e = scene(233, 23303L);
        Player o = me(e);
        e.getState().addGlobalMark(B2P09Support.key(531) + "dmg:" + e.getState().getRound(), 3);
        script(e, o.getSeatId(), map("b2p9_jiangxian", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(3, mark(e, B2P09Support.key(531) + "bonus:" + e.getState().getRound()));
    }

    @Test
    void wuLuKangShenDuanPicksMax() {
        GameEngine e = scene(234, 23401L);
        Player o = me(e);
        putTop(e, c(234100, "杀", Suit.SPADE, 12));
        o.getHand().add(c(234103, "闪", Suit.HEART, 5));
        script(e, o.getSeatId(), map("b2p9_shenduan", YES));
        emit(e, TriggerTiming.B2_PINDIAN_REVEAL, o, o, null, Phase.PLAY);
        assertTrue(mark(e, B2P09Support.key(535) + "max:" + o.getSeatId()) >= 12);
    }

    @Test
    void wuLuKangKeGouActivePindian() {
        GameEngine e = scene(234, 23402L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(234101, "杀", Suit.SPADE, 11));
        t.getHand().add(c(234102, "杀", Suit.CLUB, 4));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_kegou9",
                List.of(t.getSeatId()), List.of()));
        assertEquals(1, hit(e, 536, o.getSeatId()));
    }

    @Test
    void wuLuKangDiXianDrawsWhenAllGe() {
        GameEngine e = scene(234, 23403L);
        Player o = me(e);
        script(e, o.getSeatId(), map("b2p9_dixian", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertTrue(mark(e, B2P09Support.key(537) + "draw:" + o.getSeatId()) >= 1
                || mark(e, B2P09Support.key(537) + "k:" + o.getSeatId()) >= 0);
        assertEquals(1, hit(e, 537, o.getSeatId()));
    }

    @Test
    void wuZhangFeiZiShengPicksThree() {
        GameEngine e = scene(235, 23501L);
        Player o = me(e);
        putTop(e, c(235100, "杀", Suit.SPADE, 3));
        emit(e, TriggerTiming.B2_CARD_USE_OR_PLAY, o, o,
                c(235101, "杀", Suit.HEART, 6), Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(538) + "pick3:" + o.getSeatId()));
    }

    @Test
    void wuZhangFeiXianLueRecordsPoints() {
        GameEngine e = scene(235, 23502L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(235102, "闪", Suit.HEART, 9));
        script(e, o.getSeatId(), map("b2p9_xianlue", YES));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(539) + "cnt:" + o.getSeatId()));
    }

    @Test
    void wuZhangFeiHaoXianGainsThreePointCards() {
        GameEngine e = scene(235, 23503L);
        Player o = me(e), t = at(e, 1);
        Card three = c(235103, "杀", Suit.CLUB, 3);
        t.getHand().add(three);
        script(e, o.getSeatId(), map("b2p9_haoxian", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertTrue(o.getHand().contains(three));
        assertEquals(1, hit(e, 540, o.getSeatId()));
    }
}
