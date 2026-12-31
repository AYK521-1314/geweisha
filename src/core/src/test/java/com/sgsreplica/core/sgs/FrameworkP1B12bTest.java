package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.skill.AbstractSkill;
import com.sgsreplica.core.sgs.skill.ConversionStateMachine;
import com.sgsreplica.core.sgs.skill.Skill;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillEngine;
import com.sgsreplica.core.sgs.skill.SkillTag;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import com.sgsreplica.core.sgs.skill.YinLeiSupport;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-2b P1 框架先测：废除/恢复、转换技状态机、移出游戏/牌堆原语、通用限制与状态进 trace。 */
class FrameworkP1B12bTest {

    private static GameEngine clean(long seed) {
        List<Hero> heroes = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            heroes.add(new Hero(600 + i, "将" + i, 4, List.of(), 1, 1));
        }
        GameEngine e = new GameEngine(GameConfig.standard5(seed));
        e.initGame(heroes, TestSupport.mixedDeck(160));
        for (Player p : e.getState().getSeats()) {
            p.getHand().clear();
            p.getJudgeArea().clear();
            p.setHp(4);
            p.setMaxHp(4);
            p.getTurnFlags().clearAll();
            e.setController(p.getSeatId(), (st, req) -> RequestDecision.pass());
        }
        e.getState().setPhase(Phase.PLAY);
        return e;
    }

    private static Card card(int uid, int spell, String name, Suit suit) {
        return new Card(uid, uid, spell, name, suit, 5);
    }

    private static Card equip(int uid, int typeId, String name, Suit suit) {
        return new Card(uid, uid, 300 + typeId, name, suit, 5, typeId, 0, false, null);
    }

    private static Skill listener(String id, TriggerTiming timing, java.util.function.Consumer<SkillContext> fn) {
        return new AbstractSkill(id, id, 900001, Set.of(SkillTag.TRIGGERED), 20, timing) {
            @Override
            public boolean canTrigger(SkillContext ctx) {
                return true;
            }

            @Override
            public void onTrigger(SkillContext ctx) {
                fn.accept(ctx);
            }
        };
    }

    @Test
    void abolishEquipSlotClearsCardBlocksAllWritePathsAndRestores() {
        GameEngine e = clean(130001L);
        Player p = e.getState().getCurrentPlayer();
        Player other = e.getState().getSeats().get(1);
        Card weapon = equip(7001, 3, "青釭剑", Suit.SPADE);
        p.getHand().add(weapon);
        assertTrue(e.equipFromHandDirect(p, weapon, "test"));
        assertTrue(p.getEquipment(EquipSlot.WEAPON).isPresent());
        assertTrue(e.abolishEquipSlot(p, EquipSlot.WEAPON, "jueyan"));
        assertTrue(p.getEquipment(EquipSlot.WEAPON).isEmpty());
        assertTrue(e.getState().getDiscardPile().contains(weapon));
        Card newWeapon = equip(7002, 3, "青龙刀", Suit.HEART);
        p.getHand().add(newWeapon);
        assertThrows(IllegalStateException.class, () -> e.playCard(newWeapon.getUid()));
        assertFalse(e.equipFromHandDirect(p, newWeapon, "test"));
        Card forSlot = equip(7003, 3, "丈八", Suit.CLUB);
        assertFalse(e.equipHandCardToEmptySlot(p, p, forSlot, "test"));
        assertFalse(e.moveEquipmentCard(p, other, weapon, "test"));
        assertTrue(e.restoreEquipSlot(p, EquipSlot.WEAPON, "restore"));
        assertTrue(e.equipFromHandDirect(p, newWeapon, "test"));
        assertTrue(p.getEquipment(EquipSlot.WEAPON).isPresent());
    }

    @Test
    void abolishFiveSlotsAndJudgeZonePersistInTraceAcrossTurns() {
        GameEngine e = clean(130002L);
        Player p = e.getState().getCurrentPlayer();
        String base = p.toTraceString();
        for (EquipSlot slot : EquipSlot.values()) {
            assertTrue(e.abolishEquipSlot(p, slot, "test"));
        }
        assertTrue(e.abolishJudgeZone(p, "xiong_luan"));
        String traced = p.toTraceString();
        assertTrue(traced.contains(":ab="));
        assertTrue(traced.contains("WEAPON") && traced.contains("TREASURE"));
        assertTrue(traced.contains(":ja=true"));
        assertNotEquals(base, traced);
        e.step();
        assertTrue(p.isEquipZoneFullyAbolished());
        assertTrue(p.isJudgeZoneAbolished());
        assertTrue(p.toTraceString().contains(":ja=true"));
    }

    @Test
    void abolishJudgeZoneBlocksDelayedTricksAndTransfers() {
        GameEngine e = clean(130003L);
        Player p = e.getState().getCurrentPlayer();
        Player t = e.getState().getSeats().get(1);
        assertTrue(e.abolishJudgeZone(p, "xiong_luan"));
        assertTrue(e.abolishJudgeZone(t, "xiong_luan"));
        Card lebu = card(7101, Card.SPELL_LEBU, "乐不思蜀", Suit.HEART);
        Card bingliang = card(7102, Card.SPELL_BINGLIANG, "兵粮寸断", Suit.CLUB);
        Card lightning = card(7103, Card.SPELL_LIGHTNING, "闪电", Suit.SPADE);
        p.getHand().addAll(List.of(lebu, bingliang, lightning));
        assertThrows(IllegalStateException.class, () -> e.playCard(lebu.getUid(), List.of(t.getSeatId())));
        assertThrows(IllegalStateException.class, () -> e.playCard(bingliang.getUid(), List.of(t.getSeatId())));
        assertThrows(IllegalStateException.class, () -> e.playCard(lightning.getUid()));
        assertFalse(e.moveJudgeCard(t, p, lebu, "test"));
        e.restoreJudgeZone(p, "restore");
        e.restoreJudgeZone(t, "restore");
        t.getJudgeArea().add(lebu);
        assertTrue(e.moveJudgeCard(t, p, lebu, "test"));
        assertTrue(p.getJudgeArea().contains(lebu));
    }

    @Test
    void conversionStateMachineFlipsIndependentlyAndAppearsInTrace() {
        GameEngine e = clean(130004L);
        Player p = e.getState().getSeats().get(0);
        Player q = e.getState().getSeats().get(1);
        assertEquals(ConversionStateMachine.YANG, ConversionStateMachine.getMode(e.getState(), p.getSeatId(), 141));
        assertEquals(ConversionStateMachine.YIN, ConversionStateMachine.flip(e.getState(), p.getSeatId(), 141));
        assertEquals(ConversionStateMachine.YANG, ConversionStateMachine.getMode(e.getState(), q.getSeatId(), 141));
        assertEquals(ConversionStateMachine.YIN, ConversionStateMachine.flip(e.getState(), p.getSeatId(), 151));
        assertEquals(ConversionStateMachine.YANG, ConversionStateMachine.flip(e.getState(), p.getSeatId(), 141));
        assertTrue(e.getState().toTraceString().contains("cv:" + p.getSeatId() + ":151=2"));
        ConversionStateMachine.clearForSkill(e.getState(), p.getSeatId(), 151);
        assertEquals(ConversionStateMachine.YANG, ConversionStateMachine.getMode(e.getState(), p.getSeatId(), 151));
    }

    @Test
    void conversionTurnLimitResetsOnOwnerTurnStartAndClearsOnRemove() {
        GameEngine e = clean(130005L);
        Player p = e.getState().getSeats().get(0);
        assertTrue(ConversionStateMachine.tryConsumeTurnLimit(e.getState(), p.getSeatId(), 152, 1));
        assertFalse(ConversionStateMachine.tryConsumeTurnLimit(e.getState(), p.getSeatId(), 152, 1));
        e.getSkillEngine().onTurnStarted(p);
        assertTrue(ConversionStateMachine.tryConsumeTurnLimit(e.getState(), p.getSeatId(), 152, 1));
        e.getSkillEngine().grantGeneralSkill(p.getSeatId(), 152);
        assertEquals(ConversionStateMachine.YIN, ConversionStateMachine.flip(e.getState(), p.getSeatId(), 152));
        e.getSkillEngine().removeGeneralSkill(p.getSeatId(), 152);
        assertEquals(ConversionStateMachine.YANG, ConversionStateMachine.getMode(e.getState(), p.getSeatId(), 152));
        assertFalse(e.getState().getGlobalMarks().containsKey(ConversionStateMachine.turnLimitKey(p.getSeatId(), 152)));
    }

    @Test
    void outsideCardChangesEmitDirectionsAndKeepCardConservation() {
        GameEngine e = clean(130006L);
        Player p = e.getState().getCurrentPlayer();
        AtomicInteger outCount = new AtomicInteger();
        AtomicInteger inCount = new AtomicInteger();
        e.getSkillEngine().registerSkill(0, listener("outside_listener", TriggerTiming.CARD_OUTSIDE_CHANGE, ctx -> {
            if (ctx.getBoolean("out")) {
                outCount.incrementAndGet();
            } else {
                inCount.incrementAndGet();
            }
        }));
        Card c = equip(7201, 7, "玉玺", Suit.DIAMOND);
        p.getHand().add(c);
        int total = e.totalPhysicalCardsInZones();
        assertTrue(e.putCardOutside(p, 161, c, "kongsheng"));
        assertEquals(total, e.totalPhysicalCardsInZones());
        assertEquals(1, p.getOutsideCardsForSkill(161).size());
        assertEquals(1, outCount.get());
        assertTrue(e.takeCardFromOutside(p, 161, c, "kongsheng_end"));
        assertEquals(total, e.totalPhysicalCardsInZones());
        assertTrue(p.getHand().contains(c));
        assertEquals(1, inCount.get());
    }

    @Test
    void putCardToDrawPileTopAndDrawBottomDoNotAffectJudgeFlip() {
        GameEngine e = clean(130007L);
        Player p = e.getState().getCurrentPlayer();
        Card c = card(7301, Card.SPELL_SHA, "杀", Suit.CLUB);
        p.getHand().add(c);
        Card judgeTop = e.getState().getDrawPile().peekTop();
        assertTrue(e.putCardToDrawPileTop(c, p, "shicai"));
        assertEquals(c.getUid(), e.getState().getDrawPile().peekTop().getUid());
        assertEquals(c.getUid(), e.getState().getDrawPile().draw(1).get(0).getUid());
        assertEquals(judgeTop.getUid(), e.getState().getDrawPile().peekTop().getUid());
        Card bottom = e.getState().getDrawPile().snapshot().get(0);
        assertEquals(bottom.getUid(), e.getState().getDrawPile().drawBottom().getUid());
    }

    @Test
    void recastOwnedCardMovesToDiscardAndDrawsOne() {
        GameEngine e = clean(130008L);
        Player p = e.getState().getCurrentPlayer();
        Card c = equip(7401, 4, "八卦阵", Suit.HEART);
        p.getHand().add(c);
        int deckBefore = e.getState().getDrawPile().size();
        assertTrue(e.recastOwnedCard(p, c, "huairou"));
        assertTrue(e.getState().getDiscardPile().contains(c));
        assertEquals(1, p.getHand().size());
        assertEquals(deckBefore - 1, e.getState().getDrawPile().size());
    }

    @Test
    void cardToDiscardEmittedAfterCardSettlement() {
        GameEngine e = clean(130009L);
        Player p = e.getState().getCurrentPlayer();
        Player t = e.getState().getSeats().get(1);
        AtomicInteger seen = new AtomicInteger();
        e.getSkillEngine().registerSkill(0, listener("to_discard_listener", TriggerTiming.CARD_TO_DISCARD,
                ctx -> seen.incrementAndGet()));
        Card wuzhong = card(7501, Card.SPELL_WUZHONG, "无中生有", Suit.HEART);
        p.getHand().add(wuzhong);
        e.playCard(wuzhong.getUid());
        assertTrue(seen.get() >= 1);
        assertTrue(e.getState().getDiscardPile().contains(wuzhong));
    }

    @Test
    void useBanAndPhaseBanBlockTargetsAndClearAtTurnEnd() {
        GameEngine e = clean(130010L);
        Player p = e.getState().getCurrentPlayer();
        Player t = e.getState().getSeats().get(1);
        YinLeiSupport.markUseBan(e.getState(), t.getSeatId(), p.getSeatId());
        assertTrue(e.isTargetProhibited(t, p, null));
        assertFalse(e.isTargetProhibited(p, t, null));
        YinLeiSupport.markPhaseUseBanOthers(e.getState(), p.getSeatId());
        Card sha = card(7601, Card.SPELL_SHA, "杀", Suit.SPADE);
        p.getHand().add(sha);
        assertThrows(IllegalStateException.class, () -> e.playCard(sha.getUid(), List.of(t.getSeatId())));
        assertTrue(e.getState().toTraceString().contains("ubp:"));
        e.getSkillEngine().onTurnEnded(p);
        assertFalse(YinLeiSupport.isPhaseUseBanOthers(e.getState(), p));
        assertFalse(e.isTargetProhibited(t, p, null));
    }

    @Test
    void handUseBanFiltersHandCandidatesButKeepsEquipCandidates() {
        GameEngine e = clean(130011L);
        Player p = e.getState().getCurrentPlayer();
        Card inHand = card(7701, Card.SPELL_SHA, "杀", Suit.SPADE);
        Card inEquip = equip(7702, 3, "武器", Suit.HEART);
        p.getHand().add(inHand);
        p.equip(com.sgsreplica.core.sgs.rule.TrickRules.toEquipment(inEquip));
        YinLeiSupport.markHandUseBan(e.getState(), p.getSeatId());
        assertTrue(e.getSkillEngine().isHandUseBanned(p.getSeatId()));
        AtomicInteger selected = new AtomicInteger(-1);
        e.setController(p.getSeatId(), (st, req) -> {
            selected.set(req.getCandidates().size());
            return RequestDecision.pass();
        });
        e.askController(p.getSeatId(), com.sgsreplica.core.sgs.resolution.Request.of(
                RequestType.SHA, p.getSeatId(), p.getSeatId(), p.getSeatId(),
                List.of(inHand, inEquip), 0, 1, java.util.Map.of("purpose", "xiong_luan")));
        assertEquals(1, selected.get());
    }

    @Test
    void responseForbiddenBlocksShanAndWuxie() {
        GameEngine e = clean(130012L);
        Player p = e.getState().getCurrentPlayer();
        Player t = e.getState().getSeats().get(1);
        Card sha = card(7801, Card.SPELL_SHA, "杀", Suit.SPADE);
        Card shan = card(7802, Card.SPELL_SHAN, "闪", Suit.HEART);
        Card wuxie = card(7803, Card.SPELL_WUXIE, "无懈可击", Suit.DIAMOND);
        t.getHand().addAll(List.of(shan, wuxie));
        p.getHand().add(sha);
        YinLeiSupport.markResponseForbidden(e.getState(), sha);
        int hpBefore = t.getHp();
        e.playCard(sha.getUid(), List.of(t.getSeatId()));
        assertEquals(hpBefore - 1, t.getHp());
        assertTrue(t.getHand().contains(shan));
        assertTrue(t.getHand().contains(wuxie));
        assertFalse(YinLeiSupport.isResponseForbidden(e.getState(), sha));
    }

    @Test
    void cardLimitExtensionsAffectShaHandAndDistance() {
        GameEngine e = clean(130013L);
        Player p = e.getState().getCurrentPlayer();
        Card sha = card(7901, Card.SPELL_SHA, "杀", Suit.SPADE);
        Card trick = card(7902, Card.SPELL_SHUNSHOU, "顺手牵羊", Suit.CLUB);
        assertEquals(1, e.getSkillEngine().queryShaLimit(p, sha, 1));
        assertEquals(4, e.getSkillEngine().queryHandLimit(p, 4));
        assertFalse(e.getSkillEngine().isShaDistanceUnlimited(p, sha));
        YinLeiSupport.addExtraShaLimit(e.getState(), p.getSeatId(), 3);
        YinLeiSupport.addExtraHandLimit(e.getState(), p.getSeatId(), 3);
        YinLeiSupport.markDistanceUnlimited(e.getState(), p.getSeatId());
        YinLeiSupport.markSuitUnlimited(e.getState(), p.getSeatId(), Suit.HEART);
        assertEquals(4, e.getSkillEngine().queryShaLimit(p, sha, 1));
        assertEquals(7, e.getSkillEngine().queryHandLimit(p, 4));
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(p, sha));
        assertTrue(e.getSkillEngine().isTrickDistanceUnlimited(p, trick));
        assertTrue(e.getSkillEngine().isShaDistanceUnlimited(p, card(7903, 1, "杀", Suit.HEART)));
        YinLeiSupport.markUseCountUnlimited(e.getState(), p.getSeatId());
        assertEquals(Integer.MAX_VALUE, e.getSkillEngine().queryShaLimit(p, sha, 1));
    }

    @Test
    void chainProhibitAndPindianProhibitHook() {
        GameEngine e = clean(130014L);
        Player p = e.getState().getCurrentPlayer();
        Player t = e.getState().getSeats().get(1);
        e.getSkillEngine().registerSkill(t.getSeatId(), listener("qianjie_listener",
                TriggerTiming.PINDIAN_TARGET_PROHIBIT, ctx -> ctx.setFlag("prohibited", true)));
        assertFalse(e.trySetChained(t, true, "tiesuo"));
        assertFalse(t.isChained());
        p.getHand().add(card(8001, Card.SPELL_SHA, "杀", Suit.SPADE));
        t.getHand().add(card(8002, Card.SPELL_SHA, "杀", Suit.HEART));
        assertThrows(IllegalStateException.class, () -> e.runPindian(p, t, "test"));
        assertTrue(e.trySetChained(t, false, "unchain"));
    }

    @Test
    void turnUsedCardStatsEnterTraceAndResetAtTurnStart() {
        GameEngine e = clean(130015L);
        Player p = e.getState().getCurrentPlayer();
        p.getActiveGeneralSkillIds().add(141);
        String base = p.toTraceString();
        e.recordTurnUsedCard(p, card(8101, Card.SPELL_SHA, "杀", Suit.SPADE));
        e.recordTurnUsedCard(p, card(8102, Card.SPELL_WUZHONG, "无中生有", Suit.HEART));
        assertTrue(p.toTraceString().contains(":uc=2:"));
        assertTrue(p.getTurnUsedCardKinds().contains(YinLeiSupport.KIND_BASIC));
        assertTrue(p.getTurnUsedCardKinds().contains(YinLeiSupport.KIND_TRICK));
        assertNotEquals(base, p.toTraceString());
        e.getSkillEngine().onTurnStarted(p);
        p.clearTurnUsedCardStats();
        assertEquals(0, p.getTurnUsedCardCount());
        assertTrue(p.getTurnUsedCardKinds().isEmpty());
        assertFalse(p.toTraceString().contains(":uc="));
    }
}
