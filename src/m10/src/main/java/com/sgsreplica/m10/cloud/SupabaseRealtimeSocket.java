package com.sgsreplica.m10.cloud;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletionStage;

/**
 * Supabase Realtime WebSocket 轻量客户端（JDK 原生 WebSocket）：
 * apikey 与 Authorization 仅走握手 Header，避免 URL 查询串在代理/异常日志中泄露密钥。
 */
public final class SupabaseRealtimeSocket {
    private final String endpoint;
    private final String anonKey;
    private final String accessToken;
    private WebSocket socket;

    public SupabaseRealtimeSocket(String supabaseUrl, String anonKey, String accessToken) {
        this.endpoint = RealtimeProtocol.webSocketEndpoint(supabaseUrl);
        this.anonKey = anonKey;
        this.accessToken = accessToken;
    }

    public boolean connect(long timeoutMs) {
        try {
            WebSocket.Builder wb = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(timeoutMs)).build()
                    .newWebSocketBuilder()
                    .connectTimeout(Duration.ofMillis(timeoutMs)).header("apikey", anonKey);
            if (accessToken != null && !accessToken.isEmpty()) {
                wb.header("Authorization", "Bearer " + accessToken);
            }
            socket = wb.buildAsync(URI.create(endpoint), new WebSocket.Listener() {
                @Override
                public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                    webSocket.request(1);
                    return null;
                }

                @Override
                public void onError(WebSocket webSocket, Throwable error) {
                    // 不打印 error.toString() 防底层含请求头信息外泄
                }
            }).get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
            return socket != null;
        } catch (Exception e) {
            return false;
        }
    }

    public void sendText(String jsonFrame) {
        if (socket != null) {
            socket.sendText(jsonFrame, true);
        }
    }

    public void close() {
        if (socket != null) {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
            socket = null;
        }
    }
}
