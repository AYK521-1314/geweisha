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
import com.sgsreplica.core.extslot.ExtensionCompat;
import com.sgsreplica.core.extslot.ExtSlotManager;
import com.sgsreplica.core.extslot.PresetConfig;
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
public class AndroidLauncher extends AndroidApplication {
    private static final int REQ_EXT_ZIP = 8801;
    private static final int REQ_EXT_DIR = 8802;
    private static final int REQ_EXT_PRESET = 8803;
    private static final int REQ_EXT_FILES = 8804;
    private static final String PREF_SAF = "geweisha_saf";
    private static final String KEY_SAF_TREE = "last_tree_uri";

    private WebView hallWeb;
    private AndroidHallGame game;

    // ================= V1/M26 扩展插槽状态 =================
    private ExtSlotManager extMgr;
    /** 本次探测到的设置预设（0.75 MB base64 JSON，含键位）；安装时合入 lib.config。 */
    private String extPresetEntry = "";
    private byte[] extPresetBytes;
    private boolean extPresetApplied;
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
    /** M26b：持久化已授权的 SAF 目录，下次免选文件夹直接探测。 */
    private android.net.Uri savedSafTree;
    private ExtSlotManager.ProbeResult extLastProbe;
    /** M30：百度网盘官方开放平台连接器（本机私有目录加密 token，直连官方 API）。 */
    private NetdiskAndroid m30;
    private volatile boolean m30CleanAfterImport;
    /** M32：CloudBase Bearer 仅内存，不落盘、不回传 WebView。 */
    private volatile com.sgsreplica.core.extslot.CloudBaseAccount.Session m32Session;
    private volatile String m32AccountJson = "{\"loggedIn\":false}";

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // M33：主入口已装上游 1.25 GB 原生本体即直接进游戏，不加载旧大厅、不要求先选扩展包；
        // 扩展导入为可选增量，走桌面「戈帷杀 · 扩展中心」独立入口。
        final boolean consoleOnly = getIntent() != null && (
                getIntent().getBooleanExtra("geweisha_console", false)
                        || this instanceof ExtConsoleLauncher);
        if (!consoleOnly) {
            Intent body = bodyLaunchIntent();
            if (body != null) {
                showCreditsThen(body);
                return;
            }
            new android.app.AlertDialog.Builder(this)
                .setTitle("尚未安装上游本体")
                .setMessage("戈帷杀是薄壳容器，游戏本体为 libnoname/noname v1.11.7（1.25 GB）。装好后打开本图标会直接进入游戏；扩展导入只是可选增量，不导也能玩。")
                .setPositiveButton("下载上游本体", (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://github.com/libnoname/noname/releases/download/v1.11.7/noname.android.apk")));
                    } catch (Throwable ignored) {
                        // 无浏览器时保持对话框
                    }
                    finish();
                })
                .setNeutralButton("进入扩展中心", (d, w) -> {
                    Intent ci = new Intent(this, ExtConsoleLauncher.class);
                    ci.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(ci);
                    finish();
                })
                .setNegativeButton("退出", (d, w) -> finish())
                .setCancelable(false)
                .show();
            return;
        }
        try {
            // M26 / HarmonyOS 7：全程应用私有内部目录，不申请外部存储权限，不走共享目录交换。
            File base = new File(getFilesDir(), "noname");
            extMgr = new ExtSlotManager(new File(base, "extension").toPath());
            // M26：导入的 UI / 皮肤 / 主题扩展默认启用，重载后直接呈现夜雨形态
            extMgr.setAutoEnableUiExtensions(true);
            // M32：预填腾讯云 CloudBase 云托管联机地址到 lib.config（本体联机入口直接读取，用户可改）
            PresetConfig.ensureOnlineDefaults(base.toPath());
            extExec = Executors.newSingleThreadExecutor();
            savedSafTree = loadSavedTree();
            m30 = new NetdiskAndroid(this, extMgr, this::onM30Event);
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
        // M33：扩展中心入口加载五页自有 UI；主入口已在上方直进本体，不再显示旧大厅
        hallWeb.loadUrl(consoleOnly
                ? "file:///android_asset/m26_import/index.html"
                : "file:///android_asset/shousha_lobby/index.html");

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
        boolean hasTree = savedTreeUsable();
        boolean bodyInstalled = bodyInstalled();
        if (extMgr == null) {
            return "{\"status\":{\"installed\":0,\"enabled\":0,\"usedBytes\":0,\"lastInstallAt\":0},"
                + "\"list\":[],\"savedTree\":" + hasTree + ",\"bodyInstalled\":" + bodyInstalled + "}";
        }
        return "{\"status\":" + extMgr.statusJson() + ",\"list\":" + extMgr.listJson()
                + ",\"preset\":" + (extMgr.lastPresetJson().isEmpty() ? "null" : extMgr.lastPresetJson())
                + ",\"savedTree\":" + hasTree + ",\"bodyInstalled\":" + bodyInstalled + "}";
    }

    private boolean bodyInstalled() {
        try {
            getPackageManager().getPackageInfo("com.libnoname.noname", 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private android.net.Uri loadSavedTree() {
        try {
            android.content.SharedPreferences p = getSharedPreferences(PREF_SAF, MODE_PRIVATE);
            String raw = p.getString(KEY_SAF_TREE, "");
            if (raw == null || raw.isEmpty()) return null;
            android.net.Uri u = android.net.Uri.parse(raw);
            for (android.content.UriPermission perm : getContentResolver().getPersistedUriPermissions()) {
                if (perm.getUri().equals(u) && perm.isReadPermission()) {
                    return u;
                }
            }
            return null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private boolean savedTreeUsable() {
        if (savedSafTree == null) {
            savedSafTree = loadSavedTree();
        }
        if (savedSafTree == null) return false;
        try {
            for (android.content.UriPermission perm : getContentResolver().getPersistedUriPermissions()) {
                if (perm.getUri().equals(savedSafTree) && perm.isReadPermission()) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // 授权已失效
        }
        return false;
    }

    private void rememberTree(android.net.Uri tree) {
        try {
            getContentResolver().takePersistableUriPermission(
                    tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            savedSafTree = tree;
            getSharedPreferences(PREF_SAF, MODE_PRIVATE).edit()
                    .putString(KEY_SAF_TREE, tree.toString()).apply();
        } catch (Throwable ignored) {
            // 部分系统不允许持久化授权，仅本次会话可用
        }
    }

    /** 目录树初始位置指向可授权子目录（Download），避开系统禁止授权的手机根目录。 */
    private android.net.Uri initialTreeUri() {
        if (savedTreeUsable()) return savedSafTree;
        try {
            return android.provider.DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:Download");
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** M26b：免选文件夹，直接用上次已授权目录重新探测（"直接进"）。 */
    void extProbeSavedDir() {
        if (!savedTreeUsable()) {
            postExtError("尚无已记住的文件夹授权，请先选一次 Download 等具体子目录");
            return;
        }
        probeTree(savedSafTree);
    }

    /** M26b：目录树被系统限制时的兜底——直接多选扩展包/预设文件，不触发根目录树授权。 */
    void extPickFiles() {
        runOnUiThread(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, initialTreeUri());
                }
                startActivityForResult(Intent.createChooser(i, "直接勾选扩展包（ZIP / 懒人包 APK / 设置预设）"),
                        REQ_EXT_FILES);
            } catch (Throwable t) {
                postExtError("无法打开文件选择器：" + t.getMessage());
            }
        });
    }

    /** M26：系统文件选择器（SAF 优先，鸿蒙 7 同样可用；只读取，不要求存储权限）。 */
    void extPickZip() {
        runOnUiThread(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.putExtra(android.content.Intent.EXTRA_ALLOW_MULTIPLE, false);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, initialTreeUri());
                }
                try {
                    startActivityForResult(Intent.createChooser(i, "选择扩展包（ZIP / 懒人包 APK）"), REQ_EXT_ZIP);
                } catch (Throwable openDocErr) {
                    Intent get = new Intent(Intent.ACTION_GET_CONTENT);
                    get.setType("*/*");
                    get.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(Intent.createChooser(get, "选择扩展包（ZIP / 懒人包 APK）"), REQ_EXT_ZIP);
                }
            } catch (Throwable t) {
                postExtError("无法打开文件选择器：" + t.getMessage());
            }
        });
    }

    /** 单独选择「无名杀 - 数据」设置预设文件（0.75 MB base64 JSON，含键位）。 */
    void extPickPreset() {
        runOnUiThread(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("*/*");
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, initialTreeUri());
                }
                startActivityForResult(Intent.createChooser(i, "选择无名杀设置预设（含键位）"), REQ_EXT_PRESET);
            } catch (Throwable t) {
                postExtError("无法打开设置预设选择器：" + t.getMessage());
            }
        });
    }

    /** 打开 M26 一键导入页。 */
    void extOpenPanel() {
        if (hallWeb != null) {
            hallWeb.loadUrl("file:///android_asset/m26_import/index.html");
        }
    }

    /** 从导入页返回默认大厅。 */
    void extReturn() {
        if (hallWeb != null) {
            hallWeb.loadUrl("file:///android_asset/shousha_lobby/index.html");
        }
    }

    /** M27：本端已启用扩展清单（名称+版本+类别）JSON。 */
    String extRosterJson() {
        try {
            return ExtensionCompat.buildLocalRosterJson(extMgr);
        } catch (Throwable t) {
            return "[]";
        }
    }

    /** M27：联机入口初始化信息（默认/已保存服务端地址、本机联机 key、本体安装状态）。 */
    String extOnlineInfoJson() {
        String server;
        String key;
        try {
            File base = new File(getFilesDir(), "noname");
            server = PresetConfig.readOnlineServer(base.toPath());
            key = PresetConfig.readConfigValue(base.toPath(), "noname_0.9_key");
        } catch (Throwable t) {
            server = PresetConfig.DEFAULT_ONLINE_SERVER;
            key = "";
        }
        if (key.isEmpty()) {
            key = "gw" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        }
        boolean bodyInstalled = false;
        try {
            getPackageManager().getPackageInfo("com.libnoname.noname", 0);
            bodyInstalled = true;
        } catch (Throwable ignored) {
            // 未安装官方本体
        }
        return "{\"defaultServer\":\"" + ExtSlotManager.escape(PresetConfig.DEFAULT_ONLINE_SERVER)
            + "\",\"server\":\"" + ExtSlotManager.escape(server)
            + "\",\"onlineKey\":\"" + ExtSlotManager.escape(key)
            + "\",\"cloudbaseEnvId\":\"relative-catshark-d8d9pidcf8c875\""
            + ",\"cloudbaseApiBase\":\"https://relative-catshark-d8d9pidcf8c875.api.tcloudbasegateway.com\""
            + ",\"bodyInstalled\":" + bodyInstalled + "}";
    }

    /** M27：保存用户填写的联机服务端地址（同时供薄壳与本体 v1.11.7 读取）。 */
    void extOnlineSetServer(String url) {
        try {
            PresetConfig.setOnlineServer(new File(getFilesDir(), "noname").toPath(), url);
            postExt("state", "{}");
        } catch (Throwable t) {
            postExtError("保存联机地址失败：" + t.getMessage());
        }
    }

    /** M27：房间扩展一致性比对（仅 gameplay 差异告警；皮肤/语音不拦截）。 */
    String extOnlineDiff(String remoteRosterJson) {
        try {
            return ExtensionCompat.diff(
                ExtensionCompat.parseRoster(extRosterJson()),
                ExtensionCompat.parseRoster(remoteRosterJson)).toJson();
        } catch (Throwable t) {
            return "{\"warn\":false,\"message\":\"\",\"onlyLocal\":[],\"onlyRemote\":[],\"versionMismatch\":[],\"ignoredCosmetic\":[]}";
        }
    }

    /** 首次进入游戏前弹出致谢与 GPL-3.0 开源义务；确认后直接进入本体，之后不再拦截。 */
    private void showCreditsThen(final Intent body) {
        android.content.SharedPreferences p = getSharedPreferences("geweisha_prefs", MODE_PRIVATE);
        if (p.getBoolean("credits_seen", false)) {
            startActivity(body);
            finish();
            return;
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle("致谢与开源义务")
            .setMessage("戈帷杀是独立开源同人项目，以 libnoname/noname v1.11.7（GPL-3.0）为上游内核，"
                + "不是上游官方客户端、不连官服、无充值入口。本派生版本与改动部分按 GPL-3.0 公开源码，"
                + "完整保留上游版权、许可证与作者署名；对局画面、规则内核与联机协议沿用上游原生实现。"
                + "扩展中心内容归各仓原作者所有并逐仓署名，免费非商业。")
            .setPositiveButton("已知悉，进入游戏", (d, w) -> {
                p.edit().putBoolean("credits_seen", true).apply();
                startActivity(body);
                finish();
            })
            .setNeutralButton("查看完整致谢名单", (d, w) -> {
                p.edit().putBoolean("credits_seen", true).apply();
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://github.com/AYK521-1314/geweisha#credits")));
                } catch (Throwable ignored) {
                }
                startActivity(body);
                finish();
            })
            .setNegativeButton("退出", (d, w) -> finish())
            .setCancelable(false)
            .show();
    }

    /** 上游 1.25 GB 原生本体的启动 Intent；未安装返回 null。 */
    private Intent bodyLaunchIntent() {
        try {
            return getPackageManager().getLaunchIntentForPackage("com.libnoname.noname");
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** M27/M33：拉起已安装的上游 v1.11.7 原生本体（选将/对牌由本体引擎承载）。 */
    void extLaunchNoname() {
        runOnUiThread(() -> {
            try {
                Intent i = bodyLaunchIntent();
                if (i == null) {
                    postExtError("尚未安装上游原生本体 v1.11.7，请先安装 1.25 GB 本体 APK");
                    return;
                }
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable t) {
                postExtError("无法启动上游本体：" + t.getMessage());
            }
        });
    }

    /** M29：后台预分析清单主源（GitHub 静态直链）；备用源见 m26_import 页。 */
    String marketManifestUrl() {
        return "https://raw.githubusercontent.com/AYK521-1314/geweisha/main/m15_site/market_manifest.json";
    }

    /** M29：后台网络线程拉取预分析清单，结果经 onExt(market / marketError) 回传前端。 */
    void marketFetch() {
        final String[] urls = new String[] {
            marketManifestUrl(),
            "https://af87faa5b813cc9b7.app.workbuddy.host/market_manifest.json?sharecode=ZHPO33QJMH"
        };
        new Thread(() -> {
            for (String u : urls) {
                try {
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
                    c.setConnectTimeout(12000);
                    c.setReadTimeout(15000);
                    c.setRequestProperty("User-Agent", "geweisha-m29-market/1.0");
                    if (c.getResponseCode() == 200) {
                        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                        try (InputStream in = c.getInputStream()) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                        }
                        String json = new String(bos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                        if (json.contains("\"items\"")) {
                            postExt("market", json);
                            return;
                        }
                    }
                } catch (Throwable ignored) {
                    // 尝试备用源
                }
            }
            postExt("marketError", "{}");
        }, "m29-market-fetch").start();
    }

    /** M29：下载到本机——调起系统浏览器/下载器打开上游 Release 直链，用户自行拉取，不经过我们分发。 */
    void marketDownload(String url) {
        runOnUiThread(() -> {
            try {
                if (url == null || !url.startsWith("https://github.com/")) {
                    postExtError("下载链接无效（仅允许上游仓库 Release 直链）");
                    return;
                }
                Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Throwable t) {
                postExtError("无法调起系统下载器：" + t.getMessage());
            }
        });
    }

    /** M29：复制仓库地址到系统剪贴板。 */
    String marketCopy(String text) {
        try {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager) getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm == null) return "fail";
            cm.setPrimaryClip(android.content.ClipData.newPlainText("仓库地址", String.valueOf(text)));
            return "ok";
        } catch (Throwable t) {
            return "fail";
        }
    }

    /** 重载引擎，使新导入扩展与设置预设（键位 / 启动显示项）立即生效。 */
    void extReload() {
        try {
            PresetConfig.ensureOnlineDefaults(new File(getFilesDir(), "noname").toPath());
        } catch (Throwable ignored) {
            // 已有自定义地址时不会覆写
        }
        runOnUiThread(() -> {
            if (hallWeb != null) {
                hallWeb.evaluateJavascript("window.location.reload()", null);
            }
            postExt("reloaded", "{}");
        });
    }

    /** 从文件夹导入：直达可授权子目录，避开系统禁止授权的存储根目录（如 SLY-AL00）。 */
    void extPickDir() {
        runOnUiThread(() -> {
            try {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, initialTreeUri());
                }
                startActivityForResult(i, REQ_EXT_DIR);
            } catch (Throwable t) {
                extPickFiles();
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXT_PRESET) {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                return;
            }
            final Uri uri = data.getData();
            extExec.execute(() -> {
                try {
                    byte[] raw = readPresetUri(uri);
                    extPresetBytes = raw;
                    extPresetEntry = displayName(uri);
                    applyCurrentPreset(extPresetEntry);
                } catch (Throwable t) {
                    postExtError("设置预设读取失败：" + t.getMessage());
                }
            });
            return;
        }
        if (requestCode == REQ_EXT_DIR) {
            if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                postExtError("未获得目录授权：系统不允许授权手机根目录（如 SLY-AL00），请进入 Download / 迁移2 等具体子目录，或直接点「直接勾选扩展包文件」");
                return;
            }
            if (extMgr == null) {
                postExtError("扩展插槽不可用");
                return;
            }
            final android.net.Uri tree = data.getData();
            rememberTree(tree);
            postExt("state", "{}");
            probeTree(tree);
            return;
        }
        if (requestCode == REQ_EXT_FILES) {
            if (resultCode != RESULT_OK || data == null) {
                return;
            }
            java.util.List<Uri> uris = new java.util.ArrayList<>();
            if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    uris.add(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            Uri preset = null;
            Uri pack = null;
            for (Uri u : uris) {
                String n = displayName(u).toLowerCase();
                if (PresetConfig.isPresetName(n) && preset == null) preset = u;
                else if ((n.endsWith(".zip") || n.endsWith(".apk")) && pack == null) pack = u;
            }
            if (preset != null) {
                final Uri pu = preset;
                extExec.execute(() -> {
                    try {
                        extPresetBytes = readPresetUri(pu);
                        extPresetEntry = displayName(pu);
                        applyCurrentPreset(extPresetEntry);
                    } catch (Throwable t) {
                        postExtError("设置预设读取失败：" + t.getMessage());
                    }
                });
            }
            if (pack != null) {
                probeSingleFile(pack);
            } else if (preset == null) {
                postExtError("所选文件未识别为 ZIP / 懒人包 APK / 设置预设");
            }
            return;
        }
        if (requestCode != REQ_EXT_ZIP) {
            return;
        }
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            postExtError("已取消选择扩展包");
            return;
        }
        probeSingleFile(data.getData());
    }

    /** SAF 目录树探测：遍历元数据定位 extension/ 段，只复制勾选扩展（流式直写，不双倍占空间）。 */
    private void probeTree(final android.net.Uri tree) {
        if (extMgr == null) {
            postExtError("扩展插槽不可用");
            return;
        }
        extExec.execute(() -> {
            try {
                extSafMode = true;
                extSafTree = tree;
                extZipFile = null;
                extPresetBytes = null;
                extPresetApplied = false;
                extSourceName = "文件夹导入";
                List<String> names = new java.util.ArrayList<>();
                java.util.Map<String, Long> sizes = new java.util.LinkedHashMap<>();
                final String[] presetRel = {null};
                final android.net.Uri[] presetDoc = {null};
                walkTree(tree, android.provider.DocumentsContract.getTreeDocumentId(tree), "",
                        (rel, size, doc, isDir) -> {
                            if (isDir) {
                                return;
                            }
                            if (PresetConfig.isPresetName(rel) && size <= PresetConfig.MAX_PRESET_LIMIT
                                    && presetDoc[0] == null) {
                                presetRel[0] = rel;
                                presetDoc[0] = doc;
                            }
                            if (rel.contains("extension/")) {
                                names.add(rel);
                                sizes.put(rel, size);
                            }
                        });
                extPresetEntry = presetRel[0] == null ? "" : presetRel[0];
                extPresetBytes = presetDoc[0] == null ? null : readPresetUri(presetDoc[0]);
                ExtSlotManager.ProbeResult pr = extMgr.probeFromManifest(displayName(tree), names, sizes);
                extLastProbe = pr;
                postExt("probe", ExtSlotManager.probeJson(pr));
                if (extPresetBytes != null) {
                    applyCurrentPreset(extPresetEntry);
                }
            } catch (Throwable t) {
                extSafMode = false;
                extSafTree = null;
                extLastProbe = null;
                postExtError("目录探测失败：" + t.getMessage());
            }
        });
    }

    /** 单个 ZIP / 懒人包 APK 探测 + 同包键位预设识别。 */
    private void probeSingleFile(final Uri uri) {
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
                extPresetBytes = null;
                extPresetApplied = false;
                ExtSlotManager.ProbeResult pr = extMgr.probeAny(src.toPath());
                extZipFile = src;
                extLastProbe = pr;
                postExt("probe", ExtSlotManager.probeJson(pr));
                // M26：探测同包内的「无名杀 - 数据」设置预设（键位与启动显示项）
                String lower = extSourceName.toLowerCase();
                String presetEntry = lower.endsWith(".apk")
                        ? ExtSlotManager.findPresetInApk(src.toPath())
                        : ExtSlotManager.findPresetInZip(src.toPath());
                if (!presetEntry.isEmpty()) {
                    extPresetEntry = presetEntry;
                    extPresetBytes = lower.endsWith(".apk")
                            ? ExtSlotManager.readPresetFromApk(src.toPath(), presetEntry)
                            : ExtSlotManager.readPresetFromZip(src.toPath(), presetEntry);
                    applyCurrentPreset(extPresetEntry);
                } else {
                    extPresetEntry = "";
                    extPresetBytes = null;
                }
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
     * M26 / HarmonyOS 7：把 SAF Uri 变成可读 File。
     * ① file:// 直取；② /proc/self/fd/N 零拷贝随机读（3.9G APK / 29G ZIP 不复制）；
     * ③ 仅当前两者不可用时，分块流式复制到应用私有内部目录 getFilesDir()（绝不交换到共享目录）。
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
                    // 部分 SAF Provider 不支持随机读，继续尝试原生 fd 通道
                    try (java.io.FileInputStream fis = new java.io.FileInputStream(pfd.getFileDescriptor())) {
                        if (fis.available() >= 0) {
                            extPfd = pfd;
                            return fdFile;
                        }
                    } catch (Exception ignored2) {
                        // 走私有目录分块复制
                    }
                    try {
                        pfd.close();
                    } catch (Exception ignored) {
                        // 关闭失败忽略
                    }
                }
            }
        } catch (Throwable ignored) {
            // 走私有目录分块复制
        }
        File cache = new File(getFilesDir(), "ext_import.zip");
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(cache)) {
            if (in == null) {
                throw new IllegalStateException("无法读取所选文件");
            }
            byte[] buf = new byte[1024 * 1024]; // >1 GB 单文件分块写
            int n;
            while ((n = in.read(buf)) > 0) {
                if (extCancel.get()) {
                    throw new IllegalStateException("已取消");
                }
                out.write(buf, 0, n);
            }
        }
        extTempCopy = cache;
        return cache;
    }

    /** 流式读取设置预设文件（≤16 MB，不整包缓存）。 */
    private byte[] readPresetUri(Uri uri) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream(64 * 1024);
        byte[] buf = new byte[64 * 1024];
        long total = 0;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new IllegalStateException("无法读取设置预设");
            }
            int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > PresetConfig.MAX_PRESET_LIMIT) {
                    throw new IllegalStateException("设置预设超过 16 MB 上限");
                }
                out.write(buf, 0, n);
            }
        }
        return out.toByteArray();
    }

    /** 解码并合入当前设置预设，回传 UI 供显示与键位核对。 */
    private void applyCurrentPreset(String sourceName) throws Exception {
        if (extMgr == null || extPresetBytes == null) {
            return;
        }
        PresetConfig.Decoded d = extMgr.applyPresetBytes(extPresetBytes, sourceName);
        extPresetApplied = true;
        postExt("preset", d.toJson());
        postExtState();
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
                // 预设合入：若探测阶段尚未应用（如用户安装前才补选），此刻与启用列表一起落盘
                if (extPresetBytes != null && !extPresetApplied) {
                    applyCurrentPreset(extPresetEntry);
                }
                postExt("done", ExtSlotManager.reportJson(rep));
                // M30：用户勾选了「导入后清理下载缓存」，仅在导入成功后清理
                if (m30CleanAfterImport && m30 != null) {
                    m30CleanAfterImport = false;
                    m30.cleanCache();
                }
                // M26：重载引擎，使默认启用的 UI 扩展与键位预设立即生效
                extReload();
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
        java.security.MessageDigest digest = ExtSlotManager.newSha256();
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
                        digest.update((extName + "/" + rel2 + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        byte[] buf = new byte[1024 * 1024]; // 单文件 >1 GB 分块写
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            if (extCancel.get()) {
                                cancelled[0] = true;
                                break;
                            }
                            out.write(buf, 0, n);
                            digest.update(buf, 0, n);
                            written += n;
                        }
                    }
                    if (cancelled[0]) {
                        return;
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
        return extMgr.commitStaged(wanted.keySet(), srcName, wanted, ExtSlotManager.hexSha256(digest));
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

    // ================= M32 账号 / 云存档 / 房间聊天桥接实现 =================
    private static final class CbTransport implements com.sgsreplica.core.extslot.CloudBaseAccount.Transport {
        @Override
        public String request(String method, String url, Map<String, String> headers, byte[] body) throws java.io.IOException {
            java.net.URL u = new java.net.URL(url);
            if (!com.sgsreplica.core.extslot.CloudBaseAccount.isAllowedHost(u.getHost())) {
                throw new java.io.IOException("拒绝访问非 CloudBase 官方域名：" + u.getHost());
            }
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(12000);
            c.setReadTimeout(15000);
            c.setRequestMethod(method);
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
            }
            if (body != null) {
                c.setDoOutput(true);
                try (java.io.OutputStream out = c.getOutputStream()) { out.write(body); }
            }
            int status = c.getResponseCode();
            java.io.InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            String text = "";
            if (in != null) {
                try (java.io.InputStream si = in; java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream()) {
                    byte[] b = new byte[8192];
                    int n;
                    while ((n = si.read(b)) > 0) bos.write(b, 0, n);
                    text = new String(bos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
                }
            }
            c.disconnect();
            if (status < 200 || status >= 300) throw new java.io.IOException("HTTP " + status + ": " + text);
            return text;
        }
    }

    private final com.sgsreplica.core.extslot.CloudBaseAccount.Transport cbTransport = new CbTransport();

    String m32AccountStatus() {
        return m32AccountJson;
    }

    void m32SignIn(String user, String pass) {
        if (extExec == null) { postExtError("后台线程不可用"); return; }
        final String u = user, p = pass;
        extExec.execute(() -> {
            try {
                m32Session = com.sgsreplica.core.extslot.CloudBaseAccount.signIn(cbTransport, u, p);
                refreshM32Account();
                postExt("m32Account", m32AccountJson);
            } catch (Throwable t) {
                postExt("m32AccountError", "\"" + esc(t.getMessage()) + "\"");
            }
        });
    }

    void m32SignOut() {
        m32Session = null;
        m32AccountJson = "{\"loggedIn\":false}";
        postExt("m32Account", m32AccountJson);
    }

    void m32SaveSync() {
        if (m32Session == null) { postExtError("请先登录 CloudBase"); return; }
        if (extExec == null) return;
        extExec.execute(() -> {
            try {
                String uid = m32Session.uid;
                java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
                java.io.File base = new java.io.File(getFilesDir(), "noname");
                data.put("enabledExtensions", com.sgsreplica.core.extslot.PresetConfig.readEnabledExtensions(base.toPath()));
                String keybinds = com.sgsreplica.core.extslot.PresetConfig.readConfigValue(base.toPath(), "noname_0.9_key");
                data.put("keybinds", keybinds == null ? "" : keybinds);
                long now = System.currentTimeMillis();
                java.util.Map<String, Object> save = new java.util.LinkedHashMap<>();
                save.put("user_id", uid);
                save.put("data", data);
                save.put("updated_at", now);
                com.sgsreplica.core.extslot.CloudBaseAccount.upsert(cbTransport, m32Session, "saves",
                    com.sgsreplica.core.extslot.NetdiskConnector.Json.stringify(save),
                    "resolution=merge-duplicates,return=representation");
                java.util.Map<String, Object> prof = new java.util.LinkedHashMap<>();
                prof.put("user_id", uid);
                prof.put("last_sync", now);
                com.sgsreplica.core.extslot.CloudBaseAccount.upsert(cbTransport, m32Session, "profiles",
                    com.sgsreplica.core.extslot.NetdiskConnector.Json.stringify(prof),
                    "resolution=merge-duplicates,return=representation");
                refreshM32Account();
                postExt("m32Account", m32AccountJson);
                postExt("m32Synced", "{\"at\":" + now + "}");
            } catch (Throwable t) {
                postExt("m32AccountError", "\"" + esc(t.getMessage()) + "\"");
            }
        });
    }

    void m32ChatFetch(String roomKey) {
        if (m32Session == null) { postExtError("请先登录 CloudBase 后拉取聊天"); return; }
        if (extExec == null) return;
        final String rk = roomKey == null ? "" : roomKey.trim();
        extExec.execute(() -> {
            try {
                String q = rk.isEmpty() ? "select=*&order=created_at.asc&limit=50"
                    : "select=*&room_id=eq." + com.sgsreplica.core.extslot.NetdiskConnector.Json.stringify(rk)
                        + "&order=created_at.asc&limit=50";
                String raw = com.sgsreplica.core.extslot.CloudBaseAccount.get(cbTransport, m32Session, "room_messages", q);
                postExt("m32Chat", raw);
            } catch (Throwable t) {
                postExt("m32ChatError", "\"" + esc(t.getMessage()) + "\"");
            }
        });
    }

    void m32ChatSend(String roomKey, String text) {
        if (m32Session == null) { postExtError("请先登录 CloudBase 后发送聊天"); return; }
        final String rk = roomKey == null ? "" : roomKey.trim();
        final String msg = text == null ? "" : text.trim();
        if (rk.isEmpty() || msg.isEmpty()) { postExtError("请输入房号与消息内容"); return; }
        if (extExec == null) return;
        extExec.execute(() -> {
            try {
                java.util.Map<String, Object> row = new java.util.LinkedHashMap<>();
                row.put("room_id", rk);
                row.put("sender_id", m32Session.uid);
                row.put("sender_name", "戈帷玩家");
                row.put("content", msg);
                com.sgsreplica.core.extslot.CloudBaseAccount.upsert(cbTransport, m32Session, "room_messages",
                    com.sgsreplica.core.extslot.NetdiskConnector.Json.stringify(row),
                    "return=representation");
                m32ChatFetch(rk);
            } catch (Throwable t) {
                postExt("m32ChatError", "\"" + esc(t.getMessage()) + "\"");
            }
        });
    }

    private void refreshM32Account() {
        try {
            com.sgsreplica.core.extslot.CloudBaseAccount.Session s = m32Session;
            if (s == null) return;
            String profiles = com.sgsreplica.core.extslot.CloudBaseAccount.get(cbTransport, s, "profiles", "select=*&limit=1");
            String saves = com.sgsreplica.core.extslot.CloudBaseAccount.get(cbTransport, s, "saves", "select=*&limit=1");
            String matches = com.sgsreplica.core.extslot.CloudBaseAccount.get(cbTransport, s, "matches", "select=*&limit=20");
            String friends = com.sgsreplica.core.extslot.CloudBaseAccount.get(cbTransport, s, "friends", "select=*&limit=20");
            java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
            out.put("loggedIn", true);
            out.put("uid", s.uid);
            out.put("profiles", com.sgsreplica.core.extslot.NetdiskConnector.Json.raw(profiles));
            out.put("saves", com.sgsreplica.core.extslot.NetdiskConnector.Json.raw(saves));
            out.put("matches", com.sgsreplica.core.extslot.NetdiskConnector.Json.raw(matches));
            out.put("friends", com.sgsreplica.core.extslot.NetdiskConnector.Json.raw(friends));
            m32AccountJson = com.sgsreplica.core.extslot.NetdiskConnector.Json.stringify(out);
        } catch (Throwable t) {
            java.util.Map<String, Object> out = new java.util.LinkedHashMap<>();
            out.put("loggedIn", true);
            out.put("uid", m32Session.uid);
            out.put("error", t.getMessage());
            m32AccountJson = com.sgsreplica.core.extslot.NetdiskConnector.Json.stringify(out);
        }
    }

    // ================= M30 网盘连接器桥接实现 =================
    private void onM30Event(String type, String dataJson) {
        if ("m30Ready".equals(type)) {
            // 下载完成：把文件交给 M26 现有导入流程，用户点「开始一键导入」即无缝衔接
            Map<String, Object> m = com.sgsreplica.core.extslot.NetdiskConnector.Json.parseObject(dataJson);
            String path = String.valueOf(m.get("path") == null ? "" : m.get("path"));
            String name = String.valueOf(m.get("name") == null ? "" : m.get("name"));
            File f = new File(path);
            if (f.isFile()) {
                extZipFile = f;
                extSourceName = name;
                extSafMode = false;
                extLastProbe = null;
                m30CleanAfterImport = Boolean.TRUE.equals(m.get("deleteAfterImport"));
                postExtState();
            }
        } else if ("m30Preset".equals(type)) {
            postExtState();
        }
        postExt(type, dataJson);
    }

    void m30SetCredentials(String appKey, String secretKey) {
        if (m30 == null) { postExtError("网盘连接器不可用"); return; }
        m30.setCredentials(appKey, secretKey);
    }

    void m30Connect() {
        if (m30 == null) { postExtError("网盘连接器不可用"); return; }
        m30.connect();
    }

    void m30CancelAuth() {
        if (m30 != null) m30.cancelAuth();
    }

    String m30Status() {
        return m30 == null ? "{\"connected\":false}" : m30.statusJson();
    }

    void m30Browse(String dir, String keyword, int start) {
        if (m30 == null) { postExtError("网盘连接器不可用"); return; }
        m30.browse(dir, keyword, start);
    }

    void m30Download(String itemsJson, boolean deleteAfterImport) {
        if (m30 == null) { postExtError("网盘连接器不可用"); return; }
        m30.download(itemsJson, deleteAfterImport);
    }

    void m30Disconnect() {
        if (m30 == null) { postExtError("网盘连接器不可用"); return; }
        m30.disconnect();
        m30CleanAfterImport = false;
    }

    void m30CleanCache() {
        if (m30 != null) m30.cleanCache();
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
        if (m30 != null) {
            m30.shutdown();
            m30 = null;
        }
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
