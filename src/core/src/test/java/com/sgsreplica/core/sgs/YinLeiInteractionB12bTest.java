package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.LinShanHeroes;
import com.sgsreplica.core.sgs.ai.YinLeiHeroes;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.session.MatchSetup;
import com.sgsreplica.core.sgs.skill.ConversionStateMachine;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.YinLeiSkillIds;
import com.sgsreplica.core.sgs.skill.YinLeiSupport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-2b P3 阴雷跨技能/跨包/引擎集成与 74 将池交互测试。 */
class YinLeiInteractionB12bTest {

    @Test
    void abolishedWeaponSlotDiscardsOldEquipAndBlocksNewUntilRestored() {
        GameEngine e = B12bSupport.engine(3001L, 101);
        Player owner = B12bSupport.seat(e, 0);
        Card w1 = B12bSupport.equip(EquipSlot.WEAPON, Suit.SPADE);
        B12bSupport.equipOn(owner, w1);
        assertTrue(e.abolishEquipSlot(owner, EquipSlot.WEAPON, "jue_yan"));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), w1.getUid()));

        Card w2 = B12bSupport.equip(EquipSlot.WEAPON, Suit.CLUB);
        B12bSupport.hand(e, owner, w2);
        assertFalse(e.equipHandCardToEmptySlot(owner, owner, w2, "test_equip"));
        assertTrue(B12bSupport.hasUid(owner.getHand(), w2.getUid()));

        assertTrue(e.restoreEquipSlot(owner, EquipSlot.WEAPON, "test_restore"));
        assertTrue(e.equipHandCardToEmptySlot(owner, owner, w2, "test_equip2"));
        assertTrue(owner.getEquipment(EquipSlot.WEAPON).isPresent());
    }

    @Test
    void poShiRequiresAllFiveSlotsAbolishedAndOneHpPathAlsoAwakens() {
        GameEngine e = B12bSupport.engine(3002L, 101);
        Player owner = B12bSupport.seat(e, 0);
        for (EquipSlot s : new EquipSlot[]{EquipSlot.WEAPON, EquipSlot.ARMOR,
                EquipSlot.HORSE_MINUS, EquipSlot.TREASURE}) {
            e.abolishEquipSlot(owner, s, "test_partial");
        }
        B12aSupport.setTurn(e, owner, Phase.PREPARE);
        B12bSupport.emitPhaseStart(e, owner, Phase.PREPARE);
        assertFalse(owner.getActiveGeneralSkillIds().contains(165));
        assertTrue(owner.getActiveGeneralSkillIds().contains(163));

        e.abolishEquipSlot(owner, EquipSlot.HORSE_PLUS, "test_last");
        B12bSupport.emitPhaseStart(e, owner, Phase.PREPARE);
        assertTrue(owner.getActiveGeneralSkillIds().contains(165));

        GameEngine e2 = B12bSupport.engine(3003L, 101);
        Player owner2 = B12bSupport.seat(e2, 0);
        owner2.setHp(1);
        B12aSupport.setTurn(e2, owner2, Phase.PREPARE);
        B12bSupport.emitPhaseStart(e2, owner2, Phase.PREPARE);
        assertTrue(owner2.getActiveGeneralSkillIds().contains(165));
        assertEquals(owner2.getMaxHp(), owner2.getHand().size());
    }

    @Test
    void huaRouRecastsOnlyEquipmentZoneCardNotHandCard() {
        GameEngine e = B12bSupport.engine(3004L, 101);
        Player owner = B12bSupport.seat(e, 0);
        e.getSkillEngine().grantGeneralSkill(owner.getSeatId(), 165);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card eq = B12bSupport.equip(EquipSlot.ARMOR, Suit.SPADE);
        Card handCard = B12bSupport.c(Card.SPELL_TAO, Suit.HEART);
        B12bSupport.equipOn(owner, eq);
        B12bSupport.hand(e, owner, handCard);
        int handBefore = owner.getHand().size();
        B12aSupport.sc(e, owner.getSeatId())
                .on("yl_huairou", B12aSupport.cardsPick(handCard.getUid(), eq.getUid()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_huairou", List.of(), List.of()));
        assertFalse(owner.getEquipment(EquipSlot.ARMOR).isPresent());
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), eq.getUid()));
        assertEquals(handBefore + 1, owner.getHand().size());
        assertTrue(B12bSupport.hasUid(owner.getHand(), handCard.getUid()));
    }

    @Test
    void mingRenOutsideAndReturnBothTriggerZhouFeiLiangYinBranches() {
        GameEngine e = B12bSupport.engine(3005L, 97, 100);
        Player luZhi = B12bSupport.seat(e, 0);
        Player zhouFei = B12bSupport.seat(e, 1);
        Player rich = B12bSupport.seat(e, 2);
        for (int i = 0; i < 4; i++) {
            B12bSupport.hand(e, rich, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
            B12bSupport.hand(e, luZhi, B12bSupport.c(Card.SPELL_SHA, Suit.SPADE));
        }
        Card ren = B12bSupport.c(Card.SPELL_TAO, Suit.HEART);
        B12bSupport.hand(e, luZhi, ren);
        B12aSupport.Scripted zfSc = B12aSupport.sc(e, zhouFei.getSeatId());
        zfSc.on("ls_yes:yl_liangyin_out", B12aSupport.ok())
                .on("ls_seat:liangyin", B12aSupport.seatPick(rich.getSeatId()),
                        B12aSupport.seatPick(luZhi.getSeatId()))
                .on("ls_yes:yl_liangyin_in", B12aSupport.ok())
                .on("yl_liangyin_discard", B12aSupport.cardsPick(ren.getUid()));

        int richBefore = rich.getHand().size();
        assertTrue(e.putCardOutside(luZhi, 155, ren, "mingren_put"));
        assertEquals(richBefore + 1, rich.getHand().size());
        assertEquals(1, zfSc.countPurpose("ls_yes:yl_liangyin_out"));

        for (int i = 0; i < 6; i++) {
            B12bSupport.hand(e, zhouFei, B12bSupport.c(Card.SPELL_SHA, Suit.DIAMOND));
        }
        int zfBefore = zhouFei.getHand().size();
        assertTrue(e.takeCardFromOutside(luZhi, 155, ren, "mingren_back"));
        assertEquals(zfBefore, zhouFei.getHand().size());
        assertEquals(1, zfSc.countPurpose("ls_yes:yl_liangyin_in"));
    }

    @Test
    void zhengRongMoveToOwnerOutsideTriggersLiangYinAndPreservesTotalCards() {
        GameEngine e = B12bSupport.engine(3006L, 103, 100);
        Player gj = B12bSupport.seat(e, 0);
        Player zhouFei = B12bSupport.seat(e, 1);
        Player victim = B12bSupport.seat(e, 2);
        for (int i = 0; i < 4; i++) {
            B12bSupport.hand(e, victim, B12bSupport.c(Card.SPELL_SHA, Suit.SPADE));
        }
        B12bSupport.hand(e, victim, B12bSupport.c(Card.SPELL_TAO, Suit.HEART));
        B12bSupport.hand(e, zhouFei, B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND));
        B12aSupport.sc(e, gj.getSeatId()).on("ls_yes:yl_zhengrong", B12aSupport.ok())
                .on("yl_zhengrong_pick", B12aSupport.cardsPick(
                        victim.getHand().get(victim.getHand().size() - 1).getUid()));
        B12aSupport.sc(e, zhouFei.getSeatId())
                .on("ls_yes:yl_liangyin_out", RequestDecision.pass());

        int totalBefore = countAllCards(e);
        B12bSupport.emitDamageAfter(e, victim, gj, 1);
        assertEquals(1, gj.getOutsideCardsForSkill(167).size());
        assertEquals(totalBefore, countAllCards(e));
        assertEquals(4, victim.getHand().size());
    }

    @Test
    void abolishedJudgeZoneAndQianJieLayeredDelayedTrickProtection() {
        GameEngine e = B12bSupport.engine(3007L, 101, 105);
        Player luKang = B12bSupport.seat(e, 0);
        Player zhangXiu = B12bSupport.seat(e, 1);
        Player other = B12bSupport.seat(e, 2);
        Card lebu = B12bSupport.c(Card.SPELL_LEBU, Suit.HEART);

        assertTrue(e.abolishJudgeZone(zhangXiu, "xiong_luan"));
        assertTrue(e.isTargetProhibited(other, zhangXiu, lebu, true));
        assertTrue(e.isTargetProhibited(other, luKang, lebu, true));
        assertTrue(e.restoreJudgeZone(zhangXiu, "test_restore"));
        assertFalse(e.isTargetProhibited(other, zhangXiu, lebu, true));
        assertTrue(e.isTargetProhibited(other, luKang, lebu, true));
    }

    @Test
    void chengLveSuitUnlockOverridesShaLimitAndDistanceThenClearsAtTurnEnd() {
        GameEngine e = B12bSupport.engine(3008L, 96);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        YinLeiSupport.markSuitUnlimited(e.getState(), owner.getSeatId(), Suit.CLUB);
        Card clubSha = B12bSupport.c(Card.SPELL_SHA, Suit.CLUB);
        Card spadeSha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(owner, clubSha, 1));
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(owner, clubSha));
        assertEquals(1, e.getSkillEngine().queryShaLimit(owner, spadeSha, 1));
        assertFalse(e.getSkillEngine().isShaDistanceUnlimited(owner, spadeSha));

        e.getSkillEngine().onTurnEnded(owner);
        assertEquals(1, e.getSkillEngine().queryShaLimit(owner, clubSha, 1));
        assertFalse(e.getSkillEngine().isShaDistanceUnlimited(owner, clubSha));
    }

    @Test
    void qiZhiAndCongJianCoTriggerOnMultiTargetTrickTargetSelection() {
        GameEngine e = B12bSupport.engine(3009L, 94, 105);
        Player wangJi = B12bSupport.seat(e, 0);
        Player zhangXiu = B12bSupport.seat(e, 1);
        Player thirdTarget = B12bSupport.seat(e, 2);
        Player victim = B12bSupport.seat(e, 4);
        B12aSupport.setTurn(e, wangJi, Phase.PLAY);
        Card victimDrop = B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND);
        B12bSupport.hand(e, victim, victimDrop, B12bSupport.c(Card.SPELL_TAO, Suit.HEART));
        Card give = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        B12bSupport.hand(e, zhangXiu, give);

        B12aSupport.sc(e, wangJi.getSeatId())
                .on("ls_yes:yl_qizhi", B12aSupport.ok(), B12aSupport.ok(), B12aSupport.ok())
                .on("ls_seat:qizhi", B12aSupport.seatPick(victim.getSeatId()))
                .on("yl_qizhi_discard", B12aSupport.cardsPick(victimDrop.getUid()));
        B12aSupport.sc(e, zhangXiu.getSeatId())
                .on("ls_yes:yl_congjian", B12aSupport.ok())
                .on("ls_seat:congjian", B12aSupport.seatPick(thirdTarget.getSeatId()))
                .on("yl_congjian_give", B12aSupport.cardsPick(give.getUid()));

        Card nanman = B12bSupport.c(Card.SPELL_NANMAN, Suit.SPADE);
        List<Integer> targets = List.of(wangJi.getSeatId(), zhangXiu.getSeatId(), thirdTarget.getSeatId());
        B12bSupport.emitTargetSelected(e, wangJi, wangJi, nanman, targets);
        B12bSupport.emitTargetSelected(e, wangJi, zhangXiu, nanman, targets);

        assertEquals(2, YinLeiSupport.getTurnMark(e.getState(), "qz:" + wangJi.getSeatId()));
        assertTrue(B12bSupport.hasUid(thirdTarget.getHand(), give.getUid()));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), victimDrop.getUid()));
    }

    @Test
    void wangLieForbidResponseDoesNotOverrideFuYinIneffective() {
        GameEngine e = B12bSupport.engine(3010L, 98, 99);
        Player chenDao = B12bSupport.seat(e, 0);
        Player zhugeZhan = B12bSupport.seat(e, 1);
        B12aSupport.setTurn(e, chenDao, Phase.PLAY);
        B12bSupport.hand(e, zhugeZhan, B12bSupport.c(Card.SPELL_SHAN, Suit.HEART));
        for (int i = 0; i < 3; i++) {
            B12bSupport.hand(e, chenDao, B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND));
        }
        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        B12bSupport.hand(e, chenDao, sha);
        B12aSupport.sc(e, chenDao.getSeatId()).on("ls_yes:yl_wanglie", B12aSupport.ok());
        B12aSupport.Scripted zzSc = B12aSupport.sc(e, zhugeZhan.getSeatId());
        int hpBefore = zhugeZhan.getHp();
        e.playCard(sha.getUid(), List.of(zhugeZhan.getSeatId()));
        assertEquals(hpBefore, zhugeZhan.getHp());
        assertTrue(zzSc.log.isEmpty());
        assertEquals(1, e.getState().getGlobalMark("fy:" + zhugeZhan.getSeatId()));
    }

    @Test
    void conversionModeSurvivesTurnEndClearsLimitAndResetsWhenSkillRemoved() {
        GameEngine e = B12bSupport.engine(3011L, 96);
        Player owner = B12bSupport.seat(e, 0);
        int sid = owner.getSeatId();
        ConversionStateMachine.setMode(e.getState(), sid, 152, ConversionStateMachine.YIN);
        ConversionStateMachine.setMode(e.getState(), sid, 151, ConversionStateMachine.YIN);
        assertTrue(ConversionStateMachine.tryConsumeTurnLimit(e.getState(), sid, 152, 1));
        assertFalse(ConversionStateMachine.tryConsumeTurnLimit(e.getState(), sid, 152, 1));

        e.getSkillEngine().onTurnStarted(owner);
        assertTrue(ConversionStateMachine.isYin(e.getState(), sid, 152));
        assertTrue(ConversionStateMachine.isYin(e.getState(), sid, 151));
        assertTrue(ConversionStateMachine.tryConsumeTurnLimit(e.getState(), sid, 152, 1));

        e.getSkillEngine().removeGeneralSkill(sid, 152);
        assertFalse(e.getState().getGlobalMarks().containsKey(
                ConversionStateMachine.turnLimitKey(sid, 152)));
        e.getSkillEngine().grantGeneralSkill(sid, 152);
        assertTrue(ConversionStateMachine.isYang(e.getState(), sid, 152));
        assertTrue(ConversionStateMachine.isYin(e.getState(), sid, 151));
    }

    @Test
    void zhenGuTwoStageUsesCurrentOwnerHandAndCapsDrawAtFive() {
        GameEngine e = B12bSupport.engine(3012L, 102);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        Player bystander = B12bSupport.seat(e, 3);
        B12aSupport.setTurn(e, owner, Phase.END);
        for (int i = 0; i < 8; i++) {
            B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_SHA, Suit.CLUB));
        }
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_zhengu", B12aSupport.ok())
                .on("ls_seat:zhengu", B12aSupport.seatPick(target.getSeatId()));
        B12bSupport.emitPhaseStart(e, owner, Phase.END);

        B12bSupport.emitTurnEnd(e, bystander);
        assertEquals(0, target.getHand().size());
        B12bSupport.emitTurnEnd(e, owner);
        assertEquals(5, target.getHand().size());

        for (int i = 0; i < 4; i++) {
            owner.getHand().remove(owner.getHand().size() - 1);
        }
        assertEquals(4, owner.getHand().size());
        B12bSupport.emitTurnEnd(e, target);
        assertEquals(4, target.getHand().size());
    }

    @Test
    void qingCeDiscardsJudgeAreaDelayedTrickAndConsumesRong() {
        GameEngine e = B12bSupport.engine(3013L, 103);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 2);
        e.getSkillEngine().grantGeneralSkill(owner.getSeatId(), 169);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card lebu = B12bSupport.c(Card.SPELL_LEBU, Suit.HEART);
        target.getJudgeArea().add(lebu);
        B12bSupport.hand(e, owner, B12bSupport.c(Card.SPELL_TAO, Suit.HEART));
        Card rong = owner.getHand().get(0);
        e.putCardOutside(owner, 167, rong, "setup_rong");
        B12aSupport.sc(e, owner.getSeatId()).on("yl_qingce_pick", B12aSupport.cardsPick(lebu.getUid()));
        assertTrue(e.triggerActiveSkill(owner.getSeatId(), "yl_qingce", List.of(), List.of()));
        assertTrue(target.getJudgeArea().isEmpty());
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), lebu.getUid()));
        assertTrue(B12bSupport.hasUid(e.getState().getDiscardPile(), rong.getUid()));
        assertTrue(owner.getOutsideCardsForSkill(167).isEmpty());
    }

    @Test
    void pool74AndMatchSetupResolveNewSixteenGeneralsAndSkills() {
        assertEquals(74, YinLeiHeroes.mixedPool74().size());
        assertEquals(58, LinShanHeroes.mixedPool58().size());
        List<Hero> resolved = MatchSetup.resolveHeroes(List.of(90, 98, 101, 105), 5, 20261228L);
        assertEquals(5, resolved.size());
        assertEquals(90, resolved.get(0).getGeneralId());
        assertEquals(98, resolved.get(1).getGeneralId());
        assertEquals(101, resolved.get(2).getGeneralId());
        assertEquals(105, resolved.get(3).getGeneralId());

        assertEquals(35, YinLeiSkillIds.ALL.size());
        for (Integer skillId : YinLeiSkillIds.ALL) {
            assertTrue(GeneralSkillFactory.supports(skillId), "工厂未支持技能 " + skillId);
            assertNotNull(GeneralSkillFactory.create(skillId));
            assertEquals(skillId.intValue(), GeneralSkillFactory.create(skillId).skillId());
        }
    }

    @Test
    void phaseAndTurnRestrictionPrefixesClearAtDifferentBoundaries() {
        GameEngine e = B12bSupport.engine(3014L, 101);
        Player owner = B12bSupport.seat(e, 0);
        int sid = owner.getSeatId();
        YinLeiSupport.markPhaseUseBanOthers(e.getState(), sid);
        YinLeiSupport.markHandUseBan(e.getState(), sid);
        YinLeiSupport.markUseBan(e.getState(), sid, 2);
        YinLeiSupport.markSuitUnlimited(e.getState(), sid, Suit.SPADE);
        ConversionStateMachine.setMode(e.getState(), sid, 163, ConversionStateMachine.YIN);
        e.getState().setGlobalMark("blh:" + sid + ":2", 1);

        YinLeiSupport.clearPhaseRestrictions(e.getState());
        assertFalse(YinLeiSupport.isPhaseUseBanOthers(e.getState(), owner));
        assertTrue(YinLeiSupport.isHandUseBanned(e.getState(), sid));

        YinLeiSupport.clearTurnRestrictions(e.getState());
        assertFalse(YinLeiSupport.isHandUseBanned(e.getState(), sid));
        assertFalse(YinLeiSupport.isUseBanned(e.getState(), owner, B12bSupport.seat(e, 1)));
        assertFalse(YinLeiSupport.isSuitUnlimited(e.getState(), owner,
                B12bSupport.c(Card.SPELL_SHA, Suit.SPADE)));
        assertEquals(1, e.getState().getGlobalMark("blh:" + sid + ":2"));
        assertTrue(ConversionStateMachine.isYin(e.getState(), sid, 163));
    }

    @Test
    void huaiJuOrangeOnOtherRoleProtectsOnlyWhileLuJiAlive() {
        GameEngine e = B12bSupport.engine(3015L, 92);
        Player luJi = B12bSupport.seat(e, 0);
        Player ally = B12bSupport.seat(e, 1);
        Player attacker = B12bSupport.seat(e, 2);
        ally.setMark("ju", 1);
        int hp = ally.getHp();
        e.dealDamage(ally, attacker, 1, "normal", null);
        assertEquals(hp, ally.getHp());
        assertEquals(0, ally.getMark("ju"));

        ally.setMark("ju", 1);
        luJi.setDead(true);
        e.dealDamage(ally, attacker, 1, "normal", null);
        assertEquals(hp - 1, ally.getHp());
        assertEquals(1, ally.getMark("ju"));
    }

    @Test
    void cunMuBottomDrawAppliesOutsideDrawPhaseAndPreservesTopForJudge() {
        GameEngine e = B12bSupport.engine(3016L, 96);
        Player owner = B12bSupport.seat(e, 0);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        Card bottom = e.getState().getDrawPile().snapshot().get(0);
        Card top = e.getState().getDrawPile().peekTopCards(1).get(0);
        int deckBefore = e.getState().getDrawPile().size();
        List<Card> drawn = e.drawCards(owner, 2);
        assertEquals(bottom.getUid(), drawn.get(0).getUid());
        assertEquals(top.getUid(), e.getState().getDrawPile().peekTopCards(1).get(0).getUid());
        assertEquals(deckBefore - 2, e.getState().getDrawPile().size());
    }

    @Test
    void shenShiYinChecksHolderStillHoldsSpecificCardAtCurrentTurnEnd() {
        GameEngine e = B12bSupport.engine(3017L, 95);
        Player owner = B12bSupport.seat(e, 0);
        Player source = B12bSupport.seat(e, 1);
        ConversionStateMachine.setMode(e.getState(), owner.getSeatId(), 151, ConversionStateMachine.YIN);
        Card own1 = B12bSupport.c(Card.SPELL_SHA, Suit.HEART);
        Card own2 = B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND);
        B12bSupport.hand(e, owner, own1, own2);
        B12aSupport.sc(e, owner.getSeatId())
                .on("ls_yes:yl_shenshi_yin", B12aSupport.ok(), B12aSupport.ok())
                .on("yl_shenshi_give_yin", B12aSupport.cardsPick(own1.getUid()),
                        B12aSupport.cardsPick(own2.getUid()));
        B12bSupport.emitDamageAfter(e, owner, source, 1);

        // 同一来源回合内第二次受伤：审时阴翻回阳后不再触发（模式已为阳）
        B12bSupport.emitDamageAfter(e, owner, source, 1);
        assertEquals(1, owner.getHand().size());
        assertTrue(ConversionStateMachine.isYang(e.getState(), owner.getSeatId(), 151));

        // 当前回合结束来源仍持有 own1：补至 4 张并清除 ssy 键，重复 TURN_END 不重复触发
        B12aSupport.setTurn(e, source, Phase.PLAY);
        B12bSupport.emitTurnEnd(e, source);
        assertEquals(4, owner.getHand().size());
        assertTrue(e.getState().getGlobalMarks().keySet().stream().noneMatch(k -> k.startsWith("ssy:")));
        e.drawCards(owner, 1);
        B12bSupport.emitTurnEnd(e, source);
        assertEquals(5, owner.getHand().size());
    }

    @Test
    void phaseUseBanOthersStillBlocksUnlimitedMarkedTargetUntilPhaseClear() {
        GameEngine e = B12bSupport.engine(3018L, 105);
        Player owner = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 3);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        e.abolishJudgeZone(owner, "xiong_luan");
        YinLeiSupport.markTargetUnlimited(e.getState(), owner.getSeatId(), target.getSeatId());
        YinLeiSupport.markPhaseUseBanOthers(e.getState(), owner.getSeatId());

        Card sha = B12bSupport.c(Card.SPELL_SHA, Suit.SPADE);
        assertTrue(YinLeiSupport.isTargetUnlimited(e.getState(), owner, target));
        assertTrue(e.isTargetProhibited(owner, target, sha, true));
        YinLeiSupport.clearPhaseRestrictions(e.getState());
        assertFalse(e.isTargetProhibited(owner, target, sha, true));
    }

    private static int countAllCards(GameEngine e) {
        int n = e.getState().getDrawPile().size() + e.getState().getDiscardPile().size();
        for (Player p : e.getState().getSeats()) {
            n += p.getHand().size() + p.getJudgeArea().size() + p.getOutsideCards().size();
            n += p.getEquipmentSlots().size();
        }
        return n;
    }

    @Test
    void qianJieHolderCanInitiatePindianButCannotBeTargeted() {
        GameEngine e = B12bSupport.engine(3019L, 101);
        Player luKang = B12bSupport.seat(e, 0);
        Player target = B12bSupport.seat(e, 1);
        B12bSupport.hand(e, luKang, B12bSupport.c(Card.SPELL_SHA, Suit.SPADE));
        Card targetCard = B12bSupport.c(Card.SPELL_TAO, Suit.HEART);
        B12bSupport.hand(e, target, targetCard);
        B12aSupport.sc(e, luKang.getSeatId()).onType(
                com.sgsreplica.core.sgs.resolution.RequestType.CHOOSE_CARDS,
                B12aSupport.cardsPick(luKang.getHand().get(0).getUid()));
        B12aSupport.sc(e, target.getSeatId()).onType(
                com.sgsreplica.core.sgs.resolution.RequestType.CHOOSE_CARDS,
                B12aSupport.cardsPick(targetCard.getUid()));
        assertTrue(e.getSkillEngine().isPindianTargetProhibited(luKang));
        var outcome = e.runPindian(luKang, target, "test_initiate");
        assertNotNull(outcome);
        assertEquals(0, luKang.getHand().size());
        assertEquals(0, target.getHand().size());
        assertTrue(e.isTargetProhibited(target, luKang,
                B12bSupport.c(Card.SPELL_LEBU, Suit.HEART), true));
    }

    @Test
    void multiSuitShunshouAiPickChoosesUnlockedSuitWithoutExtraSkillEvents() {
        GameEngine e = B12bSupport.engine(3020L, 96);
        Player owner = B12bSupport.seat(e, 0);
        Player far = B12bSupport.seat(e, 2);
        B12aSupport.setTurn(e, owner, Phase.PLAY);
        owner.setIdentity(Identity.LORD);
        far.setIdentity(Identity.REBEL);
        Card clubShun = B12bSupport.c(Card.SPELL_SHUNSHOU, Suit.CLUB);
        Card heartShun = B12bSupport.c(Card.SPELL_SHUNSHOU, Suit.HEART);
        B12bSupport.hand(e, owner, clubShun, heartShun);
        B12bSupport.hand(e, far, B12bSupport.c(Card.SPELL_TAO, Suit.HEART),
                B12bSupport.c(Card.SPELL_TAO, Suit.DIAMOND));
        YinLeiSupport.markSuitUnlimited(e.getState(), owner.getSeatId(), Suit.HEART);
        assertTrue(YinLeiSupport.isSuitUnlimited(e.getState(), owner, heartShun));
        assertFalse(YinLeiSupport.isSuitUnlimited(e.getState(), owner, clubShun));

        Request playReq = Request.of(RequestType.PLAY, owner.getSeatId(), owner.getSeatId(), 0,
                owner.getHand(), 0, 1,
                Map.of("shunshouTargetSeats", Integer.toString(far.getSeatId())));
        int eventsBefore = e.getEventBus().getHistory().size();
        String traceBefore = e.getState().toTraceString();
        RequestDecision decision = new AiPlayerController().respond(e.getState(), playReq);
        assertEquals(List.of(heartShun.getUid()), decision.getSelectedCardUids());
        assertEquals(List.of(far.getSeatId()), decision.getTargetSeatIds());
        assertEquals(eventsBefore, e.getEventBus().getHistory().size());
        assertEquals(traceBefore, e.getState().toTraceString());
    }
}
