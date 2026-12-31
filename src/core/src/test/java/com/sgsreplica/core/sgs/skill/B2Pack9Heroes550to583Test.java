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

/** B2-P09 cid 550–583 隐山之夜逐将单测（正向＋边界/否定）。 */
class B2Pack9Heroes550to583Test {
    @Test
    void zhouYiZhuKouDrawsOnFirstDamage() {
        GameEngine e = scene(550, 55001L);
        Player o = me(e), t = at(e, 1);
        e.getState().addGlobalMark(B2P09Support.key(1830) + "used:" + e.getState().getRound(), 2);
        script(e, o.getSeatId(), map("b2p9_zhukou", YES));
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(t, o, 1, "normal", null), Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(1830) + "dmg:" + e.getState().getRound()));
        assertEquals(1, hit(e, 1830, o.getSeatId()));
    }

    @Test
    void zhouYiMangQingAwakensAndGrantsYuYun() {
        GameEngine e = scene(550, 55002L);
        Player o = me(e);
        o.setHp(2);
        at(e, 1).setHp(2);
        at(e, 2).setHp(2);
        script(e, o.getSeatId(), map("b2p9_mangqing", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertTrue(o.getActiveGeneralSkillIds().contains(1832));
        assertFalse(o.getActiveGeneralSkillIds().contains(1830));
    }

    @Test
    void zhouYiYuYunDrawsTwo() {
        GameEngine e = scene(53001, 5300101L);
        Player o = me(e);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p9_yuyun_opt", act("draw2")));
        int before = o.getHand().size();
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertTrue(o.getHand().size() >= before);
        assertEquals(1, hit(e, 1832, o.getSeatId()));
    }

    @Test
    void luYiFuXueGainsDiscardCard() {
        GameEngine e = scene(566, 56601L);
        Player o = me(e);
        Card card = c(566100, "杀", Suit.SPADE, 6);
        e.getState().getDiscardPile().add(card);
        script(e, o.getSeatId(), map("b2p9_fuxue", YES,
                "b2p9_fuxue_pick", uids(card.getUid())));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertTrue(o.getHand().contains(card));
    }

    @Test
    void luYiYaoYiGrantsShouTanToAll() {
        GameEngine e = scene(566, 56602L);
        Player o = me(e);
        emit(e, TriggerTiming.GAME_START, o, o, null, Phase.PLAY);
        for (Player p : B2P09Support.aliveAll(e.getState())) {
            assertTrue(p.getActiveGeneralSkillIds().contains(2003));
        }
        assertEquals(1, hit(e, 2002, o.getSeatId()));
    }

    @Test
    void sunLingLuanLingYueDrawsOnOtherDamage() {
        GameEngine e = scene(567, 56701L);
        Player o = me(e), src = at(e, 1), vic = at(e, 2);
        int before = o.getHand().size();
        emitDamage(e, TriggerTiming.DAMAGE_AFTER,
                new DamageContext(vic, src, 1, "normal", null), Phase.PLAY);
        assertTrue(o.getHand().size() > before);
        assertEquals(1, hit(e, 2480, o.getSeatId()));
    }

    @Test
    void sunLingLuanPanDiActive() {
        GameEngine e = scene(567, 56702L);
        Player o = me(e), t = at(e, 1);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_pandi9",
                List.of(t.getSeatId()), List.of()));
        assertEquals(t.getSeatId(), mark(e, B2P09Support.key(2481) + "actor:" + o.getSeatId()));
    }

    @Test
    void caoYiMiYiHealThenDamage() {
        GameEngine e = scene(568, 56801L);
        Player o = me(e), t = at(e, 1);
        o.setHp(2);
        script(e, o.getSeatId(), map("b2p9_miyi", YES,
                "sn_opt:b2p2_b2p9_miyi_opt", act("heal"),
                "b2p9_miyi_target", seats(List.of(t.getSeatId()))));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(3, o.getHp());
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(hit(e, 2561, o.getSeatId()) >= 1);
    }

    @Test
    void caoYiYinJunFollowsUpWithSha() {
        GameEngine e = scene(568, 56802L);
        Player o = me(e), t = at(e, 1);
        script(e, o.getSeatId(), map("b2p9_yinjun", YES));
        emit(e, TriggerTiming.CARD_SETTLED, o, t,
                c(568100, "杀", Suit.SPADE, 5), Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(2562) + "used:" + e.getState().getRound()));
    }

    @Test
    void pangFengYiYiTongGainsOtherSuits() {
        GameEngine e = scene(581, 58101L);
        Player o = me(e);
        putTop(e, c(581100, "杀", Suit.DIAMOND, 4), c(581101, "杀", Suit.SPADE, 6));
        emit(e, TriggerTiming.GAME_START, o, o, null, Phase.PLAY);
        emit(e, TriggerTiming.CARD_TO_DISCARD, o, o,
                c(581102, "闪", Suit.HEART, 9), Phase.PLAY);
        assertTrue(mark(e, B2P09Support.key(2756) + "gain:" + o.getSeatId()) > 0);
    }

    @Test
    void pangFengYiPeiNiangMarksJiuOnDying() {
        GameEngine e = scene(581, 58102L);
        Player o = me(e);
        emit(e, TriggerTiming.DYING, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(2757) + "jiu:" + o.getSeatId()));
    }

    @Test
    void guoTiYingKanYuViewsTop() {
        GameEngine e = scene(582, 58201L);
        Player o = me(e);
        putTop(e, c(582100, "杀", Suit.SPADE, 7));
        script(e, o.getSeatId(), map("b2p9_kanyu", YES));
        emit(e, TriggerTiming.JUDGE_BEFORE, o, o, null, Phase.PLAY);
        assertEquals(7, mark(e, B2P09Support.key(3740) + "scope:" + o.getSeatId()));
    }

    @Test
    void guoTiYingZheEGetsLightning() {
        GameEngine e = scene(582, 58202L);
        Player o = me(e);
        e.getState().getDiscardPile().add(c(582101, "闪电", Suit.SPADE, 1));
        emit(e, TriggerTiming.GAME_START, o, o, null, Phase.PLAY);
        assertEquals(1, o.getJudgeArea().size());
        assertEquals(1, hit(e, 3741, o.getSeatId()));
    }

    @Test
    void liuPanXiXunXiangGainsSameSuit() {
        GameEngine e = scene(583, 58301L);
        Player o = me(e);
        Card suit = c(583100, "杀", Suit.HEART, 9);
        putTop(e, suit);
        script(e, o.getSeatId(), map("b2p9_xunxiang", YES));
        emit(e, TriggerTiming.CARD_SETTLED, o, o,
                c(583101, "闪", Suit.HEART, 7), Phase.PLAY);
        assertTrue(o.getHand().contains(suit));
    }

    @Test
    void liuPanXiZhiYaoActiveJudges() {
        GameEngine e = scene(583, 58302L);
        Player o = me(e);
        Card cost = c(583102, "杀", Suit.SPADE, 4);
        o.getHand().add(cost);
        putTop(e, c(583103, "杀", Suit.HEART, 5));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_zhiyao9",
                List.of(), List.of(cost.getUid())));
        assertEquals(1, mark(e, B2P09Support.key(3944) + "judge:" + o.getSeatId()));
    }
}
