package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.LinShanHeroes;
import com.sgsreplica.core.sgs.event.EventType;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.EquipSlot;
import com.sgsreplica.core.sgs.model.Equipment;
import com.sgsreplica.core.sgs.model.Hero;
import com.sgsreplica.core.sgs.model.Identity;
import com.sgsreplica.core.sgs.model.Phase;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.rule.DistanceRules;
import com.sgsreplica.core.sgs.skill.EquipmentSkillFactory;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.TriggerTiming;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.sgsreplica.core.sgs.B12aSupport.act;
import static com.sgsreplica.core.sgs.B12aSupport.c;
import static com.sgsreplica.core.sgs.B12aSupport.cardsPick;
import static com.sgsreplica.core.sgs.B12aSupport.cn;
import static com.sgsreplica.core.sgs.B12aSupport.engine;
import static com.sgsreplica.core.sgs.B12aSupport.judgeTop;
import static com.sgsreplica.core.sgs.B12aSupport.ok;
import static com.sgsreplica.core.sgs.B12aSupport.script;
import static com.sgsreplica.core.sgs.B12aSupport.seatPick;
import static com.sgsreplica.core.sgs.B12aSupport.setTurn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-2a 山包 8 将单测：19 个测试方法，每将覆盖正向与边界/否定（含急袭衍生技）。 */
class ShanHeroesB12aTest {

    private static SkillContext phaseStart(GameEngine e, Player owner, Phase phase) {
        SkillContext ctx = new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(owner).setTarget(owner).setPhase(phase);
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, ctx);
        return ctx;
    }

    @Test
    void qiaoBianSkipDrawStealsFromTwoAndBingliangSkipDoesNotTrigger() {
        GameEngine e = engine(140001L, 51, null, null);
        Player zhang = e.getState().getSeats().get(0);
        Player t1 = e.getState().getSeats().get(1);
        Player t2 = e.getState().getSeats().get(2);
        Card cost = c(3001, 3, Suit.HEART);
        Card c1 = c(3002, 1, Suit.CLUB);
        Card c2 = c(3003, 3, Suit.HEART);
        zhang.getHand().add(cost);
        t1.getHand().add(c1);
        t1.getHand().add(c(3004, 1, Suit.SPADE));
        t2.getHand().add(c2);
        t2.getHand().add(c(3005, 1, Suit.CLUB));
        script(e, zhang.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:qiaoBian", ok()).on("qiaoBian_cost", cardsPick(cost.getUid()))
                .on("ls_multiSeat:qiaoBian_drawTargets", seatPick(t1.getSeatId(), t2.getSeatId()))
                .on("qiaoBian_takeCard", cardsPick(c1.getUid()), cardsPick(c2.getUid())));
        setTurn(e, zhang, Phase.JUDGE);
        e.step();
        assertEquals(Phase.PLAY, e.getState().getPhase());
        Set<Integer> zHand = zhang.getHand().stream().map(Card::getUid)
                .collect(java.util.stream.Collectors.toSet());
        assertEquals(Set.of(c1.getUid(), c2.getUid()), zHand);
        assertEquals(1, t1.getHand().size());
        assertEquals(1, t2.getHand().size());

        B12aSupport.Scripted sc2 = script(e, zhang.getSeatId(), new B12aSupport.Scripted());
        zhang.getHand().add(c(3006, 1, Suit.CLUB));
        int zBeforeSkip = zhang.getHand().size();
        setTurn(e, zhang, Phase.JUDGE);
        zhang.getTurnFlags().skipPhase(Phase.DRAW, "DEFAULT");
        e.step();
        assertEquals(0, sc2.countPurpose("ls_yes:qiaoBian"));
        assertEquals(zBeforeSkip, zhang.getHand().size());
    }

    @Test
    void qiaoBianMoveEquipToEmptySlotAndJudgeSkipKeepsDelayedCard() {
        GameEngine e = engine(140002L, 51, null, null);
        Player zhang = e.getState().getSeats().get(0);
        Player holder = e.getState().getSeats().get(1);
        Player recv = e.getState().getSeats().get(2);
        zhang.getHand().add(c(3010, 1, Suit.CLUB));
        Card weapon = B12aSupport.weapon(3011, "青釭剑");
        holder.equip(new Equipment(weapon, EquipSlot.WEAPON, 2, 0, 0));
        script(e, zhang.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:qiaoBian", ok()).on("qiaoBian_move_card", cardsPick(weapon.getUid()))
                .on("ls_seat:qiaoBian_moveTarget", seatPick(recv.getSeatId())));
        SkillContext ctx = phaseStart(e, zhang, Phase.PLAY);
        assertTrue(ctx.getBoolean("skipPhase"));
        assertEquals("QIAO_BIAN", ctx.getString("skipCause", ""));
        assertTrue(recv.getEquipment(EquipSlot.WEAPON).isPresent());
        assertFalse(holder.getEquipment(EquipSlot.WEAPON).isPresent());

        GameEngine j = engine(140021L, 51);
        Player zj = j.getState().getSeats().get(0);
        zj.getHand().add(c(3012, 1, Suit.CLUB));
        Card le = c(3013, Card.SPELL_LEBU, Suit.HEART);
        zj.getJudgeArea().add(le);
        script(j, zj.getSeatId(), new B12aSupport.Scripted().on("ls_yes:qiaoBian", ok()));
        SkillContext jctx = phaseStart(j, zj, Phase.JUDGE);
        assertTrue(jctx.getBoolean("skipPhase"));
        assertTrue(zj.getJudgeArea().contains(le));
        assertEquals(0, j.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count());

        SkillContext prepCtx = phaseStart(j, zj, Phase.PREPARE);
        assertFalse(prepCtx.getBoolean("skipPhase"));
    }

    @Test
    void tunTianNonHeartRetainsJudgeCardOutsideDeckAndReducesDistance() {
        GameEngine e = engine(140003L, 52, null, null);
        Player deng = e.getState().getSeats().get(0);
        Player other = e.getState().getSeats().get(2);
        setTurn(e, other, Phase.PLAY);
        int baseDis = DistanceRules.seatDistance(e.getState(), deng, other, true, false, 0, 0).dis();
        Card lost = c(3101, 1, Suit.CLUB);
        deng.getHand().add(lost);
        script(e, deng.getSeatId(), new B12aSupport.Scripted().on("ls_yes:tunTian", ok(), ok(), ok()));
        judgeTop(e, Suit.CLUB);
        e.discardHandCardBy(deng, lost, other, "guohe");
        List<Card> tians = deng.getOutsideCardsForSkill(123);
        assertEquals(1, tians.size());
        assertFalse(e.getState().getDiscardPile().stream().anyMatch(x -> x.getUid() == tians.get(0).getUid()));
        long flips = e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count();
        assertEquals(1, flips);
        int newDis = DistanceRules.seatDistance(e.getState(), deng, other, true, false, 0, 0).dis();
        assertEquals(baseDis - 1, newDis);

        GameEngine e2 = engine(140031L, 52, null, null);
        Player d2 = e2.getState().getSeats().get(0);
        setTurn(e2, otherIn(e2), Phase.PLAY);
        Card lost2 = c(3111, 1, Suit.CLUB);
        d2.getHand().add(lost2);
        script(e2, d2.getSeatId(), new B12aSupport.Scripted().on("ls_yes:tunTian", ok()));
        judgeTop(e2, Suit.HEART);
        e2.discardHandCardBy(d2, lost2, e2.getState().getCurrentPlayer(), "guohe");
        assertTrue(d2.getOutsideCardsForSkill(123).isEmpty());
        assertTrue(e2.getState().getDiscardPile().stream().anyMatch(x -> x.getUid() > 0 && x.getSuit() == Suit.HEART));
    }

    private static Player otherIn(GameEngine e) {
        return e.getState().getSeats().get(1);
    }

    @Test
    void tunTianBatchLossJudgesOnceAndOwnTurnLossDoesNot() {
        GameEngine e = engine(140032L, 52, null, null);
        Player deng = e.getState().getSeats().get(0);
        setTurn(e, e.getState().getSeats().get(1), Phase.PLAY);
        List<Card> batch = List.of(c(3121, 1, Suit.CLUB), c(3122, 1, Suit.SPADE));
        script(e, deng.getSeatId(), new B12aSupport.Scripted().on("ls_yes:tunTian", ok(), ok()));
        judgeTop(e, Suit.CLUB);
        e.getSkillEngine().notifyCardLost(deng, batch, "di_meng_out", true);
        assertEquals(1, deng.getOutsideCardsForSkill(123).size());
        assertEquals(1, e.getEventBus().getHistory().stream()
                .filter(ev -> ev.getType() == EventType.JUDGE_FLIP).count());

        setTurn(e, deng, Phase.PLAY);
        e.getSkillEngine().notifyCardLost(deng, List.of(c(3123, 1, Suit.CLUB)), "self_play", true);
        assertEquals(1, deng.getOutsideCardsForSkill(123).size());
    }

    @Test
    void zaoXianAwakensAtThreeTianGrantsJiXiAndJiXiConsumesTian() {
        GameEngine e = engine(140004L, 52, null, null);
        Player deng = e.getState().getSeats().get(0);
        for (int i = 0; i < 2; i++) {
            deng.addOutsideCard(123, c(3130 + i, 1, Suit.CLUB));
        }
        phaseStart(e, deng, Phase.PREPARE);
        assertFalse(deng.getActiveGeneralSkillIds().contains(139));
        deng.addOutsideCard(123, c(3133, 1, Suit.CLUB));
        phaseStart(e, deng, Phase.PREPARE);
        assertTrue(deng.getActiveGeneralSkillIds().contains(139));
        assertEquals(3, deng.getMaxHp());
        assertEquals(1, e.getState().getGlobalMark("awk:" + deng.getSeatId() + ":124"));
        phaseStart(e, deng, Phase.PREPARE);
        assertEquals(3, deng.getMaxHp());

        setTurn(e, deng, Phase.PLAY);
        Player target = e.getState().getSeats().get(1);
        Card targetCard = c(3140, 3, Suit.HEART);
        target.getHand().add(targetCard);
        Card tian = deng.getOutsideCardsForSkill(123).get(0);
        assertTrue(e.canPlayConvertedCard(Card.SPELL_SHUNSHOU,
                List.of(tian.getUid()), List.of(target.getSeatId())));
        e.playConvertedCard(Card.SPELL_SHUNSHOU, List.of(tian.getUid()), List.of(target.getSeatId()));
        assertEquals(2, deng.getOutsideCardsForSkill(123).size());
        assertFalse(deng.getOutsideCards().stream().anyMatch(x -> x.getUid() == tian.getUid()));
        assertTrue(e.getState().getDiscardPile().stream().anyMatch(x -> x.getUid() == tian.getUid()));
        assertTrue(deng.getHand().contains(targetCard));
    }

    @Test
    void tiaoXinDeclineStripsFieldNotJudgeAndAcceptUsesSha() {
        GameEngine e = engine(140005L, 53, null, null);
        Player jiang = e.getState().getSeats().get(0);
        Player target = e.getState().getSeats().get(1);
        Card tSha = c(3201, 1, Suit.CLUB);
        Card stripMe = c(3202, 3, Suit.HEART);
        target.getHand().add(tSha);
        target.getHand().add(stripMe);
        Card judgeKeep = c(3203, Card.SPELL_LEBU, Suit.HEART);
        target.getJudgeArea().add(judgeKeep);
        setTurn(e, jiang, Phase.PLAY);
        script(e, target.getSeatId(), new B12aSupport.Scripted().on("tiao_xin_sha", RequestDecision.pass()));
        script(e, jiang.getSeatId(), new B12aSupport.Scripted().on("tiaoXin_strip", cardsPick(stripMe.getUid())));
        assertTrue(e.triggerActiveSkill(jiang.getSeatId(), "tiaoXin", List.of(target.getSeatId()), List.of()));
        assertFalse(target.getHand().contains(stripMe));
        assertTrue(target.getHand().contains(tSha));
        assertTrue(target.getJudgeArea().contains(judgeKeep));
        assertFalse(e.triggerActiveSkill(jiang.getSeatId(), "tiaoXin", List.of(target.getSeatId()), List.of()));

        GameEngine e2 = engine(140051L, 53, null, null);
        Player j2 = e2.getState().getSeats().get(0);
        Player t2 = e2.getState().getSeats().get(1);
        Card ts = c(3210, 1, Suit.CLUB);
        t2.getHand().add(ts);
        setTurn(e2, j2, Phase.PLAY);
        script(e2, t2.getSeatId(), new B12aSupport.Scripted().on("tiao_xin_sha", RequestDecision.ofCard(ts.getUid())));
        int hpBefore = j2.getHp();
        e2.triggerActiveSkill(j2.getSeatId(), "tiaoXin", List.of(t2.getSeatId()), List.of());
        assertEquals(hpBefore - 1, j2.getHp());
        assertTrue(e2.getState().getDiscardPile().stream().anyMatch(x -> x.getUid() == ts.getUid()));
    }

    @Test
    void tiaoXinOutOfRangeTargetRejectedWithoutEffect() {
        GameEngine e = engine(140052L, 53, null, null, null);
        Player jiang = e.getState().getSeats().get(0);
        Player far = e.getState().getSeats().get(2);
        far.getHand().add(c(3220, 1, Suit.CLUB));
        setTurn(e, jiang, Phase.PLAY);
        assertFalse(e.triggerActiveSkill(jiang.getSeatId(), "tiaoXin", List.of(far.getSeatId()), List.of()));
        assertEquals(1, far.getHand().size());
    }

    @Test
    void zhiJiOrderHealThenMaxReductionAndGainsGuanXingOnce() {
        GameEngine e = engine(140006L, 53);
        Player j = e.getState().getSeats().get(0);
        j.setMaxHp(4);
        j.setHp(3);
        script(e, j.getSeatId(), new B12aSupport.Scripted().on("ls_zhiJi_opt", act("opt1")));
        phaseStart(e, j, Phase.PREPARE);
        assertEquals(3, j.getMaxHp());
        assertEquals(3, j.getHp());
        assertTrue(j.getActiveGeneralSkillIds().contains(35));
        assertEquals(1, e.getState().getGlobalMark("awk:" + j.getSeatId() + ":126"));
        phaseStart(e, j, Phase.PREPARE);
        assertEquals(3, j.getMaxHp());

        GameEngine e2 = engine(140061L, 53);
        Player j2 = e2.getState().getSeats().get(0);
        script(e2, j2.getSeatId(), new B12aSupport.Scripted().on("ls_zhiJi_opt", act("opt2")));
        phaseStart(e2, j2, Phase.PREPARE);
        assertEquals(2, j2.getHand().size());
        assertEquals(3, j2.getMaxHp());

        GameEngine e3 = engine(140062L, 53);
        Player j3 = e3.getState().getSeats().get(0);
        j3.getHand().add(c(3250, 1, Suit.CLUB));
        B12aSupport.Scripted sc3 = script(e3, j3.getSeatId(), new B12aSupport.Scripted());
        phaseStart(e3, j3, Phase.PREPARE);
        assertEquals(0, sc3.countPurpose("ls_zhiJi_opt"));
        assertEquals(4, j3.getMaxHp());
    }

    @Test
    void xiangLeDiscardBasicAllowsShaOtherwiseIneffectiveBeforeShan() {
        GameEngine e = engine(140007L, 54, null);
        Player liu = e.getState().getSeats().get(0);
        Player src = e.getState().getSeats().get(1);
        Card sha = c(3301, 1, Suit.CLUB);
        src.getHand().add(sha);
        B12aSupport.Scripted scLiu = script(e, liu.getSeatId(), new B12aSupport.Scripted());
        script(e, src.getSeatId(), new B12aSupport.Scripted().on("xiangLe_cost", RequestDecision.pass()));
        setTurn(e, src, Phase.PLAY);
        e.playCard(sha.getUid(), List.of(liu.getSeatId()));
        assertEquals(liu.getMaxHp(), liu.getHp());
        assertEquals(0, scLiu.log.stream().filter(r -> r.getType() == RequestType.SHAN).count());

        GameEngine e2 = engine(140071L, 54, null);
        Player liu2 = e2.getState().getSeats().get(0);
        Player src2 = e2.getState().getSeats().get(1);
        Card sha2 = c(3310, 1, Suit.CLUB);
        Card extraBasic = c(3311, 3, Suit.HEART);
        src2.getHand().add(sha2);
        src2.getHand().add(extraBasic);
        script(e2, src2.getSeatId(), new B12aSupport.Scripted()
                .on("xiangLe_cost", cardsPick(extraBasic.getUid())));
        setTurn(e2, src2, Phase.PLAY);
        e2.playCard(sha2.getUid(), List.of(liu2.getSeatId()));
        assertEquals(liu2.getMaxHp() - 1, liu2.getHp());
        assertFalse(src2.getHand().contains(extraBasic));
    }

    @Test
    void fangQuanExtraTurnSequenceReturnsToLiuShanNextAndEmptyHandDenied() {
        GameEngine e = engine(140008L, 54, null, null, null);
        Player liu = e.getState().getSeats().get(0);
        Player target = e.getState().getSeats().get(3);
        Player nextAfterLiu = e.getState().getSeats().get(1);
        Card liuCard = c(3401, 1, Suit.CLUB);
        liu.getHand().add(liuCard);
        liu.getHand().add(c(3402, 3, Suit.HEART));
        script(e, liu.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:fangQuan", ok()).on("ls_yes:fangQuanGive", ok())
                .on("ls_seat:fangQuan_target", seatPick(target.getSeatId()))
                .on("fangQuan_discard", cardsPick(liuCard.getUid())));
        int historyBefore = e.getEventBus().getHistory().size();
        setTurn(e, liu, Phase.JUDGE);
        liu.getTurnFlags().skipPhase(Phase.DRAW);
        e.step();
        assertEquals(Phase.DISCARD, e.getState().getPhase());
        for (int i = 0; i < 20; i++) {
            List<Integer> ts = turnStartSeatsAfter(e, historyBefore);
            if (ts.size() >= 2) {
                assertEquals(target.getSeatId(), ts.get(0).intValue());
                assertEquals(nextAfterLiu.getSeatId(), ts.get(1).intValue());
                return;
            }
            e.step();
        }
        throw new AssertionError("未在限定步数内完成放权额外回合轮转");
    }

    private static List<Integer> turnStartSeatsAfter(GameEngine e, int fromIndex) {
        List<Integer> out = new ArrayList<>();
        List<com.sgsreplica.core.sgs.event.GameEvent> h = e.getEventBus().getHistory();
        for (int i = fromIndex; i < h.size(); i++) {
            if (h.get(i).getType() == EventType.TURN_START) {
                out.add(h.get(i).getActorSeatId());
            }
        }
        return out;
    }

    @Test
    void fangQuanEmptyHandAtPlayStartNotAllowed() {
        GameEngine e = engine(140081L, 54);
        Player liu = e.getState().getSeats().get(0);
        liu.getHand().clear();
        B12aSupport.Scripted sc = script(e, liu.getSeatId(), new B12aSupport.Scripted());
        setTurn(e, liu, Phase.JUDGE);
        liu.getTurnFlags().skipPhase(Phase.DRAW);
        e.step();
        assertEquals(Phase.PLAY, e.getState().getPhase());
        assertEquals(0, sc.countPurpose("ls_yes:fangQuan"));
    }

    @Test
    void ruoYuLordOnlyMinOrTiedHpAddsMaxAndGainsJiJiang() {
        GameEngine e = engine(140009L, 54, null, null);
        Player liu = e.getState().getSeats().get(0);
        liu.setIdentity(Identity.LORD);
        liu.setMaxHp(3);
        liu.setHp(2);
        for (int i = 1; i < 5; i++) {
            e.getState().getSeats().get(i).setHp(i == 1 ? 2 : 4);
        }
        phaseStart(e, liu, Phase.PREPARE);
        assertEquals(4, liu.getMaxHp());
        assertEquals(3, liu.getHp());
        assertTrue(liu.getActiveGeneralSkillIds().contains(32));
        assertEquals(1, e.getState().getGlobalMark("awk:" + liu.getSeatId() + ":129"));

        GameEngine e2 = engine(140091L, 54, null, null);
        Player liu2 = e2.getState().getSeats().get(0);
        liu2.setIdentity(Identity.LORD);
        liu2.setMaxHp(3);
        liu2.setHp(3);
        e2.getState().getSeats().get(1).setHp(1);
        phaseStart(e2, liu2, Phase.PREPARE);
        assertEquals(3, liu2.getMaxHp());

        GameEngine e3 = engine(140092L, 54, null, null);
        Player liu3 = e3.getState().getSeats().get(0);
        liu3.setIdentity(Identity.REBEL);
        phaseStart(e3, liu3, Phase.PREPARE);
        assertFalse(liu3.getActiveGeneralSkillIds().contains(32));
    }

    @Test
    void jiAngDrawsOnRedShaDuelAndTwoRedZhangbaNotBlackSha() {
        GameEngine e = engine(140010L, 55, null);
        Player sun = e.getState().getSeats().get(0);
        Player other = e.getState().getSeats().get(1);
        Card redSha = c(3501, 1, Suit.HEART);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(sun).setTarget(other).setCard(redSha));
        assertEquals(1, sun.getHand().size());
        Card duel = c(3502, Card.SPELL_JUEDOU, Suit.CLUB);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED).setActor(other).setTarget(sun).setCard(duel));
        assertEquals(2, sun.getHand().size());
        Card blackSha = c(3503, 1, Suit.SPADE);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                        .setActor(other).setTarget(sun).setCard(blackSha));
        assertEquals(2, sun.getHand().size());

        Card r1 = cn(3504, 1, Suit.HEART, 6);
        Card r2 = cn(3505, 3, Suit.DIAMOND, 8);
        Card virtualRed = EquipmentSkillFactory.buildVirtualShaFromMaterials(880001, r1, r2);
        e.getSkillEngine().emit(TriggerTiming.CARD_TARGET_SELECTED,
                new SkillContext(e, TriggerTiming.CARD_TARGET_SELECTED)
                        .setActor(sun).setTarget(other).setCard(virtualRed));
        assertEquals(3, sun.getHand().size());
    }

    @Test
    void hunZiAwakensExactlyAtOneHpKeepsSkillsAfterFullHeal() {
        GameEngine e = engine(140011L, 55);
        Player sun = e.getState().getSeats().get(0);
        sun.setMaxHp(4);
        sun.setHp(2);
        phaseStart(e, sun, Phase.PREPARE);
        assertEquals(4, sun.getMaxHp());
        sun.setHp(1);
        phaseStart(e, sun, Phase.PREPARE);
        assertEquals(3, sun.getMaxHp());
        assertTrue(sun.getActiveGeneralSkillIds().contains(55));
        assertTrue(sun.getActiveGeneralSkillIds().contains(108));
        e.healPlayer(sun, 5);
        assertEquals(3, sun.getHp());
        B12aSupport.Scripted scSun = script(e, sun.getSeatId(), new B12aSupport.Scripted());
        phaseStart(e, sun, Phase.PREPARE);
        assertEquals(0, scSun.countPurpose("ls_seat:yingHun_target"));
        assertEquals(3, sun.getMaxHp());
    }

    @Test
    void zhiBaPindianWinLoseNonWuAndPostHunZiRefuse() {
        Hero wuHero = LinShanHeroes.byId(50);
        Hero weiHero = LinShanHeroes.byId(44);
        GameEngine e = B12aSupport.engineWithHeroes(140012L, new Hero(55, "孙策", 4, List.of(130, 131, 132), 1, 3),
                wuHero, weiHero, wuHero, wuHero);
        Player sun = e.getState().getSeats().get(0);
        Player wu = e.getState().getSeats().get(1);
        Player wei = e.getState().getSeats().get(2);
        sun.setIdentity(Identity.LORD);
        Card sunHigh = cn(3510, 1, Suit.CLUB, 13);
        Card wuLow = cn(3511, 1, Suit.CLUB, 1);
        sun.getHand().add(sunHigh);
        wu.getHand().add(wuLow);
        script(e, sun.getSeatId(), new B12aSupport.Scripted()
                .on("pindian_card", cardsPick(sunHigh.getUid()))
                .on("ls_yes:zhiBaTake", ok(), ok()));
        script(e, wu.getSeatId(), new B12aSupport.Scripted().on("pindian_card", cardsPick(wuLow.getUid())));
        setTurn(e, wu, Phase.PLAY);
        assertTrue(e.triggerActiveSkill(wu.getSeatId(), "zhiBa", List.of(sun.getSeatId()), List.of()));
        assertTrue(sun.getHand().contains(wuLow));
        assertTrue(sun.getHand().contains(sunHigh));
        assertFalse(e.triggerActiveSkill(wu.getSeatId(), "zhiBa", List.of(sun.getSeatId()), List.of()));

        assertFalse(e.triggerActiveSkill(wei.getSeatId(), "zhiBa", List.of(sun.getSeatId()), List.of()));
        assertEquals(1, e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == EventType.PINDIAN).count());

        sun.setHp(1);
        sun.getHand().add(c(3512, 3, Suit.HEART));
        phaseStart(e, sun, Phase.PREPARE);
        script(e, sun.getSeatId(), new B12aSupport.Scripted().on("ls_yes:zhiBaAccept", RequestDecision.pass())
                .on("pindian_card", cardsPick(sun.getHand().get(0).getUid())));
        Player wu2 = e.getState().getSeats().get(3);
        wu2.getHand().add(c(3513, 1, Suit.CLUB));
        e.getSkillEngine().onTurnStarted(wu2);
        setTurn(e, wu2, Phase.PLAY);
        assertTrue(e.triggerActiveSkill(wu2.getSeatId(), "zhiBa", List.of(sun.getSeatId()), List.of()));
        assertEquals(1, e.getEventBus().getHistory().stream().filter(ev -> ev.getType() == EventType.PINDIAN).count());
    }

    @Test
    void zhiJianEmptySlotOnlyUnlimitedPerTurnAndHandEquipOnly() {
        GameEngine e = engine(140013L, 56, null, null);
        Player zhao = e.getState().getSeats().get(0);
        Player t1 = e.getState().getSeats().get(1);
        Player t2 = e.getState().getSeats().get(2);
        Card w1 = B12aSupport.weapon(3601, "青釭剑");
        Card w2 = B12aSupport.weapon(3602, "丈八蛇矛");
        zhao.getHand().add(w1);
        zhao.getHand().add(w2);
        zhao.getHand().add(c(3603, 1, Suit.CLUB));
        setTurn(e, zhao, Phase.PLAY);
        assertTrue(e.triggerActiveSkill(zhao.getSeatId(), "zhiJian",
                List.of(t1.getSeatId()), List.of(w1.getUid())));
        assertTrue(t1.getEquipment(EquipSlot.WEAPON).isPresent());
        assertEquals(3, zhao.getHand().size());

        assertTrue(e.triggerActiveSkill(zhao.getSeatId(), "zhiJian",
                List.of(t2.getSeatId()), List.of(w2.getUid())));
        assertTrue(t2.getEquipment(EquipSlot.WEAPON).isPresent());
        assertEquals(3, zhao.getHand().size());

        t1.getHand().add(c(3604, 1, Suit.CLUB));
        int t1HandBefore = t1.getHand().size();
        assertFalse(e.triggerActiveSkill(zhao.getSeatId(), "zhiJian",
                List.of(t1.getSeatId()), List.of(3603)));
        assertEquals(t1HandBefore, t1.getHand().size());
    }

    @Test
    void guZhengReturnsOneAndOptionalRemainderAndSingleCardPool() {
        GameEngine e = engine(140014L, 56, null);
        Player zhao = e.getState().getSeats().get(0);
        Player other = e.getState().getSeats().get(1);
        Card u1 = c(3610, 1, Suit.CLUB);
        Card u2 = c(3611, 3, Suit.HEART);
        Card u3 = c(3612, 1, Suit.SPADE);
        other.getHand().add(u1);
        other.getHand().add(u2);
        other.getHand().add(u3);
        other.setHp(2);
        script(e, zhao.getSeatId(), new B12aSupport.Scripted()
                .on("guZheng_return", cardsPick(u1.getUid())).on("guZheng_take", cardsPick(u2.getUid())));
        setTurn(e, other, Phase.DISCARD);
        e.discard(List.of(u1.getUid(), u2.getUid(), u3.getUid()));
        e.step();
        assertEquals(List.of(u1.getUid()), other.getHand().stream().map(Card::getUid).toList());
        assertEquals(List.of(u2.getUid()), zhao.getHand().stream().map(Card::getUid).toList());
        assertTrue(e.getState().getDiscardPile().contains(u3));

        GameEngine e2 = engine(140141L, 56, null);
        Player z2 = e2.getState().getSeats().get(0);
        Player o2 = e2.getState().getSeats().get(1);
        Card only = c(3620, 1, Suit.CLUB);
        o2.getHand().add(only);
        o2.setHp(2);
        script(e2, z2.getSeatId(), new B12aSupport.Scripted().on("guZheng_return", cardsPick(only.getUid())));
        setTurn(e2, o2, Phase.DISCARD);
        e2.discard(List.of(only.getUid()));
        e2.step();
        assertEquals(0, z2.getHand().size());
        assertTrue(o2.getHand().contains(only));
    }

    @Test
    void huaShenInitialCandidatesExactPoolAndRevealOverrides() {
        assertEquals(58, LinShanHeroes.mixedPool58().size());
        assertEquals(57, LinShanHeroes.avatarCandidatePool().size());
        assertEquals(57, LinShanHeroes.avatarCandidatePool().stream()
                .map(Hero::getGeneralId).distinct().count());
        GameEngine e = engine(140015L, 57);
        Player zuo = e.getState().getSeats().get(0);
        List<Integer> owned = zuo.getAvatarOwnedGeneralIds();
        assertEquals(2, owned.size());
        assertFalse(owned.contains(57));
        assertEquals(55, zuo.getAvatarRemainingPool().size());
        assertTrue(owned.contains(zuo.getAvatarRevealedGeneralId()));
        int skill = zuo.getAvatarRevealedSkillId();
        assertTrue(zuo.getActiveGeneralSkillIds().contains(skill));
        Hero revealedHero = LinShanHeroes.findPoolHeroById(zuo.getAvatarRevealedGeneralId());
        assertNotNull(revealedHero);
        assertEquals(revealedHero.getGender(), zuo.getGender());
        assertEquals(revealedHero.getCountry(), zuo.getCountry());
        assertTrue(skillTagsAllowAvatar(skill));
        assertTrue(zuo.toTraceString().contains(":hs="));
    }

    private static boolean skillTagsAllowAvatar(int sid) {
        var sk = GeneralSkillFactory.create(sid);
        return sk != null && !sk.tags().contains(com.sgsreplica.core.sgs.skill.SkillTag.LIMITED)
                && !sk.tags().contains(com.sgsreplica.core.sgs.skill.SkillTag.AWAKENING)
                && !sk.tags().contains(com.sgsreplica.core.sgs.skill.SkillTag.LORD_ONLY);
    }

    @Test
    void huaShenKeepKeepsTianSwitchGeneralClearsTianAndSkill() {
        GameEngine e = engine(140016L, 57);
        Player zuo = e.getState().getSeats().get(0);
        int g0 = zuo.getAvatarRevealedGeneralId();
        int s0 = zuo.getAvatarRevealedSkillId();
        int g1 = zuo.getAvatarOwnedGeneralIds().stream().filter(x -> x != g0).findFirst().orElseThrow();
        int s1 = LinShanHeroes.findPoolHeroById(g1).getSkillIds().stream()
                .filter(ShanHeroesB12aTest::skillTagsAllowAvatar).min(Integer::compareTo).orElseThrow();
        Card tian = c(3701, 1, Suit.CLUB);
        zuo.addOutsideCard(123, tian);

        script(e, zuo.getSeatId(), new B12aSupport.Scripted().on("ls_huashen_change", act("keep")));
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(zuo).setTarget(zuo));
        assertEquals(1, zuo.getOutsideCardsForSkill(123).size());
        assertEquals(s0, zuo.getAvatarRevealedSkillId());

        script(e, zuo.getSeatId(), new B12aSupport.Scripted().on("ls_huashen_change", act("hs:" + g1 + ":" + s1)));
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(zuo).setTarget(zuo));
        assertEquals(g1, zuo.getAvatarRevealedGeneralId());
        assertEquals(s1, zuo.getAvatarRevealedSkillId());
        assertEquals(0, zuo.getOutsideCardsForSkill(123).size());
        assertTrue(e.getState().getDiscardPile().contains(tian));
        Hero h1 = LinShanHeroes.findPoolHeroById(g1);
        assertEquals(h1.getCountry(), zuo.getCountry());
    }

    @Test
    void xinShengAddsOneAvatarPerDamagePointAndStopsWhenPoolEmpty() {
        GameEngine e = engine(140017L, 57, null);
        Player zuo = e.getState().getSeats().get(0);
        int ownedBefore = zuo.getAvatarOwnedGeneralIds().size();
        zuo.setHp(zuo.getMaxHp());
        e.dealDamage(zuo, e.getState().getSeats().get(1), 2, "normal", c(3710, 1, Suit.CLUB));
        assertEquals(ownedBefore + 2, zuo.getAvatarOwnedGeneralIds().size());
        assertEquals(new HashSet<>(zuo.getAvatarOwnedGeneralIds()).size(), zuo.getAvatarOwnedGeneralIds().size());

        zuo.getAvatarRemainingPool().clear();
        zuo.setHp(zuo.getMaxHp());
        e.dealDamage(zuo, e.getState().getSeats().get(1), 1, "normal", c(3711, 1, Suit.CLUB));
        assertEquals(ownedBefore + 2, zuo.getAvatarOwnedGeneralIds().size());
    }

    private GameEngine runBeiGe(Suit judgeSuit, boolean srcFaceDown) {
        GameEngine e = engine(140018L + judgeSuit.getCode(), 58, null, null);
        Player cai = e.getState().getSeats().get(0);
        Player victim = e.getState().getSeats().get(1);
        Player source = e.getState().getSeats().get(2);
        cai.getHand().add(c(3800, 1, Suit.CLUB));
        victim.getHand().add(c(3801, 3, Suit.HEART));
        for (int i = 0; i < 3; i++) {
            source.getHand().add(c(3802 + i, 1, Suit.CLUB));
        }
        source.setFaceDown(srcFaceDown);
        script(e, cai.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:beiGe", ok()).on("beiGe_cost", cardsPick(cai.getHand().get(0).getUid())));
        judgeTop(e, judgeSuit);
        e.dealDamage(victim, source, 1, "normal", c(3810, 1, Suit.SPADE));
        return e;
    }

    @Test
    void beiGeFourSuitEffectsAndFlipBackToggle() {
        GameEngine h = runBeiGe(Suit.HEART, false);
        assertEquals(h.getState().getSeats().get(1).getMaxHp(), h.getState().getSeats().get(1).getHp());

        GameEngine d = runBeiGe(Suit.DIAMOND, false);
        assertEquals(3, d.getState().getSeats().get(1).getHand().size());

        GameEngine cl = runBeiGe(Suit.CLUB, false);
        assertEquals(1, cl.getState().getSeats().get(2).getHand().size());

        GameEngine sp = runBeiGe(Suit.SPADE, false);
        assertTrue(sp.getState().getSeats().get(2).isFaceDown());
        GameEngine spBack = runBeiGe(Suit.SPADE, true);
        assertFalse(spBack.getState().getSeats().get(2).isFaceDown());
    }

    @Test
    void beiGeOncePerDamageEventAndNotWhileDyingUnsaved() {
        GameEngine e = engine(140019L, 58, null, null);
        Player cai = e.getState().getSeats().get(0);
        Player victim = e.getState().getSeats().get(1);
        cai.getHand().add(c(3820, 1, Suit.CLUB));
        victim.setMaxHp(4);
        victim.setHp(4);
        B12aSupport.Scripted sc = script(e, cai.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:beiGe", ok(), ok()).on("beiGe_cost", cardsPick(cai.getHand().get(0).getUid())));
        judgeTop(e, Suit.HEART);
        e.dealDamage(victim, e.getState().getSeats().get(2), 2, "normal", c(3821, 1, Suit.CLUB));
        assertEquals(1, sc.countPurpose("ls_yes:beiGe"));

        GameEngine e2 = engine(140191L, 58, null, null);
        Player cai2 = e2.getState().getSeats().get(0);
        Player v2 = e2.getState().getSeats().get(1);
        cai2.getHand().add(c(3830, 1, Suit.CLUB));
        v2.setHp(1);
        B12aSupport.Scripted sc2 = script(e2, cai2.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:beiGe", ok()));
        e2.dealDamage(v2, e2.getState().getSeats().get(2), 1, "normal", c(3831, 1, Suit.CLUB));
        assertTrue(v2.isDead());
        assertEquals(0, sc2.countPurpose("ls_yes:beiGe"));
    }

    @Test
    void duanChangKillerLosesAllGeneralSkillsKeepsEquipAndResetsOverride() {
        GameEngine e = engine(140020L, 55, 58, null);
        Player killer = e.getState().getSeats().get(0);
        Player cai = e.getState().getSeats().get(1);
        e.getSkillEngine().grantGeneralSkill(killer.getSeatId(), 35);
        killer.setGenderCountryOverride(2, 3);
        killer.addOutsideCard(123, c(3901, 1, Suit.CLUB));
        Card weapon = B12aSupport.weapon(3902, "青釭剑");
        killer.equip(new Equipment(weapon, EquipSlot.WEAPON, 2, 0, 0));
        killer.setIdentity(Identity.LOYALIST);
        cai.setIdentity(Identity.REBEL);
        e.getState().getSeats().get(2).setIdentity(Identity.REBEL);
        e.getState().getSeats().get(3).setIdentity(Identity.LORD);
        assertFalse(killer.getActiveGeneralSkillIds().isEmpty());

        e.killPlayer(cai, killer.getSeatId());
        assertTrue(killer.getActiveGeneralSkillIds().isEmpty());
        assertEquals(killer.getHero().getGender(), killer.getGender());
        assertEquals(killer.getHero().getCountry(), killer.getCountry());
        assertTrue(killer.getEquipment(EquipSlot.WEAPON).isPresent());
        assertTrue(killer.getOutsideCardsForSkill(123).isEmpty());
        assertTrue(killer.toTraceString().contains("lostAllSkills"));
    }

    @Test
    void duanChangSkippedWhenGameEndsOnLordCaiDeath() {
        GameEngine e = engine(140201L, 55, 58, null);
        Player killer = e.getState().getSeats().get(0);
        Player cai = e.getState().getSeats().get(1);
        cai.setIdentity(Identity.LORD);
        killer.setIdentity(Identity.REBEL);
        e.killPlayer(cai, killer.getSeatId());
        assertTrue(e.getState().isGameOver());
        assertFalse(killer.getActiveGeneralSkillIds().isEmpty());
    }
}
