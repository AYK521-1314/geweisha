package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P08TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P08 cid 441–447 逐将单测（关银屏~公孙瓒，正向＋边界/否定）。 */
class B2Pack8Heroes441to447Test {
    @Test
    void guanYinPingXueHenChainsAndFires() {
        GameEngine e = scene(441, 44101L);
        Player o = me(e), t = at(e, 1);
        Card red = c(441100, "杀", Suit.HEART, 6);
        o.getHand().add(red);
        script(e, o.getSeatId(), map("b2p8_xuehen_cost", uids(red.getUid()),
                "b2p8_xuehen", seats(List.of(t.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xuehen8",
                List.of(t.getSeatId()), List.of(red.getUid())));
        assertEquals(1, mark(e, B2P08Support.key(215) + "chain:" + o.getSeatId()));
    }

    @Test
    void guanYinPingHuXiaoDrawsVictimAndWuJiAwakens() {
        GameEngine e = scene(441, 44102L);
        Player o = me(e), t = at(e, 1);
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(t, o, 1, "fire", null), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(216) + "draw:" + o.getSeatId()));
        e.getState().addGlobalMark(B2P08Support.key(217) + "dmg:" + o.getSeatId(), 3);
        int maxBefore = o.getMaxHp();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(maxBefore + 1, o.getMaxHp());
        assertFalse(o.getActiveGeneralSkillIds().contains(216));
    }

    @Test
    void zuMaoYinBingPutsAndRemovesOnShaDamage() {
        GameEngine e = scene(442, 44201L);
        Player o = me(e);
        Card trick = c(442100, "过河拆桥", Suit.HEART, 4);
        o.getHand().add(trick);
        script(e, o.getSeatId(), map("b2p8_yinbing", YES,
                "b2p8_yinbing_put", uids(trick.getUid())));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(228) + "put:" + o.getSeatId()));
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(o, at(e, 1), 1, "normal", c(442101, "杀", Suit.SPADE, 3)), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(228) + "remove:" + o.getSeatId()));
    }

    @Test
    void zuMaoJueDiDrawsToMaxHp() {
        GameEngine e = scene(442, 44202L);
        Player o = me(e);
        B2P08Support.putOutside(o, 228, c(442102, "闪", Suit.HEART, 9));
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p8_juedi_opt", act("self_draw")));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertTrue(B2P08Support.outsideOf(o, 228).isEmpty());
        assertTrue(mark(e, B2P08Support.key(229) + "draw:" + o.getSeatId()) > 0);
    }

    @Test
    void xuShiWenGuaMovesCardAndDraws() {
        GameEngine e = scene(443, 44301L);
        Player o = me(e), t = at(e, 1);
        Card given = c(443100, "闪", Suit.HEART, 8);
        t.getHand().add(given);
        script(e, t.getSeatId(), map("b2p8_wengua_give", uids(given.getUid())));
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p8_wengua_opt", act("top")));
        e.getState().setCurrentPlayerIndex(t.getSeatId() - 1);
        assertTrue(e.triggerActiveSkill(t.getSeatId(), "sn_b2p2_wengua8",
                List.of(t.getSeatId()), List.of()));
        assertEquals(1, mark(e, B2P08Support.key(780) + "used:"
                + t.getSeatId() + ":" + e.getState().getRound()));
    }

    @Test
    void xuShiFuZhuUsesShasFromDrawPile() {
        GameEngine e = scene(443, 44302L);
        Player o = me(e), t = at(e, 1);
        assertEquals(1, t.getGender());
        e.getState().getDrawPile().draw(e.getState().getDrawPile().size());
        putTop(e, c(443101, "杀", Suit.SPADE, 7), c(443102, "杀", Suit.CLUB, 9));
        script(e, o.getSeatId(), map("b2p8_fuzhu", YES));
        emit(e, TriggerTiming.PHASE_END, t, t, null, Phase.PLAY);
        assertEquals(2, mark(e, B2P08Support.key(781) + "sha:" + o.getSeatId()));
    }

    @Test
    void lvQianWeiLuLosesAndRecoversSourceHp() {
        GameEngine e = scene(444, 44401L);
        Player o = me(e), src = at(e, 1);
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(o, src, 1, "normal", null), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(815) + "pending:" + src.getSeatId()));
        emit(e, TriggerTiming.PHASE_START, src, src, null, Phase.PLAY);
        assertTrue(mark(e, B2P08Support.key(815) + "lost:" + src.getSeatId()) > 0);
        int afterLose = src.getHp();
        emit(e, TriggerTiming.PHASE_END, src, src, null, Phase.PLAY);
        assertTrue(src.getHp() > afterLose);
    }

    @Test
    void lvQianZengDaoPutsEquipAndBoostsDamage() {
        GameEngine e = scene(444, 44402L);
        Player o = me(e), t = at(e, 1);
        wear(e, o, eqc(444101, "青釭剑", Suit.HEART, 3));
        script(e, o.getSeatId(), map("b2p8_zengdao", YES));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(816) + "put:" + t.getSeatId()));
        DamageContext dmg = new DamageContext(at(e, 2), t, 1, "normal", null);
        emitDamage(e, TriggerTiming.DAMAGE_BEFORE, dmg, Phase.PLAY);
        assertEquals(2, dmg.getAmount());
    }

    @Test
    void zhangLiangJiJunKeepsFangOutside() {
        GameEngine e = scene(445, 44501L);
        Player o = me(e);
        putTop(e, c(445100, "闪", Suit.HEART, 11));
        script(e, o.getSeatId(), map("b2p8_jijun", YES,
                "b2p8_jijun_keep", YES));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(o).setTarget(o).setCard(c(445101, "杀", Suit.SPADE, 4))
                .setTargetSeatIds(new ArrayList<>(List.of(o.getSeatId())));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(1, mark(e, B2P08Support.key(817) + "fang:" + o.getSeatId()));
    }

    @Test
    void zhangLiangFangTongThunderAtSum36() {
        GameEngine e = scene(445, 44502L);
        Player o = me(e);
        B2P08Support.putOutside(o, 817, c(445102, "杀", Suit.SPADE, 10));
        o.getHand().add(c(445103, "杀", Suit.HEART, 26));
        script(e, o.getSeatId(), map("b2p8_fangtong", YES));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(818) + "thunder:" + o.getSeatId()));
    }

    @Test
    void taDunLuanZhanAddsExtraTarget() {
        GameEngine e = scene(446, 44601L);
        Player o = me(e), t1 = at(e, 1), t2 = at(e, 2);
        e.getState().addGlobalMark(B2P08Support.key(275) + "dmg:" + o.getSeatId(), 2);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t1).setCard(c(446100, "杀", Suit.SPADE, 4))
                .setTargetSeatIds(new ArrayList<>(List.of(t1.getSeatId(), t2.getSeatId())));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(3, ctx.getTargetSeatIds().size());
    }

    @Test
    void taDunLuanZhanZeroesIfTooFewTargets() {
        GameEngine e = scene(446, 44602L);
        Player o = me(e), t1 = at(e, 1);
        e.getState().addGlobalMark(B2P08Support.key(275) + "dmg:" + o.getSeatId(), 3);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(o).setTarget(t1).setCard(c(446101, "杀", Suit.SPADE, 4))
                .setTargetSeatIds(new ArrayList<>(List.of(t1.getSeatId())));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(1, mark(e, B2P08Support.key(275) + "zero:" + o.getSeatId()));
    }

    @Test
    void gongSunZanYiCongReducesDistanceAbove2() {
        GameEngine e = scene(447, 44701L);
        Player o = me(e);
        o.setHp(4);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DISTANCE_CALC)
                .setActor(o).setTarget(at(e, 1));
        e.getSkillEngine().emit(TriggerTiming.DISTANCE_CALC, ctx);
        assertEquals(-1, ctx.getNumeric("distance", 0));
    }

    @Test
    void gongSunZanQiaoMengDiscardsEquipOnBlackShaDamage() {
        GameEngine e = scene(447, 44702L);
        Player o = me(e), t = at(e, 1);
        wear(e, t, eqc(447100, "青釭剑", Suit.CLUB, 5));
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p8_qiaomeng_opt", act("discard_equip")));
        emitDamage(e, TriggerTiming.DAMAGE_AFTER, new DamageContext(t, o, 1, "normal", c(447101, "杀", Suit.SPADE, 4)), Phase.PLAY);
        assertEquals(1, mark(e, B2P08Support.key(729) + "discard:" + o.getSeatId()));
    }
}
