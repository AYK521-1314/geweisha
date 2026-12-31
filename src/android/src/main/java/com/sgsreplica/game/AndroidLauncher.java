package com.sgsreplica.game;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;

/**
 * 戈帷杀 Android 横屏原生入口。
 *
 * <p>默认原创国风大厅直接使用样张 v2 原样 HTML/CSS（WebView 渲染，1:1 不重画），
 * 真实身份局与原 7 套开源 UI 由 libGDX 1.14.2 原生层承接，二者由 GeweishaBridge 切换。
 */
public final class AndroidLauncher extends AndroidApplication {
    private WebView hallWeb;
    private AndroidHallGame game;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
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

    @Override
    protected void onDestroy() {
        AndroidHallGame.setHost(null);
        if (hallWeb != null) {
            hallWeb.removeJavascriptInterface("GeweishaBridge");
            hallWeb.destroy();
            hallWeb = null;
        }
        super.onDestroy();
    }
}
