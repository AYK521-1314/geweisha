package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

/** M11-V4 皮肤格组件：全官方图集帧（DressShowBg 深棕卡片底 + 等比头像 + 官方状态标签）。 */
public final class SkinCardRenderer {
    private static final String COMP = "res/assets/baseUI/baseComp.atlas";

    public static void draw(OfficialUiPack ui, Batch b, TextureRegion white, M2Fonts fonts,
                            M2TextureCache images, SkinCatalog.Skin s,
                            float x, float y, float w, float h, boolean selected) {
        drawWithOwnership(ui, b, white, fonts, images, null, s, x, y, w, h,
                selected, true, "", "本地仿真");
    }

    /** 真实皮肤名/品质/等比缩略图 + M12 拥有态，全部官方控件，零自绘底板与拉伸。 */
    public static void drawWithOwnership(OfficialUiPack ui, Batch b, TextureRegion white, M2Fonts fonts,
                                         M2TextureCache images, RealAssetPack pack, SkinCatalog.Skin s,
                                         float x, float y, float w, float h,
                                         boolean selected, boolean owned, String acquireText, String simTag) {
        ui.drawFrameNinePatch(b, "res/assets/baseUI/baseUI.atlas", "DressShowBg.png", x, y, w, h, 12, 16);
        if (selected) M2Draw.border(b, white, x, y, w, h, M2Draw.GOLD, 2.4f);
        String res = s != null ? s.resource : "0";
        TextureRegion r = null;
        if (pack != null) {
            if (res.matches("\\d+")) r = pack.skinPortrait(Integer.parseInt(res));
            if (r == null) r = pack.seatPortrait(s != null ? s.baseGenId : 0);
        }
        if (r == null) {
            for (String dir : new String[]{"seat/static", "window", "big/static", "head"}) {
                String k = "res/assets/runtime/general/" + dir + "/" + res + ".png";
                if (images.exists(k)) { r = images.region(k); break; }
            }
        }
        float imageTop = y + 36f, imageH = h - 76f;
        ui.drawFrameNinePatch(b, COMP, "itemUIBg2.png", x + 6, imageTop, w - 12, imageH, 10, 10);
        if (r != null) {
            ui.drawPngFitRegion(b, r, x + 8, imageTop + 2, w - 16, imageH - 4);
            if (!owned) {
                b.setColor(0.38f, 0.39f, 0.42f, 0.56f);
                b.draw(white, x + 8, M2Draw.H - (imageTop + 2) - (imageH - 4), w - 16, imageH - 4);
                b.setColor(Color.WHITE);
            }
        } else {
            ui.drawFrameNative(b, COMP, "GeneralGradeFrame1.png",
                    x + w / 2f - 18f, imageTop + imageH / 2f - 18f, 36f / 42f);
        }
        if (s == null) return;
        ui.drawTag(b, fonts.small, SkinCatalog.gradeName(s.grade), x + 8, y + 6, 58, 24, true);
        String realName = (s.fullName == null || s.fullName.isEmpty()) ? s.name : s.fullName.replace('*', '·');
        M2Draw.textScaled(b, fonts.body, realName.length() > 12 ? realName.substring(0, 12) : realName,
                x + 72, y + 10, owned ? M2Draw.TEXT : M2Draw.MUTED, 0.92f);
        if (s.hasUpgrade || s.isRelation) {
            ui.drawTag(b, fonts.small, s.isRelation ? "动态关联" : "可动态",
                    x + w - 76, y + h - 48, 68, 20, false);
        }
        if (owned) {
            ui.drawTag(b, fonts.small, "已拥有", x + 8, y + h - 44, 66, 20, true);
            M2Draw.textScaled(b, fonts.small, simTag, x + 82, y + h - 42, M2Draw.GOLD, 0.86f);
        } else {
            ui.drawTag(b, fonts.small, "未拥有", x + 8, y + h - 44, 62, 20, false);
            M2Draw.textScaled(b, fonts.small, acquireText == null || acquireText.isEmpty()
                    ? "招募令 / 祈福" : acquireText, x + 76, y + h - 42, M2Draw.GOLD, 0.82f);
        }
        M2Draw.textScaled(b, fonts.small, "Item " + s.itemId, x + 8, y + h - 20, M2Draw.MUTED, 0.78f);
    }
}
