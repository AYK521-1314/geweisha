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

/** B2-P09 cid 600–611/1986 文和乱武逐将单测（正向＋边界/否定）。 */
class B2Pack9Heroes600to611Test {
    @Test
    void liJueLangXiDamagesWeakerTarget() {
        GameEngine e = scene(600, 60001L);
        Player o = me(e), t = at(e, 1);
        t.setHp(2);
        script(e, o.getSeatId(), map("b2p9_langxi", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(1, hit(e, 819, o.getSeatId()));
    }

    @Test
    void liJueYiSuanRecallsTrickFromDiscard() {
        GameEngine e = scene(600, 60002L);
        Player o = me(e);
        Card trick = c(600100, "过河拆桥", Suit.HEART, 5);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yisuan9", List.of(), List.of()));
        assertEquals(1, mark(e, B2P09Support.key(820) + "armed:" + o.getSeatId()));
        e.getState().getDiscardPile().add(trick);
        emit(e, TriggerTiming.CARD_TO_DISCARD, o, o, trick, Phase.PLAY);
        assertTrue(o.getHand().contains(trick));
    }

    @Test
    void guoSiTanBeiActiveGainsCard() {
        GameEngine e = scene(601, 60101L);
        Player o = me(e), t = at(e, 1);
        Card tc = c(601100, "杀", Suit.HEART, 6);
        t.getHand().add(tc);
        script(e, o.getSeatId(), map("b2p9_tanbei", YES));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p9_tanbei_opt", act("gain")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_tanbei9",
                List.of(t.getSeatId()), List.of()));
        assertTrue(o.getHand().contains(tc));
    }

    @Test
    void guoSiSiDaoGainsOnSecondCard() {
        GameEngine e = scene(601, 60102L);
        Player o = me(e), t = at(e, 1);
        Card tc = c(601101, "闪", Suit.HEART, 8);
        t.getHand().add(tc);
        e.getState().addGlobalMark(B2P09Support.key(822) + "cnt:"
                + o.getSeatId() + ":" + e.getState().getRound(), 1);
        script(e, o.getSeatId(), map("b2p9_sidao", YES));
        emit(e, TriggerTiming.CARD_SETTLED, o, t,
                c(601102, "杀", Suit.SPADE, 4), Phase.PLAY);
        assertTrue(o.getHand().contains(tc));
    }

    @Test
    void fanChouXingLuanGainsSixPointCard() {
        GameEngine e = scene(602, 60201L);
        Player o = me(e), t = at(e, 1);
        putTop(e, c(602100, "杀", Suit.SPADE, 6));
        script(e, o.getSeatId(), map("b2p9_xingluan", YES));
        emit(e, TriggerTiming.CARD_SETTLED, o, t,
                c(602101, "杀", Suit.HEART, 4), Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(823) + "six:" + o.getSeatId()));
    }

    @Test
    void zhangJiLveMingActive() {
        GameEngine e = scene(603, 60301L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(603100, "闪", Suit.HEART, 7));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_lueming9",
                List.of(t.getSeatId()), List.of()));
        assertEquals(1, hit(e, 824, o.getSeatId()));
    }

    @Test
    void zhangJiTunJunEquipsByLveMingCount() {
        GameEngine e = scene(603, 60302L);
        Player o = me(e), t = at(e, 1);
        e.getState().addGlobalMark(B2P09Support.key(824) + "used:" + o.getSeatId(), 1);
        putTop(e, eqc(603101, "青釭剑", Suit.HEART, 2));
        script(e, o.getSeatId(), map("b2p9_tunjun", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P09Support.key(825) + "equip:" + t.getSeatId()));
    }

    @Test
    void liangXingLuLveGivesHandAndFlips() {
        GameEngine e = scene(604, 60401L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(604100, "杀", Suit.SPADE, 3));
        o.getHand().add(c(604101, "闪", Suit.HEART, 4));
        Card tc = c(604102, "杀", Suit.CLUB, 5);
        t.getHand().add(tc);
        script(e, o.getSeatId(), map("b2p9_lulve", YES));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p9_lulve_opt", act("give")));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertTrue(o.getHand().contains(tc));
        assertTrue(o.isFaceDown());
    }

    @Test
    void liangXingZhuiXiBoostsAcrossFaceDown() {
        GameEngine e = scene(604, 60402L);
        Player o = me(e), t = at(e, 1);
        t.setFaceDown(true);
        DamageContext dmg = new DamageContext(t, o, 1, "normal", null);
        emitDamage(e, TriggerTiming.DAMAGE_BEFORE, dmg, Phase.PLAY);
        assertEquals(2, dmg.getAmount());
    }

    @Test
    void tangJiKangGeBindsAndDraws() {
        GameEngine e = scene(605, 60501L);
        Player o = me(e), mate = at(e, 1);
        script(e, o.getSeatId(), map("b2p9_kangge", YES));
        emit(e, TriggerTiming.TURN_START, o, o, null, Phase.PLAY);
        assertEquals(mate.getSeatId(), mark(e, B2P09Support.key(836) + "mate:" + o.getSeatId()));
        int before = o.getHand().size();
        emit(e, TriggerTiming.CARD_GAINED, mate, mate,
                c(605100, "闪", Suit.HEART, 8), Phase.PLAY);
        assertTrue(o.getHand().size() > before);
    }

    @Test
    void tangJiJieLiePreventsDamageAndLosesHp() {
        GameEngine e = scene(605, 60502L);
        Player o = me(e), src = at(e, 1);
        o.setHp(3);
        e.getState().addGlobalMark(B2P09Support.key(836) + "mate:" + o.getSeatId(), at(e, 2).getSeatId());
        script(e, o.getSeatId(), map("b2p9_jielie", YES,
                "sn_opt:b2p2_b2p9_jielie_opt", act("红桃")));
        DamageContext dmg = new DamageContext(o, src, 1, "normal", null);
        emitDamage(e, TriggerTiming.DAMAGE_BEFORE, dmg, Phase.PLAY);
        assertTrue(dmg.isPrevented());
        assertEquals(2, o.getHp());
        assertEquals(1, hit(e, 837, o.getSeatId()));
    }

    @Test
    void duanWeiLangMieDrawsTwo() {
        GameEngine e = scene(607, 60701L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(607100, "杀", Suit.SPADE, 4));
        script(e, o.getSeatId(), map("b2p9_langmie", YES,
                "sn_opt:b2p2_b2p9_langmie_opt", act("draw2")));
        emit(e, TriggerTiming.PHASE_END, t, t, null, Phase.PLAY);
        assertEquals(1, hit(e, 840, o.getSeatId()));
    }

    @Test
    void zhangHengLiangJueDrawsAndLosesHp() {
        GameEngine e = scene(608, 60801L);
        Player o = me(e);
        o.setHp(5);
        SkillContext gain = new SkillContext(e, TriggerTiming.CARD_GAINED)
                .setActor(o).setTarget(o).setPhase(Phase.PLAY)
                .setCards(List.of(eqc(608100, "青釭剑", Suit.CLUB, 4)));
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED, gain);
        assertEquals(4, o.getHp());
        assertEquals(1, hit(e, 841, o.getSeatId()));
    }

    @Test
    void zhangHengDangZaiMovesJudgeCard() {
        GameEngine e = scene(608, 60802L);
        Player o = me(e), t = at(e, 1);
        t.getJudgeArea().add(c(608101, "闪电", Suit.SPADE, 1));
        script(e, o.getSeatId(), map("b2p9_dangzai", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(1, o.getJudgeArea().size());
        assertTrue(t.getJudgeArea().isEmpty());
    }

    @Test
    void niuFuXiaoXiReducesMaxHpAndTakes() {
        GameEngine e = scene(610, 61001L);
        Player o = me(e), t = at(e, 1);
        Card taken = c(610100, "杀", Suit.HEART, 6);
        t.getHand().add(taken);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p9_xiaoxi_opt", act("take")));
        int maxBefore = o.getMaxHp();
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertTrue(o.getMaxHp() < maxBefore);
        assertTrue(o.getHand().contains(taken));
    }

    @Test
    void niuFuXiongRaoVetoesOthersAndGrows() {
        GameEngine e = scene(610, 61002L);
        Player o = me(e);
        script(e, o.getSeatId(), map("b2p9_xiongrao", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(7, o.getMaxHp());
        assertEquals(1, hit(e, 1958, o.getSeatId()));
    }

    @Test
    void dongXieJiaoJieSetsUnlimitedSha() {
        GameEngine e = scene(611, 61101L);
        Player o = me(e);
        script(e, o.getSeatId(), map("b2p9_jiaojie", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_LIMIT).setActor(o);
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, ctx);
        assertTrue(ctx.getBoolean("unlimitedSha"));
    }

    @Test
    void dongXieHuMeiActiveGivesCard() {
        GameEngine e = scene(611, 61102L);
        Player o = me(e), t = at(e, 1);
        t.setHp(1);
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(t, o, 1, "normal", null), Phase.PLAY);
        Card tc = c(611100, "闪", Suit.HEART, 8);
        t.getHand().add(tc);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p9_humei_opt", act("give")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_humei9",
                List.of(t.getSeatId()), List.of()));
        assertTrue(o.getHand().contains(tc));
    }

    @Test
    void liJueGuoSiXiongSuanDiscardsAndDraws() {
        GameEngine e = scene(1986, 198601L);
        Player o = me(e), t = at(e, 1);
        Card cost = c(1986100, "杀", Suit.SPADE, 5);
        o.getHand().add(cost);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xiongsuan9",
                List.of(t.getSeatId()), List.of(cost.getUid())));
        assertEquals(1, hit(e, 2625, o.getSeatId()));
    }
}
