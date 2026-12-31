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

/** B2-P08 cid 500–520 逐将单测（关索~曹纯，正向＋边界/否定）。 */
class B2Pack8Heroes500to520Test {
    @Test
    void guanSuoZhengNanHealsAndGrantsOnOtherDying() {
        GameEngine e = scene(500, 50001L);
        Player o = me(e), t = at(e, 1);
        o.setHp(2);
        script(e, o.getSeatId(), map("b2p8_zhengnan", YES));
        emit(e, TriggerTiming.DYING, t, t, null, Phase.PLAY);
        assertEquals(3, o.getHp());
        assertTrue(o.getActiveGeneralSkillIds().contains(685)
                || o.getActiveGeneralSkillIds().contains(1418)
                || o.getActiveGeneralSkillIds().contains(1413));
        assertEquals(1, hit(e, 278, o.getSeatId()));
    }

    @Test
    void guanSuoXieFangDistanceMinusFemaleCount() {
        GameEngine e = scene(500, 50002L);
        Player o = me(e);
        at(e, 1).setGenderCountryOverride(2, at(e, 1).getCountry());
        at(e, 2).setGenderCountryOverride(2, at(e, 2).getCountry());
        SkillContext ctx = new SkillContext(e, TriggerTiming.DISTANCE_CALC)
                .setActor(o).setTarget(at(e, 1));
        e.getSkillEngine().emit(TriggerTiming.DISTANCE_CALC, ctx);
        assertEquals(-2, ctx.getNumeric("distance", 0));
    }

    @Test
    void zhaoXiangFangHunMarksAndGrantsLongDan() {
        GameEngine e = scene(501, 50101L);
        Player o = me(e), t = at(e, 1);
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t,
                c(501100, "杀", Suit.SPADE, 6), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(298) + "meiying:" + o.getSeatId()));
        script(e, o.getSeatId(), map("b2p8_fanghun", YES));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fanghun8", List.of(), List.of()));
        assertTrue(o.getActiveGeneralSkillIds().contains(37));
        assertEquals(1, mark(e, B2P08Support.key(298) + "use:" + o.getSeatId()));
    }

    @Test
    void zhaoXiangFuHanDrawsAndGrantsShuSkills() {
        GameEngine e = scene(501, 50102L);
        Player o = me(e);
        e.getState().addGlobalMark(B2P08Support.key(298) + "meiying:" + o.getSeatId(), 2);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fuhan8", List.of(), List.of()));
        assertEquals(2, mark(e, B2P08Support.key(299) + "draw:" + o.getSeatId()));
        assertTrue(mark(e, B2P08Support.key(299) + "grant:" + o.getSeatId()) > 0);
    }

    @Test
    void baoSanNiangWuNiangGainsAndTargetDraws() {
        GameEngine e = scene(515, 51501L);
        Player o = me(e), t = at(e, 1);
        Card tc = c(515100, "闪", Suit.HEART, 7);
        t.getHand().add(tc);
        int before = t.getHand().size();
        script(e, o.getSeatId(), map("b2p8_wuniang", YES,
                "b2p8_wuniang_pick", uids(tc.getUid())));
        emit(e, TriggerTiming.B2_CARD_USE_OR_PLAY, o, t,
                c(515101, "杀", Suit.SPADE, 5), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(383) + "gain:" + o.getSeatId()));
        assertEquals(before, t.getHand().size());
    }

    @Test
    void baoSanNiangXuShenHealsAndGrantsZhenNan() {
        GameEngine e = scene(515, 51502L);
        Player o = me(e);
        o.setHp(1);
        script(e, o.getSeatId(), map("b2p8_xushen", YES));
        emit(e, TriggerTiming.DYING, o, o, null, Phase.PLAY);
        assertEquals(2, o.getHp());
        assertTrue(o.getActiveGeneralSkillIds().contains(385));
    }

    @Test
    void xuRongXiongHuoStartsAndGivesBaoLi() {
        GameEngine e = scene(516, 51601L);
        Player o = me(e), t = at(e, 1);
        emit(e, TriggerTiming.GAME_START, o, o, null, Phase.PLAY);
        assertEquals(3, mark(e, B2P08Support.key(826) + "baoli:" + o.getSeatId()));
        script(e, o.getSeatId(), map("b2p8_xionghu", seats(List.of(t.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xionghu8",
                List.of(t.getSeatId()), List.of()));
        assertEquals(1, mark(e, B2P08Support.key(826) + "given:" + o.getSeatId()));
        assertEquals(1, mark(e, B2P08Support.key(826) + "baoli:" + t.getSeatId()));
    }

    @Test
    void xuRongShaJueGainsBaoLiOnOtherDying() {
        GameEngine e = scene(516, 51602L);
        Player o = me(e), t = at(e, 1);
        emit(e, TriggerTiming.DYING, t, t, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(826) + "baoli:" + o.getSeatId()));
        assertEquals(1, hit(e, 827, o.getSeatId()));
    }

    @Test
    void caoYingLingRenGuessesThreeTypes() {
        GameEngine e = scene(518, 51801L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(518100, "杀", Suit.SPADE, 4));
        t.getHand().add(c(518101, "过河拆桥", Suit.HEART, 5));
        t.getHand().add(eqc(518102, "青釭剑", Suit.DIAMOND, 2));
        Card sha = c(518103, "杀", Suit.CLUB, 9);
        script(e, o.getSeatId(), map("b2p8_lingren", YES));
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t, sha, Phase.PLAY);
        assertEquals(3, mark(e, B2P08Support.key(392) + "correct:" + o.getSeatId()));
        assertEquals(1, mark(e, B2P08Support.key(392) + "bonus:" + sha.getUid()));
    }

    @Test
    void caoYingFuJianViewsNonUniqueMaxHand() {
        GameEngine e = scene(518, 51802L);
        Player o = me(e);
        for (int i = 0; i < 5; i++) {
            at(e, 1).getHand().add(c(518200 + i, "杀", Suit.SPADE, i + 1));
        }
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(1, mark(e, B2P08Support.key(393) + "view:" + at(e, 2).getSeatId()));
    }

    @Test
    void caoChunShanJiaNoBasicNoTrick() {
        GameEngine e = scene(520, 52001L);
        Player o = me(e);
        o.getHand().add(eqc(520100, "青釭剑", Suit.HEART, 2));
        o.getHand().add(eqc(520101, "白银狮子", Suit.DIAMOND, 3));
        o.getHand().add(eqc(520102, "的卢", Suit.CLUB, 5));
        script(e, o.getSeatId(), map("b2p8_shanjia", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(394) + "noBasic:" + e.getState().getRound()));
        assertEquals(1, mark(e, B2P08Support.key(394) + "noTrick:" + e.getState().getRound()));
    }

    @Test
    void caoChunShanJiaOutsidePlayPhaseNoop() {
        GameEngine e = scene(520, 52002L);
        e.getState().setCurrentPlayerIndex(1);
        emit(e, TriggerTiming.PHASE_START, me(e), me(e), null, Phase.PLAY);
        assertEquals(0, hit(e, 394, me(e).getSeatId()));
    }
}
