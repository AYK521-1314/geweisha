package com.sgsreplica.game;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.esotericsoftware.spine.Animation;
import com.esotericsoftware.spine.AnimationState;
import com.esotericsoftware.spine.AnimationStateData;
import com.esotericsoftware.spine.Skeleton;
import com.esotericsoftware.spine.SkeletonBinary;
import com.esotericsoftware.spine.SkeletonData;
import com.esotericsoftware.spine.SkeletonRenderer;
import com.esotericsoftware.spine.utils.TwoColorPolygonBatch;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

/** M1.5-A 独立 Spine 测试屏；不加载或修改大厅。 */
public final class AnimTestScreen implements ApplicationListener {
    private final long t0;
    private final Path autoDir;
    private final PerfProbe perf = new PerfProbe();
    private final AtomicInteger loops = new AtomicInteger();
    private TwoColorPolygonBatch spineBatch;
    private TextureAtlas atlas;
    private SkeletonData data;
    private Skeleton skeleton;
    private AnimationState state;
    private SkeletonRenderer renderer;
    private FitViewport viewport;
    private OrthographicCamera camera;
    private boolean paused;
    private boolean perfDone;
    private double firstFrameMs = -1;
    private double loadMs;
    private double startedAt;
    private int frames;
    private float previousTrackTime;
    private int autoStep;
    private float lastFps;

    public AnimTestScreen(long t0, Path autoDir) {
        this.t0 = t0;
        this.autoDir = autoDir;
    }

    @Override
    public void create() {
        double l0 = System.nanoTime() / 1e6;
        atlas = new TextureAtlas(Gdx.files.internal("spine/8105201/daiji.atlas"));
        SkeletonBinary binary = new SkeletonBinary(atlas);
        data = binary.readSkeletonData(Gdx.files.internal("spine/8105201/daiji.skel"));
        skeleton = new Skeleton(data);
        state = new AnimationState(new AnimationStateData(data));
        renderer = new SkeletonRenderer();
        spineBatch = new TwoColorPolygonBatch();
        camera = new OrthographicCamera();
        viewport = new FitViewport(data.getWidth(), data.getHeight(), camera);
        viewport.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
        // 骨架数据自身的原点/边界用于居中，不对 atlas scale:0.33 做补偿。
        camera.position.set(data.getX() + data.getWidth() / 2f,
                data.getY() + data.getHeight() / 2f, 0);
        camera.update();
        state.setAnimation(0, "play", true);
        previousTrackTime = state.getCurrent(0).getTrackTime();
        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override
            public boolean keyDown(int keycode) {
                switch (keycode) {
                    case Input.Keys.SPACE:
                        paused = !paused;
                        System.out.println("[KEY] " + (paused ? "暂停" : "继续"));
                        return true;
                    case Input.Keys.NUM_1:
                        play("play");
                        return true;
                    case Input.Keys.NUM_2:
                        play("play2");
                        return true;
                    case Input.Keys.ESCAPE:
                        System.out.println("[KEY] Esc 退出");
                        Gdx.app.exit();
                        return true;
                    default:
                        return false;
                }
            }
        });
        StringBuilder names = new StringBuilder();
        for (Animation a : data.getAnimations()) {
            if (names.length() > 0) names.append(',');
            names.append(a.getName());
        }
        System.out.printf("[SPINE] runtime=spine-libgdx/4.0.18.1 version=%s bones=%d slots=%d animations=%d (%s)%n",
                data.getVersion(), data.getBones().size, data.getSlots().size, data.getAnimations().size, names);
        for (Animation a : data.getAnimations()) {
            System.out.printf("[ANIM] %s duration=%.1fs%n", a.getName(), a.getDuration());
        }
        for (Texture t : atlas.getTextures()) {
            System.out.printf("[TEXTURE] %dx%d%n", t.getWidth(), t.getHeight());
        }
        loadMs = System.nanoTime() / 1e6 - l0;
        System.out.printf("[VIEWPORT] FitViewport world=%.2fx%.2f data_bounds=(%.2f,%.2f %.2fx%.2f) camera=(%.2f,%.2f) textures=%d%n",
                data.getWidth(), data.getHeight(), data.getX(), data.getY(), data.getWidth(), data.getHeight(),
                camera.position.x, camera.position.y, atlas.getTextures().size);
        startedAt = now();
    }

    private void play(String name) {
        state.setAnimation(0, name, true);
        previousTrackTime = 0;
        paused = false;
        System.out.println("[KEY] 播放 " + name);
    }

    @Override
    public void render() {
        double now = now();
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);
        Gdx.gl.glClearColor(0.055f, 0.063f, 0.086f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        viewport.apply();
        if (!paused) {
            state.update(delta);
            state.apply(skeleton);
            skeleton.updateWorldTransform();
            Animation current = state.getCurrent(0).getAnimation();
            float time = state.getCurrent(0).getTrackTime() % current.getDuration();
            // TrackEntry.trackTime 是跨周期累计值，按动画时长取模后检测回绕。
            if (time < previousTrackTime) loops.incrementAndGet();
            previousTrackTime = time;
        }
        spineBatch.setProjectionMatrix(camera.combined);
        spineBatch.begin();
        renderer.draw(spineBatch, skeleton);
        spineBatch.end();
        frames++;
        if (firstFrameMs < 0) {
            firstFrameMs = System.nanoTime() / 1e6 - t0 / 1e6;
            System.out.printf("[FIRST_FRAME] 进程启动到首帧 %.0f ms（加载 %.0f ms）%n", firstFrameMs, loadMs);
        }
        double elapsed = now - startedAt;
        if (elapsed >= 2 && elapsed < 12 && !perfDone) {
            perf.sample(delta);
            lastFps = (float) perf.avgFps();
        }
        auto(now, elapsed);
        if (elapsed >= 22 && autoDir != null) {
            perfDone = true;
            System.out.println("[PERF] " + perf.summary());
            System.out.printf("[LOOP] wraps=%d frames=%d textures=%d animation=%s trackTime=%.3f%n",
                    loops.get(), frames, atlas.getTextures().size, currentName(), state.getCurrent(0).getTrackTime());
            String json = String.format(java.util.Locale.ROOT,
                    "{\"version\":\"%s\",\"bones\":%d,\"slots\":%d,\"animations\":%d,\"loop_wraps\":%d,"
                    + "\"first_frame_ms\":%.0f,\"fps\":%.2f,\"textures\":%d,\"texture_size\":\"%dx%d\"}%n",
                    data.getVersion(), data.getBones().size, data.getSlots().size, data.getAnimations().size,
                    loops.get(), firstFrameMs, lastFps, atlas.getTextures().size,
                    atlas.getTextures().first().getWidth(), atlas.getTextures().first().getHeight());
            try {
                java.nio.file.Files.createDirectories(autoDir);
                java.nio.file.Files.writeString(autoDir.resolve("perf.json"), json);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            Gdx.app.exit();
        }
    }

    private String currentName() {
        return state.getCurrent(0).getAnimation().getName();
    }

    private void auto(double now, double elapsed) {
        if (autoDir == null || autoStep >= 4) return;
        if (autoStep == 0 && elapsed >= 1) {
            Screenshot.save(autoDir.resolve("1_play_early.png").toFile());
            System.out.println("[SHOT] 1_play_early.png t=" + state.getCurrent(0).getTrackTime());
            autoStep = 1;
        } else if (autoStep == 1 && elapsed >= 4) {
            Screenshot.save(autoDir.resolve("2_play_later.png").toFile());
            System.out.println("[SHOT] 2_play_later.png t=" + state.getCurrent(0).getTrackTime());
            autoStep = 2;
        } else if (autoStep == 2 && elapsed >= 12) {
            play("play2");
            autoStep = 3;
        } else if (autoStep == 3 && elapsed >= 12.5) {
            paused = true;
            Screenshot.save(autoDir.resolve("3_paused_play2.png").toFile());
            System.out.println("[SHOT] 3_paused_play2.png paused animation=" + currentName());
            autoStep = 4;
        }
    }

    private static double now() {
        return System.nanoTime() / 1e9;
    }

    @Override public void resize(int width, int height) {
        viewport.update(width, height, false);
        camera.position.set(data.getX() + data.getWidth() / 2f,
                data.getY() + data.getHeight() / 2f, 0);
        camera.update();
    }
    @Override public void pause() { }
    @Override public void resume() { }
    @Override public void dispose() {
        if (state != null) state.clearTracks();
        if (spineBatch != null) spineBatch.dispose();
        if (atlas != null) atlas.dispose();
    }
}
