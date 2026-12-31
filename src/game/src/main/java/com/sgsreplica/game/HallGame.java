package com.sgsreplica.game;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.assets.loaders.FileHandleResolver;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.utils.viewport.StretchViewport;
import com.sgsreplica.core.model.HallLayout;
import com.sgsreplica.core.model.Workspace;
import com.sgsreplica.core.rule.AssetCheckRule;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * M1 大厅 Demo：加载 hall_layout.json(26 控件) 与资源，Scene2D 绝对定位还原，占位面板交互。
 */
public final class HallGame implements ApplicationListener, M2Page.M2PageHost {
    private static final int W = 1600;
    private static final int H = 900;
    private final LaunchOptions opts;
    private final long t0;
    private CountingBatch batch;
    private AssetManager manager;
    private TextureAtlas hallAtlas;
    private TextureAtlas baseAtlas;
    private Texture bgTexture;
    private Texture whiteTexture;
    private Fonts fonts;
    private HallScene scene;
    private double loadMs;
    private double firstFrameMs = -1;
    private final PerfProbe perf = new PerfProbe();
    private int frame;
    private Phase phase = Phase.WARMUP;
    private boolean newThemeActive;
    private double phaseStart;
    private Map<String, Object> perfBatched;
    private int autoStep = 0;
    private int autoWait = 0;
    private int autoFailures;

    // B3 startBtn 动画验收序列状态（仅 --hall-b3 时启用）
    private float b3ClockMs;
    private int b3ShotIndex;
    private int b3Step;
    private float b3StepTimer;
    private String b3PendingShot;
    private int b3Failures;
    private boolean b3StartClickPass, b3OtherClickPass, b3EscPass;
    private final PerfProbe b3Perf = new PerfProbe();
    private boolean b3PerfWarmed;

    // M2 外围页覆盖层（默认不打开，M1/B3 渲染完全不变）
    private Workspace workspace;
    private M2Fonts m2Fonts;
    private M2TextureCache m2Images;
    private M2Page m2Page;
    private com.badlogic.gdx.scenes.scene2d.ui.Button spiritBottomBtn;
    private com.badlogic.gdx.scenes.scene2d.ui.Button roomBottomBtn;
    private com.badlogic.gdx.scenes.scene2d.ui.Button b20BottomBtn;
    private com.badlogic.gdx.scenes.scene2d.ui.Button b2p1BottomBtn;
    private ServerTimeStatusOverlay settingsTimeOverlay;
    private HallVisualOverlay hallOverlay;
    private Map<String, Object> m2PendingResult;
    private int m2FinishCount;
    private String m2OpenArg;

    private enum Phase { WARMUP, PERF, PERF_UNBATCHED, DONE }

    public HallGame(LaunchOptions opts, long t0) {
        this.opts = opts;
        this.t0 = t0;
    }

    @Override
    public void create() {
        double l0 = System.nanoTime() / 1e6;
        Workspace ws = Workspace.detect();
        this.workspace = ws;
        this.newThemeActive = newVisualThemeActive();
        M2Fonts.prewarm(ws);
        double pt = System.nanoTime() / 1e6;
        // V7 性能收尾：version.json（3.4MB/47K 项）解析与逐文件 CRC32 改后台线程，仅用于披露性校验打印
        HallLayout layout = HallLayout.parse(ws.readTextUnchecked("data/hall_layout.json"),
                java.util.Collections.emptyMap());
        double ptLayout = System.nanoTime() / 1e6;
        System.out.println("[WS] " + ws.root + "  " + String.join(", ", ws.config.describe()));
        final HallLayout vLayout = layout;
        Thread verdicts = new Thread(() -> {
            try {
                var hashes = HallLayout.loadVersionHashes(ws.root);
                for (HallLayout.RequiredFile f : vLayout.requiredFiles()) {
                    String crc = AssetCheckRule.crc32Hex(ws.resolve(f.localRel));
                    String expected = hashes.get(HallLayout.resPathOf(f.localRel));
                    String verdict = expected == null ? "转换产物，无 version 记录"
                            : expected.endsWith(crc) ? "CRC32=" + crc + " 与 version.json 一致" : "CRC32=" + crc +
                                    " ≠ version.json " + expected;
                    System.out.println("  FILE " + f.localRel + " : " + verdict);
                }
            } catch (RuntimeException ignored) {
                // 校验披露失败不影响可玩
            }
        }, "m1-verdict");
        verdicts.setDaemon(true);
        verdicts.start();

        List<AssetCheckRule.Missing> missing = AssetCheckRule.check(ws, layout);
        if (!missing.isEmpty()) {
            System.out.println("缺失资源 " + missing.size() + " 个，请按 URL 拉取（Referer: https://web.sanguosha.com/10/pc/）:");
            for (AssetCheckRule.Missing m : missing) {
                System.out.println("  MISSING " + m);
            }
            throw new IllegalStateException("资源缺失，无法进入大厅（见上方 URL）");
        }
        double ptCheck = System.nanoTime() / 1e6;

        double ptMgr0 = System.nanoTime() / 1e6;
        FileHandleResolver resolver = f -> Gdx.files.absolute(ws.resolve("assets/web/" + f).toString());
        manager = new AssetManager(resolver);
        for (String atlas : new String[]{"gdx/fqyzHall.atlas", "gdx/fqyzBase.atlas"}) {
            manager.load(atlas, TextureAtlas.class);
        }
        // V7：新视觉主题由官方冥赵云 Spine 全屏铺底，跳过 M1 演示底图解码（省冷启动与每帧全屏填充）
        String bgKey = "modeGame/fuqinyizhou/fuqinyizhouHallBg.png";
        if (!newThemeActive) {
            manager.load(bgKey, Texture.class);
        }
        manager.finishLoading();
        for (String key : new String[]{"gdx/fqyzHall.atlas", "gdx/fqyzBase.atlas"}) {
            if (!manager.isLoaded(key)) {
                throw new IllegalStateException("资源加载失败: " + key + " → " + layout.cdnUrlOf("assets/web/" + key));
            }
        }
        hallAtlas = manager.get("gdx/fqyzHall.atlas", TextureAtlas.class);
        baseAtlas = manager.get("gdx/fqyzBase.atlas", TextureAtlas.class);
        bgTexture = newThemeActive ? null : manager.get(bgKey, Texture.class);
        double ptMgr = System.nanoTime() / 1e6;

        whiteTexture = new Texture(makeWhitePixmap());
        fonts = new Fonts(Gdx.files.classpath("font/NotoSansCJKsc-M1.otf"), ws);

        batch = new CountingBatch();
        scene = new HallScene(batch, new StretchViewport(W, H), hallAtlas, baseAtlas,
                new TextureRegion(whiteTexture), fonts, layout, ws.config);
        scene.panel().setOnOpenActivity(() -> openM2("activity"));
        scene.panel().setOnOpenSpirit(() -> openM2("spirit"));
        spiritBottomBtn = new com.badlogic.gdx.scenes.scene2d.ui.Button(
                new com.badlogic.gdx.scenes.scene2d.ui.Button.ButtonStyle());
        spiritBottomBtn.setName("spiritBottomEntryBtn");
        spiritBottomBtn.setSize(190, 42);
        spiritBottomBtn.setPosition(1020, 8); // 底部热区：无 drawable 零像素渲染，不进 scene.buttons 不改按钮数
        spiritBottomBtn.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            @Override
            public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent event, float px, float py) {
                openM2("spirit");
            }
        });
        scene.addActor(spiritBottomBtn);
        roomBottomBtn = new com.badlogic.gdx.scenes.scene2d.ui.Button(
                new com.badlogic.gdx.scenes.scene2d.ui.Button.ButtonStyle());
        roomBottomBtn.setName("roomBottomEntryBtn");
        roomBottomBtn.setSize(170, 42);
        roomBottomBtn.setPosition(1218, 8); // 透明零像素好友联机入口热区，不进 scene.buttons
        roomBottomBtn.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            @Override
            public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent event, float px, float py) {
                openM2("m10");
            }
        });
        scene.addActor(roomBottomBtn);
        b20BottomBtn = new com.badlogic.gdx.scenes.scene2d.ui.Button(
                new com.badlogic.gdx.scenes.scene2d.ui.Button.ButtonStyle());
        b20BottomBtn.setName("b20UnlockEntryBtn");
        b20BottomBtn.setSize(190, 42);
        b20BottomBtn.setPosition(820, 8); // 透明零像素 B2-0 免费解锁入口热区，不进 scene.buttons
        b20BottomBtn.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            @Override
            public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent event, float px, float py) {
                openM2("b20");
            }
        });
        scene.addActor(b20BottomBtn);
        b2p1BottomBtn = new com.badlogic.gdx.scenes.scene2d.ui.Button(
                new com.badlogic.gdx.scenes.scene2d.ui.Button.ButtonStyle());
        b2p1BottomBtn.setName("b2Pack1EntryBtn");
        b2p1BottomBtn.setSize(180, 42);
        b2p1BottomBtn.setPosition(1040, 8); // 透明零像素 B2 第1包热区，不进 scene.buttons
        b2p1BottomBtn.addListener(new com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            @Override
            public void clicked(com.badlogic.gdx.scenes.scene2d.InputEvent event, float px, float py) {
                openM2("b2p1");
            }
        });
        scene.addActor(b2p1BottomBtn);
        if (newVisualThemeActive()) {
            if (scene.startBtnAnim() != null) scene.startBtnAnim().setVisible(false);
            // V7：新主题下隐藏 M1 演示虚线占位框（控件由官方图集帧逐件挂载）
            for (com.badlogic.gdx.scenes.scene2d.Actor a : scene.getActors()) {
                if (a instanceof DashedRect) a.setVisible(false);
            }
            hallOverlay = new HallVisualOverlay(workspace, m2Fonts, new TextureRegion(whiteTexture), () -> scene.panel().isOpen());
            scene.addActor(hallOverlay);
        }
        if (java.util.Set.of("settings", "general", "collect", "skin", "activity", "lottery", "ops",
                "spirit", "m10", "b20", "b2p1", "m12", "m11v", "m13").contains(
                opts.screen)) {
            openM2(opts.screen, opts.m2Arg);
        }

        int ok = 0;
        for (com.sgsreplica.core.model.HallControl c : layout.controls) {
            String skin = c.firstSkin() == null ? c.sizeSource : "首皮肤=" + c.firstSkin().skin
                    + " @ " + new File(c.firstSkin().atlasLocal).getName();
            System.out.printf("  [OK] %-18s %-16s (%4d,%4d) %3dx%-3d %s%n", c.id, c.controlType, c.absX, c.absY,
                    c.w, c.h, skin);
            ok++;
        }
        System.out.println("[NODE] 节点载入成功 " + ok + "/" + layout.controls.size()
                + "；按钮 " + scene.buttonCount() + " 个可点击（" + String.join(",", scene.buttons().keySet()) + "）");

        InputMultiplexer input = new InputMultiplexer();
        input.addProcessor(new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                if (keycode == Input.Keys.ESCAPE) {
                    handleHallEscape();
                    return true;
                }
                if (keycode == Input.Keys.F1) { openM2("settings"); return true; }
                if (keycode == Input.Keys.F2) { openM2("general"); return true; }
                if (keycode == Input.Keys.F3) { openM2("collect"); return true; }
                if (keycode == Input.Keys.F4) { openM2("skin"); return true; }
                if (keycode == Input.Keys.F5) { openM2("activity"); return true; }
                if (keycode == Input.Keys.F6) { openM2("lottery"); return true; }
                if (keycode == Input.Keys.F7) { openM2("ops"); return true; }
                if (keycode == Input.Keys.F8) { openM2("spirit"); return true; }
                if (keycode == Input.Keys.F9) { openM2("m10"); return true; }
                if (keycode == Input.Keys.F10) { openM2("b20"); return true; }
                if (keycode == Input.Keys.F11) { openM2("b2p1"); return true; }
                return m2Page != null;
            }

            @Override
            public boolean keyTyped(char character) {
                if (m2Page != null) {
                    if (character >= 32 && character != 127) m2Page.onChar(character);
                    return true;
                }
                return false;
            }
        });
        input.addProcessor(scene);
        Gdx.input.setInputProcessor(input);
        loadMs = System.nanoTime() / 1e6 - l0;
        System.out.printf("[WINDOW] %dx%d GL=%s%n", Gdx.graphics.getWidth(), Gdx.graphics.getHeight(),
                Gdx.gl.glGetString(GL20.GL_VERSION));
        System.out.printf("[LOAD] 资源加载+场景构建 %.0f ms（纹理 %d 张）%n", loadMs, textures().size());
        System.out.printf("[PERF] create 分段：layout %.0f | check %.0f | manager %.0f | 其余 %.0f ms%n",
                ptLayout - pt, ptCheck - ptLayout, ptMgr - ptMgr0,
                (System.nanoTime() / 1e6 - ptMgr));
    }

    private static Pixmap makeWhitePixmap() {
        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        return pm;
    }


    @Override
    public void render() {
        float delta = Gdx.graphics.getDeltaTime();
        Gdx.gl.glClearColor(0.106f, 0.114f, 0.141f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        batch.beginFrame();
        if (bgTexture != null && m2Page == null) {
            batch.begin();
            batch.draw(bgTexture, 0, 0, W, H);
            batch.end();
        }
        scene.act(delta);
        if (opts.hallB3 && scene.startBtnAnim() != null) {
            beforeB3Draw(delta); // 在采样阈值帧覆盖为精确时刻姿态，scene.draw 即画出该姿态
        }
        scene.draw();
        frame++;
        if (firstFrameMs < 0) {
            firstFrameMs = System.nanoTime() / 1e6 - t0 / 1e6;
            System.out.printf("[FIRST_FRAME] 进程启动到首帧 %.0f ms（资源加载 %.0f ms）%n", firstFrameMs, loadMs);
            phaseStart = now();
        }
        if (m2PendingResult != null) {
            if (++m2FinishCount >= 6) finishM2Auto();
            return;
        }
        if (m2Page != null && opts.autoDir != null && opts.screen.equals(m2Page.pageId())) {
            Map<String, Object> result = m2Page.tickAuto();
            if (result != null) {
                runCrossJumpChecks(result);
                closeM2();
                m2PendingResult = result;
                m2FinishCount = 0;
            }
            return;
        }
        if (opts.autoDir == null) {
            samplePerf(delta);
            return;
        }
        if (opts.hallB3) {
            afterB3Draw(delta);
            return;
        }
        stepAuto(delta);
    }

    private void handleHallEscape() {
        if (m2Page != null) {
            m2Page.handleBack();
        } else if (scene.panel().isOpen()) {
            scene.panel().close("ESC");
        } else {
            Gdx.app.exit();
        }
    }

    private M2Fonts fullFonts() {
        return new M2Fonts(workspace);
    }

    /** 自用线默认新视觉主题；基线回归删除标记后切回，保证 6/6 MAD=0 与 settings 覆盖层核验。 */
    private boolean newVisualThemeActive() {
        return java.nio.file.Files.isRegularFile(workspace.resolve(M11VisualPage.THEME_FLAG));
    }

    /** V7：M2 页面全屏覆盖时压暗大厅其余 Actor（离屏暂停），页面关闭后恢复。 */
    private void dimSceneForPage() {
        for (com.badlogic.gdx.scenes.scene2d.Actor a : scene.getActors()) {
            if (a != m2Page && a != settingsTimeOverlay) {
                a.setVisible(false);
            }
        }
    }

    private void restoreSceneAfterPage() {
        for (com.badlogic.gdx.scenes.scene2d.Actor a : scene.getActors()) {
            a.setVisible(!(newThemeActive && a instanceof DashedRect));
        }
        if (scene.startBtnAnim() != null && newThemeActive) scene.startBtnAnim().setVisible(false);
    }

    // ---- M2 外围页宿主接口 ----
    /** M2.5：M2 自动验收结束、关闭覆盖层前做真实按钮跨页跳转 E2E 核验。 */
    private void runCrossJumpChecks(Map<String, Object> result) {
        String screen = opts.screen;
        try {
            if ("collect".equals(screen) && m2Page instanceof CollectPage cp) {
                int req = cp.crossCheckSampleItemId();
                m2Page.onButton("suitSkin:" + req); // 预期通过 host.openM2("skin", "item:...") 替换 m2Page
                int opened = m2Page instanceof SkinPage sp ? sp.selectedItemId() : -1;
                String openedPage = m2Page != null ? m2Page.pageId() : "none";
                boolean pass = req > 0 && opened == req && "skin".equals(openedPage);
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("button", "suitSkin:" + req); m.put("requestedItemId", req);
                m.put("openedPage", openedPage); m.put("selectedItemId", opened); m.put("pass", pass);
                result.put("crossPageSkinJumpE2E", m);
                result.put("ok", Boolean.TRUE.equals(result.get("ok")) && pass);
            } else if ("general".equals(screen) && m2Page instanceof GeneralPage gp) {
                gp.selectGeneralForCrossCheck(1); // 刘备
                int gid = gp.selectedGeneralIdForCrossCheck();
                m2Page.onButton("toSkin"); // 预期 host.openM2("skin", "gen:<gid>")
                int opened = m2Page instanceof SkinPage sp ? sp.selectedItemId() : 0;
                boolean belongs = m2Page instanceof SkinPage sp && sp.selectedHasGeneral(gid);
                boolean pass = gid == 1 && opened > 0 && belongs && m2Page != null && "skin".equals(m2Page.pageId());
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("button", "toSkin"); m.put("requestedGeneralId", gid);
                m.put("openedItemId", opened); m.put("openedItemBelongsToGeneral", belongs); m.put("pass", pass);
                result.put("generalToSkinJumpE2E", m);
                result.put("ok", Boolean.TRUE.equals(result.get("ok")) && pass);
            }
            else if ("activity".equals(screen)) {
                // 大厅占位面板「活动中心 / 签到福利」按钮回调真实触发跳转核验
                scene.panel().triggerActivityEntry();
                boolean pass = m2Page != null && "activity".equals(m2Page.pageId())
                        && scene.panel().activityEntryBtn() != null;
                result.put("lobbyActivityEntryJumpE2E", pass);
                result.put("ok", Boolean.TRUE.equals(result.get("ok")) && pass);
            } else if ("spirit".equals(screen)) {
                scene.panel().triggerSpiritEntry();
                boolean pass = m2Page != null && "spirit".equals(m2Page.pageId())
                        && scene.panel().spiritEntryBtn() != null
                        && spiritBottomBtn != null && spiritBottomBtn.getStage() != null;
                result.put("lobbySpiritBottomEntryWired", spiritBottomBtn != null);
                result.put("lobbySpiritEntryJumpE2E", pass);
                result.put("ok", Boolean.TRUE.equals(result.get("ok")) && pass);
            } else if ("m10".equals(screen)) {
                boolean lobbyWired = roomBottomBtn != null && roomBottomBtn.getStage() != null;
                openM2("settings"); // 运行时挂接服务器状态覆盖层并实机核验，不修改 SettingsPage 文件
                boolean settingsShown = m2Page instanceof SettingsPage && settingsTimeOverlay != null
                        && settingsTimeOverlay.getStage() != null;
                result.put("lobbyFriendRoomBottomEntryWired", lobbyWired);
                result.put("settingsServerTimeStatusOverlayShown", settingsShown);
                result.put("ok", Boolean.TRUE.equals(result.get("ok")) && lobbyWired && settingsShown);
            } else if ("b20".equals(screen)) {
                boolean wired = b20BottomBtn != null && b20BottomBtn.getStage() != null;
                result.put("lobbyB20BottomEntryWired", wired);
                result.put("ok", Boolean.TRUE.equals(result.get("ok")) && wired);
            } else if ("b2p1".equals(screen)) {
                boolean wired = b2p1BottomBtn != null && b2p1BottomBtn.getStage() != null;
                result.put("lobbyB2Pack1BottomEntryWired", wired);
                result.put("ok", Boolean.TRUE.equals(result.get("ok")) && wired);
            }
        } catch (RuntimeException e) {
            result.put("crossJumpError", e.getClass().getSimpleName() + ": " + e.getMessage());
            result.put("ok", false);
        }
    }

    @Override
    public void openM2(String page) { openM2(page, null); }

    @Override
    public void openM2(String page, String arg) {
        if (hallOverlay != null) hallOverlay.setVisible(false);
        if (settingsTimeOverlay != null) {
            settingsTimeOverlay.remove();
            settingsTimeOverlay = null;
        }
        m2OpenArg = arg;
        if (m2Page != null) { m2Page.disposeRenderCache(); m2Page.disposePage(); m2Page.remove(); m2Page = null; }
        // V7：全字集 M2Fonts 仅在真正使用它的页面创建；m10/m12/m11v/m13/spirit/b20/b2p1 自带精简字集，免建省 ~300ms
        if (m2Fonts == null && java.util.Set.of("settings", "general", "collect", "skin",
                "activity", "lottery", "ops").contains(page)) {
            m2Fonts = new M2Fonts(workspace);
        }
        if (m2Images == null) m2Images = new M2TextureCache(workspace);
        TextureRegion wr = new TextureRegion(whiteTexture);
        switch (page) {
            case "settings" -> m2Page = new SettingsPage(workspace, m2Fonts, wr, m2Images, this);
            case "general" -> m2Page = new GeneralPage(workspace, m2Fonts, wr, m2Images, this);
            case "collect" -> m2Page = new CollectPage(workspace, m2Fonts, wr, m2Images, this);
            case "skin" -> m2Page = new SkinPage(workspace, m2Fonts, wr, m2Images, this);
            case "activity" -> m2Page = new ActivityCenterPage(workspace, m2Fonts, wr, m2Images, this);
            case "lottery" -> m2Page = new LotteryHallPage(workspace, m2Fonts, wr, m2Images, this);
            case "ops" -> m2Page = new LobbyOpsHubPage(workspace, m2Fonts, wr, m2Images, this);
            case "spirit" -> m2Page = new SpiritHallPage(workspace, new M2Fonts(workspace, true), wr, m2Images, this, true);
            case "m10" -> m2Page = new MultiplayerRoomPage(workspace, new M2Fonts(workspace, true), wr, m2Images, this, true);
            case "b20" -> m2Page = new FreeSssUnlockPage(workspace, new M2Fonts(workspace, true), wr, m2Images, this, true);
            case "b2p1" -> m2Page = new B2Pack1Page(workspace, new M2Fonts(workspace, true), wr, m2Images, this, true);
            case "m12" -> m2Page = new M12ProgressionPage(
                    workspace, new M2Fonts(workspace, true), wr, m2Images, this, true);
            case "m11v" -> m2Page = new M11VisualPage(
                    workspace, new M2Fonts(workspace, true), wr, m2Images, this, true);
            case "m13" -> m2Page = new M13PveSpiritPage(
                    workspace, new M2Fonts(workspace, true), wr, m2Images, this, true);
            default -> throw new IllegalArgumentException("未知 M2 页面: " + page);
        }
        scene.addActor(m2Page);
        dimSceneForPage();
        if ("settings".equals(page) && m2Fonts != null && !newVisualThemeActive()) {
            settingsTimeOverlay = new ServerTimeStatusOverlay(wr, m2Fonts.small,
                    () -> "点击校准时间 · 离线可玩", () -> openM2("m10", "time"));
            scene.addActor(settingsTimeOverlay);
        }
        System.out.println("[M2] open page=" + page);
    }

    @Override
    public String consumeOpenArg() {
        String a = m2OpenArg; m2OpenArg = null; return a;
    }

    @Override
    public void closeM2() {
        if (settingsTimeOverlay != null) {
            settingsTimeOverlay.remove();
            settingsTimeOverlay = null;
        }
        if (m2Page != null) {
            System.out.println("[M2] close page=" + m2Page.pageId());
            m2Page.disposePage();
            m2Page.remove();
            m2Page = null;
        }
        restoreSceneAfterPage();
    }

    @Override
    public void screenshot(java.nio.file.Path file) {
        shot(file);
    }

    @Override
    public java.nio.file.Path autoDir() {
        return opts.autoDir;
    }

    private void finishM2Auto() {
        boolean hallPass = scene.buttonCount() >= 6;
        click("generalBtn");
        hallPass = hallPass && scene.panel().isOpen() && scene.panel().current() != null
                && "generalBtn".equals(scene.panel().current().id);
        if (scene.panel().isOpen()) scene.panel().close("M2回归");
        hallPass = hallPass && !scene.panel().isOpen();
        m2PendingResult.put("hallRegressionPass", hallPass);
        m2PendingResult.put("ok", Boolean.TRUE.equals(m2PendingResult.get("ok")) && hallPass);
        shot(opts.autoDir.resolve("hall_regression.png"));
        try {
            java.nio.file.Path out = opts.autoDir.resolve("m2_result.json");
            Files.createDirectories(out.getParent());
            Files.writeString(out, jsonValue(m2PendingResult) + "\n", StandardCharsets.UTF_8);
            System.out.println("[M2-RESULT] " + jsonValue(m2PendingResult));
            System.out.println("[M2] result written " + out);
        } catch (Exception e) {
            System.err.println("[M2] result write failed: " + e);
        }
        Gdx.app.exit();
    }

    // ---- B3 startBtn 动画验收序列 ----
    private void beforeB3Draw(float delta) {
        if (b3ShotIndex >= 3) return;
        b3ClockMs += delta * 1000f;
        if (b3ShotIndex == 0 && b3ClockMs >= 300f) {
            scene.startBtnAnim().setPose("play", 300f);
            b3PendingShot = "1_hall_t0300ms.png";
        } else if (b3ShotIndex == 1 && b3ClockMs >= 1000f) {
            scene.startBtnAnim().setPose("play2", 0f);
            b3PendingShot = "2_hall_t1000ms.png";
        } else if (b3ShotIndex == 2 && b3ClockMs >= 2500f) {
            scene.startBtnAnim().setPose("play2", 1500f);
            b3PendingShot = "3_hall_t2500ms.png";
        }
    }

    private void afterB3Draw(float delta) {
        if (b3PendingShot != null) {
            shot(opts.autoDir.resolve(b3PendingShot));
            b3PendingShot = null;
            b3ShotIndex++;
            if (b3ShotIndex == 3) {
                b3Step = 1;
                b3StepTimer = 0f;
                System.out.println("[B3] 三张整屏截图完成 introCompleted=" + scene.startBtnAnim().introCompleted());
            }
            return;
        }
        if (b3Step < 1) return;
        b3StepTimer += delta;
        StartBtnSkActor sa = scene.startBtnAnim();
        switch (b3Step) {
            case 1:
                clickViaStage(scene.button("startBtn"));
                b3StartClickPass = scene.panel().isOpen() && scene.panel().current() != null
                        && "startBtn".equals(scene.panel().current().id)
                        && "play3".equals(sa.currentAnim()) && sa.clickPlayCount() >= 1;
                if (!b3StartClickPass) b3Failures++;
                auto("startBtn 点击回归 pass=" + b3StartClickPass + " anim=" + sa.currentAnim());
                b3Step = 2;
                b3StepTimer = 0f;
                break;
            case 2:
                if (b3StepTimer >= 0.25f) {
                    if (scene.panel().isOpen()) clickActor(scene.panel().closeBtn());
                    if (scene.panel().isOpen()) b3Failures++;
                    clickViaStage(scene.button("generalBtn"));
                    b3OtherClickPass = scene.panel().isOpen() && scene.panel().current() != null
                            && "generalBtn".equals(scene.panel().current().id);
                    if (!b3OtherClickPass) b3Failures++;
                    b3Step = 3;
                    b3StepTimer = 0f;
                }
                break;
            case 3:
                handleHallEscape(); // generalBtn 面板开着：ESC 路径只关面板不退出
                b3EscPass = !scene.panel().isOpen();
                if (!b3EscPass) b3Failures++;
                clickViaStage(scene.button("startBtn"));
                if (scene.panel().isOpen()) clickActor(scene.panel().closeBtn());
                if (scene.panel().isOpen()) b3Failures++;
                b3Step = 4;
                b3StepTimer = 0f;
                break;
            case 4:
                if (b3StepTimer >= 1.1f) {
                    boolean backLoop = "play2".equals(sa.currentAnim());
                    if (!backLoop) b3Failures++;
                    auto("play3 播完回到 play2 循环 pass=" + backLoop + " introCompleted=" + sa.introCompleted());
                    b3Perf.reset();
                    b3StepTimer = 0f;
                    b3PerfWarmed = false;
                    b3Step = 5;
                }
                break;
            case 5:
                if (!b3PerfWarmed) {
                    if (b3StepTimer >= 0.5f) {
                        b3Perf.reset();
                        b3PerfWarmed = true;
                        b3StepTimer = 0f;
                    }
                } else if (b3StepTimer < 3.0f) {
                    b3Perf.sample(delta);
                } else {
                    Map<String, Object> m = b3Perf.summary();
                    double avgFps = ((Number) m.get("avg_fps")).doubleValue();
                    boolean ok = b3Failures == 0 && firstFrameMs > 0 && firstFrameMs < 1000 && avgFps >= 55.0
                            && sa.nonFiniteQuads() == 0 && sa.unsupportedCalls() == 0;
                    System.out.printf(Locale.ROOT,
                            "[B3-RESULT] {\"ok\":%b,\"firstFrameMs\":%.1f,\"avgFps\":%.2f,\"p99Ms\":%s,"
                                    + "\"startClickPass\":%b,\"otherClickPass\":%b,\"escPass\":%b,\"introCompleted\":%b,"
                                    + "\"nonFiniteQuads\":%d,\"unsupportedCalls\":%d,\"failures\":%d}%n",
                            ok, firstFrameMs, avgFps, String.valueOf(m.get("p99_ms")), b3StartClickPass,
                            b3OtherClickPass, b3EscPass, sa.introCompleted(), sa.nonFiniteQuads(),
                            sa.unsupportedCalls(), b3Failures);
                    b3Step = 6;
                    Gdx.app.exit();
                }
                break;
            default:
                break;
        }
    }

    /** 经 Stage.touchDown/touchUp 真实命中检测触发按钮点击（区分屏幕坐标与舞台坐标）。 */
    private void clickViaStage(Actor a) {
        Vector2 p = new Vector2(a.getX() + a.getWidth() * 0.5f, a.getY() + a.getHeight() * 0.5f);
        scene.stageToScreenCoordinates(p);
        scene.touchDown(Math.round(p.x), Math.round(p.y), 0, 0);
        scene.touchUp(Math.round(p.x), Math.round(p.y), 0, 0);
    }

    // ---- 性能采样 ----
    private void samplePerf(float delta) {
        double elapsed = now() - phaseStart;
        switch (phase) {
            case WARMUP:
                if (elapsed >= 2.0) {
                    perf.reset();
                    phase = Phase.PERF;
                    phaseStart = now();
                }
                break;
            case PERF:
                perf.sample(delta);
                if (elapsed >= opts.perfSeconds) {
                    perfBatched = perf.summary();
                    printPerf("合批后（SpriteBatch 默认）", perfBatched);
                    perf.reset();
                    phase = Phase.PERF_UNBATCHED;
                    phaseStart = now();
                }
                break;
            case PERF_UNBATCHED:
                if (opts.autoDir == null) {
                    return; // 交互模式只做合批后的统计
                }
                batch.forceFlush = true;
                perf.sample(delta);
                if (elapsed >= Math.min(3, opts.perfSeconds)) {
                    batch.forceFlush = false;
                    Map<String, Object> unb = perf.summary();
                    printPerf("合批前（每精灵强制提交）", unb);
                    Map<String, Object> report = new LinkedHashMap<>();
                    report.put("first_frame_ms", Math.round(firstFrameMs));
                    report.put("load_ms", Math.round(loadMs));
                    report.put("fps_cap", opts.fpsCap);
                    report.put("batched", perfBatched);
                    report.put("unbatched", unb);
                    report.put("sprites_per_frame", lastSprites);
                    report.put("textures", textureReport());
                    writeJson(report);
                    phase = Phase.DONE;
                    System.out.println("[AUTO] 完成，退出");
                    Gdx.app.exit();
                }
                break;
            default:
                break;
        }
    }

    private int lastSprites;

    private void printPerf(String title, Map<String, Object> m) {
        System.out.println("[PERF] " + title + " " + m);
    }

    // ---- 自动化：截图 + 交互验证 ----
    private void stepAuto(float delta) {
        if (autoStep >= 8) {
            samplePerf(delta); // 交互序列结束后再采样，避免点击与面板影响帧率
            return;
        }
        if (autoWait > 0) {
            autoWait--;
            return;
        }
        Path dir = opts.autoDir;
        switch (autoStep) {
            case 0:
                autoWait = opts.settleFrames;
                autoStep = 1;
                break;
            case 1:
                shot(dir.resolve("1_initial.png"));
                click("generalBtn");
                autoWait = 20;
                autoStep = 2;
                break;
            case 2:
                expectPanel("generalBtn");
                shot(dir.resolve("2_general_btn.png"));
                clickActor(scene.panel().closeBtn());
                autoWait = 12;
                autoStep = 3;
                break;
            case 3:
                expectClosed("关闭钮(ESC 同路径)");
                click("cardBtn");
                autoWait = 20;
                autoStep = 4;
                break;
            case 4:
                expectPanel("cardBtn");
                shot(dir.resolve("3_card_btn.png"));
                clickActor(scene.panel().closeBtn());
                autoWait = 12;
                autoStep = 5;
                break;
            case 5:
                expectClosed("关闭钮");
                if (scene.button("wukuBtn") != null) {
                    click("wukuBtn");
                }
                autoWait = 15;
                autoStep = 6;
                break;
            case 6:
                if (scene.button("wukuBtn") != null) {
                    expectPanel("wukuBtn");
                } else {
                    auto("wukuBtn 不存在，跳过");
                }
                if (scene.panel().isOpen()) {
                    scene.panel().close("自动化");
                }
                if (scene.button("jumpBtn") != null) {
                    click("jumpBtn");
                }
                autoWait = 15;
                autoStep = 7;
                break;
            case 7:
                if (scene.button("jumpBtn") != null) {
                    expectPanel("jumpBtn");
                } else {
                    auto("jumpBtn 已按配置隐藏，跳过（hall.jumpBtn.visible）");
                }
                if (scene.panel().isOpen()) {
                    scene.panel().close("自动化");
                }
                auto("交互序列结束，失败数=" + autoFailures);
                phaseStart = now();
                perf.reset();
                autoStep = 8;
                break;
            default:
                break;
        }
    }

    private void auto(String msg) {
        System.out.println("[AUTO] " + msg);
    }

    private void expectPanel(String id) {
        boolean ok = scene.panel().isOpen() && scene.panel().current() != null && id.equals(scene.panel().current(
                ).id);
        if (!ok) {
            autoFailures++;
        }
        auto((ok ? "PASS " : "FAIL ") + "占位面板已打开，来源按钮=" + id);
    }

    private void expectClosed(String by) {
        boolean ok = !scene.panel().isOpen();
        if (!ok) {
            autoFailures++;
        }
        auto((ok ? "PASS " : "FAIL ") + "占位面板已关闭（" + by + "）");
    }

    private void click(String id) {
        Actor b = scene.button(id);
        if (b == null) {
            autoFailures++;
            auto("FAIL 找不到按钮 " + id);
            return;
        }
        clickActor(b);
    }

    /** 模拟一次指针按下+抬起（走 Stage 的命中检测与按钮监听器，和真实鼠标点击同路径）。 */
    private void clickActor(Actor a) {
        InputEvent down = new InputEvent();
        down.setType(InputEvent.Type.touchDown);
        down.setStage(a.getStage());
        down.setStageX(a.getX() + a.getWidth() / 2);
        down.setStageY(a.getY() + a.getHeight() / 2);
        down.setPointer(0);
        down.setButton(0);
        InputEvent up = new InputEvent();
        up.setType(InputEvent.Type.touchUp);
        up.setStage(a.getStage());
        up.setStageX(a.getX() + a.getWidth() / 2);
        up.setStageY(a.getY() + a.getHeight() / 2);
        up.setPointer(0);
        up.setButton(0);
        a.fire(down);
        a.fire(up);
    }

    private void shot(Path file) {
        Screenshot.save(file.toFile());
        lastSprites = batch.spriteDraws;
        auto("截图 " + file.getFileName() + "（" + batch.spriteDraws + " 次精灵绘制 / " + batch.flushes + " 次提交）");
    }

    private static double now() {
        return System.nanoTime() / 1e9;
    }

    private List<Texture> textures() {
        List<Texture> list = new ArrayList<>();
        for (TextureAtlas a : new TextureAtlas[]{hallAtlas, baseAtlas}) {
            for (Texture t : a.getTextures()) {
            list.add(t);
        }
        }
        if (bgTexture != null) list.add(bgTexture);
        list.add(whiteTexture);
        for (BitmapFont f : new BitmapFont[]{fonts.text24, fonts.title, fonts.body, fonts.close, fonts.debug}) {
            for (int i = 0; i < f.getRegions().size; i++) {
                Texture t = f.getRegions().get(i).getTexture();
                if (!list.contains(t)) {
                    list.add(t);
                }
            }
        }
        return list;
    }

    private List<Map<String, Object>> textureReport() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Texture t : textures()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("size", t.getWidth() + "x" + t.getHeight());
            out.add(m);
        }
        return out;
    }

    private void writeJson(Map<String, Object> report) {
        StringBuilder sb = new StringBuilder("{\n");
        for (Map.Entry<String, Object> e : report.entrySet()) {
            sb.append("  \"").append(e.getKey()).append("\": ").append(jsonValue(e.getValue())).append(",\n");
        }
        sb.delete(sb.length() - 2, sb.length());
        sb.append("\n}\n");
        try {
            Path p = opts.autoDir.resolve("perf.json");
            Files.createDirectories(p.getParent());
            Files.writeString(p, sb.toString(), StandardCharsets.UTF_8);
            auto("性能数据已写入 " + p);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String jsonValue(Object v) {
        if (v instanceof Map) {
            StringBuilder sb = new StringBuilder("{");
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                if (!first) {
                    sb.append(", ");
                }
                first = false;
                sb.append('"').append(e.getKey()).append("\": ").append(jsonValue(e.getValue()));
            }
            return sb.append('}').toString();
        }
        if (v instanceof List) {
            StringBuilder sb = new StringBuilder("[");
            boolean first = true;
            for (Object o : (List<?>) v) {
                if (!first) {
                    sb.append(", ");
                }
                first = false;
                sb.append(jsonValue(o));
            }
            return sb.append(']').toString();
        }
        if (v instanceof Number || v instanceof Boolean) {
            return v.toString();
        }
        return '"' + String.valueOf(v).replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    @Override
    public void resize(int width, int height) {
        scene.getViewport().update(width, height, true);
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void dispose() {
        if (hallOverlay != null) { hallOverlay.dispose(); hallOverlay = null; }
        if (m2Images != null) m2Images.dispose();
        if (m2Fonts != null) m2Fonts.dispose();
        if (scene != null) {
            scene.dispose();
        }
        manager.dispose();
        whiteTexture.dispose();
        fonts.dispose();
    }
}
