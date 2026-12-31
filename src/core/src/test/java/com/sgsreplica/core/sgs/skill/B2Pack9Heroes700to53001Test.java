package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P09TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P09 cid 700–53001 逐鹿天下与体验周夷单测（正向＋边界/否定）。 */
class B2Pack9Heroes700to53001Test {
    @Test
    void zhangGongQianXinPlantsLetter() {
        GameEngine e = scene(700, 70001L);
        Player o = me(e);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qianxin9", List.of(), List.of()));
        assertTrue(mark(e, B2P09Support.key(2881) + "letter") > 0);
    }

    @Test
    void zhangGongZhenXingGainsUniqueSuit() {
        GameEngine e = scene(700, 70002L);
        Player o = me(e);
        Card unique = c(700100, "杀", Suit.HEART, 9);
        putTop(e, c(700101, "杀", Suit.SPADE, 4), c(700102, "闪", Suit.SPADE, 6), unique);
        script(e, o.getSeatId(), map("b2p9_zhenxing", YES));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(o.getHand().contains(unique));
    }

    @Test
    void lvKaiTuNanGivesTopCardToTarget() {
        GameEngine e = scene(701, 70101L);
        Player o = me(e), t = at(e, 1);
        Card top = c(701100, "杀", Suit.HEART, 5);
        putTop(e, top);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_tunan9",
                List.of(t.getSeatId()), List.of()));
        assertTrue(t.getHand().contains(top));
    }

    @Test
    void lvKaiBiJingMarksAndRecasts() {
        GameEngine e = scene(701, 70102L);
        Player o = me(e);
        Card hand = c(701101, "闪", Suit.HEART, 9);
        o.getHand().add(hand);
        script(e, o.getSeatId(), map("b2p9_bijing_mark", uids(hand.getUid())));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(2705) + "mark:"
                + o.getSeatId() + ":" + hand.getUid()));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(0, mark(e, B2P09Support.key(2705) + "mark:"
                + o.getSeatId() + ":" + hand.getUid()));
    }

    @Test
    void weiWenFuHaiWinsCompareAndDiscards() {
        GameEngine e = scene(702, 70201L);
        Player o = me(e), t = at(e, 1);
        Card mine = c(702100, "杀", Suit.SPADE, 9);
        Card theirs = c(702101, "闪", Suit.HEART, 4);
        o.getHand().add(mine);
        t.getHand().add(theirs);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fuhai9",
                List.of(t.getSeatId()), List.of(mine.getUid())));
        assertEquals(1, mark(e, B2P09Support.key(1316) + "win:" + o.getSeatId()));
    }

    @Test
    void beiMiHuZongKuiMarksTarget() {
        GameEngine e = scene(703, 70301L);
        Player o = me(e);
        emit(e, TriggerTiming.TURN_START, o, o, null, Phase.PLAY);
        assertEquals(1, hit(e, 1317, o.getSeatId()));
    }

    @Test
    void beiMiHuGuJuDrawsOnKuiDamage() {
        GameEngine e = scene(703, 70302L);
        Player o = me(e), t = at(e, 1);
        e.getState().addGlobalMark(B2P09Support.key(1317) + "kui:" + t.getSeatId(), 1);
        int before = o.getHand().size();
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(t, o, 1, "normal", null), Phase.PLAY);
        assertTrue(o.getHand().size() > before);
    }

    @Test
    void beiMiHuBaiJiaAwakensAndGrantsCanShi() {
        GameEngine e = scene(703, 70303L);
        Player o = me(e);
        e.getState().addGlobalMark(B2P09Support.key(1318) + "gain:" + o.getSeatId(), 7);
        script(e, o.getSeatId(), map("b2p9_baijia", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertTrue(o.getActiveGeneralSkillIds().contains(1320));
        assertFalse(o.getActiveGeneralSkillIds().contains(1318));
    }

    @Test
    void beiMiHuCanShiGainsCardOnKuiDamage() {
        GameEngine e = scene(703, 70304L);
        Player o = me(e), t = at(e, 1);
        Card tc = c(703100, "闪", Suit.HEART, 6);
        t.getHand().add(tc);
        e.getState().addGlobalMark(B2P09Support.key(1317) + "kui:" + t.getSeatId(), 1);
        e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 1320);
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(t, o, 1, "normal", null), Phase.PLAY);
        assertTrue(o.getHand().contains(tc));
        assertEquals(1, hit(e, 1320, o.getSeatId()));
    }

    @Test
    void zhangGongOneQianXinWatchesTarget() {
        GameEngine e = scene(707, 70701L);
        Player o = me(e), t = at(e, 1);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qianxin707",
                List.of(t.getSeatId()), List.of()));
        assertEquals(t.getSeatId(), mark(e, B2P09Support.key(2879) + "watched"));
    }

    @Test
    void zhangGongOneZhenXingGainsSuit() {
        GameEngine e = scene(707, 70702L);
        Player o = me(e);
        Card heart = c(707100, "杀", Suit.HEART, 8);
        putTop(e, heart, c(707101, "杀", Suit.SPADE, 4));
        script(e, o.getSeatId(), map("b2p9_zhenxing1", YES));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(o.getHand().contains(heart));
    }

    @Test
    void zhangGongTwoUsesSameQianXinAndZhenXing() {
        GameEngine e = scene(708, 70801L);
        Player o = me(e);
        assertTrue(o.getActiveGeneralSkillIds().contains(2881));
        assertTrue(o.getActiveGeneralSkillIds().contains(2882));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qianxin9", List.of(), List.of()));
        assertEquals(1, hit(e, 2881, o.getSeatId()));
    }

    @Test
    void zhouYiTestMangQing4100AwakensAtTurnEnd() {
        GameEngine e = scene(53001, 5300102L);
        Player o = me(e);
        o.setHp(3);
        for (int i = 1; i <= 3; i++) {
            at(e, i).setHp(2);
        }
        script(e, o.getSeatId(), map("b2p9_mangqing", YES));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(o.getActiveGeneralSkillIds().contains(1832));
        assertEquals(1, hit(e, 4100, o.getSeatId()));
    }
}
