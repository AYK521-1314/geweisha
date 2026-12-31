package com.sgsreplica.m10.room;

import com.sgsreplica.m10.util.SplitMix64;

import java.util.ArrayList;
import java.util.List;

/** 确定性纯 reducer：按 seq 严格顺序重放 OperationIntent 重建完整房间/牌局状态。 */
public final class IntentReducer {
    public static final int DECK_SIZE = 160; // 军争 160 牌堆数量锚点（本地确定性数值编号 1..160）

    private IntentReducer() {}

    /** 幂等应用：旧 seq 重复忽略且不改变状态；未来 seq 乱序缺口返回 false 由调用方先拉缺失日志。 */
    public static boolean apply(RoomState s, OperationIntent in) {
        if (in == null || !in.roomCode().equals(s.roomCode) || !in.isStructurallyValid()) {
            return false;
        }
        if (in.seq() <= s.lastSeq) {
            return true;
        }
        if (in.seq() != s.lastSeq + 1) {
            return false;
        }
        if (RoomPolicy.rejectReason(s, in) != null) {
            return false;
        }
        switch (in.type()) {
            case "JOIN" -> {
                RoomState.MemberSlot m = new RoomState.MemberSlot(in.actorId(),
                        in.payload().isEmpty() ? in.actorId() : in.payload(), s.members.size());
                s.members.add(m);
                if (s.hostId.isEmpty()) {
                    s.hostId = m.userId;
                }
            }
            case "LEAVE" -> removeByUser(s, in.actorId());
            case "KICK" -> removeByUser(s, s.members.get(in.targetSeat()).userId);
            case "READY" -> s.memberByUser(in.actorId()).ready = "1".equals(in.payload());
            case "SELECT_HERO" -> s.memberByUser(in.actorId()).heroCid = in.heroCid();
            case "SET_TRUSTEE" -> s.memberAtSeat(in.targetSeat()).trustee = "1".equals(in.payload());
            case "MATCH_START" -> startMatch(s, in.cardId());
            case "PLAY_CARD", "TRUSTEE_ACTION" -> playCard(s, in);
            case "PASS_TURN" -> advanceTurn(s);
            default -> { return false; }
        }
        s.lastSeq = in.seq();
        return true;
    }

    private static void removeByUser(RoomState s, String userId) {
        boolean wasHost = s.hostId.equals(userId);
        s.members.removeIf(m -> m.userId.equals(userId));
        s.compactSeats();
        if (s.members.isEmpty()) {
            s.status = "CLOSED";
            s.hostId = "";
        } else if (wasHost) {
            s.hostId = s.members.get(0).userId;
        }
    }

    private static void startMatch(RoomState s, long seed) {
        s.matchSeed = seed;
        s.drawPile.clear();
        for (int i = 1; i <= DECK_SIZE; i++) {
            s.drawPile.add(i);
        }
        new SplitMix64(seed).shuffle(s.drawPile);
        for (RoomState.MemberSlot m : s.members) {
            m.hp = m.maxHp = 4;
            m.hand.clear();
            for (int k = 0; k < 4; k++) {
                drawOne(s, m);
            }
        }
        s.turnSeat = 0;
        s.round = 1;
        s.winnerId = "";
        s.status = "IN_MATCH";
        s.matchesPlayed++;
    }

    private static void playCard(RoomState s, OperationIntent in) {
        RoomState.MemberSlot actor = s.memberByUser(in.actorId());
        int targetIdx = in.targetSeat();
        if (in.cardId() > 0L) {
            actor.hand.remove(Integer.valueOf((int) in.cardId()));
        } else {
            actor.hand.remove(0);
        }
        s.discardCount++;
        RoomState.MemberSlot target = s.members.get(targetIdx);
        target.hp = Math.max(0, target.hp - 1);
        drawOne(s, actor);
        if (checkVictory(s)) {
            return;
        }
        advanceTurn(s);
    }

    private static void drawOne(RoomState s, RoomState.MemberSlot m) {
        if (s.drawPile.isEmpty()) {
            // 牌堆耗尽确定性重洗：同种子同计数两副本完全一致
            for (int i = 1; i <= DECK_SIZE; i++) {
                s.drawPile.add(i);
            }
            new SplitMix64(s.matchSeed + s.discardCount + s.round).shuffle(s.drawPile);
        }
        m.hand.add(s.drawPile.remove(0));
    }

    private static boolean checkVictory(RoomState s) {
        if ("身份".equals(s.mode)) {
            int alive = 0;
            int lastAlive = -1;
            for (RoomState.MemberSlot m : s.members) {
                if (m.hp > 0) {
                    alive++;
                    lastAlive = m.seat;
                }
            }
            if (alive <= 1) {
                s.status = "FINISHED";
                s.winnerId = "SEAT:" + lastAlive;
                return true;
            }
            return false;
        }
        int t0 = 0, t1 = 0;
        for (RoomState.MemberSlot m : s.members) {
            if (m.hp > 0) {
                if (m.seat % 2 == 0) {
                    t0++;
                } else {
                    t1++;
                }
            }
        }
        if (t0 == 0 || t1 == 0) {
            s.status = "FINISHED";
            s.winnerId = "TEAM:" + (t0 > 0 ? 0 : 1);
            return true;
        }
        return false;
    }

    private static void advanceTurn(RoomState s) {
        int n = s.members.size();
        int from = s.turnSeat;
        for (int step = 1; step <= n; step++) {
            int idx = (from + step) % n;
            if (s.members.get(idx).hp > 0) {
                if (idx <= from) {
                    s.round++;
                }
                s.turnSeat = idx;
                return;
            }
        }
    }

    /** 固定策略 AI 托管生成确定性动作意图（不依赖随机全量状态同步）。 */
    public static OperationIntent trusteeProposal(RoomState s) {
        RoomState.MemberSlot cur = s.memberAtSeat(s.turnSeat);
        if (cur == null || s.status.equals("IN_MATCH") == false) {
            return null;
        }
        for (int step = 1; step < s.members.size(); step++) {
            int idx = (s.turnSeat + step) % s.members.size();
            if (s.members.get(idx).hp > 0) {
                int card = cur.hand.isEmpty() ? 0 : cur.hand.get(0);
                return new OperationIntent(s.lastSeq + 1, s.roomCode, cur.userId, "TRUSTEE_ACTION",
                        card, idx, cur.heroCid, "fixed_ai");
            }
        }
        return new OperationIntent(s.lastSeq + 1, s.roomCode, cur.userId, "PASS_TURN",
                0L, -1, cur.heroCid, "fixed_ai_pass");
    }
}
