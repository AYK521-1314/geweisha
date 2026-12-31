package com.sgsreplica.core.m5;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** M5-1 大厅运营离线仿真单测：开关/跳转状态、公告、签到与每日重置、累计奖励防重、PRNG 与落盘。 */
class LobbyOpsM51Test {
    @TempDir Path tmp;

    private static LobbyOpsEngine fresh() { return new LobbyOpsEngine(new LobbySimState(20261229L, 20000)); }

    @Test void activityCenterToggleStateAndTrace() {
        LobbyOpsEngine e = fresh();
        assertFalse(e.isActivityOpen());
        assertTrue(e.openActivity());
        assertTrue(e.isActivityOpen());
        assertFalse(e.closeActivity());
        assertFalse(e.isActivityOpen());
        assertTrue(e.state().stateTrace().contains("open=false"));
    }

    @Test void entryRouteFlagSimulatedViaStateOpenAndClose() {
        LobbyOpsEngine e = fresh();
        String before = e.state().stateTrace();
        e.openActivity();
        assertNotEquals(before, e.state().stateTrace());
        e.closeActivity();
        assertFalse(e.isActivityOpen());
        // 反复开关不影响资产与签到字段
        assertEquals(5000L, e.state().yuanbao);
        assertEquals(0, e.state().totalLoginDays);
    }

    @Test void sameDaySignInRejectedWithoutDoubleReward() {
        LobbyOpsEngine e = fresh();
        assertTrue(e.signIn());
        long yb = e.state().yuanbao, by = e.state().bindYuan, tk = e.state().activityTicket;
        int days = e.state().totalLoginDays, itemCnt = e.state().items.get("signin_pack_1");
        assertFalse(e.signIn());
        assertFalse(e.signIn());
        assertEquals(yb, e.state().yuanbao);
        assertEquals(by, e.state().bindYuan);
        assertEquals(tk, e.state().activityTicket);
        assertEquals(days, e.state().totalLoginDays);
        assertEquals(itemCnt, e.state().items.get("signin_pack_1"));
    }

    @Test void dailyResetUnlocksNextDayAndKeepsCumulative() {
        LobbyOpsEngine e = fresh();
        assertTrue(e.signIn());
        assertTrue(e.nextDay());
        assertFalse(e.signedToday());
        assertEquals(1, e.state().totalLoginDays);
        assertTrue(e.signIn());
        assertEquals(2, e.state().totalLoginDays);
        assertFalse(e.advanceDay(20001));
        assertTrue(e.advanceDay(20005));
        assertFalse(e.signedToday());
        assertEquals(2, e.state().totalLoginDays);
    }

    @Test void milestoneClaimRequiresThreshold() {
        LobbyOpsEngine e = fresh();
        assertFalse(e.claimMilestone(3));
        assertFalse(e.claimMilestone(4)); // 非档位配置
        for (int i = 0; i < 3; i++) { e.signIn(); e.nextDay(); }
        assertEquals(3, e.state().totalLoginDays);
        assertTrue(e.claimMilestone(3));
        assertFalse(e.claimMilestone(7));
    }

    @Test void milestoneAntiRepeatDoesNotDoubleCredit() {
        LobbyOpsEngine e = fresh();
        for (int i = 0; i < 7; i++) { e.signIn(); if (i < 6) e.nextDay(); }
        assertTrue(e.claimMilestone(3));
        assertTrue(e.claimMilestone(7));
        long yb = e.state().yuanbao, by = e.state().bindYuan, tk = e.state().activityTicket;
        assertFalse(e.claimMilestone(3));
        assertFalse(e.claimMilestone(7));
        assertEquals(yb, e.state().yuanbao);
        assertEquals(by, e.state().bindYuan);
        assertEquals(tk, e.state().activityTicket);
        assertTrue(e.claimMilestone(14) == false);
    }

    @Test void noticeReadAndUnreadCountTracking() {
        LobbyOpsEngine e = fresh();
        List<String> ids = List.of("notice-a", "notice-b", "notice-c");
        assertEquals(3, e.unreadCount(ids));
        assertTrue(e.markNoticeRead("notice-a"));
        assertFalse(e.markNoticeRead("notice-a"));
        assertTrue(e.isNoticeRead("notice-a"));
        assertFalse(e.isNoticeRead("notice-b"));
        assertEquals(2, e.unreadCount(ids));
        assertFalse(e.markNoticeRead(""));
        assertFalse(e.markNoticeRead(null));
        assertEquals(2, e.unreadCount(ids));
    }

    @Test void deterministicPrngReproducibleAcrossInstances() {
        LobbyOpsEngine a = new LobbyOpsEngine(new LobbySimState(42L, 100));
        LobbyOpsEngine b = new LobbyOpsEngine(new LobbySimState(42L, 100));
        long[] seqA = new long[10], seqB = new long[10];
        for (int i = 0; i < 10; i++) { seqA[i] = a.drawCouponActivity(); seqB[i] = b.drawCouponActivity(); }
        assertArrayEquals(seqA, seqB);
        for (long v : seqA) assertTrue(v >= 1 && v <= 3);
        assertEquals(a.state().stateTrace(), b.state().stateTrace());
    }

    @Test void prngStatePersistedExactAfterReload() {
        LobbyOpsEngine a = fresh();
        for (int i = 0; i < 4; i++) a.drawCouponActivity();
        Path file = tmp.resolve("s1.properties");
        LobbyStateStore.save(file, a.state());
        LobbyOpsEngine b = new LobbyOpsEngine(LobbyStateStore.load(file, 1L, 0));
        for (int i = 0; i < 6; i++) {
            assertEquals(a.drawCouponActivity(), b.drawCouponActivity());
            assertEquals(a.state().stateTrace(), b.state().stateTrace());
        }
    }

    @Test void saveLoadFullRoundTripPreservesAllFields() {
        LobbyOpsEngine e = fresh();
        e.openActivity();
        e.signIn();
        e.nextDay(); e.signIn(); e.nextDay(); e.signIn();
        e.claimMilestone(3);
        e.markNoticeRead("notice-z");
        e.markNoticeRead("notice-a");
        e.drawCouponActivity();
        Path f = tmp.resolve("full.properties");
        String before = e.state().stateTrace();
        LobbyStateStore.save(f, e.state());
        LobbySimState loaded = LobbyStateStore.load(f, 999L, 1);
        assertEquals(before, loaded.stateTrace());
        assertEquals(e.state().items, loaded.items);
    }

    @Test void missingStateFileLoadsCleanDefaults() {
        Path missing = tmp.resolve("none.properties");
        LobbySimState s = LobbyStateStore.load(missing, 77L, 12345);
        assertEquals(77L, s.seed);
        assertEquals(12345, s.dayIndex);
        assertEquals(-1, s.lastSignDay);
        assertEquals(5000L, s.yuanbao);
        assertEquals(0, s.totalLoginDays);
        assertTrue(s.items.isEmpty());
    }

    @Test void stateTraceChangesOnlyWithStateTransitions() {
        LobbyOpsEngine e = fresh();
        String t0 = e.state().stateTrace();
        assertEquals(t0, e.state().stateTrace());
        e.signIn();
        String t1 = e.state().stateTrace();
        assertNotEquals(t0, t1);
        e.openActivity();
        e.closeActivity();
        assertEquals(t1, e.state().stateTrace());
    }

    @Test void milestoneTiersIndependentAcrossThreeLevels() {
        LobbyOpsEngine e = fresh();
        for (int i = 0; i < 14; i++) { e.signIn(); if (i < 13) e.nextDay(); }
        assertEquals(14, e.state().totalLoginDays);
        assertTrue(e.claimMilestone(3));
        assertTrue(e.claimMilestone(7));
        assertTrue(e.claimMilestone(14));
        assertEquals(3, e.state().claimedMilestones.size());
        assertEquals(1, e.state().items.get("login_box_7d"));
        assertEquals(1, e.state().items.get("login_box_14d"));
        assertFalse(e.claimMilestone(3) || e.claimMilestone(7) || e.claimMilestone(14));
    }

    @Test void multipleDaysAdvanceSingleSignPerDay() {
        LobbyOpsEngine e = fresh();
        assertFalse(e.nextDay() == false);
        assertTrue(e.signIn());
        assertTrue(e.advanceDay(20010));
        assertFalse(e.advanceDay(20005));
        assertEquals(1, e.state().totalLoginDays);
        assertTrue(e.signIn());
        assertEquals(2, e.state().totalLoginDays);
        assertFalse(e.signIn());
        assertEquals(2, e.state().totalLoginDays);
    }
}
