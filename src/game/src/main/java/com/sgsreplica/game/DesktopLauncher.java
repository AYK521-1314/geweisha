package com.sgsreplica.game;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.ApplicationListener;

/** 桌面入口：1600×900 窗口。参数见 {@link LaunchOptions}。 */
public final class DesktopLauncher {
    public static void main(String[] args) {
        LaunchOptions opts = new LaunchOptions(args);
        long t0 = System.nanoTime();
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        boolean anim = opts.screen.equals("anim");
        boolean sk = opts.screen.equals("sk");
        boolean m2Page = java.util.Set.of("settings", "general", "collect", "skin", "activity", "lottery",
                "ops", "spirit", "m10", "b20", "b2p1", "m12", "m11v", "m13").contains(
                opts.screen);
        if (!anim && !sk && !m2Page && !opts.screen.equals("hall")) {
            throw new IllegalArgumentException("--screen 仅支持 hall / anim / sk / settings / general / collect / "
                    + "skin / activity / lottery / ops / spirit / m10 / b20 / b2p1 / m12 / m11v / m13");
        }
        config.setTitle((sk ? "R2-B2 SK Test" : anim ? "M1.5-A Spine Test" : m2Page ? "M2 Offline Windows" :
                "M1 Hall Demo - FQYZHallView")
                + " (libGDX " + com.badlogic.gdx.Version.VERSION + ")");
        config.setWindowedMode(1600, 900);
        config.setResizable(false);
        config.disableAudio(true); // 沙盒无声卡；大厅 Demo 无音频需求
        String fpsMode = m2Page || opts.screen.equals("hall")
                ? com.sgsreplica.core.model.Workspace.detect().config.fpsMode : "60";
        FpsMode.applyLaunch(config, fpsMode, opts.fpsCapExplicit ? opts.fpsCap : null);
        try {
            ApplicationListener app = sk ? new SkAnimScreen(t0, opts.autoDir, opts.skStep)
                    : anim ? new AnimTestScreen(t0, opts.autoDir) : new HallGame(opts, t0);
            new Lwjgl3Application(app, config);
        } catch (RuntimeException e) {
            System.err.println("FATAL: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    private DesktopLauncher() {
    }
}
