package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.model.Workspace;

/** M12/M11/M13 页面基类：基类 M2Fonts 保持轻量，页面文案使用零缺字按需字集 PlayableFonts。 */
public abstract class BasePlayablePage extends M2Page {
    protected final PlayableFonts pfonts;

    protected BasePlayablePage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                           M2PageHost host) {
        super(ws, fonts, white, images, host);
        this.pfonts = new PlayableFonts(ws);
    }

    protected void pbtn(Batch b, String id, String label, float x, float y, float w, float h,
                        boolean active, boolean enabled) {
        // V5：按钮底框全部走官方九宫格，删除自绘矩形与描边，零拉伸
        String frame = !enabled ? "window_cancel_btn_normal.png"
                : active ? "window_btn_over.png" : "window_btn_normal.png";
        ui.drawFrameNinePatch(b, "res/assets/baseUI/baseUI.atlas", frame, x, y, w, h, 32, 10);
        float tw = label.length() * 20f;
        M2Draw.textScaled(b, pfonts.body, label, x + Math.max(8, (w - tw) * 0.5f),
                y + (h - 22) / 2f - 1, enabled ? (active ? M2Draw.GOLD : M2Draw.TEXT) : M2Draw.MUTED, 1f);
        buttons.add(new Btn(id, label, x, y, w, h, enabled, active));
    }

    protected void pheader(Batch b, String title, String subtitle) {
        M2Draw.rect(b, white, 0, 0, W, H, M2Draw.BG);
        ui.drawFrameNative(b, "res/assets/baseUI/functionBtn.atlas", "TopFunctionBarBG2.png", 0, 0, 1f);
        M2Draw.text(b, pfonts.title, title, 36, 20, M2Draw.GOLD);
        float tw = 0;
        for (char c : title.toCharArray()) {
            tw += c < 128 ? 17 : 31;
        }
        M2Draw.text(b, pfonts.body, subtitle, Math.max(250, 36 + tw + 28), 34, M2Draw.MUTED);
        pbtn(b, "__close", "关闭 ESC", 1420, 22, 140, 42, false, true);
        ui.drawFrameNative(b, "res/assets/newStyleBaseUI/newStyleWindowCommon.atlas",
                "newStyleWindowCommonCloseBtnNormal.png", 1554, 18, 1f);
        M2Draw.text(b, pfonts.small, "M2 离线复刻 · 服务端协议项仅本地模拟 · " + status,
                36, 868, M2Draw.MUTED);
    }

}
