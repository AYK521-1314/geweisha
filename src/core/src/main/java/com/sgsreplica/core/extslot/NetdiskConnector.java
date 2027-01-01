package com.sgsreplica.core.extslot;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * M30：网盘连接器纯 Java 核心（仅 JDK 标准库，无 Android/libGDX 依赖）。
 *
 * <p>硬性合规边界：
 * <ul>
 *   <li>只使用各网盘<strong>官方开放平台</strong> API 与用户主动 OAuth 授权；不逆向私有接口，
 *       不使用 Cookie、分享直链解析、会员破解或任何绕过限速的手段；</li>
 *   <li>所有请求直连网盘官方域名（{@link #isAllowedHost} 白名单），不经过、不缓存、不上传
 *       到我们的任何服务器；</li>
 *   <li>权限最小化：只申请百度网盘官方 {@code basic,netdisk} 读取范围，不申请删除/分享/上传；</li>
 *   <li>无个人开放平台授权资质的网盘一律不列入可选连接列表（见 {@link #UNSUPPORTED_PROVIDERS}）。</li>
 * </ul>
 *
 * <p>百度网盘官方开放平台：https://pan.baidu.com/union/doc/
 * 设备码模式：GET /oauth/2.0/device/code → 用户扫码授权 → GET /oauth/2.0/token(grant_type=device_token)。
 */
public final class NetdiskConnector {
    private NetdiskConnector() {}

    /** 当前唯一已按官方开放平台接入的网盘。 */
    public static final String PROVIDER_BAIDU = "baidu";

    public static final String OAUTH_DEVICE_CODE_URL = "https://openapi.baidu.com/oauth/2.0/device/code";
    public static final String OAUTH_TOKEN_URL = "https://openapi.baidu.com/oauth/2.0/token";
    public static final String PAN_API_BASE = "https://pan.baidu.com/rest/2.0/xpan";
    /** 最小读取范围：不申请分享、删除、上传等高危权限。 */
    public static final String BAIDU_SCOPE = "basic,netdisk";
    /** 百度开放平台要求固定 User-Agent 以匹配开放接口与 dlink 下载。 */
    public static final String BAIDU_USER_AGENT = "pan.baidu.com";

    /** 界面固定声明（逐字展示，不得淡化）。 */
    public static final String COMPLIANCE_NOTICE =
        "文件内容归其所有者，本功能仅为用户自用下载通道；仅读取你授权范围内的文件，"
        + "不经过、不缓存、不上传到我们的任何服务器；我们不分发、不镜像任何网盘内容。"
        + "只用官方开放平台 API 与用户主动 OAuth 授权，不收集账号密码、不存储 Cookie、不做任何破解。";

    /** 未接入网盘说明：无个人开发者开放平台凭据，按合规红线不做私有接口逆向。 */
    public static final String[] UNSUPPORTED_PROVIDERS = new String[] {
        "夸克网盘：无面向个人第三方应用的开放平台 client_id / sign_key 授权资质，不接入、不使用私有接口或 Cookie 绕过",
        "阿里云盘：阿里云「网盘与相册服务 PDS」为企业级服务，非个人网盘 OAuth 开放接口，不混入"
    };

    /** 官方域名白名单（含 dlink 下载域名），阻止任意 URL 请求与逆向端点。 */
    private static final String[] ALLOWED_HOSTS = new String[] {
        "openapi.baidu.com", "pan.baidu.com", "d.pcs.baidu.com", "pcs.baidu.com",
        "openauth.baidu.com", "baidupcs.com"
    };

    public static boolean isAllowedHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (String allowed : ALLOWED_HOSTS) {
            if (h.equals(allowed) || h.endsWith("." + allowed)) return true;
        }
        return false;
    }

    /** 传输层抽象：由 Android 端用 HttpURLConnection 实现，核心单测可注入假实现。 */
    public interface HttpTransport {
        /** 返回响应文本；非 2xx 抛 {@link HttpStatusException}。 */
        String request(String method, String url, Map<String, String> headers, byte[] body) throws IOException;
    }

    public static final class HttpStatusException extends IOException {
        public final int status;
        public final String body;
        public HttpStatusException(int status, String body) {
            super("HTTP " + status + ": " + String.valueOf(body).substring(0, Math.min(200, String.valueOf(body).length())));
            this.status = status;
            this.body = body;
        }
    }

    public static final class OAuthException extends IOException {
        public final String error;
        public OAuthException(String error, String description) {
            super(error + (description == null || description.isEmpty() ? "" : ": " + description));
            this.error = error;
        }
    }

    public static final class DeviceCode {
        public final String deviceCode, userCode, verificationUrl, qrcodeUrl;
        public final int expiresIn, interval;
        public final long issuedAtMs;

        public DeviceCode(String deviceCode, String userCode, String verificationUrl,
                          String qrcodeUrl, int expiresIn, int interval) {
            this.deviceCode = deviceCode;
            this.userCode = userCode;
            this.verificationUrl = verificationUrl;
            this.qrcodeUrl = qrcodeUrl;
            this.expiresIn = expiresIn;
            this.interval = interval;
            this.issuedAtMs = System.currentTimeMillis();
        }

        public boolean expired() {
            return System.currentTimeMillis() > issuedAtMs + Math.max(30, expiresIn) * 1000L;
        }

        public String toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("provider", PROVIDER_BAIDU);
            m.put("deviceCode", deviceCode);
            m.put("userCode", userCode);
            m.put("verificationUrl", verificationUrl);
            m.put("qrcodeUrl", qrcodeUrl);
            m.put("expiresIn", expiresIn);
            m.put("interval", interval);
            return Json.stringify(m);
        }
    }

    public static final class Token {
        public final String accessToken, refreshToken;
        public final long expiresAtMs;

        public Token(String accessToken, String refreshToken, long expiresAtMs) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
            this.expiresAtMs = expiresAtMs;
        }

        public boolean needsRefresh() {
            // 提前 10 分钟刷新，避免长包下载中途过期
            return System.currentTimeMillis() > expiresAtMs - 10 * 60 * 1000L;
        }

        public String toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("provider", PROVIDER_BAIDU);
            m.put("accessToken", accessToken);
            m.put("refreshToken", refreshToken);
            m.put("expiresAtMs", expiresAtMs);
            return Json.stringify(m);
        }

        @SuppressWarnings("unchecked")
        public static Token fromJson(String json) {
            Map<String, Object> m = Json.parseObject(json);
            Object acc = m.get("accessToken");
            if (acc == null) acc = m.get("access_token");
            if (acc == null) return null;
            Object ref = m.get("refreshToken");
            if (ref == null) ref = m.get("refresh_token");
            Object exp = m.get("expiresAtMs");
            long expMs = exp instanceof Number ? ((Number) exp).longValue() : 0L;
            if (expMs == 0L) {
                Object ei = m.get("expires_in");
                expMs = System.currentTimeMillis() + (ei instanceof Number ? ((Number) ei).longValue() : 30L * 86400) * 1000L;
            }
            return new Token(String.valueOf(acc), ref == null ? "" : String.valueOf(ref), expMs);
        }
    }

    public static final class DriveEntry {
        public final String fsId, name, path, md5, kind;
        public final long size;
        public final boolean dir;

        public DriveEntry(String fsId, String name, String path, long size, boolean dir, String md5, String kind) {
            this.fsId = fsId;
            this.name = name;
            this.path = path;
            this.size = size;
            this.dir = dir;
            this.md5 = md5;
            this.kind = kind;
        }

        public boolean importable() {
            return !dir && isImportableFile(name);
        }

        public String toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", fsId);
            m.put("name", name);
            m.put("path", path);
            m.put("size", size);
            m.put("dir", dir);
            m.put("md5", md5 == null ? "" : md5);
            m.put("kind", kind);
            m.put("importable", importable());
            return Json.stringify(m);
        }
    }

    public static final class ListResult {
        public final String dir;
        public final List<DriveEntry> entries;
        public final int nextStart;
        public final boolean hasMore;

        public ListResult(String dir, List<DriveEntry> entries, int nextStart, boolean hasMore) {
            this.dir = dir;
            this.entries = entries;
            this.nextStart = nextStart;
            this.hasMore = hasMore;
        }

        public String toJson() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("provider", PROVIDER_BAIDU);
            m.put("dir", dir);
            m.put("nextStart", nextStart);
            m.put("hasMore", hasMore);
            List<Object> arr = new ArrayList<>();
            for (DriveEntry e : entries) arr.add(Json.raw(e.toJson()));
            m.put("entries", arr);
            return Json.stringify(m);
        }
    }

    /** 识别可直连 M26 导入器的扩展包与设置预设文件类型。 */
    public static String classify(String name) {
        String n = String.valueOf(name == null ? "" : name).toLowerCase(Locale.ROOT);
        if (n.endsWith(".zip")) return "zip";
        if (n.endsWith(".apk")) return "apk";
        if (n.endsWith(".7z")) return "7z";
        if (n.contains("无名杀") && n.contains("数据")) return "preset";
        return "other";
    }

    /** M26 导入器当前直接支持 ZIP / 懒人包 APK / 键位预设；7z 需先解压为 ZIP 或文件夹，不假装直导。 */
    public static boolean isImportableFile(String name) {
        String k = classify(name);
        return "zip".equals(k) || "apk".equals(k) || "preset".equals(k);
    }

    private static String enc(String s) throws IOException {
        try {
            return URLEncoder.encode(String.valueOf(s), "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IOException(e);
        }
    }

    private static Map<String, String> baiduHeaders() {
        Map<String, String> h = new LinkedHashMap<>();
        h.put("User-Agent", BAIDU_USER_AGENT);
        h.put("Accept", "application/json");
        return h;
    }

    /** 第一步：申请官方设备码与授权二维码地址（不需要 SecretKey，不触碰用户账号密码）。 */
    public static DeviceCode startDeviceCode(HttpTransport t, String appKey) throws IOException {
        requireNonEmpty(appKey, "百度网盘开放平台 AppKey");
        String url = OAUTH_DEVICE_CODE_URL
            + "?response_type=device_code&client_id=" + enc(appKey)
            + "&scope=" + enc(BAIDU_SCOPE);
        String raw = t.request("GET", url, baiduHeaders(), null);
        Map<String, Object> m = Json.parseObject(raw);
        requireOAuthSuccess(m);
        String deviceCode = str(m.get("device_code"));
        String userCode = str(m.get("user_code"));
        if (deviceCode.isEmpty() || userCode.isEmpty()) {
            throw new IOException("设备码响应缺少 device_code / user_code");
        }
        return new DeviceCode(deviceCode, userCode,
            str(m.get("verification_url")), str(m.get("qrcode_url")),
            intOf(m.get("expires_in"), 300), intOf(m.get("interval"), 5));
    }

    /**
     * 轮询一次设备码授权结果。
     *
     * @return {@code null} 表示用户尚未完成授权（authorization_pending / slow_down），调用方按 interval 继续；
     *         成功返回 Token；过期或拒绝抛 {@link OAuthException}。
     */
    public static Token pollDeviceTokenOnce(HttpTransport t, String appKey, String secretKey,
                                            String deviceCode, int[] nextIntervalSec) throws IOException {
        requireNonEmpty(appKey, "AppKey");
        requireNonEmpty(secretKey, "SecretKey");
        requireNonEmpty(deviceCode, "device_code");
        String url = OAUTH_TOKEN_URL
            + "?grant_type=device_token&code=" + enc(deviceCode)
            + "&client_id=" + enc(appKey)
            + "&client_secret=" + enc(secretKey);
        String raw;
        try {
            raw = t.request("GET", url, baiduHeaders(), null);
        } catch (HttpStatusException e) {
            raw = e.body;
        }
        Map<String, Object> m = Json.parseObject(raw);
        if (m.containsKey("error")) {
            String err = str(m.get("error"));
            if ("authorization_pending".equals(err)) return null;
            if ("slow_down".equals(err)) {
                if (nextIntervalSec != null && nextIntervalSec.length > 0) {
                    nextIntervalSec[0] = Math.min(30, Math.max(5, nextIntervalSec[0] + 5));
                }
                return null;
            }
            throw new OAuthException(err, str(m.get("error_description")));
        }
        String access = str(m.get("access_token"));
        if (access.isEmpty()) throw new IOException("授权响应缺少 access_token");
        long expires = System.currentTimeMillis()
            + Math.max(60, intOf(m.get("expires_in"), 30 * 86400)) * 1000L;
        return new Token(access, str(m.get("refresh_token")), expires);
    }

    /** 使用本机加密保存的 refresh_token 续期，不需要再次扫码。 */
    public static Token refreshToken(HttpTransport t, String appKey, String secretKey,
                                     String refreshToken) throws IOException {
        requireNonEmpty(refreshToken, "refresh_token");
        String url = OAUTH_TOKEN_URL
            + "?grant_type=refresh_token&refresh_token=" + enc(refreshToken)
            + "&client_id=" + enc(appKey)
            + "&client_secret=" + enc(secretKey);
        Map<String, Object> m = Json.parseObject(t.request("GET", url, baiduHeaders(), null));
        requireOAuthSuccess(m);
        String access = str(m.get("access_token"));
        if (access.isEmpty()) throw new IOException("刷新响应缺少 access_token");
        long expires = System.currentTimeMillis()
            + Math.max(60, intOf(m.get("expires_in"), 30 * 86400)) * 1000L;
        String nextRefresh = str(m.get("refresh_token"));
        return new Token(access, nextRefresh.isEmpty() ? refreshToken : nextRefresh, expires);
    }

    /** 目录层级浏览（官方 xpan/file?method=list，分页）。 */
    @SuppressWarnings("unchecked")
    public static ListResult listDirectory(HttpTransport t, String accessToken,
                                           String dir, int start, int limit) throws IOException {
        requireNonEmpty(accessToken, "access_token");
        String path = dir == null || dir.isEmpty() ? "/" : dir;
        if (!path.startsWith("/")) path = "/" + path;
        int from = Math.max(0, start);
        int size = Math.min(1000, Math.max(1, limit));
        String url = PAN_API_BASE + "/file?method=list"
            + "&access_token=" + enc(accessToken)
            + "&dir=" + enc(path)
            + "&order=name&desc=0&start=" + from + "&limit=" + size;
        Map<String, Object> m = Json.parseObject(t.request("GET", url, baiduHeaders(), null));
        requirePanSuccess(m);
        List<DriveEntry> out = new ArrayList<>();
        Object list = m.get("list");
        if (list instanceof List) {
            for (Object o : (List<Object>) list) {
                if (o instanceof Map) out.add(toEntry((Map<String, Object>) o));
            }
        }
        int next = from + out.size();
        boolean hasMore = intOf(m.get("has_more"), 0) != 0 && out.size() > 0;
        if (out.size() < size) hasMore = false;
        return new ListResult(path, out, next, hasMore);
    }

    /** 文件名搜索（官方 xpan/file?method=search）。 */
    @SuppressWarnings("unchecked")
    public static ListResult search(HttpTransport t, String accessToken,
                                    String dir, String keyword, int page) throws IOException {
        requireNonEmpty(accessToken, "access_token");
        requireNonEmpty(keyword, "搜索关键词");
        String path = dir == null || dir.isEmpty() ? "/" : dir;
        String url = PAN_API_BASE + "/file?method=search"
            + "&access_token=" + enc(accessToken)
            + "&dir=" + enc(path)
            + "&keyword=" + enc(keyword)
            + "&page=" + Math.max(1, page);
        Map<String, Object> m = Json.parseObject(t.request("GET", url, baiduHeaders(), null));
        requirePanSuccess(m);
        List<DriveEntry> out = new ArrayList<>();
        Object list = m.get("list");
        if (list instanceof List) {
            for (Object o : (List<Object>) list) {
                if (o instanceof Map) {
                    DriveEntry e = toEntry((Map<String, Object>) o);
                    // 搜索只在当前目录及子目录内命中，按 name/path 过滤非扩展包由 UI 决定
                    out.add(e);
                }
            }
        }
        return new ListResult(path, out, 0, false);
    }

    /** 批量获取官方 dlink 下载地址（官方 xpan/multimedia?method=filemetas&dlink=1）。 */
    @SuppressWarnings("unchecked")
    public static Map<String, String> downloadLinks(HttpTransport t, String accessToken,
                                                     List<String> fsIds) throws IOException {
        requireNonEmpty(accessToken, "access_token");
        if (fsIds == null || fsIds.isEmpty()) return Collections.emptyMap();
        StringBuilder ids = new StringBuilder("[");
        for (int i = 0; i < fsIds.size(); i++) {
            if (i > 0) ids.append(',');
            String id = fsIds.get(i).trim();
            if (id.matches("\\d+")) ids.append(id);
            else throw new IOException("非法 fs_id：" + id);
        }
        ids.append(']');
        String url = PAN_API_BASE + "/multimedia?method=filemetas"
            + "&access_token=" + enc(accessToken)
            + "&fsids=" + enc(ids.toString()) + "&dlink=1";
        Map<String, Object> m = Json.parseObject(t.request("GET", url, baiduHeaders(), null));
        requirePanSuccess(m);
        Map<String, String> links = new LinkedHashMap<>();
        Object list = m.get("list");
        if (list instanceof List) {
            for (Object o : (List<Object>) list) {
                if (o instanceof Map) {
                    Map<String, Object> e = (Map<String, Object>) o;
                    String id = str(e.get("fs_id"));
                    String dlink = str(e.get("dlink"));
                    if (!id.isEmpty() && !dlink.isEmpty()) links.put(id, dlink);
                }
            }
        }
        return links;
    }

    /** 下载直链拼装：官方要求 dlink 附加 access_token。 */
    public static String downloadUrl(String dlink, String accessToken) throws IOException {
        if (dlink == null || dlink.isEmpty()) throw new IOException("缺少官方下载直链");
        String host;
        try {
            host = java.net.URI.create(dlink).getHost();
        } catch (IllegalArgumentException e) {
            throw new IOException("官方下载直链格式无效，已拒绝");
        }
        if (!isAllowedHost(host)) {
            throw new IOException("下载直链域名不在官方白名单内，已拒绝");
        }
        String sep = dlink.contains("?") ? "&" : "?";
        return dlink + sep + "access_token=" + enc(accessToken);
    }

    /** 断点续传分片大小：1~8MB 自适应，避免单次请求占用过多内存。 */
    public static long chunkSize(long remaining, long maxChunk) {
        long cap = Math.min(8L * 1024 * 1024, Math.max(256L * 1024, maxChunk));
        return Math.max(1L, Math.min(remaining, cap));
    }

    /** 指数退避（1s,2s,4s,8s,16s…上限 30s）。 */
    public static long backoffMs(int attempt) {
        int n = Math.max(0, Math.min(5, attempt));
        return Math.min(30000L, 1000L << n);
    }

    /** 仅对 429 / 5xx / 408 做退避重试；401 token 失效应刷新而非重试。 */
    public static boolean shouldRetryStatus(int status) {
        return status == 408 || status == 429 || (status >= 500 && status <= 599);
    }

    private static DriveEntry toEntry(Map<String, Object> m) {
        String name = str(m.get("filename"));
        String path = str(m.get("path"));
        long size = longOf(m.get("size"), 0L);
        boolean dir = intOf(m.get("isdir"), 0) != 0;
        String md5 = str(m.get("md5"));
        return new DriveEntry(str(m.get("fs_id")), name, path, size, dir, md5,
            dir ? "folder" : classify(name));
    }

    private static void requireNonEmpty(String v, String label) throws IOException {
        if (v == null || v.trim().isEmpty()) throw new IOException("缺少 " + label);
    }

    private static void requireOAuthSuccess(Map<String, Object> m) throws IOException {
        if (m.containsKey("error")) {
            throw new OAuthException(str(m.get("error")), str(m.get("error_description")));
        }
    }

    private static void requirePanSuccess(Map<String, Object> m) throws IOException {
        Object errno = m.get("errno");
        Object errMsg = m.get("errmsg");
        if (errno instanceof Number && ((Number) errno).intValue() != 0) {
            int code = ((Number) errno).intValue();
            if (code == 31034) throw new OAuthException("risk_control", "百度网盘要求验证，请在授权页完成后重试");
            throw new IOException("百度网盘 API errno=" + code + " " + String.valueOf(errMsg == null ? "" : errMsg));
        }
        if (m.containsKey("error")) throw new OAuthException(str(m.get("error")), str(m.get("error_description")));
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static int intOf(Object o, int def) {
        if (o instanceof Number) return ((Number) o).intValue();
        if (o instanceof String) {
            try { return Integer.parseInt(((String) o).trim()); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    private static long longOf(Object o, long def) {
        if (o instanceof Number) return ((Number) o).longValue();
        if (o instanceof String) {
            try { return Long.parseLong(((String) o).trim()); } catch (NumberFormatException ignored) {}
        }
        return def;
    }

    /** 零依赖精简 JSON 解析/序列化（足够处理官方 OAuth / xpan 响应）。 */
    public static final class Json {
        private final String s;
        private int p;
        private Json(String s) { this.s = s; }

        @SuppressWarnings("unchecked")
        public static Map<String, Object> parseObject(String text) {
            if (text == null || text.trim().isEmpty()) return new LinkedHashMap<>();
            Json j = new Json(text);
            j.ws();
            Object v = j.value();
            if (v instanceof Map) return (Map<String, Object>) v;
            return new LinkedHashMap<>();
        }

        public static String stringify(Object o) {
            StringBuilder sb = new StringBuilder();
            write(o, sb);
            return sb.toString();
        }

        /** 把已序列化的 JSON 片段原样嵌入，避免二次转义。 */
        public static Object raw(String json) {
            return new Raw(json);
        }

        private static final class Raw {
            final String text;
            Raw(String text) { this.text = text; }
        }

        @SuppressWarnings("unchecked")
        private static void write(Object o, StringBuilder sb) {
            if (o == null) { sb.append("null"); return; }
            if (o instanceof Raw) { sb.append(((Raw) o).text); return; }
            if (o instanceof Number || o instanceof Boolean) { sb.append(o); return; }
            if (o instanceof String) { quote((String) o, sb); return; }
            if (o instanceof Map) {
                sb.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
                    if (!first) sb.append(',');
                    first = false;
                    quote(String.valueOf(e.getKey()), sb);
                    sb.append(':');
                    write(e.getValue(), sb);
                }
                sb.append('}');
                return;
            }
            if (o instanceof List) {
                sb.append('[');
                boolean first = true;
                for (Object e : (List<?>) o) {
                    if (!first) sb.append(',');
                    first = false;
                    write(e, sb);
                }
                sb.append(']');
                return;
            }
            quote(String.valueOf(o), sb);
        }

        private static void quote(String s, StringBuilder sb) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '"' || c == '\\') sb.append('\\').append(c);
                else if (c == '\n') sb.append("\\n");
                else if (c == '\r') sb.append("\\r");
                else if (c == '\t') sb.append("\\t");
                else if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                else sb.append(c);
            }
            sb.append('"');
        }

        private void ws() {
            while (p < s.length() && Character.isWhitespace(s.charAt(p))) p++;
        }

        private Object value() {
            ws();
            if (p >= s.length()) return null;
            char c = s.charAt(p);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (s.startsWith("true", p)) { p += 4; return Boolean.TRUE; }
            if (s.startsWith("false", p)) { p += 5; return Boolean.FALSE; }
            if (s.startsWith("null", p)) { p += 4; return null; }
            return number();
        }

        private Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            p++; // {
            ws();
            if (p < s.length() && s.charAt(p) == '}') { p++; return m; }
            while (p < s.length()) {
                ws();
                String k = string();
                ws();
                if (p < s.length() && s.charAt(p) == ':') p++;
                m.put(k, value());
                ws();
                if (p < s.length() && s.charAt(p) == ',') { p++; continue; }
                if (p < s.length() && s.charAt(p) == '}') p++;
                break;
            }
            return m;
        }

        private List<Object> array() {
            List<Object> a = new ArrayList<>();
            p++; // [
            ws();
            if (p < s.length() && s.charAt(p) == ']') { p++; return a; }
            while (p < s.length()) {
                a.add(value());
                ws();
                if (p < s.length() && s.charAt(p) == ',') { p++; continue; }
                if (p < s.length() && s.charAt(p) == ']') p++;
                break;
            }
            return a;
        }

        private String string() {
            if (p >= s.length() || s.charAt(p) != '"') return "";
            p++;
            StringBuilder sb = new StringBuilder();
            while (p < s.length()) {
                char c = s.charAt(p++);
                if (c == '"') break;
                if (c == '\\' && p < s.length()) {
                    char e = s.charAt(p++);
                    if (e == 'u' && p + 4 <= s.length()) {
                        try {
                            sb.append((char) Integer.parseInt(s.substring(p, p + 4), 16));
                            p += 4;
                        } catch (NumberFormatException ignored) {}
                    } else if (e == 'n') sb.append('\n');
                    else if (e == 'r') sb.append('\r');
                    else if (e == 't') sb.append('\t');
                    else sb.append(e);
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }

        private Number number() {
            int start = p;
            while (p < s.length() && (Character.isDigit(s.charAt(p)) || s.charAt(p) == '-'
                    || s.charAt(p) == '.' || s.charAt(p) == 'e' || s.charAt(p) == 'E')) p++;
            if (start == p) return 0;
            String t = s.substring(start, p);
            if (t.contains(".") || t.contains("e") || t.contains("E")) {
                try { return Double.parseDouble(t); } catch (NumberFormatException ignored) { return 0; }
            }
            try { return Long.parseLong(t); } catch (NumberFormatException ignored) { return 0; }
        }
    }
}
