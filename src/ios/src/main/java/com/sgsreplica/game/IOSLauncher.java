package com.sgsreplica.game;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.backends.iosrobovm.IOSApplication;
import com.badlogic.gdx.backends.iosrobovm.IOSApplicationConfiguration;
import org.robovm.apple.foundation.NSAutoreleasePool;
import org.robovm.apple.uikit.UIApplication;
import org.robovm.apple.uikit.UIApplicationLaunchOptions;

/**
 * M17 iOS 原生入口（libGDX 1.14.3-SNAPSHOT / PR #7823 scene-based lifecycle）。
 * MinimumOSVersion >= 13；UIWindow/UIViewController 由 IOSSceneDelegate 在 willConnect 建立，
 * 不再在 didFinishLaunching 直接创建；scene 断连由后端调用 willTerminate 后结束进程。
 *
 * 注：RoboVM 插件与快照 JAR 的编译核验须在 macOS-14 CI 首跑完成，本沙箱无 Xcode。
 */
public final class IOSLauncher extends IOSApplication.Delegate {
    @Override
    public boolean didFinishLaunching(UIApplication application, UIApplicationLaunchOptions launchOptions) {
        // #7823：窗口创建迁移至 willConnect(UIWindowScene)，此处仅返回启动成功。
        return true;
    }

    @Override
    protected IOSApplication createApplication() {
        IOSApplicationConfiguration config = new IOSApplicationConfiguration();
        config.orientationLandscape = true;
        config.orientationPortrait = false;
        config.useAccelerometer = false;
        config.useCompass = false;
        // 原生 120Hz 渲染（逻辑 60Hz 固定步长 + 帧间姿态插值），CADisplayLink + ProMotion。
        config.preferredFramesPerSecond = 120;
        ApplicationListener app = new HallGame(new LaunchOptions(new String[0]), System.nanoTime());
        return new IOSApplication(app, config);
    }

    public static void main(String[] argv) {
        NSAutoreleasePool pool = new NSAutoreleasePool();
        try {
            UIApplication.main(argv, null, IOSLauncher.class);
        } finally {
            pool.close();
        }
    }
}
