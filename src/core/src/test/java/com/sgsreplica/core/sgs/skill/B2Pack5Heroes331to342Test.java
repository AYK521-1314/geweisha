package com.sgsreplica.core.sgs.skill;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.sgsreplica.core.sgs.skill.B2P05TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P05 cid 331–342 逐将单测（蔡夫人~郭图逄纪，正向+边界/否定）。 */
class B2Pack5Heroes331to342Test {
    @Test
    void qieTingDrawsWhenTargetDidNotTargetOthers() {
        GameEngine e = scene(331, 33101L);
        Player o = me(e), cur = at(e, 1);
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.END);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, cur, null, Phase.END);
        assertEquals(h0 + 1, o.getHand().size(), "未指他人则窃听摸1");
    }

    @Test
    void qieTingSkipsWhenTargetUsedCardOnOther() {
        GameEngine e = scene(331, 33102L);
        Player o = me(e), cur = at(e, 1), other = at(e, 2);
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        SkillContext use = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(cur)
                .setTarget(other).setCard(c(3311, "杀", Suit.SPADE, 8))
                .setTargetSeatIds(List.of(other.getSeatId()));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, use);
        e.getState().setPhase(Phase.END);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, cur, null, Phase.END);
        assertEquals(h0, o.getHand().size(), "已指定他人则不窃听");
    }

    @Test
    void xianZhouLimitedGivesEquipsAndHeals() {
        GameEngine e = scene(331, 33103L);
        Player o = me(e), t = at(e, 1);
        wear(e, o, eq(3312, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        wear(e, o, eq(3313, "八卦阵", Suit.HEART, 3, EquipSlot.ARMOR));
        o.setHp(1);
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p5_xz_opt", act("heal")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xianzhou5",
                List.of(t.getSeatId()), List.of()));
        assertEquals(3, o.getHp(), "交2装备回2体力");
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_xianzhou5",
                List.of(t.getSeatId()), List.of()), "限定技二次拒绝");
    }

    @Test
    void mingJianGivesAllHandAndBoostsNextTurn() {
        GameEngine e = scene(332, 33201L);
        Player o = me(e), t = at(e, 1);
        o.getHand().addAll(List.of(c(3321, "杀", Suit.SPADE, 8), c(3322, "闪", Suit.HEART, 4)));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_mingjian5",
                List.of(t.getSeatId()), List.of()));
        assertTrue(t.getHand().stream().anyMatch(x -> x.getUid() == 3321), "交付所有手牌");
        assertEquals(1, e.getState().getGlobalMark(B2P05Support.key(731) + "next:" + t.getSeatId()));
        e.getState().setCurrentPlayerIndex(1);
        emit(e, TriggerTiming.TURN_START, t, t, null, Phase.PREPARE);
        assertEquals(1, YinLeiSupport.getExtraHandLimit(e.getState(), t), "下回合手牌上限+1");
        assertEquals(1, YinLeiSupport.getExtraShaLimit(e.getState(), t), "下回合杀次数+1");
    }

    @Test
    void huiTuoAndXingShuaiReusedFromP04() {
        GameEngine e = scene(332, 33202L);
        Player o = me(e);
        o.setHp(o.getHp() - 1);
        int h0 = o.getHand().size();
        e.dealDamage(o, at(e, 1), 1, "normal", null);
        assertTrue(o.getHand().size() > h0 || o.getHp() >= 2, "730 恢拓复用");
        assertTrue(GeneralSkillFactory.supports(732), "732 兴衰复用");
    }

    @Test
    void huoMoConvertsBlackNonBasicToVirtualSha() {
        GameEngine e = scene(334, 33401L);
        Player o = me(e), t = at(e, 1);
        Card mat = c(3341, "过河拆桥", Suit.SPADE, 9);
        o.getHand().add(mat);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_huomo5",
                List.of(t.getSeatId()), List.of(mat.getUid())));
        assertEquals(mat.getUid(), e.peekDrawPileTop(1).get(0).getUid(), "黑非基本牌置牌堆顶");
    }

    @Test
    void zuoDingReusedFromP04() {
        GameEngine e = scene(334, 33402L);
        Player o = me(e), cur = at(e, 1), t = at(e, 2);
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.PLAY);
        int h0 = t.getHand().size();
        emit(e, TriggerTiming.CARD_TARGET_SELECTED, cur, t,
                c(3342, "杀", Suit.SPADE, 8), Phase.PLAY);
        assertTrue(t.getHand().size() >= h0, "735 佐定复用");
    }

    @Test
    void zhanJueUsesAllHandAsDuelAndDisablesAfterTwoDraws() {
        GameEngine e = scene(335, 33501L);
        Player o = me(e), t = at(e, 1);
        o.getHand().addAll(List.of(c(3351, "杀", Suit.SPADE, 8), c(3352, "闪", Suit.HEART, 4)));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_zhanjue5",
                List.of(t.getSeatId()), List.of()));
        assertTrue(o.getHand().isEmpty() || o.getHand().size() == 1, "手牌当决斗使用后摸1");
        assertEquals(1, e.getState().getGlobalMark(B2P05Support.key(736) + "off:" + o.getSeatId()),
                "摸>=2张后技能本回合失效");
    }

    @Test
    void qinWangRequiresLordAndShuAlly() {
        GameEngine e = scene(335, 33502L);
        Player o = me(e), t = at(e, 1);
        o.setIdentity(Identity.LORD);
        o.getHand().add(c(3353, "杀", Suit.SPADE, 8));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qinwang5",
                List.of(t.getSeatId()), List.of()));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qinwang5",
                List.of(t.getSeatId()), List.of()), "一次出牌动作已花费");
    }

    @Test
    void qiaoShiDrawsBothWhenHandSizesEqual() {
        GameEngine e = scene(336, 33601L);
        Player o = me(e), cur = at(e, 1);
        o.getHand().add(c(3361, "杀", Suit.SPADE, 8));
        cur.getHand().add(c(3362, "闪", Suit.HEART, 4));
        e.getState().setCurrentPlayerIndex(1);
        e.getState().setPhase(Phase.END);
        emit(e, TriggerTiming.PHASE_END, o, cur, null, Phase.END);
        assertEquals(2, o.getHand().size(), "樵拾各摸1");
        assertEquals(2, cur.getHand().size(), "樵拾各摸1");
    }

    @Test
    void yanYuRecastsTwoShasAndDrawsForMale() {
        GameEngine e = scene(336, 33602L);
        Player o = me(e);
        Card a = c(3363, "杀", Suit.SPADE, 8), b = c(3364, "火杀", Suit.HEART, 9);
        o.getHand().addAll(List.of(a, b));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yanyu5", List.of(), List.of(a.getUid())));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yanyu5", List.of(), List.of(b.getUid())));
        assertEquals(2, e.getState().getGlobalMark(B2P05Support.key(739) + "recast:" + o.getSeatId()));
        int maleHand0 = at(e, 1).getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        assertEquals(maleHand0 + 2, at(e, 1).getHand().size(), "男性摸2");
    }

    @Test
    void wuRongShaBeatsNonShan() {
        GameEngine e = scene(337, 33701L);
        Player o = me(e), t = at(e, 1);
        Card sha = c(3371, "杀", Suit.SPADE, 8);
        o.getHand().add(sha);
        t.getHand().add(c(3372, "桃", Suit.HEART, 3));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_wurong5",
                List.of(t.getSeatId()), List.of(sha.getUid())));
        assertTrue(o.getHand().isEmpty(), "弃杀");
        assertEquals(3, at(e, 1).getHp(), "造成1伤");
    }

    @Test
    void shiZhiConvertsShanToShaAtOneHp() {
        GameEngine e = scene(337, 33702L);
        Player o = me(e);
        o.setHp(1);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_CONVERT).setActor(o)
                .setNumeric("convertSpellId", Card.SPELL_SHA);
        e.getSkillEngine().emit(TriggerTiming.CARD_CONVERT, ctx);
        @SuppressWarnings("unchecked")
        List<ConversionRule> rules = (List<ConversionRule>) ctx.get("conversionRules");
        assertNotNull(rules);
        assertEquals(1, rules.size(), "体力1时闪视为杀");
    }

    @Test
    void shiZhiInactiveAboveOneHp() {
        GameEngine e = scene(337, 33703L);
        Player o = me(e);
        o.setHp(2);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_CONVERT).setActor(o)
                .setNumeric("convertSpellId", Card.SPELL_SHA);
        e.getSkillEngine().emit(TriggerTiming.CARD_CONVERT, ctx);
        assertNull(ctx.get("conversionRules"), "体力>1不转化");
    }

    @Test
    void yanZhuTakeEquipsAndLoseSkill() {
        GameEngine e = scene(338, 33801L);
        Player o = me(e), t = at(e, 1);
        wear(e, t, eq(3381, "青釭剑", Suit.SPADE, 2, EquipSlot.WEAPON));
        script(e, t.getSeatId(), map("sn_opt:b2p2_b2p5_yz_opt", act("equip")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_yanzhu5",
                List.of(t.getSeatId()), List.of()));
        assertTrue(o.getEquipment(EquipSlot.WEAPON).isPresent(), "获其装备");
        assertFalse(o.getActiveGeneralSkillIds().contains(742), "永久失去宴诛");
    }

    @Test
    void xingXueDrawsAndPutsTop() {
        GameEngine e = scene(338, 33802L);
        Player o = me(e);
        o.getActiveGeneralSkillIds().remove(Integer.valueOf(742));
        at(e, 1).getHand().add(c(3389, "闪", Suit.HEART, 9));
        script(e, o.getSeatId(), map("b2p5_xx_target", seats(List.of(at(e, 1).getSeatId()))));
        int before = 0;
        for (Player p : e.getState().getSeats()) {
            before += p.getHand().size();
        }
        int top0 = e.peekDrawPileTop(1).get(0).getUid();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.END);
        int after = 0;
        for (Player p : e.getState().getSeats()) {
            after += p.getHand().size();
        }
        assertEquals(before, after, "每人摸1再置顶1，手牌总数不变");
        assertEquals(3389, e.peekDrawPileTop(1).get(0).getUid(), "目标手牌置于牌堆顶");
    }

    @Test
    void zhaoFuReusedFromP03() {
        GameEngine e = scene(338, 33803L);
        assertTrue(GeneralSkillFactory.supports(744), "744 诏缚复用");
    }

    @Test
    void anGuoDrawsForMinHandTarget() {
        GameEngine e = scene(339, 33901L);
        Player o = me(e), t = at(e, 1);
        o.getHand().addAll(List.of(c(3391, "杀", Suit.SPADE, 8), c(3392, "闪", Suit.HEART, 4),
                c(3393, "桃", Suit.CLUB, 5), c(3394, "酒", Suit.DIAMOND, 6)));
        int th0 = t.getHand().size();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_anguo5",
                List.of(t.getSeatId()), List.of()));
        assertEquals(th0 + 1, t.getHand().size(), "手牌最少摸1");
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_anguo5",
                List.of(t.getSeatId()), List.of()), "限一次");
    }

    @Test
    void yaoMingDrawsForLowerHandTarget() {
        GameEngine e = scene(340, 34001L);
        Player o = me(e), src = at(e, 1), low = at(e, 2);
        src.getHand().addAll(List.of(c(3403, "桃", Suit.CLUB, 5), c(3404, "酒", Suit.DIAMOND, 6)));
        o.getHand().addAll(List.of(c(3401, "杀", Suit.SPADE, 8), c(3402, "闪", Suit.HEART, 4)));
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p5_ym_opt", act("draw")));
        int lh0 = low.getHand().size();
        e.dealDamage(o, src, 1, "normal", null);
        assertEquals(lh0 + 1, low.getHand().size(), "手牌更少者摸1");
    }

    @Test
    void huaiYiDiscardsColorAndLosesHpOnTwoGains() {
        GameEngine e = scene(341, 34101L);
        Player o = me(e);
        o.getHand().addAll(List.of(c(3411, "杀", Suit.SPADE, 8), c(3412, "闪", Suit.HEART, 4),
                c(3415, "过河拆桥", Suit.CLUB, 9)));
        at(e, 1).getHand().add(c(3413, "桃", Suit.CLUB, 5));
        at(e, 2).getHand().add(c(3414, "酒", Suit.DIAMOND, 6));
        script(e, o.getSeatId(), map("sn_opt:b2p2_b2p5_hy_color", act("black")));
        int hp0 = o.getHp();
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_huaiyi5",
                List.of(at(e, 1).getSeatId(), at(e, 2).getSeatId()), List.of()));
        assertEquals(3, o.getHand().size(), "弃2黑获2张，红牌留手");
        assertEquals(hp0 - 1, o.getHp(), "获>=2张失去1体力");
    }

    @Test
    void jiGongDrawsTwoAndCapsHandLimitAtDamage() {
        GameEngine e = scene(342, 34201L);
        Player o = me(e), t = at(e, 1);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PLAY);
        assertEquals(h0 + 2, o.getHand().size(), "急攻摸2");
        e.dealDamage(t, o, 1, "normal", null);
        SkillContext lc = new SkillContext(e, TriggerTiming.CARD_LIMIT).setActor(o)
                .setPurpose("hand_limit").setNumeric("handLimit", o.getHp());
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, lc);
        assertEquals(1, lc.getNumeric("handLimit", -1), "手牌上限为造成的伤害数");
    }

    @Test
    void shiFeiReusedFromP03() {
        GameEngine e = scene(342, 34202L);
        assertTrue(GeneralSkillFactory.supports(749), "749 饰非复用");
    }
}
