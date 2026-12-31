package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * M11-V 真实素材包（自用线）：统一加载官方按需子集（头像/立绘/皮肤/Spine/灵石/音效/UI），
 * 返回真实 TextureRegion，缺资源返回 null 而不画空框占位；所有加载结果可审计。
 */
public final class RealAssetPack {
    public static final String[] SPINE_SKIN_IDS = {
            "700403", "732902", "754902", "8100701", "741702", "7108401"};
    public static final String[] STATIC_SKIN_IDS = {
            "101301", "200102", "400101", "501202", "600701", "700403"};

    /** 官方 SoundApplyType 分类映射（音效路径来自 version.json 按需子集）。 */
    public static final Map<String, String> SOUND_APPLY_TYPES = new LinkedHashMap<>();

    static {
        SOUND_APPLY_TYPES.put("大厅背景", "res/assets/runtime/voice/bgm/dbgHallSound.mp3");
        SOUND_APPLY_TYPES.put("进入大厅", "res/assets/runtime/voice/effect/enter_hall_arena_sound.mp3");
        SOUND_APPLY_TYPES.put("按钮点击", "res/assets/runtime/voice/effect/button_effect_sound.mp3");
        SOUND_APPLY_TYPES.put("翻牌出牌", "res/assets/runtime/voice/effect/characterCardTurnOver.mp3");
        SOUND_APPLY_TYPES.put("抽奖祈福", "res/assets/runtime/voice/effect/drawActivityLuck.mp3");
        SOUND_APPLY_TYPES.put("祈福开奖", "res/assets/runtime/voice/effect/pray_prizeDraw.mp3");
        SOUND_APPLY_TYPES.put("伤害结算", "res/assets/runtime/voice/wenheluanwuEffect/pojun_damage.mp3");
        SOUND_APPLY_TYPES.put("界面轻点", "res/assets/runtime/voice/dbg/dbg_banbom_click.mp3");
    }

    private final Workspace ws;
    private final Path root;
    private final Map<String, Texture> textures = new HashMap<>();
    private final Map<String, TextureRegion> regions = new HashMap<>();
    private final Map<String, String> resourceByGeneral = new HashMap<>();
    private final java.util.Set<String> registered = new java.util.HashSet<>();
    private int frames;
    private boolean lazyFirstFrame;
    private int loadedImages;
    private int missingImages;

    public RealAssetPack(Workspace ws) {
        this.ws = ws;
        this.root = ws.resolve("assets_m2");
        loadGeneralIndex();
        // V7：manifest JSON 正则解析与目录扫描延迟到首次取图（冷启动首帧路径不阻塞）
    }

    private void loadGeneralIndex() {
        Path tsv = ws.resolve("work/m2_data/general_ui.tsv");
        if (!Files.isRegularFile(tsv)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(tsv)) {
                String[] p = line.split("\t");
                if (p.length >= 2 && p[0].trim().matches("\\d+")) {
                    resourceByGeneral.put(p[0].trim(), p[1].trim());
                }
            }
        } catch (Exception ignored) {
            // 目录不可读时按 cid 回退
        }
    }

    /** 本轮按需拉取并 CRC32 校验通过的真实素材白名单（含既有 seat/static 子集）。 */
    private volatile boolean registeredLoaded;
    private void loadRegistered() {
        if (registeredLoaded) return;
        registeredLoaded = true;
        Path mf = ws.resolve("docs/m11_real_asset_manifest.json");
        if (Files.isRegularFile(mf)) {
            try {
                String txt = Files.readString(mf);
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("\"localPath\":\"(assets_m2/[^\"]+)\"").matcher(txt);
                while (m.find()) {
                    registered.add(m.group(1).substring("assets_m2/".length()));
                }
            } catch (Exception ignored) {
                // 台账不可读时按磁盘文件判定
            }
        }
        Path seat = root.resolve("res/assets/runtime/general/seat/static");
        if (Files.isDirectory(seat)) {
            try (java.util.stream.Stream<Path> s = Files.list(seat)) {
                s.filter(x -> x.toString().endsWith(".png")).forEach(x -> registered.add(
                        "res/assets/runtime/general/seat/static/" + x.getFileName()));
            } catch (Exception ignored) {
                // 目录不可读
            }
        }
    }

    public void setLazyFirstFrame(boolean lazy) { this.lazyFirstFrame = lazy; }

    /** 大厅叠加层首帧跳过 PNG 解码以压低首帧耗时；M2 页面即时加载真实头像。 */
    public int frames() { return frames; }

    public void nextFrame() {
        if (frames < 16) {
            frames++;
        }
    }

    /** 加载真实 PNG；不存在返回 null（绝不生成空框占位或文字替代素材）。 */
    public TextureRegion region(String rel) {
        if ((lazyFirstFrame && frames < 2) || rel == null || rel.isEmpty()) {
            return null;
        }
        Texture cached = textures.get(rel);
        if (cached != null) {
            return regions.get(rel);
        }
        Path p = root.resolve(rel);
        if (!Files.isRegularFile(p)) {
            loadRegistered();
            if (registered.contains(rel)) {
                missingImages++;
            }
            return null;
        }
        try {
            Texture t = new Texture(Gdx.files.absolute(p.toString()));
            t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            textures.put(rel, t);
            TextureRegion tr = new TextureRegion(t);
            regions.put(rel, tr);
            loadedImages++;
            return tr;
        } catch (RuntimeException e) {
            missingImages++;
            return null;
        }
    }

    /** 座位头像：按 general_ui 资源号优先，回退 cid。 */
    public TextureRegion seatPortrait(int cid) {
        String res = resourceByGeneral.getOrDefault(String.valueOf(cid), String.valueOf(cid));
        TextureRegion r = region("res/assets/runtime/general/seat/static/" + res + ".png");
        if (r == null) {
            r = region("res/assets/runtime/general/big/static/" + cid + ".png");
        }
        if (r == null) {
            // 709/722 无专属公开资源，改用已交接的真实彩色立绘作灰度占位，禁止 1174201 纯黑剪影
            r = region("res/assets/runtime/general/big/static/501202.png");
        }
        return r;
    }

    /** 是否存在该 cid 的专属已交接真实头像（用于灰度占位判定与报告披露）。 */
    public boolean hasDedicatedPortrait(int cid) {
        String res = resourceByGeneral.getOrDefault(String.valueOf(cid), String.valueOf(cid));
        return Files.isRegularFile(root.resolve("res/assets/runtime/general/seat/static/" + res + ".png"))
                || Files.isRegularFile(root.resolve("res/assets/runtime/general/big/static/" + cid + ".png"));
    }

    /** 6 档真实皮肤静态贴图/立绘。 */
    public TextureRegion skinPortrait(int skinId) {
        TextureRegion r = region("res/assets/runtime/general/big/static/" + skinId + ".png");
        if (r == null) {
            r = region("res/assets/runtime/general/seat/static/" + skinId + ".png");
        }
        return r;
    }

    /** 真实 Spine 4 动态皮肤目录（daiji.skel + daiji.atlas + daiji.png 三件套齐全）。 */
    public Path spineSkinDir(String skinId) {
        Path d = root.resolve("res/assets/runtime/general/big/dynamic/" + skinId);
        if (Files.isRegularFile(d.resolve("daiji.skel"))
                && Files.isRegularFile(d.resolve("daiji.atlas"))
                && Files.isRegularFile(d.resolve("daiji.png"))) {
            return d;
        }
        return null;
    }

    public int animLoadedCount() {
        int n = 0;
        for (String id : SPINE_SKIN_IDS) {
            if (spineSkinDir(id) != null) {
                n++;
            }
        }
        return n;
    }

    /** 动态灵石/水晶贴图（官方 dress/dynamic/avatar 子集）。 */
    public TextureRegion dynamicCrystal() {
        Path dir = root.resolve("res/assets/runtime/dress/dynamic/avatar");
        if (!Files.isDirectory(dir)) {
            return null;
        }
        try (java.util.stream.Stream<Path> s = Files.list(dir)) {
            for (Path p : s.filter(x -> x.toString().endsWith(".png")).sorted().toList()) {
                String rel = "res/assets/runtime/dress/dynamic/avatar/" + p.getFileName();
                TextureRegion r = region(rel);
                if (r != null) {
                    // 官方 902×902 动态灵石实为 6 列×4 行动画序列帧图集：
                    // 整张绘制会把 24 帧缩成密集小图（旧版误判为缺字占位），此处只取首帧，零拉伸。
                    int cols = 6, rows = 4;
                    int cw = r.getRegionWidth() / cols, ch = r.getRegionHeight() / rows;
                    if (cw >= 32 && ch >= 32) {
                        return new TextureRegion(r.getTexture(),
                                r.getRegionX(), r.getRegionY() + r.getRegionHeight() - ch, cw, ch);
                    }
                    return r;
                }
            }
        } catch (Exception ignored) {
            // 目录不可读
        }
        return null;
    }

    /** 官方牌面图集区域（顶左 atlas 坐标转换为 libGDX 底左 TextureRegion）。 */
    public TextureRegion atlasRegion(String rel, int sx, int sy, int sw, int sh, int imgW, int imgH) {
        if (frames < 2) return null;
        String key = rel + "@" + sx + "," + sy + "," + sw + "," + sh;
        TextureRegion cached = regions.get(key);
        if (cached != null) return cached;
        TextureRegion base = region(rel);
        if (base == null) return null;
        TextureRegion tr = new TextureRegion(base.getTexture(), base.getRegionX() + sx,
                base.getRegionY() + sy, sw, sh);
        regions.put(key, tr);
        return tr;
    }

    /** 官方金棕云纹牌面底纹（cardBack.atlas / OfficialRankEmptyCard_3，CRC32 校验通过）。 */
    public TextureRegion cardFaceFrame() {
        return atlasRegion("res/assets/cards/normal/cardBack.png", 136, 191, 135, 190, 407, 381);
    }

    /** 官方朱红云纹牌背（cardBack.atlas / OfficialRankEmptyCard_2）。 */
    public TextureRegion cardBackFrame() {
        return atlasRegion("res/assets/cards/normal/cardBack.png", 272, 0, 135, 190, 407, 381);
    }

    /** 大厅动态 Spine 装饰资源目录。 */
    public Path hallDynamicDir() {
        Path d = root.resolve("res/assets/runtime/homebg/pc");
        if (Files.isRegularFile(d.resolve("SF_zhujiemian_eff_sunrulukang2.skel"))
                && Files.isRegularFile(d.resolve("SF_zhujiemian_eff_sunrulukang2.atlas"))) {
            return d;
        }
        return null;
    }

    public int soundLoadedCount() {
        int n = 0;
        for (String rel : SOUND_APPLY_TYPES.values()) {
            if (Files.isRegularFile(root.resolve(rel))) {
                n++;
            }
        }
        return n;
    }

    public Map<String, Object> audit() {
        Map<String, Object> m = new LinkedHashMap<>();
        int total = loadedImages + missingImages;
        m.put("loadedImages", loadedImages);
        m.put("missingImages", missingImages);
        m.put("imageSuccessRate", total == 0 ? 1d : (double) loadedImages / total);
        m.put("animLoaded", animLoadedCount());
        m.put("animTotal", SPINE_SKIN_IDS.length);
        m.put("soundLoaded", soundLoadedCount());
        m.put("soundTotal", SOUND_APPLY_TYPES.size());
        return m;
    }

    public Map<String, String> soundCatalog() {
        return new TreeMap<>(SOUND_APPLY_TYPES);
    }

    public void dispose() {
        for (Texture t : textures.values()) {
            t.dispose();
        }
        textures.clear();
    }
}
