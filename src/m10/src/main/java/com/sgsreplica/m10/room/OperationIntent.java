package com.sgsreplica.m10.room;

import com.sgsreplica.m10.util.MiniJson;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** M10-2/3 联机唯一同步载荷 OperationIntent（只传动作意图，严禁携带全量手牌/牌堆状态）。 */
public record OperationIntent(long seq, String roomCode, String actorId, String type,
                              long cardId, int targetSeat, int heroCid, String payload) {
    public static final Set<String> TYPES = Set.of("JOIN", "LEAVE", "KICK", "READY", "SELECT_HERO",
            "SET_TRUSTEE", "MATCH_START", "PLAY_CARD", "PASS_TURN", "TRUSTEE_ACTION");

    public boolean isStructurallyValid() {
        return seq >= 1L && roomCode != null && roomCode.matches("[A-Z0-9]{4,10}")
                && actorId != null && !actorId.isBlank() && actorId.length() <= 64
                && type != null && TYPES.contains(type) && cardId >= 0L && targetSeat >= -1
                && heroCid >= 0 && payload != null && payload.length() <= 200
                && payload.chars().noneMatch(ch -> ch < 32);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new TreeMap<>();
        m.put("seq", seq);
        m.put("roomCode", roomCode);
        m.put("actorId", actorId);
        m.put("type", type);
        m.put("cardId", cardId);
        m.put("targetSeat", targetSeat);
        m.put("heroCid", heroCid);
        m.put("payload", payload);
        return m;
    }

    public String toJson() {
        return MiniJson.stringify(toMap());
    }

    public static OperationIntent fromMap(Map<String, Object> m) {
        return new OperationIntent(num(m.get("seq")), String.valueOf(m.getOrDefault("roomCode", "")),
                String.valueOf(m.getOrDefault("actorId", "")), String.valueOf(m.getOrDefault("type", "")),
                num(m.get("cardId")), (int) num(m.get("targetSeat")), (int) num(m.get("heroCid")),
                String.valueOf(m.getOrDefault("payload", "")));
    }

    public static OperationIntent fromJson(String json) {
        return fromMap(MiniJson.obj(MiniJson.parse(json)));
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    public OperationIntent withSeq(long newSeq) {
        return new OperationIntent(newSeq, roomCode, actorId, type, cardId, targetSeat, heroCid, payload);
    }

    public String toTrace() {
        return seq + ":" + roomCode + ":" + actorId + ":" + type + ":" + cardId + ":"
                + targetSeat + ":" + heroCid + ":" + payload;
    }
}
