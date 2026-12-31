package com.sgsreplica.m10.state;

import com.sgsreplica.core.m8.VoucherEconomy;
import com.sgsreplica.m10.calendar.ActivityCalendar;
import com.sgsreplica.m10.calendar.ActivityWindow;
import com.sgsreplica.m10.time.AuthoritativeClock;

import java.util.List;
import java.util.TreeSet;

/** M10 P1 聚合状态：权威时钟 + 活动/赛季日历 + 赛季结算与活动奖励防重，全量入 stateTrace()。 */
public final class M10CoreState {
    public final AuthoritativeClock clock;
    public final ActivityCalendar calendar;
    public final TreeSet<String> settledSeasons = new TreeSet<>();
    public final TreeSet<String> grantedRewardKeys = new TreeSet<>();
    public int syncSuccessCount;
    public int syncFailCount;
    public String lastSyncResult = "INIT";

    public M10CoreState(AuthoritativeClock clock, ActivityCalendar calendar) {
        this.clock = clock;
        this.calendar = calendar;
        this.clock.calendarVersion = calendar.calendarVersion;
    }

    /** 以权威时钟推进每日重置与赛季到期结算；返回本拍新结算赛季阶段列表。 */
    public List<String> tickCalendars() {
        clock.tickDailyReset();
        List<String> settled = calendar.settleDueSeasons(clock.nowEpochMs(), settledSeasons);
        if (!settled.isEmpty()) {
            lastSyncResult = "season_settled_" + settled.size();
        }
        return settled;
    }

    /** 活动窗奖励防重：仅窗口开放且存档未发过该奖励时发放；可走 M8 现金钱包落盘。 */
    public long claimWindowRewardOnce(String windowId, long amount, VoucherEconomy wallet) {
        ActivityWindow w = calendar.window(windowId);
        String key = "m10_win:" + windowId;
        if (w == null || !w.isOpenAt(clock.nowEpochMs()) || grantedRewardKeys.contains(key) || amount <= 0L) {
            return 0L;
        }
        long actual = wallet != null ? wallet.claimActivityOnce(key, amount) : amount;
        if (actual > 0L) {
            grantedRewardKeys.add(key);
        }
        return actual;
    }

    public String stateTrace() {
        return "M10S|clock={" + clock.stateTrace() + "}|cal={" + calendar.stateTrace() + "}|settled="
                + settledSeasons + "|rewards=" + grantedRewardKeys + "|syncOk=" + syncSuccessCount
                + "|syncFail=" + syncFailCount + "|lastSync=" + lastSyncResult;
    }
}
