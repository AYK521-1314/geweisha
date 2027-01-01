package com.sgsreplica.game;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.sgsreplica.core.extslot.ExtSlotManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipFile;

/**
 * 戈帷杀 Android 横屏原生入口。
 *
 * <p>默认原创国风大厅直接使用样张 v2 原样 HTML/CSS（WebView 渲染，1:1 不重画），
 * 真实身份局与原 7 套开源 UI 由 libGDX 1.14.2 原生层承接，二者由 GeweishaBridge 切换。
 *
 * <p>V1 扩展插槽：设置 → 扩展管理可从用户设备导入无名杀格式扩展（ZIP 内 extension/&lt;名&gt;/extension.js），
 * 只落本机扩展目录，不内置任何官方素材、不自动启用、不连官方域名。
 */
public final class AndroidLauncher extends AndroidApplication {
    private static final int REQ_EXT_ZIP = 8801;
    private static final int REQ_EXT_DIR = 8802;
    private static final long EXT_COPY_LIMIT = 1536L * 1024 * 1024;

    private WebView hallWeb;
    private AndroidHallGame game;

    // ================= V1 扩展插槽状态 =================
    private ExtSlotManager extMgr;
    private ExecutorService extExec;
    private File extZipFile;
    private android.os.ParcelFileDescriptor extPfd;
    private File extTempCopy;
    private final AtomicBoolean extCancel = new AtomicBoolean(false);
    private final AtomicBoolean extBusy = new AtomicBoolean(false);
    // 三源导入状态：ZIP / 懒人包 APK（双层解析）/ SAF 目录
    private String extSourceName = "";
    private boolean extSafMode;
    private android.net.Uri extSafTree;
    private ExtSlotManager.ProbeResult extLastProbe;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            File base = new File(getExternalFilesDir(null) != null ? getExternalFilesDir(null) : getFilesDir(), "noname");
            extMgr = new ExtSlotManager(new File(base, "extension").toPath());
            extExec = Executors.newSingleThreadExecutor();
        } catch (Throwable t) {
            android.util.Log.e("Geweisha", "扩展插槽初始化失败", t);
        }

        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useAccelerometer = false;
        config.useCompass = false;
        config.useImmersiveMode = true;
        game = new AndroidHallGame();
        View glView;
        try {
            glView = initializeForView(game, config);
        } catch (Throwable t) {
            android.util.Log.e("Geweisha", "Android 原生引擎启动失败", t);
            android.widget.Toast.makeText(this, "启动失败：" + t.getMessage(),
                android.widget.Toast.LENGTH_LONG).show();
            return;
        }

        FrameLayout root = new FrameLayout(this);
        // M25b: 不做系统栏/刘海避让推挤，内容区完整铺满屏幕，避免左侧黑边 + 右侧裁切
        root.setFitsSystemWindows(false);
        root.addView(glView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        hallWeb = new WebView(this);
        hallWeb.setBackgroundColor(0xFF070504);
        WebSettings ws = hallWeb.getSettings();
        ws.setJavaScriptEnabled(true);
        // M25b: WebView 视口与可见 CSS 像素 1:1，禁止宽视口/概览缩放引入单侧偏移
        ws.setUseWideViewPort(false);
        ws.setLoadWithOverviewMode(false);
        hallWeb.setInitialScale(0);
        ws.setAllowFileAccess(true);
        ws.setAllowFileAccessFromFileURLs(true);
        ws.setAllowUniversalAccessFromFileURLs(false);
        ws.setSupportZoom(false);
        ws.setBuiltInZoomControls(false);
        ws.setTextZoom(100);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_NO_CACHE);
        hallWeb.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return !url.startsWith("file:///android_asset/");
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                // 安全红线：大厅 WebView 网络层拦截官方域名（扩展/页面均不可私自连官服）
                try {
                    String host = req.getUrl() == null ? "" : String.valueOf(req.getUrl().getHost());
                    if (blockedHost(host)) {
                        return new WebResourceResponse("text/plain", "utf-8", 403, "Blocked", null, null);
                    }
                } catch (Throwable ignored) {
                    // 拦截失败不阻断本地页面
                }
                return null;
            }
        });
        hallWeb.addJavascriptInterface(new GeweishaBridge(this, game), "GeweishaBridge");
        hallWeb.setFitsSystemWindows(false);
        root.addView(hallWeb, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        hallWeb.bringToFront();
        setContentView(root);

        AndroidHallGame.setHost(new AndroidHallGame.Host() {
            @Override
            public void showHallWebView(boolean show) {
                runOnUiThread(() -> hallWeb.setVisibility(show ? View.VISIBLE : View.GONE));
            }

            @Override
            public void returnToHall() {
                runOnUiThread(() -> {
                    hallWeb.setVisibility(View.VISIBLE);
                    hallWeb.evaluateJavascript("window.Geweisha && window.Geweisha.onReturn()", null);
                });
            }
        });
        // M22：默认大厅直接使用 tangyeyu/shousha-ui-wumingsha 真实大厅（A 类非官方部分）
        hallWeb.loadUrl("file:///android_asset/shousha_lobby/index.html");

        try {
            android.view.Window window = getWindow();
            if (window != null && android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowManager.LayoutParams lp = window.getAttributes();
                lp.preferredRefreshRate = 120f;
                window.setAttributes(lp);
            }
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.view.WindowManager.LayoutParams lp = window.getAttributes();
                // M25b: 横屏刘海短边允许内容延伸入 safe-area，禁止系统把内容整体右推
                lp.layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                window.setAttributes(lp);
            }
        } catch (RuntimeException ignored) {
            // 60Hz 设备自动回落稳定 60fps。
        }
    }

    private static boolean blockedHost(String host) {
        if (host == null) {
            return false;
        }
        String h = host.toLowerCase();
        return h.endsWith("sanguosha.com") || h.endsWith("sanguosha.cn");
    }

    // ================= V1 扩展插槽：文件选择 / 探测 / 安装 =================

    /** 扩展管理页首屏数据：状态条 + 已安装清单。 */
    String extStateJson() {
        if (extMgr == null) {
            return "{\"status\":{\"installed\":0,\"enabled\":0,\"usedBytes\":0,\"lastInstallAt\":0},\"list\":[]}";
        }
        return "{\"status\":" + extMgr.statusJson() + ",\"list\":" + extMgr.listJson() + "}";
    }

    void extPickZip() {
        runOnUiThread(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(Intent.createChooser(i, "选择扩展包（ZIP / 懒人包 APK）"), REQ_EXT_ZIP);
            } catch (Throwable t) {
                postExtError("无法打开文件选择器：" + t.getMessage());
            }
        });
    }

    /** 从文件夹导入：SAF 目录树，遍历元数据定位 extension/ 段，只复制勾选扩展（流式直写，不双倍占空间）。 */
    void extPickDir() {
        runOnUiThread(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                startActivityForResult(i, REQ_EXT_DIR);
            } catch (Throwable t) {
                postExtError("无法打开目录选择器：" + t.getMessage());
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXT_DIR) {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                postExtError("已取消选择目录");
                return;
            }
            if (extMgr == null) {
                postExtError("扩展插槽不可用");
                return;
            }
            final android.net.Uri tree = data.getData();
            extExec.execute(() -> {
                try {
                    extSafMode = true;
                    extSafTree = tree;
                    extZipFile = null;
                    extSourceName = "文件夹导入";
                    List<String> names = new java.util.ArrayList<>();
                    java.util.Map<String, Long> sizes = new java.util.LinkedHashMap<>();
                    walkTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree), "",
                            (rel, size, doc, isDir) -> {
                                if (!isDir && rel.contains("extension/")) {
                                    names.add(rel);
                                    sizes.put(rel, size);
                                }
                            });
                    ExtSlotManager.ProbeResult pr = extMgr.probeFromManifest(displayName(tree), names, sizes);
                    extLastProbe = pr;
                    postExt("probe", ExtSlotManager.probeJson(pr));
                } catch (Throwable t) {
                    extSafMode = false;
                    extSafTree = null;
                    extLastProbe = null;
                    postExtError("目录探测失败：" + t.getMessage());
                }
            });
            return;
        }
        if (requestCode != REQ_EXT_ZIP) {
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            postExtError("已取消选择扩展包");
            return;
        }
        final Uri uri = data.getData();
        if (extMgr == null) {
            postExtError("扩展插槽不可用");
            return;
        }
        extExec.execute(() -> {
            try {
                releaseZipHandle(false);
                File src = resolveZipFile(uri);
                extSourceName = displayName(uri);
                extSafMode = false;
                extSafTree = null;
                ExtSlotManager.ProbeResult pr = extMgr.probeAny(src.toPath());
                extZipFile = src;
                extLastProbe = pr;
                postExt("probe", ExtSlotManager.probeJson(pr));
            } catch (Throwable t) {
                releaseZipHandle(false);
                extLastProbe = null;
                postExtError("探测失败：" + t.getMessage());
            }
        });
    }

    // ================= SAF 目录树遍历 =================

    /** 目录树条目回调。 */
    private interface TreeEntry {
        void on(String rel, long size, Uri doc, boolean isDir) throws Exception;
    }

    private void walkTree(Uri treeUri, String docId, String rel, TreeEntry cb) throws Exception {
        walkTree(treeUri, docId, rel, cb, new int[] {0});
    }

    private void walkTree(Uri treeUri, String docId, String rel, TreeEntry cb, int[] counter) throws Exception {
        if (counter[0]++ > 200_000) {
            throw new IllegalStateException("目录条目过多（超过 20 万），请改用 ZIP 导入或分目录导入");
        }
        Uri kids = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
        String[] cols = {
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
                android.provider.DocumentsContract.Document.COLUMN_SIZE};
        try (android.database.Cursor c = getContentResolver().query(kids, cols, null, null, null)) {
            if (c == null) {
                return;
            }
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                long size = c.isNull(3) ? 0L : c.getLong(3);
                boolean dir = android.provider.DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                String childRel = rel.isEmpty() ? name : rel + "/" + name;
                if (dir) {
                    walkTree(treeUri, id, childRel, cb, counter);
                } else {
                    cb.on(childRel, size,
                            android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, id), false);
                }
            }
        }
    }

    private String displayName(Uri uri) {
        try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if (i >= 0 && c.getString(i) != null && !c.getString(i).isEmpty()) {
                    return c.getString(i);
                }
            }
        } catch (Throwable ignored) {
            // 回退到路径名
        }
        String p = uri.getPath();
        return p == null ? "导入来源" : new File(p).getName();
    }

    /**
     * 把 SAF Uri 变成可读 File：file:// 直取；SAF 优先 /proc/self/fd/N（不复制大包）；
     * 不行时回退复制到 cache（上限 1.5GB）。
     */
    private File resolveZipFile(Uri uri) throws Exception {
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            return new File(uri.getPath());
        }
        try {
            android.os.ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(uri, "r");
            if (pfd != null) {
                File fdFile = new File("/proc/self/fd/" + pfd.getFd());
                try (ZipFile zf = new ZipFile(fdFile)) {
                    extPfd = pfd;
                    return fdFile;
                } catch (Exception e) {
                    try {
                        pfd.close();
                    } catch (Exception ignored) {
                        // 关闭失败忽略
                    }
                }
            }
        } catch (Throwable ignored) {
            // 走复制回退
        }
        File cache = new File(getCacheDir(), "ext_import.zip");
        long total = 0;
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(cache)) {
            if (in == null) {
                throw new IllegalStateException("无法读取所选文件");
            }
            byte[] buf = new byte[256 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > EXT_COPY_LIMIT) {
                    throw new IllegalStateException("扩展包过大（超过 1.5GB），无法复制到缓存；请用系统文件管理器选择本地 ZIP");
                }
                out.write(buf, 0, n);
            }
        }
        extTempCopy = cache;
        return cache;
    }

    private void releaseZipHandle(boolean clearZip) {
        try {
            if (extTempCopy != null) {
                //noinspection ResultOfMethodCallIgnored
                extTempCopy.delete();
                extTempCopy = null;
            }
        } catch (Throwable ignored) {
            // 忽略
        }
        try {
            if (extPfd != null) {
                extPfd.close();
                extPfd = null;
            }
        } catch (Throwable ignored) {
            // 忽略
        }
        if (clearZip) {
            extZipFile = null;
        }
    }

    void extInstall(String namesCsv) {
        if (extMgr == null) {
            postExtError("扩展插槽不可用");
            return;
        }
        if (extSafMode && extSafTree == null) {
            postExtError("请先选择导入目录并等待探测完成");
            return;
        }
        if (!extSafMode && (extZipFile == null || !extZipFile.isFile())) {
            postExtError("请先选择扩展包（ZIP / 懒人包 APK）并等待探测完成");
            return;
        }
        if (!extBusy.compareAndSet(false, true)) {
            postExtError("正在导入中，请稍候");
            return;
        }
        extCancel.set(false);
        final Set<String> want = new LinkedHashSet<>();
        if (namesCsv != null) {
            for (String s : namesCsv.split(",")) {
                String v = s.trim();
                if (!v.isEmpty()) {
                    want.add(v);
                }
            }
        }
        final boolean saf = extSafMode;
        final String srcName = extSourceName;
        final String srcPath = extZipFile == null ? "" : extZipFile.getAbsolutePath();
        postExt("progress", "{\"name\":\"\",\"done\":0,\"total\":0,\"files\":0,\"totalFiles\":0}");
        extExec.execute(() -> {
            try {
                ExtSlotManager.InstallReport rep;
                if (saf) {
                    rep = installSaf(want, srcName);
                } else {
                    rep = extMgr.installAny(new File(srcPath).toPath(), want,
                            (name, done, total, df, tf) -> postExt("progress",
                                    "{\"name\":\"" + esc(name) + "\",\"done\":" + done + ",\"total\":" + total
                                            + ",\"files\":" + df + ",\"totalFiles\":" + tf + "}"),
                            extCancel);
                }
                postExt("done", ExtSlotManager.reportJson(rep));
                releaseZipHandle(true);
            } catch (Throwable t) {
                postExtError("安装失败：" + t.getMessage());
            } finally {
                extBusy.set(false);
                postExtState();
            }
        });
    }

    /**
     * SAF 目录源安装：二次遍历文档树，把勾选扩展的文件流式直写 root/.tmp_&lt;名&gt;/，
     * 完成后交给 commitStaged 校验落盘；全程可取消、失败清理暂存。
     */
    private ExtSlotManager.InstallReport installSaf(Set<String> want, String srcName) throws Exception {
        ExtSlotManager.ProbeResult pr = extLastProbe;
        if (pr == null) {
            throw new IllegalStateException("探测结果已失效，请重新选择目录");
        }
        Map<String, ExtSlotManager.ProbeItem> wanted = new LinkedHashMap<>();
        final long[] need = {0};
        final int[] totalFiles = {0};
        for (ExtSlotManager.ProbeItem it : pr.items) {
            if (want.contains(it.name)) {
                wanted.put(it.name, it);
                need[0] += it.bytes;
                totalFiles[0] += (int) it.files;
            }
        }
        if (wanted.isEmpty()) {
            throw new IllegalStateException("勾选的扩展不在该目录中");
        }
        extMgr.clearStaged(wanted.keySet());
        String base = pr.prefix + "extension/";
        long[] doneBytes = {0};
        int[] doneFiles = {0};
        boolean[] cancelled = {false};
        java.nio.file.Path rootPath = extMgr.root();
        walkTree(extSafTree, android.provider.DocumentsContract.getTreeDocumentId(extSafTree), "",
                (rel, size, doc, isDir) -> {
                    if (isDir || cancelled[0] || extCancel.get()) {
                        if (extCancel.get()) {
                            cancelled[0] = true;
                        }
                        return;
                    }
                    if (!rel.startsWith(base)) {
                        return;
                    }
                    String rest = rel.substring(base.length());
                    int slash = rest.indexOf('/');
                    if (slash <= 0) {
                        return;
                    }
                    String extName = rest.substring(0, slash);
                    if (!wanted.containsKey(extName)) {
                        return;
                    }
                    String rel2 = rest.substring(slash + 1);
                    if (!ExtSlotManager.safeRelative(rel2)) {
                        return;
                    }
                    java.nio.file.Path target = rootPath.resolve(".tmp_" + extName).resolve(rel2).normalize();
                    if (!target.startsWith(rootPath) || !target.startsWith(rootPath.resolve(".tmp_" + extName))) {
                        return;
                    }
                    java.nio.file.Path parent = target.getParent();
                    if (parent != null) {
                        java.nio.file.Files.createDirectories(parent);
                    }
                    long written = 0;
                    try (InputStream in = getContentResolver().openInputStream(doc);
                         java.io.FileOutputStream out = new java.io.FileOutputStream(target.toFile())) {
                        if (in == null) {
                            throw new IllegalStateException("无法读取：" + rel);
                        }
                        byte[] buf = new byte[256 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            written += n;
                        }
                    }
                    doneFiles[0]++;
                    doneBytes[0] += written;
                    postExt("progress", "{\"name\":\"" + esc(extName) + "\",\"done\":" + doneBytes[0]
                            + ",\"total\":" + need[0] + ",\"files\":" + doneFiles[0] + ",\"totalFiles\":"
                            + totalFiles[0] + "}");
                });
        if (cancelled[0] || extCancel.get()) {
            extMgr.clearStaged(wanted.keySet());
            ExtSlotManager.InstallReport rep = new ExtSlotManager.InstallReport();
            rep.cancelled = true;
            return rep;
        }
        return extMgr.commitStaged(wanted.keySet(), srcName, wanted);
    }

    void extCancel() {
        extCancel.set(true);
    }

    void extSetEnabled(String name, boolean on) {
        if (extMgr == null) {
            postExtError("扩展插槽不可用");
            return;
        }
        if (extMgr.setEnabled(name, on)) {
            postExtState();
        } else {
            postExtError(extMgr.lastError());
        }
    }

    void extMove(String name, int delta) {
        if (extMgr != null && extMgr.move(name, delta)) {
            postExtState();
        }
    }

    void extUninstall(String name) {
        if (extMgr == null) {
            postExtError("扩展插槽不可用");
            return;
        }
        if (extMgr.uninstall(name)) {
            postExtState();
        } else {
            postExtError("未找到扩展：" + name);
        }
    }

    void extRollback(String name) {
        if (extMgr == null) {
            postExtError("扩展插槽不可用");
            return;
        }
        if (extMgr.rollback(name)) {
            postExtState();
        } else {
            postExtError(extMgr.lastError());
        }
    }

    private void postExt(String type, String dataJson) {
        final String script = "window.Geweisha&&window.Geweisha.onExt&&window.Geweisha.onExt({\"type\":\""
                + type + "\",\"data\":" + dataJson + "});";
        runOnUiThread(() -> {
            if (hallWeb != null) {
                hallWeb.evaluateJavascript(script, null);
            }
        });
    }

    private void postExtError(String msg) {
        final String script = "window.Geweisha&&window.Geweisha.onExt&&window.Geweisha.onExt({\"type\":\"error\",\"message\":\""
                + esc(msg) + "\"});";
        runOnUiThread(() -> {
            if (hallWeb != null) {
                hallWeb.evaluateJavascript(script, null);
            }
        });
    }

    private void postExtState() {
        if (extMgr == null) {
            return;
        }
        final String script = "window.Geweisha&&window.Geweisha.onExt&&window.Geweisha.onExt({\"type\":\"state\",\"data\":"
                + extStateJson() + "});";
        runOnUiThread(() -> {
            if (hallWeb != null) {
                hallWeb.evaluateJavascript(script, null);
            }
        });
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c == '\n') {
                sb.append("\\n");
            } else if (c == '\r') {
                sb.append("\\r");
            } else if (c >= 0x20) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    @Override
    protected void onDestroy() {
        AndroidHallGame.setHost(null);
        releaseZipHandle(true);
        if (extExec != null) {
            extExec.shutdownNow();
            extExec = null;
        }
        if (hallWeb != null) {
            hallWeb.removeJavascriptInterface("GeweishaBridge");
            hallWeb.destroy();
            hallWeb = null;
        }
        super.onDestroy();
    }
}
