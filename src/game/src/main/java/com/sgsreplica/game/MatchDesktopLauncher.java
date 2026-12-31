package com.sgsreplica.game;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * M3-3 对局桌面启动入口（新增类；原 DesktopLauncher 与 jar Main-Class 完全不改）。
 *
 * <p>运行方式：java -cp game-0.1.0.jar com.sgsreplica.game.MatchDesktopLauncher [参数]
 * 支持：--screen hall|flow（默认 hall，从大厅 startBtn 点击进入对局）、--players N（默认 5）、
 * --seed S、--generals 1,8,23（自动流程预选将）、--shots-dir 目录（出牌/结算截图目录，默认 docs/shots）、
 * --auto 目录（自动点击 startBtn -> 配置/选将 -> 开局 -> 出牌与结算截图 -> 输出 JSON 后退出）。
 */
public final class MatchDesktopLauncher {
    public static final class Config {
        public String screen = "hall";
        public int players = 5;
        public int viewerSeat = 0;
        public long seed = 20261228L;
        public List<Integer> generals = new ArrayList<>();
        public Path autoDir;
        public Path shotsDir;

        static Config parse(String[] args) {
            Config c = new Config();
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--screen" -> c.screen = args[++i];
                    case "--players" -> c.players = Integer.parseInt(args[++i]);
                    case "--viewer-seat" -> c.viewerSeat = Integer.parseInt(args[++i]);
                    case "--seed" -> c.seed = Long.parseLong(args[++i]);
                    case "--generals" -> {
                        c.generals.clear();
                        for (String p : args[++i].split(",")) {
                            if (!p.trim().isEmpty()) {
                                c.generals.add(Integer.parseInt(p.trim()));
                            }
                        }
                    }
                    case "--auto" -> c.autoDir = Path.of(args[++i]);
                    case "--shots-dir" -> c.shotsDir = Path.of(args[++i]);
                    default -> { }
                }
            }
            return c;
        }
    }

    public static void main(String[] args) {
        long t0 = System.nanoTime();
        Config cfg = Config.parse(args);
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("三国杀规则对局 · M3-3 (libGDX " + com.badlogic.gdx.Version.VERSION + ")");
        config.setWindowedMode(1600, 900);
        config.setResizable(false);
        config.disableAudio(true);
        FpsMode.applyLaunch(config, "60", 60);
        try {
            new Lwjgl3Application(new MatchGameApp(cfg, t0), config);
        } catch (RuntimeException e) {
            java.util.logging.Logger.getLogger(MatchDesktopLauncher.class.getName())
                    .log(java.util.logging.Level.SEVERE, "M3 MATCH FATAL", e);
            System.exit(1);
        }
    }
}
