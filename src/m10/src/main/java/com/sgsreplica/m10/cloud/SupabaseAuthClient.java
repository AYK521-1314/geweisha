package com.sgsreplica.m10.cloud;

import com.sgsreplica.m10.client.ServerEndpointPolicy;
import com.sgsreplica.m10.util.CryptoUtil;
import com.sgsreplica.m10.util.MiniJson;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.TreeMap;

/** Supabase Auth 客户端适配：仅使用 URL + 公开 publishable/anon key（RLS 保护），绝不使用服务端特权密钥。 */
public final class SupabaseAuthClient {
    public record AuthResult(boolean ok, String userId, String accessToken, String safeError) {}

    private final String supabaseUrl;
    private final String anonKey;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public SupabaseAuthClient(String supabaseUrl, String anonKey) {
        this.supabaseUrl = ServerEndpointPolicy.validateBaseUrl(supabaseUrl);
        this.anonKey = anonKey;
    }

    public AuthResult signUp(String email, String password) {
        return post("/auth/v1/signup", Map.of("email", email, "password", password));
    }

    public AuthResult signInWithPassword(String email, String password) {
        return post("/auth/v1/token?grant_type=password", Map.of("email", email, "password", password));
    }

    private AuthResult post(String path, Map<String, String> body) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(supabaseUrl + path))
                    .timeout(Duration.ofSeconds(15)).header("apikey", anonKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(MiniJson.stringify(body), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() >= 300) {
                return new AuthResult(false, "", "", "HTTP_" + res.statusCode()); // 不回显响应体防泄露 token
            }
            Map<String, Object> m = MiniJson.obj(MiniJson.parse(res.body()));
            Map<String, Object> user = MiniJson.obj(m.get("user"));
            String userId = String.valueOf(user.getOrDefault("id", m.getOrDefault("id", "")));
            String token = String.valueOf(m.getOrDefault("access_token", ""));
            return new AuthResult(true, userId, token, "");
        } catch (Exception e) {
            return new AuthResult(false, "", "", "AUTH_NETWORK_UNAVAILABLE");
        }
    }

    @Override
    public String toString() {
        return "SupabaseAuthClient{url=" + supabaseUrl + ",anon=" + CryptoUtil.redact(anonKey, anonKey) + "}";
    }
}
