package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * M11-V4 官方 UI 资源包绘制器（自用线）：
 * 全部控件按官方图集帧原始比例绘制，提供原生、等比居中、九宫格、横向延展、等比铺满五种模式；
 * 禁止把官方按钮/徽章/头像框直接拉成任意矩形。审计输出 stretchCount 必须恒为 0。
 */
public final class OfficialUiPack {
    private final Path root;
    private final Map<String, Texture> textures = new HashMap<>();
    private final Map<String, TextureRegion> regions = new HashMap<>();
    private final Map<String, Map<String, int[]>> frames = new HashMap<>();
    private final Map<String, String> strings = new HashMap<>();
    private int loaded, missing;
    private int nativeCount, containCount, ninePatchCount, hStretchCount, coverCount, stretchCount;

    public OfficialUiPack(Workspace ws) {
        this.root = ws.resolve("assets_m2/res");
    }

    /** 加载官方 PNG（相对 res/ 路径）。 */
    public TextureRegion png(String rel) {
        String clean = rel.startsWith("res/") ? rel.substring(4) : rel;
        String key = "PNG:" + clean;
        TextureRegion cached = regions.get(key);
        if (cached != null) return cached;
        Path p = root.resolve(clean);
        if (!Files.isRegularFile(p)) { missing++; return null; }
        try {
            Texture t = new Texture(Gdx.files.absolute(p.toString()));
            t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            textures.put(key, t);
            TextureRegion tr = new TextureRegion(t);
            regions.put(key, tr);
            loaded++;
            return tr;
        } catch (RuntimeException e) {
            missing++;
            return null;
        }
    }

    /** 解析 JSON 图集并缓存帧矩形（顶左坐标 x,y,w,h）。 */
    private Map<String, int[]> loadFrames(String atlasRel) {
        Map<String, int[]> cached = frames.get(atlasRel);
        if (cached != null) return cached;
        Map<String, int[]> out = new HashMap<>();
        Path p = root.resolve(atlasRel.startsWith("res/") ? atlasRel.substring(4) : atlasRel);
        if (Files.isRegularFile(p)) {
            try {
                JsonValue rootVal = new JsonReader().parse(Gdx.files.absolute(p.toString()));
                JsonValue fs = rootVal.get("frames");
                if (fs != null) {
                    for (JsonValue entry : fs) {
                        JsonValue f = entry.get("frame");
                        if (f != null) {
                            out.put(entry.name, new int[]{f.getInt("x"), f.getInt("y"),
                                    f.getInt("w"), f.getInt("h")});
                        }
                    }
                }
                JsonValue meta = rootVal.get("meta");
                String img = meta == null ? null : meta.getString("image", null);
                if (img != null) {
                    String imgRel = java.nio.file.Path.of(atlasRel).getParent()
                            .resolve(img).toString().replace('\\', '/');
                    strings.put(atlasRel + "@img", imgRel);
                }
            } catch (RuntimeException ignored) {
                // LayaAir JSON 解析失败：按 Spine 文本图集解析（首行 PNG + region/bounds）
                try {
                    String txt = java.nio.file.Files.readString(p, java.nio.charset.StandardCharsets.UTF_8);
                    String[] lines = txt.split("\\r?\\n");
                    String img = null;
                    for (int i = 0; i < Math.min(lines.length, 3); i++) {
                        String s = lines[i].trim();
                        if (s.matches("(?i).+\\.(png|jpg|webp)$")) { img = s; break; }
                    }
                    if (img != null) {
                        String imgRel = java.nio.file.Path.of(atlasRel).getParent()
                                .resolve(img).toString().replace('\\', '/');
                        strings.put(atlasRel + "@img", imgRel);
                    }
                    String cur = null;
                    for (String raw : lines) {
                        String s = raw.trim();
                        if (s.isEmpty() || s.equals(img)) continue;
                        if (s.startsWith("bounds:")) {
                            if (cur != null) {
                                String[] p2 = s.substring(7).split(",");
                                if (p2.length >= 4) {
                                    out.put(cur, new int[]{Integer.parseInt(p2[0].trim()),
                                            Integer.parseInt(p2[1].trim()), Integer.parseInt(p2[2].trim()),
                                            Integer.parseInt(p2[3].trim())});
                                }
                            }
                            cur = null;
                        } else if (!s.contains(":") && !raw.startsWith(" ") && !raw.startsWith("\t")) {
                            cur = s;
                        }
                    }
                } catch (Exception ignored2) {
                    // 图集不可读
                }
            }
        }
        frames.put(atlasRel, out);
        return out;
    }

    public String atlasImageRel(String atlasRel) {
        loadFrames(atlasRel);
        return strings.get(atlasRel + "@img");
    }

    /** 返回官方图集帧 TextureRegion（atlasRel 相对 res/）。 */
    public TextureRegion frame(String atlasRel, String frameKey) {
        String cacheKey = atlasRel + "#" + frameKey;
        TextureRegion cached = regions.get(cacheKey);
        if (cached != null) return cached;
        Map<String, int[]> fs = loadFrames(atlasRel);
        int[] rect = fs.get(frameKey);
        String imgRel = strings.get(atlasRel + "@img");
        if (rect == null || imgRel == null) { missing++; return null; }
        TextureRegion base = png(imgRel);
        if (base == null) { missing++; return null; }
        int texW = base.getTexture().getWidth(), texH = base.getTexture().getHeight();
        int x = rect[0], y = rect[1], w = rect[2], h = rect[3];
        if (x < 0 || y < 0 || x + w > texW || y + h > texH) { missing++; return null; }
        TextureRegion tr = new TextureRegion(base.getTexture(), x, y, w, h);
        regions.put(cacheKey, tr);
        loaded++;
        return tr;
    }

    public boolean hasFrame(String atlasRel, String frameKey) {
        return loadFrames(atlasRel).containsKey(frameKey) && strings.containsKey(atlasRel + "@img");
    }

    /** 官方帧原始宽高；缺帧返回 {-1,-1}。 */
    public int[] nativeSize(String atlasRel, String frameKey) {
        Map<String, int[]> fs = loadFrames(atlasRel);
        int[] r = fs.get(frameKey);
        return r == null ? new int[]{-1, -1} : new int[]{r[2], r[3]};
    }

    /** 按原始尺寸×scale 绘制（零拉伸，顶左坐标）。 */
    public void drawFrameNative(Batch batch, String atlas, String key,
                                float x, float y, float scale) {
        TextureRegion r = frame(atlas, key);
        if (r == null) return;
        float dw = r.getRegionWidth() * scale, dh = r.getRegionHeight() * scale;
        batch.draw(r, x, M2Draw.H - y - dh, dw, dh);
        nativeCount++;
    }

    /** 在目标框内等比居中绘制（零拉伸，可设最大放大倍数）。 */
    public void drawFrameContain(Batch batch, String atlas, String key,
                                 float x, float y, float boxW, float boxH, float scaleCap) {
        TextureRegion r = frame(atlas, key);
        if (r == null) return;
        float rw = r.getRegionWidth(), rh = r.getRegionHeight();
        if (rw <= 0 || rh <= 0) return;
        float s = Math.min(Math.min(boxW / rw, boxH / rh), scaleCap);
        float dw = rw * s, dh = rh * s;
        batch.draw(r, x + (boxW - dw) / 2f, M2Draw.H - (y + (boxH - dh) / 2f) - dh, dw, dh);
        containCount++;
    }

    /** 九宫格绘制：四角与边按 inset 固定原尺寸，仅中部延展（边角零变形）。 */
    public void drawFrameNinePatch(Batch batch, String atlas, String key,
                                   float x, float y, float w, float h, int insetX, int insetY) {
        TextureRegion r = frame(atlas, key);
        if (r == null) return;
        int rw = r.getRegionWidth(), rh = r.getRegionHeight();
        // 目标小于原帧时先整体等比缩小，再九宫格延展：边角始终等比、绝不拉伸或缩成小图
        float s = (w < rw || h < rh) ? Math.min(w / rw, h / rh) : 1f;
        int ix = Math.max(1, Math.min(insetX, rw / 3));
        int iy = Math.max(1, Math.min(insetY, rh / 3));
        if (w <= 2 * ix * s || h <= 2 * iy * s) {
            drawFrameContain(batch, atlas, key, x, y, w, h, 1f);
            return;
        }
        int[] sx = {r.getRegionX(), r.getRegionX() + ix, r.getRegionX() + rw - ix};
        int[] sw = {ix, rw - 2 * ix, ix};
        int[] sy = {r.getRegionY(), r.getRegionY() + iy, r.getRegionY() + rh - iy};
        int[] sh = {iy, rh - 2 * iy, iy};
        float ex = ix * s, ey = iy * s;
        float[] dx = {x, x + ex, x + w - ex};
        float[] dw = {ex, w - 2 * ex, ex};
        float[] dy = {y, y + ey, y + h - ey};
        float[] dh = {ey, h - 2 * ey, ey};
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                batch.draw(r.getTexture(), dx[col], M2Draw.H - dy[row] - dh[row],
                        dw[col], dh[row], sx[col], sy[row], sw[col], sh[row]);
            }
        }
        ninePatchCount++;
    }

    /** 横向延展条：左右端固定原尺寸，仅中部横向延展，纵向保持原始高度。 */
    public void drawFrameHStretch(Batch batch, String atlas, String key,
                                  float x, float y, float w, int insetX) {
        TextureRegion r = frame(atlas, key);
        if (r == null) return;
        int rw = r.getRegionWidth(), rh = r.getRegionHeight();
        if (w < rw) {
            drawFrameNative(batch, atlas, key, x, y, 1f);
            return;
        }
        int ix = Math.max(1, Math.min(insetX, rw / 3));
        int[] sx = {r.getRegionX(), r.getRegionX() + ix, r.getRegionX() + rw - ix};
        int[] sw = {ix, rw - 2 * ix, ix};
        float[] dx = {x, x + ix, x + w - ix};
        float[] dw = {ix, w - 2 * ix, ix};
        for (int col = 0; col < 3; col++) {
            batch.draw(r.getTexture(), dx[col], M2Draw.H - y - rh, dw[col], rh,
                    sx[col], r.getRegionY(), sw[col], rh);
        }
        hStretchCount++;
    }

    /** 官方 PNG 等比铺满（cover，按短边缩放并居中裁切，绝不拉伸）。 */
    public void drawPngCover(Batch batch, String rel, float x, float y, float w, float h) {
        TextureRegion r = png(rel);
        if (r == null) return;
        float rw = r.getRegionWidth(), rh = r.getRegionHeight();
        if (rw <= 0 || rh <= 0) return;
        float s = Math.max(w / rw, h / rh);
        float dw = rw * s, dh = rh * s;
        batch.draw(r, x + (w - dw) / 2f, M2Draw.H - (y + (h - dh) / 2f) - dh, dw, dh);
        coverCount++;
    }

    /** 已加载 TextureRegion 等比居中（contain）。 */
    public void drawPngFitRegion(Batch batch, TextureRegion r, float x, float y, float w, float h) {
        if (r == null) return;
        float rw = r.getRegionWidth(), rh = r.getRegionHeight();
        if (rw <= 0 || rh <= 0) return;
        float s = Math.min(w / rw, h / rh);
        float dw = rw * s, dh = rh * s;
        batch.draw(r, x + (w - dw) / 2f, M2Draw.H - (y + (h - dh) / 2f) - dh, dw, dh);
        containCount++;
    }

    /** 官方 PNG 等比居中（contain）。 */
    public void drawPngFit(Batch batch, String rel, float x, float y, float w, float h) {
        TextureRegion r = png(rel);
        if (r == null) return;
        float rw = r.getRegionWidth(), rh = r.getRegionHeight();
        if (rw <= 0 || rh <= 0) return;
        float s = Math.min(w / rw, h / rh);
        float dw = rw * s, dh = rh * s;
        batch.draw(r, x + (w - dw) / 2f, M2Draw.H - (y + (h - dh) / 2f) - dh, dw, dh);
        containCount++;
    }

    /** 官方深棕木质窗口底九宫格（1024×567，屋檐与底边等比不变形）。 */
    public void drawPanel(Batch batch, float x, float y, float w, float h) {
        drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "RankWindowBg1.png",
                x, y, w, h, 40, 60);
    }

    /** 官方状态标签底（itemUIBg2 60×61 九宫格）+ 动态文字，零自绘胶囊。 */
    public void drawTag(Batch batch, BitmapFont font, String label,
                        float x, float y, float w, float h, boolean highlight) {
        drawFrameNinePatch(batch, "res/assets/baseUI/baseComp.atlas", "itemUIBg2.png",
                x, y, w, h, 10, 8);
        M2Draw.textScaled(batch, font, label, x + 6, y + (h - 14) / 2f - 2,
                highlight ? new Color(0.72f, 0.20f, 0.05f, 1f) : new Color(0.10f, 0.06f, 0.04f, 1f), 1.0f);
    }

    /** 兼容保留的拉伸绘制：每次调用记入 stretchCount，V4 目标恒为 0。 */
    @Deprecated
    public void drawFrame(Batch batch, String atlasRel, String frameKey,
                          float x, float y, float w, float h) {
        TextureRegion r = frame(atlasRel, frameKey);
        if (r != null) {
            batch.draw(r, x, M2Draw.H - y - h, w, h);
            stretchCount++;
        }
    }

    /** 兼容保留的拉伸 PNG：记入 stretchCount，V4 目标恒为 0。 */
    @Deprecated
    public void drawPngStretch(Batch batch, String rel, float x, float y, float w, float h) {
        TextureRegion r = png(rel);
        if (r != null) {
            batch.draw(r, x, M2Draw.H - y - h, w, h);
            stretchCount++;
        }
    }

    public Map<String, Object> audit() {
        int total = loaded + missing;
        return Map.of("loaded", loaded, "missing", missing,
                "loadSuccessRate", total == 0 ? 1d : (double) loaded / total,
                "atlasCount", frames.size(),
                "nativeCount", nativeCount, "containCount", containCount,
                "ninePatchCount", ninePatchCount, "hStretchCount", hStretchCount,
                "coverCount", coverCount, "stretchCount", stretchCount);
    }

    public void dispose() {
        for (Texture t : textures.values()) t.dispose();
        textures.clear();
        regions.clear();
        frames.clear();
        strings.clear();
    }
}
