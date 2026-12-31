package com.sgsreplica.m10.client;

import com.sgsreplica.m10.calendar.ActivityCalendar;
import com.sgsreplica.m10.room.OperationIntent;
import com.sgsreplica.m10.state.M10CoreState;
import com.sgsreplica.m10.degrade.DegradeModeMachine;
import com.sgsreplica.m10.time.TimeSample;
import com.sgsreplica.m10.util.CryptoUtil;
import com.sgsreplica.m10.util.MiniJson;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.LongSupplier;

/** M10 客户端连接自建 Render / 本地模拟后端 SDK（只持会话 token 于内存，日志与 toString 不含 token）。 */
public final class M10ServerClient {
    public record TimeFetchResult(TimeSample sample, boolean signatureVerified,
                                  String configVersion, String calendarVersion) {}

    public record CallResult(boolean ok, int httpStatus, Map<String, Object> body, String errorCode) {}

    public record RoomLogBatch(long lastSeq, String traceSha256, List<OperationIntent> intents) {}

    public final String baseUrl;
    private final HttpClient http;
    private final byte[] expectedHmacKey;
    private final LongSupplier wallMs;
    private final LongSupplier monoNs;
    private final Duration defaultTimeout;
    private String sessionToken = "";
    public String sessionUserId = "";

    public M10ServerClient(String baseUrl, byte[] expectedHmacKey) {
        this(baseUrl, expectedHmacKey, System::currentTimeMillis, System::nanoTime, 20L);
    }

    public M10ServerClient(String baseUrl, byte[] expectedHmacKey, LongSupplier wallMs,
                           LongSupplier monoNs, long timeoutSeconds) {
        this.baseUrl = ServerEndpointPolicy.validateBaseUrl(baseUrl);
        this.expectedHmacKey = expectedHmacKey;
        this.wallMs = wallMs;
        this.monoNs = monoNs;
        this.defaultTimeout = Duration.ofSeconds(Math.max(1L, timeoutSeconds));
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(Math.min(15L,
                Math.max(1L, timeoutSeconds)))).build();
    }

    public String sessionTokenForDiagnostics() {
        return sessionToken.isEmpty() ? "EMPTY" : "SET(len=" + sessionToken.length() + ")";
    }

    @Override
    public String toString() {
        return "M10ServerClient{base=" + baseUrl + ",session=" + sessionTokenForDiagnostics() + "}";
    }

    public CallResult health(long timeoutMs) {
        return call("GET", "/api/health", null, false, Map.of(), timeoutMs);
    }

    public TimeFetchResult fetchTimeSample() {
        long t0 = wallMs.getAsLong();
        CallResult r = call("GET", "/api/time", null, false, Map.of(), 10_000L);
        long t1 = wallMs.getAsLong();
        if (!r.ok()) {
            throw new IllegalStateException("TIME_ENDPOINT_UNAVAILABLE");
        }
        Map<String, Object> b = r.body();
        long serverNow = num(b.get("utcEpochMs"));
        String ver = str(b, "configVersion");
        boolean sigOk = verifySignature(serverNow, ver, str(b, "signature"));
        return new TimeFetchResult(new TimeSample(t0, t1, serverNow, monoNs.getAsLong()),
                sigOk, ver, str(b, "calendarVersion"));
    }

    public boolean verifySignature(long serverNow, String configVersion, String signature) {
        if (expectedHmacKey == null || expectedHmacKey.length == 0) {
            return false;
        }
        return CryptoUtil.constantTimeEquals(CryptoUtil.hmacSha256Hex(expectedHmacKey,
                serverNow + "|" + configVersion), signature);
    }

    /** 多采样校准；失败（含 Render 冷启动超预算）自动驱动离线降级，不抛出破坏单机流程。 */
    public boolean calibrateOrDegrade(M10CoreState core, DegradeModeMachine dm, int sampleCount,
                                      long maxRttMs, long coldStartBudgetMs, String safeErrorCategory) {
        long deadline = System.nanoTime() + Math.max(1L, coldStartBudgetMs) * 1_000_000L;
        boolean warm = false;
        while (System.nanoTime() < deadline) {
            if (health(Math.min(10_000L, Math.max(500L, coldStartBudgetMs))).ok()) {
                warm = true;
                break;
            }
            try {
                Thread.sleep(Math.min(1_000L, Math.max(50L, coldStartBudgetMs / 4)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (!warm) {
            dm.onCloudUnavailable(safeErrorCategory, core.clock.nowEpochMs());
            return false;
        }
        List<TimeSample> samples = new ArrayList<>();
        try {
            for (int i = 0; i < sampleCount; i++) {
                TimeFetchResult r = fetchTimeSample();
                samples.add(r.sample());
            }
            return dm.onCloudTimeCalibrated(samples, maxRttMs);
        } catch (RuntimeException e) {
            dm.onCloudUnavailable(safeErrorCategory, core.clock.nowEpochMs());
            return false;
        }
    }

    public CallResult register(String username, String password) {
        Map<String, Object> b = new TreeMap<>();
        b.put("username", username);
        b.put("password", password);
        CallResult r = call("POST", "/api/auth/register", b, false, Map.of(), 15_000L);
        captureSession(r);
        return r;
    }

    public CallResult login(String username, String password) {
        Map<String, Object> b = new TreeMap<>();
        b.put("username", username);
        b.put("password", password);
        CallResult r = call("POST", "/api/auth/login", b, false, Map.of(), 15_000L);
        captureSession(r);
        return r;
    }

    private void captureSession(CallResult r) {
        if (r.ok() && r.body().get("token") instanceof String t && !t.isBlank()) {
            this.sessionToken = t;
            this.sessionUserId = str(r.body(), "userId");
        }
    }

    public CallResult createRoom(String mode, int maxPlayers) {
        Map<String, Object> b = new TreeMap<>();
        b.put("mode", mode);
        b.put("maxPlayers", maxPlayers);
        return call("POST", "/api/rooms/create", b, true, Map.of(), 15_000L);
    }

    public CallResult roomCommand(String path, Map<String, Object> body) {
        return call("POST", path, body, true, Map.of(), 15_000L);
    }

    public CallResult submitIntent(String roomCode, String type, long cardId, int targetSeat) {
        Map<String, Object> b = new TreeMap<>();
        b.put("roomCode", roomCode);
        b.put("type", type);
        b.put("cardId", cardId);
        b.put("targetSeat", targetSeat);
        return call("POST", "/api/rooms/intent", b, true, Map.of(), 15_000L);
    }

    public RoomLogBatch pullRoomLog(String roomCode, long sinceSeq) {
        CallResult r = call("GET", "/api/rooms/log?roomCode=" + roomCode + "&since=" + sinceSeq,
                null, true, Map.of(), 15_000L);
        if (!r.ok()) {
            throw new IllegalStateException("PULL_LOG_FAILED_" + r.errorCode());
        }
        List<OperationIntent> list = new ArrayList<>();
        Object raw = r.body().get("intents");
        if (raw instanceof List<?> l) {
            for (Object o : l) {
                list.add(OperationIntent.fromJson(String.valueOf(o)));
            }
        }
        return new RoomLogBatch(num(r.body().get("lastSeq")), str(r.body(), "traceSha256"), list);
    }

    /** 断线重连：拉取 sinceSeq 之后的 OperationIntent 逐条重放，再与服务端 stateTrace SHA-256 比对。 */
    public boolean replayAndVerify(String roomCode, com.sgsreplica.m10.room.RoomState replica,
                                   M10CoreState timeCore) {
        RoomLogBatch batch = pullRoomLog(roomCode, replica.lastSeq);
        for (OperationIntent in : batch.intents()) {
            if (!com.sgsreplica.m10.room.IntentReducer.apply(replica, in)) {
                return false;
            }
        }
        String localHash = CryptoUtil.sha256Hex(replica.stateTrace());
        return localHash.equals(batch.traceSha256()) && batch.lastSeq() == replica.lastSeq;
    }

    public Map<String, Object> fetchCalendarRaw() {
        return call("GET", "/api/calendar", null, false, Map.of(), 15_000L).body();
    }

    public void applyCalendarFromServer(ActivityCalendar target) {
        Map<String, Object> raw = fetchCalendarRaw();
        if (raw.get("windows") instanceof List<?> ws) {
            for (Object o : ws) {
                Map<String, Object> m = MiniJson.obj(o);
                target.putWindow(new com.sgsreplica.m10.calendar.ActivityWindow(str(m, "id"), str(m, "title"),
                        num(m.get("st")), num(m.get("en")), str(m, "ds"), str(m, "de"), str(m, "url"), str(m, "date")));
            }
        }
        target.calendarVersion = str(raw, "version");
    }

    private CallResult call(String method, String path, Map<String, Object> body, boolean withAuth,
                            Map<String, String> extraHeaders, long timeoutMs) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofMillis(Math.max(200L, timeoutMs)))
                    .header("Content-Type", "application/json; charset=utf-8");
            if (withAuth && !sessionToken.isEmpty()) {
                b.header("Authorization", "Bearer " + sessionToken);
            }
            for (var e : extraHeaders.entrySet()) {
                b.header(e.getKey(), e.getValue());
            }
            if ("POST".equals(method)) {
                String payload = MiniJson.stringify(body == null ? Map.of() : body);
                b.POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8));
            } else {
                b.GET();
            }
            HttpResponse<String> res = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, Object> map = MiniJson.obj(MiniJson.parse(res.body()));
            boolean ok = res.statusCode() == 200 && Boolean.TRUE.equals(map.get("ok"));
            String err = String.valueOf(map.getOrDefault("error", ok ? "" : "HTTP_" + res.statusCode()));
            return new CallResult(ok, res.statusCode(), map, err);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CallResult(false, -2, Map.of(), "INTERRUPTED");
        } catch (Exception e) {
            return new CallResult(false, -1, Map.of(), "CONNECT_OR_TIMEOUT");
        }
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    private static String str(Map<String, Object> m, String k) {
        return String.valueOf(m.getOrDefault(k, ""));
    }
}
