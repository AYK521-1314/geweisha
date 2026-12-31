package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.ShenHeroes;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.session.MatchSetup;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.ShenFourSkillIds;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-3b P3：P1 通用能力、池联动与 213 神姜维（322/323/324）测试。 */
class B13bP1AndShen213Test {
    @Test
    void p1FactoryRegisters35InitialAnd2DerivedAndPoolShapesExact() {
        assertEquals(35, ShenFourSkillIds.INITIAL.size());
        assertEquals(2, ShenFourSkillIds.DERIVED.size());
        assertEquals(37, ShenFourSkillIds.ALL.size());
        for (int sid : ShenFourSkillIds.ALL) {
            assertTrue(GeneralSkillFactory.supports(sid), "技能未注册: " + sid);
        }
        assertEquals(13, ShenHeroes.shenWu13().size());
        assertEquals(86, ShenHeroes.mixedPool86().size());
        assertEquals(99, ShenHeroes.mixedPool99().size());
        assertEquals(99, new HashSet<>(ShenHeroes.mixedPool99()).size());
        assertEquals(3, ShenHeroes.shenWu13().stream()
                .filter(h -> h.getGeneralId() == 224).findFirst().orElseThrow().getCountry());
        assertEquals(5, ShenHeroes.shenWu13().stream()
                .filter(h -> h.getGeneralId() == 219).findFirst().orElseThrow().getHpLimit());
    }

    @Test
    void p1P1HooksDoNotChangeOld86PoolSmallBatchDeterminism() {
        var a = SelfPlayRunner.runJunZhengBatch(10, 20261228L, ShenHeroes.mixedPool86());
        var b = SelfPlayRunner.runJunZhengBatch(10, 20261228L, ShenHeroes.mixedPool86());
        assertEquals(0, a.exceptionCount);
        assertEquals(a.traceHashes, b.traceHashes);
        assertEquals(a.stateTraces, b.stateTraces);
    }

    @Test
    void matchSetupResolvesNewB13bCidsIntoHeroObjects() {
        var heroes = MatchSetup.resolveHeroes(List.of(213, 219, 224, 226), 5, 777L);
        assertTrue(heroes.stream().anyMatch(h -> h.getGeneralId() == 213 && h.getHpLimit() == 4));
        assertTrue(heroes.stream().anyMatch(h -> h.getGeneralId() == 224 && h.getCountry() == 3));
        assertEquals(5, heroes.size());
        assertEquals(213, heroes.get(0).getGeneralId());
    }

    @Test
    void tianRenNonUseBasicDiscardGrantsMarkAndBreaksMaxHpThreshold() {
        GameEngine e = ShenTestSupport.scene(130101L,
                B13bSupport.heroWith(213, "神姜维", 4, 322), true);
        Player owner = e.getState().getSeatById(1);
        owner.setMark("tianRen", 3);
        Card sha = B13bSupport.card(130101, Card.SPELL_SHA, "杀", Suit.SPADE, 5);
        owner.getHand().add(sha);
        assertTrue(e.discardPlayerCard(owner, sha, "discard"));
        assertEquals(5, owner.getMaxHp());
        assertEquals(0, owner.getMark("tianRen"));
        assertEquals(2, owner.getHand().size(), "天任突破摸 2 张牌");
    }

    @Test
    void tianRenBoundaryIgnoresUseReasonAndEquipmentCards() {
        GameEngine e = ShenTestSupport.scene(130102L,
                B13bSupport.heroWith(213, "神姜维", 4, 322), true);
        Player owner = e.getState().getSeatById(1);
        Card sha = B13bSupport.card(130102, Card.SPELL_SHA, "杀", Suit.SPADE, 5);
        owner.getHand().add(sha);
        e.discardPlayerCard(owner, sha, "skill_sha");
        assertEquals(0, owner.getMark("tianRen"), "因使用离开手牌不应加天任");
        Card weapon = new Card(130103, 130103, 23, "诸葛连弩", Suit.CLUB, 1, 3, 0, false, null);
        owner.getHand().add(weapon);
        e.discardPlayerCard(owner, weapon, "discard");
        assertEquals(0, owner.getMark("tianRen"), "装备牌不计入基本/普通锦囊");
    }

    @Test
    void jiuFaNineDistinctCardNamesRevealsAndGainsPointDuplicate() {
        GameEngine e = ShenTestSupport.scene(130103L,
                B13bSupport.heroWith(213, "神姜维", 4, 323), true);
        Player owner = e.getState().getSeatById(1);
        B13bSupport.yes(e, 1);
        int[] points = {7, 1, 7, 2, 3, 4, 5, 6, 8};
        for (int i = points.length - 1; i >= 0; i--) {
            e.getState().getDrawPile().addTop(B13bSupport.card(131000 + i, 1, "杀", Suit.SPADE, points[i]));
        }
        int handBefore = owner.getHand().size();
        for (int i = 0; i < 9; i++) {
            Card used = B13bSupport.card(131100 + i, 100 + i, "牌名" + i, Suit.HEART, 3);
            e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                    .setActor(owner).setTarget(owner).setCard(used));
        }
        assertEquals(handBefore + 1, owner.getHand().size(), "仅点数 7 重复应恰得 1 张");
        assertTrue(owner.getHand().stream().anyMatch(c -> c.getNumber() == 7));
    }

    @Test
    void jiuFaEightDistinctNamesBoundaryDoesNotTrigger() {
        GameEngine e = ShenTestSupport.scene(130104L,
                B13bSupport.heroWith(213, "神姜维", 4, 323), true);
        Player owner = e.getState().getSeatById(1);
        B13bSupport.yes(e, 1);
        int handBefore = owner.getHand().size();
        for (int i = 0; i < 8; i++) {
            Card used = B13bSupport.card(131200 + i, 100 + i, "八牌" + i, Suit.HEART, 3);
            e.getSkillEngine().emit(TriggerTiming.CARD_SETTLED, new SkillContext(e, TriggerTiming.CARD_SETTLED)
                    .setActor(owner).setTarget(owner).setCard(used));
        }
        assertEquals(handBefore, owner.getHand().size());
    }

    @Test
    void pingXiangLimitedOnceLosesJiuFaSetsHandLimitAndRejectsSecondUse() {
        GameEngine e = ShenTestSupport.scene(130105L,
                B13bSupport.heroWith(213, "神姜维", 12, 323, 324), true);
        Player owner = e.getState().getSeatById(1);
        assertTrue(e.triggerActiveSkill(1, "sn_pingxiang", List.of(2), List.of()));
        assertEquals(3, owner.getMaxHp());
        assertFalse(owner.getActiveGeneralSkillIds().contains(323), "平襄后应失去九伐");
        assertEquals(1, owner.getMark("pxMaxAsHand"));
        assertEquals(3, e.getHandLimit(owner));
        assertEquals(1, e.getState().getGlobalMark("lim:1:324"));
        assertFalse(e.triggerActiveSkill(1, "sn_pingxiang", List.of(2), List.of()), "限定技二次发动须拒绝");
        assertEquals(3, owner.getMaxHp());
    }

    @Test
    void pingXiangMaxHpNotAboveNineBoundaryRejected() {
        GameEngine e = ShenTestSupport.scene(130106L,
                B13bSupport.heroWith(213, "神姜维", 9, 324), true);
        Player owner = e.getState().getSeatById(1);
        assertFalse(e.triggerActiveSkill(1, "sn_pingxiang", List.of(2), List.of()));
        assertEquals(9, owner.getMaxHp());
        assertEquals(0, e.getState().getGlobalMark("lim:1:324"));
    }

    @Test
    void b13bPool99SmallSelfPlayDoubleRunTraceMatchesAndZeroException() {
        var a = SelfPlayRunner.runJunZhengBatch(10, 12345L, ShenHeroes.mixedPool99());
        var b = SelfPlayRunner.runJunZhengBatch(10, 12345L, ShenHeroes.mixedPool99());
        assertEquals(0, a.exceptionCount);
        assertEquals(a.traceHashes, b.traceHashes);
        assertEquals(a.stateTraces, b.stateTraces);
    }
}
