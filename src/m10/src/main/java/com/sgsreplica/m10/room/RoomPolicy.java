package com.sgsreplica.m10.room;

/** 纯函数房间规则校验（服务端权威与客户端预检同源，保证写入日志的 intent 在副本重放必成功）。 */
public final class RoomPolicy {
    private RoomPolicy() {}

    /** 返回 null 表示允许写入日志；非 null 为稳定拒绝原因码。 */
    public static String rejectReason(RoomState s, OperationIntent in) {
        if (in == null) {
            return "NULL_INTENT";
        }
        return switch (in.type()) {
            case "JOIN" -> {
                if (!"LOBBY".equals(s.status)) yield "NOT_IN_LOBBY";
                if (s.memberByUser(in.actorId()) != null) yield "ALREADY_JOINED";
                if (s.members.size() >= s.maxPlayers) yield "ROOM_FULL";
                yield null;
            }
            case "LEAVE" -> {
                if (!"LOBBY".equals(s.status)) yield "IN_MATCH_USE_TRUSTEE";
                if (s.memberByUser(in.actorId()) == null) yield "NOT_MEMBER";
                yield null;
            }
            case "KICK" -> {
                if (!"LOBBY".equals(s.status)) yield "NOT_IN_LOBBY";
                if (!s.hostId.equals(in.actorId())) yield "NOT_HOST";
                if (in.targetSeat() < 0 || in.targetSeat() >= s.members.size()
                        || s.members.get(in.targetSeat()).userId.equals(s.hostId)) yield "BAD_KICK_TARGET";
                yield null;
            }
            case "READY" -> {
                if (!"LOBBY".equals(s.status)) yield "NOT_IN_LOBBY";
                if (s.memberByUser(in.actorId()) == null) yield "NOT_MEMBER";
                if (!"1".equals(in.payload()) && !"0".equals(in.payload())) yield "BAD_READY_VALUE";
                yield null;
            }
            case "SELECT_HERO" -> {
                if (!"LOBBY".equals(s.status)) yield "NOT_IN_LOBBY";
                if (s.memberByUser(in.actorId()) == null) yield "NOT_MEMBER";
                if (in.heroCid() <= 0) yield "BAD_HERO";
                for (RoomState.MemberSlot m : s.members) {
                    if (!m.userId.equals(in.actorId()) && m.heroCid == in.heroCid()) {
                        yield "HERO_TAKEN";
                    }
                }
                yield null;
            }
            case "SET_TRUSTEE" -> {
                if ("CLOSED".equals(s.status)) yield "ROOM_CLOSED";
                if (!s.hostId.equals(in.actorId()) && s.seatOfUser(in.actorId()) != in.targetSeat()) {
                    yield "NOT_HOST_OR_SELF";
                }
                if (s.memberAtSeat(in.targetSeat()) == null) yield "NO_SEAT";
                yield null;
            }
            case "MATCH_START" -> {
                if (!"LOBBY".equals(s.status)) yield "ALREADY_STARTED";
                if (!s.hostId.equals(in.actorId())) yield "NOT_HOST";
                if (s.members.size() < 2) yield "NEED_AT_LEAST_TWO";
                if (!s.mode.equals("身份") && s.members.size() % 2 != 0) yield "TEAM_MODE_NEED_EVEN";
                for (RoomState.MemberSlot m : s.members) {
                    if (!m.ready) yield "NOT_ALL_READY";
                }
                yield null;
            }
            case "PLAY_CARD", "TRUSTEE_ACTION", "PASS_TURN" -> {
                if (!"IN_MATCH".equals(s.status)) yield "NOT_IN_MATCH";
                RoomState.MemberSlot cur = s.memberAtSeat(s.turnSeat);
                if (cur == null || !cur.userId.equals(in.actorId())) yield "NOT_YOUR_TURN";
                if (in.type().equals("PASS_TURN")) yield null;
                if (in.targetSeat() >= s.members.size() || s.memberAtSeat(in.targetSeat()) == null
                        || in.targetSeat() == s.turnSeat) yield "BAD_TARGET_SEAT";
                if (s.memberAtSeat(in.targetSeat()).hp <= 0) yield "TARGET_ELIMINATED";
                if (in.cardId() > 0 && !cur.hand.contains((int) in.cardId())) yield "CARD_NOT_IN_HAND";
                yield null;
            }
            default -> "UNKNOWN_TYPE";
        };
    }
}
