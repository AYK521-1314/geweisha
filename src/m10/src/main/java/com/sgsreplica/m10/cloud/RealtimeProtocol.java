package com.sgsreplica.m10.cloud;

import com.sgsreplica.m10.room.OperationIntent;
import com.sgsreplica.m10.util.MiniJson;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Supabase Realtime Phoenix WebSocket 帧构造器：apikey 不进 URL 查询串，房间帧只含 OperationIntent。 */
public final class RealtimeProtocol {
    private RealtimeProtocol() {}

    public static String webSocketEndpoint(String supabaseUrl) {
        String s = supabaseUrl.replaceAll("/+$", "");
        if (s.startsWith("https://")) {
            return "wss://" + s.substring(8) + "/realtime/v1/websocket";
        }
        if (s.startsWith("http://")) {
            return "ws://" + s.substring(7) + "/realtime/v1/websocket";
        }
        throw new IllegalArgumentException("Supabase URL 协议不支持");
    }

    /** postgres_changes 订阅帧：官方文档三要素 publication + RLS select policy + supabase_realtime 表。 */
    public static String postgresChangesJoinFrame(String topic, String table, String accessToken, String ref) {
        Map<String, Object> cfg = new TreeMap<>();
        cfg.put("postgres_changes", List.of(Map.of("event", "*", "schema", "public", "table", table)));
        cfg.put("broadcast", Map.of("ack", false, "self", false));
        cfg.put("private", true);
        Map<String, Object> payload = new TreeMap<>();
        payload.put("config", cfg);
        payload.put("access_token", accessToken);
        return phoenixFrame(topic, "phx_join", payload, ref);
    }

    /** 房间 OperationIntent 广播帧（只携带 intent JSON 字段）。 */
    public static String roomIntentBroadcastFrame(String roomCode, OperationIntent intent, String ref) {
        Map<String, Object> msg = new TreeMap<>();
        msg.put("type", "broadcast");
        msg.put("event", "operation_intent");
        msg.put("payload", intent.toMap());
        return phoenixFrame("realtime:room:" + roomCode, "broadcast", msg, ref);
    }

    public static String heartbeatFrame(String ref) {
        return phoenixFrame("phoenix", "heartbeat", Map.of(), ref);
    }

    public static String phoenixFrame(String topic, String event, Map<String, Object> payload, String ref) {
        Map<String, Object> m = new TreeMap<>();
        m.put("topic", topic);
        m.put("event", event);
        m.put("payload", payload);
        m.put("ref", ref);
        return MiniJson.stringify(m);
    }
}
