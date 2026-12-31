package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.skill.ConversionStateMachine;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import com.sgsreplica.core.sgs.skill.YinLeiSupport;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-2b P3 阴包 8 将（cid 90-97）逐将行为测试。 */
class YinHeroesB12bTest {

    @Test
    void yanYanJuZhanYangDrawsBothBansAttackerAndFlipsToYin() {
        GameEngine e = B12bSupport.engine(1001L, 90);
        Player owner = B12bSupport.seat(e, 0);
        Player attacker = B12bSupport.seat(e, 1);
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_juzhan_yang", B12aSupport.ok());
        B12aSupport.setTurn(e, attacker, Phase.PLAY);
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        B12bSupport.hand(e, attacker, sha);
        int ownBefore = owner.getHand().size();
        int atkBefore = attacker.getHand().size();
        e.playCard(sha.getUid(), List.of(owner.getSeatId()));
        assertEquals(ownBefore + 1, owner.getHand().size());
        assertEquals(atkBefore, attacker.getHand().size());
        assertTrue(YinLeiSupport.isUseBanned(e.getState(), attacker, owner));
        assertTrue(ConversionStateMachine.isYin(e.getState(), owner.getSeatId(), 141));
    }

    @Test
    void yanYanJuZhanYinTakesCardBansSelfAndFlipsBack() {
        GameEngine e = B12bSupport.engine(1002L, 90);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        ConversionStateMachine.setMode(e.getState(), owner.getSeatId(), 141, ConversionStateMachine.YIN);
        Card take = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_juzhan_yin", B12aSupport.ok())
                .on("yl_juzhan_take", B12aSupport.cardsPick(take.getUid()));
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        B12bSupport.hand(e, owner, sha);
        B12bSupport.hand(e, target, take);
        e.playCard(sha.getUid(), List.of(target.getSeatId()));
        assertTrue(B12bSupport.hasUid(owner.getHand(), take.getUid()));
        assertFalse(B12bSupport.hasUid(target.getHand(), take.getUid()));
        assertTrue(YinLeiSupport.isUseBanned(e.getState(), owner, target));
        assertTrue(ConversionStateMachine.isYang(e.getState(), owner.getSeatId(), 141));
    }

    @Test
    void yanYanDecliningJuZhanKeepsYangWithoutTurnLimit() {
        GameEngine e = B12bSupport.engine(1003L, 90);
        Player owner = B12bSupport.seat(e, 0);
        Player atk1 = B12bSupport.seat(e, 1);
        Player atk2 = B12bSupport.seat(e, 4);
        B12aSupport.setTurn(e, atk1, Phase.PLAY);
        Card sha1 = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card sha2 = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        B12bSupport.hand(e, atk1, sha1);
        B12bSupport.hand(e, atk2, sha2);
        B12aSupport.Scripted sc = B12aSupport.sc(e, owner.getSeatId());
        assertEquals(0, sc.countPurpose("ls_yes:yl_juzhan_yang"));
        e.playCard(sha1.getUid(), List.of(owner.getSeatId()));
        B12aSupport.setTurn(e, atk2, Phase.PLAY);
        e.playCard(sha2.getUid(), List.of(owner.getSeatId()));
        assertEquals(2, sc.countPurpose("ls_yes:yl_juzhan_yang"));
        assertEquals(ConversionStateMachine.YANG,
                ConversionStateMachine.getMode(e.getState(), owner.getSeatId(), 141));
        assertFalse(YinLeiSupport.isUseBanned(e.getState(), atk1, owner));
        assertFalse(YinLeiSupport.isUseBanned(e.getState(), atk2, owner));
    }

    @Test
    void wangPingFeiJunTakesHandOncePerPlayPhase() {
        GameEngine e = B12bSupport.engine(1010L, 91);
        Player owner = B12bSupport.seat(e, 0);
        Player rich = B12bSupport.seat(e, 1);
        Player poor = B12bSupport.seat(e, 2);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card cost = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card other = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        Card taken = B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND);
        B12bSupport.hand(e, owner, cost, other);
        B12bSupport.hand(e, rich, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB),
                B12bSupport.c(Card.SPELL_SHA, Suit.DIAMOND), taken);
        B12aSupport.sc(e, owner.getSeatId())
                .on("yl_feijun_cost", B12aSupport.cardsPick(cost.getUid()))
                .on("yl_feijun_opt", B12aSupport.act("take_hand"))
                .on("ls_seat:feijun", B12aSupport.seatPick(rich.getSeatId()))
                .on("yl_feijun_take", B12aSupport.cardsPick(taken.getUid()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_feijun", List.of(), List.of()));
        assertTrue(B12bSupport.hasUid(owner.getHand(), taken.getUid()));
        assertTrue(poor.getHand().isEmpty());
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "yl_feijun", List.of(), List.of()));
    }

    @Test
    void wangPingFeiJunStripsEquipmentFromHigherEquipTarget() {
        GameEngine e = B12bSupport.engine(1011L, 91);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card cost = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card eq = B12bSupport.equip(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON, Suit.CLUB);
        B12bSupport.hand(e, owner, cost);
        B12bSupport.hand(e, target, B12bSupport.c(Card.SPELL_SHA, Suit.HEART));
        B12bSupport.equipOn(target, eq);
        B12aSupport.sc(e, owner.getSeatId())
                .on("yl_feijun_cost", B12aSupport.cardsPick(cost.getUid()))
                .on("yl_feijun_opt", B12aSupport.act("strip_equip"))
                .on("ls_seat:feijun", B12aSupport.seatPick(target.getSeatId()))
                .on("yl_feijun_strip", B12aSupport.cardsPick(eq.getUid()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_feijun", List.of(), List.of()));
        assertEquals(0, target.getEquipmentCount());
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), eq.getUid()));
    }

    @Test
    void wangPingBingLveDrawsTwoForNewTargetOnly() {
        GameEngine e = B12bSupport.engine(1012L, 91);
        Player owner = B12bSupport.seat(e, 0);
        Player first = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card cost = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card taken = B12bSupport.c(Card.SPELL_TAO, Suit.HEART);
        B12bSupport.hand(e, owner, cost, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        B12bSupport.hand(e, first, taken, B12bSupport.c(Card.SPELL_SHA, Suit.SPADE),
                B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND));
        B12aSupport.sc(e, owner.getSeatId())
                .on("yl_feijun_cost", B12aSupport.cardsPick(cost.getUid()))
                .on("yl_feijun_opt", B12aSupport.act("take_hand"))
                .on("ls_seat:feijun", B12aSupport.seatPick(first.getSeatId()))
                .on("yl_feijun_take", B12aSupport.cardsPick(taken.getUid()));
        int before = owner.getHand().size();
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_feijun", List.of(), List.of()));
        assertEquals(before + 2, owner.getHand().size());
        assertTrue(e.getState().getGlobalMark("blh:" + owner.getSeatId() + ":" + first.getSeatId()) > 0);
    }

    @Test
    void luJiHuaiJuInitialThreePreventDamageAndDrawPhaseBonusOnly() {
        GameEngine e = B12bSupport.engine(1020L, 92);
        Player owner = B12bSupport.seat(e, 0);
        Player attacker = B12bSupport.seat(e, 1);
        assertEquals(3, owner.getMark("ju"));
        int hp = owner.getHp();
        e.dealDamage(owner, attacker, 1, "normal", null);
        assertEquals(hp, owner.getHp());
        assertEquals(2, owner.getMark("ju"));
        owner.setMark("ju", 1);
        B12aSupport.setTurn(e, owner, Phase.DRAW);
        int handBefore = owner.getHand().size();
        assertEquals(2, e.drawCards(owner, 1).size());
        assertEquals(handBefore + 2, owner.getHand().size());
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        int playBefore = owner.getHand().size();
        e.drawCards(owner, 1);
        assertEquals(playBefore + 1, owner.getHand().size());
    }

    @Test
    void luJiYiLiRemovesJuOrLosesHpToGrantJu() {
        GameEngine e = B12bSupport.engine(1021L, 92);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_yili", B12aSupport.ok())
                .on("yl_yili_opt", B12aSupport.act("ju"))
                .on("ls_seat:yili", B12aSupport.seatPick(target.getSeatId()));
        int juBefore = owner.getMark("ju");
        int targetJu = target.getMark("ju");
        int hpBefore = owner.getHp();
        B12bSupport.emitPhaseStart(e, owner, Phase.PLAY);
        assertEquals(juBefore - 1, owner.getMark("ju"));
        assertEquals(targetJu + 1, target.getMark("ju"));
        assertEquals(hpBefore, owner.getHp());
        owner.setMark("ju", 0);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_yili", B12aSupport.ok())
                .on("yl_yili_opt", B12aSupport.act("hp"))
                .on("ls_seat:yili", B12aSupport.seatPick(target.getSeatId()));
        B12bSupport.emitPhaseStart(e, owner, Phase.PLAY);
        assertEquals(hpBefore - 1, owner.getHp());
        assertEquals(targetJu + 2, target.getMark("ju"));
    }

    @Test
    void luJiZhengLunSkipsDrawForJuWhenAccepted() {
        GameEngine e = B12bSupport.engine(1022L, 92);
        Player owner = B12bSupport.seat(e, 0);
        owner.setMark("ju", 0);
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_zhenglun", B12aSupport.ok());
        B12aSupport.setTurn(e, owner, Phase.JUDGE);
        int before = owner.getHand().size();
        assertEquals(Phase.DRAW, e.step());
        assertEquals(Phase.PLAY, e.step());
        assertEquals(before, owner.getHand().size());
        assertEquals(1, owner.getMark("ju"));
        owner.setMark("ju", 0);
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_zhenglun", RequestDecision.pass());
        B12aSupport.setTurn(e, owner, Phase.JUDGE);
        e.step();
        e.step();
        assertEquals(before + 2, owner.getHand().size());
        assertEquals(0, owner.getMark("ju"));
    }

    @Test
    void sunLiangKuiZhuDrawModeGivesUpToXPlayersOneCard() {
        GameEngine e = B12bSupport.engine(1030L, 93);
        Player owner = B12bSupport.seat(e, 0);
        Player a = B12bSupport.seat(e, 1);
        Player b = B12bSupport.seat(e, 2);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_kuizhu", B12aSupport.ok())
                .on("yl_kuizhu_opt", B12aSupport.act("draw"))
                .on("ls_multiSeat:kuizhu",
                        new RequestDecision(List.of(), List.of(a.getSeatId(), b.getSeatId()), "ok"));
        int aBefore = a.getHand().size();
        int bBefore = b.getHand().size();
        B12bSupport.emitPhaseEnd(e, owner, Phase.DISCARD,
                List.of(B12bSupport.c(Card.SPELL_SHA, Suit.SPADE), B12bSupport.c(Card.SPELL_SHA, Suit.CLUB)));
        assertEquals(aBefore + 1, a.getHand().size());
        assertEquals(bBefore + 1, b.getHand().size());
    }

    @Test
    void sunLiangKuiZhuDamageModeSubsetSumLosesHpWhenTwoOrMore() {
        GameEngine e = B12bSupport.engine(1031L, 93);
        Player owner = B12bSupport.seat(e, 0);
        for (int i = 1; i < 5; i++) {
            B12bSupport.seat(e, i).setHp(2);
        }
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_kuizhu", B12aSupport.ok())
                .on("yl_kuizhu_opt", B12aSupport.act("damage"));
        int ownerHp = owner.getHp();
        int otherHpBefore = 0;
        for (int i = 1; i < 5; i++) {
            otherHpBefore += B12bSupport.seat(e, i).getHp();
        }
        B12bSupport.emitPhaseEnd(e, owner, Phase.DISCARD, List.of(
                B12bSupport.c(Card.SPELL_SHA, Suit.SPADE), B12bSupport.c(Card.SPELL_SHA, Suit.CLUB),
                B12bSupport.c(Card.SPELL_SHA, Suit.HEART), B12bSupport.c(Card.SPELL_SHA, Suit.DIAMOND)));
        assertEquals(ownerHp - 1, owner.getHp());
        int otherHpAfter = 0;
        for (int i = 1; i < 5; i++) {
            otherHpAfter += B12bSupport.seat(e, i).getHp();
        }
        assertEquals(2, otherHpBefore - otherHpAfter);
    }

    @Test
    void sunLiangCheZhengProhibitsOutOfRangeAndDiscardsAtPlayEnd() {
        GameEngine e = B12bSupport.engine(1032L, 93);
        Player owner = B12bSupport.seat(e, 0);
        Player far = B12bSupport.seat(e, 2);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        assertTrue(e.isTargetProhibited(owner, far, sha, true));
        assertFalse(e.isTargetProhibited(owner, B12bSupport.seat(e, 1), sha, true));
        Card discard = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, far, discard);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_seat:chezheng", B12aSupport.seatPick(far.getSeatId()))
                .on("yl_chezheng_discard", B12aSupport.cardsPick(discard.getUid()));
        B12bSupport.emitPhaseStart(e, owner, Phase.PLAY);
        B12bSupport.emitPhaseEnd(e, owner, Phase.PLAY, List.of());
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), discard.getUid()));
    }

    @Test
    void sunLiangLiJunLordWuShaSettledTransfersAndDraws() {
        GameEngine e = B12bSupport.engine(1033L, 93);
        Player owner = B12bSupport.seat(e, 0);
        Player src = B12bSupport.seat(e, 1);
        owner.setIdentity(Identity.LORD);
        src.setGenderCountryOverride(1, 3);
        B12aSupport.setTurn(e, src, Phase.PLAY);
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        e.getState().getDiscardPile().add(sha);
        B12aSupport.sc(e, src.getSeatId()).on("ls_yes:yl_lijian_give", B12aSupport.ok());
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_lijian_draw", B12aSupport.ok());
        int srcBefore = src.getHand().size();
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(src).setTarget(src).setCard(sha).setPurpose("card_settled"));
        assertTrue(B12bSupport.hasUid(owner.getHand(), sha.getUid()));
        assertFalse(B12bSupport.hasUid(e.getState().getDiscardPile(), sha.getUid()));
        assertEquals(srcBefore + 1, src.getHand().size());
        assertEquals(1, YinLeiSupport.getTurnMark(e.getState(), "lj:" + src.getSeatId()));
        owner.setIdentity(Identity.REBEL);
        Card sha2 = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        e.getState().getDiscardPile().add(sha2);
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(src).setTarget(src).setCard(sha2).setPurpose("card_settled"));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), sha2.getUid()));
    }

    @Test
    void wangJiQiZhiDiscardsNonTargetCardAndDrawsOne() {
        GameEngine e = B12bSupport.engine(1040L, 94);
        Player owner = B12bSupport.seat(e, 0);
        Player victim = B12bSupport.seat(e, 2);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card discard = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, victim, discard);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_qizhi", B12aSupport.ok())
                .on("ls_seat:qizhi", B12aSupport.seatPick(victim.getSeatId()))
                .on("yl_qizhi_discard", B12aSupport.cardsPick(discard.getUid()));
        int victimBefore = victim.getHand().size();
        B12bSupport.emitTargetSelected(e, owner, B12bSupport.seat(e, 1),
                B12bSupport.c(Card.SPELL_SHA, Suit.SPADE), List.of(1));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), discard.getUid()));
        assertEquals(victimBefore, victim.getHand().size());
        assertEquals(1, YinLeiSupport.getTurnMark(e.getState(), "qz:" + owner.getSeatId()));
        B12bSupport.emitTargetSelected(e, owner, B12bSupport.seat(e, 1),
                B12bSupport.equip(com.sgsreplica.core.sgs.model.EquipSlot.WEAPON, Suit.CLUB), List.of(1));
        assertEquals(1, YinLeiSupport.getTurnMark(e.getState(), "qz:" + owner.getSeatId()));
    }

    @Test
    void wangJiQiZhiCountsEachTargetSelectedOfMultiTargetCard() {
        GameEngine e = B12bSupport.engine(1041L, 94);
        Player owner = B12bSupport.seat(e, 0);
        Player victim = B12bSupport.seat(e, 3);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        B12bSupport.hand(e, victim, B12bSupport.c(Card.SPELL_SHA, Suit.HEART),
                B12bSupport.c(Card.SPELL_SHA, Suit.CLUB), B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND));
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_qizhi", B12aSupport.ok(), B12aSupport.ok())
                .on("ls_seat:qizhi", B12aSupport.seatPick(victim.getSeatId()),
                        B12aSupport.seatPick(victim.getSeatId()))
                .on("yl_qizhi_discard", B12aSupport.cardsPick(victim.getHand().get(0).getUid()),
                        B12aSupport.cardsPick(victim.getHand().get(1).getUid()));
        Card aoe = B12bSupport.c(Card.SPELL_NANMAN, Suit.SPADE);
        B12bSupport.emitTargetSelected(e, owner, B12bSupport.seat(e, 1), aoe, List.of(1, 2, 3));
        B12bSupport.emitTargetSelected(e, owner, B12bSupport.seat(e, 2), aoe, List.of(1, 2, 3));
        assertEquals(2, YinLeiSupport.getTurnMark(e.getState(), "qz:" + owner.getSeatId()));
    }

    @Test
    void wangJiJinQuDrawsTwoAndDiscardsDownToQiZhiCount() {
        GameEngine e = B12bSupport.engine(1042L, 94);
        Player owner = B12bSupport.seat(e, 0);
        YinLeiSupport.addTurnMark(e.getState(), "qz:" + owner.getSeatId(), 1);
        for (int i = 0; i < 4; i++) {
            B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        }
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_jinqu", B12aSupport.ok());
        B12bSupport.emitPhaseEnd(e, owner, Phase.END, List.of());
        assertEquals(1, owner.getHand().size());
    }

    @Test
    void kuaiJiangJianJiangDrawsOneForLeastHandTarget() {
        GameEngine e = B12bSupport.engine(1050L, 95);
        Player owner = B12bSupport.seat(e, 0);
        Player least = B12bSupport.seat(e, 2);
        for (int i = 0; i < 4; i++) {
            B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        }
        for (int s : new int[]{1, 3, 4}) {
            for (int k = 0; k < 3; k++) {
                B12bSupport.hand(e, B12bSupport.seat(e, s), B12bSupport.c(Card.SPELL_SHA, Suit.HEART));
            }
        }
        B12bSupport.hand(e, least, B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND));
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_jianjiang", B12aSupport.ok());
        B12bSupport.emitTargetSelected(e, B12bSupport.seat(e, 1), owner,
                B12bSupport.c(Card.SPELL_SHA, Suit.SPADE), List.of(owner.getSeatId()));
        assertEquals(2, least.getHand().size());
        assertEquals(4, owner.getHand().size());
    }

    @Test
    void kuaiJiangJianJiangTiePicksFromTiedLeastPool() {
        GameEngine e = B12bSupport.engine(1051L, 95);
        Player owner = B12bSupport.seat(e, 0);
        Player tiedA = B12bSupport.seat(e, 1);
        Player tiedB = B12bSupport.seat(e, 3);
        for (int s : new int[]{0, 2, 4}) {
            for (int k = 0; k < 3; k++) {
                B12bSupport.hand(e, B12bSupport.seat(e, s), B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
            }
        }
        B12bSupport.hand(e, tiedA, B12bSupport.c(Card.SPELL_SHA, Suit.HEART));
        B12bSupport.hand(e, tiedB, B12bSupport.c(Card.SPELL_SHA, Suit.DIAMOND));
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_jianjiang", B12aSupport.ok())
                .on("ls_seat:jianjiang", B12aSupport.seatPick(tiedB.getSeatId()));
        B12bSupport.emitTargetSelected(e, tiedA, owner,
                B12bSupport.c(Card.SPELL_SHA, Suit.SPADE), List.of(owner.getSeatId()));
        assertEquals(1, tiedA.getHand().size());
        assertEquals(2, tiedB.getHand().size());
    }

    @Test
    void kuaiShenShiYangGivesDamageFlipsAndOncePerTurn() {
        GameEngine e = B12bSupport.engine(1052L, 95);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card given = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, owner, given);
        for (int i = 0; i < 3; i++) {
            B12bSupport.hand(e, target, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        }
        B12aSupport.sc(e, owner.getSeatId()).on("yl_shenshi_give", B12aSupport.cardsPick(given.getUid()));
        int hp = target.getHp();
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_shenshi_yang",
                List.of(target.getSeatId()), List.of()));
        assertTrue(B12bSupport.hasUid(target.getHand(), given.getUid()));
        assertEquals(hp - 1, target.getHp());
        assertTrue(ConversionStateMachine.isYin(e.getState(), owner.getSeatId(), 151));
        assertTrue(e.getState().getGlobalMark(
                ConversionStateMachine.turnLimitKey(owner.getSeatId(), 151)) > 0);
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "yl_shenshi_yang",
                List.of(target.getSeatId()), List.of()));
    }

    @Test
    void kuaiShenShiYinGivesOwnCardAndDrawsToFourIfStillHeld() {
        GameEngine e = B12bSupport.engine(1053L, 95);
        Player owner = B12bSupport.seat(e, 0);
        Player source = B12bSupport.seat(e, 1);
        ConversionStateMachine.setMode(e.getState(), owner.getSeatId(), 151, ConversionStateMachine.YIN);
        Card own = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, owner, own);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_shenshi_yin", B12aSupport.ok())
                .on("yl_shenshi_give_yin", B12aSupport.cardsPick(own.getUid()));
        B12bSupport.emitDamageAfter(e, owner, source, 1);
        assertTrue(B12bSupport.hasUid(source.getHand(), own.getUid()));
        assertTrue(ConversionStateMachine.isYang(e.getState(), owner.getSeatId(), 151));
        String ssyKey = "ssy:" + owner.getSeatId() + ":" + own.getUid();
        assertEquals(source.getSeatId(), e.getState().getGlobalMark(ssyKey));
        B12aSupport.setTurn(e, source, Phase.PLAY);
        B12bSupport.emitTurnEnd(e, source);
        assertEquals(4, owner.getHand().size());
        assertFalse(e.getState().getGlobalMarks().containsKey(ssyKey));
    }

    @Test
    void kuaiShenShiYinDoesNotDrawWhenGivenCardWasLost() {
        GameEngine e = B12bSupport.engine(1054L, 95);
        Player owner = B12bSupport.seat(e, 0);
        Player source = B12bSupport.seat(e, 1);
        ConversionStateMachine.setMode(e.getState(), owner.getSeatId(), 151, ConversionStateMachine.YIN);
        Card own = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, owner, own);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_shenshi_yin", B12aSupport.ok())
                .on("yl_shenshi_give_yin", B12aSupport.cardsPick(own.getUid()));
        B12bSupport.emitDamageAfter(e, owner, source, 1);
        source.getHand().remove(own);
        int before = owner.getHand().size();
        B12aSupport.setTurn(e, source, Phase.PLAY);
        B12bSupport.emitTurnEnd(e, source);
        assertEquals(before, owner.getHand().size());
    }

    @Test
    void xuYouChengLveYangDrawsOneDiscardsTwoAndUnlocksSuit() {
        GameEngine e = B12bSupport.engine(1060L, 96);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card spade1 = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card spade2 = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card heart = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, owner, spade1, spade2, heart);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_chenglve", B12aSupport.ok())
                .on("yl_chenglve_discard", B12aSupport.cardsPick(spade1.getUid(), spade2.getUid()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_chenglve", List.of(), List.of()));
        assertEquals(2, owner.getHand().size());
        assertTrue(YinLeiSupport.isSuitUnlimited(e.getState(), owner, spade1));
        assertFalse(YinLeiSupport.isSuitUnlimited(e.getState(), owner, heart));
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(owner, spade1));
        assertTrue(ConversionStateMachine.isYin(e.getState(), owner.getSeatId(), 152));
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "yl_chenglve", List.of(), List.of()));
    }

    @Test
    void xuYouChengLveYinDrawsTwoDiscardsOneAndFlipsBack() {
        GameEngine e = B12bSupport.engine(1061L, 96);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        ConversionStateMachine.setMode(e.getState(), owner.getSeatId(), 152, ConversionStateMachine.YIN);
        Card c1 = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        Card c2 = B12bSupport.c(Card.SPELL_SHA, Suit.DIAMOND);
        Card c3 = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, owner, c1, c2, c3);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_chenglve", B12aSupport.ok())
                .on("yl_chenglve_discard", B12aSupport.cardsPick(c1.getUid()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_chenglve", List.of(), List.of()));
        assertEquals(4, owner.getHand().size());
        assertTrue(ConversionStateMachine.isYang(e.getState(), owner.getSeatId(), 152));
    }

    @Test
    void xuYouShiCaiPutsNewKindToTopAndDrawsOne() {
        GameEngine e = B12bSupport.engine(1062L, 96);
        Player owner = B12bSupport.seat(e, 0);
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card sha2 = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        Card trick = B12bSupport.c(Card.SPELL_GUOHE, Suit.HEART);
        e.getState().getDiscardPile().add(sha);
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_shicai", B12aSupport.ok(), B12aSupport.ok());
        int before = owner.getHand().size();
        int deckBefore = e.getState().getDrawPile().size();
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(owner).setTarget(owner).setCard(sha).setPurpose("card_settled"));
        // 寸目锁定从牌堆底摸牌：恃才置顶的 sha 留在牌堆顶，摸到手的是牌堆底牌
        assertFalse(B12bSupport.hasUid(owner.getHand(), sha.getUid()));
        assertEquals(sha.getUid(), e.getState().getDrawPile().peekTopCards(1).get(0).getUid());
        assertEquals(before + 1, owner.getHand().size());
        assertEquals(deckBefore, e.getState().getDrawPile().size());
        e.getState().getDiscardPile().add(sha2);
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(owner).setTarget(owner).setCard(sha2).setPurpose("card_settled"));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), sha2.getUid()));
        e.getState().getDiscardPile().add(trick);
        e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                .setActor(owner).setTarget(owner).setCard(trick).setPurpose("card_settled"));
        assertEquals(trick.getUid(), e.getState().getDrawPile().peekTopCards(1).get(0).getUid());
        assertEquals(before + 2, owner.getHand().size());
    }

    @Test
    void xuYouCunMuDrawsFromBottomWithoutTouchingJudgeTop() {
        GameEngine e = B12bSupport.engine(1063L, 96);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.DRAW);
        Card bottom = e.getState().getDrawPile().snapshot().get(0);
        Card top = e.getState().getDrawPile().peekTopCards(1).get(0);
        List<Card> drawn = e.drawCards(owner, 1);
        assertEquals(bottom.getUid(), drawn.get(0).getUid());
        assertEquals(top.getUid(), e.getState().getDrawPile().peekTopCards(1).get(0).getUid());
    }

    @Test
    void luZhiMingRenInitialRenAndEndPhaseReplacement() {
        GameEngine e = B12bSupport.engine(1070L, 97);
        Player owner = B12bSupport.seat(e, 0);
        assertEquals(1, owner.getOutsideCardsForSkill(155).size());
        Card ren = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        Card newRen = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        B12bSupport.replaceOutside(e, owner, 155, ren);
        B12bSupport.hand(e, owner, newRen);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_mingren", B12aSupport.ok())
                .on("yl_mingren_replace", B12aSupport.cardsPick(newRen.getUid()));
        B12aSupport.setTurn(e, owner, Phase.END);
        B12bSupport.emitPhaseEnd(e, owner, Phase.END, List.of());
        assertEquals(1, owner.getOutsideCardsForSkill(155).size());
        assertEquals(newRen.getUid(), owner.getOutsideCardsForSkill(155).get(0).getUid());
        assertTrue(B12bSupport.hasUid(owner.getHand(), ren.getUid()));
    }

    @Test
    void luZhiZhenLiangYangDiscardsSameColorXDamagesAndFlips() {
        GameEngine e = B12bSupport.engine(1071L, 97);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        owner.setHp(1);
        target.setHp(3);
        Card ren = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.replaceOutside(e, owner, 155, ren);
        Card red1 = B12bSupport.c(Card.SPELL_SHA, Suit.DIAMOND);
        Card red2 = B12bSupport.c(Card.SPELL_TAO, Suit.HEART);
        Card black = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        B12bSupport.hand(e, owner, red1, red2, black);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_zhenliang_yang", B12aSupport.ok())
                .on("ls_seat:zhenliang", B12aSupport.seatPick(target.getSeatId()))
                .on("yl_zhenliang_cost", B12aSupport.cardsPick(red1.getUid(), red2.getUid()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_zhenliang_yang",
                List.of(target.getSeatId()), List.of()));
        assertEquals(2, target.getHp());
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), red1.getUid()));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), red2.getUid()));
        assertTrue(B12bSupport.hasUid(owner.getHand(), black.getUid()));
        assertTrue(ConversionStateMachine.isYin(e.getState(), owner.getSeatId(), 156));
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "yl_zhenliang_yang",
                List.of(target.getSeatId()), List.of()));
    }

    @Test
    void luZhiZhenLiangYangInsufficientSameColorCardsDealsNoDamage() {
        GameEngine e = B12bSupport.engine(1072L, 97);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        owner.setHp(1);
        target.setHp(3);
        B12bSupport.replaceOutside(e, owner, 155, B12bSupport.c(Card.SPELL_SHA, Suit.HEART));
        B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.DIAMOND));
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_zhenliang_yang", B12aSupport.ok());
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "yl_zhenliang_yang",
                List.of(target.getSeatId()), List.of()));
        assertEquals(3, target.getHp());
        assertTrue(ConversionStateMachine.isYang(e.getState(), owner.getSeatId(), 156));
    }

    @Test
    void luZhiZhenLiangYinOutsideTurnSameKindDrawsAndFlipsBack() {
        GameEngine e = B12bSupport.engine(1073L, 97);
        Player owner = B12bSupport.seat(e, 0);
        Player helper = B12bSupport.seat(e, 2);
        B12bSupport.replaceOutside(e, owner, 155, B12bSupport.c(Card.SPELL_GUOHE, Suit.HEART));
        ConversionStateMachine.setMode(e.getState(), owner.getSeatId(), 156, ConversionStateMachine.YIN);
        B12aSupport.setTurn(e, B12bSupport.seat(e, 1), Phase.PLAY);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_zhenliang_yin", B12aSupport.ok())
                .on("ls_seat:zhenliang_yin", B12aSupport.seatPick(helper.getSeatId()));
        int helperBefore = helper.getHand().size();
        e.getSkillEngine().notifyCardToDiscard(
                B12bSupport.c(Card.SPELL_SHUNSHOU, Suit.CLUB), owner, "test_played");
        assertEquals(helperBefore + 1, helper.getHand().size());
        assertTrue(ConversionStateMachine.isYang(e.getState(), owner.getSeatId(), 156));
        ConversionStateMachine.setMode(e.getState(), owner.getSeatId(), 156, ConversionStateMachine.YIN);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        int helperAfter = helper.getHand().size();
        e.getSkillEngine().notifyCardToDiscard(
                B12bSupport.c(Card.SPELL_SHUNSHOU, Suit.SPADE), owner, "test_played");
        assertEquals(helperAfter, helper.getHand().size());
        assertTrue(ConversionStateMachine.isYin(e.getState(), owner.getSeatId(), 156));
    }
}
