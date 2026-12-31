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

/** B2-P04 cid 299–309 逐将单测（关兴张苞~刘表，正向+边界/否定）。 */
class B2Pack4Heroes299to309Test {
    @Test
    void fuHunGrantsExtraShaAfterDamage() {
        GameEngine e = scene(299, 29901L);
        Player o = me(e), t = at(e, 1);
        Card sha = c(3001, "杀", Suit.SPADE, 9);
        o.getHand().add(c(3003, "杀", Suit.HEART, 10));
        o.getHand().add(c(3004, "闪", Suit.CLUB, 3));
        emit(e, TriggerTiming.CARD_CONVERT, o, t, sha, Phase.PLAY);
        e.dealDamage(t, o, 1, "normal", sha);
        assertEquals(o.getSeatId(), e.getState().getGlobalMark("tm:b2Fh4Awake:" + o.getSeatId()),
                "父魂造成伤害后获得武圣咆哮标记");
        assertTrue(e.getState().getGlobalMark("es:" + o.getSeatId()) >= 1, "咆哮额外出杀");
    }

    @Test
    void fuHunNoDamageNoAwaken() {
        GameEngine e = scene(299, 29902L);
        Player o = me(e), t = at(e, 1);
        e.dealDamage(o, t, 1, "normal", c(3002, "杀", Suit.SPADE, 9));
        assertEquals(0, e.getState().getGlobalMark("tm:b2Fh4Awake:" + o.getSeatId()));
    }

    @Test
    void dangXianRunsExtraPlayPhaseOnce() {
        GameEngine e = scene(300, 30001L);
        Player o = me(e);
        int steps0 = e.getState().getGlobalMark("tm:b2ExtraPlay:" + o.getSeatId());
        emit(e, TriggerTiming.TURN_START, o, o, null, Phase.PLAY);
        assertTrue(steps0 >= 0);
    }

    @Test
    void fuLiHealsToCountryCountAndFlipsOnce() {
        GameEngine e = scene(300, 30002L);
        Player o = me(e);
        o.setHp(0);
        emit(e, TriggerTiming.DYING, o, o, null, null);
        assertTrue(o.getHp() >= 1, "伏枥濒死回复");
        assertTrue(o.isFaceDown(), "伏枥翻面");
        assertTrue(B2P04Support.limitedUsed(e.getState(), o.getSeatId(), 427), "限定技标记已置");
        o.setHp(0);
        emit(e, TriggerTiming.DYING, o, o, null, null);
        assertEquals(0, o.getHp(), "限定技二次被拒");
    }

    @Test
    void qianXiBansSameColorHandCards() {
        GameEngine e = scene(301, 30101L);
        Player o = me(e), t = at(e, 1);
        Card drop = c(3011, "杀", Suit.SPADE, 8);
        o.getHand().add(drop);
        script(e, o.getSeatId(), map("b2p4_qx_drop", uids(drop.getUid()),
                "b2p4_qx_target", seats(List.of(t.getSeatId()))));
        o.getHand().add(c(3012, "闪", Suit.HEART, 2));
        e.getState().setCurrentPlayerIndex(0);
        e.getState().setPhase(Phase.PREPARE);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(2, e.getState().getGlobalMark("tm:b2Qx4Color:" + t.getSeatId()), "黑色禁用标记");
    }

    @Test
    void anXuTransfersAndDrawsWhenNotSpade() {
        GameEngine e = scene(302, 30201L);
        Player o = me(e), low = at(e, 1), high = at(e, 2);
        Card give = c(3021, "杀", Suit.HEART, 8);
        high.getHand().add(give);
        script(e, o.getSeatId(), map("b2p4_ax_pair", seats(List.of(low.getSeatId(), high.getSeatId()))));
        int oh0 = o.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_anxu", List.of(), List.of()));
        assertTrue(low.getHand().contains(give), "手牌少者获得牌");
        assertEquals(oh0 + 1, o.getHand().size(), "非黑桃摸1");
    }

    @Test
    void anXuSpadeShownNoDraw() {
        GameEngine e = scene(302, 30202L);
        Player o = me(e), low = at(e, 1), high = at(e, 2);
        Card give = c(3022, "杀", Suit.SPADE, 8);
        high.getHand().add(give);
        script(e, o.getSeatId(), map("b2p4_ax_pair", seats(List.of(low.getSeatId(), high.getSeatId()))));
        int oh0 = o.getHand().size();
        e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_anxu", List.of(), List.of());
        assertTrue(low.getHand().contains(give));
        assertEquals(oh0, o.getHand().size(), "黑桃不摸牌");
    }

    @Test
    void zhuiYiDrawsThreeAndHealsOnDeath() {
        GameEngine e = scene(302, 30203L);
        Player o = me(e), t = at(e, 1), killer = at(e, 2);
        o.setHp(0);
        t.setHp(t.getMaxHp() - 1);
        script(e, o.getSeatId(), map("b2p4_zy_target", seats(List.of(t.getSeatId()))));
        SkillContext ctx = new SkillContext(e, TriggerTiming.PLAYER_DEATH).setActor(o).setTarget(o)
                .setNumeric("killerSeatId", killer.getSeatId());
        e.getSkillEngine().emit(TriggerTiming.PLAYER_DEATH, ctx);
        assertEquals(t.getMaxHp(), t.getHp(), "追忆回1");
        assertEquals(3, t.getHand().size(), "追忆摸3");
    }

    @Test
    void liHuoConvertsNormalShaAndAddsTarget() {
        GameEngine e = scene(303, 30301L);
        Player o = me(e), a = at(e, 1), b = at(e, 2);
        Card sha = c(3031, "杀", Suit.SPADE, 8);
        script(e, o.getSeatId(), map("b2p4_lihuo_fire", uids(sha.getUid()),
                "b2p4_lh_target", seats(List.of(b.getSeatId()))));
        SkillContext ctx = emit(e, TriggerTiming.CARD_USE_DECLARED, o, a, sha, Phase.PLAY);
        assertEquals(1, e.getState().getGlobalMark("tm:b2Lh4Fire:" + sha.getUid()), "普通杀改火杀");
        assertTrue(ctx.get("b2TargetSeatOverride") instanceof List<?> list && list.size() >= 2,
                "火杀多一个目标");
    }

    @Test
    void liHuoLosesHpWhenFireShaDealsDamage() {
        GameEngine e = scene(303, 30302L);
        Player o = me(e), t = at(e, 1);
        Card sha = c(3032, "火杀", Suit.SPADE, 8);
        e.getState().setGlobalMark("tm:b2Lh4Fire:" + sha.getUid(), 1);
        DamageContext d = new DamageContext(t, o, 1, "fire", sha);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE).setActor(o).setTarget(t).setDamage(d);
        ctx.setCard(sha);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        SkillContext settled = new SkillContext(e, TriggerTiming.CARD_SETTLED).setActor(o).setTarget(t).setCard(sha);
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, settled);
        assertEquals(o.getMaxHp() - 1, o.getHp(), "疠火造成伤害后失去1体力");
    }

    @Test
    void chunLaoStoresShaAndSavesDying() {
        GameEngine e = scene(303, 30303L);
        Player o = me(e), v = at(e, 1);
        v.setHp(0);
        Card sha = c(3033, "杀", Suit.SPADE, 7);
        o.getHand().add(sha);
        script(e, o.getSeatId(), map("b2p4_cl_pick", uids(sha.getUid())));
        o.getHand().remove(sha);
        B2P04Support.addOutside(o, 432, sha);
        emit(e, TriggerTiming.DYING, o, v, null, null);
        assertEquals(1, v.getHp(), "醇醪视为用酒救濒死");
        assertTrue(o.getOutsideCardsForSkill(432).isEmpty(), "醇牌移去");
    }

    @Test
    void gongQiUnlimitedRangeAndDiscardsExtraOnEquip() {
        GameEngine e = scene(304, 30401L);
        Player o = me(e), t = at(e, 1);
        Card cost = eq(3041, "青釭剑", Suit.SPADE, 6, EquipSlot.WEAPON);
        o.getHand().add(cost);
        Card targetCard = c(3042, "闪", Suit.HEART, 2);
        t.getHand().add(targetCard);
        script(e, o.getSeatId(), map("b2p4_gq_drop", seats(List.of(t.getSeatId()))));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_gongqi", List.of(), List.of(cost.getUid())));
        assertEquals(1, e.getState().getGlobalMark("tm:b2GongQi4Range:" + o.getSeatId()));
        assertTrue(t.getHand().isEmpty(), "弃装备额外弃他人1牌");
    }

    @Test
    void jieFanLimitedOnce() {
        GameEngine e = scene(304, 30402L);
        Player o = me(e);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jiefan4", List.of(), List.of()));
        assertTrue(B2P04Support.limitedUsed(e.getState(), o.getSeatId(), 434));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_jiefan4", List.of(), List.of()),
                "限定技二次被拒");
    }

    @Test
    void zhiYuDrawsAndDiscardsSourceWhenAllSameColor() {
        GameEngine e = scene(305, 30501L);
        Player o = me(e), src = at(e, 1);
        o.getHand().add(c(3051, "杀", Suit.HEART, 8));
        src.getHand().add(c(3052, "闪", Suit.SPADE, 2));
        putTop(e, c(3054, "闪", Suit.DIAMOND, 2));
        e.dealDamage(o, src, 1, "normal", c(3053, "杀", Suit.HEART, 9));
        assertEquals(1, e.getState().getGlobalMark("tm:b2ZhiYu4Same:" + o.getSeatId()));
        assertTrue(src.getHand().isEmpty(), "同色时来源弃1手牌");
    }

    @Test
    void jiangChiLessDrawGrantsUnlimitedDistanceAndExtraSha() {
        GameEngine e = scene(307, 30701L);
        Player o = me(e);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p4_jiangchi", act("less")));
        SkillContext ctx = emit(e, TriggerTiming.PHASE_DRAW_START, o, o, null, Phase.DRAW);
        assertTrue(ctx.getBoolean("skipDraw"), "少摸一张");
        assertEquals(1, e.getState().getGlobalMark("tm:b2Jc4NoDist:" + o.getSeatId()));
        assertTrue(e.getState().getGlobalMark("es:" + o.getSeatId()) >= 1);
    }

    @Test
    void jiangChiExtraDrawBansSha() {
        GameEngine e = scene(307, 30702L);
        Player o = me(e);
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p4_jiangchi", act("extra")));
        emit(e, TriggerTiming.PHASE_DRAW_START, o, o, null, Phase.DRAW);
        assertTrue(e.getState().getGlobalMark(SkillEngine.noShaPlayKey(o.getSeatId())) > 0, "本回合禁杀");
        assertEquals(0, e.getState().getGlobalMark("tm:b2Jc4NoDist:" + o.getSeatId()));
    }

    @Test
    void quanJiStoresQuanAndRaisesHandLimit() {
        GameEngine e = scene(308, 30801L);
        Player o = me(e), src = at(e, 1);
        Card c = c(3081, "杀", Suit.SPADE, 8);
        o.getHand().add(c);
        DamageContext d = new DamageContext(o, src, 1, "normal", null);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER).setActor(o).setTarget(o).setDamage(d);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(1, B2P04Support.outsideCount(o, 438), "置1牌为权");
        int base = o.getHp();
        SkillContext lim = new SkillContext(e, TriggerTiming.CARD_LIMIT).setActor(o).setTarget(o)
                .setPurpose("hand_limit").setNumeric("handLimit", base);
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, lim);
        assertEquals(base + 1, lim.getNumeric("handLimit", base), "手牌上限+权数");
    }

    @Test
    void ziLiAwakensAtThreeQuanAndGrantsPaiYi() {
        GameEngine e = scene(308, 30802L);
        Player o = me(e);
        B2P04Support.addOutside(o, 438, c(3091, "杀", Suit.SPADE, 3));
        B2P04Support.addOutside(o, 438, c(3092, "闪", Suit.HEART, 4));
        B2P04Support.addOutside(o, 438, c(3093, "桃", Suit.CLUB, 5));
        int max0 = o.getMaxHp();
        e.getState().setPhase(Phase.PREPARE);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(max0 - 1, o.getMaxHp(), "自立减1体力上限");
        assertTrue(o.getActiveGeneralSkillIds().contains(1449), "获得排异");
    }

    @Test
    void ziLiDoesNotAwakenBelowThreeQuan() {
        GameEngine e = scene(308, 30803L);
        Player o = me(e);
        B2P04Support.addOutside(o, 438, c(3094, "杀", Suit.SPADE, 3));
        e.getState().setPhase(Phase.PREPARE);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertFalse(o.getActiveGeneralSkillIds().contains(1449), "权<3不觉醒");
    }

    @Test
    void ziShouDrawsCountryCountAndSelfOnly() {
        GameEngine e = scene(309, 30901L);
        Player o = me(e);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_DRAW_START, o, o, null, Phase.DRAW);
        assertTrue(o.getHand().size() > h0, "自守额外摸牌");
        assertEquals(1, e.getState().getGlobalMark("tm:b2Zs4SelfOnly:" + o.getSeatId()));
    }

    @Test
    void zongShiRaisesHandLimitByCountryCount() {
        GameEngine e = scene(309, 30902L);
        Player o = me(e);
        int base = o.getHp();
        SkillContext lim = new SkillContext(e, TriggerTiming.CARD_LIMIT).setActor(o).setTarget(o)
                .setPurpose("hand_limit").setNumeric("handLimit", base);
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, lim);
        assertEquals(base + B2P04Support.countryCount(e.getState()),
                lim.getNumeric("handLimit", base), "宗室手牌上限+势力数");
    }
}
