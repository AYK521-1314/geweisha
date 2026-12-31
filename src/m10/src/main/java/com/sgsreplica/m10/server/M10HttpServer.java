package com.sgsreplica.m10.server;

import com.sgsreplica.m10.calendar.ActivityCalendar;
import com.sgsreplica.m10.cloud.CloudEnv;
import com.sgsreplica.m10.cloud.SupabaseServerStore;
import com.sgsreplica.m10.calendar.ActivityWindow;
import com.sgsreplica.m10.calendar.CalendarSyncer;
import com.sgsreplica.m10.calendar.SeasonStage;
import com.sgsreplica.m10.room.RoomContract;
import com.sgsreplica.m10.room.RoomState;
import com.sgsreplica.m10.time.AuthoritativeClock;
import com.sgsreplica.m10.util.CryptoUtil;
import com.sgsreplica.m10.util.MiniJson;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 本地可运行模拟后端 + Render Web Service 服务端共用 HTTP 实现（JDK 内置 HttpServer）。
 * 房间与奖励时间一律取服务端权威时钟参数，不采信客户端本地墙钟。
 */
public final class M10HttpServer {
    private final HttpServer server;
    private final ExecutorService pool;
    private final byte[] hmacKey;
    private final String cronToken;
    private final Supplier<String> apiJsonSupplier;
    public final ActivityCalendar calendar;
    public final RoomServerCore roomCore;
    public final AuthoritativeClock serverClock;
    private final LongSupplier serverWallMs = System::currentTimeMillis;

    private final Map<String, String[]> usersByName = new TreeMap<>(); // userName -> [salt, hash]
    private final Map<String, String> userIdsByName = new TreeMap<>();
    private final Map<String, String> tokenToUserId = new TreeMap<>();
    private volatile SupabaseServerStore persistStore;

    public M10HttpServer(int port, byte[] hmacKey, String cronToken, Supplier<String> apiJsonSupplier)
            throws IOException {
        this(port, hmacKey, cronToken, apiJsonSupplier, null);
    }

    public M10HttpServer(int port, byte[] hmacKey, String cronToken, Supplier<String> apiJsonSupplier,
                         ActivityCalendar initialCalendar) throws IOException {
        this.hmacKey = hmacKey;
        this.cronToken = cronToken;
        this.apiJsonSupplier = apiJsonSupplier;
        this.calendar = initialCalendar != null ? initialCalendar : ActivityCalendar.withOfficialAnchors();
        this.serverClock = new AuthoritativeClock(serverWallMs.getAsLong(), System::nanoTime);
        this.roomCore = new RoomServerCore(20261229L, new RealtimeHub());
        this.server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
        ThreadPoolExecutor tpe = new ThreadPoolExecutor(2, 24, 30L, java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.LinkedBlockingQueue<>(256), new ThreadPoolExecutor.CallerRunsPolicy());
        tpe.allowCoreThreadTimeOut(true);
        this.pool = tpe;
        server.setExecutor(pool);
        registerRoutes();
    }

    public void setPersistenceStore(SupabaseServerStore store) {
        this.persistStore = store;
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
        pool.shutdownNow();
    }

    public int port() {
        return server.getAddress().getPort();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + port();
    }

    private void registerRoutes() {
        server.createContext("/api/time", ex -> safe(ex, () -> handleTime(ex)));
        server.createContext("/api/health", ex -> safe(ex, () -> handleHealth(ex)));
        server.createContext("/api/auth/register", ex -> safe(ex, () -> handleAuth(ex, true)));
        server.createContext("/api/auth/login", ex -> safe(ex, () -> handleAuth(ex, false)));
        server.createContext("/api/calendar", ex -> safe(ex, () -> handleCalendar(ex)));
        server.createContext("/api/cron/sync", ex -> safe(ex, () -> handleCronSync(ex)));
        server.createContext("/api/rooms/create", ex -> safe(ex, () -> handleRoomCmd(ex, "create")));
        server.createContext("/api/rooms/join", ex -> safe(ex, () -> handleRoomCmd(ex, "join")));
        server.createContext("/api/rooms/leave", ex -> safe(ex, () -> handleRoomCmd(ex, "leave")));
        server.createContext("/api/rooms/kick", ex -> safe(ex, () -> handleRoomCmd(ex, "kick")));
        server.createContext("/api/rooms/ready", ex -> safe(ex, () -> handleRoomCmd(ex, "ready")));
        server.createContext("/api/rooms/hero", ex -> safe(ex, () -> handleRoomCmd(ex, "hero")));
        server.createContext("/api/rooms/trustee", ex -> safe(ex, () -> handleRoomCmd(ex, "trustee")));
        server.createContext("/api/rooms/start", ex -> safe(ex, () -> handleRoomCmd(ex, "start")));
        server.createContext("/api/rooms/intent", ex -> safe(ex, () -> handleRoomCmd(ex, "intent")));
        server.createContext("/api/rooms/log", ex -> safe(ex, () -> handleRoomLog(ex)));
        server.createContext("/api/rooms/state", ex -> safe(ex, () -> handleRoomState(ex)));
        server.createContext("/api/realtime/poll", ex -> safe(ex, () -> handlePoll(ex)));
    }

    private interface CheckedHandler {
        void run() throws Exception;
    }

    private void safe(HttpExchange ex, CheckedHandler h) throws IOException {
        try {
            h.run();
        } catch (Exception e) {
            String msg = CryptoUtil.redact(e.getMessage(), cronToken);
            reply(ex, 500, Map.of("ok", false, "error", "INTERNAL", "detail",
                    msg == null ? "" : msg.substring(0, Math.min(80, msg.length()))));
        } finally {
            ex.close();
        }
    }

    private void handleTime(HttpExchange ex) throws IOException {
        long now = serverWallMs.getAsLong();
        String ver = "M10-cfg-" + calendar.calendarVersion;
        Map<String, Object> m = new TreeMap<>();
        m.put("ok", true);
        m.put("utcEpochMs", now);
        m.put("beijingTime", DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(
                AuthoritativeClock.BEIJING).format(Instant.ofEpochMilli(now)));
        m.put("configVersion", ver);
        m.put("calendarVersion", calendar.calendarVersion);
        m.put("signature", CryptoUtil.hmacSha256Hex(hmacKey, now + "|" + ver));
        reply(ex, 200, m);
    }

    private void handleHealth(HttpExchange ex) throws IOException {
        reply(ex, 200, Map.of("ok", true, "calendarVersion", calendar.calendarVersion,
                "activeRooms", roomCore.countRooms()));
    }

    private void handleAuth(HttpExchange ex, boolean register) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) {
            reply(ex, 405, Map.of("ok", false, "error", "METHOD"));
            return;
        }
        Map<String, Object> b = bodyMap(ex);
        String name = str(b, "username").trim();
        String pwd = str(b, "password");
        if (!name.matches("[A-Za-z0-9_]{3,24}") || pwd.length() < 6) {
            reply(ex, 400, Map.of("ok", false, "error", "BAD_USERNAME_OR_PASSWORD"));
            return;
        }
        if (register) {
            if (usersByName.containsKey(name)) {
                reply(ex, 409, Map.of("ok", false, "error", "USERNAME_EXISTS"));
                return;
            }
            String salt = CryptoUtil.newOpaqueToken().substring(0, 24);
            usersByName.put(name, new String[]{salt, pbkdf2(pwd, salt)});
            userIdsByName.put(name, UUID.randomUUID().toString());
        } else {
            String[] rec = usersByName.get(name);
            if (rec == null || !CryptoUtil.constantTimeEquals(rec[1], pbkdf2(pwd, rec[0]))) {
                reply(ex, 401, Map.of("ok", false, "error", "BAD_CREDENTIALS"));
                return;
            }
        }
        String token = CryptoUtil.newOpaqueToken();
        tokenToUserId.put(token, userIdsByName.get(name));
        reply(ex, 200, Map.of("ok", true, "token", token, "userId", userIdsByName.get(name)));
    }

    private String pbkdf2(String pwd, String salt) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pwd.toCharArray(), salt.getBytes(StandardCharsets.UTF_8), 10_000, 256);
            return HexFormat.of().formatHex(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded());
        } catch (Exception e) {
            throw new IllegalStateException("PBKDF2 不可用");
        }
    }

    private String authUser(HttpExchange ex) {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) {
            return null;
        }
        String token = auth.substring(7);
        String localUid = tokenToUserId.get(token);
        if (localUid != null) {
            return localUid;
        }
        // Supabase Auth JWT：未命中本地会话时用 anon key 到自建 Supabase /auth/v1/user 校验（不回显 token）
        if (CloudEnv.has("SUPABASE_URL") && CloudEnv.has("SUPABASE_ANON_KEY")) {
            try {
                var client = java.net.http.HttpClient.newBuilder()
                        .connectTimeout(java.time.Duration.ofSeconds(6)).build();
                var req = java.net.http.HttpRequest.newBuilder(java.net.URI.create(
                                CloudEnv.require("SUPABASE_URL") + "/auth/v1/user"))
                        .timeout(java.time.Duration.ofSeconds(8))
                        .header("apikey", CloudEnv.require("SUPABASE_ANON_KEY"))
                        .header("Authorization", "Bearer " + token).GET().build();
                var res = client.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 200) {
                    Object id = MiniJson.obj(MiniJson.parse(res.body())).get("id");
                    return id == null ? null : String.valueOf(id);
                }
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    private void handleCalendar(HttpExchange ex) throws IOException {
        reply(ex, 200, calendarMap());
    }

    public Map<String, Object> calendarMap() {
        List<Object> ws = new ArrayList<>();
        for (ActivityWindow w : calendar.windows()) {
            ws.add(Map.of("id", w.id(), "title", w.title(), "st", w.startEpochMs(), "en", w.endEpochMs(),
                    "ds", w.dailyStart(), "de", w.dailyEnd(), "url", w.sourceUrl(), "date", w.sourceDate()));
        }
        List<Object> ss = new ArrayList<>();
        for (SeasonStage s : calendar.stages()) {
            ss.add(Map.of("sid", s.seasonId(), "stage", s.stage(), "st", s.startEpochMs(), "en", s.endEpochMs(),
                    "ds", s.dailyStart(), "de", s.dailyEnd()));
        }
        Map<String, Object> m = new TreeMap<>();
        m.put("ok", true);
        m.put("version", calendar.calendarVersion);
        m.put("windows", ws);
        m.put("seasons", ss);
        m.put("ladClosed", calendar.identityLadderClosedAfterDecSeason);
        m.put("ladBoundary", calendar.identityLadderCloseBoundaryMs);
        return m;
    }

    private void handleCronSync(HttpExchange ex) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) {
            reply(ex, 405, Map.of("ok", false, "error", "METHOD"));
            return;
        }
        String token = ex.getRequestHeaders().getFirst("X-Cron-Token");
        if (cronToken != null && !cronToken.isBlank() && !CryptoUtil.constantTimeEquals(cronToken, token)) {
            reply(ex, 401, Map.of("ok", false, "error", "CRON_TOKEN_INVALID"));
            return;
        }
        try {
            String json = apiJsonSupplier.get();
            CalendarSyncer.SyncReport r = new CalendarSyncer().syncFromApiJson(json, calendar, serverClock);
            roomCore.publishCalendarChanged(r.calendarVersion());
            reply(ex, 200, Map.of("ok", true, "version", r.calendarVersion(), "parsed", r.parsedCount(),
                    "changed", r.versionChanged()));
        } catch (RuntimeException e) {
            // 同步失败时保留上一份已验证日历，不清空不降级正确数据
            reply(ex, 502, Map.of("ok", false, "error", "UPSTREAM_FEED_UNAVAILABLE",
                    "version", calendar.calendarVersion));
        }
    }

    private void handleRoomCmd(HttpExchange ex, String op) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) {
            reply(ex, 405, Map.of("ok", false, "error", "METHOD"));
            return;
        }
        String uid = authUser(ex);
        if (uid == null) {
            reply(ex, 401, Map.of("ok", false, "error", "AUTH_REQUIRED"));
            return;
        }
        Map<String, Object> b = bodyMap(ex);
        String code = str(b, "roomCode");
        boolean ok;
        switch (op) {
            case "create" -> {
                RoomState s = roomCore.createRoom(str(b, "mode"), uid, "u_" + uid.substring(0, 6),
                        (int) num(b, "maxPlayers"), serverWallMs.getAsLong());
                if (s == null) {
                    reply(ex, 400, Map.of("ok", false, "error", roomCore.lastError));
                    return;
                }
                reply(ex, 200, Map.of("ok", true, "roomCode", s.roomCode));
                return;
            }
            case "join" -> ok = roomCore.join(code, uid, "u_" + uid.substring(0, 6));
            case "leave" -> ok = roomCore.leave(code, uid);
            case "kick" -> ok = roomCore.kick(code, uid, str(b, "targetUserId"));
            case "ready" -> ok = roomCore.setReady(code, uid, Boolean.TRUE.equals(b.get("ready")));
            case "hero" -> ok = roomCore.selectHero(code, uid, (int) num(b, "heroCid"));
            case "trustee" -> ok = roomCore.setTrustee(code, uid, str(b, "targetUserId"),
                    Boolean.TRUE.equals(b.get("on")));
            case "start" -> ok = roomCore.startMatch(code, uid, serverWallMs.getAsLong());
            case "intent" -> ok = roomCore.submitBattleAction(code, uid, str(b, "type"),
                    num(b, "cardId"), (int) num(b, "targetSeat"));
            default -> ok = false;
        }
        if (!ok) {
            reply(ex, 400, Map.of("ok", false, "error", roomCore.lastError));
        } else {
            persistRoomBestEffort(code);
            reply(ex, 200, Map.of("ok", true, "roomCode", code));
        }
    }

    private void persistRoomBestEffort(String code) {
        if (persistStore == null) {
            return;
        }
        RoomState s = roomCore.room(code);
        if (s == null) {
            return;
        }
        Map<String, Object> row = new TreeMap<>();
        row.put("code", s.roomCode);
        row.put("mode", s.mode);
        row.put("status", s.status);
        row.put("max_players", s.maxPlayers);
        persistStore.upsert("rooms", List.of(row), "code");
        List<com.sgsreplica.m10.room.OperationIntent> recent =
                roomCore.intentsSince(code, Math.max(0L, s.lastSeq - 1L));
        if (!recent.isEmpty()) {
            var last = recent.get(recent.size() - 1);
            persistStore.insertIntentLog(code, last.seq(), last.actorId(), last.toJson());
        }
    }

    private void handleRoomLog(HttpExchange ex) throws IOException {
        String uid = authUser(ex);
        if (uid == null) {
            reply(ex, 401, Map.of("ok", false, "error", "AUTH_REQUIRED"));
            return;
        }
        Map<String, String> q = query(ex.getRequestURI().getRawQuery());
        String code = q.getOrDefault("roomCode", "");
        long since = Long.parseLong(q.getOrDefault("since", "0"));
        RoomState s = roomCore.room(code);
        if (s == null) {
            reply(ex, 404, Map.of("ok", false, "error", "ROOM_NOT_FOUND"));
            return;
        }
        List<Object> arr = new ArrayList<>();
        for (var in : roomCore.intentsSince(code, since)) {
            arr.add(in.toJson());
        }
        reply(ex, 200, Map.of("ok", true, "lastSeq", s.lastSeq,
                "traceSha256", CryptoUtil.sha256Hex(s.stateTrace()), "intents", arr));
    }

    private void handleRoomState(HttpExchange ex) throws IOException {
        String uid = authUser(ex);
        if (uid == null) {
            reply(ex, 401, Map.of("ok", false, "error", "AUTH_REQUIRED"));
            return;
        }
        String code = query(ex.getRequestURI().getRawQuery()).getOrDefault("roomCode", "");
        RoomState s = roomCore.room(code);
        if (s == null) {
            reply(ex, 404, Map.of("ok", false, "error", "ROOM_NOT_FOUND"));
            return;
        }
        List<Object> ms = new ArrayList<>();
        for (RoomState.MemberSlot m : s.members) {
            Map<String, Object> mm = new TreeMap<>();
            mm.put("userId", m.userId);
            mm.put("seat", m.seat);
            mm.put("ready", m.ready);
            mm.put("heroCid", m.heroCid);
            mm.put("trustee", m.trustee);
            ms.add(mm);
        }
        reply(ex, 200, Map.of("ok", true, "code", s.roomCode, "mode", s.mode, "status", s.status,
                "maxPlayers", s.maxPlayers, "hostId", s.hostId, "members", ms));
    }

    private void handlePoll(HttpExchange ex) throws IOException {
        String roomFilter = query(ex.getRequestURI().getRawQuery()).getOrDefault("roomCode", "");
        long since = Long.parseLong(query(ex.getRequestURI().getRawQuery()).getOrDefault("sinceEvent", "0"));
        List<Object> arr = new ArrayList<>();
        for (RoomEvent e : roomCore.hub.pollSince(roomFilter, since)) {
            arr.add(e.toMap());
        }
        reply(ex, 200, Map.of("ok", true, "events", arr));
    }

    private Map<String, Object> bodyMap(HttpExchange ex) throws IOException {
        byte[] data = ex.getRequestBody().readNBytes(65_537);
        if (data.length == 0) {
            return new TreeMap<>();
        }
        if (data.length > 65_536) {
            throw new IllegalArgumentException("请求体超限");
        }
        return MiniJson.obj(MiniJson.parse(new String(data, StandardCharsets.UTF_8)));
    }

    private static Map<String, String> query(String raw) {
        Map<String, String> m = new TreeMap<>();
        if (raw == null || raw.isEmpty()) {
            return m;
        }
        for (String part : raw.split("&")) {
            int i = part.indexOf('=');
            if (i > 0) {
                m.put(URLDecoder.decode(part.substring(0, i), StandardCharsets.UTF_8),
                        URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8));
            }
        }
        return m;
    }

    private static void reply(HttpExchange ex, int status, Object body) throws IOException {
        byte[] bytes = MiniJson.stringify(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
    }

    private static String str(Map<String, Object> m, String k) {
        return String.valueOf(m.getOrDefault(k, ""));
    }

    private static long num(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof Number n ? n.longValue() : 0L;
    }
}
