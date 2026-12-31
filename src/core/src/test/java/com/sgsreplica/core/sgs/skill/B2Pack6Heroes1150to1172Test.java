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
import static com.sgsreplica.core.sgs.skill.B2P06TestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

/** B2-P06 cid 1150–1172 逐将单测（陆凯~夏侯楙，正向＋边界/否定）。 */
class B2Pack6Heroes1150to1172Test {
    @Test
    void luKaiBuShiAssignsAndDrawsAtPhaseEnd() {
        GameEngine e = scene(1150, 115001L);
        Player o = me(e);
        emit(e, TriggerTiming.PHASE_START, o, o, null, Phase.PREPARE);
        assertEquals(1, mark(e, B2P06Support.key(1942) + "assigned:"+me(e).getSeatId()), "卜筮准备阶段标记");
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(h0 + 1, o.getHand().size(), "出牌阶段结束摸1并清标记");
        assertEquals(0, mark(e, B2P06Support.key(1942) + "assigned:"+me(e).getSeatId()));
    }

    @Test
    void luKaiZhongZhuangCannotBeNegatedByTarget() {
        GameEngine e = scene(1150, 115002L);
        Player o = me(e), t = at(e, 1);
        o.getHand().add(c(115010, "杀", Suit.SPADE, 3));
        Card sha = c(115011, "杀", Suit.SPADE, 3);
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setActor(o).setTarget(t).setCard(sha).setPhase(Phase.PLAY)
                .setDamage(new DamageContext(t, o, 1, "normal", sha));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertEquals(1, mark(e, B2P06Support.key(1943) + "trigger"), "忠壮锁定触发");
    }

    @Test
    void liWanLianDuiDrawsTwoOnAlternatingUse() {
        GameEngine e = scene(1151, 115101L);
        Player o = me(e), prev = at(e, 1);
        int p0 = prev.getHand().size();
        emit(e, TriggerTiming.CARD_USE_DECLARED, prev, null, c(115100, "杀", Suit.SPADE, 3), Phase.PLAY);
        emit(e, TriggerTiming.CARD_USE_DECLARED, o, null, c(115101, "闪", Suit.HEART, 4), Phase.PLAY);
        assertEquals(2, mark(e, B2P06Support.key(1944) + "draw"), "接力用牌摸2");
        assertEquals(p0 + 2, prev.getHand().size(), "对手摸2");
    }

    @Test
    void liWanBieJunResetsOnTurnStartAndDoesNotFlipAfterReceiving() {
        GameEngine e = scene(1151, 115102L);
        Player o = me(e);
        SkillContext give = new SkillContext(e, TriggerTiming.CARD_GIVE).setActor(at(e, 1)).setTarget(o);
        e.getSkillEngine().emit(TriggerTiming.CARD_GIVE, give);
        assertEquals(1, mark(e, B2P06Support.key(1945) + "got:"+me(e).getSeatId()), "获得他人给予的牌记录");
        SkillContext dmg = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setDamage(new DamageContext(o, at(e, 1), 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, dmg);
        assertFalse(dmg.getBoolean("prohibited"), "本回合已得牌时不禁止伤害");
        emit(e, TriggerTiming.TURN_START, null, null, null, Phase.PREPARE);
        assertEquals(0, mark(e, B2P06Support.key(1945) + "got:"+me(e).getSeatId()), "回合开始清空记录");
    }

    @Test
    void keBiNengKouJingActiveSkillUsesSnB2p2Prefix() {
        GameEngine e = scene(1152, 115201L);
        Player o = me(e);
        o.getHand().add(c(115200, "杀", Suit.SPADE, 3));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_koujing6",
                List.of(at(e, 1).getSeatId()), List.of()), "寇旌可发动");
        assertEquals(0, mark(e, B2P06Support.key(1961) + "flag:0"), "虚拟杀后清除无限杀标记");
    }

    @Test
    void keBiNengKouJingRejectsOutsidePlayPhase() {
        GameEngine e = scene(1152, 115202L);
        e.getState().setPhase(Phase.DRAW);
        Player o = me(e);
        o.getHand().add(c(115201, "杀", Suit.SPADE, 3));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_koujing6",
                List.of(at(e, 1).getSeatId()), List.of()), "非出牌阶段不可发动");
    }

    @Test
    void zhuGeShangSanGuSetsTargetAndLeftCount() {
        GameEngine e = scene(1153, 115301L);
        Player o = me(e);
        o.recordTurnUsedCard("basic");
        o.recordTurnUsedCard("basic");
        emit(e, TriggerTiming.PHASE_END, o, o, null, Phase.PLAY);
        assertEquals(2, mark(e, B2P06Support.key(1976) + "left"), "三顾按本回合用牌数标记次数");
        assertEquals(1, mark(e, B2P06Support.key(1976) + "done"), "三顾完成标记");
    }

    @Test
    void zhuGeShangYiZuHealsWhenAttackerHasHigherHp() {
        GameEngine e = scene(1153, 115302L);
        Player o = me(e), src = at(e, 1);
        o.setHp(2);
        src.setHp(3);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                .setActor(src).setTarget(o).setCard(c(115300, "杀", Suit.SPADE, 3));
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED, ctx);
        assertEquals(1, mark(e, B2P06Support.key(1977) + "heal"), "轶祖回复1点");
        assertEquals(3, o.getHp());
    }

    @Test
    void wuAnGuoDieZhangGrantsUnlimitedSha() {
        GameEngine e = scene(1154, 115401L);
        Player o = me(e);
        SkillContext ctx = new SkillContext(e, TriggerTiming.CARD_LIMIT)
                .setActor(o).setPurpose("sha_limit");
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, ctx);
        assertTrue(ctx.getBoolean("unlimitedSha"), "叠嶂额外出杀");
    }

    @Test
    void wuAnGuoDuanWanHealsToTwoOnDying() {
        GameEngine e = scene(1154, 115402L);
        Player o = me(e);
        o.setHp(1);
        e.dealDamage(o, at(e, 1), 1, "normal", null);
        assertEquals(2, o.getHp(), "濒死回复至2");
        assertEquals(1, mark(e, B2P06Support.key(2385) + "lost:"+me(e).getSeatId()), "断腕限定标记");
    }

    @Test
    void hanLongDuWangInitializesThornsAtGameStart() {
        GameEngine e = scene(1155, 115501L);
        Player o = me(e);
        SkillContext ctx = new SkillContext(e, TriggerTiming.GAME_START).setActor(o);
        e.getSkillEngine().emit(TriggerTiming.GAME_START, ctx);
        assertTrue(B2P06Support.outsideOf(o, 2386).size() > 0, "独往从牌堆抽取棘刺");
        assertTrue(mark(e, B2P06Support.key(2386) + "init") > 0);
    }

    @Test
    void hanLongCiBeiDiscardsVictimHandWhenShaDamages() {
        GameEngine e = scene(1155, 115502L);
        Player o = me(e), t = at(e, 1);
        B2P06Support.putOutside(o, 2386, c(115500, "闪", Suit.HEART, 4));
        t.getHand().add(c(115501, "杀", Suit.SPADE, 3));
        int h0 = t.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setDamage(new DamageContext(t, o, 1, "normal", c(115502, "杀", Suit.SPADE, 3)));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(1, mark(e, B2P06Support.key(2387) + "discard"), "刺北弃置目标手牌");
        assertEquals(h0 - 1, t.getHand().size());
    }

    @Test
    void suFeiShuJianGivesCardAndDraws() {
        GameEngine e = scene(1156, 115601L);
        Player o = me(e), t = at(e, 1);
        Card give = c(115600, "杀", Suit.SPADE, 3);
        o.getHand().add(give);
        int h0 = o.getHand().size(), th0 = t.getHand().size();
        script(e, t.getSeatId(), map("sn_opt:b2p2_shujian6_opt", act("draw")));
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_shujian6",
                List.of(t.getSeatId()), List.of(give.getUid())));
        assertEquals(h0 - 1 + 3 - 2, o.getHand().size(), "给出1张后摸3弃2");
        assertEquals(th0 + 1, t.getHand().size(), "目标获得所荐牌");
        assertEquals(1, mark(e, B2P06Support.key(2541) + "n:"+me(e).getSeatId()));
    }

    @Test
    void suFeiShuJianLimitedToThreeTimes() {
        GameEngine e = scene(1156, 115602L);
        Player o = me(e);
        B2P06Support.addMark(e.getState(), B2P06Support.key(2541) + "n:"+me(e).getSeatId(), 3);
        o.getHand().add(c(115601, "杀", Suit.SPADE, 3));
        assertFalse(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_shujian6",
                List.of(at(e, 1).getSeatId()), List.of(115601)), "三次后不可再发动");
    }

    @Test
    void qiaoZhouShiMingMovesTopToBottomAndMarksUsed() {
        GameEngine e = scene(1157, 115701L);
        Player o = me(e);
        putTop(e, c(115700, "杀", Suit.SPADE, 3), c(115701, "闪", Suit.HEART, 4));
        emit(e, TriggerTiming.PHASE_DRAW_START, o, o, null, Phase.DRAW);
        assertEquals(1, mark(e, B2P06Support.key(2546) + "used"), "识命发动一次");
        assertEquals(4, e.getState().getDrawPile().snapshot().get(
                e.getState().getDrawPile().size() - 1).getNumber(), "牌顶第一张置底");
    }

    @Test
    void qiaoZhouJiangXiSkipsDrawAfterDamage() {
        GameEngine e = scene(1157, 115702L);
        Player o = me(e);
        int h0 = o.getHand().size();
        emit(e, TriggerTiming.DAMAGE_AFTER, null, o, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P06Support.key(2547) + "dmg"), "受伤记录");
        emit(e, TriggerTiming.TURN_END, o, o, null, Phase.PLAY);
        assertEquals(h0, o.getHand().size(), "本回合曾受伤则将息不摸牌");
        assertEquals(0, mark(e, B2P06Support.key(2547) + "dmg"));
    }

    @Test
    void sunLiKangLiDrawsTwoAndArmsPending() {
        GameEngine e = scene(1158, 115801L);
        Player o = me(e);
        int h0 = o.getHand().size();
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setDamage(new DamageContext(o, at(e, 1), 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, ctx);
        assertEquals(h0 + 2, o.getHand().size(), "伉厉摸2");
        assertEquals(2, mark(e, B2P06Support.key(2553) + "pending:"+me(e).getSeatId()));
    }

    @Test
    void sunLiKangLiPendingConsumesAndDiscardsTwo() {
        GameEngine e = scene(1158, 115802L);
        Player o = me(e), src = at(e, 1);
        B2P06Support.addMark(e.getState(), B2P06Support.key(2553) + "pending:"+me(e).getSeatId(), 2);
        o.getHand().add(c(115800, "杀", Suit.SPADE, 3));
        o.getHand().add(c(115801, "闪", Suit.HEART, 4));
        SkillContext ctx = new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setDamage(new DamageContext(src, o, 1, "normal", null));
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, ctx);
        assertEquals(0, mark(e, B2P06Support.key(2553) + "pending:"+me(e).getSeatId()), "消耗准备标记");
        assertTrue(o.getHand().size() <= 1, "弃置至多2张手牌");
    }

    @Test
    void chenShiQingBeiActiveSetsSuitMask() {
        GameEngine e = scene(1159, 115901L);
        Player o = me(e);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_qingbei6",
                List.of(), List.of()), "擎北可发动");
        assertTrue(mark(e, B2P06Support.key(2552) + "suits:"+me(e).getSeatId()) > 0);
    }

    @Test
    void chenShiQingBeiClearsMaskAtTurnStart() {
        GameEngine e = scene(1159, 115902L);
        B2P06Support.addMark(e.getState(), B2P06Support.key(2552) + "suits:"+me(e).getSeatId(), 1);
        emit(e, TriggerTiming.TURN_START, null, null, null, Phase.PREPARE);
        assertEquals(0, mark(e, B2P06Support.key(2552) + "suits:"+me(e).getSeatId()), "回合开始清空花色掩码");
    }

    @Test
    void feiYaoZhenFengGuessesCorrectlyAndDraws() {
        GameEngine e = scene(1171, 117101L);
        Player o = me(e), t = at(e, 1);
        assertTrue(t.getHand().isEmpty());
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_zhenfeng6",
                List.of(t.getSeatId()), List.of()), "镇锋可发动");
        assertEquals(1, mark(e, B2P06Support.key(2554) + "streak:"+me(e).getSeatId()), "猜中目标手牌数/2");
        assertTrue(o.getHand().size() >= 1, "猜中摸1");
    }

    @Test
    void feiYaoZhenFengSkipsCrowdedTarget() {
        GameEngine e = scene(1171, 117102L);
        Player o = me(e), t = at(e, 1);
        for (int i = 1; i <= 4; i++) {
            Player p = at(e, i);
            for (int j = 0; j < 5; j++) {
                p.getHand().add(c(117100 + i * 10 + j, "杀", Suit.SPADE, 3));
            }
            p.setHp(4);
        }
        assertEquals(0, mark(e, B2P06Support.key(2554) + "streak:" + me(e).getSeatId()), "前提：无连胜标记");
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_zhenfeng6",
                List.of(t.getSeatId()), List.of()));
        assertEquals(0, mark(e, B2P06Support.key(2554) + "streak:"+me(e).getSeatId()), "手牌数>体力不入候选");
    }

    @Test
    void xiaHouMaoTongWeiRecordsRangeAndTarget() {
        GameEngine e = scene(1172, 117201L);
        Player o = me(e);
        Card a = c(117200, "杀", Suit.SPADE, 3), b = c(117201, "闪", Suit.HEART, 5);
        o.getHand().add(a);
        o.getHand().add(b);
        assertTrue(e.triggerActiveSkill(o.getSeatId(), "sn_b2p2_tongwei6",
                List.of(at(e, 1).getSeatId()), List.of(a.getUid(), b.getUid())));
        assertEquals(at(e, 1).getSeatId(), mark(e, B2P06Support.key(2550) + "target"));
        assertEquals(3, mark(e, B2P06Support.key(2550) + "low"));
        assertEquals(5, mark(e, B2P06Support.key(2550) + "high"));
    }

    @Test
    void xiaHouMaoCuGuoSecondDodgeHurtsSelf() {
        GameEngine e = scene(1172, 117202L);
        Player o = me(e);
        o.getHand().add(c(117202, "杀", Suit.SPADE, 3));
        emit(e, TriggerTiming.CARD_DODGED, o, null, null, Phase.PLAY);
        assertEquals(1, mark(e, B2P06Support.key(2551) + "retry:"+me(e).getSeatId()), "首次被闪弃1牌并记重试");
        int hp0 = o.getHp();
        e.getState().removeGlobalMark("as:" + o.getSeatId() + ":2551");
        emit(e, TriggerTiming.CARD_DODGED, o, null, null, Phase.PLAY);
        assertEquals(hp0 - 1, o.getHp(), "再次被闪自伤1");
        assertEquals(0, mark(e, B2P06Support.key(2551) + "retry:"+me(e).getSeatId()));
    }
}
