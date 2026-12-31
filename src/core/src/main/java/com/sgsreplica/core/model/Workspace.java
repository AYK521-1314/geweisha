package com.sgsreplica.core.model;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * 工作区定位与运行配置。
 *
 * <p>工作区根目录指包含 data/hall_layout.json、assets/web/、work/m0/version.json 的目录。
 * 查找顺序：系统属性 sgs.workspace → 环境变量 SGS_WORKSPACE → 从当前目录向上 6 级探测。
 */
public final class Workspace {
    public final Path root;
    public final DemoConfig config;

    private Workspace(Path root, DemoConfig config) {
        this.root = root;
        this.config = config;
    }

    public static Workspace detect() {
        Path root = null;
        String explicit = System.getProperty("sgs.workspace");
        if (explicit == null || explicit.isBlank()) {
            explicit = System.getenv("SGS_WORKSPACE");
        }
        if (explicit != null && !explicit.isBlank()) {
            root = Path.of(explicit).toAbsolutePath().normalize();
        } else {
            Path cur = Path.of("").toAbsolutePath();
            for (int i = 0; i <= 6 && root == null; i++) {
                if (Files.isRegularFile(cur.resolve("data/hall_layout.json"))) {
                    root = cur;
                } else {
                    cur = cur.getParent();
                    if (cur == null) {
                        break;
                    }
                }
            }
        }
        if (root == null || !Files.isRegularFile(root.resolve("data/hall_layout.json"))) {
            throw new IllegalStateException(
                    "找不到工作区根目录（需包含 data/hall_layout.json）；请用 -Dsgs.workspace=<路径> 指定");
        }
        return new Workspace(root, DemoConfig.load(root.resolve("m1_hall/config/demo.properties")));
    }

    public Path resolve(String localRel) {
        return root.resolve(localRel);
    }

    public String readText(String localRel) throws IOException {
        return Files.readString(resolve(localRel), StandardCharsets.UTF_8);
    }

    /** 同 readText，但把 IO 异常包装为 RuntimeException（供 render 线程外的初始化使用）。 */
    public String readTextUnchecked(String localRel) {
        try {
            return readText(localRel);
        } catch (IOException e) {
            throw new IllegalStateException("读取失败: " + localRel, e);
        }
    }

    /** demo.properties：jumpBtn 开关、调试标签等。 */
    public static final class DemoConfig {
        public final boolean showJumpBtn;
        public final boolean debugLabels;
        /** 帧率模式：60 / 120 / display（跟随显示器）。 */
        public final String fpsMode;

        private DemoConfig(boolean showJumpBtn, boolean debugLabels, String fpsMode) {
            this.showJumpBtn = showJumpBtn;
            this.debugLabels = debugLabels;
            this.fpsMode = fpsMode;
        }

        static DemoConfig load(Path file) {
            boolean jump = true;
            boolean labels = false;
            String fps = "60";
            if (Files.isRegularFile(file)) {
                Properties p = new Properties();
                try (var in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    p.load(in);
                    jump = !"false".equals(p.getProperty("hall.jumpBtn.visible", "true").trim());
                    labels = "true".equals(p.getProperty("hall.debugLabels", "false").trim());
                    fps = normalizeFpsMode(p.getProperty("hall.fpsMode", "60"));
                } catch (IOException e) {
                    throw new IllegalStateException("读取配置失败: " + file, e);
                }
            }
            return new DemoConfig(jump, labels, fps);
        }

        private static String normalizeFpsMode(String v) {
            String s = v == null ? "60" : v.trim().toLowerCase();
            return ("120".equals(s) || "display".equals(s)) ? s : "60";
        }

        public List<String> describe() {
            List<String> out = new ArrayList<>();
            out.add("hall.jumpBtn.visible=" + showJumpBtn);
            out.add("hall.debugLabels=" + debugLabels);
            out.add("hall.fpsMode=" + fpsMode);
            return out;
        }
    }
}
