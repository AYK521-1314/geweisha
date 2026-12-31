package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

/** 顶左坐标系（1600×900，y 向下）绘制工具。 */
public final class M2Draw {
    public static final float W = 1600f, H = 900f;
    public static final Color BG = new Color(0x16 / 255f, 0x1b / 255f, 0x27 / 255f, 0.98f);
    public static final Color PANEL = new Color(0x22 / 255f, 0x2a / 255f, 0x3a / 255f, 0.97f);
    public static final Color PANEL2 = new Color(0x2c / 255f, 0x36 / 255f, 0x49 / 255f, 1f);
    public static final Color GOLD = new Color(0.91f, 0.76f, 0.46f, 1f);
    public static final Color GOLD_DIM = new Color(0.50f, 0.39f, 0.24f, 1f);
    public static final Color TEXT = new Color(0.96f, 0.94f, 0.89f, 1f);
    public static final Color MUTED = new Color(0.67f, 0.72f, 0.80f, 1f);
    public static final Color GREEN = new Color(0.28f, 0.80f, 0.55f, 1f);
    public static final Color RED = new Color(0.88f, 0.37f, 0.34f, 1f);
    public static final Color BLUE = new Color(0.30f, 0.60f, 0.90f, 1f);

    public static void rect(Batch b, TextureRegion white, float x, float y, float w, float h, Color c) {
        b.setColor(c);
        b.draw(white, x, H - y - h, w, h);
        b.setColor(Color.WHITE);
    }

    public static void border(Batch b, TextureRegion white, float x, float y, float w, float h, Color c, float t) {
        rect(b, white, x, y, w, t, c);
        rect(b, white, x, y + h - t, w, t, c);
        rect(b, white, x, y, t, h, c);
        rect(b, white, x + w - t, y, t, h, c);
    }

    public static void imageExact(Batch b, TextureRegion r, float x, float y, float w, float h) {
        if (r == null) return;
        b.draw(r, x, H - y - h, w, h);
    }

    public static void image(Batch b, TextureRegion r, float x, float y, float w, float h) {
        if (r == null) return;
        float rw = r.getRegionWidth(), rh = r.getRegionHeight();
        if (rw <= 0 || rh <= 0) return;
        float s = Math.min(w / rw, h / rh);
        float dw = rw * s, dh = rh * s;
        b.draw(r, x + (w - dw) / 2f, H - (y + (h - dh) / 2f) - dh, dw, dh);
    }

    public static void text(Batch b, BitmapFont font, String s, float x, float yTop, Color c) {
        textScaled(b, font, s, x, yTop, c, 1f);
    }

    public static void textScaled(Batch b, BitmapFont font, String s, float x, float yTop, Color c, float scale) {
        if (s == null || s.isEmpty()) return;
        float old = font.getData().scaleX;
        font.getData().setScale(old * scale);
        font.setColor(c);
        font.draw(b, s, x, H - yTop);
        font.getData().setScale(old);
        font.getData().setScale(old);
        font.setColor(Color.WHITE);
    }

    public static void wrapped(Batch b, BitmapFont font, String s, float x, float yTop, float width,
                               int maxLines, Color c, float scale) {
        if (s == null) return;
        float lineStep = (font.getLineHeight() + 5) * scale;
        int line = 0, i = 0, n = s.length();
        while (i < n && line < maxLines) {
            int end = i;
            float w = 0;
            while (end < n && s.charAt(end) != '\n') {
                char ch = s.charAt(end);
                float cw = (ch < 128 ? 10.5f : font.getLineHeight() * 0.95f) * scale;
                if (w + cw > width) break;
                w += cw; end++;
            }
            if (end < n && s.charAt(end) != '\n') {
                int sp = Math.max(s.lastIndexOf(' ', end), s.lastIndexOf('；', end));
                if (sp > i + (end - i) * 3 / 4) end = sp + 1;
            }
            if (end == i) end = Math.min(n, i + 1);
            String part = s.substring(i, end).replace("\n", " ");
            if (line == maxLines - 1 && end < n) part = part.substring(0, Math.max(1, part.length() - 1)) + "…";
            textScaled(b, font, part, x, yTop + line * lineStep, c, scale);
            i = end;
            while (i < n && (s.charAt(i) == ' ' || s.charAt(i) == '\n')) i++;
            line++;
        }
    }

    private M2Draw() {}
}
