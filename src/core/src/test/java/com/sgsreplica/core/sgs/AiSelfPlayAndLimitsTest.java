package com.sgsreplica.core.sgs;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.core.sgs.flow.GameEngine;
import com.sgsreplica.core.sgs.model.Card;
import com.sgsreplica.core.sgs.model.Player;
import com.sgsreplica.core.sgs.model.Suit;
import com.sgsreplica.core.sgs.resolution.PlayerController;
import com.sgsreplica.core.sgs.resolution.Request;
import com.sgsreplica.core.sgs.resolution.RequestDecision;
import com.sgsreplica.core.sgs.resolution.RequestType;
import com.sgsreplica.core.sgs.resolution.AbstractResolutionFrame;
import com.sgsreplica.core.sgs.resolution.ResolutionStack;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiSelfPlayAndLimitsTest {
    @Test
    void aiRawDecisionsAreAlwaysSubsetOfRequestCandidates() {
        AtomicLong decisionCount = new AtomicLong(0);
        PlayerController checking = (st, req) -> {
            RequestDecision raw = AiPlayerController.SHARED.respond(st, req);
            assertNotNull(raw, "AI 不应返回 null");
            Set<Integer> candidateUids = new HashSet<>();
            req.getCandidates().forEach(c -> candidateUids.add(c.getUid()));
            List<Integer> uids = raw.getSelectedCardUids();
            assertTrue(uids.size() <= req.getMaxCount(), "AI 应答牌数不得超过 maxCount: " + uids.size());
            assertTrue(new HashSet<>(uids).size() == uids.size(), "AI 不得重复选择同一 uid");
            for (Integer uid : uids) {
                assertTrue(candidateUids.contains(uid), "AI 原始应答 uid 必须在候选集内: uid=" + uid);
            }
            int expectedMin = Math.min(req.getMinCount(), req.getCandidates().size());
            assertTrue(uids.size() >= expectedMin, "AI 应答牌数不得少于 minCount");
            assertFalse(raw.getTargetSeatIds().contains(null));
            decisionCount.incrementAndGet();
            return raw;
        };
        for (int i = 0; i < 20; i++) {
            SelfPlayRunner.GameOutcome o = SelfPlayRunner.runGame(GameConfig.standard5(41000L + i), checking);
            assertTrue(o.finishedNormally(), "AI 受检 20 局必须全部正常打完: seed=" + o.seed());
            assertEquals(0, o.illegalAiAttempts(), "经预检预判的 AI 在引擎中不应产生非法出牌尝试");
        }
        assertTrue(decisionCount.get() > 500, "受检应答样本充足: " + decisionCount.get());
    }

    @Test
    void sameSeedFullSelfPlayProducesIdenticalTraceAndDifferentSeedDiffers() {
        GameConfig cfg = GameConfig.standard5(777001L);
        SelfPlayRunner.GameOutcome a1 = SelfPlayRunner.runGame(cfg);
        SelfPlayRunner.GameOutcome a2 = SelfPlayRunner.runGame(cfg);
        assertTrue(a1.finishedNormally() && a2.finishedNormally());
        assertEquals(a1.traceHash(), a2.traceHash(), "同种子两次完整自对局事件+终局 SHA-256 必须完全一致");
        assertEquals(a1.stateTrace(), a2.stateTrace());
        assertEquals(a1.driverSteps(), a2.driverSteps());
        assertEquals(a1.eventCount(), a2.eventCount());

        SelfPlayRunner.GameOutcome other = SelfPlayRunner.runGame(GameConfig.standard5(777002L));
        assertNotEquals(a1.traceHash(), other.traceHash(), "不同种子牌序不同，对局 trace 哈希应不同");
    }

    @Test
    void batch100AllFinishNoExceptionsNoLimitBreachesAndAllCampsWin() {
        SelfPlayRunner.BatchStats s = SelfPlayRunner.runBatch(100, SelfPlayRunner.DEFAULT_BASE_SEED, 5);
        assertEquals(100, s.finishedNormallyCount, "100 局全部正常结束");
        assertEquals(0, s.exceptionCount, "100 局不得抛异常: " + s.failureDetails);
        assertEquals(0, s.maxRoundsExceededCount, "100 局不得触发最大轮数超限");
        assertEquals(0, s.maxStepsExceededCount, "100 局不得触发单局步数超限");
        assertEquals(0, s.illegalAiAttemptsTotal, "AI 在 100 局中非法尝试次数应为 0");
        assertTrue(s.maxObservedSteps < SelfPlayRunner.maxStepsPerGame(GameConfig.standard5(1L)),
                "实测最大步数低于单局保护上限");
        assertTrue(s.maxObservedRounds <= GameConfig.standard5(1L).getMaxRounds());
        for (String camp : List.of("主忠方", "反贼方", "内奸")) {
            double rate = s.winRateOf(camp);
            assertTrue(rate > 0.0 && rate < 1.0, "阵营 " + camp + " 胜率应在 (0,1) 内，实测 " + rate);
            assertTrue(s.winnerCampCounts.get(camp) > 0 && s.winnerCampCounts.get(camp) < 100);
        }
    }

    @Test
    void batchRepeatabilityHoldsAcrossTwoIndependentRuns() {
        SelfPlayRunner.BatchStats b1 = SelfPlayRunner.runBatch(30, 52000L, 5);
        SelfPlayRunner.BatchStats b2 = SelfPlayRunner.runBatch(30, 52000L, 5);
        assertEquals(30, b1.finishedNormallyCount);
        assertEquals(b1.traceHashes, b2.traceHashes, "两次独立批量运行 30 局逐局 traceHash 完全一致");
        assertEquals(b1.stateTraces, b2.stateTraces);
        assertEquals(b1.winnerCampCounts, b2.winnerCampCounts);
    }

    @Test
    void allPassStalemateTerminatesByMaxRoundsHardLimit() {
        GameConfig cfg = GameConfig.standard5(53001L).withLimits(3, 50);
        PlayerController passAll = (st, req) -> RequestDecision.pass();
        SelfPlayRunner.GameOutcome o = SelfPlayRunner.runGame(cfg, passAll);
        assertFalse(o.finishedNormally(), "全 pass 不打死人的僵局必须由保护上限终止而非死循环");
        assertEquals("MAX_ROUNDS_EXCEEDED", o.reason());
        assertEquals(cfg.getMaxRounds() + 1, o.rounds(), "轮数超过 maxRounds=3 后立即在下一轮入口退出");
        assertTrue(o.driverSteps() < SelfPlayRunner.maxStepsPerGame(cfg), "先触发总轮数上限");
    }

    @Test
    void resolutionStackGuardsAndAiDiscardLegality() {
        ResolutionStack small = new ResolutionStack(2, 100);
        AbstractResolutionFrame idle = new AbstractResolutionFrame() {
            @Override
            public boolean step(GameEngine engine) {
                return true;
            }

            @Override
            public String frameKind() {
                return "Idle";
            }
        };
        small.push(idle);
        small.push(idle);
        assertThrows(IllegalStateException.class, () -> small.push(idle), "并发帧数超 maxFrames 抛异常");
        assertEquals(2, small.size(), "超限 push 回滚栈大小不变");

        ResolutionStack spinGuard = new ResolutionStack(8, 5);
        spinGuard.push(new AbstractResolutionFrame() {
            @Override
            public boolean step(GameEngine engine) {
                return false;
            }

            @Override
            public String frameKind() {
                return "Spin";
            }
        });
        GameEngine e = M31Support.cleanPlayGame(1315L);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> spinGuard.run(e));
        assertTrue(ex.getMessage().contains("保护上限"), "死循环帧触发单轮步数保护报错");

        Player me = e.getState().getCurrentPlayer();
        List<Card> hand = List.of(Card.of(87001, "闪电", Suit.SPADE, 1), Card.of(87002, "杀", Suit.CLUB, 7),
                Card.of(87003, "桃", Suit.HEART, 3), Card.of(87004, "无懈可击", Suit.DIAMOND, 11));
        Request disc = Request.of(RequestType.CHOOSE_CARDS, me.getSeatId(), me.getSeatId(), me.getSeatId(),
                hand, 2, 2, Map.of("purpose", "discard"));
        RequestDecision d1 = AiPlayerController.SHARED.respond(e.getState(), disc);
        RequestDecision d2 = AiPlayerController.SHARED.respond(e.getState(), disc);
        assertEquals(2, d1.getSelectedCardUids().size());
        assertEquals(2, new HashSet<>(d1.getSelectedCardUids()).size());
        assertEquals(d1.getSelectedCardUids(), d2.getSelectedCardUids(), "AI 无内部可变状态，重复请求输出一致");
        for (Integer uid : d1.getSelectedCardUids()) {
            assertTrue(hand.stream().anyMatch(c -> c.getUid() == uid));
        }
    }

    @Test
    void batchSeed8888CompletesAll100IncludingFormer8983Edge() {
        SelfPlayRunner.BatchStats s = SelfPlayRunner.runBatch(100, 8888L, 5);
        assertEquals(100, s.finishedNormallyCount, "seed=8888 起 100 局（含 8983）全部正常结束");
        assertEquals(0, s.exceptionCount, "回合内死亡边界不得再抛异常: " + s.failureDetails);
        assertEquals(0, s.maxRoundsExceededCount);
        assertEquals(0, s.maxStepsExceededCount);
        for (String camp : List.of("主忠方", "反贼方", "内奸")) {
            assertTrue(s.winRateOf(camp) > 0.0 && s.winRateOf(camp) < 1.0);
        }
    }

}
