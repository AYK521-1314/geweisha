package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.eq;
import static com.sgsreplica.core.sgs.skill.B2P07TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P07 cid 400–409 逐将单测（张星彩~诸葛瑾，正向＋边界/否定）。 */
class B2Pack7Heroes400to409Test {
    @Test
    void zhangXingCaiShenXianDrawsOnOutsideBasicDiscard() {
        GameEngine e = scene(400, 40001L);
        Player o = me(e), t = at(e, 1);
        Card sha = c(400100, "杀", Suit.SPADE, 3);
        t.getHand().add(sha);
        int before = o.getHand().size();
        e.getState().setCurrentPlayerIndex(1);
        e.getSkillEngine().emit(TriggerTiming.CARD_LOST,
                new SkillContext(e, TriggerTiming.CARD_LOST).setActor(t).setTarget(t).setCards(List.of(sha))
                        .setPurpose("discard"));
        assertEquals(1, mark(e, B2P07Support.key(226) + "draw:" + o.getSeatId()));
        assertTrue(o.getHand().size() > before, "甚贤摸1");
    }

    @Test
    void zhangXingCaiQiangWuSetsJudgePointAndClearsAtTurnEnd() {
        GameEngine e = scene(400, 40002L);
        Player o = me(e);
        putTop(e, c(400101, "闪", Suit.HEART, 9));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qiangwu7", List.of(), List.of()));
        assertTrue(mark(e, B2P07Support.key(227) + "point:" + o.getSeatId()) > 0, "枪舞判定点数记入标记");
        emit(e, TriggerTiming.TURN_END, o, o, null, Phase.PLAY);
        assertEquals(0, mark(e, B2P07Support.key(227) + "point:" + o.getSeatId()), "回合结束清除");
    }

    @Test
    void wuXianFuMianAlternatesChoiceAndIncreasesValue() {
        GameEngine e = scene(401, 40101L);
        Player o = me(e);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(1, mark(e, B2P07Support.key(778) + "val:" + o.getSeatId()));
        e.getState().setRound(e.getState().getRound() + 1);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(2, mark(e, B2P07Support.key(778) + "val:" + o.getSeatId()), "与上回合不同则数值+1");
        Card red = c(401100, "过河拆桥", Suit.HEART, 4);
        SkillContext ctx = emit(e, TriggerTiming.CARD_USE_DECLARED, o, null, red, Phase.PLAY);
        assertEquals(2, ctx.getNumeric("extraTarget", 0));
    }

    @Test
    void wuXianDaiYanMarksLastTargetAndPunishesRepeat() {
        GameEngine e = scene(401, 40102L);
        Player o = me(e);
        int round = e.getState().getRound();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(round, mark(e, B2P07Support.key(779) + "last:" + at(e, 1).getSeatId()));
        e.getState().setRound(round + 1);
        at(e, 1).setHp(3);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(779) + "lose"), "上回合成为目标则失去1体力");
    }

    @Test
    void sunDengKuangBiPutsCardOutsideAndSettlesNextTurn() {
        GameEngine e = scene(402, 40201L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(402100, "闪", Suit.HEART, 5));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_kuangbi7",
                List.of(t.getSeatId()), List.of()));
        assertEquals(1, mark(e, B2P07Support.key(766) + "pending:" + o.getSeatId()));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(0, mark(e, B2P07Support.key(766) + "pending:" + o.getSeatId()));
        assertEquals(1, mark(e, B2P07Support.key(766) + "settled"));
    }

    @Test
    void sunDengKuangBiRejectsOutsidePlayPhase() {
        GameEngine e = scene(402, 40202L);
        e.getState().setPhase(Phase.DRAW);
        assertFalse(e.triggerActiveSkill(me(e).getSeatId(), "sn_b2p2_kuangbi7",
                List.of(at(e, 1).getSeatId()), List.of()));
    }

    @Test
    void buZhiHongDeDrawsOtherOnTwoCardChange() {
        GameEngine e = scene(403, 40301L);
        Player o = me(e), t = at(e, 1);
        int before = t.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED,
                new SkillContext(e, TriggerTiming.CARD_GAINED).setActor(o).setTarget(o)
                        .setCards(List.of(c(403100, "杀", Suit.SPADE, 3), c(403101, "闪", Suit.HEART, 4))));
        assertEquals(1, mark(e, B2P07Support.key(288) + "draw"));
        assertEquals(before + 1, t.getHand().size());
    }

    @Test
    void buZhiDingPanNeedsEquippedTarget() {
        GameEngine e = scene(403, 40302L);
        Player o = me(e), t = at(e, 1);
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_dingpan7",
                List.of(t.getSeatId()), List.of()), "无装备目标不可发动");
        wear(e, t, eq(403110, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_dingpan7",
                List.of(t.getSeatId()), List.of()));
        assertEquals(1, mark(e, B2P07Support.key(289) + "use:" + o.getSeatId()));
    }

    @Test
    void caoAngKangKaiGivesEquipmentAtDistanceOne() {
        GameEngine e = scene(404, 40401L);
        Player o = me(e), t = at(e, 1);
        Card armor = eq(404100, "八卦阵", Suit.SPADE, 2, EquipSlot.ARMOR);
        o.getHand().add(armor);
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, t, t, c(404101, "杀", Suit.SPADE, 7), Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(225) + "give"));
        assertTrue(t.getEquipment(EquipSlot.ARMOR).isPresent(), "装备牌交给目标后可直接使用");
    }

    @Test
    void caoAngKangKaiRejectsFarTarget() {
        GameEngine e = scene(404, 40402L);
        Player o = me(e), far = at(e, 3);
        o.getHand().add(c(404110, "闪", Suit.HEART, 4));
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, far, far, c(404111, "杀", Suit.SPADE, 7), Phase.PLAY);
        assertEquals(0, mark(e, B2P07Support.key(225) + "give"));
    }

    @Test
    void zhuGeDanGongAoGrowsOnOtherDeath() {
        GameEngine e = scene(405, 40501L);
        Player o = me(e);
        int cap = o.getMaxHp(), hp = o.getHp();
        o.setHp(1);
        emit(e, TriggerTiming.PLAYER_DEATH, null, at(e, 1), null, Phase.PLAY);
        assertEquals(cap + 1, o.getMaxHp());
        assertEquals(2, o.getHp(), "上限+1并回复1");
        assertEquals(1, mark(e, B2P07Support.key(232) + "grow"));
    }

    @Test
    void zhuGeDanJuYiAwakensWhenWoundedAndCapGreaterThanAlive() {
        GameEngine e = scene(405, 40502L);
        Player o = me(e);
        o.setMaxHp(6);
        o.setHp(2);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(1, mark(e, B2P07Support.key(233) + "awaken:" + o.getSeatId()));
        assertTrue(o.getActiveGeneralSkillIds().contains(111), "获得崩坏");
        assertTrue(o.getActiveGeneralSkillIds().contains(239), "获得威重");
    }

    @Test
    void liuXieTianMingDiscardsAndDrawsForSelfAndUniqueMax() {
        GameEngine e = scene(406, 40601L);
        Player o = me(e);
        o.getHand().add(c(406100, "杀", Suit.SPADE, 3));
        o.getHand().add(c(406101, "闪", Suit.HEART, 4));
        at(e, 1).setHp(4);
        for (int i = 2; i < 5; i++) {
            at(e, i).setHp(2);
        }
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, at(e, 1), o,
                c(406102, "杀", Suit.SPADE, 8), Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(604) + "self"));
        assertEquals(1, mark(e, B2P07Support.key(604) + "other"));
    }

    @Test
    void liuXieMiZhaoGivesAllHandAndStartsPindian() {
        GameEngine e = scene(406, 40602L);
        Player o = me(e);
        o.getHand().add(c(406110, "闪", Suit.HEART, 4));
        at(e, 1).getHand().add(c(406111, "杀", Suit.SPADE, 5));
        at(e, 2).getHand().add(c(406112, "杀", Suit.CLUB, 6));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_mizhao7",
                List.of(at(e, 1).getSeatId(), at(e, 2).getSeatId()), List.of()));
        assertEquals(1, mark(e, B2P07Support.key(605) + "given"));
        assertTrue(o.getHand().isEmpty(), "密诏交出所有手牌");
    }

    @Test
    void caoJieShouXiBlocksShaWhenCannotPay() {
        GameEngine e = scene(407, 40701L);
        Player o = me(e);
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGET_SELECTED, at(e, 1), o,
                c(407100, "杀", Suit.SPADE, 9), Phase.PLAY);
        assertTrue(ctx.getBoolean("prohibited"), "无法弃声明牌则杀无效");
        assertEquals(1, mark(e, B2P07Support.key(782) + "block"));
    }

    @Test
    void caoJieHuiMinDrawsByNeedyCount() {
        GameEngine e = scene(407, 40702L);
        Player o = me(e);
        at(e, 1).setHp(1);
        int expected = 0;
        for (Player p : B2P07Support.aliveAll(e.getState())) {
            if (p.getHand().size() < p.getHp()) {
                expected++;
            }
        }
        int before = o.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(expected >= 1);
        assertEquals(expected, mark(e, B2P07Support.key(783) + "draw"), "惠民按手牌数小于体力值的角色数摸牌");
        assertEquals(before, o.getHand().size(), "惠民摸后等量展示并交给其他角色");
    }

    @Test
    void dongYunBingZhengAdjustsUnequalHand() {
        GameEngine e = scene(408, 40801L);
        Player o = me(e), t = at(e, 1);
        script(e, o.getSeatId(), map("b2p7_bingzheng_target", seats(List.of(t.getSeatId()))));
        int before = t.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertNotEquals(before, t.getHand().size(), "秉正令手牌数≠体力值角色弃1或摸1");
    }

    @Test
    void dongYunSheYanAddsTargetForNormalTrick() {
        GameEngine e = scene(408, 40802L);
        Player o = me(e);
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGET_SELECTED, at(e, 1), o,
                c(408100, "过河拆桥", Suit.HEART, 3), Phase.PLAY);
        assertEquals(1, ctx.getNumeric("targetDelta", 0));
        assertEquals(1, mark(e, B2P07Support.key(359) + "add"));
    }

    @Test
    void zhuGeJinHuanShiReplacesJudgeCard() {
        GameEngine e = scene(409, 40901L);
        Player o = me(e);
        Card hand = c(409100, "闪", Suit.HEART, 8);
        o.getHand().add(hand);
        JudgeContext jc = new JudgeContext(o, null, c(409101, "杀", Suit.SPADE, 2), "skill");
        SkillContext ctx = new SkillContext(e, TriggerTiming.JUDGE_REPLACE)
                .setActor(o).setTarget(o).setJudge(jc);
        e.getSkillEngine().emit(TriggerTiming.JUDGE_REPLACE, ctx);
        assertTrue(jc.isReplaced(), "缓释改判生效");
        assertEquals(1, mark(e, B2P07Support.key(501) + "replace"));
    }

    @Test
    void zhuGeJinHongYuanAndMingZheDrawOutsideTurn() {
        GameEngine e = scene(409, 40902L);
        Player o = me(e);
        emit(e, TriggerTiming.PHASE_DRAW_START, o, o, null, Phase.DRAW);
        assertEquals(1, mark(e, B2P07Support.key(502) + "activate"));
        SkillContext buff = new SkillContext(e, TriggerTiming.DRAW_BUFFER).setActor(o).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.DRAW_BUFFER, buff);
        assertTrue(mark(e, B2P07Support.key(502) + "gift") >= 1);
        e.getState().setCurrentPlayerIndex(1);
        e.getSkillEngine().emit(TriggerTiming.CARD_LOST,
                new SkillContext(e, TriggerTiming.CARD_LOST).setActor(o).setTarget(o)
                        .setCards(List.of(c(409110, "闪", Suit.HEART, 4))).setPurpose("discard"));
        assertEquals(1, mark(e, B2P07Support.key(503) + "draw"));
    }
}
