package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Affine2;

/**
 * 带计数器的 SpriteBatch：统计每帧的精灵绘制次数（全部 draw 重载）与实际提交批次（flush）数。
 * libGDX 1.14 的各 draw 重载直接写入顶点缓冲，彼此不互相调用，因此必须逐个重载计数。
 */
public final class CountingBatch extends SpriteBatch {
    public int spriteDraws;
    public int flushes;
    /** 为 true 时每次 draw 前强制提交，模拟“不合批”的逐精灵提交。 */
    public boolean forceFlush;

    @Override
    public void flush() {
        super.flush();
        flushes++;
    }

    void beginFrame() {
        spriteDraws = 0;
        flushes = 0;
    }

    @Override
    public void draw(Texture a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, int a10, int a11, int a12, int a13, boolean a14, boolean a15) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10, a11, a12, a13, a14, a15);
    }
    @Override
    public void draw(Texture a0, float a1, float a2, float a3, float a4, int a5, int a6, int a7, int a8, boolean a9, boolean a10) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10);
    }
    @Override
    public void draw(Texture a0, float a1, float a2, int a3, int a4, int a5, int a6) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3, a4, a5, a6);
    }
    @Override
    public void draw(Texture a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3, a4, a5, a6, a7, a8);
    }
    @Override
    public void draw(Texture a0, float a1, float a2) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2);
    }
    @Override
    public void draw(Texture a0, float a1, float a2, float a3, float a4) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3, a4);
    }
    @Override
    public void draw(Texture a0, float[] a1, int a2, int a3) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3);
    }
    @Override
    public void draw(TextureRegion a0, float a1, float a2) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2);
    }
    @Override
    public void draw(TextureRegion a0, float a1, float a2, float a3, float a4) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3, a4);
    }
    @Override
    public void draw(TextureRegion a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9);
    }
    @Override
    public void draw(TextureRegion a0, float a1, float a2, float a3, float a4, float a5, float a6, float a7, float a8, float a9, boolean a10) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3, a4, a5, a6, a7, a8, a9, a10);
    }
    @Override
    public void draw(TextureRegion a0, float a1, float a2, Affine2 a3) {
        spriteDraws++;
        if (forceFlush) flush();
        super.draw(a0, a1, a2, a3);
    }
}
