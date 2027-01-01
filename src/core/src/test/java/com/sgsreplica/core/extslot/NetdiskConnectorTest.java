package com.sgsreplica.core.extslot;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** M30：网盘连接器核心契约单测（全离线，注入假传输层，不触碰真实用户网盘）。 */
class NetdiskConnectorTest {

    private static final class FakeTransport implements NetdiskConnector.HttpTransport {
        final List<String> urls = new ArrayList<>();
        final List<String> methods = new ArrayList<>();
        final List<Map<String, String>> headers = new ArrayList<>();
        String response = "{}";
        int failStatus = 0;

        @Override
        public String request(String method, String url, Map<String, String> h, byte[] body) throws IOException {
            urls.add(url);
            methods.add(method);
            headers.add(h);
            if (failStatus != 0) throw new NetdiskConnector.HttpStatusException(failStatus, response);
            return response;
        }
    }

    @Test
    void officialDomainWhitelistRejectsReverseEngineeredEndpoints() {
        assertTrue(NetdiskConnector.isAllowedHost("openapi.baidu.com"));
        assertTrue(NetdiskConnector.isAllowedHost("pan.baidu.com"));
        assertTrue(NetdiskConnector.isAllowedHost("d.pcs.baidu.com"));
        assertTrue(NetdiskConnector.isAllowedHost("xx.baidupcs.com"));
        assertFalse(NetdiskConnector.isAllowedHost("drive-pc.quark.cn"));
        assertFalse(NetdiskConnector.isAllowedHost("api.quark.cn"));
        assertFalse(NetdiskConnector.isAllowedHost("evil.example.com"));
        assertFalse(NetdiskConnector.isAllowedHost("openapi.baidu.com.evil.com"));
        assertThrows(IOException.class, () ->
            NetdiskConnector.downloadUrl("https://drive-pc.quark.cn/1/clouddrive/share/x", "tok"));
    }

    @Test
    void deviceCodeFlowUsesOfficialEndpointAndMinimalScope() throws Exception {
        FakeTransport t = new FakeTransport();
        t.response = "{\"device_code\":\"DEV1\",\"user_code\":\"ABCD1234\","
            + "\"verification_url\":\"https://openapi.baidu.com/device\","
            + "\"qrcode_url\":\"https://openapi.baidu.com/device/qrcode/abc/ABCD1234\","
            + "\"expires_in\":300,\"interval\":5}";
        NetdiskConnector.DeviceCode dc = NetdiskConnector.startDeviceCode(t, "MY_APP_KEY");
        assertEquals("DEV1", dc.deviceCode);
        assertEquals("ABCD1234", dc.userCode);
        assertEquals(5, dc.interval);
        assertEquals(300, dc.expiresIn);
        assertFalse(dc.expired());
        assertTrue(t.urls.get(0).startsWith(NetdiskConnector.OAUTH_DEVICE_CODE_URL));
        assertTrue(t.urls.get(0).contains("response_type=device_code"));
        assertTrue(t.urls.get(0).contains("client_id=MY_APP_KEY"));
        assertTrue(t.urls.get(0).contains("scope=basic%2Cnetdisk"));
        assertEquals(NetdiskConnector.BAIDU_USER_AGENT, t.headers.get(0).get("User-Agent"));
        assertTrue(dc.toJson().contains("ABCD1234"));
    }

    @Test
    void deviceTokenPollingHandlesPendingSlowDownSuccessAndDenial() throws Exception {
        FakeTransport t = new FakeTransport();
        int[] interval = new int[] { 5 };
        t.response = "{\"error\":\"authorization_pending\",\"error_description\":\"waiting\"}";
        assertNull(NetdiskConnector.pollDeviceTokenOnce(t, "AK", "SK", "DEV1", interval));
        assertEquals(5, interval[0]);

        t.response = "{\"error\":\"slow_down\"}";
        assertNull(NetdiskConnector.pollDeviceTokenOnce(t, "AK", "SK", "DEV1", interval));
        assertEquals(10, interval[0]);

        t.response = "{\"error\":\"expired_token\"}";
        NetdiskConnector.OAuthException ex = assertThrows(NetdiskConnector.OAuthException.class,
            () -> NetdiskConnector.pollDeviceTokenOnce(t, "AK", "SK", "DEV1", interval));
        assertEquals("expired_token", ex.error);

        t.response = "{\"access_token\":\"AT1\",\"refresh_token\":\"RT1\",\"expires_in\":2592000}";
        NetdiskConnector.Token tk = NetdiskConnector.pollDeviceTokenOnce(t, "AK", "SK", "DEV1", interval);
        assertNotNull(tk);
        assertEquals("AT1", tk.accessToken);
        assertEquals("RT1", tk.refreshToken);
        assertFalse(tk.needsRefresh());
        assertTrue(t.urls.get(t.urls.size() - 1).contains("grant_type=device_token"));
        assertTrue(t.urls.get(t.urls.size() - 1).contains("client_secret=SK"));

        NetdiskConnector.Token restored = NetdiskConnector.Token.fromJson(tk.toJson());
        assertEquals("AT1", restored.accessToken);
        assertEquals("RT1", restored.refreshToken);
    }

    @Test
    void refreshTokenKeepsRefreshWhenServerOmitsIt() throws Exception {
        FakeTransport t = new FakeTransport();
        t.response = "{\"access_token\":\"AT2\",\"expires_in\":2592000}";
        NetdiskConnector.Token tk = NetdiskConnector.refreshToken(t, "AK", "SK", "RT1");
        assertEquals("AT2", tk.accessToken);
        assertEquals("RT1", tk.refreshToken);
        assertTrue(t.urls.get(0).contains("grant_type=refresh_token"));
    }

    @Test
    void listAndSearchAndDownloadLinksParseOfficialResponses() throws Exception {
        FakeTransport t = new FakeTransport();
        t.response = "{\"errno\":0,\"list\":["
            + "{\"fs_id\":111,\"filename\":\"夜雨扩展.zip\",\"path\":\"/ext/夜雨扩展.zip\",\"size\":123456,\"isdir\":0,\"md5\":\"abc\"},"
            + "{\"fs_id\":222,\"filename\":\"extensions\",\"path\":\"/ext/extensions\",\"isdir\":1},"
            + "{\"fs_id\":333,\"filename\":\"无名杀 - 数据 - by夜雨触花开\",\"path\":\"/ext/无名杀 - 数据\",\"size\":768000,\"isdir\":0}],"
            + "\"has_more\":1}";
        NetdiskConnector.ListResult lr = NetdiskConnector.listDirectory(t, "AT1", "/ext", 0, 100);
        assertEquals(3, lr.entries.size());
        assertEquals("zip", lr.entries.get(0).kind);
        assertTrue(lr.entries.get(0).importable());
        assertEquals("folder", lr.entries.get(1).kind);
        assertFalse(lr.entries.get(1).importable());
        assertEquals("preset", lr.entries.get(2).kind);
        assertTrue(lr.entries.get(2).importable());
        assertTrue(lr.toJson().contains("\"importable\":true"));

        t.response = "{\"errno\":0,\"list\":[{\"fs_id\":111,\"filename\":\"夜雨扩展.zip\",\"isdir\":0,\"size\":123456}]}";
        NetdiskConnector.ListResult sr = NetdiskConnector.search(t, "AT1", "/ext", "夜雨", 1);
        assertEquals(1, sr.entries.size());
        assertTrue(t.urls.get(t.urls.size() - 1).contains("method=search"));

        t.response = "{\"errno\":0,\"list\":[{\"fs_id\":111,\"dlink\":\"https://d.pcs.baidu.com/file/abc?fid=1\"}]}";
        Map<String, String> links = NetdiskConnector.downloadLinks(t, "AT1", Arrays.asList("111"));
        assertEquals("https://d.pcs.baidu.com/file/abc?fid=1", links.get("111"));
        assertTrue(NetdiskConnector.downloadUrl(links.get("111"), "AT1")
            .endsWith("?fid=1&access_token=AT1"));
        assertThrows(IOException.class, () -> NetdiskConnector.downloadLinks(t, "AT1", Arrays.asList("abc")));
    }

    @Test
    void classifyRecognizesM26ImportableTypesAndSkips7z() {
        assertEquals("zip", NetdiskConnector.classify("DecadeUI-1.5.2.zip"));
        assertEquals("apk", NetdiskConnector.classify("noname-lazy.apk"));
        assertEquals("7z", NetdiskConnector.classify("pack.7z"));
        assertEquals("preset", NetdiskConnector.classify("无名杀 - 数据 - by夜雨触花开"));
        assertEquals("other", NetdiskConnector.classify("readme.txt"));
        assertTrue(NetdiskConnector.isImportableFile("pack.zip"));
        assertTrue(NetdiskConnector.isImportableFile("无名杀 - 数据"));
        assertFalse(NetdiskConnector.isImportableFile("pack.7z"));
    }

    @Test
    void chunkBackoffAndRetryContract() {
        assertEquals(10L, NetdiskConnector.chunkSize(10, 0));
        assertEquals(256 * 1024, NetdiskConnector.chunkSize(10L * 1024 * 1024, 0));
        assertEquals(8L * 1024 * 1024, NetdiskConnector.chunkSize(100L * 1024 * 1024, 99L * 1024 * 1024));
        assertEquals(1024, NetdiskConnector.chunkSize(1024, 4L * 1024 * 1024));
        assertEquals(1000L, NetdiskConnector.backoffMs(0));
        assertEquals(2000L, NetdiskConnector.backoffMs(1));
        assertEquals(16000L, NetdiskConnector.backoffMs(4));
        assertEquals(30000L, NetdiskConnector.backoffMs(99));
        assertTrue(NetdiskConnector.shouldRetryStatus(429));
        assertTrue(NetdiskConnector.shouldRetryStatus(503));
        assertFalse(NetdiskConnector.shouldRetryStatus(401));
        assertFalse(NetdiskConnector.shouldRetryStatus(404));
    }

    @Test
    void complianceNoticeAndUnsupportedProvidersDeclared() {
        assertTrue(NetdiskConnector.COMPLIANCE_NOTICE.contains("不经过、不缓存、不上传到我们的任何服务器"));
        assertTrue(NetdiskConnector.COMPLIANCE_NOTICE.contains("只用官方开放平台 API 与用户主动 OAuth 授权"));
        assertTrue(NetdiskConnector.COMPLIANCE_NOTICE.contains("不存储 Cookie"));
        assertEquals(2, NetdiskConnector.UNSUPPORTED_PROVIDERS.length);
        assertTrue(NetdiskConnector.UNSUPPORTED_PROVIDERS[0].contains("夸克网盘"));
        assertTrue(NetdiskConnector.UNSUPPORTED_PROVIDERS[1].contains("阿里云盘"));
        assertEquals("basic,netdisk", NetdiskConnector.BAIDU_SCOPE);
    }

    @Test
    void jsonParserAndStringifierHandleUnicodeAndNestedArrays() {
        Map<String, Object> m = NetdiskConnector.Json.parseObject(
            "{\"errno\":0,\"list\":[{\"name\":\"夜雨\\\"包\\\"\",\"size\":1024,\"isdir\":0}],\"has_more\":1}");
        assertEquals(0, ((Number) m.get("errno")).intValue());
        assertEquals(1, ((Number) m.get("has_more")).intValue());
        @SuppressWarnings("unchecked")
        List<Object> l = (List<Object>) m.get("list");
        @SuppressWarnings("unchecked")
        Map<String, Object> first = (Map<String, Object>) l.get(0);
        assertEquals("夜雨\"包\"", first.get("name"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("a", "中文\n转义");
        out.put("n", 42);
        out.put("arr", Arrays.asList(NetdiskConnector.Json.raw("{\"x\":1}")));
        assertEquals("{\"a\":\"中文\\n转义\",\"n\":42,\"arr\":[{\"x\":1}]}", NetdiskConnector.Json.stringify(out));
    }
}
