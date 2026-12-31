package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.utils.Array;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 戈帷杀 Android 国风 UI 绘图工具：统一色板、程序化 9-slice、渐变、文字排版与命中区。
 *
 * <p>全部纹理由代码生成（深墨底＋鎏金描边），不依赖外部切图；字体按需缩放绘制，避免字号错位。
 */
final class UiKit {
    // 样张 v2 色板
    static final Color INK = new Color(0x0A0705ff);
    static final Color INK2 = new Color(0x14100Eff);
    static final Color INK3 = new Color(0x1c1612ff);
    static final Color CINNABAR = new Color(0x8C2A22ff);
    static final Color CINNABAR_HI = new Color(0xb3453aff);
    static final Color GOLD = new Color(0xC8A45Cff);
    static final Color GOLD_HI = new Color(0xEBD09Aff);
    static final Color JADE = new Color(0x6E9B8Eff);
    static final Color CREAM = new Color(0xF0E4C8ff);
    static final Color SAND = new Color(0xbfb08fff);
    static final Color MUTED = new Color(0x8f816bff);
    static final Color RED_ALERT = new Color(0xd8452fff);

    static final float SCREEN_W = 1920f;
    static final float SCREEN_H = 1080f;

    final SpriteBatch batch;
    final GlyphLayout layout = new GlyphLayout();
    float bodyBase = 46f;
    /** 宽屏铺满时设计稿在可见宽度内的水平居中偏移；worldW 为可见逻辑宽度（≥1920）。 */
    float offX = 0f;
    float worldW = SCREEN_W;

    Texture whiteTex;
    Texture fadeUpTex, fadeDownTex;
    Texture shadowTex;
    NinePatchDrawable panelNp, panelHiNp, buttonNp, buttonOnNp, chipNp, cardNp;
    private final Map<String, Texture> cache = new HashMap<>();
    private final List<Texture> owned = new ArrayList<>();

    UiKit(SpriteBatch batch) {
        this.batch = batch;
        buildTextures();
    }

    private void buildTextures() {
        Pixmap w = new Pixmap(2, 2, Pixmap.Format.RGBA8888);
        w.setColor(Color.WHITE);
        w.fill();
        whiteTex = new Texture(w);
        w.dispose();
        owned.add(whiteTex);

        // 垂直渐变（单色 alpha 渐变，tint 决定颜色）
        fadeUpTex = verticalAlpha(64, true);
        fadeDownTex = verticalAlpha(64, false);
        shadowTex = softShadow(96);

        panelNp = nine(patch(96, 96, 10, new Color(0x1d1712ff), new Color(0x120d0aff),
                new Color(0xC8A45C66), true), 26, 26, 26, 26);
        panelHiNp = nine(patch(96, 96, 12, new Color(0x2a2118ff), new Color(0x171009ff),
                new Color(0xC8A45Caa), true), 26, 26, 26, 26);
        buttonNp = nine(patch(72, 72, 9, new Color(0x2a1f15ff), new Color(0x140e09ff),
                new Color(0xC8A45C99), true), 22, 22, 22, 22);
        buttonOnNp = nine(patch(72, 72, 9, new Color(0xF3DDA8ff), new Color(0xA97F42ff),
                new Color(0xFFE9BEee), true), 22, 22, 22, 22);
        chipNp = nine(patch(64, 44, 8, new Color(0x241a11ee), new Color(0x120d09ee),
                new Color(0xC8A45C66), false), 16, 16, 14, 14);
        cardNp = nine(patch(80, 112, 8, new Color(0xf2e3c2ff), new Color(0xd8c39aFF),
                new Color(0x6b4f2cff), false), 14, 14, 14, 14);
    }

    private Texture verticalAlpha(int h, boolean up) {
        Pixmap pm = new Pixmap(2, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < h; y++) {
            float t = y / (float) (h - 1); // 0 底部, 1 顶部（pixmap y 向下，注意 Texture 上传后 y 翻转）
            float a = up ? t : (1f - t);
            int rgb = Color.rgba8888(1f, 1f, 1f, a);
            pm.drawPixel(0, h - 1 - y, rgb);
            pm.drawPixel(1, h - 1 - y, rgb);
        }
        Texture t = new Texture(pm);
        pm.dispose();
        owned.add(t);
        return t;
    }

    private Texture softShadow(int size) {
        Pixmap pm = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        float c = (size - 1) / 2f;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float dx = (x - c) / c, dy = (y - c) / c;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float a = Math.max(0f, 1f - d);
                pm.drawPixel(x, y, Color.rgba8888(0f, 0f, 0f, a * a * 0.55f));
            }
        }
        Texture t = new Texture(pm);
        pm.dispose();
        owned.add(t);
        return t;
    }

    /** 程序化 9-slice 贴图：圆角矩形 + 垂直渐变 + 1px 描边 + 顶部内高光。 */
    private Texture patch(int w, int h, int r, Color top, Color bottom, Color border, boolean hi) {
        Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pm.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < h; y++) {
            float ty = y / (float) (h - 1); // pixmap 顶部 y=0
            float cr = top.r + (bottom.r - top.r) * ty;
            float cg = top.g + (bottom.g - top.g) * ty;
            float cb = top.b + (bottom.b - top.b) * ty;
            for (int x = 0; x < w; x++) {
                float dx = 0, dy = 0;
                if (x < r && y < r) { dx = r - x - 0.5f; dy = r - y - 0.5f; }
                else if (x >= w - r && y < r) { dx = x - (w - r) + 0.5f; dy = r - y - 0.5f; }
                else if (x < r && y >= h - r) { dx = r - x - 0.5f; dy = y - (h - r) + 0.5f; }
                else if (x >= w - r && y >= h - r) { dx = x - (w - r) + 0.5f; dy = y - (h - r) + 0.5f; }
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                if (dist > r + 0.5f) continue;
                boolean edge = false;
                int minX = Math.min(x, w - 1 - x), minY = Math.min(y, h - 1 - y);
                if (minX <= 1 || minY <= 1) edge = true;
                if (dist > r - 1.1f && (dx > 0 || dy > 0)) edge = true;
                Color out;
                if (edge) {
                    out = border;
                } else {
                    float rr = cr, gg = cg, bb = cb;
                    if (hi && minY <= 3 && y < 4) { rr = Math.min(1f, rr + 0.16f); gg = Math.min(1f, gg + 0.14f); bb = Math.min(1f, bb + 0.10f); }
                    out = new Color(rr, gg, bb, 1f);
                }
                pm.drawPixel(x, y, Color.rgba8888(out));
            }
        }
        Texture t = new Texture(pm);
        t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pm.dispose();
        owned.add(t);
        return t;
    }

    private NinePatchDrawable nine(Texture tex, int l, int r, int t, int b) {
        return new NinePatchDrawable(new NinePatch(tex, l, r, t, b));
    }

    // ---------- 基础绘制 ----------

    /** 以顶部为原点的矩形（dy 为距屏幕上沿的像素；h 为高度）。 */
    void rectTop(float dx, float dy, float w, float h, Color c) {
        batch.setColor(c);
        batch.draw(whiteTex, dx, SCREEN_H - dy - h, w, h);
        batch.setColor(Color.WHITE);
    }

    /** 以顶部为原点、横向铺满可见逻辑宽度（宽屏不留边）的色条。 */
    void full(float dy, float h, Color c) {
        rect(offX, SCREEN_H - dy - h, worldW, h, c);
    }

    /** libGDX 底部原点矩形。 */
    void rect(float x, float y, float w, float h, Color c) {
        batch.setColor(c);
        batch.draw(whiteTex, x, y, w, h);
        batch.setColor(Color.WHITE);
    }

    void draw9(NinePatchDrawable d, float x, float y, float w, float h) {
        batch.setColor(Color.WHITE);
        d.draw(batch, x, y, w, h);
    }

    /** 顶部原点的 9-slice 面板。 */
    void panelTop(NinePatchDrawable d, float dx, float dy, float w, float h) {
        draw9(d, dx, SCREEN_H - dy - h, w, h);
    }

    /** 顶部暗角：从顶边向下渐隐的黑色。 */
    void vignetteTop(float h, float alpha) {
        batch.setColor(0f, 0f, 0f, alpha);
        batch.draw(fadeUpTex, 0, SCREEN_H - h, SCREEN_W, h);
        batch.setColor(Color.WHITE);
    }

    void vignetteBottom(float h, float alpha) {
        batch.setColor(0f, 0f, 0f, alpha);
        batch.draw(fadeDownTex, 0, 0, SCREEN_W, h);
        batch.setColor(Color.WHITE);
    }

    void shadow(float cx, float cy, float w, float h) {
        batch.setColor(1f, 1f, 1f, 0.55f);
        batch.draw(shadowTex, cx - w / 2f, cy - h / 2f, w, h);
        batch.setColor(Color.WHITE);
    }

    /** 菱形（旋转 45° 的方块），size 为对角线长度。 */
    void diamond(float cx, float cy, float size, Color fill) {
        float s = size / 1.41421356f;
        batch.setColor(fill);
        batch.draw(whiteTex, cx - s / 2f, cy - s / 2f, s / 2f, s / 2f, s, s, 1f, 1f, 45f, 0, 0, 2, 2, false, false);
        batch.setColor(Color.WHITE);
    }

    /** 菱形印章图标：金边深墨底 + 文字（不旋转）。 */
    void diamondIcon(float cx, float cy, float size, Color fill, Color border, BitmapFont font, String glyph) {
        diamond(cx, cy, size, border);
        diamond(cx, cy, size - 3.5f, fill);
        if (glyph != null && !glyph.isEmpty()) {
            Color old = new Color(font.getColor());
            float scale = 30f / bodyBase;
            textC(font, scale, GOLD_HI, cx, cy + 10f, glyph);
            font.setColor(old);
        }
    }

    // ---------- 文字 ----------

    void text(BitmapFont f, float scale, Color c, float x, float baselineY, String s) {
        if (s == null || s.isEmpty()) return;
        float old = f.getData().scaleY;
        f.getData().setScale(scale);
        f.setColor(c);
        f.draw(batch, s, x, baselineY);
        f.getData().setScale(old == 0 ? 1f : old);
    }

    float textW(BitmapFont f, float scale, String s) {
        if (s == null || s.isEmpty()) return 0f;
        float old = f.getData().scaleY;
        f.getData().setScale(scale);
        layout.setText(f, s);
        float w = layout.width;
        f.getData().setScale(old == 0 ? 1f : old);
        return w;
    }

    void textC(BitmapFont f, float scale, Color c, float cx, float baselineY, String s) {
        if (s == null || s.isEmpty()) return;
        float w = textW(f, scale, s);
        text(f, scale, c, cx - w / 2f, baselineY, s);
    }

    void textR(BitmapFont f, float scale, Color c, float rightX, float baselineY, String s) {
        if (s == null || s.isEmpty()) return;
        float w = textW(f, scale, s);
        text(f, scale, c, rightX - w, baselineY, s);
    }

    /** 按宽度截断加省略号。 */
    String fit(BitmapFont f, float scale, String s, float maxW) {
        if (s == null) return "";
        if (textW(f, scale, s) <= maxW) return s;
        String ell = "…";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            String cand = sb.toString() + s.charAt(i);
            if (textW(f, scale, cand + ell) > maxW) break;
            sb.append(s.charAt(i));
        }
        return sb + ell;
    }

    /** 多行文本（中文逐字换行），返回绘制行数；超出 maxLines 截断。 */
    int wrap(BitmapFont f, float scale, Color c, float x, float firstBaselineY, float maxW, float lineH, String s, int maxLines) {
        if (s == null || s.isEmpty()) return 0;
        List<String> lines = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n') { lines.add(cur.toString()); cur.setLength(0); continue; }
            cur.append(ch);
            if (textW(f, scale, cur.toString()) > maxW) {
                cur.setLength(cur.length() - 1);
                lines.add(cur.toString());
                cur.setLength(0);
                cur.append(ch);
            }
        }
        if (cur.length() > 0) lines.add(cur.toString());
        int n = 0;
        for (String line : lines) {
            if (n >= maxLines) break;
            text(f, scale, c, x, firstBaselineY - n * lineH, line);
            n++;
        }
        return n;
    }

    /** 简单右对齐的数字/文本（占位）。 */
    void sepLine(float dx, float dy, float w, Color c) {
        rectTop(dx, dy, w, 1f, c);
    }

    boolean hit(float tx, float ty, float dx, float dy, float w, float h) {
        // tx,ty 为 libGDX 坐标；dx,dy 为顶部原点
        float top = SCREEN_H - dy;
        return tx >= dx && tx <= dx + w && ty <= top && ty >= top - h;
    }

    // ---------- 纹理缓存 ----------

    Texture tex(String path) {
        if (cache.containsKey(path)) return cache.get(path);
        Texture t = null;
        if (Gdx.files.internal(path).exists()) {
            try {
                t = new Texture(Gdx.files.internal(path));
                t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            } catch (RuntimeException ignored) {
                t = null;
            }
        }
        cache.put(path, t);
        return t;
    }

    /** 绘制保持比例居中裁切的背景/图片（cover）。 */
    boolean drawCover(String path, float x, float y, float w, float h) {
        Texture t = tex(path);
        if (t == null) return false;
        float tw = t.getWidth(), th = t.getHeight();
        float scale = Math.max(w / tw, h / th);
        float sw = w / scale, sh = h / scale;
        float sx = (tw - sw) / 2f, sy = (th - sh) / 2f;
        batch.setColor(Color.WHITE);
        batch.draw(t, x, y, w, h, (int) sx, (int) sy, (int) sw, (int) sh, false, false);
        return true;
    }

    /** 用调用方自管的 Texture 绘制居中裁切图（武将库分页用，避免污染全局缓存）。 */
    boolean drawCoverTex(Texture t, float x, float y, float w, float h) {
        if (t == null) return false;
        float tw = t.getWidth(), th = t.getHeight();
        float scale = Math.max(w / tw, h / th);
        float sw = w / scale, sh = h / scale;
        float sx = (tw - sw) / 2f, sy = (th - sh) / 2f;
        batch.setColor(Color.WHITE);
        batch.draw(t, x, y, w, h, (int) sx, (int) sy, (int) sw, (int) sh, false, false);
        return true;
    }

    /** 绘制图片（拉伸填充指定区域）。 */
    boolean drawStretch(String path, float x, float y, float w, float h) {
        Texture t = tex(path);
        if (t == null) return false;
        batch.setColor(Color.WHITE);
        batch.draw(t, x, y, w, h);
        return true;
    }

    void dispose() {
        for (Texture t : owned) t.dispose();
        for (Texture t : cache.values()) if (t != null) t.dispose();
        cache.clear();
    }
}
