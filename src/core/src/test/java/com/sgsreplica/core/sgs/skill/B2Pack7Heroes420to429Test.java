package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.c;
import static com.sgsreplica.core.sgs.skill.B2P07TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P07 cid 420–429 逐将单测（戏志才~SP姜维，正向＋边界/否定）。 */
class B2Pack7Heroes420to429Test {
    @Test
    void xiZhiCaiXianFuBindsAndSyncsDamage() {
        GameEngine e = scene(420, 42001L);
        Player o = me(e), t = at(e, 1);
        emit(e, TriggerTiming.GAME_START, null, null, null, Phase.PREPARE);
        assertEquals(1, mark(e, B2P07Support.key(376) + "bound"));
        int hp = o.getHp();
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(at(e, 2)).setTarget(t).setDamage(new DamageContext(t, at(e, 2), 1, "normal", null)));
        assertEquals(1, mark(e, B2P07Support.key(376) + "syncDamage"));
        assertEquals(hp - 1, o.getHp());
    }

    @Test
    void xiZhiCaiChouCeDrawsOnRedJudge() {
        GameEngine e = scene(420, 42002L);
        Player o = me(e);
        o.setHp(o.getHp() - 1);
        putTop(e, c(420110, "闪", Suit.HEART, 5));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(at(e, 1)).setTarget(o).setDamage(new DamageContext(o, at(e, 1), 1, "normal", null)));
        assertTrue(mark(e, B2P07Support.key(377) + "draw") >= 1);
    }

    @Test
    void guoHuangHouDanXinTriggersAfterDamage() {
        GameEngine e = scene(421, 42101L);
        Player o = me(e);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(at(e, 1)).setTarget(o).setDamage(new DamageContext(o, at(e, 1), 1, "normal", null)));
        assertTrue(mark(e, B2P07Support.key(763) + "draw") + mark(e, B2P07Support.key(763) + "modify") == 1);
    }

    @Test
    void guoHuangHouJiaoZhaoDeclaresAndClearsAtTurnEnd() {
        GameEngine e = scene(421, 42102L);
        Player o = me(e);
        Card hand = c(421100, "闪", Suit.HEART, 4);
        o.getHand().add(hand);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jiaozhao7",
                List.of(at(e, 1).getSeatId()), List.of(hand.getUid())));
        assertEquals(1, mark(e, B2P07Support.key(762) + "declared:" + o.getSeatId()));
        emit(e, TriggerTiming.TURN_END, o, o, null, Phase.PLAY);
        assertEquals(0, mark(e, B2P07Support.key(762) + "declared:" + o.getSeatId()));
    }

    @Test
    void wangCanSanWenDiscardsDuplicateAndDrawsDouble() {
        GameEngine e = scene(422, 42201L);
        Player o = me(e);
        Card duplicate = c(422100, "杀", Suit.SPADE, 4);
        o.getHand().add(duplicate);
        int before = o.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED,
                new SkillContext(e, TriggerTiming.CARD_GAINED).setActor(o).setTarget(o)
                        .setCards(List.of(duplicate)));
        assertTrue(mark(e, B2P07Support.key(805) + "draw") >= 2, "散文摸弃牌数两倍");
        assertTrue(o.getHand().size() >= before - 1);
    }

    @Test
    void wangCanQiAiAndDengLouAreLimited() {
        GameEngine e = scene(422, 42202L);
        Player o = me(e);
        putTop(e, c(422110, "杀", Suit.SPADE, 4), c(422111, "无中生有", Suit.HEART, 8));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(807) + "gain"));
        assertTrue(B2P07Support.limitedUsed(e.getState(), o.getSeatId(), 807), "登楼整局限一次");
        for (Player p : B2P07Support.others(e.getState(), o, false)) {
            p.getHand().add(c(422120 + p.getSeatId(), "杀", Suit.SPADE, 3));
        }
        emit(e, TriggerTiming.DYING, o, o, null, Phase.PLAY);
        assertTrue(mark(e, B2P07Support.key(806) + "taken") >= 1, "七哀令其他角色交牌");
        assertTrue(B2P07Support.limitedUsed(e.getState(), o.getSeatId(), 806), "七哀整局限一次");
    }

    @Test
    void caiYongTongBoSwapsFourSuitBooks() {
        GameEngine e = scene(423, 42301L);
        Player o = me(e);
        o.getHand().add(c(423100, "杀", Suit.SPADE, 3));
        for (Suit suit : List.of(Suit.HEART, Suit.DIAMOND, Suit.SPADE, Suit.CLUB)) {
            B2P07Support.putOutside(o, 795, c(423101 + suit.ordinal(), "书", suit, 5));
        }
        script(e, o.getSeatId(), map("b2p7_tongbo_pick", act("choose_cards")));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.DRAW);
        assertEquals(4, mark(e, B2P07Support.key(796) + "give"), "四花色书全交给其他角色");
    }

    @Test
    void caiYongPiZhuanIsReusedIdenticalFactory() {
        GameEngine e = scene(423, 42302L);
        assertTrue(me(e).getActiveGeneralSkillIds().contains(795), "辟撰 795 精确复用已有工厂");
        assertFalse(B2P07SkillIds.NEW_FACTORIES.contains(795));
    }

    @Test
    void spSunShangXiangLiangZhuGiftsTwoOnRecover() {
        GameEngine e = scene(424, 42401L);
        Player o = me(e), t = at(e, 1);
        script(e, o.getSeatId(), map("sn_opt:b2p2_liangzhu7_opt", act("target")));
        int before = t.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.RECOVER, new SkillContext(e, TriggerTiming.RECOVER)
                .setActor(t).setTarget(t).setNumeric("amount", 1));
        assertEquals(2, mark(e, B2P07Support.key(250) + "gift"));
        assertEquals(before + 2, t.getHand().size());
    }

    @Test
    void spSunShangXiangFanXiangAwakensWhenHelpedWounded() {
        GameEngine e = scene(424, 42402L);
        Player o = me(e), t = at(e, 1);
        t.setHp(1);
        e.getState().setGlobalMark(B2P07Support.key(250) + "helped:" + t.getSeatId(), 1);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(1, mark(e, B2P07Support.key(251) + "awaken:" + o.getSeatId()));
        assertTrue(o.getActiveGeneralSkillIds().contains(41), "获得枭姬");
        assertFalse(o.getActiveGeneralSkillIds().contains(250), "失去良助");
    }

    @Test
    void spXuShuWuYanPreventsTrickDamage() {
        GameEngine e = scene(425, 42501L);
        Player o = me(e), src = at(e, 1);
        Card trick = c(425100, "过河拆桥", Suit.HEART, 3);
        DamageContext d = new DamageContext(o, src, 1, "normal", trick);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setActor(src).setTarget(o).setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertTrue(d.isPrevented());
        assertEquals(1, mark(e, B2P07Support.key(462) + "prevent"));
    }

    @Test
    void spXuShuJuJianDiscardsNonBasicAndGifts() {
        GameEngine e = scene(425, 42502L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(425110, "过河拆桥", Suit.HEART, 3));
        int before = t.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(463) + "used"));
        assertEquals(before + 2, t.getHand().size());
    }

    @Test
    void spPangTongGuoLunSwapsAndDrawsByPoint() {
        GameEngine e = scene(426, 42601L);
        Player o = me(e), t = at(e, 1);
        Card mine = c(426100, "杀", Suit.SPADE, 3);
        Card theirs = c(426101, "闪", Suit.HEART, 9);
        o.getHand().add(mine);
        t.getHand().add(theirs);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_guolun7",
                List.of(t.getSeatId()), List.of(mine.getUid())));
        assertTrue(o.getHand().contains(theirs), "点数小者交换后获得对方牌");
        assertEquals(1, mark(e, B2P07Support.key(808) + "lose"));
    }

    @Test
    void spPangTongSongSangIsLimitedAndGrantsZhanJi() {
        GameEngine e = scene(426, 42602L);
        Player o = me(e);
        emit(e, TriggerTiming.PLAYER_DEATH, null, at(e, 1), null, Phase.PLAY);
        assertTrue(B2P07Support.limitedUsed(e.getState(), o.getSeatId(), 809));
        assertTrue(o.getActiveGeneralSkillIds().contains(810), "获得展骥");
        assertTrue(mark(e, B2P07Support.key(809) + "grow") + mark(e, B2P07Support.key(809) + "heal") == 1);
    }

    @Test
    void spPangDeJueSiDiscardsAndDuels() {
        GameEngine e = scene(427, 42703L);
        Player o = me(e), t = at(e, 1);
        o.setHp(2);
        t.setHp(3);
        Card sha = c(426120, "杀", Suit.SPADE, 5);
        o.getHand().add(sha);
        t.getHand().add(c(426121, "闪", Suit.HEART, 4));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_juesi7",
                List.of(t.getSeatId()), List.of(sha.getUid())));
        assertEquals(1, mark(e, B2P07Support.key(282) + "drop"));
        assertEquals(1, mark(e, B2P07Support.key(282) + "duel"));
    }

    @Test
    void spPangDeMaShuIsReusedIdenticalFactory() {
        GameEngine e = scene(427, 42702L);
        assertTrue(me(e).getActiveGeneralSkillIds().contains(70), "马术 70 精确复用已有工厂");
        assertFalse(B2P07SkillIds.NEW_FACTORIES.contains(70));
    }

    @Test
    void spCaiWenJiChenQingPeachOnFourSuits() {
        GameEngine e = scene(428, 42801L);
        Player o = me(e), dying = at(e, 1), helper = at(e, 2);
        dying.setHp(1);
        putTop(e, c(428100, "杀", Suit.SPADE, 4), c(428101, "桃", Suit.HEART, 5),
                c(428102, "顺手牵羊", Suit.DIAMOND, 6), c(428103, "过河拆桥", Suit.CLUB, 7));
        script(e, o.getSeatId(), map("b2p7_chenqing_target", seats(List.of(helper.getSeatId()))));
        e.getSkillEngine().emit(TriggerTiming.DYING,
                new SkillContext(e, TriggerTiming.DYING).setActor(dying).setTarget(dying));
        assertEquals(4, mark(e, B2P07Support.key(264) + "distinct"));
        assertEquals(1, mark(e, B2P07Support.key(264) + "peach"));
    }

    @Test
    void spCaiWenJiMoShiCastsOnEnd() {
        GameEngine e = scene(428, 42802L);
        Player o = me(e);
        o.getHand().add(c(428110, "杀", Suit.SPADE, 3));
        o.getHand().add(c(428111, "闪", Suit.HEART, 4));
        o.recordTurnUsedCard("basic");
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertTrue(mark(e, B2P07Support.key(265) + "cast") >= 1);
    }

    @Test
    void spJiangWeiKunFenLosesHpAndDrawsTwo() {
        GameEngine e = scene(429, 42901L);
        Player o = me(e);
        o.setHp(3);
        int hand = o.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(2, o.getHp());
        assertEquals(1, mark(e, B2P07Support.key(255) + "lose"));
        assertEquals(hand + 2, o.getHand().size());
    }

    @Test
    void spJiangWeiFengLiangAwakensInDying() {
        GameEngine e = scene(429, 42902L);
        Player o = me(e);
        o.setHp(1);
        emit(e, TriggerTiming.DYING, o, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P07Support.key(257) + "awaken:" + o.getSeatId()));
        assertEquals(2, o.getHp());
        assertTrue(o.getActiveGeneralSkillIds().contains(125), "获得挑衅");
    }
}
