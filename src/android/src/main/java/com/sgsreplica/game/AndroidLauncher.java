package com.sgsreplica.game;

import android.os.Bundle;
import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;

/** M17 Android 横屏原生入口（libGDX 1.14.2，Surface.setFrameRate(120) + Swappy/Choreographer）。 */
public final class AndroidLauncher extends AndroidApplication {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useAccelerometer = false;
        config.useCompass = false;
        // 原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值），禁补帧/帧复制/MEMC。
        config.useImmersiveMode = true;
        try {
            initialize(new AndroidHallGame(), config);
        } catch (Throwable t) {
            android.util.Log.e("Geweisha", "Android 大厅启动失败", t);
            android.widget.Toast.makeText(this, "启动失败：" + t.getMessage(),
                android.widget.Toast.LENGTH_LONG).show();
            return;
        }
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
}
