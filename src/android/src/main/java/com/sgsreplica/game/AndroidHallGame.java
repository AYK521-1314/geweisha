package com.sgsreplica.game;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.utils.viewport.StretchViewport;

/**
 * 戈帷杀 M18 Android 原生大厅原型。
 *
 * default_theme = orig_guofeng：原创国风主视觉（玄墨/朱砂/鎏金/玉青，戈戟·帷幕·竹简）
 * ＋ CC0「Jade Dynasty UI」9-slice skin/atlas，16:9 横屏五分区。
 * 原先 7 套开源 UI 主题全部 KEEP，大厅内双击或点主题切换 chip 可切回，无回归。
 *
 * 逻辑 60Hz 固定步长 + 帧间姿态插值，原生横屏渲染；禁补帧/帧复制/MEMC。
 * 真机 120Hz 30 分钟验收未执行，不以 CI/模拟器结果冒充。
 */
public final class AndroidHallGame implements ApplicationListener {
    private static final float W = 1600f;
    private static final float H = 900f;
    private static final float STEP = 1f / 60f;
    public static final String DEFAULT_THEME = "orig_guofeng";

    /** KEEP：原有 7 套开源 UI 主题，仅切背景视觉，不删除、不改名。 */
    private static final String[] STYLES = {
        "palm_hall", "classic_table", "hero_codex", "online_table",
        "tenyear_hall", "multi_hall", "spirit_hall"
    };
    private static final String[] LEGACY_BACKGROUNDS = {
        "DuYu1305__noname-HeroCodexEdition/image/background/beipan_bg.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/background/cdv_1000853391.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/background/cdv_1000853394.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/splash/style1.jpg"
    };
    private static final String[] MAIN_VISUALS = {
        "hall_orig/art/hall_main.png",
        "hall_orig/art/hall_curtain.png",
        "hall_orig/art/hall_halberd.png"
    };
    private static final String[] OPS_VISUALS = {
        "hall_orig/art/ops_recruit.png",
        "hall_orig/art/ops_event.png",
        "hall_orig/art/ops_rank.png",
        "hall_orig/art/ops_gift.png"
    };
    private static final String[] MAIN_LABELS = {
        "开始对战", "身份模式", "2v2 对战", "排位赛", "武将谱", "将灵"
    };
    private static final String[] MAIN_SUBS = {
        "常用牌堆 · 本地仿真", "主忠反内 · 规则层", "双将协同", "赛季积分 · 离线演示",
        "授权角色索引", "社区将灵资料"
    };
    private static final String[] OPS_LABELS = {"招募", "活动签到", "排行", "祈福包裹"};

    private static final String LABEL_CHARS =
        "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz/·：，。（）－＋[]!? "
        + "下不与业中为主五人仅以份仿位体保信值元充先免全公兵内冒军击分切则创删到制刷功加动募包区协卡印厅原友双反可右同名启告商器回固国图地型堆墨复大失套好始姿字季完官定宝实家对将尘就局层屏左已帐帧帷常幄幕底座开式引张归徽心忠态息戈或战戟执招拟按换授掌排插播收改整料新方无时星景有服未本朱机杀权果染标栏样核模横步武活派浮渲源演火灵点片牌玄率玉玩生用画留略真砂示社祈禁福离积章竹签简索线结绪缺置署群耦背能色英营行补裹规视觉角解计认记设谋谱败费资赛身轮载辑运连适逻部配金鎏钟钮铜长间除青非顶题风验骨默";

    private StretchViewport viewport;
    private SpriteBatch batch;
    private BitmapFont titleFont, bodyFont, smallFont;
    private TextureAtlas atlas;
    private Skin skin;
    private NinePatchDrawable panel, button, chip;
    private Texture bgInk;
    private Texture[] mainVisuals, opsVisuals, legacyBackgrounds;

    private String theme = DEFAULT_THEME;
    private int legacyIndex = 0;
    private int visualIndex = 0;
    private float logicTime = 0f;
    private float accumulator = 0f;
    private float toastTimer = 0f;
    private String toastText = "";
    private long lastTouchMs = -10000L;
    private float lastTouchX = -999f, lastTouchY = -999f;
    private final float[] emberX = new float[36];
    private final float[] emberY = new float[36];
    private final float[] emberSpeed = new float[36];
    private final float[] emberPrevY = new float[36];
    private String error = null;

    @Override
    public void create() {
        try {
            viewport = new StretchViewport(W, H);
            batch = new SpriteBatch();
            FileHandle fontFile = Gdx.files.internal("font/NotoSansCJKsc-M1.otf");
            if (!fontFile.exists()) {
                throw new IllegalStateException("开源字体资源缺失: font/NotoSansCJKsc-M1.otf");
            }
            FreeTypeFontGenerator.FreeTypeFontParameter tp = new FreeTypeFontGenerator.FreeTypeFontParameter();
            tp.size = 86; tp.color = Color.WHITE; tp.characters = LABEL_CHARS; tp.packer = new com.badlogic.gdx.graphics.g2d.PixmapPacker(2048, 2048, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888, 2, false);
            FreeTypeFontGenerator.FreeTypeFontParameter bp = new FreeTypeFontGenerator.FreeTypeFontParameter();
            bp.size = 34; bp.color = new Color(0xf4dc9aff); bp.characters = LABEL_CHARS; bp.packer = new com.badlogic.gdx.graphics.g2d.PixmapPacker(1024, 1024, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888, 2, false);
            FreeTypeFontGenerator.FreeTypeFontParameter sp = new FreeTypeFontGenerator.FreeTypeFontParameter();
            sp.size = 23; sp.color = new Color(0xc8b9a0ff); sp.characters = LABEL_CHARS; sp.packer = new com.badlogic.gdx.graphics.g2d.PixmapPacker(1024, 1024, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888, 2, false);
            FreeTypeFontGenerator gen = new FreeTypeFontGenerator(fontFile);
            try {
                titleFont = gen.generateFont(tp);
                bodyFont = gen.generateFont(bp);
                smallFont = gen.generateFont(sp);
            } finally {
                gen.dispose();
            }
            // libGDX 1.14.2 skin + 9-slice atlas（CC0 底座派生，0 官方字体/切图）
            atlas = new TextureAtlas(Gdx.files.internal("hall_orig/skin/orig_guofeng.atlas"));
            skin = new Skin();
            skin.addRegions(atlas);
            skin.load(Gdx.files.internal("hall_orig/skin/orig_guofeng.json"));
            panel = makeNinePatch("panel", 34, 34, 26, 26);
            button = makeNinePatch("button", 22, 22, 14, 14);
            chip = makeNinePatch("chip", 16, 16, 12, 12);
            skin.add("emblem", new com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable(
                atlas.findRegion("emblem")), com.badlogic.gdx.scenes.scene2d.utils.Drawable.class);

            bgInk = loadOrNull("hall_orig/art/bg_ink_mountain.png");
            mainVisuals = loadAll(MAIN_VISUALS);
            opsVisuals = loadAll(OPS_VISUALS);
            legacyBackgrounds = loadAll(LEGACY_BACKGROUNDS);
            for (int i = 0; i < emberX.length; i++) {
                emberX[i] = (i * 97f % 1600f);
                emberY[i] = (i * 173f % 900f);
                emberPrevY[i] = emberY[i];
                emberSpeed[i] = 24f + (i * 13f % 38f);
            }
        } catch (Throwable t) {
            error = "启动资源加载失败: " + t;
            Gdx.app.error("Geweisha", error, t);
        }
    }

    private NinePatchDrawable makeNinePatch(String region, int left, int right, int top, int bottom) {
        TextureAtlas.AtlasRegion ar = atlas.findRegion(region);
        if (ar == null) throw new IllegalStateException("9-slice atlas 分区缺失: " + region);
        NinePatchDrawable d = new NinePatchDrawable(new com.badlogic.gdx.graphics.g2d.NinePatch(ar, left, right, top, bottom));
        skin.add(region, d, com.badlogic.gdx.scenes.scene2d.utils.Drawable.class);
        return d;
    }

    private Texture loadOrNull(String path) {
        FileHandle fh = Gdx.files.internal(path);
        return fh.exists() ? new Texture(fh) : null;
    }

    private Texture[] loadAll(String[] paths) {
        Texture[] out = new Texture[paths.length];
        for (int i = 0; i < paths.length; i++) out[i] = loadOrNull(paths[i]);
        return out;
    }

    /** 固定 60Hz 逻辑步长：动画与计时与刷新率解耦。 */
    private void stepLogic() {
        logicTime += STEP;
        visualIndex = (int) (logicTime / 6f) % mainVisuals.length;
        for (int i = 0; i < emberY.length; i++) {
            emberPrevY[i] = emberY[i];
            emberY[i] += emberSpeed[i] * STEP;
            if (emberY[i] > H + 12f) {
                emberY[i] = -12f;
                emberPrevY[i] = -12f;
                emberX[i] = (emberX[i] + 211f) % W;
            }
        }
        if (toastTimer > 0f) toastTimer = Math.max(0f, toastTimer - STEP);
    }

    @Override
    public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        accumulator += dt;
        while (accumulator >= STEP) {
            stepLogic();
            accumulator -= STEP;
        }
        float alpha = accumulator / STEP; // 帧间姿态插值

        Gdx.gl.glClearColor(0.055f, 0.047f, 0.043f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        if (batch == null) return;
        viewport.apply();
        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();
        if (error != null) {
            bodyFont.setColor(Color.RED);
            bodyFont.draw(batch, error, 80, 460);
            batch.end();
            return;
        }
        if (DEFAULT_THEME.equals(theme)) {
            renderOrigGuofeng(alpha);
        } else {
            renderLegacyTheme();
        }
        if (toastTimer > 0f) {
            float tw = 620f, tx = (W - tw) / 2f, ty = 132f;
            panel.draw(batch, tx, ty, tw, 66f);
            bodyFont.setColor(new Color(0xf4dc9aff));
            bodyFont.draw(batch, toastText, tx + 28f, ty + 44f);
        }
        handleInput();
        batch.end();
    }

    private void renderOrigGuofeng(float alpha) {
        // 背景与浮尘火星
        if (bgInk != null) {
            batch.setColor(0.55f, 0.55f, 0.55f, 1f);
            batch.draw(bgInk, 0, 0, W, H);
            batch.setColor(1f, 1f, 1f, 1f);
        }
        for (int i = 0; i < emberY.length; i++) {
            float y = emberPrevY[i] + (emberY[i] - emberPrevY[i]) * alpha;
            batch.setColor(i % 7 == 0 ? new Color(0.85f, 0.28f, 0.20f, 0.55f) : new Color(0.85f, 0.68f, 0.40f, 0.42f));
            batch.draw(emissiveDot(), emberX[i], y, 3f, 3f);
        }
        batch.setColor(1f, 1f, 1f, 1f);

        // 顶栏：印章徽记 + 标题 + 玩家信息/元宝/公告
        panel.draw(batch, 20f, 806f, 1560f, 76f);
        skin.getDrawable("emblem").draw(batch, 36f, 814f, 58f, 58f);
        bodyFont.setColor(new Color(0xf4dc9aff));
        bodyFont.draw(batch, "戈帷杀", 110f, 855f);
        smallFont.setColor(new Color(0xc8b9a0ff));
        smallFont.draw(batch, "原创国风默认大厅 · orig_guofeng", 250f, 852f);
        chip.draw(batch, 1040f, 820f, 160f, 48f);
        smallFont.draw(batch, "元宝 0", 1070f, 850f);
        chip.draw(batch, 1216f, 820f, 160f, 48f);
        smallFont.draw(batch, "公告", 1270f, 850f);
        chip.draw(batch, 1392f, 820f, 160f, 48f);
        smallFont.draw(batch, "免费非商业", 1410f, 850f);

        // 左主视觉：原创军帐/帷幕/戈戟轮播
        float lx = 24f, ly = 112f, lw = 520f, lh = 680f;
        panel.draw(batch, lx, ly, lw, lh);
        Texture mv = mainVisuals[visualIndex];
        if (mv != null) batch.draw(mv, lx + 14f, ly + 14f, lw - 28f, lh - 28f);
        batch.setColor(0.08f, 0.06f, 0.05f, 0.55f);
        batch.draw(solid(), lx + 14f, ly + 14f, lw - 28f, 230f);
        batch.setColor(1f, 1f, 1f, 1f);
        titleFont.setColor(new Color(0xf4dc9aff));
        titleFont.draw(batch, "戈帷杀", lx + 44f, ly + 632f);
        bodyFont.setColor(new Color(0xd8b476ff));
        bodyFont.draw(batch, "兵戈为骨 · 帷幄为谋 · 杀牌为局", lx + 46f, ly + 556f);
        smallFont.setColor(new Color(0xc8b9a0ff));
        smallFont.draw(batch, "原创主视觉 0" + (visualIndex + 1) + " / 03", lx + 46f, ly + 516f);

        // 中主功能：2×3 CC0 9-slice 按钮
        float cx = 570f, cy = 726f, bw = 262f, bh = 126f, gx = 20f, gy = 22f;
        for (int i = 0; i < MAIN_LABELS.length; i++) {
            float x = cx + (i % 2) * (bw + gx);
            float y = cy - (i / 2) * (bh + gy);
            button.draw(batch, x, y, bw, bh);
            bodyFont.setColor(new Color(0xf4dc9aff));
            bodyFont.draw(batch, MAIN_LABELS[i], x + 26f, y + 82f);
            smallFont.setColor(new Color(0xc8b9a0ff));
            smallFont.draw(batch, MAIN_SUBS[i], x + 26f, y + 42f);
        }
        panel.draw(batch, cx, 112f, 544f, 80f);
        smallFont.setColor(new Color(0xd8b476ff));
        smallFont.draw(batch, "核心本体已内置 · 完整对局逻辑 Android 适配中", cx + 24f, 160f);

        // 右运营位：4 张实景卡片
        float rx = 1140f, rw = 436f, rh = 158f, ry = 730f, rg = 18f;
        for (int i = 0; i < OPS_LABELS.length; i++) {
            float y = ry - i * (rh + rg);
            panel.draw(batch, rx, y, rw, rh);
            Texture op = opsVisuals[i];
            if (op != null) batch.draw(op, rx + 10f, y + 10f, 190f, rh - 20f);
            bodyFont.setColor(new Color(0xf4dc9aff));
            bodyFont.draw(batch, OPS_LABELS[i], rx + 214f, y + 96f);
            smallFont.setColor(new Color(0xc8b9a0ff));
            smallFont.draw(batch, "原创国风运营位", rx + 214f, y + 54f);
        }

        // 底栏：好友/设置/资源下载器 + 原有开源主题切换
        panel.draw(batch, 20f, 20f, 1560f, 76f);
        String[] bottom = {"好友", "设置", "资源下载器"};
        for (int i = 0; i < bottom.length; i++) {
            float x = 44f + i * 196f;
            chip.draw(batch, x, 32f, 176f, 52f);
            smallFont.setColor(new Color(0xf4dc9aff));
            smallFont.draw(batch, bottom[i], x + 44f, 66f);
        }
        chip.draw(batch, 1060f, 32f, 496f, 52f);
        smallFont.setColor(new Color(0x6e9b8eff));
        smallFont.draw(batch, "双击大厅切回原有开源 UI 主题（7 套 KEEP）", 1080f, 66f);
    }

    private void renderLegacyTheme() {
        Texture bg = legacyBackgrounds[legacyIndex % legacyBackgrounds.length];
        if (bg != null) {
            batch.setColor(0.55f, 0.55f, 0.55f, 1f);
            batch.draw(bg, 0, 0, W, H);
            batch.setColor(1f, 1f, 1f, 1f);
        }
        panel.draw(batch, 40f, 40f, 1520f, 820f);
        titleFont.setColor(new Color(0xf4dc9aff));
        titleFont.draw(batch, "戈帷杀 · 原有开源 UI 主题", 90f, 790f);
        bodyFont.setColor(new Color(0xd8b476ff));
        bodyFont.draw(batch, "KEEP 原样保留：" + STYLES[legacyIndex % STYLES.length], 94f, 712f);
        smallFont.setColor(new Color(0xc8b9a0ff));
        smallFont.draw(batch, "双击大厅或点击下方按钮切回原创默认大厅 orig_guofeng", 94f, 654f);
        for (int i = 0; i < STYLES.length; i++) {
            float x = 90f + (i % 4) * 340f;
            float y = 430f - (i / 4) * 96f;
            chip.draw(batch, x, y, 316f, 66f);
            smallFont.setColor(i == legacyIndex % STYLES.length ? new Color(0xf4dc9aff) : new Color(0xc8b9a0ff));
            smallFont.draw(batch, (i == legacyIndex % STYLES.length ? "[" + STYLES[i] + "]" : STYLES[i]), x + 22f, y + 42f);
        }
        chip.draw(batch, 90f, 120f, 360f, 66f);
        smallFont.setColor(new Color(0x6e9b8eff));
        smallFont.draw(batch, "切回默认 orig_guofeng", 120f, 162f);
    }

    private void handleInput() {
        if (!Gdx.input.justTouched()) return;
        float tx = Gdx.input.getX() * W / Gdx.graphics.getWidth();
        float ty = H - Gdx.input.getY() * H / Gdx.graphics.getHeight();
        long now = System.currentTimeMillis();
        boolean doubleTap = now - lastTouchMs < 350L
            && Math.abs(tx - lastTouchX) < 90f && Math.abs(ty - lastTouchY) < 90f;
        lastTouchMs = now;
        lastTouchX = tx;
        lastTouchY = ty;
        if (doubleTap) {
            if (DEFAULT_THEME.equals(theme)) {
                theme = STYLES[legacyIndex % STYLES.length];
                showToast("已切回原有开源 UI 主题：" + theme);
            } else {
                theme = DEFAULT_THEME;
                showToast("已切回原创默认大厅：orig_guofeng");
            }
            return;
        }
        if (DEFAULT_THEME.equals(theme)) {
            if (tx >= 1060f && tx <= 1556f && ty >= 32f && ty <= 84f) {
                theme = STYLES[legacyIndex];
                showToast("已切回原有开源 UI 主题：" + theme);
            } else if (ty >= 850f && tx >= 340f) {
                showToast("M18 默认大厅原型 · 非商业免费");
            } else if (ty >= 112f && ty <= 806f && tx >= 570f && tx <= 1114f) {
                int col = (int) ((tx - 570f) / 282f);
                int row = (int) ((726f - ty) / 148f);
                int idx = row * 2 + col;
                if (idx >= 0 && idx < MAIN_LABELS.length) {
                    showToast(MAIN_LABELS[idx] + "：核心资源已就绪，对局逻辑适配中");
                }
            }
        } else {
            if (tx >= 90f && tx <= 450f && ty >= 120f && ty <= 186f) {
                theme = DEFAULT_THEME;
                showToast("已切回原创默认大厅：orig_guofeng");
            } else {
                for (int i = 0; i < STYLES.length; i++) {
                    float x = 90f + (i % 4) * 340f;
                    float y = 430f - (i / 4) * 96f;
                    if (tx >= x && tx <= x + 316f && ty >= y && ty <= y + 66f) {
                        legacyIndex = i;
                        theme = STYLES[i];
                        break;
                    }
                }
            }
        }
    }

    private void showToast(String s) {
        toastText = s;
        toastTimer = 2.4f;
    }

    private static Texture dot;
    private static Texture emissiveDot() {
        if (dot == null) {
            com.badlogic.gdx.graphics.Pixmap pm = new com.badlogic.gdx.graphics.Pixmap(2, 2, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
            pm.setColor(com.badlogic.gdx.graphics.Color.WHITE);
            pm.fillRectangle(0, 0, 2, 2);
            dot = new Texture(pm);
            pm.dispose();
        }
        return dot;
    }

    private static Texture solidTex;
    private static Texture solid() {
        if (solidTex == null) {
            com.badlogic.gdx.graphics.Pixmap pm = new com.badlogic.gdx.graphics.Pixmap(2, 2, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
            pm.setColor(new com.badlogic.gdx.graphics.Color(0.08f, 0.06f, 0.05f, 1f));
            pm.fillRectangle(0, 0, 2, 2);
            solidTex = new Texture(pm);
            pm.dispose();
        }
        return solidTex;
    }

    @Override
    public void resize(int width, int height) {
        if (viewport != null) viewport.update(width, height, true);
    }

    @Override public void pause() {}
    @Override public void resume() {}

    @Override
    public void dispose() {
        if (dot != null) dot.dispose();
        if (solidTex != null) solidTex.dispose();
        if (skin != null) skin.dispose();
        if (atlas != null && (skin == null || atlas != skin.getAtlas())) atlas.dispose();
        if (batch != null) batch.dispose();
        if (titleFont != null) titleFont.dispose();
        if (bodyFont != null) bodyFont.dispose();
        if (smallFont != null) smallFont.dispose();
        if (bgInk != null) bgInk.dispose();
        disposeAll(mainVisuals);
        disposeAll(opsVisuals);
        disposeAll(legacyBackgrounds);
    }

    private static void disposeAll(Texture[] arr) {
        if (arr == null) return;
        for (Texture t : arr) if (t != null) t.dispose();
    }
}
