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

/** B2-P05 cid 310–320 逐将单测（曹冲~李儒，正向+边界/否定）。 */
class B2Pack5Heroes310to320Test {
    @Test
    void chengXiangTakesUpToThirteenAndDiscardsRest() {
        GameEngine e = scene(310, 31001L);
        Player o = me(e);
        putTop(e, c(3101, "杀", Suit.SPADE, 5), c(3102, "闪", Suit.HEART, 6),
                c(3103, "桃", Suit.CLUB, 4), c(3104, "酒", Suit.DIAMOND, 13));
        int h0 = o.getHand().size(), d0 = e.getState().getDiscardPile().size();
        e.dealDamage(o, at(e, 1), 1, "normal", null);
        assertEquals(h0 + 2, o.getHand().size(), "5+6+4=15>13，取前两张");
        assertEquals(d0 + 2, e.getState().getDiscardPile().size(), "其余置弃牌堆");
    }

    @Test
    void chengXiangSkipsWhenNotDamaged() {
        GameEngine e = scene(310, 31002L);
        Player o = me(e);
        putTop(e, c(3111, "杀", Suit.SPADE, 5), c(3112, "闪", Suit.HEART, 6),
                c(3113, "桃", Suit.CLUB, 4), c(3114, "酒", Suit.DIAMOND, 3));
        int h0 = o.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(o).setTarget(at(e, 1)).setDamage(new DamageContext(at(e, 1), o, 1, "normal", null)));
        assertEquals(h0, o.getHand().size(), "非本人受伤不触发");
    }

    @Test
    void renXinReusedFromP04PreventsForHpOne() {
        GameEngine e = scene(310, 31003L);
        Player o = me(e), t = at(e, 1);
        wear(e, o, eq(3121, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        t.setHp(1);
        int hp0 = t.getHp();
        e.dealDamage(t, o, 1, "normal", null);
        assertEquals(hp0, t.getHp(), "442 仁心复用 P04 防止伤害");
    }

    @Test
    void jingCeDrawsTwoWhenUsedEnough() {
        GameEngine e = scene(311, 31101L);
        Player o = me(e);
        o.setHp(3);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, o, c(3115, "杀", Suit.SPADE, 3), Phase.PLAY);
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, o, c(3116, "闪", Suit.HEART, 4), Phase.PLAY);
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, o, c(3117, "桃", Suit.CLUB, 5), Phase.PLAY);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(h0 + 2, o.getHand().size(), "3>=当前体力(3) 摸两张");
    }

    @Test
    void jingCeBelowThresholdDoesNotDraw() {
        GameEngine e = scene(311, 31102L);
        Player o = me(e);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, o, c(3118, "杀", Suit.SPADE, 3), Phase.PLAY);
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(h0, o.getHand().size(), "1<4 不摸牌");
    }

    @Test
    void junXingFlipBranchDrawsEqualCards() {
        GameEngine e = scene(312, 31201L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(3122, "杀", Suit.SPADE, 3));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p5_jx_opt", act("flip")));
        int h0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_junxing5",
                List.of(t.getSeatId()), List.of(3122)));
        assertEquals(h0 + 1, t.getHand().size(), "翻面摸等量牌");
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_junxing5",
                List.of(t.getSeatId()), List.of(3122)), "出牌阶段限一次");
    }

    @Test
    void junXingDropBranchRemovesDifferentCategory() {
        GameEngine e = scene(312, 31202L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(3123, "杀", Suit.SPADE, 3));
        t.getHand().add(c(3124, "顺手牵羊", Suit.HEART, 4));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p5_jx_opt", act("drop")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_junxing5",
                List.of(t.getSeatId()), List.of(3123)));
        assertTrue(t.getHand().isEmpty(), "弃置类别不同的手牌");
    }

    @Test
    void yuCeReusedFromP04HealsWhenSourceDeclines() {
        GameEngine e = scene(312, 31203L);
        Player o = me(e), src = at(e, 1);
        o.getHand().add(c(3125, "杀", Suit.SPADE, 3));
        script(e, src.getSeatId(), map("sn_opt:b2p2_b2p4_yc_opt", act("drop")));
        o.setHp(o.getHp() - 1);
        int hp0 = o.getHp();
        e.dealDamage(o, src, 1, "normal", null);
        assertEquals(hp0, o.getHp(), "445 御策复用，来源拒绝弃牌则回复至受伤前");
    }

    @Test
    void longYinGrantsExtraShaAndDrawsOnRed() {
        GameEngine e = scene(313, 31301L);
        Player o = me(e), actor = at(e, 1), victim = at(e, 2);
        o.getHand().add(c(3130, "闪", Suit.CLUB, 2));
        Card redSha = c(3131, "杀", Suit.HEART, 8);
        int limitBefore = e.getSkillEngine().queryShaLimit(actor, redSha, 1);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, actor, victim, redSha, Phase.PLAY);
        assertEquals(limitBefore + 1, e.getSkillEngine().queryShaLimit(actor, redSha, 1), "不计入次数");
        assertEquals(1, o.getHand().size(), "弃1牌并因红杀摸1牌");
    }

    @Test
    void longYinNoDrawOnBlackSha() {
        GameEngine e = scene(313, 31302L);
        Player o = me(e), actor = at(e, 1);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, actor, at(e, 2),
                c(3132, "杀", Suit.SPADE, 8), Phase.PLAY);
        assertEquals(h0, o.getHand().size(), "黑杀不摸牌");
    }

    @Test
    void qiaoShuoWinSetsNextTargetBonus() {
        GameEngine e = scene(314, 31401L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(3141, "杀", Suit.SPADE, 9));
        t.getHand().add(c(3142, "闪", Suit.HEART, 3));
        script(e, o.getSeatId(), map("b2p5_qs_target", seats(List.of(t.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qiaoshuo5", List.of(t.getSeatId()),
                List.of(3141)));
        assertTrue(e.getState().getGlobalMark("tm:b2P5:447:next:" + o.getSeatId()) != 0, "拼点赢设目标偏移");
    }

    @Test
    void qiaoShuoOncePerTurnAndZongShiReused() {
        GameEngine e = scene(314, 31402L);
        Player o = me(e);
        o.getHand().add(c(3143, "杀", Suit.SPADE, 9));
        at(e, 1).getHand().add(c(3144, "闪", Suit.HEART, 3));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qiaoshuo5",
                List.of(at(e, 1).getSeatId()), List.of(3143)));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qiaoshuo5",
                List.of(at(e, 1).getSeatId()), List.of(3143)), "限一次");
        assertTrue(GeneralSkillFactory.supports(448), "448 纵适复用");
    }

    @Test
    void xianSiPutsNiOutsideAndConsumesTwo() {
        GameEngine e = scene(315, 31501L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(3151, "杀", Suit.SPADE, 3));
        at(e, 2).getHand().add(c(3152, "闪", Suit.HEART, 4));
        script(e, o.getSeatId(), map("b2p5_xs_target",
                seats(List.of(t.getSeatId(), at(e, 2).getSeatId()))));
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(2, o.getOutsideCardsForSkill(449).size(), "两张【逆】置于武将牌外");
        emit(e, TriggerTiming.CARD_USE_DECLARED, t, o, c(3153, "杀", Suit.CLUB, 7), Phase.PLAY);
        assertEquals(0, o.getOutsideCardsForSkill(449).size(), "两张【逆】置弃牌堆视为使用杀");
    }

    @Test
    void duoDaoTakesWeaponFromShaSource() {
        GameEngine e = scene(316, 31601L);
        Player o = me(e), src = at(e, 1);
        Card wp = eq(3162, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON);
        wear(e, src, wp);
        o.getHand().add(c(3161, "闪", Suit.HEART, 4));
        e.dealDamage(o, src, 1, "normal", c(3163, "杀", Suit.SPADE, 8));
        assertTrue(o.getHand().stream().anyMatch(x -> x.getUid() == wp.getUid()), "获得来源武器入手牌");
    }

    @Test
    void anJianAddsDamageWhenOutOfVictimRange() {
        GameEngine e = scene(316, 31602L);
        Player o = me(e), t = at(e, 2);
        Card sha = c(3164, "杀", Suit.SPADE, 8);
        int hp0 = t.getHp();
        e.dealDamage(t, o, 1, "normal", sha);
        assertEquals(hp0 - 2, t.getHp(), "不在目标攻击范围内伤害+1");
    }

    @Test
    void zongXuanPutsDiscardedCardOnTop() {
        GameEngine e = scene(317, 31701L);
        Player o = me(e);
        Card cd = c(3171, "杀", Suit.SPADE, 8);
        o.getHand().add(cd);
        B2P05Support.discard(e, o, cd, "test_discard");
        assertTrue(e.getState().getDrawPile().snapshot().stream().anyMatch(x -> x.getUid() == 3171)
                && e.peekDrawPileTop(1).get(0).getUid() == 3171, "纵玄置于牌堆顶");
    }

    @Test
    void zhiYanEquipsAndHealsOnEquipment() {
        GameEngine e = scene(317, 31702L);
        Player o = me(e), t = at(e, 1);
        t.setHp(t.getHp() - 1);
        int hp0 = t.getHp();
        putTop(e, eq(3172, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        script(e, o.getSeatId(), map("b2p5_zy_target", seats(List.of(t.getSeatId()))));
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertTrue(t.getEquipment(EquipSlot.WEAPON).isPresent(), "展示装备并使用");
        assertEquals(hp0 + 1, t.getHp(), "回复1体力");
    }

    @Test
    void danShouBranchOneDiscardsAndBranchTwoTakes() {
        GameEngine e = scene(318, 31801L);
        Player o = me(e), t = at(e, 1);
        Card cost1 = c(3181, "杀", Suit.SPADE, 3);
        Card targetCard = c(3182, "闪", Suit.HEART, 4);
        o.getHand().add(cost1);
        t.getHand().add(targetCard);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_danshou5",
                List.of(t.getSeatId()), List.of(3181)));
        assertTrue(t.getHand().isEmpty(), "X=1 弃其1牌");
        Card cost2 = c(3183, "桃", Suit.CLUB, 5), cost2b = c(3185, "闪", Suit.SPADE, 9),
                take = c(3184, "酒", Suit.DIAMOND, 6);
        o.getHand().add(cost2);
        o.getHand().add(cost2b);
        t.getHand().add(take);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_danshou5",
                List.of(t.getSeatId()), List.of(3183, 3185)));
        assertTrue(o.getHand().stream().anyMatch(x -> x.getUid() == 3184), "X=2 获其1牌");
    }

    @Test
    void danShouBranchThreeDamagesOne() {
        GameEngine e = scene(318, 31802L);
        Player o = me(e), t = at(e, 1);
        o.getHand().addAll(List.of(c(3185, "杀", Suit.SPADE, 3), c(3186, "闪", Suit.HEART, 4),
                c(3187, "桃", Suit.CLUB, 5)));
        e.getState().setGlobalMark(B2P05Support.key(454) + "cnt:" + o.getSeatId(), 2);
        int hp0 = t.getHp();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_danshou5",
                List.of(t.getSeatId()), List.of(3185, 3186, 3187)));
        assertEquals(hp0 - 1, t.getHp(), "X=3 造成1伤");
    }

    @Test
    void zhuiKongWinRestrictsTargets() {
        GameEngine e = scene(319, 31901L);
        Player o = me(e), cur = at(e, 1), other = at(e, 2);
        o.setHp(o.getHp() - 1);
        o.getHand().add(c(3191, "杀", Suit.SPADE, 10));
        cur.getHand().add(c(3192, "闪", Suit.HEART, 3));
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PREPARE);
        emit(e, TriggerTiming.PHASE_START, o, cur, null, Phase.PREPARE);
        SkillContext tc = new SkillContext(e, TriggerTiming.CARD_TARGETING).setActor(cur)
                .setTarget(other).setCard(c(3193, "杀", Suit.CLUB, 6));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGETING, tc);
        assertTrue(tc.getBoolean("prohibitTarget"), "拼点赢后只能指定自己");
    }

    @Test
    void zhuiKongDoesNotTriggerAtFullHp() {
        GameEngine e = scene(319, 31902L);
        Player o = me(e), cur = at(e, 1);
        o.getHand().add(c(3194, "杀", Suit.SPADE, 10));
        cur.getHand().add(c(3195, "闪", Suit.HEART, 3));
        e.getState().setCurrentPlayerIndex(1);
        emit(e, TriggerTiming.PHASE_START, o, cur, null, Phase.PREPARE);
        assertEquals(1, o.getHand().size(), "满血不发动惴恐");
    }

    @Test
    void qiuYuanAddsExtraTargetWhenChosen() {
        GameEngine e = scene(319, 31903L);
        Player o = me(e), src = at(e, 1), helper = at(e, 2);
        e.getState().setCurrentPlayerIndex(1);
        script(e, helper.getSeatId(), map("sn_opt:b2p2_b2p5_qy_opt", act("extra")));
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(src)
                .setTarget(o).setCard(c(3196, "杀", Suit.SPADE, 8))
                .setTargetSeatIds(new ArrayList<>(List.of(o.getSeatId())));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        @SuppressWarnings("unchecked")
        List<Integer> ts = (List<Integer>) ctx.get("b2TargetSeatOverride");
        assertNotNull(ts);
        assertTrue(ts.contains(helper.getSeatId()), "求援增加额外目标");
    }

    @Test
    void mieJiPlacesBlackTrickOnTop() {
        GameEngine e = scene(320, 32001L);
        Player o = me(e), t = at(e, 1);
        t.getHand().add(c(3200, "闪", Suit.HEART, 4));
        Card bt = c(3201, "过河拆桥", Suit.SPADE, 9);
        o.getHand().add(bt);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_mieji5",
                List.of(t.getSeatId()), List.of(bt.getUid())));
        assertEquals(bt.getUid(), e.peekDrawPileTop(1).get(0).getUid(), "黑锦囊置牌堆顶");
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_mieji5",
                List.of(t.getSeatId()), List.of(bt.getUid())), "限一次");
    }

    @Test
    void fenChengLimitedAndDealsFireOrDiscard() {
        GameEngine e = scene(320, 32002L);
        Player o = me(e);
        for (int i = 1; i <= 4; i++) {
            script(e, at(e, i).getSeatId(), map("sn_opt:b2p2_b2p5_fc_opt", act("damage")));
        }
        List<Integer> hpBefore = new ArrayList<>();
        for (Player p : e.getState().getSeats()) {
            hpBefore.add(p.getHp());
        }
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fencheng5", List.of(), List.of()));
        assertTrue(at(e, 1).getHp() < hpBefore.get(1), "焚城火焰伤害");
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_fencheng5", List.of(), List.of()),
                "限定技二次被拒");
    }

    @Test
    void jueCeReusedFromP03HitsEmptyHand() {
        GameEngine e = scene(320, 32003L);
        Player o = me(e), t = at(e, 1);
        int hp0 = t.getHp();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(hp0 - 1, t.getHp(), "751 绝策复用");
    }
}
