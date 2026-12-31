package com.sgsreplica.game;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.utils.viewport.StretchViewport;

/**
 * 戈帷杀 Android 原生大厅：仅使用 APK 内嵌的授权基础资源，不依赖桌面工作区路径或官方 atlas。
 * 逻辑分辨率 1600×900，横屏；触摸切换 7 套大厅风格视觉，展示核心本体与 88 仓署名状态。
 */
public final class AndroidHallGame implements ApplicationListener {
    private static final float W = 1600f;
    private static final float H = 900f;
    private static final String[] STYLES = {
        "palm_hall", "classic_table", "hero_codex", "online_table",
        "tenyear_hall", "multi_hall", "spirit_hall"
    };
    private static final String[] BACKGROUNDS = {
        "DuYu1305__noname-HeroCodexEdition/image/background/beipan_bg.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/background/cdv_1000853391.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/background/cdv_1000853394.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/splash/style1.jpg"
    };

    private StretchViewport viewport;
    private SpriteBatch batch;
    private BitmapFont titleFont;
    private BitmapFont bodyFont;
    private BitmapFont smallFont;
    private Texture[] backgrounds;
    private int styleIndex = 0;
    private String error = null;

    @Override
    public void create() {
        try {
            viewport = new StretchViewport(W, H);
            batch = new SpriteBatch();
            FileHandle fontFile = Gdx.files.internal("font/NotoSansCJKsc-M1.otf");
            if (!fontFile.exists()) {
                throw new IllegalStateException("字体资源缺失: font/NotoSansCJKsc-M1.otf");
            }
            String chars = "戈帷杀兵戈为骨帷幄为谋杀牌为局掌中群英大厅完整核心本体资源已就绪授权署名开源同人卡牌免费非商业"
                + "palm_hallclassic_tablehero_codexonline_tabletenyear_hallmulti_hallspirit_hall"
                + "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz/·：，。（）－＋[] ";
            FreeTypeFontGenerator.FreeTypeFontParameter tp =
                new FreeTypeFontGenerator.FreeTypeFontParameter();
            tp.size = 92;
            tp.color = Color.WHITE;
            tp.characters = chars;
            FreeTypeFontGenerator.FreeTypeFontParameter bp =
                new FreeTypeFontGenerator.FreeTypeFontParameter();
            bp.size = 36;
            bp.color = new Color(0xf4dc9aff);
            bp.characters = chars;
            FreeTypeFontGenerator.FreeTypeFontParameter sp =
                new FreeTypeFontGenerator.FreeTypeFontParameter();
            sp.size = 24;
            sp.color = new Color(0xa7a094ff);
            sp.characters = chars;
            FreeTypeFontGenerator gen = new FreeTypeFontGenerator(fontFile);
            try {
                titleFont = gen.generateFont(tp);
                bodyFont = gen.generateFont(bp);
                smallFont = gen.generateFont(sp);
            } finally {
                gen.dispose();
            }
            backgrounds = new Texture[BACKGROUNDS.length];
            for (int i = 0; i < BACKGROUNDS.length; i++) {
                FileHandle fh = Gdx.files.internal(BACKGROUNDS[i]);
                backgrounds[i] = fh.exists() ? new Texture(fh) : null;
            }
        } catch (Throwable t) {
            error = "启动资源加载失败: " + t;
            Gdx.app.error("Geweisha", error, t);
        }
    }

    @Override
    public void render() {
        Gdx.gl.glClearColor(0.035f, 0.039f, 0.055f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        if (batch == null) return;
        viewport.apply();
        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();
        Texture bg = backgrounds != null && backgrounds.length > 0 ? backgrounds[styleIndex % backgrounds.length] : null;
        if (bg != null) {
            batch.setColor(0.42f, 0.42f, 0.42f, 1f);
            batch.draw(bg, 0, 0, W, H);
            batch.setColor(1f, 1f, 1f, 1f);
        }
        if (error != null) {
            bodyFont.setColor(Color.RED);
            bodyFont.draw(batch, error, 80, 460);
            batch.end();
            return;
        }
        titleFont.setColor(new Color(0xf4dc9aff));
        titleFont.draw(batch, "戈帷杀", 90, 770);
        bodyFont.setColor(new Color(0xd8b476ff));
        bodyFont.draw(batch, "兵戈为骨 · 帷幄为谋 · 杀牌为局", 94, 690);
        smallFont.setColor(new Color(0xa7a094ff));
        smallFont.draw(batch, "Java + libGDX 1.14.2 横屏原生 · 88 仓署名随包 · 免费非商业", 94, 645);
        smallFont.draw(batch, "完整核心本体资源已就绪 · 触摸下方风格切换大厅视觉", 94, 608);

        float x0 = 90f, y0 = 430f, bw = 200f, bh = 68f, gap = 14f;
        for (int i = 0; i < STYLES.length; i++) {
            float x = x0 + (i % 4) * (bw + gap);
            float y = y0 - (i / 4) * (bh + gap);
            boolean active = (i == styleIndex);
            smallFont.setColor(active ? new Color(0xf4dc9aff) : new Color(0xa7a094ff));
            smallFont.draw(batch, active ? "[" + STYLES[i] + "]" : STYLES[i], x + 8, y + 26);
        }
        if (Gdx.input.justTouched()) {
            float tx = Gdx.input.getX() * W / Gdx.graphics.getWidth();
            float ty = H - Gdx.input.getY() * H / Gdx.graphics.getHeight();
            for (int i = 0; i < STYLES.length; i++) {
                float x = x0 + (i % 4) * (bw + gap);
                float y = y0 - (i / 4) * (bh + gap);
                if (tx >= x && tx <= x + bw + 60 && ty >= y - 20 && ty <= y + 48) {
                    styleIndex = i;
                    break;
                }
            }
        }
        batch.end();
    }

    @Override
    public void resize(int width, int height) {
        if (viewport != null) viewport.update(width, height, true);
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void dispose() {
        if (batch != null) batch.dispose();
        if (titleFont != null) titleFont.dispose();
        if (bodyFont != null) bodyFont.dispose();
        if (smallFont != null) smallFont.dispose();
        if (backgrounds != null) {
            for (Texture t : backgrounds) {
                if (t != null) t.dispose();
            }
        }
    }
}
