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
import java.util.LinkedHashSet;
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
        root.addView(glView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        hallWeb = new WebView(this);
        hallWeb.setBackgroundColor(0xFF070504);
        WebSettings ws = hallWeb.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowFileAccessFromFileURLs(true);
        ws.setAllowUniversalAccessFromFileURLs(false);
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
        hallWeb.loadUrl("file:///android_asset/orig_guofeng/index.html");

        try {
            android.view.Window window = getWindow();
            if (window != null && android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowManager.LayoutParams lp = window.getAttributes();
                lp.preferredRefreshRate = 120f;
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
                startActivityForResult(Intent.createChooser(i, "选择无名杀扩展包 ZIP"), REQ_EXT_ZIP);
            } catch (Throwable t) {
                postExtError("无法打开文件选择器：" + t.getMessage());
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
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
                File zip = resolveZipFile(uri);
                ExtSlotManager.ProbeResult pr = extMgr.probe(zip.toPath());
                extZipFile = zip;
                postExt("probe", ExtSlotManager.probeJson(pr));
            } catch (Throwable t) {
                releaseZipHandle(false);
                postExtError("探测失败：" + t.getMessage());
            }
        });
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
        if (extZipFile == null || !extZipFile.isFile()) {
            postExtError("请先选择扩展包 ZIP 并等待探测完成");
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
        final String zipPath = extZipFile.getAbsolutePath();
        postExt("progress", "{\"name\":\"\",\"done\":0,\"total\":0,\"files\":0,\"totalFiles\":0}");
        extExec.execute(() -> {
            try {
                ExtSlotManager.InstallReport rep = extMgr.install(new File(zipPath).toPath(), want,
                        (name, done, total, df, tf) -> postExt("progress",
                                "{\"name\":\"" + esc(name) + "\",\"done\":" + done + ",\"total\":" + total
                                        + ",\"files\":" + df + ",\"totalFiles\":" + tf + "}"),
                        extCancel);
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
