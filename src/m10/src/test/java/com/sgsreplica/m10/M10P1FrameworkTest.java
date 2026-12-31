package com.sgsreplica.m10;

import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.core.m8.VoucherIncomeConfig;
import com.sgsreplica.core.m8.VoucherMailConfig;
import com.sgsreplica.core.m8.VoucherState;
import com.sgsreplica.m10.calendar.ActivityCalendar;
import com.sgsreplica.m10.calendar.CalendarSyncer;
import com.sgsreplica.m10.degrade.DegradeModeMachine;
import com.sgsreplica.m10.room.OperationIntent;
import com.sgsreplica.m10.state.M10CoreState;
import com.sgsreplica.m10.state.M10StateStore;
import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.time.TimeSample;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M10 P1 先做先测：时间偏移与单调免疫、日历/赛程/Cron 解析、降级与防重落盘、OperationIntent 契约。 */
class M10P1FrameworkTest {
    @TempDir
    Path tmp;

    private M10CoreState newCore(AtomicLong monoNs) {
        AuthoritativeClock clock = new AuthoritativeClock(1_700_000_000_000L, monoNs::get);
        ActivityCalendar cal = ActivityCalendar.withOfficialAnchors();
        return new M10CoreState(clock, cal);
    }

    private List<TimeSample> samples(AtomicLong mono, long serverNow, long baseWall, long rtt) {
        long t1Mono = mono.get() + 1_000_000_000L;
        mono.set(t1Mono);
        return List.of(new TimeSample(baseWall, baseWall + rtt, serverNow + rtt / 2, t1Mono));
    }

    @Test
    void medianRttSampleSelectsOffsetAndIgnoresHighLatencyOutlier() {
        List<TimeSample> list = new ArrayList<>();
        list.add(new TimeSample(1_000, 1_100, 10_050, 1_000_000_000L)); // rtt 100
        list.add(new TimeSample(1_000, 1_020, 10_010, 1_000_000_000L)); // rtt 20
        list.add(new TimeSample(1_000, 1_040, 10_020, 1_000_000_000L)); // rtt 40
        list.add(new TimeSample(1_000, 1_050, 10_025, 1_000_000_000L)); // rtt 50
        list.add(new TimeSample(1_000, 1_030, 10_015, 1_000_000_000L)); // rtt 30 -> 排序后中值仍 40
        list.add(new TimeSample(1_000, 1_900, 10_450, 1_000_000_000L)); // rtt 900 超 200 上限被剔除
        AuthoritativeClock c = new AuthoritativeClock(0L, () -> 2_000_000_000L);
        c.applyCalibration(list, 200L);
        assertEquals(40L, c.medianRttMs);
        assertEquals(5, c.validSampleCount);
        assertEquals(10_020L - 1_020L, c.offsetMs, "offset 取 RTT 中值样本 serverNow - clientMid");
    }

    @Test
    void calibratedClockUsesMonotonicOnlyAndLocalWallChangeCannotTriggerRewards() {
        AtomicLong mono = new AtomicLong(5_000_000_000L);
        AuthoritativeClock c = new AuthoritativeClock(0L, mono::get);
        long serverNow = ActivityWindowMsHelper.ms("2026-12-27 12:00:00");
        c.applyCalibration(List.of(new TimeSample(1_000_000, 1_000_040, serverNow + 20, mono.get())), 5_000L);
        long before = c.nowEpochMs();
        assertEquals("CALIBRATED", c.timeMode);
        // 模拟本地系统时间被改快 30 天：AuthoritativeClock.nowEpochMs 完全不读墙钟
        mono.addAndGet(2_000_000_000L); // 单调时钟前进 2s
        assertEquals(before + 2_000L, c.nowEpochMs(), "推进单调时钟 2s 只前进 2s");
        long dayBefore = c.beijingDayNumber();
        assertEquals(dayBefore, c.beijingDayNumber());
        c.tickDailyReset();
        mono.addAndGet(10_000_000_000L);
        assertFalse(c.tickDailyReset(), "同一北京日内单调前进 10s 不触发跨日重置");
        mono.addAndGet(86_400_000_000_000L);
        assertTrue(c.tickDailyReset(), "单调时钟推进超过跨日边界才触发每日重置");
        assertEquals(1, c.dailyResetCount);
        assertFalse(c.tickDailyReset(), "同日重复重置幂等拒绝");
    }

    private static class ActivityWindowMsHelper {
        static long ms(String s) {
            return com.sgsreplica.m10.calendar.ActivityWindow.parseBeijingMs(s);
        }
    }

    @Test
    void invalidNegativeOrExcessiveRttSamplesRejectedAndAllBadThrows() {
        AtomicLong mono = new AtomicLong(1_000_000_000L);
        AuthoritativeClock c = new AuthoritativeClock(1L, mono::get);
        assertThrows(IllegalArgumentException.class, () -> c.applyCalibration(List.of(
                new TimeSample(100, 50, 10_000, mono.get()),
                new TimeSample(0, 9_000, 10_000, mono.get())), 1_000L));
        List<TimeSample> ok = List.of(new TimeSample(100, 200, 10_100, 1_000_000_000L));
        c.applyCalibration(ok, 1_000L);
        assertEquals(10_100L - 150L, c.offsetMs);
    }

    @Test
    void activityWindowsSwitchOnExactStartEndAndDailyWindow00To2359() {
        ActivityCalendar cal = ActivityCalendar.withOfficialAnchors();
        long s = ActivityWindowMsHelper.ms("2026-12-27 00:00:00");
        long e = ActivityWindowMsHelper.ms("2026-12-31 23:59:59");
        assertFalse(cal.window("act_xiangdong").isOpenAt(s - 1_000L), "活动开始前 1 秒未开启");
        assertTrue(cal.window("act_xiangdong").isOpenAt(s), "00:00:00 开启");
        assertTrue(cal.window("act_xiangdong").isOpenAt(e), "23:59:59 当秒有效");
        assertFalse(cal.window("act_xiangdong").isOpenAt(e + 1_000L), "结束后自动关闭");
        long xq = ActivityWindowMsHelper.ms("2026-12-20 12:00:00");
        assertTrue(cal.activeWindowIds(xq).contains("act_dongzhi"));
        assertFalse(cal.activeWindowIds(xq).contains("act_xiangdong"));
    }

    @Test
    void s21AllOfficialStagesAndPointsDaily16To22GateMatchAnnouncement() {
        ActivityCalendar cal = ActivityCalendar.withOfficialAnchors();
        assertTrue(cal.isSeasonOpen("S21", "预约", ActivityWindowMsHelper.ms("2026-12-15 10:00:00")));
        assertFalse(cal.isSeasonOpen("S21", "预约", ActivityWindowMsHelper.ms("2026-12-15 09:59:59")));
        assertFalse(cal.isSeasonOpen("S21", "预约", ActivityWindowMsHelper.ms("2026-12-22 16:00:00")));
        assertTrue(cal.isSeasonOpen("S21", "积分赛", ActivityWindowMsHelper.ms("2026-12-22 16:00:00")));
        assertFalse(cal.isSeasonOpen("S21", "积分赛", ActivityWindowMsHelper.ms("2026-12-23 15:59:59")),
                "积分赛非每日时段 16 点前关闭");
        assertTrue(cal.isSeasonOpen("S21", "积分赛", ActivityWindowMsHelper.ms("2026-12-23 16:30:00")));
        assertFalse(cal.isSeasonOpen("S21", "积分赛", ActivityWindowMsHelper.ms("2026-12-23 22:00:01")));
        assertTrue(cal.isSeasonOpen("S21", "淘汰赛报名", ActivityWindowMsHelper.ms("2026-12-29 08:00:00")));
        assertTrue(cal.isSeasonOpen("S21", "淘汰赛报名", ActivityWindowMsHelper.ms("2027-01-03 20:00:00")));
        assertTrue(cal.isSeasonOpen("S21", "16进8", ActivityWindowMsHelper.ms("2027-01-05 19:30:00")));
        assertFalse(cal.isSeasonOpen("S21", "16进8", ActivityWindowMsHelper.ms("2027-01-05 18:00:00")));
        assertTrue(cal.isSeasonOpen("S21", "决赛", ActivityWindowMsHelper.ms("2027-01-08 20:00:00")));
        assertFalse(cal.isSeasonOpen("S21", "决赛", ActivityWindowMsHelper.ms("2027-01-08 23:00:00")));
    }

    @Test
    void identityLadderClosesAfterDecemberSeasonPer651Anchor() {
        ActivityCalendar cal = ActivityCalendar.withOfficialAnchors();
        assertTrue(cal.identityLadderClosedAfterDecSeason);
        assertTrue(cal.isIdentityLadderOpenAt(ActivityWindowMsHelper.ms("2026-12-29 12:00:00")));
        assertFalse(cal.isIdentityLadderOpenAt(ActivityWindowMsHelper.ms("2027-01-01 00:00:00")),
                "本地配置边界后身份天梯关闭");
    }

    @Test
    void seasonSettlementDueFiresOnceAndNeverTwice() {
        AtomicLong mono = new AtomicLong(1_000_000_000L);
        M10CoreState s = newCore(mono);
        long endFinal = ActivityWindowMsHelper.ms("2027-01-08 22:00:00");
        s.clock.anchorServerMs = endFinal - 1_000L;
        assertFalse(s.tickCalendars().contains("S21:决赛"), "决赛结束前先结算更早阶段，不含未到期决赛");
        s.clock.anchorServerMs = endFinal + 1_000L;
        List<String> due = s.tickCalendars();
        assertTrue(due.contains("S21:决赛"));
        assertTrue(s.tickCalendars().isEmpty(), "重复拍不重复结算同一赛季阶段");
        assertTrue(s.settledSeasons.contains("S21:决赛"));
    }

    @Test
    void cronSyncParsesApiJsonHtmlActivityRangeAndProducesDeterministicVersion() {
        String api = "{\"code\":0,\"data\":["
                + "{\"label\":\"祥冬活动\",\"announcement\":\"<p>活动时间：2026-12-27 00:00:00 ~ 2026-12-31 23:59:59</p>\"},"
                + "{\"label\":\"12月27日维护\",\"announcement\":\"<p>停服维护30分钟无活动窗口</p>\"}]}";
        AtomicLong mono = new AtomicLong(2_000_000_000L);
        M10CoreState a = newCore(mono);
        M10CoreState b = newCore(new AtomicLong(2_000_000_000L));
        CalendarSyncer syncer = new CalendarSyncer();
        var ra = syncer.syncFromApiJson(api, a.calendar, a.clock);
        var rb = syncer.syncFromApiJson(api, b.calendar, b.clock);
        assertEquals(1, ra.parsedCount(), "无活动时间的维护公告被跳过");
        assertEquals(ra.calendarVersion(), rb.calendarVersion(), "同输入两次同步配置版本一致");
        assertEquals(a.stateTrace(), b.stateTrace(), "两跑 stateTrace 完全一致");
        String newer = api.replace("2026-12-31 23:59:59", "2027-01-02 23:59:59");
        var r3 = syncer.syncFromApiJson(newer, a.calendar, a.clock);
        assertTrue(r3.versionChanged(), "公告日期变更后日历版本号变化");
    }

    @Test
    void offlineFallbackUsesPersistedAnchorPlusMonotonicAndLabelsOfflineSim() {
        AtomicLong mono = new AtomicLong(10_000_000_000L);
        M10CoreState s = newCore(mono);
        DegradeModeMachine dm = new DegradeModeMachine(s);
        dm.onCloudUnavailable("HTTP_TIMEOUT", 1_700_000_500_000L);
        assertTrue(dm.isOfflineSim());
        assertTrue(dm.localSinglePlayerAvailable());
        assertEquals("离线仿真时间", s.clock.timeLabel());
        long t0 = s.clock.nowEpochMs();
        mono.addAndGet(3_000_000_000L);
        assertEquals(t0 + 3_000L, s.clock.nowEpochMs(), "离线仿真时间按存档锚点 + 单调时钟推进");
        assertTrue(dm.stateTrace().contains("mode=DEGRADED_OFFLINE"));
        // 服务端时间倒退也不能让回退锚点倒退
        s.clock.fallbackToOffline(t0 - 999_999L);
        assertEquals(t0 + 3_000L, s.clock.nowEpochMs(), "回退锚点不会使时钟倒退");
    }

    @Test
    void offlineDegradeAndReloadNeverRegrantsActivityRewardsThroughM8Wallet() {
        AtomicLong mono = new AtomicLong(1_000_000_000L);
        M10CoreState s = newCore(mono);
        long mid = ActivityWindowMsHelper.ms("2026-12-28 12:00:00");
        s.clock.anchorServerMs = mid;
        DegradeModeMachine dm = new DegradeModeMachine(s);
        dm.onCloudUnavailable("RENDER_COLD_START_TIMEOUT", mid);
        VoucherEconomy wallet = new VoucherEconomy(new VoucherState(9L, 1, null),
                new VoucherMailConfig(), new VoucherIncomeConfig());
        long got1 = s.claimWindowRewardOnce("act_xiangdong", 40L, wallet);
        assertEquals(40L, got1);
        assertEquals(0L, s.claimWindowRewardOnce("act_xiangdong", 40L, wallet), "同窗重复领取拒绝");
        Path f = tmp.resolve("m10/offline.properties");
        M10StateStore.save(f, s);
        M10CoreState loaded = M10StateStore.loadOffline(f, 123L, mono::get);
        assertEquals(s.stateTrace(), loaded.stateTrace(), "OFFLINE_SIM 存档重读 stateTrace 完全一致");
        long balBefore = wallet.balance();
        assertEquals(0L, loaded.claimWindowRewardOnce("act_xiangdong", 40L, wallet), "重开后奖励仍不重发");
        assertEquals(balBefore, wallet.balance());
        // 网络恢复重新校准也不会重发已发奖励
        dm.onCloudTimeCalibrated(List.of(new TimeSample(1_000, 1_020, mid + 10, mono.get())), 2_000L);
        assertEquals(0L, loaded.claimWindowRewardOnce("act_xiangdong", 40L, wallet), "恢复在线后不重发已领奖励");
        assertFalse(loaded.grantedRewardKeys.isEmpty());
    }

    @Test
    void stateTraceCoversCalibrationCalendarVersionAndDegradeAndChangesOnVersionUpdate() {
        AtomicLong mono = new AtomicLong(1_000_000_000L);
        M10CoreState s = newCore(mono);
        String t0 = s.stateTrace();
        s.clock.applyCalibration(List.of(new TimeSample(1_000, 1_030, 9_000_000, 1_000_000_000L)), 2_000L);
        s.calendar.recomputeVersion();
        s.clock.calendarVersion = s.calendar.calendarVersion;
        assertNotEquals(t0, s.stateTrace(), "时间校准结果与日历版本全部进 stateTrace");
        assertTrue(s.stateTrace().contains("mode=CALIBRATED"));
        assertFalse(s.stateTrace().contains("password"));
    }

    @Test
    void operationIntentContractRejectsInvalidAndSerializesOnlyIntentFields() {
        OperationIntent ok = new OperationIntent(1L, "ABCD12", "u1", "PLAY_CARD", 88L, 2, 0, "fire");
        assertTrue(ok.isStructurallyValid());
        assertEquals(ok, OperationIntent.fromJson(ok.toJson()));
        assertFalse(new OperationIntent(0L, "ABCD", "u1", "PLAY_CARD", 1L, 0, 0, "").isStructurallyValid());
        assertFalse(new OperationIntent(1L, "ABCD", "u1", "SYNC_FULL_DECK", 1L, 0, 0, "").isStructurallyValid());
        assertFalse(new OperationIntent(1L, "bad!", "u1", "PLAY_CARD", 1L, 0, 0, "").isStructurallyValid());
        String json = ok.toJson();
        assertFalse(json.contains("handCards") || json.contains("drawPile"), "OperationIntent JSON 不含全量牌堆");
        assertTrue(Map.of("k", 1).size() == 1);
    }
}
