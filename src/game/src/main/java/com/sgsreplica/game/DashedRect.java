package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;

/** 虚线矩形框（静态占位用），以 1×1 白色纹理着色绘制。 */
public final class DashedRect extends Actor {
    public static final Color ANNOTATION = new Color(0.22f, 0.74f, 0.97f, 0.85f);
    private final TextureRegion white;
    private final float on;
    private final float off;
    private final float thick;

    public DashedRect(TextureRegion white, float x, float yTopDown, float w, float h, int canvasHeight) {
        this(white, x, yTopDown, w, h, canvasHeight, 8, 5, 1);
    }

    public DashedRect(TextureRegion white, float x, float yTopDown, float w, float h, int canvasHeight,
                      float dashOn, float dashOff, float thickness) {
        this.white = white;
        this.on = dashOn;
        this.off = dashOff;
        this.thick = thickness;
        setSize(w, h);
        setPosition(x, canvasHeight - yTopDown - h);
        setColor(ANNOTATION);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        Color c = getColor();
        batch.setColor(c.r, c.g, c.b, c.a * parentAlpha);
        float x = getX(), y = getY(), w = getWidth(), h = getHeight(), t = thick;
        hLine(batch, x, y, w);            // 下边
        hLine(batch, x, y + h - t, w);    // 上边
        vLine(batch, x, y + t, h - 2 * t);
        vLine(batch, x + w - t, y + t, h - 2 * t);
        batch.setColor(Color.WHITE);
    }

    private void hLine(Batch batch, float x, float y, float len) {
        for (float p = 0; p < len; p += on + off) {
            batch.draw(white, x + p, y, Math.min(on, len - p), thick);
        }
    }

    private void vLine(Batch batch, float x, float y, float len) {
        for (float p = 0; p < len; p += on + off) {
            batch.draw(white, x, y + p, thick, Math.min(on, len - p));
        }
    }
}
