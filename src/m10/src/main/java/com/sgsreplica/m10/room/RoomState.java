package com.sgsreplica.m10.room;

import java.util.ArrayList;
import java.util.List;

/** 房间+对局统一可重放状态（本地完整状态含手牌/牌堆用于 stateTrace 比对，但绝不作为网络载荷发送）。 */
public final class RoomState {
    public static final class MemberSlot {
        public String userId;
        public String name;
        public int seat;
        public boolean ready;
        public int heroCid;
        public boolean trustee;
        public int hp;
        public int maxHp;
        public final List<Integer> hand = new ArrayList<>();

        public MemberSlot(String userId, String name, int seat) {
            this.userId = userId;
            this.name = name;
            this.seat = seat;
            this.hp = 4;
            this.maxHp = 4;
        }

        public MemberSlot copy() {
            MemberSlot m = new MemberSlot(userId, name, seat);
            m.ready = ready;
            m.heroCid = heroCid;
            m.trustee = trustee;
            m.hp = hp;
            m.maxHp = maxHp;
            m.hand.addAll(hand);
            return m;
        }
    }

    public final String roomCode;
    public final String mode;
    public final int maxPlayers;
    public String hostId = "";
    public String status = "LOBBY"; // LOBBY / IN_MATCH / FINISHED / CLOSED
    public final List<MemberSlot> members = new ArrayList<>();
    public final List<Integer> drawPile = new ArrayList<>();
    public int discardCount;
    public long lastSeq;
    public long matchSeed;
    public int turnSeat;
    public int round = 1;
    public String winnerId = "";
    public final long createdAtMs;
    public int matchesPlayed;

    public RoomState(String roomCode, String mode, int maxPlayers, long createdAtMs) {
        this.roomCode = roomCode;
        this.mode = mode;
        this.maxPlayers = maxPlayers;
        this.createdAtMs = createdAtMs;
    }

    public MemberSlot memberByUser(String userId) {
        for (MemberSlot m : members) {
            if (m.userId.equals(userId)) {
                return m;
            }
        }
        return null;
    }

    public MemberSlot memberAtSeat(int seat) {
        return seat >= 0 && seat < members.size() ? members.get(seat) : null;
    }

    public int seatOfUser(String userId) {
        MemberSlot m = memberByUser(userId);
        return m == null ? -1 : m.seat;
    }

    public void compactSeats() {
        for (int i = 0; i < members.size(); i++) {
            members.get(i).seat = i;
        }
    }

    public List<List<Integer>> handTraceOnly() {
        List<List<Integer>> out = new ArrayList<>();
        for (MemberSlot m : members) {
            out.add(List.copyOf(m.hand));
        }
        return out;
    }

    public String stateTrace() {
        StringBuilder sb = new StringBuilder("R|code=").append(roomCode).append(",mode=").append(mode)
                .append(",mp=").append(maxPlayers).append(",host=").append(hostId).append(",st=").append(status)
                .append(",seq=").append(lastSeq).append(",ms=").append(matchSeed).append(",turn=").append(turnSeat)
                .append(",rd=").append(round).append(",win=").append(winnerId).append(",mpCnt=").append(matchesPlayed)
                .append(",disc=").append(discardCount).append("|m=");
        for (MemberSlot m : members) {
            sb.append(m.seat).append('@').append(m.userId).append(':').append(m.name).append(':').append(m.ready)
                    .append(':').append(m.heroCid).append(':').append(m.trustee).append(':').append(m.hp)
                    .append('/').append(m.maxHp).append(':').append(m.hand).append(';');
        }
        return sb.append("|deck=").append(drawPile).toString();
    }
}
