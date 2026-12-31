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
