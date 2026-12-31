package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** hall.fpsMode 的持久化与运行时即时应用（60 / 120 / display）。 */
public final class FpsMode {
    public static final String KEY = "hall.fpsMode";

    public static String normalize(String value) {
        String s = value == null ? "60" : value.trim().toLowerCase();
        return "120".equals(s) || "display".equals(s) ? s : "60";
    }

    public static void applyLaunch(Lwjgl3ApplicationConfiguration config, String mode, Integer explicitCap) {
        if (explicitCap != null) {
            config.useVsync(false);
            config.setForegroundFPS(explicitCap);
            System.out.println("[FPS] launch override --fps-cap=" + explicitCap);
            return;
        }
        String m = normalize(mode);
        config.useVsync("display".equals(m));
        config.setForegroundFPS("120".equals(m) ? 120 : "display".equals(m) ? 1000 : 60);
        System.out.println("[FPS] launch hall.fpsMode=" + m);
    }

    public static void applyRuntime(String mode) {
        String m = normalize(mode);
        if ("display".equals(m)) {
            Gdx.graphics.setVSync(true);
            Gdx.graphics.setForegroundFPS(1000);
        } else {
            Gdx.graphics.setVSync(false);
            Gdx.graphics.setForegroundFPS("120".equals(m) ? 120 : 60);
        }
        System.out.println("[FPS] runtime mode=" + m + " vsync=" + Gdx.graphics.getDisplayMode());
    }

    public static String read(Path file) {
        Properties p = new Properties();
        if (Files.isRegularFile(file)) {
            try (var in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(in);
            } catch (IOException e) {
                throw new IllegalStateException("读取配置失败: " + file, e);
            }
        }
        return normalize(p.getProperty(KEY, "60"));
    }

    /** 只替换 hall.fpsMode 一行，保留其它键与注释，并原子写回。 */
    public static void write(Path file, String mode) {
        String m = normalize(mode);
        List<String> lines = new ArrayList<>();
        if (Files.isRegularFile(file)) {
            try {
                lines.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        boolean found = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String t = line.trim();
            if (!t.startsWith("#") && !t.startsWith("!") && t.matches("^" + KEY.replace(".", "\\.") + "\\s*[=:].*$")) {
                lines.set(i, KEY + "=" + m);
                found = true;
            }
        }
        if (!found) lines.add(KEY + "=" + m);
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, lines, StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new IllegalStateException("写入配置失败: " + file, e);
        }
    }

    private FpsMode() {}
}
