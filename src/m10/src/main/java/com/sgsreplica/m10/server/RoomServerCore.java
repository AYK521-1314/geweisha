package com.sgsreplica.m10.server;

import com.sgsreplica.m10.room.IntentReducer;
import com.sgsreplica.m10.room.OperationIntent;
import com.sgsreplica.m10.room.RoomContract;
import com.sgsreplica.m10.room.RoomPolicy;
import com.sgsreplica.m10.room.RoomState;
import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.util.SplitMix64;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Render 服务端权威房间协调器：只接受通过 RoomPolicy 的意图并写入有序日志（match_logs 模型），
 * 向 RealtimeHub 广播 OperationIntent；支持断线补拉、日志重放恢复、stateTrace 校验与 AI 托管。
 */
public final class RoomServerCore {
    private static final String CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

    public final RealtimeHub hub;
    private final Map<String, RoomState> states = new TreeMap<>();
    private final Map<String, List<OperationIntent>> logs = new TreeMap<>();
    private final Map<String, Integer> dailyHostMatches = new TreeMap<>();
    public long rngState;
    public int dailyMatchLimit = RoomContract.DAILY_MATCH_ANCHOR_LIMIT;
    public String lastError = "";

    public RoomServerCore(long seed, RealtimeHub hub) {
        this.rngState = seed;
        this.hub = hub;
    }

    public synchronized RoomState createRoom(String mode, String hostId, String hostName, int maxPlayers,
                                             long nowServerMs) {
        lastError = "";
        int cap;
        try {
            cap = RoomContract.normalizeCapacity(mode, maxPlayers);
        } catch (IllegalArgumentException e) {
            lastError = "BAD_MODE_OR_CAPACITY";
            return null;
        }
        String code = nextRoomCode();
        RoomState s = new RoomState(code, mode, cap, nowServerMs);
        states.put(code, s);
        logs.put(code, new ArrayList<>());
        acceptUserIntent(code, new OperationIntent(0L, code, hostId, "JOIN", 0L, -1, 0,
                hostName == null ? "" : hostName));
        return s;
    }

    public synchronized boolean join(String code, String userId, String name) {
        RoomState s = states.get(code);
        if (s == null) {
            lastError = "ROOM_NOT_FOUND";
            return false;
        }
        if (s.memberByUser(userId) != null) {
            return true; // 已加入重复加入幂等（不重复写日志）
        }
        return acceptUserIntent(code, new OperationIntent(0L, code, userId, "JOIN", 0L, -1, 0, name));
    }

    public synchronized boolean leave(String code, String userId) {
        RoomState s = states.get(code);
        if (s != null && "IN_MATCH".equals(s.status)) {
            // 局中退出不抽离座位，改为 AI 托管防卡死
            int seat = s.seatOfUser(userId);
            if (seat >= 0) {
                return acceptUserIntent(code, new OperationIntent(0L, code, userId, "SET_TRUSTEE",
                        0L, seat, 0, "1"));
            }
        }
        return acceptUserIntent(code, new OperationIntent(0L, code, userId, "LEAVE", 0L, -1, 0, ""));
    }

    public synchronized boolean kick(String code, String operatorId, String targetUserId) {
        RoomState s = states.get(code);
        if (s == null || s.memberByUser(targetUserId) == null) {
            lastError = "TARGET_NOT_IN_ROOM";
            return false;
        }
        return acceptUserIntent(code, new OperationIntent(0L, code, operatorId, "KICK", 0L,
                s.seatOfUser(targetUserId), 0, ""));
    }

    public synchronized boolean setReady(String code, String userId, boolean ready) {
        return acceptUserIntent(code, new OperationIntent(0L, code, userId, "READY", 0L, -1, 0,
                ready ? "1" : "0"));
    }

    public synchronized boolean selectHero(String code, String userId, int heroCid) {
        return acceptUserIntent(code, new OperationIntent(0L, code, userId, "SELECT_HERO", 0L, -1, heroCid, ""));
    }

    public synchronized boolean setTrustee(String code, String operatorId, String targetUserId, boolean on) {
        RoomState s = states.get(code);
        if (s == null || s.memberByUser(targetUserId) == null) {
            lastError = "TARGET_NOT_IN_ROOM";
            return false;
        }
        return acceptUserIntent(code, new OperationIntent(0L, code, operatorId, "SET_TRUSTEE", 0L,
                s.seatOfUser(targetUserId), 0, on ? "1" : "0"));
    }

    public synchronized boolean startMatch(String code, String hostId, long nowServerMs) {
        RoomState s = states.get(code);
        if (s == null) {
            lastError = "ROOM_NOT_FOUND";
            return false;
        }
        String dayKey = ((nowServerMs + AuthoritativeClock.BEIJING_OFFSET_MS) / 86_400_000L) + ":" + hostId;
        int usedToday = dailyHostMatches.getOrDefault(dayKey, 0);
        if (usedToday >= dailyMatchLimit) {
            lastError = "DAILY_MATCH_LIMIT_REACHED";
            return false;
        }
        SplitMix64 rng = new SplitMix64(rngState);
        long matchSeed = rng.nextLong() & Long.MAX_VALUE;
        rngState = rng.state;
        boolean ok = acceptUserIntent(code, new OperationIntent(0L, code, hostId, "MATCH_START", matchSeed, -1, 0, ""));
        if (ok) {
            dailyHostMatches.put(dayKey, usedToday + 1);
        }
        return ok;
    }

    public synchronized boolean submitBattleAction(String code, String actorId, String type,
                                                   long cardId, int targetSeat) {
        return acceptUserIntent(code, new OperationIntent(0L, code, actorId, type, cardId, targetSeat, 0, ""));
    }

    /** 当前座位若为 AI 托管则执行一步固定策略托管动作；返回是否执行了动作。 */
    public synchronized boolean trusteeStep(String code) {
        RoomState s = states.get(code);
        if (s == null || !"IN_MATCH".equals(s.status)) {
            return false;
        }
        RoomState.MemberSlot cur = s.memberAtSeat(s.turnSeat);
        if (cur == null || !cur.trustee) {
            return false;
        }
        OperationIntent p = IntentReducer.trusteeProposal(s);
        if (p == null) {
            return false;
        }
        return acceptUserIntent(code, p);
    }

    public synchronized int runTrusteeWhileCurrentUntilLimit(String code, int maxSteps) {
        int n = 0;
        while (n < maxSteps && trusteeStep(code)) {
            n++;
        }
        return n;
    }

    private boolean acceptUserIntent(String code, OperationIntent template) {
        RoomState s = states.get(code);
        if (s == null) {
            lastError = "ROOM_NOT_FOUND";
            return false;
        }
        OperationIntent seqIntent = template.withSeq(s.lastSeq + 1);
        if (!seqIntent.isStructurallyValid()) {
            lastError = "BAD_INTENT_SCHEMA";
            return false;
        }
        String why = RoomPolicy.rejectReason(s, seqIntent);
        if (why != null) {
            lastError = why;
            return false;
        }
        appendAccepted(s, seqIntent);
        return true;
    }

    private void appendAccepted(RoomState s, OperationIntent in) {
        if (!IntentReducer.apply(s, in)) {
            throw new IllegalStateException("已通过策略校验的 intent 重放失败：" + in.type());
        }
        logs.get(s.roomCode).add(in);
        hub.publish("room:" + s.roomCode, new RoomEvent(0L, "INTENT", s.roomCode, in.toJson(), "", ""));
    }

    public synchronized java.util.List<String> roomMapKeys() {
        return new ArrayList<>(states.keySet());
    }

    public synchronized String peekFirstCode(long seedForPreview) {
        return states.keySet().stream().findFirst().orElse("");
    }

    public synchronized RoomState room(String code) {
        return states.get(code);
    }

    public synchronized int countRooms() {
        return states.size();
    }

    public synchronized List<OperationIntent> intentsSince(String code, long lastSeq) {
        List<OperationIntent> out = new ArrayList<>();
        for (OperationIntent in : logs.getOrDefault(code, List.of())) {
            if (in.seq() > lastSeq) {
                out.add(in);
            }
        }
        return out;
    }

    /** 断线重连：返回缺失日志；副本按序重放后调用方比对 verifyTrace。 */
    public synchronized List<OperationIntent> reconnectLog(String code, long lastAppliedSeq) {
        return intentsSince(code, lastAppliedSeq);
    }

    public synchronized boolean verifyTrace(String code, String replicaStateTrace) {
        RoomState s = states.get(code);
        return s != null && s.stateTrace().equals(replicaStateTrace);
    }

    public synchronized String exportLogLines(String code) {
        StringBuilder sb = new StringBuilder();
        for (OperationIntent in : logs.getOrDefault(code, List.of())) {
            sb.append(in.toJson()).append('\n');
        }
        return sb.toString();
    }

    /** 模拟 match_logs 表恢复：仅用持久化 intent 日志行重建房间完整状态，不触发广播。 */
    public synchronized RoomState restoreFromLogLines(String roomCode, String mode, int maxPlayers,
                                                      String logLines, long createdAtMs) {
        RoomState restored = new RoomState(roomCode, mode, maxPlayers, createdAtMs);
        List<OperationIntent> list = new ArrayList<>();
        for (String line : logLines.split("\n")) {
            if (line.isBlank()) {
                continue;
            }
            OperationIntent in = OperationIntent.fromJson(line.trim());
            if (!IntentReducer.apply(restored, in)) {
                throw new IllegalStateException("持久化 match_logs 重放中断于 seq=" + in.seq());
            }
            list.add(in);
        }
        states.put(roomCode, restored);
        logs.put(roomCode, list);
        return restored;
    }

    private String nextRoomCode() {
        for (int attempt = 0; attempt < 100; attempt++) {
            SplitMix64 rng = new SplitMix64(rngState);
            long v = rng.nextLong();
            rngState = rng.state;
            StringBuilder sb = new StringBuilder();
            long x = v & Long.MAX_VALUE;
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_ALPHABET.charAt((int) (x % CODE_ALPHABET.length())));
                x /= CODE_ALPHABET.length();
            }
            String code = sb.toString();
            if (!states.containsKey(code)) {
                return code;
            }
        }
        throw new IllegalStateException("房间码生成冲突过多");
    }

    public synchronized Map<String, Integer> snapshotRoomDailyCounts() {
        return new TreeMap<>(dailyHostMatches);
    }

    public synchronized void publishCalendarChanged(String calendarVersion) {
        hub.publish("calendar:changes", new RoomEvent(0L, "CALENDAR_CHANGED", "", "", calendarVersion, "calendar"));
    }
}
