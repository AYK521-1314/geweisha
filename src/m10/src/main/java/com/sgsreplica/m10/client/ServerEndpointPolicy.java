package com.sgsreplica.m10.client;

import java.net.URI;

/** 自建联网红线守卫：客户端只允许连自建 Render/本地回环地址，禁止指向游卡官方服域名。 */
public final class ServerEndpointPolicy {
    private ServerEndpointPolicy() {}

    public static String validateBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("自建服务地址为空");
        }
        URI uri;
        try {
            uri = URI.create(baseUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("自建服务地址非法");
        }
        String host = uri.getHost();
        String scheme = uri.getScheme();
        if (host == null || scheme == null) {
            throw new IllegalArgumentException("自建服务地址缺少协议或主机");
        }
        String h = host.toLowerCase();
        if (h.equals("sanguosha.com") || h.endsWith(".sanguosha.com") || h.equals("sanguosha.cn")
                || h.endsWith(".sanguosha.cn") || h.endsWith("yoka.com") || h.endsWith("yoka.cn")) {
            throw new IllegalArgumentException("禁止连接游卡官方服务器域名");
        }
        if (scheme.equals("http")) {
            if (!h.equals("127.0.0.1") && !h.equals("localhost") && !h.equals("0.0.0.0")) {
                throw new IllegalArgumentException("非回环地址必须使用 HTTPS 自建服务");
            }
        } else if (!scheme.equals("https")) {
            throw new IllegalArgumentException("仅支持 http 回环或 https 协议");
        }
        String s = uri.toString();
        return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
    }
}
