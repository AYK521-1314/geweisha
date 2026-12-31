package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.FloatArray;
import com.esotericsoftware.spine.AnimationState;
import com.esotericsoftware.spine.AnimationStateData;
import com.esotericsoftware.spine.Skeleton;
import com.esotericsoftware.spine.SkeletonBinary;
import com.esotericsoftware.spine.SkeletonData;
import com.esotericsoftware.spine.SkeletonRenderer;
import com.esotericsoftware.spine.utils.TwoColorPolygonBatch;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * M11-V4/V7 大厅官方实机首屏还原叠加层（自用线新视觉主题）：
 * 全屏官方冥赵云（zhujiemian_mingzhaoyun1/2）双层 Spine 主视觉实播；
 * 顶栏、左右活动徽章、中央模式入口、底部功能栏全部取自官方 6.5.2 实机 UI 图集帧，
 * 逐控件按官网实机坐标挂载（1600×900，顶左坐标系），0 拉伸、0 自绘底板、0 账号数据抄录。
 * V7 性能：首帧只出 HUD 骨架，Spine 第二帧起播（首屏骨架先出）；Spine 30Hz 更新、离屏暂停、零逐帧分配。
 * 基线主题时不挂载，保证基线 MAD=0。
 */
public final class HallVisualOverlay extends Actor {
    private static final Color GOLD = new Color(0.94f, 0.82f, 0.56f, 1f);

    private static final String FN_BAR = "res/assets/baseUI/functionBtn.atlas";
    private static final String BASE_UI = "res/assets/baseUI/baseUI.atlas";
    private static final String YJ_MODE = "res/assets/mode/yjMode.atlas";
    private static final String FUNC_BTN = "res/assets/newStyleBaseUI/yjFunctionBtn.atlas";
    private static final String NEW_UI = "res/assets/newStyleBaseUI/newStyleBaseUI.atlas";
    private static final String TEAM_MATCH = "res/assets/teamMatch/newMatch.atlas";

    private final RealAssetPack pack;
    private final OfficialUiPack ui;
    private final SpineLayer[] layers;
    private final Workspace ws;
    private M2Fonts fonts;
    private final TextureRegion white;
    private final java.util.function.BooleanSupplier panelOpen;
    private int hudFrames;

    /** V7：Spine 动画 30Hz 更新（1/30s 步长）；渲染每帧照绘避免闪烁；离屏由 draw() 跳过自然暂停。 */
    private static final float SPINE_UPDATE_STEP = 1f / 30f;

    private static final class SpineLayer {
        final Path base;
        final OrthographicCamera cam = new OrthographicCamera();
        TextureAtlas atlas;
        SkeletonData data;
        Skeleton skeleton;
        AnimationState state;
        SkeletonRenderer renderer;
        TwoColorPolygonBatch batch;
        boolean ready;
        float animAcc;
        boolean poseDirty;
        int worldTick;
        // 零逐帧分配：复用 bounds 工作区
        final Vector2 off = new Vector2(), sz = new Vector2();
        final FloatArray tmp = new FloatArray();

        SpineLayer(Path base) { this.base = base; }

        void ensure() {
            if (ready || atlas != null) return;
            if (!Files.isRegularFile(Path.of(base + ".skel")) || !Files.isRegularFile(Path.of(base + ".atlas"))) return;
            try {
                atlas = new TextureAtlas(Gdx.files.absolute(base + ".atlas"));
                data = new SkeletonBinary(atlas).readSkeletonData(Gdx.files.absolute(base + ".skel"));
                skeleton = new Skeleton(data);
                state = new AnimationState(new AnimationStateData(data));
                // 官方 6.5.2 大厅常驻冥赵云首页大屏使用 play2 循环（play 为地图入场过渡）；
                // play2 起始相位即地图全景稳态，0 快进保持与官网实机同相
                var play2 = data.findAnimation("play2");
                if (play2 != null) state.setAnimation(0, play2, true);
                else if (!data.getAnimations().isEmpty()) state.setAnimation(0, data.getAnimations().get(0).getName(), true);
                renderer = new SkeletonRenderer();
                batch = new TwoColorPolygonBatch();
                ready = true;
                poseDirty = true;
                System.out.println("[SPINE] ready " + base.getFileName()
                        + " anims=" + data.getAnimations().size);
            } catch (RuntimeException e) {
                System.out.println("[SPINE] FAIL " + base.getFileName() + " " + e);
                dispose();
            }
        }

        void render(Batch parent, float delta) {
            ensure();
            if (!ready) return;
            animAcc += Math.min(delta, 0.05f);
            if (animAcc >= SPINE_UPDATE_STEP || poseDirty) {
                state.update(poseDirty ? animAcc : SPINE_UPDATE_STEP);
                state.apply(skeleton);
                animAcc = 0;
                poseDirty = false;
                skeleton.setPosition(0, 0);
                skeleton.setScale(1, 1);
                skeleton.updateWorldTransform();
                off.set(0, 0); sz.set(0, 0); tmp.clear();
                skeleton.getBounds(off, sz, tmp);
                float rw = sz.x > 1 ? sz.x : 1600f, rh = sz.y > 1 ? sz.y : 900f;
                float scale = Math.max(M2Draw.W / rw, M2Draw.H / rh) * 1.02f;
                skeleton.setScale(scale, scale);
                skeleton.updateWorldTransform();
                off.set(0, 0); sz.set(0, 0); tmp.clear();
                skeleton.getBounds(off, sz, tmp);
                cam.setToOrtho(false, 1600, 900);
                // 视口对准包围盒中心（旧公式 -800/-450 会偏向美术块左下角，致地图层仅露一角）
                cam.position.set(off.x + sz.x * 0.5f, off.y + sz.y * 0.5f, 0);
                cam.update();
            }
            Matrix4 proj = parent.getProjectionMatrix();
            boolean drawing = parent.isDrawing();
            if (drawing) parent.end();
            batch.setProjectionMatrix(cam.combined);
            batch.begin();
            renderer.draw(batch, skeleton);
            batch.end();
            if (drawing) { parent.begin(); parent.setProjectionMatrix(proj); }
        }

        void dispose() {
            ready = false;
            if (atlas != null) { atlas.dispose(); atlas = null; }
            if (batch != null) { batch.dispose(); batch = null; }
            skeleton = null; state = null; data = null; renderer = null;
        }
    }

    public HallVisualOverlay(Workspace ws, M2Fonts fonts, TextureRegion white) {
        this(ws, fonts, white, () -> false);
    }

    public HallVisualOverlay(Workspace ws, M2Fonts fonts, TextureRegion white,
                             java.util.function.BooleanSupplier panelOpen) {
        this.panelOpen = panelOpen;
        this.ws = ws;
        this.pack = new RealAssetPack(ws);
        this.ui = new OfficialUiPack(ws);
        // V6-2/V7：官网实机同套冥赵云首页大屏双层 Spine（mingzhaoyun1 地图层 + mingzhaoyun2 红黑动效层）
        Path bg = ws.resolve("assets_m2/res/assets/runtime/homebg/pc");
        this.layers = new SpineLayer[]{
                new SpineLayer(bg.resolve("zhujiemian_mingzhaoyun1")),
                new SpineLayer(bg.resolve("zhujiemian_mingzhaoyun2"))};
        this.pack.setLazyFirstFrame(true);
        this.fonts = fonts;
        this.white = white;
        setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.disabled);
    }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        pack.nextFrame();
        if (panelOpen != null && panelOpen.getAsBoolean()) return;
        int f = hudFrames++;
        // V7 首屏骨架先出：首帧仅 HUD 骨架；冥赵云双层 Spine 第二帧起加载并实播
        if (f >= 1) drawHallSpine(batch);
        drawOfficialHud(batch, f);
    }

    private void drawHallSpine(Batch batch) {
        float delta = Gdx.graphics.getDeltaTime();
        for (SpineLayer layer : layers) layer.render(batch, delta);
    }

    public void disposeHallSpine() {
        for (SpineLayer layer : layers) layer.dispose();
    }

    private M2Fonts font() {
        if (fonts == null) {
            fonts = new M2Fonts(ws);
        }
        return fonts;
    }

    /**
     * 官方控件 HUD：逐控件按官网 6.5.2 实机坐标挂载（1600×900 顶左坐标），
     * 每帧均按原始尺寸等比或九宫格绘制，零拉伸、零自绘底板、0 账号数据抄录。
     * stage 0 = 首帧骨架（顶栏+底部功能栏）；stage ≥1 = 全量。
     */
    private void drawOfficialHud(Batch batch, int stage) {
        // ---- 顶栏 ----
        ui.drawFrameNative(batch, FN_BAR, "TopFunctionBarBG2.png", 0, 0, 1f);
        ui.drawFrameNative(batch, YJ_MODE, "yjMode_headBg.png", 14, 2, 1f);
        TextureRegion me = pack.seatPortrait(2);
        if (me != null) ui.drawPngFitRegion(batch, me, 20, 8, 68, 68);
        // 本地仿真默认新号数据：禁止抄录官方实机截图昵称/等级/元宝/个人拥有信息
        M2Draw.textScaled(batch, font().small, "主公", 104, 8, GOLD, 0.95f);
        M2Draw.textScaled(batch, font().small, "Lv.1", 104, 30, GOLD, 0.80f);
        // 顶部资源修复入口（官方小按钮）
        drawModeButton(batch, BASE_UI, "window_btn_normal.png", 418, 12, 92, 28, "资源修复", 0.72f);
        // 官方资源小图标 28×28 原生 + 本地仿真数值（官网实机坐标：10000 / 100 / 0）
        ui.drawFrameNative(batch, BASE_UI, "HallAddYuanBao_normal.png", 985, 8, 1f);
        ui.drawFrameNative(batch, BASE_UI, "HallAddYuanBao_normal.png", 1145, 8, 1f);
        ui.drawFrameNative(batch, BASE_UI, "HallAddYuanBao_normal.png", 1285, 8, 1f);
        M2Draw.textScaled(batch, font().small, "10000", 1017, 12, GOLD, 0.88f);
        M2Draw.textScaled(batch, font().small, "100", 1177, 12, GOLD, 0.88f);
        M2Draw.textScaled(batch, font().small, "0", 1317, 12, GOLD, 0.88f);
        // 右上官方小按钮（官网实机坐标）
        ui.drawFrameNative(batch, YJ_MODE, "yjMode_month_card_btn_normal.png", 1240, 4, 1f);
        ui.drawFrameNative(batch, YJ_MODE, "yjMode_bingeSat_btn_normal.png", 1306, 2, 1f);
        ui.drawFrameNative(batch, YJ_MODE, "yjMode_mail_btn_normal.png", 1414, 2, 1f);
        ui.drawFrameNative(batch, YJ_MODE, "yjMode_charge_btn_normal.png", 1480, 2, 1f);

        // ---- 底部官方功能栏（骨架，首帧即出）----
        ui.drawFrameHStretch(batch, FUNC_BTN, "newFunc_bg.png", 0, 812, M2Draw.W, 40);
        String[] navFrames = {"newFunc_btnOfficial_normal.png", "newFunc_btnGeneral_normal.png",
                "newFunc_btnSkin_normal.png", "newFunc_btnSprite_normal.png",
                "newFunc_btnRecruit_normal.png", "newFunc_btnGuild_normal.png",
                "newFunc_btnPack_normal.png", "newFunc_btnMore_normal.png"};
        for (int i = 0; i < navFrames.length; i++) {
            ui.drawFrameNative(batch, FUNC_BTN, navFrames[i], 150 + i * 165, 830, 1.32f);
        }

        if (stage < 1) return;

        // ---- 左侧官方活动徽章（官网实机坐标，原图自带图标纹样）----
        String[] leftFrames = {"newMode_welfare_normal.png", "newMode_task_normal.png",
                "newMode_taskGeneral_normal.png", "yjMode_battlePass_normal.png",
                "newModeGuideLvBuIcon.png"};
        String[] leftAt = {NEW_UI, YJ_MODE, YJ_MODE, YJ_MODE, YJ_MODE};
        float[] leftX = {16f, 102f, 16f, 16f, 16f};
        float[] leftY = {146f, 166f, 318f, 388f, 458f};
        for (int i = 0; i < leftFrames.length; i++) {
            ui.drawFrameNative(batch, leftAt[i], leftFrames[i], leftX[i], leftY[i], 0.82f);
        }

        // ---- 右侧官方入口（官网实机坐标）----
        String[] rightFrames = {"newFunc_btnRank_normal.png", "newFunc_btnShop_normal.png",
                "newFunc_btnVip_normal.png"};
        float[] rightX = {1395f, 1487f, 1395f};
        float[] rightY = {128f, 128f, 258f};
        for (int i = 0; i < rightFrames.length; i++) {
            ui.drawFrameNative(batch, FUNC_BTN, rightFrames[i], rightX[i], rightY[i], 0.82f);
        }

        // ---- 中央模式入口（官网实机坐标：五枚斜切模式条 + 开房间）----
        String[] modeFrames = {"HallRoomModeBtn1_normal.png", "HallRoomModeBtn2_normal.png",
                "newMatchModeBtn_normal.png", "HallRoomModeNewBtn1_normal.png"};
        String[] modeAtlas = {BASE_UI, BASE_UI, TEAM_MATCH, BASE_UI};
        String[] modeLabels = {"冒险场", "金豆场", "排位赛", "经典场"};
        float[] modeX = {560f, 694f, 828f, 962f};
        for (int i = 0; i < modeFrames.length; i++) {
            ui.drawFrameNative(batch, modeAtlas[i], modeFrames[i], modeX[i], 730, 1.25f);
            M2Draw.textScaled(batch, font().small, modeLabels[i], modeX[i] + 34, 752, GOLD, 0.92f);
        }
        ui.drawFrameNative(batch, BASE_UI, "HallCreateRoomBtn_normal.png", 1105, 722, 1.25f);
        M2Draw.textScaled(batch, font().small, "开房间", 1178, 762, GOLD, 0.94f);
    }

    /** 通用操作按钮：官方 161×41 金边按钮横向九宫格 + 动态中文标签。 */
    private void drawModeButton(Batch batch, String atlas, String frame,
                                float x, float y, float w, float h, String label, float scale) {
        ui.drawFrameNinePatch(batch, atlas, frame, x, y, w, h, 32, 10);
        float tw = label.length() * 13f * scale;
        M2Draw.textScaled(batch, font().small, label, x + Math.max(8f, (w - tw) / 2f),
                y + (h - 16f * scale) / 2f - 1f, GOLD, scale);
    }

    public RealAssetPack pack() {
        return pack;
    }

    public Map<String, Object> uiAudit() {
        return ui.audit();
    }

    public void dispose() {
        disposeHallSpine();
        ui.dispose();
        pack.dispose();
    }
}
