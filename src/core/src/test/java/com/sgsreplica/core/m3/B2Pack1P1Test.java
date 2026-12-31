package com.sgsreplica.core.m3;

import com.sgsreplica.core.sgs.model.GameState;
import com.sgsreplica.core.sgs.skill.SkillState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class B2Pack1P1Test {
    @Test
    void shuffledRingHasAllThirteenPointsDeterministicBySeed() {
        Random r1 = new Random(20261229L);
        Random r2 = new Random(20261229L);
        RingCircleModel a = RingCircleModel.createShuffled(r1::nextInt);
        RingCircleModel b = RingCircleModel.createShuffled(r2::nextInt);
        assertEquals(13, a.size());
        assertEquals(13, new java.util.HashSet<>(a.order()).size());
        assertEquals(a.stateTrace(), b.stateTrace(), "同种子洗牌圆环顺序 stateTrace 完全一致");
        assertTrue(a.currentProgressPoint() >= 1 && a.currentProgressPoint() <= 13);
    }

    @Test
    void batchDiscardRecordsOnlyCurrentProgressOnceNotCascade() {
        RingCircleModel m = new RingCircleModel(List.of(3, 5, 7), 0, 0, false);
        // 第一批同时弃出 3 和 5：只记当前进度 3，不在同批次连锁记 5
        assertTrue(m.recordDiscardBatch(List.of(3, 5)));
        assertEquals(5, m.currentProgressPoint(), "记录3后进度推进到下一个未亮起点5");
        assertTrue(m.isLit(3));
        assertFalse(m.isLit(5));
        // 不相关点数不推进
        assertFalse(m.recordDiscardBatch(List.of(7)));
        assertEquals(5, m.currentProgressPoint());
        // 已点亮旧点数不重复计进度
        assertFalse(m.recordProgressPoint(3));
    }

    @Test
    void ringCompletionGainsEndpointsAndRemovesToMinimumThreePoints() {
        List<Integer> five = List.of(9, 2, 6, 4, 8);
        RingCircleModel m = new RingCircleModel(five, 0, 0, false);
        int[] endpoints = null;
        for (int p : new int[]{9, 2, 6, 4, 8}) {
            m.recordProgressPoint(p);
            if (m.isComplete()) {
                endpoints = m.restartRingAfterCompletion();
            }
        }
        assertNotNull(endpoints);
        assertEquals(9, endpoints[0], "最初点数为圆环首点9");
        assertEquals(8, endpoints[1], "最后点数为圆环尾点8");
        assertEquals(List.of(2, 6, 4), m.order());
        assertEquals(0, m.litMask(), "重开圆环清空点亮标记");
        // 再完成一轮 3 点环：保底不移除至三个以下（FAQ）
        for (int p : new int[]{2, 6, 4}) {
            m.recordProgressPoint(p);
        }
        assertTrue(m.isComplete());
        int[] keep = m.restartRingAfterCompletion();
        assertArrayEquals(new int[]{0, 0}, keep);
        assertEquals(List.of(2, 6, 4), m.order(), "剩3点时保底不移除点数");
    }

    @Test
    void modifiedRingCompletionDoesNotRemovePoints() {
        RingCircleModel m = new RingCircleModel(List.of(10, 1, 12), 0, 0, true);
        for (int p : new int[]{10, 1, 12}) {
            m.recordProgressPoint(p);
        }
        assertArrayEquals(new int[]{0, 0}, m.restartRingAfterCompletion());
        assertEquals(3, m.size(), "修改割圆不移除点数");
        assertEquals(10, m.currentProgressPoint());
    }

    @Test
    void saveAndLoadGlobalMarksRoundTripExactAndInGameStateTrace() {
        GameState st = new GameState(List.of(), new com.sgsreplica.core.sgs.model.Deck(List.of()));
        RingCircleModel m = new RingCircleModel(List.of(11, 4, 13, 2), 1 << 11, 1, true);
        m.saveToMarks(st, 3);
        RingCircleModel back = RingCircleModel.loadFromMarks(st, 3);
        assertEquals(m.stateTrace(), back.stateTrace());
        assertEquals(4, st.getGlobalMark("gyN:3")); assertTrue(st.toTraceString().contains("gyN:3"));
    }

    @Test
    void multiPindianWinTieAndUnwonCountsMatchFaq() {
        // 王朗对三人分别赢、平、输：王朗仅赢1次、未赢2次；平点目标也未赢
        var s = MultiPindianModel.evaluate(10, List.of(5, 10, 13));
        assertEquals(1, s.sourceWinCount());
        assertEquals(2, s.sourceUnwonCount());
        assertEquals(List.of(false, false, true), s.targetWinAgainst());
        assertEquals(List.of(true, false, false), s.sourceWinAgainst());
        assertEquals(List.of(1, 2), MultiPindianModel.maxPointIndices(List.of(5, 9, 9, 2)));
    }

    @Test
    void gusheThresholdDecreasesWithRaoSheMarks() {
        assertEquals(7, MultiPindianModel.winThreshold(0));
        assertEquals(5, MultiPindianModel.winThreshold(2));
        assertEquals(0, MultiPindianModel.winThreshold(7));
        assertEquals(1, MultiPindianModel.winThreshold(6));
    }

    @Test
    void limitedOnceGateRejectsSecondUseAndPersistsInMarks() {
        GameState st = new GameState(List.of(), new com.sgsreplica.core.sgs.model.Deck(List.of()));
        assertTrue(LimitedOnceGate.canUse(st, "lim:test:1"));
        assertTrue(LimitedOnceGate.tryConsume(st, "lim:test:1"));
        assertFalse(LimitedOnceGate.tryConsume(st, "lim:test:1"), "限定技第二次发动必须被拒");
        assertFalse(LimitedOnceGate.canUse(st, "lim:test:1"));
    }

    @Test
    void limitedOnceGateSkillStateOverloadWorks() {
        SkillState ss = new SkillState();
        assertTrue(LimitedOnceGate.tryConsume(ss));
        assertTrue(ss.isLimitedUsed());
        assertFalse(LimitedOnceGate.tryConsume(ss));
    }
}
