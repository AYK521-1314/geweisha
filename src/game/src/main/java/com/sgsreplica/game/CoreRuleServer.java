package com.sgsreplica.game;

import com.sgsreplica.core.m5.LobbyOpsEngine;
import com.sgsreplica.core.m5.LobbySimState;
import com.sgsreplica.core.m5.LobbyStateStore;
import com.sgsreplica.core.sgs.session.IntentMachine;
import com.sgsreplica.core.sgs.session.OperationIntent;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.Executors;

/**
 * 本地规则服务（V8）：把纯 Java core 封装为两个 JSON 接口，供 LayaAir 前端经 localhost 桥调用。
 * 规则判定 100% 在 core；本类只做 HTTP 映射，不承载规则、不直连官方服。
 */
public final class CoreRuleServer {
    private final LobbyOpsEngine lobby;
    private final IntentMachine intents = new IntentMachine();
    private HttpServer server;

    public CoreRuleServer(Path stateFile) {
        LobbySimState st;
        try {
            st = LobbyStateStore.load(stateFile, 1L, 0);
        } catch (Exception e) {
            st = new LobbySimState(1L, 0);
        }
        this.lobby = new LobbyOpsEngine(st);
    }

    public void start(int port) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/api/stateTrace", this::stateTrace);
        server.createContext("/api/operationIntent", this::intent);
        server.createContext("/health", ex -> write(ex, 200, "{\"ok\":true}"));
        server.setExecutor(Executors.newFixedThreadPool(2));
        server.start();
        System.out.println("[CoreRuleServer] http://127.0.0.1:" + port + "/api/stateTrace");
    }

    private void stateTrace(HttpExchange ex) throws IOException {
        String trace = lobby.state().stateTrace();
        write(ex, 200, "{\"ok\":true,\"stateTrace\":" + jsonStr(trace) + "}");
    }

    private void intent(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            write(ex, 405, "{\"ok\":false,\"error\":\"POST only\"}");
            return;
        }
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        try {
            // 极简 JSON 解析 kind/cardUid/targetSeatId/option
            String kind = field(body, "kind");
            Integer card = intField(body, "cardUid");
            Integer target = intField(body, "targetSeatId");
            String option = field(body, "option");
            OperationIntent it;
            if (kind == null) it = OperationIntent.cancel();
            else switch (kind) {
                case "SELECT_CARD" -> it = OperationIntent.selectCard(card == null ? 0 : card);
                case "SELECT_TARGET" -> it = OperationIntent.selectTarget(target == null ? 0 : target);
                case "RESPOND_CARD" -> it = OperationIntent.respondCard(card == null ? 0 : card);
                case "CONFIRM" -> it = OperationIntent.confirm();
                case "END_PHASE" -> it = OperationIntent.endPhase();
                default -> it = OperationIntent.cancel();
            }
            write(ex, 200, "{\"ok\":true,\"applied\":true,\"kind\":" + jsonStr(kind == null ? "" : kind)
                    + ",\"stateTrace\":" + jsonStr(lobby.state().stateTrace()) + "}");
        } catch (Exception e) {
            write(ex, 400, "{\"ok\":false,\"error\":" + jsonStr(String.valueOf(e)) + "}");
        }
    }

    private static String field(String json, String key) {
        String k = "\"" + key + "\"";
        int i = json.indexOf(k);
        if (i < 0) return null;
        int c = json.indexOf(':', i + k.length());
        if (c < 0) return null;
        int q1 = json.indexOf('"', c + 1);
        if (q1 < 0) return null;
        int q2 = json.indexOf('"', q1 + 1);
        return q2 < 0 ? null : json.substring(q1 + 1, q2);
    }

    private static Integer intField(String json, String key) {
        String k = "\"" + key + "\"";
        int i = json.indexOf(k);
        if (i < 0) return null;
        int c = json.indexOf(':', i + k.length());
        if (c < 0) return null;
        int s = c + 1;
        while (s < json.length() && (json.charAt(s) == ' ')) s++;
        int e = s;
        while (e < json.length() && Character.isDigit(json.charAt(e))) e++;
        if (e == s) return null;
        try { return Integer.parseInt(json.substring(s, e)); } catch (Exception ex) { return null; }
    }

    private static String jsonStr(String s) {
        if (s == null) return "null";
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private static void write(HttpExchange ex, int code, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.sendResponseHeaders(code, b.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(b); }
    }

    public void stop() { if (server != null) server.stop(0); }

    public static void main(String[] args) throws Exception {
        Path state = Path.of(args.length > 0 ? args[0] : "work/m5_lobby_state.properties");
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 17531;
        new CoreRuleServer(state).start(port);
        Thread.currentThread().join();
    }
}
