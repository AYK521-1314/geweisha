package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;

import java.io.File;

/**
 * B3 startBtn 骨骼动画 Actor：复用 B2 SkAnimator，按源码 FQYZHallStartBtn 状态机播放。
 * play（入场非循环）→ PLAY_COMPLETE → play2（循环）；点击 play3（非循环）→ play2（循环）。
 */
public final class StartBtnSkActor extends Actor {
    private final Texture texture;
    private final SkAnimator animator;
    private final float baseX, baseY, uniformScale;
    private final float minX, minY, maxX, maxY;
    private final float[] quadXY = new float[8];
    private final float[] quadUV = new float[8];
    private final float[] quadVerts = new float[20];

    private String animName = "play";
    private float timeMs;
    private boolean loop;
    private boolean introCompleted;
    private int clickPlayCount;
    private int lastDrawnQuads;
    private long nonFiniteQuads;

    public StartBtnSkActor(String jsonPath, String pngPath, float x, float y, float w, float h) {
        setPosition(x, y);
        setSize(w, h);
        texture = new Texture(Gdx.files.absolute(pngPath));
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        animator = new SkAnimator(new File(jsonPath), texture.getWidth(), texture.getHeight());
        float[][] sampleTimes = {{0, 250, 500, 750}, {0, 1000, 2000, 3000}, {0, 250, 500, 750}};
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY;
        float x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        String[] anims = {"play", "play2", "play3"};
        for (int i = 0; i < anims.length; i++) {
            float[] b = animator.mergedBounds(anims[i], sampleTimes[i], true);
            x0 = Math.min(x0, b[0]); y0 = Math.min(y0, b[1]);
            x1 = Math.max(x1, b[2]); y1 = Math.max(y1, b[3]);
        }
        minX = x0; minY = y0; maxX = x1; maxY = y1;
        float bw = Math.max(1f, maxX - minX), bh = Math.max(1f, maxY - minY);
        // 等比缩放居中到控件矩形（2% 安全余量），跨动画统一缩放避免切换跳动
        uniformScale = Math.min(w / bw, h / bh) * 0.98f;
        baseX = w * 0.5f - (minX + maxX) * 0.5f * uniformScale;
        baseY = h * 0.5f - (minY + maxY) * 0.5f * uniformScale;
        System.out.printf("startBtn .sk fit bounds=(%.2f,%.2f)-(%.2f,%.2f) scale=%.4f%n", minX, minY, maxX, maxY, uniformScale);
    }

    public void setPose(String name, float ms) {
        animName = name;
        timeMs = ms;
        loop = "play2".equals(name);
    }

    /** 对应源码 PlayClickEffect()：非循环 play3。 */
    public void playClick() {
        setPose("play3", 0f);
        clickPlayCount++;
    }

    public String currentAnim() { return animName; }
    public float currentTimeMs() { return timeMs; }
    public int clickPlayCount() { return clickPlayCount; }
    public int lastDrawnQuads() { return lastDrawnQuads; }
    public long nonFiniteQuads() { return nonFiniteQuads; }
    public int subTextureCount() { return animator.subTextureCount(); }
    public long unsupportedCalls() { return animator.unsupportedCalls; }

    @Override
    public void act(float delta) {
        advance(delta);
    }

    public void advance(float dtSec) {
        timeMs += dtSec * 1000f;
        float dur = animator.durationMs(animName);
        int guard = 0;
        while (dur > 0f && timeMs >= dur && guard++ < 8) {
            if (loop) {
                timeMs %= dur;
            } else {
                timeMs -= dur;
                animName = "play2"; // 源码 PLAY_COMPLETE → onPlayComplete → playEffect("play2", true)
                loop = true;
                introCompleted = true;
            }
        }
    }

    public boolean introCompleted() { return introCompleted; }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        SkAnimator.SampleResult r = animator.sample(animName, timeMs);
        batch.enableBlending();
        int drawn = 0;
        int blendMode = 0;
        for (int s = 0; s < animator.slotCount(); s++) {
            if (!animator.buildQuad(s, r, quadXY, quadUV, false)) continue;
            float alpha = r.slotAlpha[s] * parentAlpha;
            if (alpha < 0.01f) continue;
            int wantBlend = animator.slot(s).blendType == 1 ? 1 : 0;
            if (wantBlend != blendMode) {
                if (wantBlend == 1) batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
                else batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                blendMode = wantBlend;
            }
            float packed = Color.toFloatBits(1f, 1f, 1f, alpha);
            float ox = getX() + baseX, oy = getY() + baseY;
            for (int i = 0; i < 4; i++) {
                float vx = ox + quadXY[i * 2] * uniformScale;
                float vy = oy + quadXY[i * 2 + 1] * uniformScale;
                if (!Float.isFinite(vx) || !Float.isFinite(vy)) nonFiniteQuads++;
                quadVerts[i * 5] = vx;
                quadVerts[i * 5 + 1] = vy;
                quadVerts[i * 5 + 2] = packed;
                quadVerts[i * 5 + 3] = quadUV[i * 2];
                quadVerts[i * 5 + 4] = quadUV[i * 2 + 1];
            }
            batch.draw(texture, quadVerts, 0, 20);
            drawn++;
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        lastDrawnQuads = drawn;
    }

    public void dispose() {
        texture.dispose();
    }
}
