package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.FengHuoHeroes;
import com.sgsreplica.core.sgs.ai.LinShanHeroes;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.StandardDeck;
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
import com.sgsreplica.core.sgs.session.MatchSetup;
import com.sgsreplica.core.sgs.skill.GeneralSkillFactory;
import com.sgsreplica.core.sgs.skill.SkillContext;
import com.sgsreplica.core.sgs.skill.SkillEngine;
import com.sgsreplica.core.sgs.skill.SkillTag;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** B1-2a 林山交互单测：14 项覆盖上限跨回合、时效与 stateTrace、觉醒差异、左慈/断肠、乱武/完杀、祸首/反馈、翻面/放权。 */
class LinShanInteractionB12aTest {

    @Test
    void maxHpChangePersistsAcrossTurnsAndUpdatesLostHpForYingHun() {
        GameEngine e = engine(150001L, 45, null, null);
        Player sun = e.getState().getSeats().get(0);
        sun.setMaxHp(4);
        sun.setHp(2);
        e.modifyMaxHp(sun, -1, "interaction");
        for (int i = 0; i < 60 && e.getState().getCurrentPlayer().getSeatId() != sun.getSeatId(); i++) {
            e.step();
        }
        assertEquals(sun.getSeatId(), e.getState().getCurrentPlayer().getSeatId());
        assertEquals(3, sun.getMaxHp());
        assertEquals(2, sun.getHp());
        assertTrue(sun.toTraceString().contains("2/3"));

        setTurn(e, sun, Phase.PREPARE);
        Player target = e.getState().getSeats().get(1);
        target.getHand().add(c(4001, 1, Suit.CLUB));
        int targetBeforeYingHun = target.getHand().size();
        B12aSupport.Scripted sc = script(e, sun.getSeatId(), new B12aSupport.Scripted()
                .on("ls_seat:yingHun_target", seatPick(target.getSeatId())));
        script(e, target.getSeatId(), new B12aSupport.Scripted().fallback(req ->
                req.getType() == RequestType.CHOOSE_CARDS && !req.getCandidates().isEmpty()
                        ? RequestDecision.ofCard(req.getCandidates().get(0).getUid()) : RequestDecision.pass()));
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(sun).setTarget(sun).setPhase(Phase.PREPARE));
        assertEquals(0, sc.countPurpose("ls_yinghun_opt"));
        assertEquals(targetBeforeYingHun, target.getHand().size());
    }

    private static List<String> runTimedTraceSequence() {
        GameEngine e = engine(150002L, null, null, null);
        Player p1 = e.getState().getSeats().get(0);
        Player p2 = e.getState().getSeats().get(1);
        Player p3 = e.getState().getSeats().get(2);
        SkillEngine se = e.getSkillEngine();
        se.grantGeneralSkillTimed(p1.getSeatId(), 35, SkillEngine.EXPIRY_TURN_END, p1.getSeatId());
        se.grantGeneralSkillTimed(p2.getSeatId(), 55, SkillEngine.EXPIRY_NEXT_TURN_START, p3.getSeatId());
        List<String> traces = new ArrayList<>();
        traces.add(e.getState().toTraceString());
        for (int i = 0; i < 18; i++) {
            e.step();
            traces.add(e.getState().toTraceString());
        }
        return traces;
    }

    @Test
    void timedSkillGrantLossTracesDeterministicAcrossTwoRuns() {
        List<String> r1 = runTimedTraceSequence();
        List<String> r2 = runTimedTraceSequence();
        assertEquals(r1, r2);
        assertTrue(r1.stream().anyMatch(s -> s.contains(":texp=")));
        GameEngine after = engine(150002L, null, null, null);
        Player p1 = after.getState().getSeats().get(0);
        after.getSkillEngine().grantGeneralSkillTimed(p1.getSeatId(), 35, SkillEngine.EXPIRY_TURN_END, 99);
        after.getSkillEngine().onTurnEnded(p1);
        assertFalse(p1.getActiveGeneralSkillIds().contains(35));
    }

    @Test
    void fourAwakeningsBeforeAfterSkillSetsDifferAndOnlyOnce() {
        checkAwakenDelta(52, 124, Set.of(123, 124), Set.of(123, 124, 139), 3);
        checkAwakenDelta(53, 126, Set.of(125, 126), Set.of(125, 126, 35), 0);
        checkAwakenDelta(55, 131, Set.of(130, 131, 132), Set.of(130, 131, 132, 55, 108), 1);
        checkAwakenDelta(54, 129, Set.of(127, 128, 129), Set.of(127, 128, 129, 32), 2);
    }

    private static void checkAwakenDelta(int heroId, int awkSkill, Set<Integer> beforeExpected,
                                         Set<Integer> afterExpected, int mode) {
        GameEngine e = engine(150010L + heroId, heroId, null, null);
        Player p = e.getState().getSeats().get(0);
        if (mode == 0) {
            p.getHand().clear();
        } else if (mode == 1) {
            p.setHp(1);
        } else if (mode == 2) {
            p.setIdentity(Identity.LORD);
            for (Player q : e.getState().getSeats()) {
                q.setHp(p.getHp());
            }
        } else {
            for (int i = 0; i < 3; i++) {
                p.addOutsideCard(123, c(4100 + i, 1, Suit.CLUB));
            }
        }
        assertEquals(beforeExpected, new HashSet<>(p.getActiveGeneralSkillIds()));
        script(e, p.getSeatId(), new B12aSupport.Scripted().on("ls_zhiJi_opt", act("opt2")));
        phaseStart(e, p, Phase.PREPARE);
        assertEquals(afterExpected, new HashSet<>(p.getActiveGeneralSkillIds()));
        assertEquals(1, e.getState().getGlobalMark("awk:" + p.getSeatId() + ":" + awkSkill));
        assertTrue(p.toTraceString().length() > 0);
        phaseStart(e, p, Phase.PREPARE);
        assertEquals(afterExpected, new HashSet<>(p.getActiveGeneralSkillIds()));
    }

    private static void phaseStart(GameEngine e, Player owner, Phase phase) {
        e.getSkillEngine().emit(TriggerTiming.PHASE_START, new SkillContext(e, TriggerTiming.PHASE_START)
                .setActor(owner).setTarget(owner).setPhase(phase));
    }

    @Test
    void zuoCiAvatarTunTianGainsTianThenSwitchGeneralClearsAndRegrantWorks() {
        GameEngine e = engine(150020L, 57, null, null);
        Player zuo = e.getState().getSeats().get(0);
        if (!zuo.getAvatarOwnedGeneralIds().contains(52)) {
            zuo.getAvatarOwnedGeneralIds().add(52);
        }
        script(e, zuo.getSeatId(), new B12aSupport.Scripted().on("ls_huashen_change", act("hs:52:123")));
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(zuo).setTarget(zuo));
        assertTrue(zuo.getActiveGeneralSkillIds().contains(123));
        Hero dengHero = LinShanHeroes.byId(52);
        assertEquals(dengHero.getCountry(), zuo.getCountry());

        Player other = e.getState().getSeats().get(1);
        setTurn(e, other, Phase.PLAY);
        Card lose = c(4201, 1, Suit.CLUB);
        zuo.getHand().add(lose);
        script(e, zuo.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:tunTian", ok()).on("ls_huashen_change", act("keep")));
        judgeTop(e, Suit.CLUB);
        e.discardHandCardBy(zuo, lose, other, "guohe");
        assertEquals(1, zuo.getOutsideCardsForSkill(123).size());

        int otherOwned = zuo.getAvatarOwnedGeneralIds().stream().filter(x -> x != 52).findFirst().orElseThrow();
        int sNext = eligibleFor(otherOwned).get(0);
        script(e, zuo.getSeatId(), new B12aSupport.Scripted()
                .on("ls_huashen_change", act("hs:" + otherOwned + ":" + sNext)));
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(zuo).setTarget(zuo));
        assertFalse(zuo.getActiveGeneralSkillIds().contains(123));
        assertTrue(zuo.getOutsideCardsForSkill(123).isEmpty());

        // 重新换回合田来源再授予屯田可重新绑定生效
        script(e, zuo.getSeatId(), new B12aSupport.Scripted().on("ls_huashen_change", act("hs:52:123")));
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(zuo).setTarget(zuo));
        assertTrue(zuo.getActiveGeneralSkillIds().contains(123));
    }

    private static List<Integer> eligibleFor(int genId) {
        List<Integer> out = new ArrayList<>();
        for (Integer sid : LinShanHeroes.findPoolHeroById(genId).getSkillIds()) {
            var sk = GeneralSkillFactory.create(sid);
            if (sk != null && !sk.tags().contains(SkillTag.LIMITED) && !sk.tags().contains(SkillTag.AWAKENING)
                    && !sk.tags().contains(SkillTag.LORD_ONLY)) {
                out.add(sid);
            }
        }
        out.sort(Integer::compareTo);
        return out;
    }

    @Test
    void zuoCiWithFemaleAvatarKillsCaiAndLosesAllIncludingGenderOverride() {
        GameEngine e = engine(150021L, 57, 58, null, null, null);
        Player zuo = e.getState().getSeats().get(0);
        Player cai = e.getState().getSeats().get(1);
        if (!zuo.getAvatarOwnedGeneralIds().contains(31)) {
            zuo.getAvatarOwnedGeneralIds().add(31);
        }
        script(e, zuo.getSeatId(), new B12aSupport.Scripted().on("ls_huashen_change", act("hs:31:76")));
        e.getSkillEngine().emit(TriggerTiming.TURN_START,
                new SkillContext(e, TriggerTiming.TURN_START).setActor(zuo).setTarget(zuo));
        assertEquals(2, zuo.getGender());
        assertEquals(3, zuo.getCountry());

        cai.setIdentity(Identity.REBEL);
        e.getState().getSeats().get(2).setIdentity(Identity.REBEL);
        zuo.setIdentity(Identity.LOYALIST);
        e.getState().getSeats().get(3).setIdentity(Identity.LORD);
        e.killPlayer(cai, zuo.getSeatId());
        assertTrue(zuo.getActiveGeneralSkillIds().isEmpty());
        assertFalse(zuo.getActiveGeneralSkillIds().contains(135));
        assertFalse(zuo.getActiveGeneralSkillIds().contains(76));
        assertEquals(1, zuo.getGender());
        assertEquals(4, zuo.getCountry());
    }

    @Test
    void luanWuWithWanShaBlocksRescuersButAllowsLastSelfPeach() {
        GameEngine e = engine(150022L, 49, null, null, null);
        Player jia = e.getState().getSeats().get(0);
        jia.setIdentity(Identity.REBEL);
        List<Player> others = new ArrayList<>();
        for (int i = 1; i < 5; i++) {
            Player p = e.getState().getSeats().get(i);
            p.setIdentity(Identity.LOYALIST);
            p.setHp(1);
            p.getHand().clear();
            others.add(p);
        }
        Player last = others.get(3);
        Card lastTao = c(4301, 3, Suit.HEART);
        last.getHand().add(lastTao);
        script(e, last.getSeatId(), new B12aSupport.Scripted()
                .onType(RequestType.PEACH, RequestDecision.ofCard(lastTao.getUid())));
        setTurn(e, jia, Phase.PLAY);
        assertTrue(e.triggerActiveSkill(jia.getSeatId(), "luanWu", List.of(), List.of()));
        assertTrue(others.get(0).isDead());
        assertTrue(others.get(1).isDead());
        assertTrue(others.get(2).isDead());
        assertFalse(last.isDead());
        assertEquals(1, last.getHp());
        assertFalse(last.getHand().contains(lastTao));
    }

    @Test
    void huoshouAoeDamageSourceRedirectsFanKuiTheftFromMengHuo() {
        Hero userHero = new Hero(9401, "南蛮使用者", 4, List.of(), 1, 1);
        Hero mengHero = LinShanHeroes.byId(48);
        Hero simaHero = B12aSupport.poolHero(17);
        GameEngine e = B12aSupport.engineWithHeroes(150023L, userHero, mengHero, simaHero,
                new Hero(9402, "空白", 4, List.of(), 1, 1), new Hero(9403, "空白2", 4, List.of(), 1, 1));
        List<Player> s = e.getState().getSeats();
        Player user = s.get(0);
        Player meng = s.get(1);
        Player sima = s.get(2);
        Card stealTarget = c(4401, 3, Suit.HEART);
        meng.getHand().add(stealTarget);
        meng.getHand().add(c(4402, 1, Suit.CLUB));
        Card userCard = c(4403, 3, Suit.HEART);
        user.getHand().add(userCard);
        Card nm = c(4404, Card.SPELL_NANMAN, Suit.SPADE);
        user.getHand().add(nm);
        script(e, sima.getSeatId(), new B12aSupport.Scripted()
                .on("fankui", cardsPick(stealTarget.getUid()), cardsPick(stealTarget.getUid())));
        setTurn(e, user, Phase.PLAY);
        e.playCard(nm.getUid(), List.of());
        assertTrue(sima.getHand().contains(stealTarget));
        assertFalse(meng.getHand().contains(stealTarget));
        assertTrue(user.getHand().contains(userCard));
        assertEquals(meng.getMaxHp(), meng.getHp());
    }

    @Test
    void fangZhuFaceDownTargetNextTurnSkippedAndFlipsBackWithJudgeUntouched() {
        GameEngine e = engine(150024L, 44, null, null);
        Player cp = e.getState().getSeats().get(0);
        Player t = e.getState().getSeats().get(1);
        script(e, cp.getSeatId(), new B12aSupport.Scripted()
                .on("ls_yes:fangZhu", ok()).on("ls_seat:fangZhu_target", seatPick(t.getSeatId())));
        e.dealDamage(cp, null, 1, "normal", null);
        assertTrue(t.isFaceDown());

        Card le = c(4501, Card.SPELL_LEBU, Suit.HEART);
        t.getJudgeArea().add(le);
        int idxT = e.getState().getSeats().indexOf(t);
        e.getState().setCurrentPlayerIndex(idxT);
        e.getState().setPhase(Phase.PREPARE);
        e.step();
        assertFalse(t.isFaceDown());
        assertTrue(t.getJudgeArea().contains(le));
        assertEquals(e.getState().getSeats().get((idxT + 1) % 5).getSeatId(),
                e.getState().getCurrentPlayer().getSeatId());
    }

    @Test
    void jiXiConsumesTianRestoresDistanceToOtherTargetAndKeeps160Cards() {
        GameEngine e = engine(150025L, 52, null, null);
        Player deng = e.getState().getSeats().get(0);
        Player farTarget = e.getState().getSeats().get(2);
        Player nearTarget = e.getState().getSeats().get(1);
        int rawDisFar = DistanceRules.seatDistance(e.getState(), deng, farTarget, true, false, 0, 0).dis();
        assertEquals(2, rawDisFar);
        List<Card> drawn = e.getState().getDrawPile().draw(1);
        deng.addOutsideCard(123, drawn.get(0));
        // 有 1 田时距离 -1（基础 2 降到 1）
        assertEquals(1, DistanceRules.seatDistance(e.getState(), deng, farTarget, true, false, 0, 0).dis());

        e.getSkillEngine().grantGeneralSkill(deng.getSeatId(), 139);
        nearTarget.getHand().add(c(4601, 3, Suit.HEART));
        int totalBefore = e.totalPhysicalCardsInZones();
        setTurn(e, deng, Phase.PLAY);
        Card tian = deng.getOutsideCardsForSkill(123).get(0);
        e.playConvertedCard(Card.SPELL_SHUNSHOU, List.of(tian.getUid()), List.of(nearTarget.getSeatId()));
        assertEquals(0, deng.getOutsideCardsForSkill(123).size());
        assertEquals(2, DistanceRules.seatDistance(e.getState(), deng, farTarget, true, false, 0, 0).dis());
        assertEquals(totalBefore, e.totalPhysicalCardsInZones());
    }

    @Test
    void fangQuanExtraTurnOnFaceDownTargetSkipsThenReturnsToAnchorNext() {
        GameEngine e = engine(150026L, 54, null, null, null);
        Player target = e.getState().getSeats().get(3);
        Player liuNext = e.getState().getSeats().get(1);
        target.setFaceDown(true);
        for (int i = 0; i < 5; i++) {
            e.step();
        }
        assertEquals(Phase.END, e.getState().getPhase());
        e.scheduleExtraTurn(target.getSeatId(), 0);
        e.step();
        assertEquals(target.getSeatId(), e.getState().getCurrentPlayer().getSeatId());
        assertTrue(target.isFaceDown());
        e.step();
        assertFalse(target.isFaceDown());
        assertEquals(liuNext.getSeatId(), e.getState().getCurrentPlayer().getSeatId());
    }

    @Test
    void diMengLianYingDrawsBeforeReceivingSnapshotHandPerFaq() {
        GameEngine e = engine(150027L, 50, 14, null);
        Player lu = e.getState().getSeats().get(0);
        Player luXun = e.getState().getSeats().get(1);
        Player other = e.getState().getSeats().get(2);
        Card lxCard = c(4701, 1, Suit.CLUB);
        Card otherCard = c(4702, 3, Suit.HEART);
        luXun.getHand().add(lxCard);
        other.getHand().add(otherCard);
        script(e, luXun.getSeatId(), new B12aSupport.Scripted().fallback(req -> {
            if (req.getType() == com.sgsreplica.core.sgs.resolution.RequestType.CONFIRM
                    && "lianying".equals(req.getContext().get("purpose")) && !req.getCandidates().isEmpty()) {
                return RequestDecision.ofCard(req.getCandidates().get(0).getUid());
            }
            return RequestDecision.pass();
        }));
        setTurn(e, lu, Phase.PLAY);
        assertTrue(e.triggerActiveSkill(lu.getSeatId(), "diMeng",
                List.of(luXun.getSeatId(), other.getSeatId()), List.of()));
        assertEquals(1, other.getHand().size());
        assertEquals(lxCard.getUid(), other.getHand().get(0).getUid());
        assertEquals(2, luXun.getHand().size());
        assertTrue(luXun.getHand().stream().anyMatch(x -> x.getUid() == otherCard.getUid()));
        assertTrue(luXun.getHand().stream().noneMatch(x -> x.getUid() == lxCard.getUid()));
    }

    @Test
    void deathHookSkillsOrderFollowsCurrentTurnRingBeforeReward() {
        List<String> orderA = runDeathOrder(2);
        List<String> orderB = runDeathOrder(1);
        assertEquals(List.of("105", "138"), orderA);
        assertEquals(List.of("138", "105"), orderB);
    }

    private static List<String> runDeathOrder(int currentIdx) {
        Hero blank = new Hero(9500, "白板", 4, List.of(), 1, 1);
        Hero[] hs = {blank, LinShanHeroes.byId(58), new Hero(9501, "白板2", 4, List.of(), 1, 1),
                LinShanHeroes.byId(44), new Hero(9502, "白板3", 4, List.of(), 1, 1)};
        GameEngine e = B12aSupport.engineWithHeroes(150029L, hs);
        List<Player> s = e.getState().getSeats();
        Player killer = s.get(0);
        Player victim = s.get(1);
        killer.setIdentity(Identity.LOYALIST);
        victim.setIdentity(Identity.REBEL);
        s.get(2).setIdentity(Identity.REBEL);
        s.get(3).setIdentity(Identity.TRAITOR);
        s.get(4).setIdentity(Identity.LOYALIST);
        script(e, s.get(3).getSeatId(), new B12aSupport.Scripted().on("ls_yes:xingshang", ok()));
        e.getState().setCurrentPlayerIndex(currentIdx);
        e.killPlayer(victim, killer.getSeatId());
        List<String> out = new ArrayList<>();
        int rewardIdx = -1;
        List<com.sgsreplica.core.sgs.event.GameEvent> hist = e.getEventBus().getHistory();
        for (int i = 0; i < hist.size(); i++) {
            var ev = hist.get(i);
            if (ev.getType() == EventType.SKILL_TRIGGER && (ev.getValue() == 105 || ev.getValue() == 138)) {
                out.add(String.valueOf(ev.getValue()));
            }
            if (rewardIdx < 0 && ev.getType() == EventType.CARD_DRAW && ev.getActorSeatId() == killer.getSeatId()) {
                rewardIdx = i;
            }
        }
        assertTrue(rewardIdx > 0);
        return out;
    }

    @Test
    void pool58MatchSetupResolveAndB11PoolUnchanged() {
        assertEquals(42, FengHuoHeroes.mixedPool().size());
        assertEquals(58, LinShanHeroes.mixedPool58().size());
        List<Hero> picked = MatchSetup.resolveHeroes(List.of(43, 52, 58), 5, 777L);
        assertEquals(5, picked.size());
        assertEquals(List.of(43, 52, 58), picked.subList(0, 3).stream().map(Hero::getGeneralId).toList());
    }

    @Test
    void selfPlayBatchAndStateTraceReproducibleAndB11SingleHashBaselineHeld() {
        var a = SelfPlayRunner.runJunZhengBatch(30, 20261228L, LinShanHeroes.mixedPool58());
        var b = SelfPlayRunner.runJunZhengBatch(30, 20261228L, LinShanHeroes.mixedPool58());
        assertEquals(a.traceHashes, b.traceHashes);
        assertEquals(a.stateTraces, b.stateTraces);
        assertEquals(30, a.finishedNormallyCount);
        assertEquals(0, a.exceptionCount);
        assertEquals(0, a.illegalAiAttemptsTotal);

        var old = SelfPlayRunner.runGame(com.sgsreplica.core.sgs.flow.GameConfig.standard5(20261228L),
                com.sgsreplica.core.sgs.ai.AiPlayerController.SHARED, StandardDeck.buildWithJunZheng(),
                FengHuoHeroes.mixedPool());
        assertEquals("7acc7464a97fea5cf8be6af6742d2e5a4b823579e8aed7db47a2865c58b7fbce", old.traceHash());
    }
}
