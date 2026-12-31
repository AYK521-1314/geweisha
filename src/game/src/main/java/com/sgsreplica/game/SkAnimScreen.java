package com.sgsreplica.game;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.viewport.FitViewport;

import com.sgsreplica.game.SkAnimator.SampleResult;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * B2 独立 .sk 骨骼动画测试屏：读取 sk_b1.json + 本地图集 PNG 渲染，不加载大厅。
 * 交互：空格 暂停/继续，1/2/3 切 play/play2/play3，Esc 退出；HUD 显示当前动画名与时间。
 */
public final class SkAnimScreen implements ApplicationListener {
    private final long t0;
    private final Path autoDir;
    private final int skStep; // 0=完整自动验收序列，1/2/3=分别只跑第1/2/3步，非 auto 时忽略

    private Texture texture;
    private SpriteBatch batch;
    private BitmapFont font;
    private OrthographicCamera camera;
    private FitViewport viewport;
    private final Matrix4Holder hudMatrix = new Matrix4Holder();

    private SkAnimator animator;
    private TextureRegion[] regions;
    private float worldWidth, worldHeight, centerX, centerY;

    private String currentAnim = "play";
    private float timeMs;
    private boolean paused;
    private long totalWraps;
    private float prevModTime;

    private boolean forceInspectAlphaFrame;
    private final float[] quadXY = new float[8];
    private final float[] quadUV = new float[8];
    private final float[] quadVerts = new float[20];
    private int lastDrawnQuads;

    private double loadMs = -1;
    private double firstFrameMs = -1;
    private double perfFps;
    private final PerfProbe allPerf = new PerfProbe();
    private final PerfProbe playPerf = new PerfProbe();

    private int nonFiniteRuntimeFrames;
    private int checkedSamples;
    private long checkedDisplayCoords;
    private String t0First10Coords = "";
    private String t0First10Detail = "";
    private boolean staticChecksPass;
    private boolean boundaryMinus2Pass;
    private boolean boundaryPlaceholderSkipPass;
    private boolean boundaryNullAttachmentPass;
    private boolean boundaryLastZeroMsPass;

    private boolean key1Pass, key2Pass, key3Pass, spacePass;

    // 自动序列状态
    private int autoStage = -1;
    private float stageElapsed;
    private int subStep;
    private float subTimer;
    private float resumeStartTimeMs;
    private boolean resumeAdvancedPass;
    private float freezeTimeMs;
    private int playStageWraps;
    private boolean finished;

    private static final class ShotRequest {
        final File file;
        final boolean inspectAlpha;
        int framesLeft;
        ShotRequest(File file, boolean inspectAlpha, int framesLeft) {
            this.file = file; this.inspectAlpha = inspectAlpha; this.framesLeft = framesLeft;
        }
    }

    private ShotRequest activeShot;
    private String lastCompletedShot = "";
    private static final class Matrix4Holder {
        com.badlogic.gdx.math.Matrix4 value = new com.badlogic.gdx.math.Matrix4();
    }

    public SkAnimScreen(long t0, Path autoDir, int skStep) {
        this.t0 = t0;
        this.autoDir = autoDir;
        this.skStep = skStep;
    }

    private static String jsonPath() {
        return System.getProperty("sk.json", "/workspace/sk_b1.json");
    }

    private static String pngPath() {
        return System.getProperty("sk.png",
                "/workspace/assets/web/animate/fuqinyizhou/SF_fuqin_kaishi.png");
    }

    @Override
    public void create() {
        double l0 = System.nanoTime() / 1e6;
        texture = new Texture(Gdx.files.absolute(pngPath()));
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        animator = new SkAnimator(new File(jsonPath()), texture.getWidth(), texture.getHeight());
        regions = new TextureRegion[animator.subTextureCount()];
        for (int i = 0; i < regions.length; i++) {
            SkAnimator.SubTexture st = animator.subTexture(i);
            regions[i] = new TextureRegion(texture,
                    Math.round(st.x), Math.round(st.y), Math.round(st.w), Math.round(st.h));
        }

        // 合并包围盒：取三个动画多个代表时刻所有活动可绘制 display 的并集（忽略 alpha，避免 t=0 透明帧导致包围盒退化）
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        float[][] samples = {
                {0, 250, 500, 750}, {0, 1000, 2000, 3000}, {0, 250, 500, 750}
        };
        List<String> names = animator.animationNames();
        for (int a = 0; a < names.size(); a++) {
            float[] b = animator.mergedBounds(names.get(a), samples[a], true);
            minX = Math.min(minX, b[0]); minY = Math.min(minY, b[1]);
            maxX = Math.max(maxX, b[2]); maxY = Math.max(maxY, b[3]);
        }
        float bw = maxX - minX, bh = maxY - minY;
        worldWidth = Math.max(50f, bw * 1.10f);   // 整体留 10% 余量
        worldHeight = Math.max(50f, bh * 1.10f);
        centerX = (minX + maxX) * 0.5f;
        centerY = (minY + maxY) * 0.5f;

        camera = new OrthographicCamera();
        viewport = new FitViewport(worldWidth, worldHeight, camera);
        applyCamera();

        batch = new SpriteBatch();
        font = new BitmapFont();
        font.setColor(Color.WHITE);

        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                return handleKey(keycode);
            }
        });

        runStaticChecks();
        loadMs = System.nanoTime() / 1e6 - l0;

        System.out.printf(Locale.ROOT,
                "[B2-LOAD] json=%s png=%dx%d bones=%d slots=%d skins=%d displays=%d subTextures=%d regions=%d loadMs=%.1f%n",
                jsonPath(), texture.getWidth(), texture.getHeight(), animator.boneCount(), animator.slotCount(),
                1, animator.displayCount(), animator.subTextureCount(), regions.length, loadMs);
        System.out.printf(Locale.ROOT,
                "[B2-VIEWPORT] unionBounds=(%.2f,%.2f)-(%.2f,%.2f) center=(%.2f,%.2f) world=%.2fx%.2f%n",
                minX, minY, maxX, maxY, centerX, centerY, worldWidth, worldHeight);

        if (autoDir != null) enterStage(0);
        else {
            currentAnim = "play";
            paused = false;
            timeMs = 0f;
        }
    }

    private void applyCamera() {
        // 吸取 R1 教训：不使用 center=true（会重置相机位置），每次显式设置包围盒中心
        viewport.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), false);
        camera.position.set(centerX, centerY, 0);
        camera.update();
    }

    private void runStaticChecks() {
        SampleResult t0 = animator.sample("play", 0f);
        t0First10Coords = animator.firstTenDisplayCoordsLine(t0);
        StringBuilder detail = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            if (i > 0) detail.append(" | ");
            detail.append(String.format(Locale.ROOT, "%s:(%.3f,%.3f)", animator.displayLabel(i),
                    t0.allDisplayX[i], t0.allDisplayY[i]));
        }
        t0First10Detail = detail.toString();
        System.out.println("[B2-T0-FIRST10] " + t0First10Detail);
        System.out.println("[B2-T0-FIRST10-COMPACT] " + t0First10Coords);

        long nonFinite = 0;
        long samples = 0;
        for (String name : animator.animationNames()) {
            float dur = animator.durationMs(name);
            // 每 1ms 稠密采样 + 边界点（含末帧 0ms 精确时刻与超出时长输入）
            List<Float> times = new ArrayList<>();
            for (float t = 0f; t <= dur; t += 1f) times.add(t);
            float[] extra = {0f, dur - 0.001f, dur, dur + 50f, -10f, dur * 0.3333f};
            for (float t : extra) times.add(t);
            for (float t : times) {
                SampleResult r = animator.sample(name, t);
                samples++;
                for (int i = 0; i < r.allDisplayX.length; i++) {
                    if (!Float.isFinite(r.allDisplayX[i]) || !Float.isFinite(r.allDisplayY[i])) nonFinite++;
                    if (!r.allDisplayWorld[i].isFinite()) nonFinite++;
                }
            }
        }
        checkedSamples = (int) samples;
        checkedDisplayCoords = samples * (long) animator.displayCount();
        nonFiniteRuntimeFrames = (int) nonFinite;

        // 边界 1：-2 沿用上一附件（lg_huo 在 play@0 与 play@500 控制值均为 -2，应保持默认 anniu/lg_huo_00）
        SampleResult p0 = animator.sample("play", 0f);
        SampleResult p500 = animator.sample("play", 500f);
        int lgSlot = -1, glowSlot = -1, quanSlot = -1, di2Slot = -1;
        for (int i = 0; i < animator.slotCount(); i++) {
            String n = animator.slot(i).name;
            if (n.equals("lg_huo")) lgSlot = i;
            if (n.equals("glow_6_bl_add")) glowSlot = i;
            if (n.equals("quan3_00_bl_add")) quanSlot = i;
            if (n.equals("di2_bl_add")) di2Slot = i;
        }
        // lg_huo 在 play[0,1000) 全为 -2 控制链，沿用初始 anniu/lg_huo_00；
        // quan3_00_bl_add 在 play 全轨 -2，沿用初始 quan3_00；
        // di2_bl_add 在 play2[0,4000) 前导 -2，保持初始 displayIndex=-1 隐藏（不被 -2 错误切出附件）。
        boundaryMinus2Pass = lgSlot >= 0 && quanSlot >= 0 && di2Slot >= 0;
        for (float t : new float[]{0f, 250f, 500f, 999f}) {
            SampleResult r = animator.sample("play", t);
            boundaryMinus2Pass = boundaryMinus2Pass
                    && "anniu/lg_huo_00".equals(animator.activeAttachmentName(lgSlot, r))
                    && "quan3_00".equals(animator.activeAttachmentName(quanSlot, r));
        }
        for (float t : new float[]{0f, 1000f, 2000f, 3999f}) {
            SampleResult r = animator.sample("play2", t);
            boundaryMinus2Pass = boundaryMinus2Pass && r.activeDisplay[di2Slot] == -1;
        }

        // 边界 2：subTextureIndex=-1 且宽高 0 的占位 Display 明确跳过且不崩
        SkAnimator.DisplayDef placeholder = animator.findDisplay("lg_huo", "anniu/lg_huo_0");
        boundaryPlaceholderSkipPass = placeholder != null
                && placeholder.subTextureIndex < 0
                && !animator.isDrawable(animator.slot(lgSlot), placeholder, 1f);
        float[] tmpXY = new float[8], tmpUV = new float[8];

        // 边界 3：控制值 4 -> attachmentNames[4]="null"，按 Laya getDisplayByName 找不到显示项 -> displayIndex=-1 隐藏而不崩
        boundaryNullAttachmentPass = glowSlot >= 0 && p0.activeDisplay[glowSlot] == -1
                && !animator.buildQuad(glowSlot, p0, tmpXY, tmpUV, false);

        // 边界 4：末帧 0ms 防除零（所有动画精确取 durationMs 与 duration+50 均无 NaN/Inf）
        boundaryLastZeroMsPass = true;
        for (String name : animator.animationNames()) {
            float dur = animator.durationMs(name);
            for (float t : new float[]{dur - 0.01f, dur, dur + 50f}) {
                SampleResult r = animator.sample(name, t);
                for (float v : r.allDisplayX) if (!Float.isFinite(v)) boundaryLastZeroMsPass = false;
                for (float v : r.allDisplayY) if (!Float.isFinite(v)) boundaryLastZeroMsPass = false;
            }
        }

        staticChecksPass = nonFinite == 0 && boundaryMinus2Pass
                && boundaryPlaceholderSkipPass && boundaryNullAttachmentPass && boundaryLastZeroMsPass;
        System.out.printf(Locale.ROOT,
                "[B2-NUMERIC] samples=%d displayCoordChecks=%d nonFinite=%d minus2Pass=%b placeholderSkipPass=%b nullAttachHidePass=%b lastZeroMsPass=%b%n",
                samples, checkedDisplayCoords, nonFinite, boundaryMinus2Pass,
                boundaryPlaceholderSkipPass, boundaryNullAttachmentPass, boundaryLastZeroMsPass);
        if (!staticChecksPass) throw new IllegalStateException("B2 静态数值/边界检查未通过");
    }

    private void enterStage(int s) {
        autoStage = s;
        stageElapsed = 0f;
        subStep = 0;
        subTimer = 0f;
        forceInspectAlphaFrame = false;
        if (s == 0) {
            currentAnim = "play"; timeMs = 0f; paused = true;
        } else if (s == 1) {
            allPerf.reset();
            playPerf.reset();
            currentAnim = "play"; timeMs = 0f; prevModTime = 0f; paused = false;
            playStageWraps = 0;
        } else if (s == 2) {
            handleKey(Input.Keys.NUM_2);
        }
        System.out.println("[B2-STAGE] enter stage=" + s);
    }

    private void handleSwitch(String name) {
        currentAnim = name;
        timeMs = 0f;
        prevModTime = 0f;
        paused = false;
    }

    /** 键盘处理统一入口（真实 InputProcessor 与自动按键验收共用同一函数）。 */
    private boolean handleKey(int keycode) {
        switch (keycode) {
            case Input.Keys.SPACE:
                paused = !paused;
                System.out.println("[KEY] Space -> " + (paused ? "暂停" : "继续"));
                return true;
            case Input.Keys.NUM_1:
                handleSwitch("play");
                System.out.println("[KEY] 1 -> play");
                return true;
            case Input.Keys.NUM_2:
                handleSwitch("play2");
                System.out.println("[KEY] 2 -> play2");
                return true;
            case Input.Keys.NUM_3:
                handleSwitch("play3");
                System.out.println("[KEY] 3 -> play3");
                return true;
            case Input.Keys.ESCAPE:
                System.out.println("[KEY] Esc 退出");
                Gdx.app.exit();
                return true;
            default:
                return false;
        }
    }

    private void drawWorld(SampleResult r, boolean ignoreAlpha) {
        batch.setProjectionMatrix(camera.combined);
        batch.setTransformMatrix(new com.badlogic.gdx.math.Matrix4());
        batch.enableBlending();
        batch.begin();
        int drawn = 0;
        int blendMode = 0;
        for (int s = 0; s < animator.slotCount(); s++) {
            float alpha = ignoreAlpha ? 1f : r.slotAlpha[s];
            if (!animator.buildQuad(s, r, quadXY, quadUV, ignoreAlpha)) continue;
            if (alpha < 0.01f) continue;
            int wantBlend = animator.slot(s).blendType == 1 ? 1 : 0;
            if (wantBlend != blendMode) {
                if (wantBlend == 1) batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE);
                else batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                blendMode = wantBlend;
            }
            float packed = Color.toFloatBits(1f, 1f, 1f, alpha);
            for (int i = 0; i < 4; i++) {
                quadVerts[i * 5] = quadXY[i * 2];
                quadVerts[i * 5 + 1] = quadXY[i * 2 + 1];
                quadVerts[i * 5 + 2] = packed;
                quadVerts[i * 5 + 3] = quadUV[i * 2];
                quadVerts[i * 5 + 4] = quadUV[i * 2 + 1];
            }
            batch.draw(texture, quadVerts, 0, 20);
            drawn++;
        }
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        batch.end();
        lastDrawnQuads = drawn;
    }

    private void drawHud(float fpsNow) {
        batch.setProjectionMatrix(hudMatrix.value.setToOrtho2D(0, 0,
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight()));
        batch.begin();
        String durText = String.format(Locale.ROOT, "%.0f", animator.durationMs(currentAnim));
        String line1 = String.format(Locale.ROOT,
                "anim=%s  time=%.1f / %s ms  %s  fps=%.1f", currentAnim, timeMs, durText,
                paused ? "PAUSED" : "PLAYING", fpsNow);
        font.draw(batch, line1, 24, Gdx.graphics.getHeight() - 24);
        font.draw(batch, "[Space] Pause/Resume   [1] play  [2] play2  [3] play3   [Esc] Exit",
                24, Gdx.graphics.getHeight() - 50);
        if (currentAnim.equals("play") && Math.abs(timeMs) < 0.001f && !forceInspectAlphaFrame) {
            font.draw(batch, "play@0ms: source alphas are 0 on all active slots (transparent start frame)",
                    24, 36);
        } else if (forceInspectAlphaFrame) {
            font.draw(batch, "INSPECT ONLY: play@0ms pose/attachment with alpha overridden to 1",
                    24, 36);
        }
        batch.end();
    }

    private void drawAndPresentFrame(float fpsNow) {
        boolean inspect = activeShot != null && activeShot.inspectAlpha;
        forceInspectAlphaFrame = inspect;
        SampleResult r = animator.sample(currentAnim, timeMs);
        for (int i = 0; i < r.allDisplayX.length; i++) {
            if (!Float.isFinite(r.allDisplayX[i]) || !Float.isFinite(r.allDisplayY[i])) nonFiniteRuntimeFrames++;
        }
        drawWorld(r, inspect);
        drawHud(fpsNow);
        forceInspectAlphaFrame = false;
    }

    @Override
    public void render() {
        Gdx.gl.glClearColor(0f, 0f, 0f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        float rawDt = Gdx.graphics.getDeltaTime();
        float dt = Math.min(rawDt, 0.05f);

        if (!paused) {
            float dur = animator.durationMs(currentAnim);
            timeMs += dt * 1000f;
            float mod = timeMs % dur;
            if (timeMs >= dur || mod < prevModTime) {
                totalWraps++;
                if (autoStage == 1) playStageWraps++;
            }
            prevModTime = mod;
            timeMs = mod;
        }

        if (autoDir == null || autoStage >= 1) {
            if (!paused) {
                allPerf.sample(rawDt);
                if (autoStage == 1 && stageElapsed >= 0.4f) playPerf.sample(rawDt);
            }
        }

        double fpsNow = allPerf.frames() > 30 ? allPerf.avgFps() : Gdx.graphics.getFramesPerSecond();
        drawAndPresentFrame((float) fpsNow);

        if (firstFrameMs < 0) {
            firstFrameMs = System.nanoTime() / 1e6 - t0 / 1e6;
            System.out.printf(Locale.ROOT, "[FIRST_FRAME] processToFirstFrameMs=%.1f loadMs=%.1f%n", firstFrameMs, loadMs);
        }

        if (activeShot != null) {
            activeShot.framesLeft--;
            if (activeShot.framesLeft <= 0) {
                Screenshot.save(activeShot.file);
                System.out.printf(Locale.ROOT, "[SHOT] %s anim=%s tMs=%.2f inspectAlpha=%b quads=%d%n",
                        activeShot.file.getName(), currentAnim, timeMs, activeShot.inspectAlpha, lastDrawnQuads);
                lastCompletedShot = activeShot.file.getName();
                activeShot = null;
            }
        }

        if (autoDir != null && !finished) {
            autoTick(Math.max(0f, rawDt));
        }
    }

    private void scheduleShot(String name, boolean inspectAlpha) {
        activeShot = new ShotRequest(new File(autoDir.toFile(), name), inspectAlpha, 4);
        lastCompletedShot = "";
    }

    private void autoTick(float rawDt) {
        stageElapsed += rawDt;

        if (autoStage == 0) {
            if (subStep == 0 && stageElapsed >= 0.8f) {
                scheduleShot("1_play_0ms.png", false);
                subStep = 1;
            } else if (subStep == 1 && activeShot == null && "1_play_0ms.png".equals(lastCompletedShot)) {
                // 额外输出到系统临时目录的诊断图（不入交付目录）：验证 t=0 姿态在 alpha=1 下切图/坐标/层级正确
                activeShot = new ShotRequest(new File(System.getProperty("java.io.tmpdir"),
                        "sk_inspect_play0_alpha1.png"), true, 4);
                lastCompletedShot = "";
                subStep = 2;
            } else if (subStep == 2 && activeShot == null && "sk_inspect_play0_alpha1.png".equals(lastCompletedShot)) {
                if (skStep == 1) finishAndExit();
                else enterStage(1);
            }
        } else if (autoStage == 1) {
            if (subStep == 0 && stageElapsed >= 5.5f) {
                currentAnim = "play"; timeMs = 500f; paused = true;
                scheduleShot("2_play_500ms.png", false);
                subStep = 1;
            } else if (subStep == 1 && activeShot == null && "2_play_500ms.png".equals(lastCompletedShot)) {
                System.out.printf(Locale.ROOT, "[B2-STEP2] play continuous wraps=%d avgFps=%.2f%n",
                        playStageWraps, playPerf.avgFps());
                if (skStep == 2) finishAndExit();
                else enterStage(2);
            }
        } else if (autoStage == 2) {
            if (subStep == 0 && stageElapsed >= 1.2f) {
                handleKey(Input.Keys.NUM_3);
                key3Pass = "play3".equals(currentAnim) && !paused;
                subStep = 1;
            } else if (subStep == 1 && stageElapsed >= 2.4f) {
                handleKey(Input.Keys.NUM_1);
                key1Pass = "play".equals(currentAnim) && !paused;
                subStep = 2;
            } else if (subStep == 2 && stageElapsed >= 3.4f) {
                handleKey(Input.Keys.NUM_2);
                key2Pass = "play2".equals(currentAnim) && !paused;
                subStep = 3;
            } else if (subStep == 3 && stageElapsed >= 4.2f) {
                currentAnim = "play2"; timeMs = 2000f; paused = true;
                scheduleShot("3_play2_2000ms.png", false);
                subStep = 4;
            } else if (subStep == 4 && activeShot == null && "3_play2_2000ms.png".equals(lastCompletedShot)) {
                // 从暂停状态按 Space 恢复
                handleKey(Input.Keys.SPACE);
                resumeStartTimeMs = timeMs;
                subTimer = 0f;
                subStep = 5;
            } else if (subStep == 5) {
                subTimer += rawDt;
                if (subTimer >= 0.35f) {
                    boolean advanced = timeMs > resumeStartTimeMs + 0.5f;
                    handleKey(Input.Keys.SPACE); // 暂停
                    freezeTimeMs = timeMs;
                    resumeAdvancedPass = advanced;
                    subTimer = 0f;
                    subStep = 6;
                }
            } else if (subStep == 6) {
                subTimer += rawDt;
                if (subTimer >= 0.35f) {
                    boolean frozen = Math.abs(timeMs - freezeTimeMs) < 1e-3f;
                    spacePass = resumeAdvancedPass && frozen;
                    System.out.printf(Locale.ROOT, "[INTERACT] keys123Pass=%b/%b/%b spacePauseResumePass=%b%n",
                            key1Pass, key2Pass, key3Pass, spacePass);
                    handleKey(Input.Keys.SPACE); // 恢复连续播放
                    subStep = 7;
                }
            } else if (subStep == 7 && stageElapsed >= 12.0f && allPerf.frames() >= 480) {
                finishAndExit();
            }
        }
    }

    private void finishAndExit() {
        finished = true;
        Map<String, Object> s = allPerf.summary();
        double avgFps = allPerf.avgFps();
        Object p99 = s.get("p99_ms");
        boolean keyOk = skStep == 1 || skStep == 2
                || (key1Pass && key2Pass && key3Pass && spacePass);
        boolean ok = staticChecksPass && nonFiniteRuntimeFrames == 0
                && animator.unsupportedTweens.isEmpty()
                && firstFrameMs > 0 && firstFrameMs < 1000
                && (skStep == 1 || avgFps >= 55.0)
                && keyOk;
        String json = String.format(Locale.ROOT,
                "{\"ok\":%b,\"firstFrameMs\":%.1f,\"loadMs\":%.1f,\"avgFps\":%.2f,\"playFps\":%.2f,"
                        + "\"perfFrames\":%d,\"p99Ms\":%s,\"playStageWraps\":%d,\"nonFinite\":%d,"
                        + "\"staticSamples\":%d,\"staticCoordChecks\":%d,"
                        + "\"minus2Pass\":%b,\"placeholderSkipPass\":%b,\"nullAttachHidePass\":%b,\"lastZeroMsPass\":%b,"
                        + "\"unsupportedTweens\":\"%s\",\"unsupportedCalls\":%d,"
                        + "\"key1\":%b,\"key2\":%b,\"key3\":%b,\"space\":%b,\"skins\":%d,\"subTextures\":%d}",
                ok, firstFrameMs, loadMs, avgFps, playPerf.avgFps(), allPerf.frames(), p99,
                playStageWraps, nonFiniteRuntimeFrames, checkedSamples, checkedDisplayCoords,
                boundaryMinus2Pass, boundaryPlaceholderSkipPass, boundaryNullAttachmentPass, boundaryLastZeroMsPass,
                animator.unsupportedTweens.toString(), animator.unsupportedCalls,
                key1Pass, key2Pass, key3Pass, spacePass, 1, animator.subTextureCount());
        System.out.println("[B2-PERF] " + s);
        System.out.println("[B2-RESULT] " + json);
        // 通过同一 handleKey 真实走 Esc 退出分支，验证 Esc 交互与干净退出
        handleKey(Input.Keys.ESCAPE);
    }

    @Override
    public void resize(int width, int height) {
        if (camera != null) applyCamera();
    }

    @Override public void pause() { }
    @Override public void resume() { }

    @Override
    public void dispose() {
        if (batch != null) batch.dispose();
        if (font != null) font.dispose();
        if (texture != null) texture.dispose();
    }
}
