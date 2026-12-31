package com.sgsreplica.m10.server;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** 仅服务端 Cron / Edge 任务使用的公开公告数据源（只读公开公告 JSON，非官方登录或联机服连接）。 */
public final class OfficialCalendarFeedFetcher {
    public static final String PUBLIC_API_URL = "https://yjcmgg.sanguosha.com/api/list";

    public String fetchPublicApiJson() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(PUBLIC_API_URL))
                .timeout(Duration.ofSeconds(20)).header("User-Agent", "M10-SelfBuilt-CalendarCron/1.0").GET().build();
        try {
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) {
                throw new IllegalStateException("公开公告 API HTTP 非 200：" + res.statusCode());
            }
            return res.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("公开公告拉取中断");
        } catch (IOException e) {
            throw new IllegalStateException("公开公告拉取失败（IO）");
        }
    }
}
