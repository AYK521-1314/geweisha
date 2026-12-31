package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import com.sgsreplica.core.sgs.skill.YinLeiSupport;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-2b P3 雷包 8 将（cid 98-105，含衍生 165/169）逐将行为测试。 */
class LeiHeroesB12bTest {

    @Test
    void chenDaoWangLieFirstTwoOtherCardsIgnoreDistanceThenLoseBonus() {
        GameEngine e = B12bSupport.engine(2001L, 98);
        Player owner = B12bSupport.seat(e, 0);
        Player far = B12bSupport.seat(e, 2);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(owner, B12bSupport.c(Card.SPELL_SHA, Suit.SPADE)));
        Card sha1 = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        B12bSupport.hand(e, owner, sha1);
        B12bSupport.hand(e, far, B12bSupport.c(Card.SPELL_TAO, Suit.HEART),
                B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND));
        e.playCard(sha1.getUid(), List.of(far.getSeatId()));
        assertEquals(1, YinLeiSupport.getTurnMark(e.getState(), "wl_n:" + owner.getSeatId()));
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB)));
        Card guohe = B12bSupport.c(Card.SPELL_GUOHE, Suit.CLUB);
        B12bSupport.hand(e, owner, guohe);
        e.playCard(guohe.getUid(), List.of(far.getSeatId()));
        assertEquals(2, YinLeiSupport.getTurnMark(e.getState(), "wl_n:" + owner.getSeatId()));
        assertFalse(e.getSkillEngine().isShaDistanceUnlimited(owner, B12bSupport.c(Card.SPELL_SHA, Suit.HEART)));
        assertFalse(e.getSkillEngine().isTrickDistanceUnlimited(owner,
                B12bSupport.c(Card.SPELL_SHUNSHOU, Suit.HEART)));
    }

    @Test
    void chenDaoWangLieForbidResponseBansFurtherOtherTargetCardsInPhase() {
        GameEngine e = B12bSupport.engine(2002L, 98);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card sha1 = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        B12bSupport.hand(e, owner, sha1, sha);
        Card shan = B12bSupport.c(Card.SPELL_SHAN, Suit.HEART);
        B12bSupport.hand(e, target, shan);
        B12aSupport.Scripted targetSc = B12aSupport.sc(e, target.getSeatId());
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_wanglie", B12aSupport.ok());
        int hpBefore = target.getHp();
        e.playCard(sha1.getUid(), List.of(target.getSeatId()));
        assertEquals(hpBefore - 1, target.getHp());
        assertTrue(B12bSupport.hasUid(target.getHand(), shan.getUid()));
        assertTrue(targetSc.log.isEmpty());
        assertTrue(YinLeiSupport.isPhaseUseBanOthers(e.getState(), owner));
        assertTrue(e.isTargetProhibited(owner, target, sha, true));
        assertFalse(e.isTargetProhibited(owner, owner, sha, true));
        B12bSupport.emitPhaseEnd(e, owner, Phase.PLAY, List.of());
        YinLeiSupport.clearPhaseRestrictions(e.getState());
        assertFalse(YinLeiSupport.isPhaseUseBanOthers(e.getState(), owner));
    }

    @Test
    void chenDaoWangLieSelfOnlyCardDoesNotConsumeTwoCardQuota() {
        GameEngine e = B12bSupport.engine(2003L, 98);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card wuzhong = B12bSupport.c(Card.SPELL_WUZHONG, Suit.HEART);
        B12bSupport.hand(e, owner, wuzhong);
        B12aSupport.Scripted sc = B12aSupport.sc(e, owner.getSeatId());
        e.playCard(wuzhong.getUid(), List.of(owner.getSeatId()));
        assertEquals(0, YinLeiSupport.getTurnMark(e.getState(), "wl_n:" + owner.getSeatId()));
        assertEquals(0, sc.countPurpose("ls_yes:yl_wanglie"));
        assertEquals(2, owner.getHand().size());
    }

    @Test
    void zhuGeZhanZuiLunKeepsMatchedConditionCardsOnTop() {
        GameEngine e = B12bSupport.engine(2010L, 99);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.END);
        YinLeiSupport.addTurnMark(e.getState(), "zl_dmg:" + owner.getSeatId(), 1);
        B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        // 条件1(造成伤害)与条件2(未弃牌)满足，共2项；其余4角色0手牌使条件3不满足
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_zuilun", B12aSupport.ok());
        List<Card> topBefore = e.peekDrawPileTop(3);
        int deckBefore = e.getState().getDrawPile().size();
        B12bSupport.emitPhaseEnd(e, owner, Phase.END, List.of());
        assertEquals(deckBefore, e.getState().getDrawPile().size());
        List<Card> topAfter = e.peekDrawPileTop(2);
        assertEquals(topBefore.get(0).getUid(), topAfter.get(0).getUid());
        assertEquals(topBefore.get(1).getUid(), topAfter.get(1).getUid());
    }

    @Test
    void zhuGeZhanZuiLunNoConditionMetLosesHpWithAnotherRole() {
        GameEngine e = B12bSupport.engine(2011L, 99);
        Player owner = B12bSupport.seat(e, 0);
        Player other = B12bSupport.seat(e, 2);
        B12aSupport.setTurn(e, owner, Phase.END);
        for (int i = 0; i < 3; i++) {
            B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        }
        YinLeiSupport.addTurnMark(e.getState(), "zl_disc:" + owner.getSeatId(), 1);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_zuilun", B12aSupport.ok())
                .on("ls_seat:zuilun", B12aSupport.seatPick(other.getSeatId()));
        int ownerHp = owner.getHp();
        int otherHp = other.getHp();
        B12bSupport.emitPhaseEnd(e, owner, Phase.END, List.of());
        assertEquals(ownerHp - 1, owner.getHp());
        assertEquals(otherHp - 1, other.getHp());
    }

    @Test
    void zhuGeZhanFuYinFirstShaIneffectiveOncePerTurnOnlyWhenHandNotRicher() {
        GameEngine e = B12bSupport.engine(2012L, 99);
        Player owner = B12bSupport.seat(e, 0);
        Player attacker = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, attacker, Phase.PLAY);
        B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.HEART));
        for (int i = 0; i < 3; i++) {
            B12bSupport.hand(e, attacker, B12bSupport.c(Card.SPELL_SHA, Suit.SPADE));
        }
        int hp = owner.getHp();
        Card sha1 = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        B12bSupport.hand(e, attacker, sha1);
        e.playCard(sha1.getUid(), List.of(owner.getSeatId()));
        assertEquals(hp, owner.getHp());
        assertEquals(1, e.getState().getGlobalMark("fy:" + owner.getSeatId()));

        e.getSkillEngine().onTurnEnded(attacker);
        assertFalse(e.getState().getGlobalMark("fy:" + owner.getSeatId()) > 0);
        for (int i = 0; i < 4; i++) {
            B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_TAO, Suit.HEART));
        }
        SkillContext next = e.checkCardTargetIneffective(attacker, owner,
                B12bSupport.c(Card.SPELL_SHA, Suit.CLUB), "sha", false);
        assertFalse(next.getBoolean("ineffective"));
    }

    @Test
    void zhouFeiLiangYinCardMovedOutsideDrawsForHandRicherRole() {
        GameEngine e = B12bSupport.engine(2020L, 100);
        Player owner = B12bSupport.seat(e, 0);
        Player rich = B12bSupport.seat(e, 1);
        for (int i = 0; i < 3; i++) {
            B12bSupport.hand(e, rich, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        }
        Card moved = B12bSupport.c(Card.SPELL_TAO, Suit.HEART);
        B12bSupport.hand(e, rich, moved);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_liangyin_out", B12aSupport.ok())
                .on("ls_seat:liangyin", B12aSupport.seatPick(rich.getSeatId()));
        assertTrue(e.putCardOutside(rich, 167, moved, "test_out"));
        assertEquals(4, rich.getHand().size());
        assertFalse(B12bSupport.hasUid(rich.getHand(), moved.getUid()));
        assertEquals(1, rich.getOutsideCardsForSkill(167).size());
    }

    @Test
    void zhouFeiLiangYinReturnFromOutsideMakesHandPoorerRoleDiscard() {
        GameEngine e = B12bSupport.engine(2021L, 100);
        Player owner = B12bSupport.seat(e, 0);
        Player poor = B12bSupport.seat(e, 1);
        for (int i = 0; i < 3; i++) {
            B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        }
        Card drop = B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND);
        B12bSupport.hand(e, poor, drop);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_liangyin_in", B12aSupport.ok())
                .on("ls_seat:liangyin", B12aSupport.seatPick(poor.getSeatId()))
                .on("yl_liangyin_discard", B12aSupport.cardsPick(drop.getUid()));
        owner.getHand().add(B12bSupport.c(Card.SPELL_SHA, Suit.SPADE));
        assertTrue(e.putCardOutside(poor, 167, drop, "setup_out"));
        e.takeCardFromOutside(poor, 167, drop, "setup_in");
        // setup_out 时 poor 手牌0不触发 out 分支 askYes，但 script 有 out? 无 out purpose 时 pass 不触发
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), drop.getUid()));
        assertTrue(poor.getHand().isEmpty());
    }

    @Test
    void zhouFeiKongShengPrepareOutsideThenEndEquipsAndRecovers() {
        GameEngine e = B12bSupport.engine(2022L, 100);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PREPARE);
        Card weapon = B12bSupport.equip(EquipSlot.WEAPON, Suit.SPADE);
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, owner, weapon, sha);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_kongsheng", B12aSupport.ok(), B12aSupport.ok())
                .on("yl_kongsheng_put", B12aSupport.cardsPick(weapon.getUid(), sha.getUid()));
        B12bSupport.emitPhaseStart(e, owner, Phase.PREPARE);
        assertEquals(2, owner.getOutsideCardsForSkill(161).size());
        assertTrue(owner.getHand().isEmpty());

        B12bSupport.emitPhaseEnd(e, owner, Phase.END, List.of());
        assertTrue(owner.getEquipment(EquipSlot.WEAPON).isPresent());
        assertEquals(weapon.getUid(), owner.getEquipment(EquipSlot.WEAPON).get().getCard().getUid());
        assertTrue(B12bSupport.hasUid(owner.getHand(), sha.getUid()));
        assertTrue(owner.getOutsideCardsForSkill(161).isEmpty());
    }

    @Test
    void luKangQianJieBlocksChainDelayedTrickAndPindianTarget() {
        GameEngine e = B12bSupport.engine(2030L, 101);
        Player owner = B12bSupport.seat(e, 0);
        Player other = B12bSupport.seat(e, 1);
        assertFalse(e.trySetChained(owner, true, "test_chain"));
        assertFalse(owner.isChained());
        assertTrue(e.trySetChained(other, true, "test_chain_other"));
        assertTrue(other.isChained());

        Card lebu = B12bSupport.c(Card.SPELL_LEBU, Suit.HEART);
        assertTrue(e.isTargetProhibited(other, owner, lebu, true));
        assertTrue(e.getSkillEngine().isPindianTargetProhibited(owner));
        assertFalse(e.getSkillEngine().isPindianTargetProhibited(other));
        e.trySetChained(owner, true, "again");
        assertTrue(e.trySetChained(owner, false, "un_chain_allowed"));
    }

    @Test
    void luKangJueYanWeaponAbolishesSlotAndAddsThreeShaUsesOnce() {
        GameEngine e = B12bSupport.engine(2031L, 101);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card weapon = B12bSupport.equip(EquipSlot.WEAPON, Suit.CLUB);
        B12bSupport.equipOn(owner, weapon);
        B12aSupport.sc(e, owner.getSeatId()).on("yl_jueyan_opt", B12aSupport.act("weapon"));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_jueyan", List.of(), List.of()));
        assertTrue(e.isEquipSlotAbolished(owner, EquipSlot.WEAPON));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), weapon.getUid()));
        assertEquals(1 + 3, e.getSkillEngine().queryShaLimit(owner, null, 1));
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "yl_jueyan", List.of(), List.of()));
    }

    @Test
    void luKangJueYanHorseAbolishesBothHorsesAndArmorModeDrawsThree() {
        GameEngine e = B12bSupport.engine(2032L, 101);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        B12bSupport.equipOn(owner, B12bSupport.equip(EquipSlot.HORSE_MINUS, Suit.SPADE));
        B12bSupport.equipOn(owner, B12bSupport.equip(EquipSlot.HORSE_PLUS, Suit.HEART));
        B12aSupport.sc(e, owner.getSeatId()).on("yl_jueyan_opt", B12aSupport.act("horse"));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_jueyan", List.of(), List.of()));
        assertTrue(e.isEquipSlotAbolished(owner, EquipSlot.HORSE_MINUS));
        assertTrue(e.isEquipSlotAbolished(owner, EquipSlot.HORSE_PLUS));
        assertTrue(YinLeiSupport.isDistanceUnlimited(e.getState(), owner));
        assertFalse(owner.isEquipZoneFullyAbolished());

        GameEngine e2 = B12bSupport.engine(2033L, 101);
        Player owner2 = B12bSupport.seat(e2, 0);
        B12aSupport.setTurn(e2, owner2, Phase.PLAY);
        int before = owner2.getHand().size();
        B12aSupport.sc(e2, owner2.getSeatId()).on("yl_jueyan_opt", B12aSupport.act("armor"));
        assertTrue(e2.triggerActiveSkill(owner2.getSeatId(), "yl_jueyan", List.of(), List.of()));
        assertEquals(before + 3, owner2.getHand().size());
        assertEquals(owner2.getHp() + 3, e2.getHandLimit(owner2));
    }

    @Test
    void luKangJueYanTreasureGrantsJizhiOnlyUntilTurnEnd() {
        GameEngine e = B12bSupport.engine(2034L, 101);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        B12aSupport.sc(e, owner.getSeatId()).on("yl_jueyan_opt", B12aSupport.act("treasure"));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_jueyan", List.of(), List.of()));
        assertTrue(e.isEquipSlotAbolished(owner, EquipSlot.TREASURE));
        assertTrue(owner.getActiveGeneralSkillIds().contains(39));
        e.getSkillEngine().onTurnEnded(owner);
        assertFalse(owner.getActiveGeneralSkillIds().contains(39));
    }

    @Test
    void luKangPoShiAwakensWhenEquipZoneFullyAbolishedAndGrantsHuaRou() {
        GameEngine e = B12bSupport.engine(2035L, 101);
        Player owner = B12bSupport.seat(e, 0);
        for (EquipSlot slot : EquipSlot.values()) {
            assertTrue(e.abolishEquipSlot(owner, slot, "test_all"));
        }
        assertTrue(owner.isEquipZoneFullyAbolished());
        B12aSupport.setTurn(e, owner, Phase.PREPARE);
        int maxBefore = owner.getMaxHp();
        B12bSupport.emitPhaseStart(e, owner, Phase.PREPARE);
        assertEquals(maxBefore - 1, owner.getMaxHp());
        assertEquals(owner.getMaxHp(), owner.getHand().size());
        assertFalse(owner.getActiveGeneralSkillIds().contains(163));
        assertTrue(owner.getActiveGeneralSkillIds().contains(165));
        assertFalse(owner.isDead());
    }

    @Test
    void haoZhaoZhenGuTwoStageAdjustsHandAndClearsAfterTargetTurnEnd() {
        GameEngine e = B12bSupport.engine(2040L, 102);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, owner, Phase.END);
        for (int i = 0; i < 5; i++) {
            B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        }
        B12bSupport.hand(e, target, B12bSupport.c(Card.SPELL_TAO, Suit.HEART));
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_zhengu", B12aSupport.ok())
                .on("ls_seat:zhengu", B12aSupport.seatPick(target.getSeatId()));
        B12bSupport.emitPhaseStart(e, owner, Phase.END);
        emitTurnEndFor(e, B12bSupport.seat(e, 2));
        assertEquals(1, target.getHand().size());
        emitTurnEndFor(e, owner);
        assertEquals(5, target.getHand().size());

        for (int i = 0; i < 3; i++) {
            B12bSupport.hand(e, target, B12bSupport.c(Card.SPELL_SHA, Suit.SPADE));
        }
        assertEquals(8, target.getHand().size());
        emitTurnEndFor(e, target);
        assertEquals(5, target.getHand().size());
        assertEquals(0, e.getState().getGlobalMark("zg_t:" + owner.getSeatId()));
    }

    @Test
    void haoZhaoZhenGuDiscardsExcessWhenTargetHandRicher() {
        GameEngine e = B12bSupport.engine(2041L, 102);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, owner, Phase.END);
        B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        for (int i = 0; i < 4; i++) {
            B12bSupport.hand(e, target, B12bSupport.c(Card.SPELL_TAO, Suit.HEART));
        }
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_zhengu", B12aSupport.ok())
                .on("ls_seat:zhengu", B12aSupport.seatPick(target.getSeatId()));
        B12bSupport.emitPhaseStart(e, owner, Phase.END);
        emitTurnEndFor(e, owner);
        assertEquals(1, target.getHand().size());
    }

    @Test
    void guanQiuJianZhengRongTakesCardOutsideOnlyWhenTargetHandMore() {
        GameEngine e = B12bSupport.engine(2050L, 103);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        Card pick = B12bSupport.c(Card.SPELL_TAO, Suit.HEART);
        B12bSupport.hand(e, target, pick, B12bSupport.c(Card.SPELL_SHA, Suit.SPADE),
                B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_zhengrong", B12aSupport.ok())
                .on("yl_zhengrong_pick", B12aSupport.cardsPick(pick.getUid()));
        B12bSupport.emitDamageAfter(e, target, owner, 1);
        assertEquals(1, owner.getOutsideCardsForSkill(167).size());
        assertFalse(B12bSupport.hasUid(target.getHand(), pick.getUid()));

        GameEngine e2 = B12bSupport.engine(2051L, 103);
        Player owner2 = B12bSupport.seat(e2, 0);
        Player poor = B12bSupport.seat(e2, 1);
        B12bSupport.hand(e2, owner2, B12bSupport.c(Card.SPELL_SHA, Suit.HEART),
                B12bSupport.c(Card.SPELL_SHA, Suit.DIAMOND));
        B12bSupport.hand(e2, poor, B12bSupport.c(Card.SPELL_TAO, Suit.CLUB));
        B12aSupport.Scripted sc2 = B12aSupport.sc(e2, owner2.getSeatId());
        B12bSupport.emitDamageAfter(e2, poor, owner2, 1);
        assertEquals(0, owner2.getOutsideCardsForSkill(167).size());
        assertEquals(0, sc2.countPurpose("ls_yes:yl_zhengrong"));
    }

    @Test
    void guanQiuJianHongJuAwakensWithThreeRongAndDeadRoleSwapsAndGrantsQingCe() {
        GameEngine e = B12bSupport.engine(2052L, 103);
        Player owner = B12bSupport.seat(e, 0);
        Player dead = B12bSupport.seat(e, 4);
        for (int i = 0; i < 3; i++) {
            B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_TAO, Suit.HEART));
            Card r = owner.getHand().get(owner.getHand().size() - 1);
            assertTrue(e.putCardOutside(owner, 167, r, "setup_rong"));
        }
        Card handCard = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        B12bSupport.hand(e, owner, handCard);
        dead.setDead(true);
        dead.setHp(0);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_hongju", B12aSupport.ok())
                .on("yl_hongju_replace", B12aSupport.cardsPick(handCard.getUid()));
        B12aSupport.setTurn(e, owner, Phase.PREPARE);
        int maxBefore = owner.getMaxHp();
        B12bSupport.emitPhaseStart(e, owner, Phase.PREPARE);
        assertEquals(maxBefore - 1, owner.getMaxHp());
        assertEquals(3, owner.getOutsideCardsForSkill(167).size());
        assertTrue(owner.getOutsideCardsForSkill(167).stream().anyMatch(c -> c.getUid() == handCard.getUid()));
        assertTrue(owner.getActiveGeneralSkillIds().contains(169));
    }

    @Test
    void guanQiuJianQingCeDiscardsFieldCardAndConsumesOneRong() {
        GameEngine e = B12bSupport.engine(2053L, 103);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        e.getSkillEngine().grantGeneralSkill(owner.getSeatId(), 169);
        Card weapon = B12bSupport.equip(EquipSlot.WEAPON, Suit.SPADE);
        B12bSupport.equipOn(target, weapon);
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "yl_qingce", List.of(), List.of()));

        B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_TAO, Suit.HEART));
        Card rong = owner.getHand().get(owner.getHand().size() - 1);
        assertTrue(e.putCardOutside(owner, 167, rong, "setup_rong"));
        B12aSupport.sc(e, owner.getSeatId()).on("yl_qingce_pick", B12aSupport.cardsPick(weapon.getUid()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_qingce", List.of(), List.of()));
        assertFalse(target.getEquipment(EquipSlot.WEAPON).isPresent());
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), weapon.getUid()));
        assertTrue(owner.getOutsideCardsForSkill(167).isEmpty());
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), rong.getUid()));
    }

    @Test
    void yuanShuYongSiDrawsAliveCountryCountInDrawPhaseOnly() {
        GameEngine e = B12bSupport.engine(2060L, 104);
        Player owner = B12bSupport.seat(e, 0);
        int[] countries = {4, 3, 2, 1, 2};
        for (int i = 0; i < 5; i++) {
            Player p = B12bSupport.seat(e, i);
            p.setGenderCountryOverride(p.getGender(), countries[i]);
        }
        B12aSupport.setTurn(e, owner, Phase.DRAW);
        assertEquals(4, e.drawCards(owner, 2).size());
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        assertEquals(1, e.drawCards(owner, 1).size());

        B12aSupport.setTurn(e, owner, Phase.DRAW);
        B12bSupport.seat(e, 3).setDead(true);
        assertEquals(3, e.drawCards(owner, 2).size());
    }

    @Test
    void yuanShuYongSiDiscardPhaseDrawToHpAndHighDamageHandLimitOverride() {
        GameEngine e = B12bSupport.engine(2061L, 104);
        Player owner = B12bSupport.seat(e, 0);
        owner.setHp(2);
        B12aSupport.setTurn(e, owner, Phase.DISCARD);
        B12bSupport.emitPhaseStart(e, owner, Phase.DISCARD);
        B12bSupport.emitPhaseEnd(e, owner, Phase.DISCARD, List.of());
        assertEquals(2, owner.getHand().size());

        YinLeiSupport.addTurnMark(e.getState(), "ys_dmg:" + owner.getSeatId(), 2);
        owner.setHp(1);
        B12bSupport.emitPhaseStart(e, owner, Phase.DISCARD);
        assertEquals(owner.getMaxHp() - 1, e.getHandLimit(owner));
        B12bSupport.emitPhaseEnd(e, owner, Phase.DISCARD, List.of());
        assertEquals(0, e.getState().getGlobalMark("ys_override:" + owner.getSeatId()));
    }

    @Test
    void yuanShuWeiDiLordOnlyGivesDiscardPhaseCardsToQunRoles() {
        GameEngine e = B12bSupport.engine(2062L, 104);
        Player owner = B12bSupport.seat(e, 0);
        owner.setIdentity(Identity.LORD);
        Player qun = B12bSupport.seat(e, 1);
        qun.setGenderCountryOverride(qun.getGender(), 4);
        B12bSupport.seat(e, 2).setGenderCountryOverride(1, 3);
        Card d1 = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card d2 = B12bSupport.c(Card.SPELL_TAO, Suit.HEART);
        e.getState().getDiscardPile().add(d1);
        e.getState().getDiscardPile().add(d2);
        B12aSupport.sc(e, owner.getSeatId()).on("ls_yes:yl_weidi", B12aSupport.ok());
        B12aSupport.setTurn(e, owner, Phase.DISCARD);

        owner.setIdentity(Identity.REBEL);
        B12bSupport.emitPhaseEnd(e, owner, Phase.DISCARD, List.of(d1, d2));
        assertEquals(0, qun.getHand().size());

        owner.setIdentity(Identity.LORD);
        B12bSupport.emitPhaseEnd(e, owner, Phase.DISCARD, List.of(d1, d2));
        assertEquals(2, qun.getHand().size());
        assertFalse(B12bSupport.hasUid(e.getState().getDiscardPile(), d1.getUid()));
        assertFalse(B12bSupport.hasUid(e.getState().getDiscardPile(), d2.getUid()));
    }

    @Test
    void zhangXiuXiongLuanAbolishesSelfZonesAndBansTargetHandOnlyUntilTurnEnd() {
        GameEngine e = B12bSupport.engine(2070L, 105);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 3);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_xiongluan", B12aSupport.ok())
                .on("ls_seat:xiongluan", B12aSupport.seatPick(target.getSeatId()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_xiongluan", List.of(), List.of()));
        assertTrue(e.isJudgeZoneAbolished(owner));
        assertTrue(owner.isEquipZoneFullyAbolished());
        assertTrue(YinLeiSupport.isTargetUnlimited(e.getState(), owner, target));
        assertTrue(e.getSkillEngine().isHandUseBanned(target.getSeatId()));
        assertFalse(YinLeiSupport.isTargetUnlimited(e.getState(), owner, B12bSupport.seat(e, 1)));
        assertFalse(e.triggerActiveSkill(owner.getSeatId(), "yl_xiongluan", List.of(), List.of()));

        e.getSkillEngine().onTurnEnded(owner);
        assertFalse(e.getSkillEngine().isHandUseBanned(target.getSeatId()));
        assertFalse(YinLeiSupport.isTargetUnlimited(e.getState(), owner, target));
        assertTrue(e.isJudgeZoneAbolished(owner));
        assertTrue(owner.isEquipZoneFullyAbolished());
    }

    @Test
    void zhangXiuXiongLuanTargetUnlimitedBypassesShaLimitAndRangeForTargetOnly() {
        GameEngine e = B12bSupport.engine(2071L, 105);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 3);
        Player other = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        YinLeiSupport.markTargetUnlimited(e.getState(), owner.getSeatId(), target.getSeatId());
        Card s1 = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        Card s2 = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        Card s3 = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        B12bSupport.hand(e, owner, s1, s2, s3);
        e.playCard(s1.getUid(), List.of(target.getSeatId()));
        e.playCard(s2.getUid(), List.of(target.getSeatId()));
        boolean threw = false;
        try {
            e.playCard(s3.getUid(), List.of(other.getSeatId()));
        } catch (IllegalStateException ex) {
            threw = true;
        }
        assertTrue(threw, "非雄乱目标仍受出杀次数限制");
    }

    @Test
    void zhangXiuCongJianMultiTargetTrickGivesCardAndDrawsByCardType() {
        GameEngine e = B12bSupport.engine(2072L, 105);
        Player owner = B12bSupport.seat(e, 0);
        Player otherTarget = B12bSupport.seat(e, 2);
        Player attacker = B12bSupport.seat(e, 4);
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        B12bSupport.hand(e, owner, sha);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_congjian", B12aSupport.ok(), B12aSupport.ok())
                .on("ls_seat:congjian", B12aSupport.seatPick(otherTarget.getSeatId()))
                .on("yl_congjian_give", B12aSupport.cardsPick(sha.getUid()));
        List<Integer> targets = List.of(owner.getSeatId(), otherTarget.getSeatId());
        Card nanman = B12bSupport.c(Card.SPELL_NANMAN, Suit.SPADE);
        B12bSupport.emitTargetSelected(e, attacker, owner, nanman, targets);
        assertTrue(B12bSupport.hasUid(otherTarget.getHand(), sha.getUid()));
        assertEquals(1, owner.getHand().size());

        Card weapon = B12bSupport.equip(EquipSlot.WEAPON, Suit.CLUB);
        B12bSupport.hand(e, owner, weapon);
        int ownerHandBefore = owner.getHand().size();
        B12aSupport.Scripted sc = B12aSupport.sc(e, owner.getSeatId());
        sc.on("ls_yes:yl_congjian", B12aSupport.ok())
                .on("ls_seat:congjian", B12aSupport.seatPick(otherTarget.getSeatId()))
                .on("yl_congjian_give", B12aSupport.cardsPick(weapon.getUid()));
        B12bSupport.emitTargetSelected(e, attacker, owner, nanman, targets);
        assertTrue(B12bSupport.hasUid(otherTarget.getHand(), weapon.getUid()));
        assertEquals(ownerHandBefore + 1, owner.getHand().size());
    }

    @Test
    void xiongLuanAndQingCeKeepJudgeZoneCardCleanlyDiscarded() {
        GameEngine e = B12bSupport.engine(2073L, 103, 105);
        Player owner = B12bSupport.seat(e, 0);
        Player zhang = B12bSupport.seat(e, 1);
        Card lebu = B12bSupport.c(Card.SPELL_LEBU, Suit.HEART);
        zhang.getJudgeArea().add(lebu);
        assertTrue(e.abolishJudgeZone(zhang, "test_abolish_judge"));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), lebu.getUid()));
        assertTrue(e.isTargetProhibited(owner, zhang, lebu, true));
        assertNotNull(zhang.getJudgeArea());
    }

    private static void emitTurnEndFor(GameEngine e, Player actor) {
        e.getSkillEngine().emit(TriggerTiming.TURN_END,
                new SkillContext(e, TriggerTiming.TURN_END).setActor(actor).setTarget(actor));
        e.getSkillEngine().onTurnEnded(actor);
    }
}
