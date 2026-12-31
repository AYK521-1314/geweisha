package com.sgsreplica.m10;

import com.sgsreplica.m10.room.IntentReducer;
import com.sgsreplica.m10.room.OperationIntent;
import com.sgsreplica.m10.room.RoomContract;
import com.sgsreplica.m10.room.RoomState;
import com.sgsreplica.m10.server.RealtimeHub;
import com.sgsreplica.m10.server.RoomEvent;
import com.sgsreplica.m10.server.RoomServerCore;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M10-2/3 房间创建/满员/退出/踢人、选将种子、OperationIntent 双端一致、断线重放、AI 托管与房间锚点测试。 */
class M10RoomAndBattleTest {

    private RoomServerCore roomReady4(String mode, int maxP) {
        RoomServerCore srv = new RoomServerCore(77L, new RealtimeHub());
        RoomState s = srv.createRoom(mode, "h", "host", maxP, 1_000L);
        assertNotNull(s);
        assertTrue(srv.join(s.roomCode, "f1", "好友1"));
        if (maxP >= 3) {
            assertTrue(srv.join(s.roomCode, "f2", "好友2"));
        }
        if (maxP >= 4) {
            assertTrue(srv.join(s.roomCode, "f3", "好友3"));
        }
        for (RoomState.MemberSlot m : List.copyOf(s.members)) {
            assertTrue(srv.selectHero(s.roomCode, m.userId, 100 + m.seat));
            assertTrue(srv.setReady(s.roomCode, m.userId, true));
        }
        return srv;
    }

    @Test
    void inviteThreeFriendsFillsFourSeatsAndFifthRejectedFull() {
        RoomServerCore srv = new RoomServerCore(1L, new RealtimeHub());
        RoomState s = srv.createRoom("身份", "h", "主公", 4, 1_000L);
        assertEquals(6, s.roomCode.length(), "6 位邀请房间码");
        for (int i = 1; i <= 3; i++) {
            assertTrue(srv.join(s.roomCode, "f" + i, "好友" + i));
        }
        assertEquals(4, s.members.size(), "1 房主 + 邀 3 名好友满员 4 人");
        assertFalse(srv.join(s.roomCode, "extra", "第五人"));
        assertEquals("ROOM_FULL", srv.lastError);
        assertNull(srv.createRoom("斗地主", "h", "x", 4, 1_000L));
    }

    @Test
    void duplicateJoinIsIdempotentAndDoesNotDuplicateSeatOrLog() {
        RoomServerCore srv = new RoomServerCore(2L, new RealtimeHub());
        String code = srv.createRoom("2v2", "h", "h", 4, 1_000L).roomCode;
        assertTrue(srv.join(code, "u2", "b"));
        long logSizeBefore = srv.intentsSince(code, 0L).size();
        assertTrue(srv.join(code, "u2", "b_again"), "已加入成员重复 join 幂等成功");
        assertEquals(2, srv.room(code).members.size());
        assertEquals(logSizeBefore, srv.intentsSince(code, 0L).size(), "幂等 join 不重复写日志");
    }

    @Test
    void hostLeaveTransfersOwnershipAndNonHostKickRejected() {
        RoomServerCore srv = new RoomServerCore(3L, new RealtimeHub());
        String code = srv.createRoom("身份", "h", "h", 4, 1_000L).roomCode;
        srv.join(code, "u2", "b");
        srv.join(code, "u3", "c");
        assertFalse(srv.kick(code, "u2", "u3"), "非房主不能踢人");
        assertEquals("NOT_HOST", srv.lastError);
        assertTrue(srv.leave(code, "h"), "房主离开自动交接给下一位");
        assertEquals("u2", srv.room(code).hostId);
        assertTrue(srv.kick(code, "u2", "u3"), "新房主可踢人");
        assertEquals(1, srv.room(code).members.size(), "房主走后剩2人再踢1人剩1人");
        assertEquals(0, srv.room(code).members.get(0).seat, "踢人后座位紧凑无空洞");
    }

    @Test
    void lastMemberLeaveClosesRoom() {
        RoomServerCore srv = new RoomServerCore(4L, new RealtimeHub());
        String code = srv.createRoom("欢乐成双", "solo", "s", 2, 1_000L).roomCode;
        assertTrue(srv.leave(code, "solo"));
        assertEquals("CLOSED", srv.room(code).status);
        assertFalse(srv.join(code, "late", "x"));
    }

    @Test
    void capacityBoundariesAndTeamModeOddCountCannotStart() {
        assertEquals(4, RoomContract.normalizeCapacity("2v2", 4));
        assertEquals(4, RoomContract.normalizeCapacity("身份", 4));
        assertEquals(8, RoomContract.normalizeCapacity("身份", 8));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> RoomContract.normalizeCapacity("2v2", 5));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> RoomContract.normalizeCapacity("身份", 9));
        RoomServerCore srv = new RoomServerCore(5L, new RealtimeHub());
        String code = srv.createRoom("2v2", "h", "h", 4, 1_000L).roomCode;
        srv.join(code, "a", "a");
        srv.join(code, "b", "b"); // 共 3 人奇数，team 模式不允许开赛
        for (RoomState.MemberSlot m : srv.room(code).members) {
            srv.setReady(code, m.userId, true);
        }
        assertFalse(srv.startMatch(code, "h", 1_000L));
        assertEquals("TEAM_MODE_NEED_EVEN", srv.lastError);
    }

    @Test
    void heroUniquenessAndAllReadyGateAndSeedDistributedByMatchStartIntent() {
        RoomServerCore srv = new RoomServerCore(6L, new RealtimeHub());
        String code = srv.createRoom("身份", "h", "h", 4, 1_000L).roomCode;
        srv.join(code, "u2", "b");
        assertTrue(srv.selectHero(code, "h", 713));
        assertFalse(srv.selectHero(code, "u2", 713), "同武将不可两人重复选");
        assertEquals("HERO_TAKEN", srv.lastError);
        srv.setReady(code, "h", true);
        assertFalse(srv.startMatch(code, "h", 2_000L), "未全员准备拒绝开赛");
        srv.setReady(code, "u2", true);
        assertTrue(srv.startMatch(code, "h", 2_000L));
        RoomState s = srv.room(code);
        assertEquals("IN_MATCH", s.status);
        assertEquals(4, s.members.get(0).hand.size(), "开局每人 4 张起始手牌");
        assertEquals(IntentReducer.DECK_SIZE - 8, s.drawPile.size());
        List<OperationIntent> log = srv.intentsSince(code, 0L);
        OperationIntent start = log.stream().filter(x -> x.type().equals("MATCH_START")).findFirst().orElseThrow();
        assertEquals(s.matchSeed, start.cardId(), "开局固定种子通过 MATCH_START intent 分发");
    }

    @Test
    void dailyMatchTwoHundredAnchorAndDailyCapResetByServerDay() {
        assertEquals(200, RoomContract.DAILY_MATCH_ANCHOR_LIMIT);
        assertEquals(0L, RoomContract.COIN_COST, "开房间免费不计金豆金锭");
        assertFalse(RoomContract.GAMBLING_ALLOWED);
        RoomServerCore srv = new RoomServerCore(7L, new RealtimeHub());
        srv.dailyMatchLimit = 2; // 测试用小上限验证边界；默认常量精确 200
        long day1 = com.sgsreplica.m10.calendar.ActivityWindow.parseBeijingMs("2026-12-29 10:00:00");
        for (int i = 0; i < 2; i++) {
            RoomState s = srv.createRoom("2v2", "hostA", "h", 2, day1);
            srv.join(s.roomCode, "guest" + i, "g");
            srv.setReady(s.roomCode, "hostA", true);
            srv.setReady(s.roomCode, "guest" + i, true);
            assertTrue(srv.startMatch(s.roomCode, "hostA", day1));
        }
        RoomState third = srv.createRoom("2v2", "hostA", "h", 2, day1);
        srv.join(third.roomCode, "guestX", "g");
        srv.setReady(third.roomCode, "hostA", true);
        srv.setReady(third.roomCode, "guestX", true);
        assertFalse(srv.startMatch(third.roomCode, "hostA", day1 + 60_000L), "同日超过房主开房局数上限拒绝");
        assertEquals("DAILY_MATCH_LIMIT_REACHED", srv.lastError);
        assertTrue(srv.startMatch(third.roomCode, "hostA", day1 + 86_400_000L), "跨北京日后每日额度重置");
    }

    @Test
    void allThreeModesCreateAndStartWithValidTeamsAndSeats() {
        for (String mode : List.of("身份", "2v2", "欢乐成双")) {
            int mp = mode.equals("身份") ? 5 : 4;
            RoomServerCore srv = roomReady4(mode, mp);
            String code = srv.roomMapKeys().get(0);
            assertTrue(srv.startMatch(code, "h", 2_000L), mode + " 可开局");
            assertEquals("IN_MATCH", srv.room(code).status);
        }
    }

    @Test
    void networkBroadcastCarriesOnlyOperationIntentNeverFullHandOrDeck() {
        List<String> wirePayloads = new ArrayList<>();
        RealtimeHub hub = new RealtimeHub();
        hub.subscribe("room:" , e -> {}); // 无关前缀订阅不影响
        RoomServerCore srv = new RoomServerCore(9L, hub);
        RoomState s = srv.createRoom("身份", "h", "h", 4, 1_000L);
        int sub = hub.subscribe("room:" + s.roomCode, e -> wirePayloads.add(e.intentJson()));
        assertTrue(sub > 0);
        srv.join(s.roomCode, "u2", "b");
        srv.selectHero(s.roomCode, "h", 218);
        srv.selectHero(s.roomCode, "u2", 703);
        srv.setReady(s.roomCode, "h", true);
        srv.setReady(s.roomCode, "u2", true);
        srv.startMatch(s.roomCode, "h", 2_000L);
        assertFalse(wirePayloads.isEmpty());
        for (String payload : wirePayloads) {
            assertFalse(payload.contains("hand") || payload.contains("drawPile") || payload.contains("deck"),
                    "广播帧不得含全量手牌/牌堆：" + payload);
            assertTrue(OperationIntent.fromJson(payload).isStructurallyValid());
        }
        // 序列化非空 intentJson 占比验证（除 JOIN 外全是）
        assertTrue(wirePayloads.stream().allMatch(p -> p.startsWith("{")));
    }

    @Test
    void replicasApplyingOnlyIntentsReproduceExactFullStateTraceIncludingHandsAndDeck() {
        RoomServerCore srv = roomReady4("2v2", 4);
        String code = srv.roomMapKeys().get(0);
        assertTrue(srv.startMatch(code, "h", 2_000L));
        RoomState serverState = srv.room(code);
        for (int step = 0; step < 12; step++) {
            int turn = serverState.turnSeat;
            RoomState.MemberSlot actor = serverState.memberAtSeat(turn);
            int target = firstEnemySeat(serverState, turn);
            assertTrue(srv.submitBattleAction(code, actor.userId, "PLAY_CARD", 0L, target));
        }
        RoomState r1 = new RoomState(code, "2v2", 4, 1_000L);
        RoomState r2 = new RoomState(code, "2v2", 4, 1_000L);
        for (OperationIntent in : srv.intentsSince(code, 0L)) {
            assertTrue(IntentReducer.apply(r1, in));
            assertTrue(IntentReducer.apply(r2, in));
        }
        assertEquals(serverState.stateTrace(), r1.stateTrace());
        assertEquals(r1.stateTrace(), r2.stateTrace());
        assertFalse(r1.handTraceOnly().isEmpty());
    }

    @Test
    void completeBattleToFinishDeterministicAcrossTwoIndependentServers() {
        RoomState end1 = playFullGameToEnd(20261229L);
        RoomState end2 = playFullGameToEnd(20261229L);
        assertEquals("FINISHED", end1.status);
        assertTrue(!end1.winnerId.isEmpty());
        assertEquals(end1.stateTrace(), end2.stateTrace(), "两独立服务端同种子同操作序列终局 trace 完全一致");
    }

    private RoomState playFullGameToEnd(long seed) {
        RoomServerCore srv = new RoomServerCore(seed, new RealtimeHub());
        String code = srv.createRoom("2v2", "h", "h", 4, 1_000L).roomCode;
        for (int i = 1; i < 4; i++) {
            srv.join(code, "u" + i, "n" + i);
        }
        for (RoomState.MemberSlot m : srv.room(code).members) {
            srv.selectHero(code, m.userId, 700 + m.seat);
            srv.setReady(code, m.userId, true);
        }
        assertTrue(srv.startMatch(code, "h", 2_000L));
        int guard = 0;
        while ("IN_MATCH".equals(srv.room(code).status) && guard++ < 2_000) {
            RoomState s = srv.room(code);
            RoomState.MemberSlot actor = s.memberAtSeat(s.turnSeat);
            srv.submitBattleAction(code, actor.userId, "PLAY_CARD", 0L, firstEnemySeat(s, s.turnSeat));
        }
        assertTrue(guard < 2_000, "固定牌伤规则下牌局必须在有限步内分出胜负");
        return srv.room(code);
    }

    private static int firstEnemySeat(RoomState s, int fromSeat) {
        boolean team = !"身份".equals(s.mode);
        for (int step = 1; step < s.members.size(); step++) {
            int idx = (fromSeat + step) % s.members.size();
            if (s.members.get(idx).hp > 0 && (!team || idx % 2 != fromSeat % 2)) {
                return idx;
            }
        }
        return (fromSeat + 1) % s.members.size();
    }

    @Test
    void disconnectReconnectReplayAndPersistedMatchLogsRestoreExactTrace() {
        RoomServerCore srv = roomReady4("身份", 4);
        String code = srv.roomMapKeys().get(0);
        srv.startMatch(code, "h", 2_000L);
        RoomState offlineReplica = new RoomState(code, "身份", 4, 1_000L);
        for (OperationIntent in : srv.reconnectLog(code, 0L)) {
            IntentReducer.apply(offlineReplica, in);
        }
        long cutSeq = offlineReplica.lastSeq;
        for (int i = 0; i < 4; i++) {
            RoomState s = srv.room(code);
            RoomState.MemberSlot curTurn = s.memberAtSeat(s.turnSeat);
            srv.submitBattleAction(code, curTurn.userId, "PLAY_CARD", 0L, firstEnemySeat(s, s.turnSeat));
        }
        for (OperationIntent in : srv.reconnectLog(code, offlineReplica.lastSeq)) {
            assertTrue(IntentReducer.apply(offlineReplica, in));
        }
        assertTrue(offlineReplica.lastSeq > cutSeq);
        assertEquals(srv.room(code).stateTrace(), offlineReplica.stateTrace(), "断线重放补齐后与服务端全等");

        String persisted = srv.exportLogLines(code);
        RoomServerCore freshSrv = new RoomServerCore(999L, new RealtimeHub());
        RoomState restored = freshSrv.restoreFromLogLines(code, "身份", 4, persisted, 1_000L);
        assertEquals(srv.room(code).stateTrace(), restored.stateTrace(), "match_logs 持久化日志重放重建完全一致");
        assertTrue(freshSrv.verifyTrace(code, offlineReplica.stateTrace()));
        offlineReplica.members.get(0).hp = 99;
        assertFalse(freshSrv.verifyTrace(code, offlineReplica.stateTrace()), "篡改 stateTrace 校验不通过");
    }

    @Test
    void duplicateAndGapIntentsHandledIdempotentlyWithoutStateCorruption() {
        RoomServerCore srv = roomReady4("身份", 2);
        String code = srv.roomMapKeys().get(0);
        srv.startMatch(code, "h", 2_000L);
        RoomState replica = new RoomState(code, "身份", 2, 1_000L);
        List<OperationIntent> all = srv.intentsSince(code, 0L);
        for (OperationIntent in : all.subList(0, 3)) {
            assertTrue(IntentReducer.apply(replica, in));
        }
        String t = replica.stateTrace();
        assertTrue(IntentReducer.apply(replica, all.get(2)), "旧 seq 重发幂等忽略");
        assertEquals(t, replica.stateTrace());
        OperationIntent future = all.get(4);
        assertFalse(IntentReducer.apply(replica, future), "跳号 seq 拒绝直接应用");
        assertEquals(t, replica.stateTrace(), "乱序拒绝后状态零变化");
        assertTrue(IntentReducer.apply(replica, all.get(3)));
        assertTrue(IntentReducer.apply(replica, future));
        for (int i = 5; i < all.size(); i++) {
            assertTrue(IntentReducer.apply(replica, all.get(i)));
        }
        assertEquals(srv.room(code).stateTrace(), replica.stateTrace());
    }

    @Test
    void aiFixedTrusteeTakesOverOfflineSeatsWithoutStallAndDeterministic() {
        RoomServerCore srv = roomReady4("身份", 4);
        String code = srv.roomMapKeys().get(0);
        assertTrue(srv.leave(code, "h"), "房主未开局离开移出");
        assertTrue(srv.startMatch(code, srv.room(code).hostId, 2_000L));
        RoomState s = srv.room(code);
        for (RoomState.MemberSlot m : List.copyOf(s.members)) {
            srv.setTrustee(code, s.hostId, m.userId, true); // 全部托管验证极端防卡死
        }
        int steps = srv.runTrusteeWhileCurrentUntilLimit(code, 40);
        assertTrue(steps > 10, "AI 托管连续推进回合不卡死");
        List<OperationIntent> log = srv.intentsSince(code, 0L);
        assertTrue(log.stream().anyMatch(x -> x.type().equals("TRUSTEE_ACTION")));

        RoomServerCore srv2 = roomReady4("身份", 4);
        String code2 = srv2.roomMapKeys().get(0);
        // 同一确定性动作序列在第二实例（不通过托管随机源）重放对应日志仍一致
        RoomState copy = new RoomState(code, "身份", 4, 1_000L);
        for (OperationIntent in : log) {
            assertTrue(IntentReducer.apply(copy, in));
        }
        assertEquals(s.stateTrace(), copy.stateTrace());
        assertTrue(srv2.verifyTrace(code2, srv2.room(code2).stateTrace()));
    }

    @Test
    void midMatchLeaveConvertsToTrusteeKeepingSeatCountAndDeterminism() {
        RoomServerCore srv = roomReady4("2v2", 4);
        String code = srv.roomMapKeys().get(0);
        srv.startMatch(code, "h", 2_000L);
        assertTrue(srv.leave(code, "f1"), "局中离开转为托管而非删除座位");
        assertEquals(4, srv.room(code).members.size());
        assertTrue(srv.room(code).memberByUser("f1").trustee);
        RoomState replica = new RoomState(code, "2v2", 4, 1_000L);
        for (OperationIntent in : srv.intentsSince(code, 0L)) {
            IntentReducer.apply(replica, in);
        }
        assertEquals(srv.room(code).stateTrace(), replica.stateTrace());
    }

    @Test
    void realtimeHubDeliversPushAndSupportsUnsubscribeAndConnectionQuota() {
        RealtimeHub hub = new RealtimeHub(2);
        List<RoomEvent> received = new ArrayList<>();
        int s1 = hub.subscribe("room:ABCD", received::add);
        assertTrue(s1 > 0);
        hub.subscribe("calendar:changes", received::add);
        assertEquals(-1, hub.subscribe("room:OTHER", received::add), "超过连接配额上限拒绝新订阅");
        RoomEvent ev = hub.publish("room:ABCD", new RoomEvent(0L, "INTENT", "ABCD", "{}", "", ""));
        assertEquals(1, received.size());
        assertEquals(ev.eventSeq(), hub.pollSince("ABCD", 0L).get(0).eventSeq());
        assertTrue(hub.unsubscribe("room:ABCD", s1));
        hub.publish("room:ABCD", new RoomEvent(0L, "INTENT", "ABCD", "{}", "", ""));
        assertEquals(1, received.size(), "退订后不再推送");
    }

    @Test
    void twoServersSameSeedGenerateIdenticalRoomCodes() {
        RoomServerCore a = new RoomServerCore(555L, new RealtimeHub());
        RoomServerCore b = new RoomServerCore(555L, new RealtimeHub());
        for (int i = 0; i < 10; i++) {
            String ca = a.createRoom("身份", "h" + i, "a", 4, 1_000L).roomCode;
            String cb = b.createRoom("身份", "h" + i, "b", 4, 1_000L).roomCode;
            assertEquals(ca, cb, "固定种子 SplitMix64 生成的房间码序列两实例完全一致");
        }
        assertEquals(a.roomMapKeys(), b.roomMapKeys());
    }
}
