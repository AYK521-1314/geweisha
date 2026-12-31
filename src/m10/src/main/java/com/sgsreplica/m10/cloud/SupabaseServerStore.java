package com.sgsreplica.m10.cloud;

import com.sgsreplica.m10.util.CryptoUtil;
import com.sgsreplica.m10.util.MiniJson;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * 仅 Render 服务端 / Cron / Edge 使用的 PostgREST 持久化（特权密钥只存在服务端环境变量）。
 * 密钥仅在请求头传递，所有错误与脱敏方法均不输出 key。
 */
public final class SupabaseServerStore {
    private final String restBaseUrl;
    private final byte[] serviceKeyBytes; // 保存副本仅用于脱敏替换与请求头派生字符串，toString 不输出
    private final HttpClient http;

    public SupabaseServerStore(String supabaseUrl, String serviceRoleKey) {
        String base = supabaseUrl.replaceAll("/+$", "");
        this.restBaseUrl = base + "/rest/v1";
        this.serviceKeyBytes = serviceRoleKey.getBytes(StandardCharsets.UTF_8);
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public String keySafeLabel() {
        return "service_key_len=" + serviceKeyBytes.length + "(hidden)";
    }

    public String toRedacted(String any) {
        return CryptoUtil.redact(any, new String(serviceKeyBytes, StandardCharsets.UTF_8));
    }

    /** 通过 PostgREST UPSERT 行（Prefer: resolution=merge-duplicates），成功返回 true。 */
    public boolean upsert(String table, List<Map<String, Object>> rows, String onConflictColumn) {
        if (!table.matches("[a-z_]+") || (onConflictColumn != null && !onConflictColumn.matches("[a-z_,]*"))
                || rows == null || rows.isEmpty()) {
            return false;
        }
        try {
            String path = table + (onConflictColumn == null || onConflictColumn.isBlank() ? "" : "?on_conflict="
                    + onConflictColumn);
            HttpRequest req = HttpRequest.newBuilder(URI.create(restBaseUrl + "/" + path))
                    .timeout(Duration.ofSeconds(20))
                    .header("apikey", new String(serviceKeyBytes, StandardCharsets.UTF_8))
                    .header("Authorization", "Bearer " + new String(serviceKeyBytes, StandardCharsets.UTF_8))
                    .header("Content-Type", "application/json")
                    .header("Prefer", "resolution=merge-duplicates")
                    .POST(HttpRequest.BodyPublishers.ofString(MiniJson.stringify(rows), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            return res.statusCode() >= 200 && res.statusCode() < 300;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean insertIntentLog(String roomCode, long seq, String actorId, String intentJson) {
        Object payload = MiniJson.parse(intentJson); // jsonb 列传 JSON 对象而非二次转义字符串
        return upsert("match_logs", List.of(Map.of("room_code", roomCode, "seq", seq,
                "actor_id", actorId, "intent_json", payload)), null);
    }
}
