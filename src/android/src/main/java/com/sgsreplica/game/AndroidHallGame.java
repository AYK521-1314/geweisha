package com.sgsreplica.game;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * 戈帷杀 Android 原生客户端（libGDX 1.14.2，横屏 1920×1080 等比适配）。
 *
 * <p>页面：原创国风大厅（样张 v2）/ 更多面板 / 主题页 / 原有 7 套开源 UI 主题 / 武将谱 / 皮肤 / 真实对局。
 * 对局由 core 的 MatchSession 驱动（后台线程 60Hz 固定步长），UI 只投递操作意图并读取不可变快照。
 */
public final class AndroidHallGame implements ApplicationListener {
    public static final String DEFAULT_THEME = "orig_guofeng";
    /** KEEP：原有 7 套开源 UI 主题，仅切换视觉与主题名，不删除、不改名。 */
    public static final String[] STYLES = {
        "palm_hall", "classic_table", "hero_codex", "online_table",
        "tenyear_hall", "multi_hall", "spirit_hall"
    };
    private static final String[] LEGACY_BACKGROUNDS = {
        "DuYu1305__noname-HeroCodexEdition/image/background/beipan_bg.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/background/cdv_1000853391.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/background/cdv_1000853394.jpg",
        "DuYu1305__noname-HeroCodexEdition/image/splash/style1.jpg"
    };
    private static final float STEP = 1f / 60f;
    private static final String TITLE_CHARS = "戈帷杀主题切换原有开源UI0123456789 ";

    public enum Page { HALL, MORE, THEMES, INFO, LEGACY, CODEX, SKINS, BATTLE }

    Viewport viewport;
    SpriteBatch batch;
    UiKit ui;
    BitmapFont bodyFont, titleFont;
    HallView hall;
    BattleView battle;
    CodexView codex;

    /** WebView 宿主回调：默认原创大厅由样张 v2 原样 HTML/CSS 渲染，原生只承接对局与主题切换。 */
    public interface Host {
        void showHallWebView(boolean show);
        void returnToHall();
    }
    private static volatile Host host;
    private static volatile boolean webHallVisible = true;

    public static void setHost(Host h) {
        host = h;
    }

    Page page = Page.HALL;
    String themeName = DEFAULT_THEME;
    String infoTitle = "";
    String[] infoLines = new String[0];
    String resourceCheckNote = null;

    private float accumulator = 0f;
    private float toastTimer = 0f;
    private String toastText = "";
    private long lastTapMs = -10000L;
    private float lastTapX = -9999f, lastTapY = -9999f;
    private String error = null;
    private final Vector3 tmp = new Vector3();

    @Override
    public void create() {
        try {
            viewport = new FullViewport(UiKit.SCREEN_W, UiKit.SCREEN_H, new OrthographicCamera());
            batch = new SpriteBatch();
            ui = new UiKit(batch);
            ui.bodyBase = 46f;
            String charset = loadCharset();
            bodyFont = makeFont("font/NotoSerifSC-GB2312.otf", 46, charset);
            titleFont = makeFont("font/NotoSerifSC-GB2312.otf", 128, TITLE_CHARS);
            hall = new HallView(this);
            battle = new BattleView(this);
            codex = new CodexView(this);
        } catch (Throwable t) {
            error = "启动资源加载失败: " + t;
            Gdx.app.error("Geweisha", error, t);
        }
    }

    private String loadCharset() {
        FileHandle fh = Gdx.files.internal("font/charset.txt");
        StringBuilder sb = new StringBuilder();
        for (int c = 0x20; c < 0x7f; c++) sb.append((char) c);
        if (fh.exists()) {
            String s = fh.readString("UTF-8");
            for (int i = 0; i < s.length(); i++) {
                char ch = s.charAt(i);
                if (ch >= 0x20 && ch != 0x7f && sb.indexOf(String.valueOf(ch)) < 0) sb.append(ch);
            }
        } else {
            sb.append("戈帷杀兵为骨帷幄谋开始对战身份模式排位赛武将谱将灵招募活动签到行福包裹大厅资源校验");
        }
        return sb.toString();
    }

    private BitmapFont makeFont(String path, int size, String chars) {
        FileHandle fh = Gdx.files.internal(path);
        if (!fh.exists()) {
            throw new IllegalStateException("开源字体资源缺失: " + path);
        }
        FreeTypeFontGenerator gen = new FreeTypeFontGenerator(fh);
        try {
            FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();
            p.size = size;
            p.characters = chars;
            p.color = Color.WHITE;
            p.kerning = true;
            p.minFilter = Texture.TextureFilter.Linear;
            p.magFilter = Texture.TextureFilter.Linear;
            p.packer = new com.badlogic.gdx.graphics.g2d.PixmapPacker(
                    2048, 2048, Pixmap.Format.RGBA8888, 2, false);
            return gen.generateFont(p);
        } finally {
            gen.dispose();
        }
    }

    // ================= 页面与提示 =================

    void go(Page p) {
        page = p;
        if (p != Page.INFO) {
            infoTitle = "";
            infoLines = new String[0];
        }
    }

    void showToast(String s) {
        toastText = s;
        toastTimer = 2.6f;
    }

    void showInfo(String title, String sub, String... lines) {
        infoTitle = title;
        infoLines = lines;
        page = Page.INFO;
    }

    void setTheme(String name) {
        themeName = name == null ? DEFAULT_THEME : name;
        if (DEFAULT_THEME.equals(themeName)) {
            page = Page.HALL;
            showToast("已切回原创国风默认大厅");
        } else {
            page = Page.LEGACY;
            showToast("已切换原有开源 UI 主题：" + themeName);
        }
    }

    String legacyBackgroundPath() {
        if (DEFAULT_THEME.equals(themeName)) return null;
        int idx = 0;
        for (int i = 0; i < STYLES.length; i++) if (STYLES[i].equals(themeName)) idx = i;
        return LEGACY_BACKGROUNDS[idx % LEGACY_BACKGROUNDS.length];
    }

    void runResourceCheck() {
        int art = 0;
        String[] arts = {
            "hall_orig/art/hall_main.png", "hall_orig/art/hall_curtain.png", "hall_orig/art/hall_halberd.png",
            "hall_orig/art/bg_ink_mountain.png", "hall_orig/art/panel_battle.png", "hall_orig/art/panel_codex.png",
            "hall_orig/art/panel_download.png", "hall_orig/art/ops_recruit.png", "hall_orig/art/ops_event.png",
            "hall_orig/art/ops_rank.png", "hall_orig/art/ops_gift.png", "hall_orig/art/hall_bamboo.png",
            "hall_orig/art/ornament_cloud.png"
        };
        for (String a : arts) if (Gdx.files.internal(a).exists()) art++;
        int heroes = codex.availableHeroPortraits();
        resourceCheckNote = "已校验：美术 " + art + "/" + arts.length + " · 标准将立绘 " + heroes + "/26 · 武将库 " + codex.libraryHeroes() + " 名（共 " + codex.totalHeroes() + " 名）";
        showToast("资源校验完成：" + resourceCheckNote);
    }

    void startBattle(String modeName, int playerCount) {
        try {
            boolean ok = battle.start(modeName, playerCount);
            if (!ok) {
                showToast("对局启动失败，请重试");
                return;
            }
            page = Page.BATTLE;
        } catch (Throwable t) {
            showToast("对局启动失败: " + t.getClass().getSimpleName());
            Gdx.app.error("Geweisha", "startBattle failed", t);
        }
    }

    // ================= WebView 样张大厅桥接 =================

    /** 样张大厅点击模式页签：切到原生层并启动 core MatchSession 真实对局。 */
    public void startMatchFromWeb(String modeName, int playerCount) {
        webHallVisible = false;
        if (host != null) host.showHallWebView(false);
        startBattle(modeName, playerCount);
    }

    /** 样张主题页选卡：orig_guofeng 回到样张 WebView，其余 7 套切换原生开源主题。 */
    public void selectThemeFromWeb(String name) {
        if (DEFAULT_THEME.equals(name)) {
            setTheme(DEFAULT_THEME);
            webHallVisible = true;
            if (host != null) host.showHallWebView(true);
        } else {
            webHallVisible = false;
            if (host != null) host.showHallWebView(false);
            setTheme(name);
        }
    }

    /** 资源校验（供 WebView「资源校验」按钮调用）。 */
    public String resourceCheckForWeb() {
        runResourceCheck();
        return resourceCheckNote;
    }

    /** 原生对局/开源主题页点击「返回大厅」：回到样张 WebView 大厅。 */
    public void backToHall() {
        page = Page.HALL;
        themeName = DEFAULT_THEME;
        if (host != null) {
            webHallVisible = true;
            host.returnToHall();
        }
    }

    // ================= 主循环 =================

    @Override
    public void render() {
        float dt = Math.min(Gdx.graphics.getDeltaTime(), 0.1f);
        accumulator += dt;
        while (accumulator >= STEP) {
            stepLogic(STEP);
            accumulator -= STEP;
        }
        Gdx.gl.glClearColor(0.03f, 0.024f, 0.02f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        if (batch == null) return;
        viewport.apply();
        batch.setProjectionMatrix(viewport.getCamera().combined);
        // 宽屏铺满：把 1920 设计稿整体在扩展后的可见宽度内居中，背景由各页按 worldW 铺满
        float extW = Math.max(UiKit.SCREEN_W, viewport.getWorldWidth());
        ui.worldW = extW;
        ui.offX = -(extW - UiKit.SCREEN_W) / 2f; // 铺满背景的起点（宽屏时在 0 左侧）
        batch.begin();
        if (error != null) {
            if (bodyFont != null) {
                bodyFont.setColor(Color.RED);
                bodyFont.getData().setScale(1f);
                bodyFont.draw(batch, error, 40, 540);
            }
            batch.end();
            return;
        }
        switch (page) {
            case HALL:
            case MORE:
            case CODEX:
            case SKINS:
                hall.draw();
                break;
            case THEMES:
                hall.drawThemes();
                break;
            case INFO:
                hall.drawInfoPage();
                break;
            case LEGACY:
                hall.drawLegacyTheme();
                break;
            case BATTLE:
                battle.draw();
                break;
            default:
                hall.draw();
        }
        drawToast();
        batch.end();
        handleInput();
    }

    private void stepLogic(float dt) {
        if (toastTimer > 0f) toastTimer = Math.max(0f, toastTimer - dt);
        if (hall != null) hall.step(dt);
        if (battle != null) battle.step(dt);
        if (codex != null) codex.step(dt);
    }

    private void drawToast() {
        if (toastTimer <= 0f || bodyFont == null || ui == null) return;
        float w = Math.min(1400f, ui.textW(bodyFont, 0.42f, toastText) + 96f);
        float x = (UiKit.SCREEN_W - w) / 2f;
        ui.panelTop(ui.panelHiNp, x, 862, w, 62);
        ui.textC(bodyFont, 0.42f, UiKit.GOLD_HI, UiKit.SCREEN_W / 2f, 1080 - 862 - 40, toastText);
    }

    private void handleInput() {
        if (webHallVisible && host != null) return;
        if (!Gdx.input.justTouched()) return;
        tmp.set(Gdx.input.getX(), Gdx.input.getY(), 0f);
        viewport.unproject(tmp);
        // 坐标系：世界 x 以 960 为设计中心，扩展到宽屏两侧；此处还原回 0..1920 设计坐标
        // 世界坐标与 1920×1080 设计坐标一致，宽屏时世界左右各多出扩展区
        if (tmp.x < 0 || tmp.x > UiKit.SCREEN_W || tmp.y < 0 || tmp.y > UiKit.SCREEN_H) return;
        handleTapWorld(tmp.x, tmp.y);
    }

    private void handleTapWorld(float tx, float ty) {
        long now = System.currentTimeMillis();
        boolean doubleTap = now - lastTapMs < 360L
                && Math.abs(tx - lastTapX) < 80f && Math.abs(ty - lastTapY) < 80f;
        lastTapMs = now;
        lastTapX = tx;
        lastTapY = ty;
        if (doubleTap) {
            if (page == Page.HALL) {
                page = Page.THEMES;
                return;
            }
            if (page == Page.LEGACY) {
                setTheme(DEFAULT_THEME);
                return;
            }
        }
        tap(tx, ty);
    }

    /** 世界坐标点击（0..1920, 0..1080，libGDX 原点左下）；桌面自动化测试直接调用。 */
    public boolean tap(float tx, float ty) {
        if (error != null) return false;
        if (page == Page.BATTLE) {
            return battle.tap(tx, ty);
        }
        return hall.tap(tx, ty);
    }

    /** 桌面自动化测试：切换主题（含 KEEP 开源主题）。 */
    public void debugSetTheme(String name) {
        setTheme(name);
    }

    /** 桌面自动化测试：直接切页。 */
    public void debugGo(String pageName) {
        page = Page.valueOf(pageName);
    }

    public String debugPage() {
        return page.name();
    }

    public boolean debugStartBattle(String mode, int count) {
        startBattle(mode, count);
        return page == Page.BATTLE;
    }

    public boolean debugBattleAuto() {
        return battle.setAuto(true);
    }

    public String debugBattleStatus() {
        return battle.statusLine();
    }

    public void debugBattleTapCard(int index) {
        battle.debugTapCard(index);
    }

    public void debugBattleTapSeat(int seatIndex) {
        battle.debugTapSeat(seatIndex);
    }

    public void debugBattleConfirm() {
        battle.debugConfirm();
    }

    public void debugBattleCancel() {
        battle.debugCancel();
    }

    public void debugBattleEndTurn() {
        battle.debugEndTurn();
    }

    @Override
    public void resize(int width, int height) {
        if (viewport != null) viewport.update(width, height, true);
    }

    @Override public void pause() {}

    @Override public void resume() {}

    @Override
    public void dispose() {
        if (battle != null) battle.dispose();
        if (codex != null) codex.dispose();
        if (ui != null) ui.dispose();
        if (bodyFont != null) bodyFont.dispose();
        if (titleFont != null) titleFont.dispose();
        if (batch != null) batch.dispose();
    }

    /**
     * 高度铺满视口、宽度按屏幕比例扩展的自适应视口（替代 FitViewport 的黑边方案）。
     *
     * <p>世界高度恒为 1080，世界宽度 = 1080 × 屏幕宽高比（≥1920 时把 1920 设计稿居中显示）；
     * 比 16:9 更方的屏幕则保持世界宽 1920、高度扩展，两种情况下 glViewport 都铺满整个屏幕。
     */
    static final class FullViewport extends Viewport {
        private final float designW;
        private final float designH;

        FullViewport(float worldWidth, float worldHeight, OrthographicCamera camera) {
            this.designW = worldWidth;
            this.designH = worldHeight;
            setCamera(camera);
        }

        @Override
        public void update(int screenWidth, int screenHeight, boolean centerCamera) {
            if (screenWidth <= 0 || screenHeight <= 0) return;
            float ratio = (float) screenWidth / (float) screenHeight;
            float worldH = designH;
            float worldW = designW;
            if (ratio >= designW / designH) {
                worldH = designH;
                worldW = designH * ratio;
            } else {
                worldW = designW;
                worldH = designW / ratio;
            }
            setWorldSize(worldW, worldH);
            setScreenBounds(0, 0, screenWidth, screenHeight);
            OrthographicCamera cam = (OrthographicCamera) getCamera();
            cam.viewportWidth = worldW;
            cam.viewportHeight = worldH;
            cam.position.set(designW / 2f, designH / 2f, 0f);
            cam.update();
        }
    }
}
