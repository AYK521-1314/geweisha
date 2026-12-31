package com.sgsreplica.m10.server;

import com.sgsreplica.m10.cloud.CloudEnv;
import com.sgsreplica.m10.cloud.SupabaseServerStore;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;

/** Render Web Service 主入口：监听 PORT（默认 8080）绑定 0.0.0.0；密钥全部来自环境变量。 */
public final class RenderServerMain {
    private RenderServerMain() {}

    public static void main(String[] args) throws Exception {
        boolean onRender = CloudEnv.has("RENDER") || CloudEnv.has("RENDER_SERVICE_NAME");
        String secret = CloudEnv.optional("M10_TIME_SIGN_SECRET");
        String cronToken = CloudEnv.optional("CRON_TRIGGER_TOKEN");
        if (onRender && (secret.isEmpty() || cronToken.isEmpty())) {
            throw new IllegalStateException("Render 部署必须配置环境变量 M10_TIME_SIGN_SECRET 与 CRON_TRIGGER_TOKEN");
        }
        byte[] key;
        if (!secret.isEmpty()) {
            key = secret.getBytes(StandardCharsets.UTF_8);
        } else {
            key = new byte[32];
            new SecureRandom().nextBytes(key); // 本地开发未配 env 时每次进程随机临时密钥，零硬编码
        }
        M10HttpServer server = new M10HttpServer(portFromEnv(), key, cronToken,
                () -> new OfficialCalendarFeedFetcher().fetchPublicApiJson());
        server.start();

        SupabaseServerStore store = null;
        if (CloudEnv.has("SUPABASE_URL") && CloudEnv.has("SUPABASE_SERVICE_ROLE_KEY")) {
            store = new SupabaseServerStore(CloudEnv.require("SUPABASE_URL"),
                    CloudEnv.require("SUPABASE_SERVICE_ROLE_KEY"));
            server.setPersistenceStore(store);
            syncInitialToSupabase(server, store);
        }
        System.getLogger("RenderServerMain").log(System.Logger.Level.INFO,
                "M10 server listening on port {0}, calendarVersion={1}", server.port(),
                server.calendar.calendarVersion);
        Thread.currentThread().join();
    }

    private static void syncInitialToSupabase(M10HttpServer server, SupabaseServerStore store) {
        try {
            List<Map<String, Object>> rows = server.calendar.windows().stream().map(w -> {
                Map<String, Object> m = new java.util.TreeMap<>();
                m.put("id", w.id());
                m.put("title", w.title());
                m.put("start_epoch_ms", w.startEpochMs());
                m.put("end_epoch_ms", w.endEpochMs());
                m.put("daily_start", w.dailyStart());
                m.put("daily_end", w.dailyEnd());
                m.put("source_url", w.sourceUrl());
                m.put("calendar_version", server.calendar.calendarVersion);
                return m;
            }).toList();
            store.upsert("activity_calendar", rows, "id");
        } catch (RuntimeException ignored) {
            // 云端暂不可用不阻塞本地 HTTP 启动（客户端自动降级）
        }
    }

    static int portFromEnv() {
        String p = CloudEnv.optional("PORT");
        try {
            return p.isEmpty() ? 8_080 : Integer.parseInt(p);
        } catch (NumberFormatException e) {
            return 8_080;
        }
    }
}
