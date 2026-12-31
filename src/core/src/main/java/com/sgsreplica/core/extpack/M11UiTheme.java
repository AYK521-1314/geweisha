package com.sgsreplica.core.extpack;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M11-1 主题组件底座：Design Tokens、九宫格按钮、矢量图标集、头像框、红点角标与状态灯参数。
 *
 * <p>纯 Java 数据定义，不依赖 LibGDX；全部参数为项目自绘，无官方或第三方素材，
 * 以 M6 {@link ExtPackLayer#UiThemePack} 层清单挂载，台账完整，公开线可整包替换。
 */
public final class M11UiTheme {
    public static final String PACK_ID = "m11-ui-theme-base";
    public static final String THEME_ID = "m11-sanguo-gold-v1";
    public static final String TOKEN_ASSET = "data/ui_theme/m11_tokens.json";
    public static final String LICENSE = "CC0-1.0（项目自绘主题参数，公开线可用）";
    public static final String LICENSE_URL = "https://creativecommons.org/publicdomain/zero/1.0/";

    /** 色板 Token（#RRGGBB）。 */
    public static final Map<String, String> PALETTE = new LinkedHashMap<>();

    static {
        PALETTE.put("bgDeep", "#141924");
        PALETTE.put("panelBg", "#232B3A");
        PALETTE.put("panelAlt", "#2D384B");
        PALETTE.put("panelPressed", "#3B2F1E");
        PALETTE.put("gold", "#E8C274");
        PALETTE.put("goldDim", "#806340");
        PALETTE.put("textPrimary", "#F5F0E3");
        PALETTE.put("textMuted", "#ABB8CC");
        PALETTE.put("success", "#47CC8C");
        PALETTE.put("danger", "#E05E57");
        PALETTE.put("warning", "#E9A23B");
        PALETTE.put("info", "#4D99E6");
        PALETTE.put("offline", "#6C7687");
        PALETTE.put("white", "#FFFFFF");
    }

    /** 九宫格按钮规范：四角保护不拉伸，四边与中心拉伸。 */
    public record NinePatchSpec(String name, int left, int top, int right, int bottom,
                                String fillColor, String borderColor, String pressedBorderColor) {
        public boolean validFor(float w, float h) {
            return left >= 0 && right >= 0 && top >= 0 && bottom >= 0
                    && left + right < w && top + bottom < h;
        }
    }

    /** 矢量图标图元：kind 支持 ring/dot/rect/line；line 为 x1,y1,x2,y2，其余为 cx,cy,r。 */
    public record IconGlyph(String kind, float a, float b, float c, float d) {
        public boolean normalizedValid() {
            return Math.min(Math.min(a, b), Math.min(c, d)) >= -0.05f
                    && Math.max(Math.max(a, b), Math.max(c, d)) <= 1.05f;
        }
    }

    /** 命名矢量图标。 */
    public record IconSpec(String name, List<IconGlyph> glyphs) {
        public IconSpec {
            glyphs = List.copyOf(glyphs);
        }
    }

    /** 头像框规范。 */
    public record AvatarFrameSpec(String name, float borderWidth, float innerPadding,
                                  String borderColor, String accentColor) {
    }

    /** 红点/计数角标规范。 */
    public record BadgeSpec(int dotDiameter, int minWidth, int height, int maxNumber,
                            String backgroundColor, String textColor) {
        public String labelFor(int count, boolean dotOnly) {
            if (dotOnly || count <= 0) {
                return "";
            }
            return count > maxNumber ? maxNumber + "+" : String.valueOf(count);
        }
    }

    /** 在线状态灯规范；pulsePeriodMs=0 表示常亮不呼吸。 */
    public record StatusLightSpec(String state, String colorToken, long pulsePeriodMs, String label) {
    }

    public static final NinePatchSpec BUTTON_PRIMARY = new NinePatchSpec("primary", 10, 10, 10, 10,
            PALETTE.get("panelPressed"), PALETTE.get("gold"), PALETTE.get("white"));
    public static final NinePatchSpec BUTTON_SECONDARY = new NinePatchSpec("secondary", 10, 10, 10, 10,
            PALETTE.get("panelAlt"), PALETTE.get("goldDim"), PALETTE.get("gold"));
    public static final NinePatchSpec BUTTON_DISABLED = new NinePatchSpec("disabled", 10, 10, 10, 10,
            PALETTE.get("panelBg"), PALETTE.get("offline"), PALETTE.get("offline"));

    public static final List<NinePatchSpec> NINE_PATCHES = List.of(
            BUTTON_PRIMARY, BUTTON_SECONDARY, BUTTON_DISABLED);

    public static final AvatarFrameSpec FRAME_STANDARD = new AvatarFrameSpec("standard", 2f, 3f,
            PALETTE.get("goldDim"), PALETTE.get("gold"));
    public static final AvatarFrameSpec FRAME_HOST = new AvatarFrameSpec("host", 3f, 4f,
            PALETTE.get("gold"), PALETTE.get("warning"));
    public static final List<AvatarFrameSpec> AVATAR_FRAMES = List.of(FRAME_STANDARD, FRAME_HOST);

    public static final BadgeSpec BADGE_DEFAULT = new BadgeSpec(14, 24, 20, 99,
            PALETTE.get("danger"), PALETTE.get("textPrimary"));

    public static List<StatusLightSpec> statusLights() {
        return List.of(
                new StatusLightSpec("online", "success", 1600L, "在线"),
                new StatusLightSpec("busy", "danger", 0L, "忙碌/对局中"),
                new StatusLightSpec("away", "warning", 2200L, "暂离"),
                new StatusLightSpec("offline", "offline", 0L, "离线"),
                new StatusLightSpec("connecting", "info", 800L, "连接中"));
    }

    private static IconGlyph line(float x1, float y1, float x2, float y2) {
        return new IconGlyph("line", x1, y1, x2, y2);
    }

    private static IconGlyph ring(float cx, float cy, float r) {
        return new IconGlyph("ring", cx, cy, r, 0f);
    }

    private static IconGlyph dot(float cx, float cy, float r) {
        return new IconGlyph("dot", cx, cy, r, 0f);
    }

    private static IconGlyph rect(float cx, float cy, float r) {
        return new IconGlyph("rect", cx, cy, r, 0f);
    }

    /** M11 标准矢量图标集（24 个，公开线可直接使用）。 */
    public static Map<String, IconSpec> iconSet() {
        Map<String, IconSpec> m = new LinkedHashMap<>();
        m.put("friend", new IconSpec("friend", List.of(ring(0.5f, 0.34f, 0.18f), ring(0.5f, 0.82f, 0.3f))));
        m.put("room", new IconSpec("room", List.of(rect(0.5f, 0.52f, 0.36f), line(0.35f, 0.95f, 0.35f, 0.7f))));
        m.put("settings", new IconSpec("settings", List.of(ring(0.5f, 0.5f, 0.32f), ring(0.5f, 0.5f, 0.12f))));
        m.put("sound", new IconSpec("sound", List.of(dot(0.3f, 0.5f, 0.16f), line(0.55f, 0.28f, 0.75f, 0.14f),
                line(0.55f, 0.72f, 0.75f, 0.86f))));
        m.put("music", new IconSpec("music", List.of(line(0.38f, 0.25f, 0.38f, 0.75f),
                line(0.38f, 0.25f, 0.78f, 0.18f), dot(0.28f, 0.78f, 0.12f))));
        m.put("refresh", new IconSpec("refresh", List.of(ring(0.5f, 0.5f, 0.32f), line(0.72f, 0.2f, 0.9f, 0.34f))));
        m.put("check", new IconSpec("check", List.of(line(0.2f, 0.52f, 0.42f, 0.75f),
                line(0.42f, 0.75f, 0.82f, 0.25f))));
        m.put("close", new IconSpec("close", List.of(line(0.24f, 0.24f, 0.76f, 0.76f),
                line(0.76f, 0.24f, 0.24f, 0.76f))));
        m.put("lock", new IconSpec("lock", List.of(rect(0.5f, 0.65f, 0.3f), ring(0.5f, 0.32f, 0.2f))));
        m.put("star", new IconSpec("star", List.of(line(0.5f, 0.1f, 0.9f, 0.5f), line(0.9f, 0.5f, 0.5f, 0.9f),
                line(0.5f, 0.9f, 0.1f, 0.5f), line(0.1f, 0.5f, 0.5f, 0.1f))));
        m.put("clock", new IconSpec("clock", List.of(ring(0.5f, 0.5f, 0.38f), line(0.5f, 0.5f, 0.5f, 0.22f),
                line(0.5f, 0.5f, 0.7f, 0.58f))));
        m.put("play", new IconSpec("play", List.of(line(0.3f, 0.22f, 0.3f, 0.78f),
                line(0.3f, 0.22f, 0.82f, 0.5f), line(0.3f, 0.78f, 0.82f, 0.5f))));
        m.put("gift", new IconSpec("gift", List.of(rect(0.5f, 0.62f, 0.34f), line(0.5f, 0.28f, 0.5f, 0.95f))));
        m.put("card", new IconSpec("card", List.of(rect(0.5f, 0.5f, 0.3f), line(0.35f, 0.35f, 0.65f, 0.35f))));
        m.put("shield", new IconSpec("shield", List.of(ring(0.5f, 0.44f, 0.36f), dot(0.5f, 0.5f, 0.12f))));
        m.put("arrowRight", new IconSpec("arrowRight", List.of(line(0.2f, 0.5f, 0.8f, 0.5f),
                line(0.8f, 0.5f, 0.55f, 0.25f), line(0.8f, 0.5f, 0.55f, 0.75f))));
        m.put("plus", new IconSpec("plus", List.of(line(0.2f, 0.5f, 0.8f, 0.5f), line(0.5f, 0.2f, 0.5f, 0.8f))));
        m.put("wifi", new IconSpec("wifi", List.of(ring(0.5f, 0.85f, 0.12f), line(0.25f, 0.5f, 0.75f, 0.5f))));
        m.put("crown", new IconSpec("crown", List.of(dot(0.5f, 0.62f, 0.34f), dot(0.24f, 0.3f, 0.1f),
                dot(0.76f, 0.3f, 0.1f))));
        m.put("host", new IconSpec("host", List.of(ring(0.5f, 0.38f, 0.2f), dot(0.5f, 0.8f, 0.26f))));
        m.put("calibrate", new IconSpec("calibrate", List.of(ring(0.5f, 0.5f, 0.36f), line(0.5f, 0.06f, 0.5f, 0.3f),
                line(0.5f, 0.7f, 0.5f, 0.94f))));
        m.put("server", new IconSpec("server", List.of(rect(0.5f, 0.3f, 0.34f), rect(0.5f, 0.72f, 0.34f),
                dot(0.28f, 0.3f, 0.05f))));
        m.put("arrowLeft", new IconSpec("arrowLeft", List.of(line(0.8f, 0.5f, 0.2f, 0.5f),
                line(0.2f, 0.5f, 0.45f, 0.25f), line(0.2f, 0.5f, 0.45f, 0.75f))));
        m.put("bell", new IconSpec("bell", List.of(dot(0.5f, 0.5f, 0.3f), dot(0.5f, 0.86f, 0.08f))));
        return m;
    }

    /** 汇总为可序列化 Map（顺序固定，保证 JSON 与 SHA 稳定）。 */
    public static Map<String, Object> themeMap() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema", "m11-ui-theme-v1");
        root.put("themeId", THEME_ID);
        root.put("palette", PALETTE);
        Map<String, Object> spacing = new LinkedHashMap<>();
        spacing.put("unit", 4);
        spacing.put("radiusSm", 4);
        spacing.put("radiusMd", 8);
        spacing.put("radiusLg", 14);
        spacing.put("borderThin", 1);
        spacing.put("borderRegular", 2);
        spacing.put("borderThick", 3);
        root.put("spacingAndBorders", spacing);
        Map<String, Object> font = new LinkedHashMap<>();
        font.put("captionScale", 0.85);
        font.put("bodyScale", 1.0);
        font.put("titleScale", 1.35);
        font.put("minContrastRatio", 4.5);
        root.put("typography", font);
        Map<String, Object> motion = new LinkedHashMap<>();
        motion.put("fastMs", 120);
        motion.put("normalMs", 220);
        motion.put("slowMs", 360);
        motion.put("easing", "easeOutCubic");
        root.put("motion", motion);

        List<Object> nine = new ArrayList<>();
        for (NinePatchSpec n : NINE_PATCHES) {
            Map<String, Object> nm = new LinkedHashMap<>();
            nm.put("name", n.name());
            nm.put("insets", List.of(n.left(), n.top(), n.right(), n.bottom()));
            nm.put("fillColor", n.fillColor());
            nm.put("borderColor", n.borderColor());
            nm.put("pressedBorderColor", n.pressedBorderColor());
            nine.add(nm);
        }
        root.put("ninePatch", nine);

        List<Object> icons = new ArrayList<>();
        for (IconSpec ic : iconSet().values()) {
            Map<String, Object> im = new LinkedHashMap<>();
            im.put("name", ic.name());
            List<Object> gs = new ArrayList<>();
            for (IconGlyph g : ic.glyphs()) {
                gs.add(List.of(g.kind(), g.a(), g.b(), g.c(), g.d()));
            }
            im.put("glyphs", gs);
            icons.add(im);
        }
        root.put("icons", icons);

        List<Object> frames = new ArrayList<>();
        for (AvatarFrameSpec f : AVATAR_FRAMES) {
            frames.add(Map.of("name", f.name(), "borderWidth", f.borderWidth(), "innerPadding", f.innerPadding(),
                    "borderColor", f.borderColor(), "accentColor", f.accentColor()));
        }
        root.put("avatarFrames", frames);
        root.put("badge", Map.of("dotDiameter", BADGE_DEFAULT.dotDiameter(), "minWidth", BADGE_DEFAULT.minWidth(),
                "height", BADGE_DEFAULT.height(), "maxNumber", BADGE_DEFAULT.maxNumber(),
                "backgroundColor", BADGE_DEFAULT.backgroundColor(), "textColor", BADGE_DEFAULT.textColor()));
        List<Object> lights = new ArrayList<>();
        for (StatusLightSpec s : statusLights()) {
            lights.add(Map.of("state", s.state(), "colorToken", s.colorToken(),
                    "pulsePeriodMs", s.pulsePeriodMs(), "label", s.label()));
        }
        root.put("statusLights", lights);
        Map<String, Object> lineMeta = new LinkedHashMap<>();
        lineMeta.put("officialAssets", false);
        lineMeta.put("origin", "self-authored-vector-and-tokens");
        lineMeta.put("replaceStrategy", "UiThemePack 整包替换，无需修改 UI 代码");
        root.put("assetLinePolicy", lineMeta);
        return root;
    }

    public static String themeJson() {
        return ExtPackJson.write(themeMap()) + "\n";
    }

    /** 幂等落盘主题 Token 文件，返回绝对路径。 */
    public static Path writeTokenAsset(Path workspaceRoot) {
        Path target = workspaceRoot.resolve(TOKEN_ASSET);
        try {
            Files.createDirectories(target.getParent());
            byte[] bytes = themeJson().getBytes(StandardCharsets.UTF_8);
            if (!Files.isRegularFile(target) || !java.util.Arrays.equals(Files.readAllBytes(target), bytes)) {
                Files.write(target, bytes);
            }
            return target;
        } catch (IOException e) {
            throw new UncheckedIOException("写入 M11 Token 资产失败: " + target, e);
        }
    }

    /** 构造纳入 M6 UiThemePack 层的主题包清单（含完整来源/作者/许可证/SHA256 台账）。 */
    public static ExtPackManifest manifest(Path workspaceRoot) {
        Path asset = workspaceRoot.resolve(TOKEN_ASSET);
        long size;
        try {
            size = Files.size(asset);
        } catch (IOException e) {
            throw new UncheckedIOException("缺少 M11 Token 资产，请先 writeTokenAsset: " + asset, e);
        }
        return ExtPackManifest.builder(PACK_ID, ExtPackLayer.UiThemePack)
                .version("1.0.0")
                .addDependency("builtin-rule-official-86", "^1.0.0")
                .addFile(TOKEN_ASSET, size, ExtPackValidator.sha256Hex(asset))
                .addLedger(TOKEN_ASSET, "self-authored-design-tokens", "sgs-replica-team", LICENSE, LICENSE_URL,
                        "M11-1 Design Tokens/九宫格/矢量图标/头像框/角标/状态灯纯参数，零外部素材")
                .themeId(THEME_ID)
                .publicLine(Map.of("officialAssets", false, "assetOrigin", "self-authored",
                        "replacementLayer", "UiThemePack"))
                .rulepackConfig(Map.of("m11ComponentCount", 6, "iconCount", iconSet().size(),
                        "ninePatchCount", NINE_PATCHES.size(), "statusLightCount", statusLights().size()))
                .build();
    }

    private M11UiTheme() {
    }
}
