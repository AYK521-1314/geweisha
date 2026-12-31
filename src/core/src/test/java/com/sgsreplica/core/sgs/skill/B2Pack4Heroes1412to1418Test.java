package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P04TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P04 cid 1412–1418 逐将单测（界张松~界曹节，正向+边界/否定）。 */
class B2Pack4Heroes1412to1418Test {
    @Test
    void qiangZhiDrawsWhenSameTypeUsed() {
        GameEngine e = scene(1412, 14121L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(4201, "杀", Suit.SPADE, 8));
        script(e, o.getSeatId(), map("b2p4_qz_target", seats(List.of(t.getSeatId())),
                "b2p4_qz_show", uids(4201)));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        int h0 = o.getHand().size();
        SkillContext use = emit(e, TriggerTiming.B2_CARD_USE_OR_PLAY, o, t,
                c(4202, "杀", Suit.HEART, 9), Phase.PLAY);
        assertEquals(h0 + 1, o.getHand().size(), "同类别用牌摸1");
    }

    @Test
    void xianTuGivesTwoAndPaysHpIfNoDamage() {
        GameEngine e = scene(1412, 14122L);
        Player o = me(e), cur = at(e, 1);
        o.getHand().add(c(4211, "杀", Suit.SPADE, 8));
        o.getHand().add(c(4212, "闪", Suit.HEART, 2));
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        e.getState().setPhase(Phase.PLAY);
        int hp0 = o.getHp();
        emit(e, TriggerTiming.PHASE_START, cur, cur, null, Phase.PLAY);
        assertTrue(cur.getHand().size() >= 2, "献图交两张牌");
        emit(e, TriggerTiming.PHASE_END, cur, cur, null, Phase.PLAY);
        assertEquals(hp0 - 1, o.getHp(), "目标未造成伤害则献图者失1体力");
    }

    @Test
    void gongAoIncreasesMaxHpOnFirstDying() {
        GameEngine e = scene(1413, 14131L);
        Player o = me(e), t = at(e, 1);
        t.setHp(0);
        int max0 = o.getMaxHp();
        emit(e, TriggerTiming.DYING, o, t, null, null);
        assertEquals(max0 + 1, o.getMaxHp(), "功獒首次濒死+1上限");
        emit(e, TriggerTiming.DYING, o, t, null, null);
        assertEquals(max0 + 1, o.getMaxHp(), "同一角色第二次不重复");
    }

    @Test
    void juYiAwakensAndGrantsBengHuaiWeiZhong() {
        GameEngine e = scene(1413, 14132L);
        Player o = me(e);
        e.modifyMaxHp(o, 3, "test_juyi");
        o.setHp(o.getMaxHp() - 1);
        e.getState().setPhase(Phase.PREPARE);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertTrue(o.getActiveGeneralSkillIds().contains(111), "获得崩坏");
        assertTrue(o.getActiveGeneralSkillIds().contains(2715), "获得威重");
    }

    @Test
    void weiZhongDrawsTwoWhenMaxHpChanged() {
        GameEngine e = scene(1413, 14133L);
        Player o = me(e);
        e.getSkillEngine().grantGeneralSkill(o.getSeatId(), 2715);
        e.getState().setGlobalMark("tm:b2Wz4LastMax:" + o.getSeatId(), o.getMaxHp() - 1);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(h0 + 2, o.getHand().size(), "威重上限变化摸2");
    }

    @Test
    void chengXiangTakesCardsUpTo13AndRestores() {
        GameEngine e = scene(1414, 14141L);
        Player o = me(e), src = at(e, 1);
        putTop(e, c(4221, "杀", Suit.SPADE, 6), c(4222, "闪", Suit.HEART, 7),
                c(4223, "桃", Suit.CLUB, 9), c(4224, "过河拆桥", Suit.DIAMOND, 10));
        o.setFaceDown(true);
        DamageContext d = new DamageContext(o, src, 1, "normal", null);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER).setActor(o).setTarget(o).setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 4221), "获得点数和<=13的牌");
        assertTrue(o.getHand().stream().anyMatch(c -> c.getUid() == 4222));
        assertFalse(o.isFaceDown(), "点数和13复原武将牌");
    }

    @Test
    void renXinPreventsDamageOnHpOne() {
        GameEngine e = scene(1414, 14142L);
        Player o = me(e), v = at(e, 1), src = at(e, 2);
        v.setHp(1);
        wear(e, o, eq(4231, "八卦阵", Suit.CLUB, 2, EquipSlot.ARMOR));
        DamageContext d = new DamageContext(v, src, 1, "normal", null);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE).setActor(o).setTarget(v)
                .setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertTrue(d.isPrevented(), "仁心防止伤害");
        assertTrue(o.isFaceDown(), "翻面");
        assertTrue(o.getEquipment(EquipSlot.ARMOR).isEmpty(), "弃置装备");
    }

    @Test
    void huiTuoJudgesRedHeals() {
        GameEngine e = scene(1415, 14151L);
        Player o = me(e), src = at(e, 1);
        o.setHp(o.getMaxHp() - 2);
        putTop(e, c(4241, "杀", Suit.HEART, 8));
        DamageContext d = new DamageContext(o, src, 1, "normal", null);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER).setActor(o).setTarget(o).setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(o.getMaxHp() - 1, o.getHp(), "判红回复1");
    }

    @Test
    void mingJianGivesAllHandAndMarksNextTurn() {
        GameEngine e = scene(1415, 14152L);
        Player o = me(e), t = at(e, 1);
        Card c1 = c(4251, "杀", Suit.SPADE, 8), c2 = c(4252, "闪", Suit.HEART, 2);
        o.getHand().add(c1);
        o.getHand().add(c2);
        script(e, o.getSeatId(), map("b2p4_mj_target", seats(List.of(t.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_mingjian", List.of(), List.of()));
        assertTrue(o.getHand().isEmpty(), "交出所有手牌");
        assertTrue(t.getHand().contains(c1) && t.getHand().contains(c2));
        assertEquals(1, e.getState().getGlobalMark("tm:b2Mj4Next:" + t.getSeatId()));
    }

    @Test
    void xingShuaiLimitedAndLordOnly() {
        GameEngine e = scene(1415, 14153L);
        Player o = me(e);
        o.setIdentity(com.sgsreplica.core.sgs.model.Identity.LORD);
        o.getActiveGeneralSkillIds().add(732);
        e.getSkillEngine().syncGeneralSkills(e.getState());
        o.setHp(0);
        emit(e, TriggerTiming.DYING, o, o, null, null);
        assertTrue(B2P04Support.limitedUsed(e.getState(), o.getSeatId(), 732), "兴衰限定标记");
        o.setHp(0);
        int before = o.getHp();
        emit(e, TriggerTiming.DYING, o, o, null, null);
        assertEquals(before, o.getHp(), "限定技二次被拒");
    }

    @Test
    void huoMoUsesBlackCardAsVirtualSha() {
        GameEngine e = scene(1416, 14161L);
        Player o = me(e), t = at(e, 1);
        Card black = c(4261, "过河拆桥", Suit.CLUB, 5);
        o.getHand().add(black);
        script(e, o.getSeatId(), map("b2p4_hm_target", seats(List.of(t.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_huomo", List.of(), List.of(black.getUid())));
        assertFalse(o.getHand().contains(black), "黑色非基本牌置于牌堆顶消耗");
        assertTrue(e.getState().getGlobalMark("tm:b2Hm4Used:" + o.getSeatId() + ":sha") > 0);
    }

    @Test
    void zuoDingDrawsTargetOnSpadeWithNoDamage() {
        GameEngine e = scene(1416, 14162L);
        Player o = me(e), actor = at(e, 1), t = at(e, 2);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(actor));
        e.getState().setPhase(Phase.PLAY);
        int t0 = t.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(actor)
                .setTarget(t).setCard(c(4271, "过河拆桥", Suit.SPADE, 5)).setPhase(Phase.PLAY)
                .setTargetSeatIds(new java.util.ArrayList<>(List.of(t.getSeatId())));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(t0 + 1, t.getHand().size(), "佐定目标摸1");
    }

    @Test
    void junXingFlipBranchDrawsEqual() {
        GameEngine e = scene(1417, 14171L);
        Player o = me(e), t = at(e, 1);
        Card c1 = c(4281, "杀", Suit.SPADE, 8), c2 = c(4282, "闪", Suit.CLUB, 3);
        o.getHand().add(c1);
        o.getHand().add(c2);
        script(e, o.getSeatId(), map("b2p4_jx_target", seats(List.of(t.getSeatId()))));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p4_jx_opt", act("flip")));
        int t0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_junxing", List.of(),
                List.of(c1.getUid(), c2.getUid())));
        assertTrue(t.isFaceDown(), "峻刑翻面");
        assertEquals(t0 + 2, t.getHand().size(), "翻面摸等量");
    }

    @Test
    void yuCeHealsWhenSourceDeclines() {
        GameEngine e = scene(1417, 14172L);
        Player o = me(e), src = at(e, 1);
        o.getHand().add(c(4291, "杀", Suit.SPADE, 8));
        o.setHp(o.getMaxHp() - 1);
        DamageContext d = new DamageContext(o, src, 1, "normal", null);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER).setActor(o).setTarget(o).setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(o.getMaxHp(), o.getHp(), "来源无不同类别牌时御策回1");
    }

    @Test
    void shouXiNullifiesShaWhenNoDeclaredCard() {
        GameEngine e = scene(1418, 14181L);
        Player o = me(e), src = at(e, 1);
        Card sha = c(4301, "杀", Suit.SPADE, 8);
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGETING, src, o, sha, Phase.PLAY);
        assertTrue(ctx.getBoolean("targetIneffective"), "守玺声明杀而使用者无杀则无效");
    }

    @Test
    void shouXiAllowsWhenSourceDiscardsDeclaredCard() {
        GameEngine e = scene(1418, 14182L);
        Player o = me(e), src = at(e, 1);
        Card sha = c(4302, "杀", Suit.SPADE, 8);
        src.getHand().add(sha);
        SkillContext ctx = emit(e, TriggerTiming.CARD_TARGETING, src, o, sha, Phase.PLAY);
        assertFalse(ctx.getBoolean("targetIneffective"), "使用者弃声明牌则杀有效");
        assertTrue(src.getHand().isEmpty());
    }

    @Test
    void huiMinDrawsThreeAndDistributesShownCards() {
        GameEngine e = scene(1418, 14183L);
        Player o = me(e), t = at(e, 1);
        t.setHp(t.getMaxHp());
        script(e, o.getSeatId(), map("b2p4_hm_first", seats(List.of(t.getSeatId()))));
        int o0 = o.getHand().size(), t0 = t.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(3, e.getState().getGlobalMark("tm:b2Hm4Shown:" + o.getSeatId()), "惠民展示3张");
        assertTrue(o0 + 3 == o.getHand().size() + 3 || t.getHand().size() > t0,
                "符合条件角色获得展示牌");
    }
}
