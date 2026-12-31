package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.DamageContext;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3b P3：220 神华佗、221 神黄忠、222 神庞统、223 神钟会、224 神孙权、226 神曹丕测试。 */
class B13bShen220To226Test {
    @Test
    void jingYuDrawsOncePerSkillPerRoundAndExcludesItself() {
        GameEngine e = ShenTestSupport.scene(160101L,
                B13bSupport.heroWith(220, "神华佗", 3, 342), true);
        Player owner = e.getState().getSeatById(1);
        AbstractSkill probeA = new AbstractSkill("jyProbeA", "探针甲", 996101, Set.of(SkillTag.TRIGGERED), 20,
                TriggerTiming.ACTIVE_SKILL) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getPurpose() != null && ctx.getPurpose().startsWith("pA");
            }

            @Override
            public void onTrigger(SkillContext ctx) {
            }
        };
        AbstractSkill probeB = new AbstractSkill("jyProbeB", "探针乙", 996102, Set.of(SkillTag.TRIGGERED), 20,
                TriggerTiming.ACTIVE_SKILL) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return ctx.getPurpose() != null && ctx.getPurpose().startsWith("pB");
            }

            @Override
            public void onTrigger(SkillContext ctx) {
            }
        };
        e.getSkillEngine().registerSkill(2, probeA);
        e.getSkillEngine().registerSkill(2, probeB);
        int h0 = owner.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.ACTIVE_SKILL, new SkillContext(e, TriggerTiming.ACTIVE_SKILL)
                .setActor(e.getState().getSeatById(2)).setPurpose("pA_once"));
        assertEquals(h0 + 1, owner.getHand().size(), "其他技能首次发动静域摸 1");
        e.getSkillEngine().emit(TriggerTiming.ACTIVE_SKILL, new SkillContext(e, TriggerTiming.ACTIVE_SKILL)
                .setActor(e.getState().getSeatById(2)).setPurpose("pA_again"));
        assertEquals(h0 + 1, owner.getHand().size(), "同一技能每轮限一次静域摸牌");
        e.getSkillEngine().emit(TriggerTiming.ACTIVE_SKILL, new SkillContext(e, TriggerTiming.ACTIVE_SKILL)
                .setActor(e.getState().getSeatById(2)).setPurpose("pB_once"));
        assertEquals(h0 + 2, owner.getHand().size(), "不同技能各自每轮可触发一次静域");
        e.getState().setRound(e.getState().getRound() + 1);
        e.getSkillEngine().emit(TriggerTiming.ACTIVE_SKILL, new SkillContext(e, TriggerTiming.ACTIVE_SKILL)
                .setActor(e.getState().getSeatById(2)).setPurpose("pA_next"));
        assertEquals(h0 + 3, owner.getHand().size(), "新一轮可再次触发静域");
        assertEquals(0, e.getState().getGlobalMark("jyR:1:342"), "静域自身不计入摸牌技能");
    }

    @Test
    void lvXinGivesOneCardAndRejectsSecondUseInSameTurn() {
        GameEngine e = ShenTestSupport.scene(160102L,
                B13bSupport.heroWith(220, "神华佗", 3, 343), true);
        Player owner = e.getState().getSeatById(1);
        Player target = e.getState().getSeatById(2);
        owner.getHand().add(B13bSupport.card(161010, Card.SPELL_SHA, "杀", Suit.SPADE, 5));
        owner.getHand().add(B13bSupport.card(161011, Card.SPELL_TAO, "桃", Suit.HEART, 6));
        int targetHandBefore = target.getHand().size();
        assertTrue(e.triggerActiveSkill(1, "sn_lv_xin", List.of(2), List.of()));
        assertEquals(1, e.getState().getGlobalMark("tm:lvUsed:1"));
        assertTrue(target.getHand().size() > targetHandBefore, "滤心默认摸牌分支目标增加手牌");
        assertFalse(e.triggerActiveSkill(1, "sn_lv_xin", List.of(2), List.of()));
    }

    @Test
    void huanDaoLimitedFlipsBackGrantsPoolSkillAndLosesOldSkill() {
        GameEngine e = ShenTestSupport.scene(160103L,
                B13bSupport.heroWith(220, "神华佗", 3, 344), true);
        Player target = e.getState().getSeatById(2);
        target.setFaceDown(true);
        e.getSkillEngine().grantGeneralSkill(2, 53);
        assertTrue(e.triggerActiveSkill(1, "sn_huan_dao", List.of(2), List.of()));
        assertFalse(target.isFaceDown(), "寰道应复原翻面武将牌");
        assertTrue(target.getMark("hdGain") > 0);
        assertFalse(target.getActiveGeneralSkillIds().contains(53), "寰道应选择失去原有其他技能");
        assertEquals(1, target.getActiveGeneralSkillIds().size(), "仅保留新获得的技能");
        assertFalse(e.triggerActiveSkill(1, "sn_huan_dao", List.of(2), List.of()), "限定技不可二次发动");
    }

    @Test
    void lieQiongDiJiBonusDamageAndQiHaiSuitBanFilteredFromRequest() {
        GameEngine e = ShenTestSupport.scene(160104L,
                B13bSupport.heroWith(221, "神黄忠", 4, 345), true);
        Player owner = e.getState().getSeatById(1);
        Player target = e.getState().getSeatById(2);
        B13bSupport.chooseOption(e, "diji", 1);
        e.dealDamage(target, owner, 1);
        assertEquals(1, e.getState().getGlobalMark("lqDiji:" + target.getSeatId()), "地机击伤应留下 +1 标记");
        DamageContext dmg = new DamageContext(target, owner, 2, "normal", null);
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_BEFORE, new SkillContext(e, TriggerTiming.DAMAGE_BEFORE)
                .setActor(owner).setTarget(target).setDamage(dmg));
        assertEquals(3, dmg.getAmount());
        assertEquals(0, e.getState().getGlobalMark("lqDiji:" + target.getSeatId()), "下一次伤害后标记消耗");

        e.getState().setGlobalMark("suitBan:" + target.getSeatId() + ":" + Suit.HEART.ordinal(), 1);
        Card heart = B13bSupport.card(161020, 3, "桃", Suit.HEART, 3);
        Card spade = B13bSupport.card(161021, 1, "杀", Suit.SPADE, 5);
        target.getHand().addAll(List.of(heart, spade));
        e.setController(target.getSeatId(), (st, req) -> RequestDecision.ofCards(
                req.getCandidates().stream().map(Card::getUid).toList(), List.of()));
        Request req = Request.of(RequestType.PLAY, target.getSeatId(), target.getSeatId(), 0,
                List.of(heart, spade), 0, 2, Map.of());
        RequestDecision d = e.askController(target.getSeatId(), req);
        assertFalse(d.getSelectedCardUids().contains(heart.getUid()), "气海禁红桃应过滤候选且不让 AI 误选");
        assertTrue(d.getSelectedCardUids().contains(spade.getUid()));
    }

    @Test
    void zhanJueOption1DrawsAndNextShaDistanceAndResponseBoost() {
        GameEngine e = ShenTestSupport.scene(160105L,
                B13bSupport.heroWith(221, "神黄忠", 4, 346), true);
        Player owner = e.getState().getSeatById(1);
        owner.getHand().clear();
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(owner).setTarget(owner).setPhase(Phase.PLAY));
        assertEquals(owner.getHp(), owner.getHand().size(), "斩决选项 1 摸体力值张牌");
        Card sha = B13bSupport.card(161025, Card.SPELL_SHA, "杀", Suit.SPADE, 7);
        SkillContext lim = new SkillContext(e, TriggerTiming.CARD_LIMIT)
                .setActor(owner).setTarget(owner).setCard(sha).setPurpose("sha_distance");
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, lim);
        assertTrue(lim.getBoolean("shaDistanceUnlimited"));
        SkillContext resp = new SkillContext(e, TriggerTiming.CARD_RESPONSE_READY)
                .setActor(e.getState().getSeatById(2)).setTarget(owner).setCard(sha);
        e.getSkillEngine().emit(TriggerTiming.CARD_RESPONSE_READY, resp);
        assertTrue(resp.getBoolean("forbidShan"));
    }

    @Test
    void luanSuoBlocksVoluntaryHandDiscardInOwnTurnAndClearsAtTurnEnd() {
        GameEngine e = ShenTestSupport.scene(160106L,
                B13bSupport.heroWith(222, "神庞统", 1, 347), true);
        Player owner = e.getState().getSeatById(1);
        Player other = e.getState().getSeatById(2);
        Card c = B13bSupport.card(161030, 1, "杀", Suit.SPADE, 5);
        other.getHand().add(c);
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(owner).setTarget(owner));
        assertFalse(e.discardPlayerCard(other, c, "voluntary_discard"), "鸾锁回合内不能弃置手牌");
        assertTrue(other.getHand().contains(c));
        e.getSkillEngine().emit(TriggerTiming.TURN_END, new SkillContext(e, TriggerTiming.TURN_END)
                .setActor(owner).setTarget(owner));
        assertTrue(e.discardPlayerCard(other, c, "after_turn"), "回合结束后解除禁弃");
        assertFalse(other.getHand().contains(c));
    }

    @Test
    void fengLiaoConversionAlternatesTargetDrawThenFireDamage() {
        GameEngine e = ShenTestSupport.scene(160107L,
                B13bSupport.heroWith(222, "神庞统", 1, 348), true);
        Player owner = e.getState().getSeatById(1);
        Player target = e.getState().getSeatById(2);
        target.getHand().clear();
        int hpBefore = target.getHp();
        Card a = B13bSupport.card(161040, 1, "杀", Suit.SPADE, 3);
        Card b = B13bSupport.card(161041, 1, "杀", Suit.SPADE, 4);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                        .setActor(owner).setTarget(target).setCard(a).setTargetSeatIds(List.of(2)));
        assertEquals(1, target.getHand().size(), "凤燎阳：令其摸一张牌");
        assertEquals(hpBefore, target.getHp());
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                        .setActor(owner).setTarget(target).setCard(b).setTargetSeatIds(List.of(2)));
        assertEquals(hpBefore - 1, target.getHp(), "凤燎阴：造成 1 点火焰伤害");
        assertEquals(1, target.getHand().size());
    }

    @Test
    void kunYuRevivesFromDeathMovesFireCardOutAndCapsMaxHpAtOne() {
        GameEngine e = ShenTestSupport.scene(160108L,
                B13bSupport.heroWith(222, "神庞统", 1, 349), true);
        Player owner = e.getState().getSeatById(1);
        owner.setMaxHp(3);
        owner.setHp(2);
        Card fire = B13bSupport.card(161050, Card.SPELL_SHA, "火杀", Suit.HEART, 4).withNature("fire");
        e.getState().getDrawPile().addBottom(fire);
        int dpBefore = e.getState().getDrawPile().size();
        e.killPlayer(owner, 2);
        assertFalse(owner.isDead(), "鹍浴死亡时移出火属性伤害牌并复活");
        assertEquals(1, owner.getHp());
        assertEquals(1, owner.getMaxHp(), "鹍浴体力上限始终为 1");
        assertEquals(1, owner.getMark("kyCount"));
        assertEquals(dpBefore - 1, e.getState().getDrawPile().size());
        assertFalse(ShenFourSupportRef.inDiscard(e.getState(), fire), "移出游戏牌不入弃牌堆");

        // 边界：无火属性伤害牌时不可复活
        e.getState().getDrawPile().snapshot().stream()
                .filter(c -> "fire".equals(c.getNature()) || c.getName().contains("火杀"))
                .forEach(c -> e.getState().getDrawPile().removeCard(c));
        e.getState().getDiscardPile().removeIf(c -> "fire".equals(c.getNature()) || c.getName().contains("火杀"));
        e.killPlayer(owner, 2);
        assertTrue(owner.isDead(), "牌堆无火属性伤害牌时不能复活");
    }

    private static final class ShenFourSupportRef {
        static boolean inDiscard(com.sgsreplica.core.sgs.model.GameState st, Card c) {
            return st.getDiscardPile().stream().anyMatch(x -> x.getUid() == c.getUid());
        }
    }

    @Test
    void linJieDiscardsLastHandAddsDamageAndRemovesLin() {
        GameEngine e = ShenTestSupport.scene(160109L,
                B13bSupport.heroWith(223, "神钟会", 4, 508, 509), true);
        Player owner = e.getState().getSeatById(1);
        Player target = e.getState().getSeatById(2);
        Player src = e.getState().getSeatById(3);
        target.getHand().clear();
        target.getHand().add(B13bSupport.card(161060, 1, "杀", Suit.SPADE, 5));
        target.setMark("lin", 1);
        int hpBefore = target.getHp();
        e.dealDamage(target, src, 1);
        assertEquals(0, target.getHand().size(), "凛角色受伤先弃一张手牌");
        assertEquals(0, target.getMark("lin"), "弃空最后一张手牌后移去凛");
        assertEquals(hpBefore - 2, target.getHp(), "弃空后神钟会再造成 1 点伤害");
        owner.addMark("lin", 3);
        SkillContext lim = new SkillContext(e, TriggerTiming.CARD_LIMIT)
                .setActor(owner).setTarget(owner).setPurpose("hand_limit").setNumeric("handLimit", 4);
        e.getSkillEngine().emit(TriggerTiming.CARD_LIMIT, lim);
        assertEquals(7, lim.getNumeric("handLimit", 0), "独仗手牌上限 +凛数");
    }

    @Test
    void jiangHuoAwakensMovesAllLinAndGrantsLiShiWhichConsumesLin() {
        GameEngine e = ShenTestSupport.scene(160110L,
                B13bSupport.heroWith(223, "神钟会", 4, 508, 510), true);
        Player owner = e.getState().getSeatById(1);
        for (Player p : e.getState().getSeats()) {
            e.getState().setGlobalMark("jhDmg:" + p.getSeatId(), 1);
        }
        e.getState().getSeatById(2).setMark("lin", 2);
        e.getState().getSeatById(3).setMark("lin", 1);
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(owner).setTarget(owner));
        assertEquals(3, owner.getMark("lin"), "降祸把所有凛移到自己身上");
        assertFalse(owner.getActiveGeneralSkillIds().contains(508), "降祸后失去凛界");
        assertTrue(owner.getActiveGeneralSkillIds().contains(511), "降祸后获得立世");
        assertEquals(1, e.getState().getGlobalMark("awk:1:510"));
        int beforeLin = owner.getMark("lin");
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(owner).setTarget(owner).setPhase(Phase.END));
        assertEquals(beforeLin - 1, owner.getMark("lin"), "立世默认选项 1 失去 1 个凛");
        assertEquals(1, e.getState().getGlobalMark("lshiNl:2"), "立世选项 1 令其他角色标记非锁定技失效");
    }

    @Test
    void cangMingPlacesMingOutsideAndTurnStartReturnsItToHand() {
        GameEngine e = ShenTestSupport.scene(160111L,
                B13bSupport.heroWith(224, "神孙权", 4, 3764), true);
        Player owner = e.getState().getSeatById(1);
        for (Player p : e.getState().getSeats()) {
            for (Card old : p.removeOutsideGroup(3764)) {
                e.getState().getDiscardPile().add(old);
            }
        }
        Card c = B13bSupport.card(161070, Card.SPELL_TAO, "桃", Suit.HEART, 3);
        owner.getHand().add(c);
        assertTrue(e.putCardOutside(owner, 3764, c, "test_ming"));
        assertFalse(owner.getHand().contains(c));
        assertTrue(e.getState().toTraceString().contains(":out="));
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(owner).setTarget(owner));
        assertTrue(owner.getHand().contains(c), "回合开始收回自己武将牌上的溟");
        assertTrue(owner.getOutsideCardsForSkill(3764).isEmpty());
    }

    @Test
    void chouXiUsesMingCardNameOncePerTurnAndNoOtherNameAvailableBoundary() {
        GameEngine e = ShenTestSupport.scene(160112L,
                B13bSupport.heroWith(224, "神孙权", 4, 3765), true);
        Player owner = e.getState().getSeatById(1);
        for (Player p : e.getState().getSeats()) {
            p.removeOutsideGroup(3764);
        }
        Card mingSha = B13bSupport.card(161080, Card.SPELL_SHA, "杀", Suit.SPADE, 6);
        Player holder = e.getState().getSeatById(3);
        holder.getHand().add(mingSha);
        assertTrue(e.putCardOutside(holder, 3764, mingSha, "seed_ming"));
        Card mat = B13bSupport.card(161081, Card.SPELL_SHAN, "闪", Suit.CLUB, 9);
        owner.getHand().add(mat);
        assertTrue(e.triggerActiveSkill(1, "sn_chou_xi", List.of(), List.of()));
        assertEquals(1, e.getState().getGlobalMark("tm:cxNm:1:1"), "该牌名本回合已记录使用");
        assertFalse(e.triggerActiveSkill(1, "sn_chou_xi", List.of(), List.of()),
                "溟中只剩已用牌名时本回合不可再发动同名筹汐");
    }

    @Test
    void jiChaoAllOptionLocksUntilOwnerDealsThreeCumulativeDamage() {
        GameEngine e = ShenTestSupport.scene(160113L,
                B13bSupport.heroWith(224, "神孙权", 4, 3766), true);
        Player owner = e.getState().getSeatById(1);
        e.getState().getSeatById(2).getHand().add(B13bSupport.card(161090, 1, "杀", Suit.SPADE, 5));
        e.getState().getSeatById(3).getHand().add(B13bSupport.card(161091, 1, "杀", Suit.CLUB, 7));
        B13bSupport.chooseOption(e, "all", 1);
        assertTrue(e.triggerActiveSkill(1, "sn_ji_chao", List.of(), List.of()));
        assertEquals(1, owner.getMark("jcAllLock"));
        boolean anyOutside = e.getState().getSeats().stream()
                .anyMatch(p -> !p.getOutsideCardsForSkill(3764).isEmpty());
        assertTrue(anyOutside, "激潮选项 2 应把其他角色牌置入溟");
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(owner).setDamage(new DamageContext(
                        e.getState().getSeatById(2), owner, 2, "normal", null)));
        assertEquals(1, owner.getMark("jcAllLock"), "累计伤害 2 尚未达 3，选项 2 仍失效");
        e.getSkillEngine().emit(TriggerTiming.DAMAGE_AFTER, new SkillContext(e, TriggerTiming.DAMAGE_AFTER)
                .setActor(owner).setDamage(new DamageContext(
                        e.getState().getSeatById(2), owner, 1, "normal", null)));
        assertEquals(0, owner.getMark("jcAllLock"), "累计造成 3 点伤害后恢复选项 2");
    }

    @Test
    void yinZhiAppliesNonLockVoidTracksTurnGainAndClearsOnDamagingOwner() {
        GameEngine e = ShenTestSupport.scene(160114L,
                B13bSupport.heroWith(226, "神曹丕", 4, 3864), true);
        Player owner = e.getState().getSeatById(1);
        Player target = e.getState().getSeatById(2);
        owner.getHand().clear();
        assertTrue(e.triggerActiveSkill(1, "sn_yin_zhi", List.of(2), List.of()));
        assertEquals(1, owner.getHand().size(), "首次阴鸷 X=1 摸一张牌");
        assertEquals(1, e.getState().getGlobalMark("yzNlVoid:" + target.getSeatId()));
        assertEquals(1, e.getState().getGlobalMark("yzActive:" + target.getSeatId()));
        e.getSkillEngine().emit(TriggerTiming.TURN_START, new SkillContext(e, TriggerTiming.TURN_START)
                .setActor(target).setTarget(target));
        assertEquals(0, e.getState().getGlobalMark("yzNlVoid:" + target.getSeatId()),
                "非锁定技失效持续至目标回合开始");
        assertEquals(1, e.getState().getGlobalMark("yzOnlyGain:" + target.getSeatId()));
        e.dealDamage(owner, target, 1);
        assertEquals(0, e.getState().getGlobalMark("yzOnlyGain:" + target.getSeatId()),
                "目标对神曹丕造成伤害后限用效果消失");
        assertEquals(0, e.getState().getGlobalMark("yzActive:" + target.getSeatId()));
    }

    @Test
    void keMingPartTwoTracksTargetNextSkillDrawsAndConsumesPendingMark() {
        GameEngine e = ShenTestSupport.scene(160115L,
                B13bSupport.heroWith(226, "神曹丕", 4, 3865), true);
        Player owner = e.getState().getSeatById(1);
        Player target = e.getState().getSeatById(2);
        e.dealDamage(target, owner, 1);
        assertEquals(1, e.getState().getGlobalMark("kmPend:" + target.getSeatId()), "造伤后应挂刻名跟踪标记");
        e.getState().setPhase(Phase.PLAY);
        AbstractSkill probe = new AbstractSkill("kmProbe", "摸牌探针", 997001, Set.of(SkillTag.ACTIVE), 20,
                TriggerTiming.ACTIVE_SKILL) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                ctx.getEngine().drawCards(ctx.getOwner(), 1);
            }
        };
        e.getSkillEngine().registerSkill(target.getSeatId(), probe);
        int ownerHandBefore = owner.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.ACTIVE_SKILL, new SkillContext(e, TriggerTiming.ACTIVE_SKILL)
                .setActor(target).setTarget(target).setPurpose("km_probe"));
        assertEquals(0, e.getState().getGlobalMark("kmPend:" + target.getSeatId()),
                "目标下次发动技能后刻名标记须消费清除");
        assertTrue(owner.getHand().size() > ownerHandBefore, "目标因技能摸牌后神曹丕摸等量同名牌（至多 5）");
        assertTrue(e.getState().toTraceString().length() > 0);
    }
}
