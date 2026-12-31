package com.sgsreplica.m10.server;

import com.sgsreplica.m10.room.OperationIntent;
import com.sgsreplica.m10.util.MiniJson;

import java.util.Map;
import java.util.TreeMap;

/** 房间/日历 Realtime 事件封装：INTENT 类型仅含 OperationIntent JSON，不含手牌或牌堆。 */
public record RoomEvent(long eventSeq, String kind, String roomCode, String intentJson,
                        String calendarVersion, String notice) {
    public Map<String, Object> toMap() {
        Map<String, Object> m = new TreeMap<>();
        m.put("eventSeq", eventSeq);
        m.put("kind", kind);
        m.put("roomCode", roomCode);
        m.put("intentJson", intentJson);
        m.put("calendarVersion", calendarVersion);
        m.put("notice", notice);
        return m;
    }

    public String toJson() {
        return MiniJson.stringify(toMap());
    }

    public static RoomEvent fromMap(Map<String, Object> m) {
        return new RoomEvent(num(m.get("eventSeq")), str(m, "kind"), str(m, "roomCode"),
                str(m, "intentJson"), str(m, "calendarVersion"), str(m, "notice"));
    }

    public OperationIntent intent() {
        return intentJson == null || intentJson.isBlank() ? null : OperationIntent.fromJson(intentJson);
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    private static String str(Map<String, Object> m, String k) {
        return String.valueOf(m.getOrDefault(k, ""));
    }
}
