package com.sgsreplica.game;

import android.webkit.JavascriptInterface;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 样张 v2 WebView 大厅 ↔ libGDX/core 原生引擎桥接。
 *
 * <p>所有方法在 WebView JS 线程调用，涉及 Gdx 状态的操作切回主线程同步执行；
 * UI 表现层 1:1 使用上传样张的 HTML/CSS，规则与对局仍由 core MatchSession 驱动。
 */
public final class GeweishaBridge {
    private final AndroidLauncher launcher;
    private final AndroidHallGame game;

    GeweishaBridge(AndroidLauncher launcher, AndroidHallGame game) {
        this.launcher = launcher;
        this.game = game;
    }

    @JavascriptInterface
    public void startMatch(String modeName, int playerCount) {
        launcher.runOnUiThread(() -> game.startMatchFromWeb(modeName, playerCount));
    }

    @JavascriptInterface
    public void selectTheme(String name) {
        launcher.runOnUiThread(() -> game.selectThemeFromWeb(name));
    }

    @JavascriptInterface
    public String resourceCheck() {
        return sync(() -> game.resourceCheckForWeb());
    }

    @JavascriptInterface
    public String getCodexJson() {
        return sync(() -> game.codex == null ? "[]" : game.codex.heroesJson());
    }

    /** 真实屏幕可见尺寸（CSS px，横屏），供大厅自适应铺满，免疫 WebView 布局视口虚宽/偏移。 */
    @JavascriptInterface
    public String screenMetrics() {
        return sync(() -> {
            android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
            launcher.getWindowManager().getDefaultDisplay().getRealMetrics(dm);
            float d = dm.density > 0 ? dm.density : 1f;
            return "{\"w\":" + (dm.widthPixels / d) + ",\"h\":" + (dm.heightPixels / d) + "}";
        });
    }

    // ================= V1 扩展插槽（设置 → 扩展管理） =================

    /** 已安装扩展清单 + 状态条（JSON 字符串）。 */
    @JavascriptInterface
    public String extState() {
        try {
            return launcher.extStateJson();
        } catch (Throwable t) {
            return "{\"status\":{},\"list\":[],\"error\":\"" + t.getMessage() + "\"}";
        }
    }

    /** 打开系统文件选择器选扩展包 ZIP（探测完成后经 onExt 回调）。 */
    @JavascriptInterface
    public void extPickZip() {
        launcher.runOnUiThread(() -> launcher.extPickZip());
    }

    /** 从文件夹导入（SAF 目录树，直达可授权子目录，只取 extension/ 段）。 */
    @JavascriptInterface
    public void extPickDir() {
        launcher.runOnUiThread(() -> launcher.extPickDir());
    }

    /** M26b：免选文件夹，直接用已记住的授权目录重新探测。 */
    @JavascriptInterface
    public void extProbeSavedDir() {
        launcher.extProbeSavedDir();
    }

    /** M26b：目录树被系统根目录隐私策略挡住时，直接多选扩展包/预设文件。 */
    @JavascriptInterface
    public void extPickFiles() {
        launcher.runOnUiThread(() -> launcher.extPickFiles());
    }

    /** 单独选择「无名杀 - 数据」设置预设（0.75 MB base64 JSON，含键位）。 */
    @JavascriptInterface
    public void extPickPreset() {
        launcher.runOnUiThread(() -> launcher.extPickPreset());
    }

    /** 重载引擎，使导入的 UI 扩展与键位预设立即生效。 */
    @JavascriptInterface
    public void extReload() {
        launcher.extReload();
    }

    /** 打开 M26 一键导入页（设置 → 扩展管理）。 */
    @JavascriptInterface
    public void extOpenPanel() {
        launcher.runOnUiThread(launcher::extOpenPanel);
    }

    /** 从导入页返回大厅。 */
    @JavascriptInterface
    public void extReturn() {
        launcher.runOnUiThread(launcher::extReturn);
    }

    // ================= M27 好友同局联机 =================

    /** 本端已启用扩展清单（名称+版本+类别）JSON 数组。 */
    @JavascriptInterface
    public String extRoster() {
        try {
            return launcher.extRosterJson();
        } catch (Throwable t) {
            return "[]";
        }
    }

    /** 联机初始化信息：默认/已保存 Render 地址、联机 key、本体安装状态。 */
    @JavascriptInterface
    public String extOnlineInfo() {
        try {
            return launcher.extOnlineInfoJson();
        } catch (Throwable t) {
            return "{}";
        }
    }

    /** 保存用户填写的联机地址（薄壳与本体共用 lib.config）。 */
    @JavascriptInterface
    public void extOnlineSetServer(String url) {
        launcher.runOnUiThread(() -> launcher.extOnlineSetServer(url));
    }

    /** 比对双方扩展清单返回差异 JSON（gameplay 差异告警，皮肤/语音忽略）。 */
    @JavascriptInterface
    public String extOnlineDiff(String remoteRosterJson) {
        try {
            return launcher.extOnlineDiff(remoteRosterJson);
        } catch (Throwable t) {
            return "{\"warn\":false}";
        }
    }

    /** 拉起已安装的无名杀本体 v1.11.7 进入同一 Render 房间选将对牌。 */
    @JavascriptInterface
    public void extLaunchNoname() {
        launcher.extLaunchNoname();
    }

    /** M29：扩展市场内容统计清单 URL（云端预分析产物，只读）。 */
    @JavascriptInterface
    public String marketManifestUrl() {
        return launcher.marketManifestUrl();
    }

    /** M29：异步拉取后台预分析清单（原生网络线程，避开 file:// WebView CORS）。 */
    @JavascriptInterface
    public void marketFetch() {
        launcher.marketFetch();
    }

    /** M29：下载到本机（调起系统下载器 / 浏览器打开上游 Release 直链，用户自行拉取）。 */
    @JavascriptInterface
    public void marketDownload(String url) {
        launcher.marketDownload(url);
    }

    /** M29：仅复制仓库地址到系统剪贴板。 */
    @JavascriptInterface
    public String marketCopy(String text) {
        return launcher.marketCopy(text);
    }

    /** M32：本机内存中的 CloudBase 登录与云存档摘要（不含 Bearer token）。 */
    @JavascriptInterface
    public String m32AccountStatus() {
        return launcher.m32AccountStatus();
    }

    /** M32：用户名/邮箱 + 密码登录 CloudBase（Bearer 仅内存）。 */
    @JavascriptInterface
    public void m32SignIn(String user, String pass) {
        launcher.m32SignIn(user, pass);
    }

    /** M32：退出登录并清空内存 token。 */
    @JavascriptInterface
    public void m32SignOut() {
        launcher.m32SignOut();
    }

    /** M32：把当前启用扩展与键位写入 saves 并更新 last_sync。 */
    @JavascriptInterface
    public void m32SaveSync() {
        launcher.m32SaveSync();
    }

    /** M32：拉取房间聊天记录（room_messages 表）。 */
    @JavascriptInterface
    public void m32ChatFetch(String roomKey) {
        launcher.m32ChatFetch(roomKey);
    }

    /** M32：发送房间聊天消息并回读。 */
    @JavascriptInterface
    public void m32ChatSend(String roomKey, String text) {
        launcher.m32ChatSend(roomKey, text);
    }

    /** M30：本机加密保存用户自己申请的百度网盘开放平台 AppKey / SecretKey（仅存私有目录）。 */
    @JavascriptInterface
    public void m30SetCredentials(String appKey, String secretKey) {
        launcher.m30SetCredentials(appKey, secretKey);
    }

    /** M30：发起百度官方设备码 OAuth 授权（结果经 onExt m30Auth / m30Connected 回调）。 */
    @JavascriptInterface
    public void m30Connect() {
        launcher.m30Connect();
    }

    /** M30：取消设备码轮询。 */
    @JavascriptInterface
    public void m30CancelAuth() {
        launcher.m30CancelAuth();
    }

    /** M30：连接状态（不含任何令牌）。 */
    @JavascriptInterface
    public String m30Status() {
        return launcher.m30Status();
    }

    /** M30：目录浏览 / 文件名搜索。 */
    @JavascriptInterface
    public void m30Browse(String dir, String keyword, int start) {
        launcher.m30Browse(dir, keyword, start);
    }

    /** M30：勾选下载并衔接 M26 导入器（单项与总进度经 onExt m30Progress 回调）。 */
    @JavascriptInterface
    public void m30Download(String itemsJson, boolean deleteAfterImport) {
        launcher.m30Download(itemsJson, deleteAfterImport);
    }

    /** M30：断开并清除本机加密 token。 */
    @JavascriptInterface
    public void m30Disconnect() {
        launcher.m30Disconnect();
    }

    /** M30：手动清理私有下载缓存。 */
    @JavascriptInterface
    public void m30CleanCache() {
        launcher.m30CleanCache();
    }

    /** 安装勾选的扩展（逗号分隔的扩展名；进度/结果经 onExt 回调）。 */
    @JavascriptInterface
    public void extInstall(String namesCsv) {
        launcher.extInstall(namesCsv);
    }

    @JavascriptInterface
    public void extCancel() {
        launcher.extCancel();
    }

    @JavascriptInterface
    public void extSetEnabled(String name, boolean on) {
        launcher.extSetEnabled(name, on);
    }

    @JavascriptInterface
    public void extMove(String name, int delta) {
        launcher.extMove(name, delta);
    }

    @JavascriptInterface
    public void extUninstall(String name) {
        launcher.extUninstall(name);
    }

    @JavascriptInterface
    public void extRollback(String name) {
        launcher.extRollback(name);
    }

    private String sync(java.util.function.Supplier<String> task) {
        String[] out = new String[] {""};
        CountDownLatch latch = new CountDownLatch(1);
        launcher.runOnUiThread(() -> {
            try {
                out[0] = task.get();
            } catch (Throwable t) {
                out[0] = "读取失败：" + t.getMessage();
            } finally {
                latch.countDown();
            }
        });
        try {
            latch.await(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        return out[0];
    }
}
