package com.sgsreplica.game;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.assets.loaders.FileHandleResolver;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.utils.viewport.StretchViewport;
import com.sgsreplica.core.model.HallLayout;
import com.sgsreplica.core.model.Workspace;
import com.sgsreplica.core.sgs.session.MatchSession;
import com.sgsreplica.core.sgs.session.MatchSetup;
import com.sgsreplica.core.sgs.session.MatchSnapshot;
import com.sgsreplica.core.sgs.session.OperationIntent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * M3-3 新宿主壳（新增类，不改动既有 HallGame/HallScene/DesktopLauncher 任何代码与 SHA）。
 *
 * <p>复用原 {@link HallScene} 渲染大厅，保留 startBtn 的 .sk 状态机与 playClick 点击动画；
 * 在原绑定之外追加监听器关闭 M1 占位面板，点击动画播放片刻后进入身份局配置与选将，再进入对局。
 */
public final class MatchGameApp implements ApplicationListener {
    private static final java.util.logging.Logger LOG = java.util.logging.Logger
            .getLogger(MatchGameApp.class.getName());
    private enum Mode { HALL, FLOW, PLAYING }

    private final MatchDesktopLauncher.Config cfg;
    private final long t0;
    private CountingBatch batch;
    private StretchViewport viewport;
    private AssetManager manager;
    private Texture bgTexture;
    private Texture whiteTexture;
    private TextureRegion whiteRegion;
    private HallScene scene;
    private Fonts hallFonts;
    private MatchFontSet fonts;
    private M2Fonts flowFonts;
    private MatchAssets assets;
    private MatchSetupView flowView;
    private MatchTableView tableView;
    private MatchSession session;
    private MatchSetup currentSetup;

    private Mode mode = Mode.HALL;
    private float pendingConfigDelay;
    private int frame;
    private double firstFrameMs = -1;
    private volatile boolean fogInvariantHeld = true;
    private boolean fogCheckedDuringPlay;
    private String b3AnimAfterClick = "-";
    private int startBtnClickDelta;
    private boolean sawPlay3AfterClick;

    // 自动验收/截图状态机
    private int autoStage;
    private float autoTimer;
    private Path shotDir;
    private Path savedPlayShot;
    private Path savedEndShot;
    private boolean finishedExit;

    public MatchGameApp(MatchDesktopLauncher.Config cfg, long t0) {
        this.cfg = cfg;
        this.t0 = t0;
    }

    @Override
    public void create() {
        Workspace ws = Workspace.detect();
        if (System.getProperty("sk.json") == null) {
            System.setProperty("sk.json", ws.resolve("data/sk_b1.json").toString());
        }
        if (System.getProperty("sk.png") == null) {
            System.setProperty("sk.png", ws.resolve(
                    "assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png").toString());
        }
        HallLayout layout = HallLayout.parse(ws.readTextUnchecked("data/hall_layout.json"),
                java.util.Collections.emptyMap()); // V7：version.json 3.4MB 解析移出冷启动首帧关键路径
        FileHandleResolver resolver = f -> Gdx.files.absolute(ws.resolve("assets/web/" + f).toString());
        manager = new AssetManager(resolver);
        for (String a : new String[]{"gdx/fqyzHall.atlas", "gdx/fqyzBase.atlas"}) {
            manager.load(a, TextureAtlas.class);
        }
        boolean newTheme = java.nio.file.Files.isRegularFile(ws.resolve(M11VisualPage.THEME_FLAG));
        String bgKey = "modeGame/fuqinyizhou/fuqinyizhouHallBg.png";
        if (!newTheme) {
            manager.load(bgKey, Texture.class); // V7：新主题下 FLOW 页由官方 gameBg 铺底，免加载演示底图
        }
        manager.finishLoading();
        TextureAtlas hallAtlas = manager.get("gdx/fqyzHall.atlas", TextureAtlas.class);
        TextureAtlas baseAtlas = manager.get("gdx/fqyzBase.atlas", TextureAtlas.class);
        bgTexture = newTheme ? null : manager.get(bgKey, Texture.class);

        Pixmap pm = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pm.setColor(Color.WHITE);
        pm.fill();
        whiteTexture = new Texture(pm);
        pm.dispose();
        whiteRegion = new TextureRegion(whiteTexture);
        hallFonts = new Fonts(Gdx.files.classpath("font/NotoSansCJKsc-M1.otf"), ws);
        fonts = new MatchFontSet(ws);
        flowFonts = new M2Fonts(ws);
        assets = new MatchAssets(ws);

        batch = new CountingBatch();
        viewport = new StretchViewport(1600, 900);
        scene = new HallScene(batch, viewport, hallAtlas, baseAtlas, whiteRegion, hallFonts, layout, ws.config);

        // 在原 ChangeListener（占位面板）与 ClickListener（playClick）之后追加：关闭占位并触发对局入口
        Button startBtn = scene.button("startBtn");
        startBtn.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent event, com.badlogic.gdx.scenes.scene2d.Actor actor) {
                if (mode == Mode.HALL) {
                    scene.panel().close("m33_enter_match");
                    pendingConfigDelay = 0.38f;
                }
            }
        });

        flowView = new MatchSetupView(batch, whiteRegion, flowFonts, assets, new MatchSetupView.Listener() {
            @Override
            public void onStartMatch(int playerCount, long seed, List<Integer> pickedGeneralIds) {
                MatchSetup s = MatchSetup.defaults().withPlayerCount(playerCount).withSeed(seed)
                        .withSelectedGeneralIds(pickedGeneralIds)
                        .withViewerSeatIndex(cfg.viewerSeat).withHiddenAi(true);
                startMatch(s);
            }

            @Override
            public void onBackToHall() {
                mode = Mode.HALL;
            }
        });
        flowView.playerCount = cfg.players;
        flowView.seed = cfg.seed;

        installInput();
        shotDir = cfg.shotsDir != null ? cfg.shotsDir : ws.resolve("docs/shots");
        if ("flow".equals(cfg.screen) || "setup".equals(cfg.screen)) {
            mode = Mode.FLOW;
            flowView.resetToConfig();
        } else if ("match".equals(cfg.screen)) {
            MatchSetup s = MatchSetup.defaults().withPlayerCount(cfg.players).withSeed(cfg.seed)
                    .withSelectedGeneralIds(cfg.generals).withHiddenAi(true);
            startMatch(s);
        }
        LOG.info(String.format("[M33] 宿主壳就绪 大厅按钮 %d 个 种子=%d 人数=%d 初始模式=%s",
                    scene.buttonCount(), cfg.seed, cfg.players, mode));
    }

    /** 选将页拖拽/点击状态（仅 FLOW 模式使用）。 */
    private float flowDownX, flowDownY, lastDragY;
    private boolean flowDragged;

    /** 安装统一输入：支持选将页滚轮/拖拽按行滚动与点击选择，点击与拖拽互斥。 */
    private void installInput() {
        InputMultiplexer multiplexer = new InputMultiplexer();
        multiplexer.addProcessor(new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                if (mode == Mode.PLAYING && tableView != null) {
                    return tableView.handleKey(keycode, Input.Keys.ESCAPE, Input.Keys.ENTER, Input.Keys.SPACE,
                            Input.Keys.E, Input.Keys.R);
                }
                if (mode == Mode.FLOW) {
                    return flowView.handleKey(keycode, Input.Keys.ESCAPE, Input.Keys.ENTER);
                }
                if (keycode == Input.Keys.ESCAPE) {
                    Gdx.app.exit();
                    return true;
                }
                return false;
            }
            @Override
            public boolean scrolled(float amountX, float amountY) {
                return mode == Mode.FLOW && flowView.handleScroll(amountY);
            }
            @Override
            public boolean touchDown(int screenX, int screenY, int pointer, int button) {
                if (mode == Mode.HALL) {
                    return false;
                }
                if (mode == Mode.FLOW) {
                    onFlowTouchDown(screenX, screenY);
                    return true;
                }
                Vector2 v = viewport.unproject(new Vector2(screenX, screenY));
                if (mode == Mode.PLAYING && tableView != null) {
                    if (button == Input.Buttons.RIGHT) {
                        return tableView.handleRightDown(v.x, 900f - v.y);
                    }
                    return tableView.handleLeftDown(v.x, 900f - v.y);
                }
                return false;
            }
            @Override
            public boolean touchDragged(int screenX, int screenY, int pointer) {
                if (mode == Mode.FLOW) {
                    onFlowTouchDragged(screenX, screenY);
                    return true;
                }
                return false;
            }
            @Override
            public boolean touchUp(int screenX, int screenY, int pointer, int button) {
                if (mode == Mode.FLOW) {
                    onFlowTouchUp(screenX, screenY);
                    return true;
                }
                return false;
            }
        });
        Gdx.input.setInputProcessor(multiplexer);
    }
    private void onFlowTouchDown(int screenX, int screenY) {
        flowDownX = screenX;
        flowDownY = screenY;
        lastDragY = screenY;
        flowDragged = false;
    }
    private void onFlowTouchDragged(int screenX, int screenY) {
        if (Math.abs(screenX - flowDownX) > 8f || Math.abs(screenY - flowDownY) > 8f) {
            flowDragged = true;
        }
        if (flowDragged) {
            flowView.handleDragPixels(lastDragY - screenY);
        }
        lastDragY = screenY;
    }
    private void onFlowTouchUp(int screenX, int screenY) {
        if (!flowDragged) {
            Vector2 v = viewport.unproject(new Vector2(screenX, screenY));
            flowView.handleLeft(v.x, 900f - v.y);
        }
    }

    private void startMatch(MatchSetup s) {
        closeSession();
        currentSetup = s;
        session = new MatchSession(s);
        tableView = new MatchTableView(batch, whiteRegion, fonts, assets,
                session::submitIntent, this::restartMatch, this::backToHall);
        mode = Mode.PLAYING;
        session.setAutoPlay(false);
        session.startAsync();
        LOG.info("[M33] 开局 seed=" + s.getSeed() + " 人数=" + s.getPlayerCount()
                + " 隐藏AI=" + s.isHiddenAi());
    }

    private void restartMatch() {
        MatchSetup s = currentSetup != null ? currentSetup : MatchSetup.defaults();
        startMatch(s);
    }

    private void backToHall() {
        closeSession();
        mode = Mode.HALL;
        if (scene != null) {
            scene.panel().close("back_to_hall");
        }
    }

    private void closeSession() {
        if (session != null) {
            session.close();
            session = null;
        }
    }

    @Override
    public void render() {
        float delta = Gdx.graphics.getDeltaTime();
        Gdx.gl.glClearColor(0.06f, 0.08f, 0.10f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        viewport.apply();
        batch.beginFrame();

        if (mode == Mode.HALL) {
            batch.begin();
            if (bgTexture != null) batch.draw(bgTexture, 0, 0, 1600, 900);
            batch.end();
            scene.act(delta);
            scene.draw();
            if (pendingConfigDelay > 0f) {
                if (scene.startBtnAnim() != null
                        && "play3".equals(scene.startBtnAnim().currentAnim())) {
                    sawPlay3AfterClick = true;
                    b3AnimAfterClick = scene.startBtnAnim().currentAnim();
                }
                pendingConfigDelay -= delta;
                if (pendingConfigDelay <= 0f) {
                    mode = Mode.FLOW;
                    flowView.resetToConfig();
                    LOG.info("[M33] startBtn 点击进入配置页，.sk 当前姿态=" + b3AnimAfterClick);
                }
            }
        } else if (mode == Mode.FLOW) {
            batch.begin();
            if (bgTexture != null) batch.draw(bgTexture, 0, 0, 1600, 900);
            flowView.render();
            batch.end();
        } else {
            MatchSnapshot snap = session != null ? session.getSnapshot() : null;
            batch.begin();
            if (snap != null) {
                tableView.render(snap);
                if (!snap.gameOver) {
                    fogCheckedDuringPlay = true;
                    for (MatchSnapshot.SeatView seat : snap.seats) {
                        if (seat.seatId != snap.viewerSeatId
                                && (!seat.identityHidden || seat.identity != null)) {
                            fogInvariantHeld = false;
                        }
                        if (seat.seatId != snap.viewerSeatId && !seat.handCards.isEmpty()) {
                            fogInvariantHeld = false;
                        }
                    }
                }
            }
            batch.end();
        }

        frame++;
        if (firstFrameMs < 0) {
            firstFrameMs = System.nanoTime() / 1e6 - t0 / 1e6;
            LOG.info(String.format("[FIRST_FRAME] M33 进程启动到首帧 %.0f ms", firstFrameMs));
        }
        if (cfg.autoDir != null && !finishedExit) {
            tickAuto(delta);
        }
    }

    private void simulateStartBtnClick() {
        Button btn = scene.button("startBtn");
        int before = scene.startBtnAnim() != null ? scene.startBtnAnim().clickPlayCount() : 0;
        Vector2 screenPt = scene.stageToScreenCoordinates(
                new Vector2(btn.getX() + btn.getWidth() / 2f, btn.getY() + btn.getHeight() / 2f));
        scene.touchDown((int) screenPt.x, (int) screenPt.y, 0, Input.Buttons.LEFT);
        scene.touchUp((int) screenPt.x, (int) screenPt.y, 0, Input.Buttons.LEFT);
        int after = scene.startBtnAnim() != null ? scene.startBtnAnim().clickPlayCount() : 0;
        startBtnClickDelta = after - before;
        LOG.info("[M33-AUTO] 模拟真实 touch 点击 startBtn，playClick 次数增量=" + startBtnClickDelta);
    }

    private void tickAuto(float delta) {
        if (autoStage == 0 && mode == Mode.HALL && frame >= 3) {
            simulateStartBtnClick();
            autoStage = 1;
            autoTimer = 0;
            return;
        }
        if (autoStage == 1) {
            autoTimer += delta;
            if (mode == Mode.FLOW && autoTimer > 0.25f) {
                // 自动走一遍选将页：选刘备(generalId=1)再开局，展示完整 T1 链路
                flowView.step = MatchSetupView.Step.DRAFT;
                autoStage = 2;
                autoTimer = 0;
            }
            return;
        }
        if (autoStage == 2) {
            autoTimer += delta;
            if (autoTimer > 0.2f) {
                saveBoth("m33_draft.png", true); // V7：选将页真实截图
                MatchSetup s = MatchSetup.defaults().withPlayerCount(cfg.players).withSeed(cfg.seed)
                        .withSelectedGeneralIds(cfg.generals.isEmpty() ? List.of(1) : cfg.generals)
                        .withViewerSeatIndex(cfg.viewerSeat).withHiddenAi(true);
                startMatch(s);
                session.setAutoPlay(false);
                autoStage = 3;
                autoTimer = 0;
            }
            return;
        }
        if (autoStage == 3) {
            MatchSnapshot s = session.getSnapshot();
            autoTimer += delta;
            if (s.gameOver) {
                autoStage = 6;
                autoTimer = 0;
            } else if (s.prompt.active && "PLAY".equals(s.prompt.requestType)
                    && s.currentSeatId == s.viewerSeatId) {
                MatchSnapshot.SeatView me = s.viewerSeat();
                Integer pickUid = null;
                if (me != null) {
                    for (MatchSnapshot.CardView c : me.handCards) {
                        if (s.prompt.candidateCardUids.contains(c.uid)
                                && !c.name.equals("闪") && !c.name.equals("桃")) {
                            pickUid = c.uid;
                            break;
                        }
                    }
                    if (pickUid == null && !me.handCards.isEmpty()) {
                        pickUid = me.handCards.get(0).uid;
                    }
                }
                if (pickUid != null) {
                    session.submitIntent(OperationIntent.selectCard(pickUid));
                }
                String shaCsv = s.prompt.attrs.get("shaTargetSeats");
                if (shaCsv != null && !shaCsv.isEmpty()) {
                    try {
                        int seat = Integer.parseInt(shaCsv.split(",")[0].trim());
                        session.submitIntent(OperationIntent.selectTarget(seat));
                    } catch (NumberFormatException ignored) {
                        // 仅影响预选高亮
                    }
                }
                autoStage = 4;
                autoTimer = 0;
            } else if (s.prompt.active && autoTimer >= 0.15f) {
                // 真人首次出牌前若被询问响应/选牌，以意图自动应答避免阻塞推进（下一次 respond 自动清队列防残留）
                if ("CHOOSE_CARDS".equals(s.prompt.requestType) || "PEACH".equals(s.prompt.requestType)) {
                    List<Integer> uids = new java.util.ArrayList<>();
                    for (Integer uid : s.prompt.candidateCardUids) {
                        if (uids.size() < Math.max(1, s.prompt.minCount)) {
                            uids.add(uid);
                        }
                    }
                    session.submitIntent(uids.isEmpty() ? OperationIntent.endPhase()
                            : OperationIntent.submit(uids, List.of(), null));
                } else {
                    session.submitIntent(OperationIntent.endPhase());
                }
                autoTimer = 0f;
            }
            return;
        }
        if (autoStage == 4) {
            autoTimer += delta;
            if (autoTimer >= 0.45f) {
                saveBoth("m33_match_play.png", true);
                session.setAutoPlay(true);
                autoStage = 5;
                autoTimer = 0;
            }
            return;
        }
        if (autoStage == 5) {
            autoTimer += delta;
            if (session.isFinished()) {
                autoStage = 6;
                autoTimer = 0;
            } else if (autoTimer > 120f) {
                writeAutoResult(false, "等待对局结束超时");
                finishedExit = true;
                Gdx.app.exit();
            }
            return;
        }
        if (autoStage == 6) {
            autoTimer += delta;
            if (autoTimer >= 0.4f) {
                saveBoth("m33_match_end.png", false);
                MatchSnapshot s = session.getSnapshot();
                boolean ok = s.gameOver && s.illegalAiAttempts == 0 && fogInvariantHeld
                        && startBtnClickDelta > 0 && savedPlayShot != null && savedEndShot != null;
                writeAutoResult(ok, s.finishNote);
                finishedExit = true;
                Gdx.app.exit();
            }
        }
    }

    private void saveBoth(String name, boolean playShot) {
        Path a = shotDir.resolve(name);
        Screenshot.save(a.toFile());
        Path b = cfg.autoDir.resolve(name);
        try {
            Files.createDirectories(cfg.autoDir);
            Files.copy(a, b, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            LOG.info("[M33-AUTO] 复制截图到 autoDir 失败: " + e.getMessage());
        }
        if (playShot) {
            savedPlayShot = a;
        } else {
            savedEndShot = a;
        }
        LOG.info("[M33-AUTO] 保存截图 " + a.toAbsolutePath());
    }

    private void writeAutoResult(boolean ok, String note) {
        try {
            Files.createDirectories(cfg.autoDir);
            MatchSnapshot s = session.getSnapshot();
            StringBuilder json = new StringBuilder();
            json.append("{\n");
            json.append("  \"ok\": ").append(ok).append(",\n");
            json.append("  \"seed\": ").append(currentSetup.getSeed()).append(",\n");
            json.append("  \"players\": ").append(currentSetup.getPlayerCount()).append(",\n");
            json.append("  \"gameOver\": ").append(s.gameOver).append(",\n");
            json.append("  \"winner\": \"").append(s.winner).append("\",\n");
            json.append("  \"winnerCamp\": \"").append(s.winnerCamp).append("\",\n");
            json.append("  \"rounds\": ").append(s.round).append(",\n");
            json.append("  \"gameOverReason\": \"").append(escapeJson(s.gameOverReason)).append("\",\n");
            json.append("  \"finishNote\": \"").append(escapeJson(note)).append("\",\n");
            json.append("  \"illegalAiAttempts\": ").append(s.illegalAiAttempts).append(",\n");
            json.append("  \"startBtnClickPlayDelta\": ").append(startBtnClickDelta).append(",\n");
            json.append("  \"sawPlay3Anim\": ").append(sawPlay3AfterClick).append(",\n");
            json.append("  \"startBtnAnimAfterClick\": \"").append(b3AnimAfterClick).append("\",\n");
            json.append("  \"fogInvariantHeld\": ").append(fogInvariantHeld).append(",\n");
            json.append("  \"fogCheckedDuringPlay\": ").append(fogCheckedDuringPlay).append(",\n");
            json.append("  \"portraitExactHits\": ").append(assets.exactHits).append(",\n");
            json.append("  \"portraitFallbackHits\": ").append(assets.fallbackHits).append(",\n");
            json.append("  \"portraitPlaceholderFallbacks\": ").append(assets.placeholderCount).append(",\n");
            json.append("  \"playShot\": \"").append(escapeJson(String.valueOf(savedPlayShot))).append("\",\n");
            json.append("  \"endShot\": \"").append(escapeJson(String.valueOf(savedEndShot))).append("\"\n");
            json.append("}\n");
            Files.writeString(cfg.autoDir.resolve("m33_auto_result.json"), json.toString());
            LOG.info("[M33-AUTO-RESULT] ok=" + ok + " winner=" + s.winnerCamp + " rounds=" + s.round
                    + " 精确立绘=" + assets.exactHits + " 回退立绘=" + assets.fallbackHits);
        } catch (Exception e) {
            LOG.info("[M33-AUTO] 写结果 JSON 失败: " + e.getMessage());
        }
    }

    private static String escapeJson(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
        if (scene != null) {
            scene.getViewport().update(width, height, true);
        }
    }

    @Override
    public void pause() {
    }

    @Override
    public void resume() {
    }

    @Override
    public void dispose() {
        closeSession();
        if (scene != null) {
            scene.dispose();
        }
        if (manager != null) {
            manager.dispose();
        }
        if (whiteTexture != null) {
            whiteTexture.dispose();
        }
        if (hallFonts != null) {
            hallFonts.dispose();
        }
        if (fonts != null) {
            fonts.dispose();
            flowFonts.dispose();
        }
        if (assets != null) {
            assets.dispose();
        }
        if (batch != null) {
            batch.dispose();
        }
    }
}
