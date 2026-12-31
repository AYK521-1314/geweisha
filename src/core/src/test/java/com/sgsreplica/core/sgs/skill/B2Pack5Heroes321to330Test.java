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

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P05 cid 321–330 逐将单测（曹真~沮授，正向+边界/否定）。 */
class B2Pack5Heroes321to330Test {
    @Test
    void fenLiSkipsDrawWhenHandMax() {
        GameEngine e = scene(328, 32801L);
        Player o = me(e);
        for (int i = 0; i < 6; i++) {
            o.getHand().add(c(32810 + i, "杀", Suit.SPADE, 3 + i));
        }
        SkillContext ctx = new SkillContext(e, TriggerTiming.PHASE_START).setActor(o).setTarget(o)
                .setPhase(Phase.DRAW);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, ctx);
        assertTrue(ctx.getBoolean("skipPhase"), "手牌最多可跳摸牌");
    }

    @Test
    void fenLiSkipsPlayWhenHpMax() {
        GameEngine e = scene(328, 32802L);
        Player o = me(e);
        for (Player p : e.getState().getSeats()) {
            p.setHp(Math.min(p.getHp(), 4));
        }
        SkillContext ctx = new SkillContext(e, TriggerTiming.PHASE_START).setActor(o).setTarget(o)
                .setPhase(Phase.PLAY);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, ctx);
        assertTrue(ctx.getBoolean("skipPhase"), "体力最多可跳出牌");
    }

    @Test
    void pingKouDamagesUpToSkippedCount() {
        GameEngine e = scene(328, 32803L);
        Player o = me(e);
        e.getState().addGlobalMark(B2P05Support.key(396) + "skip:" + o.getSeatId(), 2);
        List<Integer> hp0 = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            hp0.add(p.getHp());
        }
        emit(e, TriggerTiming.TURN_END, o, o, null, Phase.END);
        int hit = 0;
        for (int i = 1; i < hp0.size(); i++) {
            if (at(e, i).getHp() < hp0.get(i)) {
                hit++;
            }
        }
        assertEquals(2, hit, "跳过2阶段则对2人各伤1");
    }

    @Test
    void siDiForbidsSameColorAndVirtualShaIfNoSha() {
        GameEngine e = scene(321, 32101L);
        Player o = me(e), cur = at(e, 1);
        wear(e, o, eq(3211, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        o.getHand().add(c(3212, "过河拆桥", Suit.SPADE, 8));
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        emit(e, TriggerTiming.PHASE_START, o, cur, null, Phase.PLAY);
        assertEquals(2, e.getState().getGlobalMark("tm:b2SidiColor:" + cur.getSeatId()), "禁黑色牌");
        int hp0 = cur.getHp();
        emit(e, TriggerTiming.PHASE_END, o, cur, null, Phase.PLAY);
        assertEquals(hp0 - 1, cur.getHp(), "阶段末未用杀视为你对其使用杀");
    }

    @Test
    void shenDuanConvertsBlackBasicToBingLiang() {
        GameEngine e = scene(322, 32201L);
        Player o = me(e), t = at(e, 1);
        Card black = c(3221, "杀", Suit.SPADE, 7);
        o.getHand().add(black);
        B2P05Support.discard(e, o, black, "test_discard");
        assertTrue(t.getJudgeArea().stream().anyMatch(x -> x.getName().equals("兵粮寸断")),
                "478 慎断当兵粮寸断使用");
    }

    @Test
    void yongLueDiscardsJudgeAndDrawsWhenNoDamage() {
        GameEngine e = scene(322, 32202L);
        Player o = me(e), cur = at(e, 1);
        Card j = c(3222, "乐不思蜀", Suit.HEART, 3);
        cur.getJudgeArea().add(j);
        cur.getHand().add(c(3223, "闪", Suit.CLUB, 4));
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.JUDGE);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_START, o, cur, null, Phase.JUDGE);
        assertTrue(cur.getJudgeArea().isEmpty(), "弃其判定区1牌");
        assertEquals(h0 + 1, o.getHand().size(), "杀未造成伤害则摸1");
    }

    @Test
    void pinDiDrawsXAndChainsSelfWhenTargetHurt() {
        GameEngine e = scene(323, 32301L);
        Player o = me(e), t = at(e, 1);
        Card cost = c(3231, "杀", Suit.SPADE, 8);
        o.getHand().add(cost);
        t.setHp(t.getHp() - 1);
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p5_pd_opt", act("draw")));
        int h0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_pindi5",
                List.of(t.getSeatId()), List.of(cost.getUid())));
        assertEquals(h0 + 1, t.getHand().size(), "X=1 摸1");
        assertTrue(o.isChained(), "目标受伤须横置自身");
    }

    @Test
    void pinDiRejectsSameCardTypeSecondUse() {
        GameEngine e = scene(323, 32302L);
        Player o = me(e), t = at(e, 1);
        o.getHand().addAll(List.of(c(3232, "杀", Suit.SPADE, 8), c(3233, "火杀", Suit.CLUB, 9)));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_pindi5",
                List.of(t.getSeatId()), List.of(3232)));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_pindi5",
                List.of(at(e, 2).getSeatId()), List.of(3233)), "不能弃相同类型牌");
    }

    @Test
    void faEnReusedFromP04DrawsOnChain() {
        GameEngine e = scene(323, 32303L);
        Player o = me(e), t = at(e, 1);
        int h0 = t.getHand().size();
        t.setFaceDown(true);
        e.flipPlayer(t, "test_flip_up");
        assertEquals(h0 + 1, t.getHand().size(), "481 法恩复用");
    }

    @Test
    void benXiReducesDistanceAfterPlayingCards() {
        GameEngine e = scene(324, 32401L);
        Player o = me(e), t = at(e, 2);
        int d0 = com.sgsreplica.core.sgs.rule.DistanceRules.getDistance(e.getState(), o, t);
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, o, c(3241, "杀", Suit.SPADE, 8), Phase.PLAY);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DISTANCE_CALC).setActor(o).setTarget(t);
        e.getSkillEngine().emit(TriggerTiming.DISTANCE_CALC, ctx);
        assertEquals(-1, ctx.getNumeric("distance", 0), "用1牌距离-1");
        assertTrue(d0 >= 2);
    }

    @Test
    void benXiIgnoresArmorWhenAllDistOne() {
        GameEngine e = scene(324, 32402L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(3242, "杀", Suit.SPADE, 8));
        Card dmgCard = c(3243, "杀", Suit.SPADE, 8);
        e.getState().setGlobalMark(B2P05Support.key(482) + "used:" + o.getSeatId(), 1);
        DamageContext d = new DamageContext(t, o, 1, "normal", dmgCard);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE).setActor(o).setTarget(t)
                .setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertTrue(d.isIgnoreArmor(), "与所有角色距离1时无视防具");
    }

    @Test
    void zhongYongGivesRedShaAndAllowsFollowUpSha() {
        GameEngine e = scene(325, 32501L);
        Player o = me(e), t = at(e, 1), receiver = at(e, 2);
        Card sha = c(3251, "杀", Suit.HEART, 8);
        o.getHand().add(sha);
        script(e, o.getSeatId(), map("b2p5_zy_receiver", seats(List.of(receiver.getSeatId()))));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_SETTLED).setActor(o).setTarget(t)
                .setCard(sha);
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, ctx);
        assertTrue(receiver.getHand().stream().anyMatch(x -> x.getUid() == 3251), "红杀交给第三人");
    }

    @Test
    void xianTuCostsHpIfTargetDoesNotKill() {
        GameEngine e = scene(326, 32601L);
        Player o = me(e), cur = at(e, 1);
        o.getHand().addAll(List.of(c(3261, "杀", Suit.SPADE, 8), c(3262, "闪", Suit.HEART, 4)));
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        int oh0 = o.getHand().size(), th0 = cur.getHand().size(), hp0 = o.getHp();
        emit(e, TriggerTiming.PHASE_START, o, cur, null, Phase.PLAY);
        assertEquals(oh0, o.getHand().size(), "摸2再交2，手牌净不变");
        assertEquals(th0 + 2, cur.getHand().size(), "目标得两张");
        emit(e, TriggerTiming.PHASE_END, o, cur, null, Phase.PLAY);
        assertEquals(hp0 - 1, o.getHp(), "目标未杀人则失去1体力");
    }

    @Test
    void qiangZhiReusedFromP04() {
        GameEngine e = scene(326, 32602L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(3263, "杀", Suit.SPADE, 8));
        int h0 = o.getHand().size();
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        emit(e, TriggerTiming.PHASE_START, o, t, null, Phase.PLAY);
        assertTrue(o.getHand().size() >= h0, "484 强识复用");
    }

    @Test
    void zenHuiAddsExtraTargetAndGivesCard() {
        GameEngine e = scene(327, 32701L);
        Player o = me(e), t = at(e, 1), helper = at(e, 2);
        helper.getHand().add(c(3271, "闪", Suit.HEART, 4));
        script(e, helper.getSeatId(), map("sn_opt:b2p2_b2p5_zh_opt", act("give")));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(o)
                .setTarget(t).setCard(c(3272, "杀", Suit.SPADE, 8))
                .setTargetSeatIds(new ArrayList<>(List.of(t.getSeatId())));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        @SuppressWarnings("unchecked")
        List<Integer> ts = (List<Integer>) ctx.get("b2TargetSeatOverride");
        assertNotNull(ts);
        assertTrue(ts.contains(helper.getSeatId()), "谮毁使他人成额外目标");
    }

    @Test
    void jiaoJinReducesMaleDamageByDiscardingEquip() {
        GameEngine e = scene(327, 32702L);
        Player o = me(e), src = at(e, 1);
        wear(e, o, eq(3273, "八卦阵", Suit.HEART, 3, EquipSlot.ARMOR));
        int hp0 = o.getHp();
        e.dealDamage(o, src, 1, "normal", null);
        assertEquals(hp0, o.getHp(), "弃装备令男性伤害-1");
        assertTrue(o.getEquipment(EquipSlot.ARMOR).isEmpty());
    }

    @Test
    void shenXingDiscardsTwoAndDrawsOne() {
        GameEngine e = scene(329, 32901L);
        Player o = me(e);
        Card a = c(3291, "杀", Suit.SPADE, 3), b = c(3292, "闪", Suit.HEART, 4);
        o.getHand().addAll(List.of(a, b));
        int h0 = o.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_shenxing5", List.of(),
                List.of(a.getUid(), b.getUid())));
        assertEquals(h0 - 1, o.getHand().size(), "弃2摸1净-1");
    }

    @Test
    void bingYiDrawsForAllWhenSameColor() {
        GameEngine e = scene(329, 32902L);
        Player o = me(e);
        o.getHand().addAll(List.of(c(3293, "杀", Suit.SPADE, 3), c(3294, "火杀", Suit.CLUB, 4)));
        List<Integer> before = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            before.add(p.getHand().size());
        }
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        int gained = 0;
        for (int i = 0; i < before.size(); i++) {
            gained += e.getState().getSeats().get(i).getHand().size() - before.get(i);
        }
        assertTrue(gained >= 1, "同色秉壹令角色摸牌");
    }

    @Test
    void jianYingDrawsOnSameSuit() {
        GameEngine e = scene(330, 33001L);
        Player o = me(e);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, o, c(3301, "杀", Suit.SPADE, 3), Phase.PLAY);
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, o, c(3302, "闪", Suit.SPADE, 9), Phase.PLAY);
        assertEquals(h0 + 1, o.getHand().size(), "同花色渐营摸1");
    }

    @Test
    void shiBeiFirstDamageHealsSecondLoses() {
        GameEngine e = scene(330, 33002L);
        Player o = me(e), src = at(e, 1);
        o.setHp(2);
        e.dealDamage(o, src, 1, "normal", null);
        assertEquals(2, o.getHp(), "第1次受伤回复1");
        e.dealDamage(o, src, 1, "normal", null);
        assertEquals(0, o.getHp(), "第2次受伤失去1体力");
    }
}
