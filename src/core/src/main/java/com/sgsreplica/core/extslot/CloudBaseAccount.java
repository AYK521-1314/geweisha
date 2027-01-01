package com.sgsreplica.core.extslot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * M32：腾讯云 CloudBase 原生 App HTTP API 客户端（纯 JDK，无 Android 依赖）。
 *
 * <p>严格使用已部署环境的官方 HTTP 网关与 PostgreSQL RDB REST 端点：
 * <code>POST /auth/v1/signin</code> 获取 Bearer（仅内存，不落盘），
 * <code>/v1/rdb/rest/{profiles|saves|matches|rooms|room_messages|friends}</code>。
 * 不使用 app.database()，不写入任何 SecretKey。
 */
public final class CloudBaseAccount {
    private CloudBaseAccount() {}

    public static final String API_BASE = "https://relative-catshark-d8d9pidcf8c875.api.tcloudbasegateway.com";
    public static final String ENV_ID = "relative-catshark-d8d9pidcf8c875";
    public static final String WSS_URL = "wss://noname-server-377465-6-1564448086.sh.run.tcloudbase.com/";
    public static final String[] TABLES = new String[] {
        "profiles", "saves", "matches", "rooms", "room_messages", "friends"
    };

    public interface Transport {
        String request(String method, String url, Map<String, String> headers, byte[] body) throws IOException;
    }

    public static boolean isAllowedHost(String host) {
        return (ENV_ID + ".api.tcloudbasegateway.com").equalsIgnoreCase(host);
    }

    public static final class Session {
        public final String uid;
        public final String accessToken;
        public final long expiresAtMs;

        public Session(String uid, String accessToken, long expiresAtMs) {
            this.uid = uid;
            this.accessToken = accessToken;
            this.expiresAtMs = expiresAtMs;
        }

        public String toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("uid", uid);
            // 仅返回布尔状态，不把 Bearer token 暴露给 WebView JS
            m.put("authenticated", accessToken != null && !accessToken.isEmpty());
            m.put("expiresAtMs", expiresAtMs);
            return NetdiskConnector.Json.stringify(m);
        }
    }

    /** 用户名/邮箱 + 密码登录（RLS 以 auth.uid() 与用户 sub 文本比对）。 */
    public static Session signIn(Transport t, String user, String pass) throws IOException {
        if (user == null || user.trim().isEmpty() || pass == null || pass.isEmpty()) {
            throw new IOException("请输入用户名 / 邮箱与密码");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", user.trim());
        body.put("password", pass);
        String raw = t.request("POST", API_BASE + "/auth/v1/signin",
            jsonHeaders(null), NetdiskConnector.Json.stringify(body).getBytes(StandardCharsets.UTF_8));
        Map<String, Object> m = NetdiskConnector.Json.parseObject(raw);
        if (m.containsKey("error") || m.containsKey("error_description")) {
            throw new IOException("登录失败：" + String.valueOf(
                m.containsKey("error_description") ? m.get("error_description") : m.get("error")));
        }
        String token = String.valueOf(m.get("access_token") == null ? "" : m.get("access_token"));
        if (token.isEmpty()) throw new IOException("登录响应缺少 access_token");
        String uid = String.valueOf(m.get("sub") == null ? "" : m.get("sub"));
        long expires = System.currentTimeMillis()
            + Math.max(60, num(m.get("expires_in"), 30 * 86400)) * 1000L;
        return new Session(uid, token, expires);
    }

    public static String get(Transport t, Session s, String table, String query) throws IOException {
        checkTable(table);
        requireSession(s);
        String url = API_BASE + "/v1/rdb/rest/" + table + (query == null || query.isEmpty() ? "" : "?" + query);
        return t.request("GET", url, jsonHeaders(s.accessToken), null);
    }

    public static String upsert(Transport t, Session s, String table, String jsonBody, String prefer) throws IOException {
        checkTable(table);
        requireSession(s);
        Map<String, String> h = jsonHeaders(s.accessToken);
        if (prefer != null && !prefer.isEmpty()) h.put("Prefer", prefer);
        return t.request("POST", API_BASE + "/v1/rdb/rest/" + table, h,
            jsonBody.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, String> jsonHeaders(String token) {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("Accept", "application/json");
        h.put("Content-Type", "application/json");
        if (token != null && !token.isEmpty()) h.put("Authorization", "Bearer " + token);
        return h;
    }

    private static void requireSession(Session s) throws IOException {
        if (s == null || s.accessToken == null || s.accessToken.isEmpty()) {
            throw new IOException("尚未登录 CloudBase");
        }
    }

    private static void checkTable(String table) throws IOException {
        for (String ok : TABLES) {
            if (ok.equals(table)) return;
        }
        throw new IOException("非法数据表名：" + table);
    }

    private static long num(Object o, long def) {
        if (o instanceof Number) return ((Number) o).longValue();
        if (o instanceof String) {
            try { return Long.parseLong(((String) o).trim()); } catch (NumberFormatException ignored) {}
        }
        return def;
    }
}
