package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;

/**
 * 14 个 SgsText 采用 FreeType 动态字形（非位图字体）。
 *
 * <p>理由：hall_layout.json 中 14 个 SgsText 的 text/color/font_size 均为空串/0（文案在运行期由 words.* 写入），
 * 位图字体需要预先知道全部字符；FreeType 可在运行期按 characters 参数只栅格化用到的字形，
 * 且字体文件为随包携带的 Noto Sans CJK 子集，不依赖系统字体。
 */
public final class Fonts {
    public final BitmapFont text24;   // timeTxt：预览 HTML 中 24px
    public final BitmapFont title;   // 占位面板标题
    public final BitmapFont body;    // 占位面板正文
    public final BitmapFont close;   // 关闭钮 "×"
    public final BitmapFont debug;   // 调试标签
    public Fonts(FileHandle fontFile) {
        this(fontFile, null);
    }

    /** V7：字库走磁盘字集缓存（m1_hall/config/m2_font_cache/ft_*），冷启动免重复 FreeType 栅格化。 */
    public Fonts(FileHandle fontFile, com.sgsreplica.core.model.Workspace ws) {
        BitmapFont[] hit = ws == null ? null : loadCache(ws);
        if (hit != null) {
            text24 = hit[0]; title = hit[1]; body = hit[2]; close = hit[3]; debug = hit[4];
            return;
        }
        FreeTypeFontGenerator gen = new FreeTypeFontGenerator(fontFile);
        try {
            text24 = gen.generateFont(param(24, new Color(0, 0, 0, 0.5f)));
            title = gen.generateFont(param(28, null));
            body = gen.generateFont(param(19, null));
            close = gen.generateFont(param(24, null));
            debug = gen.generateFont(param(12, null));
        } finally {
            gen.dispose();
        }
        if (ws != null) saveCache(ws);
    }

    private static final int[] SIZES = {24, 28, 19, 24, 12};

    private static String cacheHash() {
        try {
            String src = java.util.Arrays.toString(SIZES) + com.sgsreplica.game.GameChars.CJK;
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(src.getBytes(java.nio.charset.StandardCharsets.UTF_8))).substring(0, 16);
        } catch (Exception e) {
            return "00";
        }
    }

    private static java.nio.file.Path cacheDir(com.sgsreplica.core.model.Workspace ws) {
        return ws.resolve("m1_hall/config/m2_font_cache/ft_" + cacheHash());
    }

    private BitmapFont[] loadCache(com.sgsreplica.core.model.Workspace ws) {
        try {
            java.nio.file.Path dir = cacheDir(ws);
            if (!java.nio.file.Files.isRegularFile(dir.resolve("meta.txt"))) return null;
            BitmapFont[] out = new BitmapFont[5];
            for (int i = 0; i < 5; i++) {
                out[i] = new BitmapFont(Gdx.files.absolute(dir.resolve("f" + i + ".fnt").toString()));
            }
            String[] ms = java.nio.file.Files.readString(dir.resolve("meta.txt")).split("\\|");
            if (ms.length >= 5) {
                for (int i = 0; i < 5; i++) {
                    String[] ad = ms[i].split(",");
                    out[i].getData().ascent = Float.parseFloat(ad[0]);
                    out[i].getData().descent = Float.parseFloat(ad[1]);
                }
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private void saveCache(com.sgsreplica.core.model.Workspace ws) {
        try {
            java.nio.file.Path dir = cacheDir(ws);
            java.nio.file.Files.createDirectories(dir);
            BitmapFont[] all = {text24, title, body, close, debug};
            StringBuilder meta = new StringBuilder();
            for (int i = 0; i < 5; i++) {
                M2Fonts.saveBmFont(all[i], dir.resolve("f" + i + ".fnt"));
                meta.append(all[i].getData().ascent).append(',').append(all[i].getData().descent).append('|');
            }
            java.nio.file.Files.writeString(dir.resolve("meta.txt"), meta.toString(),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // 缓存写失败不影响运行
        }
    }

    private static FreeTypeFontParameter param(int size, Color shadow) {
        FreeTypeFontParameter p = new FreeTypeFontParameter();
        p.size = size;
        p.characters = FreeTypeFontGenerator.DEFAULT_CHARS + GameChars.CJK;
        if (shadow != null) {
            p.shadowColor = shadow;
            p.shadowOffsetX = 0;
            p.shadowOffsetY = -1; // 预览 HTML：text-shadow:0 1px 2px
        }
        p.magFilter = com.badlogic.gdx.graphics.Texture.TextureFilter.Linear;
        p.minFilter = com.badlogic.gdx.graphics.Texture.TextureFilter.Linear;
        return p;
    }

    public int textureCount() {
        int n = 0;
        for (BitmapFont f : new BitmapFont[]{text24, title, body, close, debug}) {
            n += f.getRegions().size;
        }
        return n;
    }

    public void dispose() {
        for (BitmapFont f : new BitmapFont[]{text24, title, body, close, debug}) {
            f.dispose();
        }
    }
}
