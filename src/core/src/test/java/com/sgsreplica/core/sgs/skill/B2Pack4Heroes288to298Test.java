package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P04TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P04 cid 288–298 逐将单测（法正~高顺，正向+边界/否定）。 */
class B2Pack4Heroes288to298Test {
    @Test
    void enYuanDrawsWhenGainingTwoFromOther() {
        GameEngine e = scene(288, 28801L);
        Player o = me(e), src = at(e, 1);
        int before = src.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_GAINED).setActor(o).setTarget(o)
                .setCards(List.of(c(2801, "杀", Suit.SPADE, 3), c(2802, "闪", Suit.HEART, 4)))
                .setNumeric("bySeatId", src.getSeatId());
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED, ctx);
        assertEquals(before + 1, src.getHand().size(), "获他人两张牌令其摸一");
    }

    @Test
    void enYuanIgnoresSingleGainAndSelfGain() {
        GameEngine e = scene(288, 28802L);
        Player o = me(e), src = at(e, 1);
        int b1 = src.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED, new SkillContext(e, TriggerTiming.CARD_GAINED)
                .setActor(o).setTarget(o).setCards(List.of(c(2803, "杀", Suit.SPADE, 3)))
                .setNumeric("bySeatId", src.getSeatId()));
        assertEquals(b1, src.getHand().size(), "仅一张不触发");
        e.getSkillEngine().emit(TriggerTiming.CARD_GAINED, new SkillContext(e, TriggerTiming.CARD_GAINED)
                .setActor(o).setTarget(o)
                .setCards(List.of(c(2804, "杀", Suit.SPADE, 3), c(2805, "闪", Suit.HEART, 4)))
                .setNumeric("bySeatId", o.getSeatId()));
        assertEquals(b1, src.getHand().size(), "自己获得不触发");
    }

    @Test
    void enYuanDamageSourceGivesOrLosesHp() {
        GameEngine e = scene(288, 28803L);
        Player o = me(e), src = at(e, 1);
        script(e, src.getSeatId(), map("b2p4_enyuan", act("lose")));
        int hp0 = src.getHp(), h0 = o.getHand().size();
        e.dealDamage(o, src, 1, "normal", c(2806, "杀", Suit.SPADE, 5));
        assertEquals(hp0 - 1, src.getHp(), "来源失去1体力");
        assertEquals(h0, o.getHand().size());
    }

    @Test
    void xuanHuoSkipsDrawAndTakesTwoWhenNoSha() {
        GameEngine e = scene(288, 28804L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(2811, "闪", Suit.CLUB, 2));
        t.getHand().add(c(2812, "桃", Suit.HEART, 3));
        script(e, t.getSeatId(), map("b2p4_xh_sha", act("no")));
        int oh0 = o.getHand().size();
        SkillContext ctx = emit(e, TriggerTiming.PHASE_DRAW_START, o, o, null, Phase.DRAW);
        assertTrue(ctx.getBoolean("skipDraw"), "改为眩惑不普通摸牌");
        assertEquals(2, t.getHand().size(), "目标摸2出杀后仍2牌（未消耗）");
        assertTrue(oh0 + 2 <= o.getHand().size(), "未出杀则法正获其两张牌");
    }

    @Test
    void sanYaoDealsOneAndOnceOnly() {
        GameEngine e = scene(289, 28901L);
        Player o = me(e), t = at(e, 2);
        int maxHp = Integer.MIN_VALUE;
        for (Player p : e.getState().getSeats()) {
            maxHp = Math.max(maxHp, p.getHp());
        }
        Player top = null;
        for (Player p : e.getState().getSeats()) {
            if (p.getHp() == maxHp) {
                top = p;
                break;
            }
        }
        Card cost = c(2821, "过河拆桥", Suit.CLUB, 9);
        o.getHand().add(cost);
        script(e, o.getSeatId(), map("b2p4_sy_target", seats(List.of(top.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_sanyao", List.of(), List.of(cost.getUid())));
        assertEquals(maxHp - 1, top.getHp(), "对体力最多者造成1伤");
        o.getHand().add(c(2822, "闪", Suit.HEART, 3));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_sanyao", List.of(), List.of(2822)),
                "出牌阶段限一次二次被拒");
    }

    @Test
    void zhiManPreventsAndTakesEquip() {
        GameEngine e = scene(289, 28902L);
        Player o = me(e), t = at(e, 1);
        Card weapon = eq(2831, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON);
        wear(e, t, weapon);
        DamageContext d = new DamageContext(t, o, 1, "normal", c(2832, "杀", Suit.SPADE, 7));
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE).setActor(o).setTarget(t)
                .setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertTrue(d.isPrevented(), "制蛮防止伤害");
        assertTrue(t.getEquipment(EquipSlot.WEAPON).isEmpty());
        assertTrue(o.getHand().stream().anyMatch(x -> x.getUid() == 2831), "获得装备牌");
    }

    @Test
    void zhiManNoTargetAreaNoTrigger() {
        GameEngine e = scene(289, 28903L);
        Player o = me(e), t = at(e, 1);
        DamageContext d = new DamageContext(t, o, 1, "normal", null);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE).setActor(o).setTarget(t)
                .setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertFalse(d.isPrevented());
        assertEquals(t.getMaxHp(), t.getHp());
    }

    @Test
    void zhuHaiIgnoresDistanceAfterEnemyDealsDamage() {
        GameEngine e = scene(290, 29001L);
        Player o = me(e), cur = at(e, 2);
        Card sha = c(2841, "杀", Suit.HEART, 8);
        o.getHand().add(sha);
        e.getState().setGlobalMark("tm:b2DmgThisTurn:" + cur.getSeatId(), 1);
        script(e, o.getSeatId(), map("b2p4_zhuhai", uids(2841)));
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        e.getState().setPhase(Phase.END);
        emit(e, TriggerTiming.PHASE_END, cur, cur, null, Phase.END);
        assertTrue(o.getHand().stream().noneMatch(x -> x.getUid() == 2841), "诛害对无距离目标出杀");
    }

    @Test
    void zhuHaiDeclinesWhenNoDamage() {
        GameEngine e = scene(290, 29002L);
        Player o = me(e), cur = at(e, 2);
        Card sha = c(2842, "杀", Suit.HEART, 8);
        o.getHand().add(sha);
        e.getState().setCurrentPlayerIndex(e.getState().getSeats().indexOf(cur));
        e.getState().setPhase(Phase.END);
        emit(e, TriggerTiming.PHASE_END, cur, cur, null, Phase.END);
        assertTrue(o.getHand().stream().anyMatch(x -> x.getUid() == 2842), "未造成伤害不出杀");
    }

    @Test
    void qianXinAwakensOnceAndGrantsJianYan() {
        GameEngine e = scene(290, 29003L);
        Player o = me(e), t = at(e, 1);
        o.setHp(o.getMaxHp() - 1);
        int max0 = o.getMaxHp();
        e.dealDamage(t, o, 1, "normal", c(2843, "杀", Suit.SPADE, 9));
        assertEquals(max0 - 1, o.getMaxHp(), "觉醒减1体力上限");
        assertTrue(o.getActiveGeneralSkillIds().contains(1464), "获得荐言");
        o.setHp(o.getMaxHp() - 1);
        e.dealDamage(t, o, 1, "normal", c(2844, "杀", Suit.SPADE, 10));
        assertEquals(max0 - 1, o.getMaxHp(), "觉醒仅一次");
    }

    @Test
    void ganLuSwapsEquipWithinLostHp() {
        GameEngine e = scene(291, 29101L);
        Player o = me(e), a = at(e, 1), b = at(e, 2);
        o.setHp(o.getMaxHp() - 1);
        Card wa = eq(2851, "八卦阵", Suit.CLUB, 2, EquipSlot.ARMOR);
        Card wb = eq(2852, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON);
        wear(e, a, wa);
        wear(e, b, wb);
        script(e, o.getSeatId(), map("b2p4_ganlu_pair", seats(List.of(a.getSeatId(), b.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_ganlu", List.of(), List.of()));
        assertTrue(a.getEquipment(EquipSlot.WEAPON).isPresent(), "甘露交换装备");
        assertTrue(b.getEquipment(EquipSlot.ARMOR).isPresent());
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_ganlu", List.of(), List.of()),
                "出牌阶段限一次");
    }

    @Test
    void ganLuRejectsGapBeyondLostHp() {
        GameEngine e = scene(291, 29102L);
        Player o = me(e), a = at(e, 1), b = at(e, 2);
        wear(e, a, eq(2853, "八卦阵", Suit.CLUB, 2, EquipSlot.ARMOR));
        wear(e, b, eq(2854, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON));
        wear(e, b, eq(2855, "的卢", Suit.HEART, 5, EquipSlot.HORSE_PLUS));
        script(e, o.getSeatId(), map("b2p4_ganlu_pair", seats(List.of(a.getSeatId(), b.getSeatId()))));
        e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_ganlu", List.of(), List.of());
        assertTrue(a.getEquipment(EquipSlot.ARMOR).isPresent(), "X=0 时装备数差 1 不可交换");
        assertTrue(b.getEquipment(EquipSlot.WEAPON).isPresent());
    }

    @Test
    void buYiSavesWithNonBasicDiscard() {
        GameEngine e = scene(291, 29103L);
        Player o = me(e), v = at(e, 1);
        v.setHp(0);
        Card trick = c(2856, "过河拆桥", Suit.CLUB, 3);
        v.getHand().add(trick);
        script(e, o.getSeatId(), map("b2p4_by_show", uids(trick.getUid())));
        emit(e, TriggerTiming.DYING, o, v, null, null);
        assertEquals(1, v.getHp(), "补益回1");
        assertTrue(v.getHand().isEmpty(), "展示的非基本牌被弃置");
    }

    @Test
    void buYiDeclinesBasicCard() {
        GameEngine e = scene(291, 29104L);
        Player o = me(e), v = at(e, 1);
        v.setHp(0);
        Card basic = c(2857, "杀", Suit.SPADE, 3);
        v.getHand().add(basic);
        script(e, o.getSeatId(), map("b2p4_by_show", uids(basic.getUid())));
        emit(e, TriggerTiming.DYING, o, v, null, null);
        assertEquals(0, v.getHp(), "基本牌不救");
        assertTrue(v.getHand().contains(basic));
    }

    @Test
    void xuanFengDiscardsTwoAfterTwoHandDiscards() {
        GameEngine e = scene(292, 29201L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(2861, "杀", Suit.SPADE, 3));
        t.getHand().add(c(2862, "闪", Suit.HEART, 4));
        e.getState().addGlobalMark("tm:b2Xf4Disc:" + o.getSeatId(), 2);
        script(e, o.getSeatId(), map("b2p4_xf_seats", seats(List.of(t.getSeatId()))));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.DISCARD);
        assertTrue(t.getHand().isEmpty(), "旋风弃_other两张");
    }

    @Test
    void xuanFengRequiresTwoDiscards() {
        GameEngine e = scene(292, 29202L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(2863, "杀", Suit.SPADE, 3));
        e.getState().addGlobalMark("tm:b2Xf4Disc:" + o.getSeatId(), 1);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.DISCARD);
        assertFalse(t.getHand().isEmpty(), "仅弃1牌不触发");
    }

    @Test
    void poJunMovesOutAndReturnsAtEnd() {
        GameEngine e = scene(293, 29301L);
        Player o = me(e), t = at(e, 1);
        Card targetCard = c(2871, "闪", Suit.HEART, 4);
        t.getHand().add(targetCard);
        script(e, o.getSeatId(), map("b2p4_pj_pick", uids(targetCard.getUid())));
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, o, t,
                c(2872, "杀", Suit.SPADE, 8), Phase.PLAY);
        assertTrue(t.getHand().isEmpty());
        assertTrue(o.getOutsideCardsForSkill(414).stream().anyMatch(x -> x.getUid() == 2871));
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.END);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertTrue(t.getHand().stream().anyMatch(x -> x.getUid() == 2871), "结束阶段归还");
        assertTrue(o.getOutsideCardsForSkill(414).isEmpty());
    }

    @Test
    void luoYingTakesClubFromDiscard() {
        GameEngine e = scene(294, 29401L);
        Player o = me(e), other = at(e, 1);
        Card club = c(2881, "过河拆桥", Suit.CLUB, 6);
        e.getState().getDiscardPile().add(club);
        emit(e, TriggerTiming.CARD_TO_DISCARD, other, other, club, Phase.PLAY);
        assertTrue(o.getHand().stream().anyMatch(x -> x.getUid() == 2881), "落英获得梅花牌");
    }

    @Test
    void luoYingIgnoresNonClub() {
        GameEngine e = scene(294, 29402L);
        Player o = me(e), other = at(e, 1);
        Card spade = c(2882, "过河拆桥", Suit.SPADE, 6);
        e.getState().getDiscardPile().add(spade);
        emit(e, TriggerTiming.CARD_TO_DISCARD, other, other, spade, Phase.PLAY);
        assertTrue(o.getHand().isEmpty(), "非梅花不获得");
    }

    @Test
    void jiuShiFlipsAndGrantsExtraSha() {
        GameEngine e = scene(294, 29403L);
        Player o = me(e);
        assertFalse(o.isFaceDown());
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertTrue(o.isFaceDown(), "酒诗翻面视为用酒");
        assertTrue(e.getState().getGlobalMark("es:" + o.getSeatId()) >= 1);
    }

    @Test
    void jueQingTurnsDamageIntoHpLoss() {
        GameEngine e = scene(295, 29501L);
        Player o = me(e), v = at(e, 1);
        int hp0 = v.getHp();
        e.dealDamage(v, o, 2, "normal", c(2891, "杀", Suit.SPADE, 9));
        assertEquals(hp0 - 2, v.getHp(), "绝情视为失去体力");
    }

    @Test
    void zhenJunDiscardsOverflowAndDrawsEqual() {
        GameEngine e = scene(296, 29601L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(2901, "杀", Suit.SPADE, 3));
        t.getHand().add(c(2902, "闪", Suit.HEART, 4));
        t.getHand().add(c(2903, "桃", Suit.HEART, 5));
        t.setHp(1);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p4_zj_opt", act("draw")));
        int disc0 = e.getState().getDiscardPile().size();
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(disc0 + 2, e.getState().getDiscardPile().size(), "镇军弃置溢出2张牌");
        assertEquals(3, t.getHand().size(), "选项2摸等量牌，手牌数净不变");
    }

    @Test
    void zhenJunNoOverflowNoTrigger() {
        GameEngine e = scene(296, 29602L);
        Player o = me(e), t = at(e, 1);
        for (Player p : e.getState().getSeats()) {
            assertTrue(p.getHand().size() <= p.getHp());
        }
        int totalBefore = 0;
        for (Player p : e.getState().getSeats()) {
            totalBefore += p.getHand().size();
        }
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        int totalAfter = 0;
        for (Player p : e.getState().getSeats()) {
            totalAfter += p.getHand().size();
        }
        assertEquals(totalBefore, totalAfter, "无人手牌超体力不触发");
    }

    @Test
    void mingCeGivesAndTargetDrawsWhenDeclines() {
        GameEngine e = scene(297, 29701L);
        Player o = me(e), t = at(e, 1);
        Card give = c(2911, "杀", Suit.SPADE, 7);
        o.getHand().add(give);
        script(e, o.getSeatId(), map("b2p4_mc_target", seats(List.of(t.getSeatId()))));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p4_mc_opt", act("draw")));
        int t0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_mingce", List.of(), List.of(give.getUid())));
        assertTrue(t.getHand().stream().anyMatch(x -> x.getUid() == 2911), "明策交出杀");
        assertTrue(t.getHand().size() >= t0 + 2, "无合法目标时摸一");
    }

    @Test
    void xianZhenWinIgnoresDistance() {
        GameEngine e = scene(298, 29801L);
        Player o = me(e), t = at(e, 2);
        o.getHand().add(c(2921, "杀", Suit.HEART, 13));
        t.getHand().add(c(2922, "闪", Suit.CLUB, 2));
        script(e, o.getSeatId(), map("b2p4_xz_target", seats(List.of(t.getSeatId())),
                "b2p4_xz_om", uids(2921)));
        script(e, t.getSeatId(), map("b2p4_xz_tm", uids(2922)));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xianzhen", List.of(), List.of()));
        assertEquals(t.getSeatId(), e.getState().getGlobalMark("tm:b2XianzhenTarget:" + o.getSeatId()),
                "拼点赢获无距离标记");
    }

    @Test
    void jinJiuMarksLockedFlag() {
        GameEngine e = scene(298, 29802L);
        Player o = me(e);
        SkillContext ctx = emit(e, TriggerTiming.CARD_LIMIT, o, o,
                c(2923, "酒", Suit.SPADE, 3), Phase.PLAY);
        assertTrue(ctx.getBoolean("b2JinJiu"), "禁酒标记生效");
    }
}
