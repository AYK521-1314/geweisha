package com.sgsreplica.game;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import com.sgsreplica.core.extslot.ExtSlotManager;
import com.sgsreplica.core.extslot.NetdiskConnector;
import com.sgsreplica.core.extslot.PresetConfig;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * M30：百度网盘官方开放平台连接器（Android 端）。
 *
 * <p>只走 {@link NetdiskConnector} 白名单内的官方域名，直连用户自己的网盘；
 * AppKey / SecretKey / OAuth token 全部 AES-GCM 加密保存在应用私有目录，
 * 不上传、不缓存到我们的任何服务器，可随时断开并吊销本机 token。
 */
public final class NetdiskAndroid {
    private static final String KEY_ALIAS = "geweisha_m30_netdisk_key";
    private static final String FILE_CREDS = "app.enc";
    private static final String FILE_TOKEN = "token.enc";

    public interface Callback {
        void onEvent(String type, String dataJson);
    }

    private final Context ctx;
    private final ExtSlotManager extMgr;
    private final Callback cb;
    private final File baseDir;
    private final File tmpDir;
    private final File readyDir;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private final AtomicBoolean authRunning = new AtomicBoolean(false);
    private final AtomicBoolean authCancel = new AtomicBoolean(false);

    private NetdiskConnector.Token token;
    private String appKey = "";
    private String secretKey = "";
    private NetdiskConnector.DeviceCode pendingCode;

    public NetdiskAndroid(Context ctx, ExtSlotManager extMgr, Callback cb) {
        this.ctx = ctx;
        this.extMgr = extMgr;
        this.cb = cb;
        this.baseDir = new File(ctx.getFilesDir(), "m30_netdisk");
        this.tmpDir = new File(baseDir, "tmp");
        this.readyDir = new File(baseDir, "ready");
        this.baseDir.mkdirs();
        this.tmpDir.mkdirs();
        this.readyDir.mkdirs();
        try {
            loadCredentials();
            loadToken();
        } catch (Throwable ignored) {
            // 首次启动尚无凭据或 token，按未连接处理
        }
    }

    /** 状态回传：仅包含布尔状态与提供商，不含任何密钥/令牌。 */
    public synchronized String statusJson() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("provider", NetdiskConnector.PROVIDER_BAIDU);
        m.put("connected", token != null);
        m.put("credentialsConfigured", !appKey.isEmpty() && !secretKey.isEmpty());
        m.put("authorizing", authRunning.get());
        m.put("scopes", NetdiskConnector.BAIDU_SCOPE);
        m.put("localTokenPath", new File(baseDir, FILE_TOKEN).getAbsolutePath());
        m.put("notice", NetdiskConnector.COMPLIANCE_NOTICE);
        return NetdiskConnector.Json.stringify(m);
    }

    /** 本机保存百度开放平台应用凭据（用户自己申请，禁止硬编码与共享开发者账号）。 */
    public synchronized void setCredentials(String key, String secret) {
        try {
            String k = key == null ? "" : key.trim();
            String s = secret == null ? "" : secret.trim();
            if (k.isEmpty() || s.isEmpty()) {
                cb.onEvent("m30Error", "\"请先填写百度网盘开放平台的 AppKey 与 SecretKey\"");
                return;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("appKey", k);
            m.put("secretKey", s);
            writeEncrypted(new File(baseDir, FILE_CREDS), NetdiskConnector.Json.stringify(m).getBytes(StandardCharsets.UTF_8));
            this.appKey = k;
            this.secretKey = s;
            cb.onEvent("m30Status", statusJson());
        } catch (Throwable t) {
            cb.onEvent("m30Error", "\"" + escape(t.getMessage()) + "\"");
        }
    }

    /** 官方设备码授权：请求 user_code / qrcode_url 后后台按官方 interval 轮询，绝不存储用户账号密码。 */
    public void connect() {
        if (!busy.compareAndSet(false, true)) {
            cb.onEvent("m30Error", "\"网盘操作进行中，请稍候\"");
            return;
        }
        if (appKey.isEmpty() || secretKey.isEmpty()) {
            busy.set(false);
            cb.onEvent("m30Error", "\"请先在百度网盘开放平台创建应用并填入本机 AppKey / SecretKey\"");
            return;
        }
        authCancel.set(false);
        exec.execute(() -> {
            try {
                NetdiskConnector.DeviceCode dc = NetdiskConnector.startDeviceCode(new Transport(), appKey);
                pendingCode = dc;
                authRunning.set(true);
                cb.onEvent("m30Auth", dc.toJson());
                int[] interval = new int[] { Math.max(5, dc.interval) };
                long deadline = System.currentTimeMillis() + Math.max(60, dc.expiresIn) * 1000L;
                while (!authCancel.get() && System.currentTimeMillis() < deadline) {
                    Thread.sleep(interval[0] * 1000L);
                    if (authCancel.get()) break;
                    NetdiskConnector.Token tk = NetdiskConnector.pollDeviceTokenOnce(
                        new Transport(), appKey, secretKey, dc.deviceCode, interval);
                    if (tk == null) continue; // authorization_pending / slow_down
                    synchronized (this) {
                        token = tk;
                        saveToken(tk);
                    }
                    authRunning.set(false);
                    pendingCode = null;
                    cb.onEvent("m30Connected", statusJson());
                    return;
                }
                authRunning.set(false);
                pendingCode = null;
                if (!authCancel.get()) {
                    cb.onEvent("m30Error", "\"授权已超时或已取消，请重新发起连接\"");
                }
            } catch (Throwable t) {
                authRunning.set(false);
                pendingCode = null;
                cb.onEvent("m30Error", "\"连接失败：" + escape(t.getMessage()) + "\"");
            } finally {
                busy.set(false);
                cb.onEvent("m30Status", statusJson());
            }
        });
    }

    public void cancelAuth() {
        authCancel.set(true);
        cb.onEvent("m30Status", statusJson());
    }

    /** 一键断开：删除本机加密 token，网盘侧授权由用户自行在网盘 App / 开放平台撤销。 */
    public synchronized void disconnect() {
        authCancel.set(true);
        token = null;
        pendingCode = null;
        new File(baseDir, FILE_TOKEN).delete();
        cb.onEvent("m30Status", statusJson());
    }

    /** 目录浏览或文件名搜索（keyword 非空时走官方搜索接口）。 */
    public void browse(final String dir, final String keyword, final int start) {
        if (token == null) {
            cb.onEvent("m30Error", "\"请先完成网盘授权连接\"");
            return;
        }
        if (!busy.compareAndSet(false, true)) return;
        exec.execute(() -> {
            try {
                NetdiskConnector.Token valid = ensureToken();
                NetdiskConnector.ListResult r = (keyword == null || keyword.trim().isEmpty())
                    ? NetdiskConnector.listDirectory(new Transport(), valid.accessToken, dir, start, 100)
                    : NetdiskConnector.search(new Transport(), valid.accessToken, dir, keyword.trim(), 1);
                cb.onEvent("m30List", r.toJson());
            } catch (Throwable t) {
                cb.onEvent("m30Error", "\"读取网盘目录失败：" + escape(t.getMessage()) + "\"");
            } finally {
                busy.set(false);
            }
        });
    }

    /**
     * 队列下载并衔接 M26 导入器。
     *
     * @param itemsJson 形如 [{"id":"123","name":"xxx.zip","size":1234},...]
     * @param deleteAfterImport 导入成功后是否清理下载缓存
     */
    public void download(final String itemsJson, final boolean deleteAfterImport) {
        if (token == null) {
            cb.onEvent("m30Error", "\"请先完成网盘授权连接\"");
            return;
        }
        if (!busy.compareAndSet(false, true)) {
            cb.onEvent("m30Error", "\"网盘操作进行中，请稍候\"");
            return;
        }
        exec.execute(() -> {
            List<Map<String, Object>> items;
            try {
                items = parseItems(itemsJson);
                if (items.isEmpty()) throw new IOException("未勾选任何文件");
            } catch (Throwable t) {
                busy.set(false);
                cb.onEvent("m30Error", "\"下载清单无效：" + escape(t.getMessage()) + "\"");
                return;
            }
            try {
                long totalBytes = 0;
                for (Map<String, Object> it : items) {
                    Object sz = it.get("size");
                    if (sz instanceof Number) totalBytes += ((Number) sz).longValue();
                }
                long[] doneBefore = new long[] { 0 };
                List<Map<String, Object>> downloaded = new ArrayList<>();
                Map<String, String> dlinks = new LinkedHashMap<>();
                for (int i = 0; i < items.size(); i++) {
                    Map<String, Object> it = items.get(i);
                    String id = String.valueOf(it.get("id"));
                    String name = String.valueOf(it.get("name"));
                    long expectSize = it.get("size") instanceof Number ? ((Number) it.get("size")).longValue() : 0L;
                    String kind = NetdiskConnector.classify(name);
                    if (!NetdiskConnector.isImportableFile(name)) {
                        cb.onEvent("m30Progress", progressJson(i, items.size(), name, 0, expectSize,
                            doneBefore[0], totalBytes, "unsupported"));
                        continue;
                    }
                    if ("7z".equals(kind)) {
                        cb.onEvent("m30Progress", progressJson(i, items.size(), name, 0, expectSize,
                            doneBefore[0], totalBytes, "7z-need-unpack"));
                        continue;
                    }
                    NetdiskConnector.Token valid = ensureToken();
                    if (!dlinks.containsKey(id)) {
                        dlinks.putAll(NetdiskConnector.downloadLinks(new Transport(), valid.accessToken,
                            singleList(id)));
                    }
                    String dlink = dlinks.get(id);
                    String url = NetdiskConnector.downloadUrl(dlink, valid.accessToken);
                    File target = downloadOne(dlink, url, id, name, expectSize, i, items.size(),
                        doneBefore[0], totalBytes);
                    doneBefore[0] += target.length();
                    Map<String, Object> rec = new LinkedHashMap<>();
                    rec.put("id", id);
                    rec.put("name", name);
                    rec.put("path", target.getAbsolutePath());
                    rec.put("size", target.length());
                    rec.put("kind", kind);
                    rec.put("sha256", sha256Of(target));
                    downloaded.add(rec);
                    cb.onEvent("m30Progress", progressJson(i, items.size(), name, target.length(),
                        Math.max(target.length(), expectSize), doneBefore[0], Math.max(totalBytes, doneBefore[0]), "done"));
                }
                cb.onEvent("m30Downloaded", NetdiskConnector.Json.stringify(downloaded));
                // 自动衔接 M26 探测：预设合入键位；ZIP/APK 交给现有导入勾选清单
                handoffToM26(downloaded, deleteAfterImport);
            } catch (Throwable t) {
                cb.onEvent("m30Error", "\"下载失败：" + escape(t.getMessage()) + "\"（已下载分片保留，重选可断点续传）");
            } finally {
                busy.set(false);
                cb.onEvent("m30Status", statusJson());
            }
        });
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> parseItems(String json) {
        Map<String, Object> root = NetdiskConnector.Json.parseObject("{\"list\":" + json + "}");
        Object list = root.get("list");
        List<Map<String, Object>> out = new ArrayList<>();
        if (list instanceof List) {
            for (Object o : (List<Object>) list) {
                if (o instanceof Map) out.add((Map<String, Object>) o);
            }
        }
        return out;
    }

    private static List<String> singleList(String s) {
        List<String> l = new ArrayList<>();
        l.add(s);
        return l;
    }

    /** 分片 Range 续传 + 退避重试 + 本地 SHA256 校验。 */
    private File downloadOne(String dlink, String url, String id, String name, long expectSize,
                             int index, int totalIndex, long baseDone, long totalBytes) throws Exception {
        String safe = safeName(name);
        File part = new File(tmpDir, id + "_" + safe + ".part");
        File out = new File(new File(readyDir, id), safe);
        int attempt = 0;
        while (true) {
            long pos = part.isFile() ? part.length() : 0L;
            if (expectSize > 0 && pos == expectSize && out.isFile()) return out;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(url).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(15000);
                c.setReadTimeout(45000);
                c.setRequestProperty("User-Agent", NetdiskConnector.BAIDU_USER_AGENT);
                if (pos > 0) c.setRequestProperty("Range", "bytes=" + pos + "-");
                int status = c.getResponseCode();
                if (status == 401 || status == 403) {
                    // token 过期：刷新后重试（不清除分片）
                    synchronized (this) {
                        token = ensureToken(true);
                        saveToken(token);
                    }
                    url = NetdiskConnector.downloadUrl(dlink, token.accessToken);
                    throw new RetrySignal("token 已刷新");
                }
                if (NetdiskConnector.shouldRetryStatus(status)) {
                    throw new RetrySignal("官方限速/服务繁忙 HTTP " + status);
                }
                if (status != 200 && status != 206) {
                    throw new IOException("下载失败 HTTP " + status);
                }
                long appendFrom = status == 206 ? pos : 0L;
                if (status == 200 && part.exists()) part.delete();
                try (RandomAccessFile raf = new RandomAccessFile(part, "rw");
                     InputStream in = c.getInputStream()) {
                    raf.setLength(appendFrom);
                    raf.seek(appendFrom);
                    byte[] buf = new byte[64 * 1024];
                    long done = appendFrom;
                    int n;
                    long lastEmit = 0;
                    while ((n = in.read(buf)) > 0) {
                        raf.write(buf, 0, n);
                        done += n;
                        long now = System.currentTimeMillis();
                        if (now - lastEmit > 250) {
                            cb.onEvent("m30Progress", progressJson(index, totalIndex, name, done,
                                expectSize > 0 ? expectSize : Math.max(done, 1L), baseDone + (done - appendFrom),
                                Math.max(totalBytes, baseDone + (done - appendFrom)), "downloading"));
                            lastEmit = now;
                        }
                    }
                }
                long len = part.length();
                if (expectSize > 0 && len != expectSize) {
                    throw new RetrySignal("下载不完整 " + len + "/" + expectSize);
                }
                out.getParentFile().mkdirs();
                if (!part.renameTo(out)) {
                    java.nio.file.Files.move(part.toPath(), out.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                return out;
            } catch (RetrySignal e) {
                attempt++;
                if (attempt > 4) throw new IOException("重试 4 次后仍失败：" + e.getMessage());
                Thread.sleep(NetdiskConnector.backoffMs(attempt));
            } catch (IOException e) {
                attempt++;
                if (attempt > 4 || !(e.getMessage() != null && (e.getMessage().contains("timeout")
                        || e.getMessage().contains("Connection") || e.getMessage().contains("Reset")))) {
                    throw e;
                }
                Thread.sleep(NetdiskConnector.backoffMs(attempt));
            } finally {
                if (c != null) c.disconnect();
            }
        }
    }

    private static final class RetrySignal extends Exception {
        RetrySignal(String msg) { super(msg); }
    }

    /** 下载完成后自动衔接 M26：预设解码合入；ZIP/APK 探测并显示勾选清单。 */
    private void handoffToM26(List<Map<String, Object>> downloaded, boolean deleteAfterImport) throws Exception {
        if (extMgr == null) return;
        String latestZipPath = "";
        String latestZipName = "";
        for (Map<String, Object> rec : downloaded) {
            String path = String.valueOf(rec.get("path"));
            String name = String.valueOf(rec.get("name"));
            File f = new File(path);
            if (!f.isFile()) continue;
            if (NetdiskConnector.classify(name).equals("preset") || PresetConfig.isPresetName(name)) {
                byte[] raw = readAll(f);
                PresetConfig.Decoded d = extMgr.applyPresetBytes(raw, name);
                cb.onEvent("m30Preset", d.toJson());
            } else {
                ExtSlotManager.ProbeResult pr = extMgr.probeAny(f.toPath());
                latestZipPath = path;
                latestZipName = name;
                cb.onEvent("m30Probe", ExtSlotManager.probeJson(pr));
            }
        }
        if (!latestZipPath.isEmpty()) {
            cb.onEvent("m30Ready", "{\"name\":\"" + escape(latestZipName)
                + "\",\"path\":\"" + escape(latestZipPath) + "\",\"deleteAfterImport\":" + deleteAfterImport + "}");
        }
    }

    /** 导入成功后清理网盘下载缓存（用户勾选时才调用）。 */
    public void cleanCache() {
        deleteRecursive(tmpDir);
        deleteRecursive(readyDir);
        tmpDir.mkdirs();
        readyDir.mkdirs();
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRecursive(k);
        f.delete();
    }

    private synchronized NetdiskConnector.Token ensureToken() throws IOException {
        return ensureToken(false);
    }

    private synchronized NetdiskConnector.Token ensureToken(boolean force) throws IOException {
        if (token == null) throw new IOException("尚未完成网盘授权");
        if (force || token.needsRefresh()) {
            if (token.refreshToken.isEmpty()) throw new IOException("授权已过期且无 refresh_token，请重新连接");
            token = NetdiskConnector.refreshToken(new Transport(), appKey, secretKey, token.refreshToken);
            saveToken(token);
        }
        return token;
    }

    private void saveToken(NetdiskConnector.Token tk) throws IOException {
        writeEncrypted(new File(baseDir, FILE_TOKEN), tk.toJson().getBytes(StandardCharsets.UTF_8));
    }

    private void loadToken() throws Exception {
        File f = new File(baseDir, FILE_TOKEN);
        if (!f.isFile()) return;
        byte[] plain = readEncrypted(f);
        token = NetdiskConnector.Token.fromJson(new String(plain, StandardCharsets.UTF_8));
    }

    private void loadCredentials() throws Exception {
        File f = new File(baseDir, FILE_CREDS);
        if (!f.isFile()) return;
        Map<String, Object> m = NetdiskConnector.Json.parseObject(
            new String(readEncrypted(f), StandardCharsets.UTF_8));
        appKey = String.valueOf(m.get("appKey") == null ? "" : m.get("appKey"));
        secretKey = String.valueOf(m.get("secretKey") == null ? "" : m.get("secretKey"));
    }

    /** AndroidKeyStore 硬件绑定 AES-GCM 加密；私钥永不离开设备，密文只在私有目录。 */
    private SecretKey key() throws IOException {
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            SecretKey existing = (SecretKey) ks.getKey(KEY_ALIAS, null);
            if (existing != null) return existing;
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
            return kg.generateKey();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("AndroidKeyStore 不可用：" + e.getMessage());
        }
    }

    private void writeEncrypted(File f, byte[] plain) throws IOException {
        try {
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            byte[] ct = c.doFinal(plain);
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(iv);
                out.write(ct);
            }
            f.setReadable(false, false);
            f.setReadable(true, true);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("本机凭据加密失败：" + e.getMessage());
        }
    }

    private byte[] readEncrypted(File f) throws IOException {
        try {
            byte[] all = readAll(f);
            if (all.length < 28) throw new IOException("凭据文件损坏");
            byte[] iv = new byte[12];
            System.arraycopy(all, 0, iv, 0, 12);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            return c.doFinal(all, 12, all.length - 12);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("本机凭据解密失败：" + e.getMessage());
        }
    }

    private static byte[] readAll(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f); ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bos.write(b, 0, n);
            return bos.toByteArray();
        }
    }

    private static String sha256Of(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) md.update(b, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte x : md.digest()) sb.append(String.format("%02x", x & 0xff));
        return sb.toString();
    }

    private static String safeName(String name) {
        String s = String.valueOf(name == null ? "" : name).replace('\\', '/');
        int slash = s.lastIndexOf('/');
        if (slash >= 0) s = s.substring(slash + 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '.' || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '-' || c > 0x7f) sb.append(c);
            else sb.append('_');
        }
        String out = sb.toString();
        return out.isEmpty() ? "package.zip" : out;
    }

    private static String progressJson(int index, int total, String name, long done,
                                       long totalItem, long doneAll, long totalAll, String phase) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("index", index + 1);
        m.put("count", total);
        m.put("name", name);
        m.put("done", done);
        m.put("total", Math.max(totalItem, done));
        m.put("doneAll", doneAll);
        m.put("totalAll", Math.max(totalAll, doneAll));
        m.put("phase", phase);
        return NetdiskConnector.Json.stringify(m);
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }

    public void shutdown() {
        authCancel.set(true);
        exec.shutdownNow();
    }

    /** 直连官方域名的传输层，关闭自动跳转并逐个校验重定向目标，杜绝任意 URL 请求。 */
    private static final class Transport implements NetdiskConnector.HttpTransport {
        @Override
        public String request(String method, String url, Map<String, String> headers, byte[] body) throws IOException {
            String current = url;
            for (int hop = 0; hop < 4; hop++) {
                URL u = new URL(current);
                if (!NetdiskConnector.isAllowedHost(u.getHost())) {
                    throw new IOException("拒绝访问非官方域名：" + u.getHost());
                }
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setRequestMethod(method);
                if (headers != null) {
                    for (Map.Entry<String, String> e : headers.entrySet()) {
                        c.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
                if (body != null) {
                    c.setDoOutput(true);
                    try (OutputStream out = c.getOutputStream()) { out.write(body); }
                }
                int status = c.getResponseCode();
                if (status >= 300 && status < 400) {
                    String loc = c.getHeaderField("Location");
                    c.disconnect();
                    if (loc == null) throw new IOException("官方接口重定向缺少 Location");
                    current = new URL(new URL(current), loc).toString();
                    continue;
                }
                InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
                String text = "";
                if (in != null) {
                    try (InputStream si = in; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                        byte[] b = new byte[8192];
                        int n;
                        while ((n = si.read(b)) > 0) bos.write(b, 0, n);
                        text = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    }
                }
                c.disconnect();
                if (status < 200 || status >= 300) {
                    throw new NetdiskConnector.HttpStatusException(status, text);
                }
                return text;
            }
            throw new IOException("官方接口重定向次数超限");
        }
    }
}
