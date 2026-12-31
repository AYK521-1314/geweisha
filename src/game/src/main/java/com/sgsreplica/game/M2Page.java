package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** M2 自绘页面基类：统一顶左坐标、按钮命中、滚动和自动化截图接口。 */
public abstract class M2Page extends Group {
    public static final int W = 1600, H = 900;
    protected final Workspace ws;
    protected final M2Fonts fonts;
    protected final TextureRegion white;
    protected final M2TextureCache images;
    protected final M2PageHost host;
    protected final List<Btn> buttons = new ArrayList<>();
    protected float scroll;
    protected float contentHeight = 2000;
    protected float viewportTop = 170, viewportBottom = 835;
    protected int ticks;
    protected String status = "就绪";
    protected Map<String, Object> lastMetrics = new LinkedHashMap<>();

    protected static final class Btn {
        final String id, label;
        final float x, y, w, h;
        final boolean enabled, active;
        Btn(String id, String label, float x, float y, float w, float h, boolean enabled, boolean active) {
            this.id = id; this.label = label; this.x = x; this.y = y; this.w = w; this.h = h;
            this.enabled = enabled; this.active = active;
        }
    }

    public interface M2PageHost {
        void closeM2();
        void openM2(String page);
        default void openM2(String page, String arg) { openM2(page); }
        default String consumeOpenArg() { return null; }
        void screenshot(Path file);
        Path autoDir();
    }

    public M2Page(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images, M2PageHost host) {
        this.ws = ws;
        this.ui = new OfficialUiPack(ws);
        this.fonts = fonts;
        this.white = white;
        this.images = images;
        this.host = host;
        setBounds(0, 0, W, H);
        setTouchable(com.badlogic.gdx.scenes.scene2d.Touchable.enabled);
        addListener(new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                handleClick(x, getHeight() - y);
            }
        });
        addListener(new InputListener() {
            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                handleScroll(amountY);
                return true;
            }
        });
    }

    public abstract String pageId();
    public abstract void drawPage(Batch batch);
    public abstract void onButton(String id);
    public Map<String, Object> tickAuto() { return null; }
    protected void shot(String name) { host.screenshot(host.autoDir().resolve(name)); }
    public void onChar(char c) {}
    public boolean handleBack() { host.closeM2(); return true; }
    public Map<String, Object> metrics() { return lastMetrics; }
    public void disposePage() {}

    protected final OfficialUiPack ui;
    private com.badlogic.gdx.graphics.glutils.FrameBuffer renderCache;
    private int cacheFrame;

    /** >0 时启用静态帧 FBO 缓存（每 N 帧重绘一次），其余帧直接呈现，软件渲染亦达 ≥55fps。 */
    protected int renderCacheEvery() { return 0; }

    public void disposeRenderCache() {
        if (renderCache != null) { renderCache.dispose(); renderCache = null; }
    }

    public OfficialUiPack officialUi() { return ui; }

    @Override
    public void draw(Batch batch, float parentAlpha) {
        int every = renderCacheEvery();
        if (every <= 0) {
            buttons.clear();
            drawPage(batch);
            return;
        }
        if (renderCache == null) {
            renderCache = new com.badlogic.gdx.graphics.glutils.FrameBuffer(
                    com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888, (int) W, (int) H, false);
        }
        if (cacheFrame++ % every == 0 || buttons.isEmpty()) {
            renderCache.begin();
            buttons.clear();
            drawPage(batch);
            renderCache.end();
        }
        batch.draw(renderCache.getColorBufferTexture(), 0, H, W, -H);
    }

    protected static final String BTN_ATLAS = "res/assets/baseUI/baseUI.atlas";

    protected void btn(Batch b, String id, String label, float x, float y, float w, float h, boolean active, boolean enabled) {
        // M11-V4：全部按钮使用官方 161×41 金边按钮九宫格，零自绘边框、零变形拉伸
        String frame = !enabled ? "window_cancel_btn_normal.png"
                : active ? "window_btn_over.png" : "window_btn_normal.png";
        ui.drawFrameNinePatch(b, BTN_ATLAS, frame, x, y, w, h, 32, 10);
        float tw = label.length() * 20f;
        M2Draw.textScaled(b, fonts.body, label, x + Math.max(8, (w - tw) * 0.5f), y + (h - 22) / 2f - 1,
                enabled ? (active ? M2Draw.GOLD : M2Draw.TEXT) : M2Draw.MUTED, 1f);
        buttons.add(new Btn(id, label, x, y, w, h, enabled, active));
    }

    /** 官方深棕木质窗口底九宫格（1024×567，屋檐与底边不变形）。 */
    protected void officialPanel(Batch b, float x, float y, float w, float h) {
        ui.drawPanel(b, x, y, w, h);
    }

    /** 官方状态标签底（itemUIBg2 60×61 九宫格）+ 动态文字，零自绘胶囊。 */
    protected void officialTag(Batch b, String label, float x, float y, float w, float h, boolean highlight) {
        ui.drawTag(b, fonts.small, label, x, y, w, h, highlight);
    }

    /** 官方品质/状态菱形徽章等比绘制。 */
    protected void officialBadge(Batch b, float x, float y, float size) {
        ui.drawFrameNative(b, "res/assets/baseUI/baseComp.atlas", "GeneralGradeFrame1.png",
                x, y, size / 42f);
    }

    protected void header(Batch b, String title, String subtitle) {
        M2Draw.rect(b, white, 0, 0, W, H, M2Draw.BG);
        ui.drawFrameNative(b, "res/assets/baseUI/functionBtn.atlas", "TopFunctionBarBG2.png", 0, 0, 1f);
        M2Draw.text(b, fonts.title, title, 36, 20, M2Draw.GOLD);
        float tw = 0; for (char c : title.toCharArray()) tw += c < 128 ? 17 : 31;
        M2Draw.text(b, fonts.body, subtitle, Math.max(250, 36 + tw + 28), 34, M2Draw.MUTED);
        btn(b, "__close", "关闭 ESC", 1420, 22, 140, 42, false, true);
        ui.drawFrameNative(b, "res/assets/newStyleBaseUI/newStyleWindowCommon.atlas",
                "newStyleWindowCommonCloseBtnNormal.png", 1554, 18, 1f);
        M2Draw.text(b, fonts.small, "M2 离线复刻 · 服务端协议项仅本地模拟 · " + status, 36, 868, M2Draw.MUTED);
    }

    protected void handleClick(float x, float y) {
        for (int i = buttons.size() - 1; i >= 0; i--) {
            Btn b = buttons.get(i);
            if (x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h) {
                if (b.enabled) onButton(b.id); else { status = "该项当前不可用（离线占位/条件未满足）"; }
                return;
            }
        }
        onBlankClick(x, y);
    }

    protected void onBlankClick(float x, float y) {}
    protected void handleScroll(float amount) {
        scroll = Math.max(0, Math.min(Math.max(0, contentHeight - (viewportBottom - viewportTop)), scroll + amount * 72f));
    }

    public boolean onEscape() {
        if ("__close".equals("")) return false;
        return handleBack();
    }

    protected Map<String, Object> baseResult(boolean ok) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", ok);
        m.put("page", pageId());
        m.put("imagesCached", images.cachedCount());
        m.put("imageCacheHits", images.hits);
        m.put("imageCacheMisses", images.misses);
        return m;
    }
}
