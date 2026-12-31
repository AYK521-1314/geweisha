package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.extpack.M11UiTheme;

import java.util.Map;

/**
 * M11-1 主题组件 LibGDX 绘制器：九宫格按钮、矢量图标、头像框、红点角标与状态灯。
 * 全部形状自绘，不读取任何官方图集；参数来自 core {@link M11UiTheme}，供 M11-2～M11-4 页面复用。
 */
public final class M11ThemeWidgets {
    private M11ThemeWidgets() {
    }

    public static Color color(String hex) {
        return new Color(Color.valueOf(hex.startsWith("#") ? hex.substring(1) : hex));
    }

    /** 按九宫格保护边绘制（四角不拉伸、四边单轴拉伸、中心平铺）。 */
    public static void ninePatchButton(Batch batch, TextureRegion white, MatchFontSet fonts,
                                       M11UiTheme.NinePatchSpec spec, String label,
                                       float x, float y, float w, float h, String state) {
        boolean pressed = "pressed".equals(state);
        boolean disabled = "disabled".equals(state);
        String borderHex = pressed ? spec.pressedBorderColor() : spec.borderColor();
        Color fill = color(spec.fillColor());
        Color border = color(disabled ? M11UiTheme.PALETTE.get("offline") : borderHex);
        if (pressed) {
            fill = color(M11UiTheme.PALETTE.get("panelPressed"));
        }
        int l = (int) Math.min(spec.left(), w / 3f);
        int r = (int) Math.min(spec.right(), w / 3f);
        int t = (int) Math.min(spec.top(), h / 3f);
        int b = (int) Math.min(spec.bottom(), h / 3f);
        float thick = 2f;
        M2Draw.rect(batch, white, x + l, y + b, w - l - r, h - t - b, fill);
        // 四边拉伸条（边厚 thick，避免大块边框遮挡填充）
        M2Draw.rect(batch, white, x + l, y + h - t, w - l - r, Math.min(t, thick), border);
        M2Draw.rect(batch, white, x + l, y, w - l - r, Math.min(b, thick), border);
        M2Draw.rect(batch, white, x, y + b, Math.min(l, thick), h - t - b, border);
        M2Draw.rect(batch, white, x + w - r, y + b, Math.min(r, thick), h - t - b, border);
        // 四角保护块（外角小方块，体现角部独立保护不拉伸）
        M2Draw.rect(batch, white, x, y + h - t, l, t, fill);
        M2Draw.rect(batch, white, x + w - r, y + h - t, r, t, fill);
        M2Draw.rect(batch, white, x, y, l, b, fill);
        M2Draw.rect(batch, white, x + w - r, y, r, b, fill);
        M2Draw.border(batch, white, x, y, w, h, border, pressed ? 2.5f : 1.6f);
        if (fonts != null && label != null && !label.isEmpty()) {
            float scale = 0.95f;
            float tw = label.length() * 20f * scale;
            M2Draw.textScaled(batch, fonts.body, label, x + Math.max(12f, (w - tw) / 2f),
                    y + (h - 20f) / 2f - 2f, disabled ? M2Draw.MUTED : M2Draw.TEXT, scale);
        }
    }

    private static com.badlogic.gdx.graphics.g2d.TextureRegion circleRegion;

    /** 真圆形纹理：替代旧十字矩形近似，彻底消除红/绿小方块观感。 */
    private static com.badlogic.gdx.graphics.g2d.TextureRegion circleRegion() {
        if (circleRegion != null) {
            return circleRegion;
        }
        com.badlogic.gdx.graphics.Pixmap pm = new com.badlogic.gdx.graphics.Pixmap(
                64, 64, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
        pm.setColor(com.badlogic.gdx.graphics.Color.WHITE);
        pm.fillCircle(32, 32, 31);
        com.badlogic.gdx.graphics.Texture tex = new com.badlogic.gdx.graphics.Texture(pm);
        tex.setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Linear,
                com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        pm.dispose();
        circleRegion = new com.badlogic.gdx.graphics.g2d.TextureRegion(tex);
        return circleRegion;
    }

    private static void stampDot(Batch batch, TextureRegion white, float cx, float cy, float radius, Color c) {
        float s = radius * 2f;
        batch.setColor(c);
        batch.draw(circleRegion(), cx - radius, M2Draw.H - cy - radius, s, s);
        batch.setColor(Color.WHITE);
    }

    /** 单四边形旋转线段：取代逐像素方块，保持同等光效同时将每帧精灵数压低一个量级。 */
    private static void drawLine(Batch batch, TextureRegion white, float x1, float y1, float x2, float y2,
                                 float stroke, Color c) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.01f) return;
        float cx = (x1 + x2) / 2f, cy = M2Draw.H - (y1 + y2) / 2f;
        float angle = (float) Math.toDegrees(Math.atan2(-dy, dx));
        batch.setColor(c);
        batch.draw(white, cx - len / 2f, cy - stroke / 2f, len / 2f, stroke / 2f,
                len, stroke, 1f, 1f, angle);
        batch.setColor(Color.WHITE);
    }

    /** 绘制矢量图标（坐标系 y 向上，与其他 M2Draw 调用一致）。 */
    public static void icon(Batch batch, TextureRegion white, M11UiTheme.IconSpec icon,
                            float x, float y, float size, Color tint) {
        if (icon == null) {
            return;
        }
        float stroke = Math.max(2f, size * 0.075f);
        for (M11UiTheme.IconGlyph g : icon.glyphs()) {
            switch (g.kind()) {
                case "line" -> drawLine(batch, white, x + g.a() * size, y + (1f - g.b()) * size,
                        x + g.c() * size, y + (1f - g.d()) * size, stroke, tint);
                case "ring" -> {
                    int seg = 14;
                    for (int i = 0; i < seg; i++) {
                        double ang = 2.0 * Math.PI * i / seg;
                        float px = x + (g.a() + (float) Math.cos(ang) * g.c()) * size;
                        float py = y + (1f - (g.b() + (float) Math.sin(ang) * g.c())) * size;
                        M2Draw.rect(batch, white, px - stroke / 2f, py - stroke / 2f, stroke, stroke, tint);
                    }
                }
                case "dot" -> stampDot(batch, white, x + g.a() * size, y + (1f - g.b()) * size,
                        g.c() * size, tint);
                case "rect" -> {
                    float rw = g.c() * size * 2f;
                    float rh = g.c() * size * 1.6f;
                    float rx = x + g.a() * size - rw / 2f;
                    float ry = y + (1f - g.b()) * size - rh / 2f;
                    M2Draw.border(batch, white, rx, ry, rw, rh, tint, stroke * 0.8f);
                }
                default -> { }
            }
        }
    }

    /** 头像框：外描边、内衬与右上角身份/房主点缀。 */
    public static void avatarFrame(Batch batch, TextureRegion white, TextureRegion portrait,
                                   M11UiTheme.AvatarFrameSpec frame, float x, float y, float size,
                                   boolean showHostCrown) {
        Color border = color(frame.borderColor());
        M2Draw.rect(batch, white, x - frame.borderWidth(), y - frame.borderWidth(),
                size + frame.borderWidth() * 2f, size + frame.borderWidth() * 2f, border);
        M2Draw.rect(batch, white, x, y, size, size, color(M11UiTheme.PALETTE.get("panelAlt")));
        if (portrait != null) {
            float pad = frame.innerPadding();
            M2Draw.imageExact(batch, portrait, x + pad, y + pad, size - pad * 2f, size - pad * 2f);
        }
        if (showHostCrown) {
            icon(batch, white, M11UiTheme.iconSet().get("crown"),
                    x + size - 22f, y + size - 22f, 24f, color(frame.accentColor()));
        }
    }

    /** 正式数字/文字角标：金边胶囊取代裸红点，杜绝孤立红/黄圆点。 */
    public static void badge(Batch batch, TextureRegion white, MatchFontSet fonts,
                             float cx, float cy, int count, boolean dotOnly) {
        String label = dotOnly || count <= 0 ? "新" : String.valueOf(count);
        pillBadge(batch, white, fonts == null ? null : fonts.small, cx - 16, cy - 10, 32, 20, label,
                new Color(0.36f, 0.14f, 0.10f, 0.96f));
    }

    /** 圆角文字胶囊角标（带金描边与语义文字，不做裸色圆点）。 */
    public static void pillBadge(Batch batch, TextureRegion white, BitmapFont fonts,
                                 float x, float y, float w, float h, String label, Color bg) {
        roundedPanel(batch, white, x, y, w, h, bg, color(M11UiTheme.PALETTE.get("gold")), Math.min(9f, h / 2f));
        if (fonts != null && label != null && !label.isEmpty()) {
            float tw = label.length() * 11f;
            M2Draw.textScaled(batch, fonts, label, x + Math.max(3f, (w - tw) / 2f),
                    y + h * 0.18f, M2Draw.TEXT, 0.76f);
        }
    }

    /** 状态徽记：带金环、柔和光晕与确定性脉冲，区别于无语义裸圆点。 */
    public static void statusLight(Batch batch, TextureRegion white, M11UiTheme.StatusLightSpec spec,
                                   float cx, float cy, float elapsedSeconds) {
        Color c = color(M11UiTheme.PALETTE.get(spec.colorToken()));
        double phase = spec.pulsePeriodMs() > 0L
                ? (elapsedSeconds * 1000.0 % spec.pulsePeriodMs()) / spec.pulsePeriodMs() : 0.5d;
        float k = (float) (0.5 + 0.5 * Math.sin(phase * Math.PI * 2.0));
        stampDot(batch, white, cx, cy, 10f + 4f * k, new Color(c.r, c.g, c.b, 0.14f + 0.12f * k));
        stampDot(batch, white, cx, cy, 8f, color(M11UiTheme.PALETTE.get("gold")));
        stampDot(batch, white, cx, cy, 5f, c);
    }

    /** 统一圆角面板：柔和投影 + 圆角填充 + 均匀圆角描边，无直角灰块与虚线框。 */
    public static void roundedPanel(Batch batch, TextureRegion white, float x, float y, float w, float h,
                                    Color fill, Color border, float radius) {
        if (w <= 0 || h <= 0) return;
        float r = Math.max(2f, Math.min(radius, Math.min(w, h) / 3f));
        M2Draw.rect(batch, white, x + 4f, y + 5f, w, h, new Color(0f, 0f, 0f, 0.26f));
        fillRound(batch, white, x, y, w, h, border, r);
        fillRound(batch, white, x + 1.6f, y + 1.6f, w - 3.2f, h - 3.2f, fill, Math.max(1f, r - 1.6f));
    }

    private static void fillRound(Batch batch, TextureRegion white, float x, float y, float w, float h,
                                  Color c, float r) {
        M2Draw.rect(batch, white, x + r, y, w - 2f * r, h, c);
        M2Draw.rect(batch, white, x, y + r, w, h - 2f * r, c);
        stampDot(batch, white, x + r, y + r, r, c);
        stampDot(batch, white, x + w - r, y + r, r, c);
        stampDot(batch, white, x + r, y + h - r, r, c);
        stampDot(batch, white, x + w - r, y + h - r, r, c);
    }

    /** 选中态高亮描边与呼吸光晕（仅边缘发光，不覆盖中心底色与文字对比度）。 */
    public static void glowBorder(Batch batch, TextureRegion white, float x, float y, float w, float h,
                                  float elapsedSeconds) {
        float k = 0.5f + 0.5f * (float) Math.sin(elapsedSeconds * 3.2d);
        Color outer = new Color(0.98f, 0.80f, 0.40f, 0.14f + 0.12f * k);
        Color inner = new Color(0.98f, 0.86f, 0.52f, 0.30f + 0.18f * k);
        Color gold = color(M11UiTheme.PALETTE.get("gold"));
        float[][] edges = {{x, y, x + w, y}, {x, y + h, x + w, y + h},
                {x, y, x, y + h}, {x + w, y, x + w, y + h}};
        for (float[] e : edges) {
            drawLine(batch, white, e[0], e[1], e[2], e[3], 12f, outer);
            drawLine(batch, white, e[0], e[1], e[2], e[3], 5f, inner);
            drawLine(batch, white, e[0], e[1], e[2], e[3], 2.6f, gold);
        }
    }

    /** 官方风格立体城池节点按钮：城垛/屋檐/旗帜/高亮描边与进度光晕，无灰块与无语义矩形。 */
    public static void cityNode(Batch batch, TextureRegion white, BitmapFont fonts,
                                float cx, float cy, String label, boolean unlocked, boolean selected,
                                float elapsedSeconds) {
        Color gold = color(M11UiTheme.PALETTE.get("gold"));
        float w = 104f, h = 78f;
        float x = cx - w / 2f, y = cy - h / 2f;
        // 底座投影 + 城台
        stampDot(batch, white, cx, cy + 38f, 46f, new Color(0f, 0f, 0f, 0.32f));
        Color wall = unlocked ? new Color(0.58f, 0.42f, 0.24f, 1f) : new Color(0.35f, 0.34f, 0.33f, 0.96f);
        Color roof = unlocked ? new Color(0.72f, 0.48f, 0.22f, 1f) : new Color(0.44f, 0.42f, 0.40f, 1f);
        if (selected) glowBorder(batch, white, x - 6, y - 6, w + 12, h + 12, elapsedSeconds);
        roundedPanel(batch, white, x, y + 22, w, 46, wall, gold, 10f);
        // 城垛
        for (int i = 0; i < 4; i++) {
            M2Draw.rect(batch, white, x + 8 + i * 24, y + 12, 16, 14, wall);
            M2Draw.rect(batch, white, x + 8 + i * 24, y + 12, 16, 2.5f, gold);
        }
        // 飞檐屋顶（两层）
        roundedPanel(batch, white, x + 14, y + 2, w - 28, 16, roof, gold, 6f);
        drawLine(batch, white, x + 6, y + 12, x + w - 6, y + 12, 3f, gold);
        // 城门拱形
        stampDot(batch, white, cx, y + 56, 13f, new Color(0.20f, 0.14f, 0.10f, 1f));
        M2Draw.rect(batch, white, cx - 13, y + 56, 26, 12, new Color(0.20f, 0.14f, 0.10f, 1f));
        M2Draw.border(batch, white, cx - 13, y + 56, 26, 12, gold, 1.4f);
        if (unlocked) {
            drawLine(batch, white, x + w - 14, y + 2, x + w - 14, y - 16, 2f, gold);
            stampDot(batch, white, x + w - 7, y - 12, 6f, new Color(0.86f, 0.28f, 0.20f, 0.95f));
        }
        if (fonts != null && label != null) {
            float tw = label.length() * 13f;
            pillBadge(batch, white, fonts, cx - Math.max(30f, tw / 2f + 8f), y + h + 2,
                    Math.max(60f, tw + 16f), 22f, label,
                    unlocked ? new Color(0.28f, 0.20f, 0.12f, 0.98f) : new Color(0.22f, 0.22f, 0.24f, 0.96f));
        }
    }

    /** 带光效的指向动画箭头（多层光带 + 流动光点 + 箭簇），取代细黄线与小黄方块。 */
    public static void arrowBeam(Batch batch, TextureRegion white, float x1, float y1, float x2, float y2,
                                 float elapsedSeconds) {
        Color gold = color(M11UiTheme.PALETTE.get("gold"));
        drawLine(batch, white, x1, y1, x2, y2, 14f, new Color(gold.r, gold.g, gold.b, 0.10f));
        drawLine(batch, white, x1, y1, x2, y2, 7f, new Color(gold.r, gold.g, gold.b, 0.26f));
        drawLine(batch, white, x1, y1, x2, y2, 2.6f, new Color(1f, 0.92f, 0.68f, 0.92f));
        float ang = (float) Math.atan2(y2 - y1, x2 - x1);
        for (int i = 0; i < 3; i++) {
            float u = ((elapsedSeconds * 0.65f + i / 3f) % 1f);
            stampDot(batch, white, x1 + (x2 - x1) * u, y1 + (y2 - y1) * u, 3.2f,
                    new Color(1f, 0.95f, 0.75f, 0.78f));
        }
        float head = 16f;
        drawLine(batch, white, x2, y2, x2 - head * (float) Math.cos(ang - 0.55),
                y2 - head * (float) Math.sin(ang - 0.55), 3.4f, gold);
        drawLine(batch, white, x2, y2, x2 - head * (float) Math.cos(ang + 0.55),
                y2 - head * (float) Math.sin(ang + 0.55), 3.4f, gold);
        stampDot(batch, white, x2, y2, 11f, new Color(gold.r, gold.g, gold.b, 0.22f));
        stampDot(batch, white, x2, y2, 4.5f, new Color(1f, 0.95f, 0.78f, 0.96f));
    }

    /** 地图连线：带柔和光晕与实线核心。 */
    public static void glowLine(Batch batch, TextureRegion white, float x1, float y1, float x2, float y2,
                                float stroke, Color c) {
        drawLine(batch, white, x1, y1, x2, y2, stroke * 2.6f, new Color(c.r, c.g, c.b, 0.14f));
        drawLine(batch, white, x1, y1, x2, y2, stroke, c);
    }

    /** 沿进度连线移动的亮点。 */
    public static void dotAt(Batch batch, TextureRegion white, float cx, float cy, float radius, Color c) {
        stampDot(batch, white, cx, cy, radius * 2.2f, new Color(c.r, c.g, c.b, 0.22f));
        stampDot(batch, white, cx, cy, radius, c);
    }

    /** 正式灵石/水晶徽记（矢量菱形 + 光晕，替代图集拼贴点阵）。 */
    public static void crystalIcon(Batch batch, TextureRegion white, float x, float y, float size) {
        float cx = x + size / 2f, cy = y + size / 2f, r = size * 0.42f;
        stampDot(batch, white, cx, cy, r + 3f, new Color(0.30f, 0.62f, 0.90f, 0.16f));
        Color gold = color(M11UiTheme.PALETTE.get("gold"));
        drawLine(batch, white, cx, cy - r, cx + r, cy, 2f, gold);
        drawLine(batch, white, cx + r, cy, cx, cy + r, 2f, gold);
        drawLine(batch, white, cx, cy + r, cx - r, cy, 2f, gold);
        drawLine(batch, white, cx - r, cy, cx, cy - r, 2f, gold);
        stampDot(batch, white, cx, cy, r * 0.42f, new Color(0.30f, 0.68f, 0.95f, 0.90f));
    }

    /** 正式头像框：真实头像 + 灰度/未拥有罩 + 明确文字角标，禁止纯黑剪影。 */
    /** 官方头像框（GeneralAvatarBg 68×68 等比）+ 真实头像 + 灰度罩 + 官方标签，零自绘底板。 */
    public static void tonedAvatar(OfficialUiPack ui, Batch batch, TextureRegion white, TextureRegion portrait,
                                   BitmapFont fonts, float x, float y, float size, String tag, boolean gray) {
        ui.drawFrameNative(batch, "res/assets/baseUI/baseComp.atlas", "GeneralAvatarBg.png",
                x - 2f, y - 2f, (size + 4f) / 68f);
        if (portrait != null) {
            ui.drawPngFitRegion(batch, portrait, x + 2f, y + 2f, size - 4f, size - 4f);
            if (gray) {
                batch.setColor(0.42f, 0.44f, 0.48f, 0.56f);
                batch.draw(white, x + 2f, M2Draw.H - (y + 2f) - (size - 4f), size - 4f, size - 4f);
                batch.setColor(Color.WHITE);
            }
        } else {
            ui.drawFrameNative(batch, "res/assets/baseUI/baseComp.atlas", "GeneralGradeFrame1.png",
                    x + size * 0.12f, y + size * 0.12f, size * 0.76f / 42f);
        }
        if (tag != null && !tag.isEmpty()) {
            ui.drawTag(batch, fonts, tag, x - 2f, y + size - 16f,
                    Math.min(size + 64f, tag.length() * 12f + 10f), 16f, false);
        }
    }

    /** M11-1 组件总览面板（供截图复核与后续页面接入参考）。 */
    public static void renderShowcase(Batch batch, TextureRegion white, MatchFontSet fonts,
                                      float elapsedSeconds, TextureRegion samplePortrait) {
        M2Draw.rect(batch, white, 0, 0, 1600, 900, color(M11UiTheme.PALETTE.get("bgDeep")));
        M2Draw.rect(batch, white, 80, 50, 1440, 800, color(M11UiTheme.PALETTE.get("panelBg")));
        M2Draw.border(batch, white, 80, 50, 1440, 800, color(M11UiTheme.PALETTE.get("gold")), 2.5f);
        if (fonts != null) {
            M2Draw.text(batch, fonts.title, "M11-1 UI Theme · M6 UiThemePack · 100% Self-drawn",
                    120, 78, M2Draw.GOLD);
        }
        ninePatchButton(batch, white, fonts, M11UiTheme.BUTTON_PRIMARY, "主要操作",
                130, 140, 260, 58, "normal");
        ninePatchButton(batch, white, fonts, M11UiTheme.BUTTON_PRIMARY, "按下反馈",
                410, 140, 260, 58, "pressed");
        ninePatchButton(batch, white, fonts, M11UiTheme.BUTTON_SECONDARY, "次要操作",
                690, 140, 260, 58, "normal");
        ninePatchButton(batch, white, fonts, M11UiTheme.BUTTON_DISABLED, "禁用状态",
                970, 140, 260, 58, "disabled");
        avatarFrame(batch, white, samplePortrait, M11UiTheme.FRAME_STANDARD, 132, 236, 96, false);
        avatarFrame(batch, white, samplePortrait, M11UiTheme.FRAME_HOST, 268, 236, 96, true);
        badge(batch, white, fonts, 236, 330, 8, false);
        badge(batch, white, fonts, 372, 330, 128, false);
        badge(batch, white, fonts, 420, 330, 0, true);
        Map<String, M11UiTheme.IconSpec> icons = M11UiTheme.iconSet();
        int idx = 0;
        for (M11UiTheme.IconSpec ic : icons.values()) {
            float ix = 130 + (idx % 12) * 112;
            float iy = 380 + (idx / 12) * 108;
            M2Draw.rect(batch, white, ix - 6, iy - 6, 56, 56, color(M11UiTheme.PALETTE.get("panelAlt")));
            icon(batch, white, ic, ix, iy, 44, M2Draw.GOLD);
            if (fonts != null) {
                M2Draw.textScaled(batch, fonts.small, ic.name(), ix - 4, iy - 16, M2Draw.MUTED, 0.72f);
            }
            idx++;
        }
        int li = 0;
        for (M11UiTheme.StatusLightSpec s : M11UiTheme.statusLights()) {
            float lx = 170 + li * 280;
            float ly = 605;
            statusLight(batch, white, s, lx, ly, elapsedSeconds);
            if (fonts != null) {
                M2Draw.textScaled(batch, fonts.body, s.state(),
                        lx + 28, ly - 11, M2Draw.TEXT, 0.95f);
            }
            li++;
        }
        if (fonts != null) {
            M2Draw.textScaled(batch, fonts.body, "组件参数底座与界面状态展示 · Tokens / NinePatch / Icons",
                    130, 690, M2Draw.TEXT, 0.92f);
            M2Draw.textScaled(batch, fonts.small,
                    "许可：CC0 自绘参数；扩展包整层替换 · 24 Icons / 3 Buttons / 5 Status",
                    130, 735, M2Draw.MUTED, 0.9f);
        }
    }
}
