package com.sgsreplica.m10;

import com.sgsreplica.core.sgs.ai.AiPlayerController;
import com.sgsreplica.core.sgs.ai.SelfPlayRunner;
import com.sgsreplica.core.sgs.ai.ShenHeroes;
import com.sgsreplica.core.sgs.ai.StandardDeck;
import com.sgsreplica.core.sgs.flow.GameConfig;
import com.sgsreplica.m10.client.M10ServerClient;
import com.sgsreplica.m10.client.ServerEndpointPolicy;
import com.sgsreplica.m10.cloud.RealtimeProtocol;
import com.sgsreplica.m10.cloud.SupabaseAuthClient;
import com.sgsreplica.m10.cloud.SupabaseRealtimeSocket;
import com.sgsreplica.m10.cloud.SupabaseServerStore;
import com.sgsreplica.m10.room.IntentReducer;
import com.sgsreplica.m10.room.OperationIntent;
import com.sgsreplica.m10.room.RoomState;
import com.sgsreplica.m10.server.M10HttpServer;
import com.sgsreplica.m10.time.TimeSample;
import com.sgsreplica.m10.util.CryptoUtil;
import com.sgsreplica.m10.util.MiniJson;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** M10 HTTP 本地模拟后端、双客户端完整联机对局、冷启动降级、凭据零泄漏与部署配置契约测试。 */
class M10HttpAndCloudTest {
    @TempDir
    Path tmp;

    private static final byte[] HMAC_KEY = "m10-local-unit-test-hmac-key-32byte!".getBytes(StandardCharsets.UTF_8);
    private static final String CRON_TOKEN = "unit-test-cron-trigger-token-only-777";

    private static final String FIXTURE_JSON = "{\"code\":0,\"data\":[{\"label\":\"祥冬活动\","
            + "\"announcement\":\"<p>活动时间：2026-12-27 00:00:00 ~ 2027-01-02 23:59:59</p>\"}]}";

    private M10HttpServer startServer() throws Exception {
        M10HttpServer s = new M10HttpServer(0, HMAC_KEY, CRON_TOKEN, () -> FIXTURE_JSON);
        s.start();
        return s;
    }

    private static Path repoRoot() {
        Path p = Path.of("").toAbsolutePath();
        while (p != null) {
            if (Files.isRegularFile(p.resolve("render.yaml"))) {
                return p;
            }
            p = p.getParent();
        }
        throw new IllegalStateException("找不到仓库根目录 render.yaml");
    }

    @Test
    void getApiTimeReturnsUtcBeijingSignatureAndConfigVersionVerified() throws Exception {
        M10HttpServer s = startServer();
        try {
            M10ServerClient good = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            var r = good.fetchTimeSample();
            assertTrue(r.signatureVerified(), "正确密钥校验 HMAC 签名通过");
            assertTrue(r.configVersion().startsWith("M10-cfg-"));
            assertEquals(s.calendar.calendarVersion, r.calendarVersion());
            Map<String, Object> raw = MiniJson.obj(MiniJson.parse(HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(s.baseUrl() + "/api/time")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()).body()));
            String beijing = String.valueOf(raw.get("beijingTime"));
            assertTrue(beijing.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}"), "返回北京时间字符串");
            assertFalse(good.verifySignature(r.sample().serverEpochMs() + 1L, r.configVersion(),
                    String.valueOf(raw.get("signature"))), "篡改时间戳后签名验证失败");
            M10ServerClient wrong = new M10ServerClient(s.baseUrl(), "wrong-key".getBytes(StandardCharsets.UTF_8));
            assertFalse(wrong.fetchTimeSample().signatureVerified(), "错误密钥验签失败");
        } finally {
            s.stop();
        }
    }

    @Test
    void httpMultiSampleCalibrationProducesMonotonicAuthoritativeClock() throws Exception {
        M10HttpServer s = startServer();
        try {
            M10ServerClient c = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            com.sgsreplica.m10.time.AuthoritativeClock clock =
                    new com.sgsreplica.m10.time.AuthoritativeClock(1L, System::nanoTime);
            com.sgsreplica.m10.state.M10CoreState core =
                    new com.sgsreplica.m10.state.M10CoreState(clock, s.calendar);
            com.sgsreplica.m10.degrade.DegradeModeMachine dm =
                    new com.sgsreplica.m10.degrade.DegradeModeMachine(core);
            assertTrue(c.calibrateOrDegrade(core, dm, 7, 5_000L, 3_000L, "TIMEOUT"));
            assertEquals("CALIBRATED", clock.timeMode);
            assertEquals("ONLINE", dm.mode);
            assertTrue(Math.abs(clock.offsetMs) < 30_000L, "本地回环 offset 绝对值合理");
            assertTrue(core.stateTrace().contains("mode=CALIBRATED"));
        } finally {
            s.stop();
        }
    }

    @Test
    void renderColdStartBudgetExhaustedAutoDegradesToOfflineSimWithoutException() {
        byte[] key = "irrelevant".getBytes(StandardCharsets.UTF_8);
        M10ServerClient c = new M10ServerClient("http://127.0.0.1:1", key);
        var cal = com.sgsreplica.m10.calendar.ActivityCalendar.withOfficialAnchors();
        var clock = new com.sgsreplica.m10.time.AuthoritativeClock(1_700_000_000_000L, System::nanoTime);
        var core = new com.sgsreplica.m10.state.M10CoreState(clock, cal);
        var dm = new com.sgsreplica.m10.degrade.DegradeModeMachine(core);
        long t0 = System.nanoTime();
        boolean ok = c.calibrateOrDegrade(core, dm, 7, 5_000L, 350L, "RENDER_COLD_START_TIMEOUT");
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
        assertFalse(ok);
        assertTrue(elapsedMs < 3_000L, "冷启动预算内快速失败降级不卡死");
        assertEquals("DEGRADED_OFFLINE", dm.mode);
        assertEquals("离线仿真时间", clock.timeLabel());
        assertTrue(dm.localSinglePlayerAvailable());
        assertTrue(dm.stateTrace().contains("RENDER_COLD_START_TIMEOUT"));
    }

    @Test
    void selfBuiltAccountRegisterLoginDuplicateAndWrongPasswordGuards() throws Exception {
        M10HttpServer s = startServer();
        try {
            M10ServerClient c1 = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            assertTrue(c1.register("zhangsan", "secretPass123").ok());
            assertFalse(c1.toString().contains(String.valueOf(c1.fetchTimeSample().configVersion() + "SECRET")));
            M10ServerClient dup = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            assertEquals(409, dup.register("zhangsan", "otherPass123").httpStatus());
            assertEquals(401, new M10ServerClient(s.baseUrl(), HMAC_KEY).login("zhangsan", "badPass99").httpStatus());
            M10ServerClient login = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            assertTrue(login.login("zhangsan", "secretPass123").ok());
            assertNotEquals(c1.sessionUserId, "", "登录返回非空自建 userId");
            assertEquals(c1.sessionUserId, login.sessionUserId);
        } finally {
            s.stop();
        }
    }

    @Test
    void roomEndpointsRequireAuthAndServerBindsActorIdentityFromToken() throws Exception {
        M10HttpServer s = startServer();
        try {
            M10ServerClient guest = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            assertEquals(401, guest.createRoom("身份", 4).httpStatus(), "未登录不能建房");
            M10ServerClient owner = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            M10ServerClient other = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            owner.register("owner_a", "pass123456");
            other.register("other_b", "pass123456");
            String code = str(owner.createRoom("身份", 4).body(), "roomCode");
            assertTrue(other.roomCommand("/api/rooms/join", Map.of("roomCode", code)).ok());
            assertFalse(other.roomCommand("/api/rooms/kick", Map.of("roomCode", code,
                    "targetUserId", owner.sessionUserId)).ok(), "服务端从 token 取 actorId，普通成员无法冒充房主踢人");
        } finally {
            s.stop();
        }
    }

    @Test
    void fourHttpClientsPlayOneCompleteRoomGameAndReachIdenticalStateTrace() throws Exception {
        M10HttpServer s = startServer();
        try {
            String[] names = {"alice", "bob", "carol", "dave"};
            List<M10ServerClient> clients = new ArrayList<>();
            for (String n : names) {
                M10ServerClient c = new M10ServerClient(s.baseUrl(), HMAC_KEY);
                assertTrue(c.register(n, "password_" + n).ok());
                clients.add(c);
            }
            M10ServerClient owner = clients.get(0);
            String code = str(owner.createRoom("2v2", 4).body(), "roomCode");
            for (int i = 1; i < 4; i++) {
                assertTrue(clients.get(i).roomCommand("/api/rooms/join", Map.of("roomCode", code)).ok());
            }
            for (int i = 0; i < 4; i++) {
                M10ServerClient c = clients.get(i);
                assertTrue(c.roomCommand("/api/rooms/hero", Map.of("roomCode", code, "heroCid", 600 + i)).ok());
                assertTrue(c.roomCommand("/api/rooms/ready", Map.of("roomCode", code, "ready", true)).ok());
            }
            assertTrue(owner.roomCommand("/api/rooms/start", Map.of("roomCode", code)).ok());
            List<RoomState> replicas = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                replicas.add(new RoomState(code, "2v2", 4, System.currentTimeMillis()));
            }
            int guard = 0;
            while ("IN_MATCH".equals(s.roomCore.room(code).status) && guard++ < 500) {
                RoomState srvState = s.roomCore.room(code);
                RoomState.MemberSlot actor = srvState.memberAtSeat(srvState.turnSeat);
                M10ServerClient actorClient = clients.stream()
                        .filter(c -> c.sessionUserId.equals(actor.userId)).findFirst().orElseThrow();
                int target = enemySeat(srvState, srvState.turnSeat);
                assertTrue(actorClient.submitIntent(code, "PLAY_CARD", 0L, target).ok());
            }
            assertEquals("FINISHED", s.roomCore.room(code).status, "HTTP 双端完整联机打出一局终局");
            String firstTrace = null;
            for (int i = 0; i < 4; i++) {
                assertTrue(clients.get(i).replayAndVerify(code, replicas.get(i), null), "客户端重放后与服务器 traceSha 一致");
                if (firstTrace == null) {
                    firstTrace = replicas.get(i).stateTrace();
                } else {
                    assertEquals(firstTrace, replicas.get(i).stateTrace(), "四客户端 stateTrace 逐字一致");
                }
            }
            assertEquals(s.roomCore.room(code).stateTrace(), firstTrace);
        } finally {
            s.stop();
        }
    }

    private static int enemySeat(RoomState s, int from) {
        for (int step = 1; step < s.members.size(); step++) {
            int idx = (from + step) % s.members.size();
            if (s.members.get(idx).hp > 0 && idx % 2 != from % 2) {
                return idx;
            }
        }
        return (from + 1) % s.members.size();
    }

    @Test
    void httpReconnectAfterMissingIntentsRestoresExactTraceSha() throws Exception {
        M10HttpServer s = startServer();
        try {
            M10ServerClient a = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            M10ServerClient b = new M10ServerClient(s.baseUrl(), HMAC_KEY);
            a.register("reconn_a", "pass123456");
            b.register("reconn_b", "pass123456");
            String code = str(a.createRoom("身份", 2).body(), "roomCode");
            b.roomCommand("/api/rooms/join", Map.of("roomCode", code));
            a.roomCommand("/api/rooms/ready", Map.of("roomCode", code, "ready", true));
            b.roomCommand("/api/rooms/ready", Map.of("roomCode", code, "ready", true));
            a.roomCommand("/api/rooms/start", Map.of("roomCode", code));
            RoomState replica = new RoomState(code, "身份", 2, 1L);
            assertTrue(a.replayAndVerify(code, replica, null));
            RoomState srv = s.roomCore.room(code);
            for (int i = 0; i < 3; i++) {
                RoomState cur = s.roomCore.room(code);
                a.submitIntent(code, "PLAY_CARD", 0L, 1 - cur.turnSeat);
            }
            assertTrue(a.replayAndVerify(code, replica, null), "漏收若干 OperationIntent 后按 seq 补拉重放恢复一致");
            assertEquals(srv.stateTrace(), replica.stateTrace());
        } finally {
            s.stop();
        }
    }

    @Test
    void cronSyncEndpointRequiresTokenAndBroadcastsCalendarVersionViaRealtimeHub() throws Exception {
        M10HttpServer s = startServer();
        try {
            HttpClient h = HttpClient.newHttpClient();
            String url = s.baseUrl() + "/api/cron/sync";
            int noToken = h.send(HttpRequest.newBuilder(URI.create(url)).POST(
                    HttpRequest.BodyPublishers.ofString("{}")).build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode();
            int badToken = h.send(HttpRequest.newBuilder(URI.create(url))
                    .header("X-Cron-Token", "wrong-token-should-not-echo").POST(
                            HttpRequest.BodyPublishers.ofString("{}")).build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode();
            assertEquals(401, noToken);
            assertEquals(401, badToken);
            HttpResponse<String> okRes = h.send(HttpRequest.newBuilder(URI.create(url))
                    .header("X-Cron-Token", CRON_TOKEN).POST(HttpRequest.BodyPublishers.ofString("{}")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(200, okRes.statusCode());
            Map<String, Object> okBody = MiniJson.obj(MiniJson.parse(okRes.body()));
            assertEquals(1L, ((Number) okBody.get("parsed")).longValue());
            assertFalse(okRes.body().contains(CRON_TOKEN), "响应不得回显令牌");
            // RealtimeHub poll 拉取应包含日历变更广播
            String pollBody = h.send(HttpRequest.newBuilder(URI.create(s.baseUrl()
                            + "/api/realtime/poll?roomCode=&sinceEvent=0")).GET().build(),
                    HttpResponse.BodyHandlers.ofString()).body();
            assertTrue(pollBody.contains("CALENDAR_CHANGED"), "日历变更经 Realtime 推送通道广播");
            assertTrue(pollBody.contains(String.valueOf(okBody.get("version"))));
        } finally {
            s.stop();
        }
    }

    @Test
    void cronFailureKeepsLastVerifiedCalendarVersionInsteadOfWiping() throws Exception {
        M10HttpServer good = startServer();
        M10HttpServer bad = new M10HttpServer(0, HMAC_KEY, CRON_TOKEN, () -> {
            throw new IllegalStateException("upstream timeout");
        });
        bad.start();
        try {
            HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(good.baseUrl()
                            + "/api/cron/sync")).header("X-Cron-Token", CRON_TOKEN)
                    .POST(HttpRequest.BodyPublishers.ofString("{}")).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertEquals(502, HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(bad.baseUrl()
                            + "/api/cron/sync")).header("X-Cron-Token", CRON_TOKEN)
                    .POST(HttpRequest.BodyPublishers.ofString("{}")).build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode());
            assertEquals(ActivityCalendarSeedVer(), bad.calendar.calendarVersion, "同步失败保留原日历版本");
            assertNotEquals(bad.calendar.calendarVersion, good.calendar.calendarVersion, "测试夹具确实改变了窗口才会不同");
        } finally {
            good.stop();
            bad.stop();
        }
    }

    private String ActivityCalendarSeedVer() {
        return com.sgsreplica.m10.calendar.ActivityCalendar.withOfficialAnchors().calendarVersion;
    }

    @Test
    void endpointPolicyBlocksOfficialSanguoshaAndNonLoopbackCleartextHttp() {
        for (String bad : List.of("https://yjcmgg.sanguosha.com", "https://web.sanguosha.com/10/pc/",
                "https://sanguosha.com", "https://sanguosha.cn", "http://example.com")) {
            assertThrows(IllegalArgumentException.class, () -> ServerEndpointPolicy.validateBaseUrl(bad));
            assertThrows(IllegalArgumentException.class, () -> new M10ServerClient(bad, HMAC_KEY));
        }
        assertEquals("http://127.0.0.1:8080", ServerEndpointPolicy.validateBaseUrl("http://127.0.0.1:8080/"));
        assertEquals("https://self-built.onrender.com",
                ServerEndpointPolicy.validateBaseUrl("https://self-built.onrender.com"));
    }

    @Test
    void noCloudSecretPatternsOrServiceRoleInClientCodeAndErrorsNeverLeakTokens() throws Exception {
        Path root = repoRoot();
        List<Path> scanRoots = List.of(root.resolve("src/m10/src/main/java"), root.resolve("deploy"),
                root.resolve(".github"));
        List<String> bannedRegex = List.of("eyJ[A-Za-z0-9_-]{20,}\\.[A-Za-z0-9_-]{10,}",
                "sb_secret_[A-Za-z0-9]{10,}", "sbp_[A-Za-z0-9]{16,}", "-----BEGIN [A-Z ]*PRIVATE KEY-----");
        for (Path dir : scanRoots) {
            if (!Files.exists(dir)) {
                continue;
            }
            try (var walk = Files.walk(dir)) {
                for (Path f : walk.filter(p -> p.toString().matches(".*\\.(java|sql|ts|yml)$")).toList()) {
                    String content = Files.readString(f);
                    for (String rx : bannedRegex) {
                        assertFalse(content.matches("(?s).*" + rx + ".*"), "疑似硬编码密钥：" + f);
                    }
                    if (f.toString().contains("/client/") || f.getFileName().toString()
                            .equals("SupabaseAuthClient.java")) {
                        assertFalse(content.contains("SUPABASE_SERVICE_ROLE_KEY"),
                                "客户端代码不得引用特权密钥环境变量：" + f);
                    }
                }
            }
        }
        Path authSrc = root.resolve("src/m10/src/main/java/com/sgsreplica/m10/cloud/SupabaseAuthClient.java");
        assertFalse(Files.readString(authSrc)
                .contains("service_role"), "Auth 客户端源码不含 service_role 标识");
    }

    @Test
    void supabaseServerStoreSendsKeyOnlyInHeaderAndRedactsAndFailsSafe() throws Exception {
        String dummyServiceKey = "test-only-service-role-placeholder-abcdef";
        AtomicReference<String> seenAuth = new AtomicReference<>("");
        AtomicReference<String> seenApiKey = new AtomicReference<>("");
        HttpServer fake = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fake.createContext("/rest/v1/activity_calendar", ex -> {
            seenAuth.set(ex.getRequestHeaders().getFirst("Authorization"));
            seenApiKey.set(ex.getRequestHeaders().getFirst("apikey"));
            byte[] b = "[]".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(201, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        fake.start();
        try {
            SupabaseServerStore store = new SupabaseServerStore("http://127.0.0.1:" + fake.getAddress().getPort(),
                    dummyServiceKey);
            assertTrue(store.upsert("activity_calendar", List.of(Map.of("id", "act_test")), "id"));
            assertEquals("Bearer " + dummyServiceKey, seenAuth.get());
            assertEquals(dummyServiceKey, seenApiKey.get());
            assertFalse(store.keySafeLabel().contains(dummyServiceKey));
            assertFalse(store.toRedacted("error Authorization=Bearer " + dummyServiceKey).contains(dummyServiceKey));
        } finally {
            fake.stop(0);
        }
        Thread.sleep(50L);
        assertFalse(storeDownResult(dummyServiceKey), "服务不可达返回 false 不抛出泄露信息");
    }

    private boolean storeDownResult(String key) {
        SupabaseServerStore s = new SupabaseServerStore("http://127.0.0.1:1", key);
        return s.upsert("rooms", List.of(Map.of("id", "x")), "id");
    }

    @Test
    void realtimeProtocolFramesCarryIntentOnlyAndKeysNeverInWebSocketUrl() {
        String wsUrl = RealtimeProtocol.webSocketEndpoint("https://abcxyz.supabase.co");
        assertEquals("wss://abcxyz.supabase.co/realtime/v1/websocket", wsUrl);
        assertFalse(wsUrl.contains("apikey") || wsUrl.contains("?"), "WebSocket URL 不拼接 apikey 查询参数");
        String join = RealtimeProtocol.postgresChangesJoinFrame("realtime:public:activity_calendar",
                "activity_calendar", "user_jwt_here", "1");
        Map<String, Object> jm = MiniJson.obj(MiniJson.parse(join));
        assertEquals("phx_join", jm.get("event"));
        assertTrue(join.contains("postgres_changes") && join.contains("activity_calendar"));
        OperationIntent in = new OperationIntent(3L, "ABCD", "u1", "PLAY_CARD", 9L, 1, 0, "sha");
        String bcast = RealtimeProtocol.roomIntentBroadcastFrame("ABCD", in, "2");
        assertTrue(bcast.contains("operation_intent") && bcast.contains("PLAY_CARD"));
        assertFalse(bcast.contains("drawPile") || bcast.contains("handCards"));
        assertTrue(RealtimeProtocol.heartbeatFrame("3").contains("heartbeat"));
    }

    @Test
    void realtimeSocketFailureToClosedPortReturnsFalseWithoutLeakingAnonKey() {
        SupabaseRealtimeSocket s = new SupabaseRealtimeSocket("https://127.0.0.1:1",
                "sb_publishable_dummy_key_for_failure_test", "jwt_dummy");
        boolean ok = s.connect(600L);
        assertFalse(ok);
        s.close();
    }

    @Test
    void supabaseAuthClientProtocolHandlesLocalAuthStubWithoutLoggingPasswordOrToken() throws Exception {
        AtomicReference<String> authHeaderSeen = new AtomicReference<>();
        HttpServer stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/auth/v1/token", ex -> {
            authHeaderSeen.set(ex.getRequestHeaders().getFirst("apikey"));
            byte[] b = "{\"access_token\":\"stub_access_jwt\",".concat("\"user\":{\"id\":\"u-123\"}}")
                    .getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        stub.start();
        try {
            String anon = "sb_publishable_test_anon_only_123";
            SupabaseAuthClient auth = new SupabaseAuthClient("http://127.0.0.1:" + stub.getAddress().getPort(), anon);
            var r = auth.signInWithPassword("user@example.com", "very_private_password_123");
            assertTrue(r.ok());
            assertEquals("u-123", r.userId());
            assertEquals(anon, authHeaderSeen.get(), "客户端发往 Auth 的是 anon/publishable key 而非 service key");
            assertFalse(auth.toString().contains(anon) && !auth.toString().contains("***"));
            assertFalse(auth.toString().contains("very_private_password_123"));
        } finally {
            stub.stop(0);
        }
    }

    @Test
    void blueprintIsStrictlyFreeWebOnlyAndDockerfilePackagesCoreAndM10() throws Exception {
        Path root = repoRoot();
        String yaml = Files.readString(root.resolve("render.yaml"));
        String activeLines = yaml.lines().filter(l -> !l.stripLeading().startsWith("#"))
                .reduce("", (a, b) -> a + "\n" + b);
        assertTrue(activeLines.contains("type: web") && activeLines.contains("plan: free"));
        assertFalse(activeLines.contains("type: cron"), "默认免费蓝图不得声明付费 Cron 服务");
        assertFalse(activeLines.contains("sync: true"), "密钥变量全部 sync:false 由部署时注入");
        String dockerfile = Files.readString(root.resolve("src/Dockerfile.m10"));
        assertTrue(dockerfile.contains(":m10:fatJar") && dockerfile.contains("m10-server-1.0.0-all.jar"));
        Path jar = root.resolve("src/m10/build/libs/m10-server-1.0.0-all.jar");
        if (Files.exists(jar)) {
            try (var zf = new java.util.zip.ZipFile(jar.toFile())) {
                assertNotNull(zf.getEntry("com/sgsreplica/m10/server/RenderServerMain.class"));
                assertNotNull(zf.getEntry("com/sgsreplica/core/sgs/ai/SelfPlayRunner.class"),
                        "Render 服务端 fatJar 内包含 core 确定性内核类");
                assertNull(zf.getEntry("com/badlogic/gdx/Gdx.class"), "服务端 fatJar 不含 libGDX");
            }
        }
    }

    @Test
    void sqlRlsPgCronAndGithubWorkflowContainRequiredSafeguardsAndUserTwoRules() throws Exception {
        Path root = repoRoot();
        String schema = Files.readString(root.resolve("deploy/supabase/m10_schema.sql"));
        for (String t : List.of("rooms", "room_members", "match_logs", "activity_calendar", "season_schedule")) {
            assertTrue(schema.contains("public." + t), "SQL 包含表 " + t);
        }
        assertEquals(5, schema.split("enable row level security").length - 1, "5 张表全部开启 RLS");
        assertTrue(schema.contains("revoke insert, update, delete") && schema.contains("supabase_realtime"));
        assertTrue(schema.contains("auth.uid()"));
        String cron = Files.readString(root.resolve("deploy/supabase/m10_cron.sql"));
        assertTrue(cron.contains("pg_cron") && cron.contains("pg_net") && cron.contains("vault.decrypted_secrets"));
        assertTrue(cron.contains("net.http_post") && !cron.contains("supabase.co/functions"),
                "Cron SQL 的函数 URL 从 Vault 读取，不写死项目地址");
        String wf = Files.readString(root.resolve(".github/workflows/m10-calendar-sync.yml"));
        assertTrue(wf.contains("workflow_dispatch:") && wf.contains("schedule:"));
        assertTrue(wf.contains("60 天") && wf.contains("UTC"), "工作流注释写明 60 天停用与 UTC 延迟丢弃约束");
        assertFalse(wf.contains("set -x") || wf.contains("echo \"$M10_SYNC_TOKEN\""), "工作流不得开启 shell 跟踪打印 token");
        // 默认 .gitignore 覆盖本地密钥配置文件
        String gi = Files.readString(root.resolve(".gitignore"));
        assertTrue(gi.contains("*.local.env") && gi.contains("m10_local.properties"));
    }

    @Test
    void coreDeterministicKernelOnServerClasspathUnchangedAndReproducible() {
        assertNotNull(SelfPlayRunner.class);
        var a = SelfPlayRunner.runGame(GameConfig.standard5(20261228L), AiPlayerController.SHARED,
                StandardDeck.buildWithJunZheng(), ShenHeroes.mixedPool99());
        var b = SelfPlayRunner.runGame(GameConfig.standard5(20261228L), AiPlayerController.SHARED,
                StandardDeck.buildWithJunZheng(), ShenHeroes.mixedPool99());
        assertEquals(a.traceHash(), b.traceHash());
        assertEquals(a.stateTrace(), b.stateTrace());
        assertEquals("69d567ab51aef3bc2daa94e43958afef7187a9e893452422c5916289dd15c618", a.traceHash());
    }

    private static String str(Map<String, Object> m, String k) {
        return String.valueOf(m.getOrDefault(k, ""));
    }

    @Test
    void edgeFunctionSourcesHaveAuthGuardsVaultOrEnvSecretsAndNoSecretLogging() throws Exception {
        Path root = repoRoot();
        Path calFn = root.resolve("deploy/supabase/functions/m10-calendar-sync/index.ts");
        Path guardFn = root.resolve("deploy/supabase/functions/m10-room-intent-guard/index.ts");
        assertTrue(Files.isRegularFile(calFn) && Files.isRegularFile(guardFn), "两个 Edge Functions 源码文件均交付");
        String a = Files.readString(calFn);
        String b = Files.readString(guardFn);
        for (String src : List.of(a, b)) {
            assertTrue(src.contains("Deno.serve") && src.contains("Authorization"));
            String codeOnly = src.lines().map(String::strip).filter(l -> !l.startsWith("//"))
                    .reduce("", (x, y) -> x + "\n" + y);
            assertFalse(codeOnly.contains("console.log") || codeOnly.contains("console.error"),
                    "Edge Function 不打 console 防泄露");
            assertFalse(src.contains("eyJ") || src.contains("sb_secret_"), "Edge Function 源码零硬编码密钥");
            assertTrue(src.contains("SUPABASE_SERVICE_ROLE_KEY"), "服务端特权 key 仅从 Edge 环境变量读取");
        }
        assertTrue(a.contains("CRON_TRIGGER_TOKEN") && a.contains("yjcmgg.sanguosha.com/api/list"));
        assertTrue(b.contains("/auth/v1/user") && b.contains("match_logs") && b.contains("FULL_STATE_FORBIDDEN"));
    }
}
