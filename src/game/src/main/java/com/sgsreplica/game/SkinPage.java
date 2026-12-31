package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.esotericsoftware.spine.Animation;
import com.esotericsoftware.spine.AnimationState;
import com.esotericsoftware.spine.AnimationStateData;
import com.esotericsoftware.spine.Skeleton;
import com.esotericsoftware.spine.SkeletonBinary;
import com.esotericsoftware.spine.SkeletonData;
import com.esotericsoftware.spine.SkeletonRenderer;
import com.esotericsoftware.spine.utils.TwoColorPolygonBatch;
import com.sgsreplica.core.model.Workspace;
import com.sgsreplica.core.m12.M12OwnershipState;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** NSGeneralSkinWindow + NSGeneralSkinInfoWindow 离线复刻。 */
public final class SkinPage extends M2Page {
    private static final class ActionItem {
        String label, animName, fileName;
        ActionItem(String l, String a, String f) { label = l; animName = a; fileName = f; }
    }
    private static final class VoiceOption {
        String text, sound, skillPath, mp3Path;
        boolean exists;
    }
    private static final class VoiceGroup {
        String key, text = "";
        List<String> sounds = new ArrayList<>(), paths = new ArrayList<>(), skillPaths = new ArrayList<>();
    }

    private final SkinCatalog skins;
    private final M2Settings settings;
    private final List<SkinCatalog.Skin> pool = new ArrayList<>();
    private final List<SkinCatalog.Skin> filtered = new ArrayList<>();
    private final Map<Integer, Integer> genL1 = new HashMap<>();
    private final Map<String, String> l1Names = new HashMap<>();
    private final Map<Integer, List<String[]>> awakeMap = new HashMap<>();
    private final Map<Integer, List<String[]>> colorMap = new HashMap<>();
    private JsonValue spineIndexRoot;

    private int ownMode = -1; // -1 全部，0 未拥有，1 已拥有
    private boolean dynOnly, newOnly;
    private int qualityMode = 0; // 0全部 5传说 4史诗 6限定 7可升级动态
    private int l1Filter = 0;
    private String search = "", statusSearchHint = "搜索皮肤名/Searchkey（点击输入）";
    private boolean searchFocus;
    private int page = 0;
    private int qualityScroll;
    private boolean diagOpen;
    private final M12OwnershipState ownership;

    private SkinCatalog.Skin selected;
    private boolean useDynamic;
    private int awakeIdx = -1, colorIdx = -1, actionIdx = 0;
    private int playingVoice = -1;
    private boolean wearVerified;
    private int wearCount, voiceVerifyCount;
    private String dynamicModeNote = "";
    private Map<String, String> beforePaths;

    // Spine 动态预览（独立 TwoColorPolygonBatch，网格/版本异常按红线捕获降级）
    private TwoColorPolygonBatch spineBatch;
    private TextureAtlas spineAtlas;
    private Skeleton skeleton;
    private AnimationState spineState;
    private SkeletonData spineData;
    private final SkeletonRenderer spineRenderer = new SkeletonRenderer();
    private final OrthographicCamera spineCam = new OrthographicCamera();
    private String spineLoadedKey = "", spineAnimation = "-", spineError = "";
    private final RealAssetPack pack;
    private boolean skipDrawAnim;
    private boolean spineReady;
    private String spineVersion = "-";
    private int spineBones, spineSlots, spineAnims;

    private final List<String> screenshots = new ArrayList<>();

    public SkinPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images, M2PageHost host) {
        super(ws, fonts, white, images, host);
        this.pack = new RealAssetPack(ws);
        this.ownership = MatchSetupView.defaultOwnership();
        skins = new SkinCatalog(ws);
        settings = new M2Settings(ws.resolve("m1_hall/config/user_settings.properties"));
        loadAux();
        for (SkinCatalog.Skin s : skins.list) if (!s.isRelation && !s.isLimit) pool.add(s);
        refresh();
        applyOpenArg(host.consumeOpenArg());
        System.out.println("[M2-SKIN] itemRows=" + skins.list.size() + " staticPool=" + pool.size());
    }

    private final Map<String, Object> openArgInfo = new LinkedHashMap<>();

    public int selectedItemId() { return selected != null ? selected.itemId : 0; }

    private static boolean belongsTo(SkinCatalog.Skin s, int gid) {
        if (s.baseGenId == gid) return true;
        for (int g : s.genIds) if (g == gid) return true;
        return false;
    }

    public boolean selectedHasGeneral(int gid) { return selected != null && belongsTo(selected, gid); }

    /** M2.5：支持从收藏册("item:<itemId>")或图鉴("gen:<genId>")精确跳转打开对应皮肤详情。 */
    public boolean applyOpenArg(String arg) {
        if (arg == null || arg.isBlank()) return false;
        SkinCatalog.Skin target = null;
        try {
            if (arg.startsWith("item:")) target = skins.byItemId.get(Integer.parseInt(arg.substring(5)));
            else if (arg.startsWith("gen:")) {
                int gid = Integer.parseInt(arg.substring(4));
                for (SkinCatalog.Skin s : pool) if (s.grade == 1 && belongsTo(s, gid)) { target = s; break; }
                if (target == null) for (SkinCatalog.Skin s : pool) if (belongsTo(s, gid)) { target = s; break; }
                if (target == null) for (SkinCatalog.Skin s : skins.list) if (belongsTo(s, gid)) { target = s; break; }
            }
        } catch (NumberFormatException ignored) {}
        openArgInfo.clear();
        if (target != null) {
            openSkin(target);
            openArgInfo.put("arg", arg); openArgInfo.put("resolvedItemId", target.itemId);
            openArgInfo.put("skinId", target.skinId); openArgInfo.put("baseGenId", target.baseGenId); openArgInfo.put("name", target.name);
            System.out.println("[M2-SKIN] openArg " + arg + " -> item " + target.itemId);
            return true;
        }
        openArgInfo.put("arg", arg); openArgInfo.put("resolvedItemId", 0);
        return false;
    }

    private void loadAux() {
        try {
            try (BufferedReader br = Files.newBufferedReader(ws.resolve("work/m2_data/general_catalog.tsv"), StandardCharsets.UTF_8)) {
                String l = br.readLine();
                while ((l = br.readLine()) != null) {
                    String[] r = l.split("\t", -1);
                    int gid = Integer.parseInt(r[0]);
                    int l1 = 0;
                    try { l1 = Integer.parseInt(r[17].split("\\|")[0]); } catch (Exception ignored) {}
                    genL1.put(gid, l1);
                }
            }
            try (BufferedReader br = Files.newBufferedReader(ws.resolve("work/m2_data/lamp_l1_ui.tsv"), StandardCharsets.UTF_8)) {
                String l = br.readLine();
                while ((l = br.readLine()) != null) { String[] r = l.split("\t", -1); l1Names.put(r[0], r[1]); }
            }
            JsonValue forms = new JsonReader().parse(Gdx.files.absolute(ws.resolve("work/m2_data/skin_forms_ui.json").toString()));
            for (JsonValue e : forms) {
                int sid = Integer.parseInt(e.name);
                List<String[]> aw = new ArrayList<>();
                for (JsonValue a : e.get("awake")) aw.add(new String[]{String.valueOf(a.getInt(0)), a.getString(1)});
                awakeMap.put(sid, aw);
                List<String[]> co = new ArrayList<>();
                for (JsonValue c : e.get("colorful")) co.add(new String[]{String.valueOf(c.getInt(0)), c.getString(1), String.valueOf(c.getInt(2))});
                colorMap.put(sid, co);
            }
            spineIndexRoot = new JsonReader().parse(Gdx.files.absolute(ws.resolve("work/m2_data/skin_spine_index.json").toString()));
        } catch (Exception e) {
            System.out.println("[M2-SKIN] aux load partial: " + e);
        }
    }

    private SkinCatalog.Skin dynamicTarget(SkinCatalog.Skin s) {
        if (s == null) return null;
        if (s.isRelation) return s;
        return s.relationItemId > 0 ? skins.byItemId.get(s.relationItemId) : null;
    }

    private String dynDirResource(SkinCatalog.Skin s) {
        SkinCatalog.Skin t = dynamicTarget(s);
        return t != null ? t.resource : (s == null ? "0" : s.resource);
    }

    private List<String[]> awakeList(SkinCatalog.Skin s) { return s == null ? List.of() : awakeMap.getOrDefault(s.skinId, List.of()); }
    private List<String[]> colorList(SkinCatalog.Skin s) { return s == null ? List.of() : colorMap.getOrDefault(s.skinId, List.of()); }

    private String effectiveResource() {
        if (selected == null) return "0";
        if (colorIdx >= 0 && colorIdx < colorList(selected).size()) return colorList(selected).get(colorIdx)[0];
        List<String[]> aw = awakeList(selected);
        if (awakeIdx >= 0 && awakeIdx < aw.size() && !aw.get(awakeIdx)[1].isEmpty()) return aw.get(awakeIdx)[1];
        return useDynamic ? dynDirResource(selected) : selected.resource;
    }

    private String effectiveResource(SkinCatalog.Skin s, boolean dyn, int aIdx, int cIdx) {
        if (cIdx >= 0 && cIdx < colorList(s).size()) return colorList(s).get(cIdx)[0];
        List<String[]> aw = awakeList(s);
        if (aIdx >= 0 && aIdx < aw.size() && !aw.get(aIdx)[1].isEmpty()) return aw.get(aIdx)[1];
        return dyn ? dynDirResource(s) : s.resource;
    }

    private String bestStaticImage(String res) {
        for (String dir : new String[]{"big/static", "window", "seat/static", "head"}) {
            String k = "res/assets/runtime/general/" + dir + "/" + res + ".png";
            if (images.exists(k)) return k;
        }
        return "res/assets/runtime/general/big/static/" + res + ".png";
    }

    /** 动态降级时的真实静态立绘：先按当前生效 resource 找，找不到再回退皮肤本体 selected.resource（避免用动态目录号查静态图导致空框）。 */
    private String resolvedStaticPortrait() {
        if (selected == null) return bestStaticImage("0");
        String eff = effectiveResource();
        for (String dir : new String[]{"big/static", "window", "seat/static", "head"}) {
            String k = "res/assets/runtime/general/" + dir + "/" + eff + ".png";
            if (images.exists(k)) return k;
        }
        return bestStaticImage(selected.resource);
    }

    private Path dynLocalDir() {
        return ws.resolve("assets_m2/res/assets/runtime/general/big/dynamic/" + dynDirResource(selected));
    }

    private int[] dynCounts() {
        int[] c = new int[5]; // sk, skel, atlas, png, json
        Path d = dynLocalDir();
        if (Files.isDirectory(d)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) {
                for (Path p : ds) {
                    String n = p.getFileName().toString();
                    if (n.endsWith(".sk")) c[0]++; else if (n.endsWith(".skel")) c[1]++;
                    else if (n.endsWith(".atlas")) c[2]++; else if (n.endsWith(".png")) c[3]++; else if (n.endsWith(".json")) c[4]++;
                }
            } catch (Exception ignored) {}
        }
        return c;
    }

    private void refresh() {
        filtered.clear();
        String q = search.trim().toLowerCase();
        for (SkinCatalog.Skin s : pool) {
            boolean owned = skins.hasForeverSimulated(s);
            if (ownMode == 0 && owned) continue;
            if (ownMode == 1 && !owned) continue;
            if (dynOnly && !s.hasUpgrade) continue;
            if (newOnly && Math.floorMod(s.itemId, 23) != 0) continue;
            if (qualityMode != 0 && !(qualityMode == 7 ? s.hasUpgrade : s.grade == qualityMode)) continue;
            if (l1Filter > 0) {
                boolean match = false;
                for (int g : s.genIds) if (genL1.getOrDefault(g, 0) == l1Filter) match = true;
                if (!match && genL1.getOrDefault(s.baseGenId, 0) != l1Filter) continue;
            }
            if (!q.isEmpty() && !(s.name.toLowerCase().contains(q) || s.searchkey.toLowerCase().contains(q) || s.fullName.toLowerCase().contains(q))) continue;
            filtered.add(s);
        }
        int pages = Math.max(1, (filtered.size() + 14) / 15);
        page = Math.max(0, Math.min(page, pages - 1));
    }

    @Override protected int renderCacheEvery() { return selected == null ? 6 : 4; }

    @Override public String pageId() { return "skin"; }

    @Override
    public void drawPage(Batch b) {
        // V6-3：场景资源组逐帧裁切绑定驱动
        SceneResourceDriver.get(com.sgsreplica.core.model.Workspace.detect()).drawGroup(b, "NSGeneralSkinWindow", ui);
        pack.nextFrame();
        if (selected != null) { drawDetail(b); return; }
        header(b, "武将皮肤 / 换装", "NSGeneralSkinWindow · 静态本体池 + 动态关联承载 · M12 已拥有集驱动");
        btn(b, "l1:0", "全部皮肤", 36, 106, 150, 40, l1Filter == 0, true);
        int i = 0;
        for (String k : l1Names.keySet()) {
            if (i >= 11) break;
            int id = Integer.parseInt(k);
            btn(b, "l1:" + id, l1Names.get(k), 36, 154 + i * 42, 150, 36, l1Filter == id, true);
            i++;
        }
        btn(b, "own:-1", "全部", 206, 106, 80, 38, ownMode == -1, true);
        btn(b, "own:0", "未拥有", 292, 106, 90, 38, ownMode == 0, true);
        btn(b, "own:1", "已拥有", 388, 106, 90, 38, ownMode == 1, true);
        btn(b, "dynOnly", "动态", 486, 106, 84, 38, dynOnly, true);
        btn(b, "newOnly", "新获得", 576, 106, 90, 38, newOnly, true);
        String[] qn = {"品质:全部", "品质:传说", "品质:史诗", "品质:限定", "品质:可动态"};
        btn(b, "quality", qn[qualityMode == 5 ? 1 : qualityMode == 4 ? 2 : qualityMode == 6 ? 3 : qualityMode == 7 ? 4 : 0], 674, 106, 150, 38, qualityMode != 0, true);
        M2Draw.rect(b, white, 838, 106, 520, 38, M2Draw.PANEL2);
        M2Draw.border(b, white, 838, 106, 520, 38, searchFocus ? M2Draw.GOLD : M2Draw.GOLD_DIM, 1.5f);
        M2Draw.text(b, fonts.body, search.isEmpty() ? statusSearchHint : search, 852, 114, search.isEmpty() ? M2Draw.MUTED : M2Draw.TEXT);

        int pages = Math.max(1, (filtered.size() + 14) / 15);
        M2Draw.text(b, fonts.body, "皮肤图鉴 · 共 " + filtered.size() + " 款 · 第 " + (page + 1) + "/" + pages + " 页（点击卡片进入换装详情）",
                206, 160, M2Draw.GOLD);
        btn(b, "prev", "上一页", 1260, 156, 110, 34, false, page > 0);
        btn(b, "next", "下一页", 1390, 156, 110, 34, false, page < pages - 1);

        int from = page * 15, to = Math.min(filtered.size(), from + 15);
        for (int idx = from; idx < to; idx++) {
            int k = idx - from, col = k % 5, row = k / 5;
            float x = 204 + col * 274, y = 204 + row * 178;
            SkinCatalog.Skin s = filtered.get(idx);
            boolean owned = ownership.owns(s.baseGenId) || java.util.Arrays.stream(s.genIds).anyMatch(ownership::owns);
            String acquire = (s.itemId % 3 == 0) ? "纳贤令 / 招募令"
                    : s.itemId % 3 == 1 ? "祈福 / 锦绣霓裳" : "战令 / 商城兑换";
            SkinCardRenderer.drawWithOwnership(ui, b, white, fonts, images, pack, s, x, y, 262, 168,
                    true, owned, acquire, "本地仿真");
            buttons.add(new Btn("open:" + s.itemId, s.name, x, y, 262, 168, true, false));
        }
        // 6 档真实品质条：上移避开页脚，完整可见且支持左右横向滚动，真实缩略图与皮肤名
        String[] grades = {"普通", "稀有", "史诗", "传说", "限定", "限定动态"};
        ui.drawFrameNinePatch(b, "res/assets/baseUI/functionBtn.atlas", "HallFunctionBarBG.png",
                204, 756, 1180, 88, 40, 20);
        M2Draw.textScaled(b, fonts.small, "品质鉴赏（可横向滚动）", 212, 764, M2Draw.GOLD, 0.86f);
        int maxScroll = 2;
        qualityScroll = Math.max(0, Math.min(maxScroll, qualityScroll));
        float shift = qualityScroll * 42f;
        for (int g = 0; g < RealAssetPack.STATIC_SKIN_IDS.length; g++) {
            int sid = Integer.parseInt(RealAssetPack.STATIC_SKIN_IDS[g]);
            float x = 212 + g * 192 - shift;
            if (x < 204 || x + 182 > 1384) continue;
            String realName = grades[g];
            for (SkinCatalog.Skin sk : skins.list) {
                if (sk.skinId == sid || sk.resource.equals(String.valueOf(sid))) { realName = sk.name; break; }
            }
            ui.drawFrameNinePatch(b, "res/assets/baseUI/baseComp.atlas", "itemUIBg2.png",
                    x, 784, 182, 54, 10, 10);
            TextureRegion tex = pack.skinPortrait(sid);
            if (tex != null) M2Draw.image(b, tex, x + 4, 788, 40, 46);
            else officialBadge(b, x + 10, 796, 32f);
            M2Draw.textScaled(b, fonts.small, grades[g], x + 48, 790, M2Draw.GOLD, 0.84f);
            M2Draw.textScaled(b, fonts.small, realName.length() > 6 ? realName.substring(0, 6) : realName,
                    x + 48, 814, M2Draw.TEXT, 0.80f);
            buttons.add(new Btn("realSkin:" + sid, grades[g], x, 784, 182, 54, true, false));
        }
        btn(b, "qualLeft", "<", 1396, 784, 72, 54, false, qualityScroll > 0);
        btn(b, "qualRight", ">", 1478, 784, 72, 54, false, qualityScroll < maxScroll);
        officialTag(b, "本地仿真", 1400, 758, 148, 22, false);
    }

    private void drawDetail(Batch b) {
        SkinCatalog.Skin s = selected;
        SkinCatalog.Skin dynTarget = dynamicTarget(s);
        String res = effectiveResource();
        String portraitKey = resolvedStaticPortrait();
        int[] dc = dynCounts();
        List<ActionItem> acts = actionsForCurrent();

        header(b, "皮肤详情 · " + s.name, "NSGeneralSkinInfoWindow · 立绘 / 动态骨骼 / 动作 / 语音 / 穿戴");
        btn(b, "back", "返回皮肤列表", 36, 104, 160, 40, false, true);
        btn(b, "wear", wearVerified ? "已设默认（本地）" : "穿戴设默认皮肤", 212, 104, 210, 40, wearVerified, true);
        btn(b, "style", "配音：" + ("0".equals(settings.get("dubbingStyle")) ? "高品质" : "经典"), 438, 104, 160, 40, false, true);
        M2Draw.text(b, fonts.small, "换装与配音风格均为本地仿真配置 · 不接服务端", 616, 114, M2Draw.GOLD);

        // 左：同武将其它皮肤
        officialPanel(b, 24, 156, 266, 680);
        M2Draw.text(b, fonts.body, "同武将皮肤（点击切换）", 40, 170, M2Draw.GOLD);
        List<SkinCatalog.Skin> siblings = new ArrayList<>();
        for (SkinCatalog.Skin x : pool) if (x.baseGenId == s.baseGenId || (s.baseGenId == 0 && x.itemId == s.itemId)) siblings.add(x);
        if (siblings.size() > 10) {
            int si = siblings.indexOf(s);
            int start = Math.max(0, Math.min(si - 2, siblings.size() - 10));
            siblings = siblings.subList(start, start + 10);
        }
        for (int j = 0; j < siblings.size(); j++) {
            SkinCatalog.Skin x = siblings.get(j);
            btn(b, "pick:" + x.itemId, (x.itemId == s.itemId ? "● " : "") + x.name, 36, 210 + j * 56, 240, 44, x.itemId == s.itemId, true);
        }

        // 中：预览区
        M2Draw.rect(b, white, 304, 156, 696, 680, new Color(0.10f, 0.13f, 0.20f, 1f));
        M2Draw.border(b, white, 304, 156, 696, 680, M2Draw.GOLD_DIM, 1.5f);
        btn(b, "toggleDyn", useDynamic ? "动态：开启" : "静态立绘", 320, 168, 150, 36, useDynamic, true);
        btn(b, "awake", "觉醒" + (awakeIdx >= 0 ? "·已选" : ""), 480, 168, 180, 36, awakeIdx >= 0, !awakeList(s).isEmpty());
        btn(b, "color", "炫彩 " + (colorIdx < 0 ? "关闭" : "开启"), 670, 168, 140, 36, colorIdx >= 0, !colorList(s).isEmpty());
        btn(b, "previewPose", "切换动作/立绘预览", 818, 168, 170, 36, false, true);

        float bx = 322, by = 218, bw = 660, bh = 500;
        officialPanel(b, bx, by, bw, bh);
        if (useDynamic && ensureSpineReady()) {
            drawSpinePreview(b, bx, by, bw, bh);
        } else {
            M2Draw.image(b, images.region(portraitKey), bx + 10, by + 6, bw - 20, bh - 12);
        }
        // 预览区底部正式展示条（调试路径与骨骼参数已移入「资源诊断」面板）
        ui.drawFrameNinePatch(b, "res/assets/baseUI/baseComp.atlas", "itemUIBg2.png",
                bx + 8, by + bh - 68, bw - 16, 60, 10, 10);
        M2Draw.text(b, fonts.body, s.name + " · " + SkinCatalog.gradeName(s.grade), bx + 22, by + bh - 58, M2Draw.GOLD);
        M2Draw.textScaled(b, fonts.small, useDynamic ? "动态骨骼立绘实播" : "真实静态立绘 · 可切换动态预览",
                bx + 22, by + bh - 30, M2Draw.TEXT, 0.90f);

        // 右：正式皮肤信息、动作切换与语音试听（调试参数与 [NO FILE] 红字默认隐藏于资源诊断）
        officialPanel(b, 1016, 156, 560, 680);
        M2Draw.text(b, fonts.title, "皮肤详情与换装", 1036, 170, M2Draw.GOLD);
        btn(b, "diag:toggle", diagOpen ? "收起诊断" : "资源诊断", 1380, 168, 176, 38, diagOpen, true);
        boolean owned = ownership.owns(s.baseGenId) || java.util.Arrays.stream(s.genIds).anyMatch(ownership::owns);
        officialTag(b, SkinCatalog.gradeName(s.grade), 1036, 216, 68, 24, true);
        M2Draw.text(b, fonts.body, s.name.length() > 12 ? s.name.substring(0, 12) : s.name, 1114, 218, M2Draw.TEXT);
        officialTag(b, owned ? "已拥有" : "未拥有", 1036, 252, 86, 24, owned);
        M2Draw.textScaled(b, fonts.small, owned ? "可设为默认皮肤" : "获取途径：招募令 / 祈福 / 纳贤令",
                1130, 256, owned ? M2Draw.GOLD : M2Draw.MUTED, 0.86f);
        officialTag(b, "本地仿真", 1400, 252, 156, 24, false);
        M2Draw.rect(b, white, 1036, 288, 520, 1.5f, M2Draw.GOLD_DIM);

        M2Draw.text(b, fonts.body, "动作切换（" + acts.size() + " 项，点击预览）", 1036, 302, M2Draw.GOLD);
        for (int a = 0; a < Math.min(4, acts.size()); a++) {
            ActionItem ai = acts.get((actionIdx + a) % acts.size());
            btn(b, "act:" + ((actionIdx + a) % acts.size()), (a == 0 ? "* " : "") + ai.label,
                    1036 + (a % 2) * 266, 336 + (a / 2) * 44, 252, 36, a == 0, true);
        }

        M2Draw.text(b, fonts.body, "技能语音（点击核验，无头环境静音）", 1036, 434, M2Draw.GOLD);
        List<VoiceOption> vs = voiceOptions();
        for (int v = 0; v < Math.min(4, vs.size()); v++) {
            VoiceOption vo = vs.get(v);
            btn(b, "v:" + v, playingVoice == v ? "已核验" : "试听", 1036, 466 + v * 54, 82, 40, playingVoice == v, true);
            M2Draw.textScaled(b, fonts.small, vo.text.isEmpty() ? vo.sound : vo.text,
                    1128, 468 + v * 54, M2Draw.TEXT, 0.90f);
            officialTag(b, vo.exists ? "已交接" : "本地无音频", 1128, 492 + v * 54, 92, 20, vo.exists);
        }
        if (playingVoice >= 0 && playingVoice < vs.size()) {
            for (int k = 0; k < 10; k++) {
                float h = 10 + (float) (Math.abs(Math.sin(ticks * 0.4 + k * 0.8)) * 26);
                M2Draw.rect(b, white, 1038 + k * 19, 786 - h, 11, h, M2Draw.GOLD);
            }
            M2Draw.wrapped(b, fonts.small, "语音核验完成（静音示意）", 1240, 758, 310, 2, M2Draw.MUTED, 0.9f);
        } else {
            btn(b, "collectJump", "打开收藏册", 1380, 782, 176, 38, false, true);
        }
        btn(b, "skipAnim", "跳过动画：" + (skipDrawAnim ? "开" : "关"), 1036, 754, 220, 42, skipDrawAnim, true);
        TextureRegion crystal = pack.dynamicCrystal();
        if (crystal != null && diagOpen) {
            M2Draw.image(b, crystal, 1460, 96, 48, 48);
        }
        if (diagOpen) {
            drawDiagnostics(b, dc, vs, res, portraitKey, s);
        }
    }

    /** 默认关闭的「资源诊断」折叠面板：全部调试参数与 [NO FILE] 红字仅在此呈现。 */
    private void drawDiagnostics(Batch b, int[] dc, List<VoiceOption> vs, String res,
                                 String portraitKey, SkinCatalog.Skin s) {
        M2Draw.rect(b, white, 0, 0, M2Draw.W, M2Draw.H, new Color(0f, 0f, 0f, 0.62f));
        officialPanel(b, 960, 140, 610, 700);
        M2Draw.text(b, fonts.title, "资源诊断（默认关闭）", 984, 158, M2Draw.GOLD);
        btn(b, "diag:toggle", "关闭", 1450, 158, 96, 36, false, true);
        String descAudio = "res/assets/runtime/voice/skinDescAudio/voice/" + s.skinId + ".mp3";
        String[] lines = {
                "SkinID=" + s.skinId + "  Grade=" + SkinCatalog.gradeName(s.grade),
                "isRelation=" + s.isRelation + "  RelationItem=" + s.relationItemId,
                "awakeType=" + currentAwakeType() + "  Resource=" + res,
                "静态路径=" + portraitKey,
                "动态目录=big/dynamic/" + dynDirResource(s) + "/  [" + Files.isDirectory(dynLocalDir()) + "]",
                "文件：sk=" + dc[0] + " skel=" + dc[1] + " atlas=" + dc[2] + " png=" + dc[3],
                "animLoaded=" + pack.animLoadedCount() + "/" + RealAssetPack.SPINE_SKIN_IDS.length
                        + "  spine=" + (spineReady ? "实播 " + spineAnimation : "静态")
                        + "  bones=" + spineBones + "  slots=" + spineSlots,
                "鉴赏语音：.../voice/" + s.skinId + ".mp3 [" + (images.exists(descAudio) ? "OK" : "NO FILE") + "]"
        };
        float y = 210;
        for (String l : lines) {
            M2Draw.wrapped(b, fonts.small, l, 984, y, 560, 1,
                    l.contains("NO FILE") ? M2Draw.RED : M2Draw.TEXT, 0.84f);
            y += 36f;
        }
        M2Draw.text(b, fonts.body, "语音路径核验（仅诊断可见）", 984, 528, M2Draw.GOLD);
        for (int v = 0; v < Math.min(4, vs.size()); v++) {
            VoiceOption vo = vs.get(v);
            M2Draw.wrapped(b, fonts.small,
                    shortenPath(vo.skillPath, vo.sound) + (vo.exists ? " [OK]" : " [NO FILE]"),
                    984, 560 + v * 52, 560, 2, vo.exists ? M2Draw.GREEN : M2Draw.RED, 0.82f);
        }
    }

    private int currentAwakeType() {
        List<String[]> aw = awakeList(selected);
        return awakeIdx >= 0 && awakeIdx < aw.size() ? Integer.parseInt(aw.get(awakeIdx)[0]) : 0;
    }

    private String dynamicRenderLabel(int[] dc) {
        if (spineReady) return "Spine .skel 实播（" + spineAnimation + "，bones=" + spineBones + "）";
        return dynDirResource(selected) + "/（.sk/.skel 目录核验；当前静态降级）";
    }

    // ---------------- 动作与语音 ----------------
    private List<ActionItem> actionsForCurrent() {
        List<ActionItem> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        JsonValue bySkin = spineIndexRoot == null ? null : spineIndexRoot.get("by_skin_id");
        List<String> keys = new ArrayList<>();
        if (selected != null) {
            keys.add(String.valueOf(selected.skinId));
            SkinCatalog.Skin dt = dynamicTarget(selected);
            if (dt != null) { keys.add(String.valueOf(dt.skinId)); keys.add(dt.resource); }
        }
        for (String k : keys) {
            JsonValue arr = bySkin == null ? null : bySkin.get(k);
            if (arr == null) continue;
            for (JsonValue row : arr) {
                JsonValue st = row.get("StandByAnimateName");
                if (st != null) for (JsonValue a : st) {
                    String name = a.asString(); if (seen.add("待机:" + name)) out.add(new ActionItem("待机 " + name, name, name));
                }
                JsonValue skills = row.get("SkillAnimateInfos");
                if (skills != null) for (JsonValue a : skills) {
                    String an = a.getString("AnimateName", "play"), fn = a.getString("FileName", an), sid = a.getString("SkillID", "");
                    if (seen.add(an + ":" + fn)) out.add(new ActionItem("技能" + sid + " " + an, an, fn));
                }
                JsonValue prev = row.get("PreviewAniInfo");
                if (prev != null) for (JsonValue a : prev) {
                    String an = a.getString("AnimateName", "play"), fn = a.getString("FileName", an);
                    if (seen.add("P" + an + ":" + fn)) out.add(new ActionItem("展示 " + an, an, fn));
                }
            }
            if (!out.isEmpty()) break;
        }
        if (out.isEmpty()) {
            Path d = dynLocalDir();
            String[] names = {"daiji", "daiji2", "chuchang", "gongji"};
            for (String n : names) if (Files.isRegularFile(d.resolve(n + ".sk")) || Files.isRegularFile(d.resolve(n + ".skel"))) out.add(new ActionItem("文件动作 " + n, n, n));
        }
        if (out.isEmpty()) out.add(new ActionItem("默认待机 daiji", "play", "daiji"));
        return out;
    }

    private List<VoiceOption> voiceOptions() { return voiceOptions(selected, currentAwakeType()); }

    /**
     * 原版 GeneralSkinEffectVO 每个原始行对应 Effect1..Effect4 之一；按 (source_table, ConfID, Slot)
     * 分组（ConfID 为空时用行号保证绝不跨行合并），严格实现 GetSoundName：t.length>=2 且经典取 t[1]，否则取 t[0]。
     */
    private List<VoiceOption> voiceOptions(SkinCatalog.Skin skin, int awakeType) {
        List<VoiceOption> out = new ArrayList<>();
        if (skin == null) return out;
        Map<String, VoiceGroup> groups = new LinkedHashMap<>();
        try (BufferedReader br = Files.newBufferedReader(ws.resolve("work/m2_data/skin_voice_index.tsv"), StandardCharsets.UTF_8)) {
            String l = br.readLine();
            long rowNo = 0;
            while ((l = br.readLine()) != null) {
                rowNo++;
                String[] r = l.split("\t", -1);
                if (r.length < 12 || !r[3].equals(String.valueOf(skin.skinId))) continue;
                if (awakeType > 0 && !r[9].equals(String.valueOf(awakeType))) continue;
                String key = r[1].isEmpty() ? "ROW:" + rowNo : r[0] + ":" + r[1] + ":" + r[5];
                VoiceGroup g = groups.computeIfAbsent(key, k -> { VoiceGroup ng = new VoiceGroup(); ng.key = k; ng.text = r[7]; return ng; });
                String keyPath = "res/assets/runtime/voice/skin/" + r[8] + "/" + r[6] + ".mp3";
                if (!g.sounds.contains(r[6])) { g.sounds.add(r[6]); g.paths.add(keyPath); g.skillPaths.add(r[8]); }
            }
        } catch (Exception e) {
            System.out.println("[M2-SKIN] 语音索引读取异常: " + e);
        }
        boolean classic = "1".equals(settings.get("dubbingStyle"));
        Set<String> emittedPaths = new HashSet<>();
        for (VoiceGroup g : groups.values()) {
            int pick = classic && g.sounds.size() >= 2 ? 1 : 0;
            String mp3 = g.paths.get(pick);
            if (!emittedPaths.add(mp3)) continue; // 同一 MP3 绑定多个 GeneralID 时界面只列一次
            VoiceOption v = new VoiceOption();
            v.sound = g.sounds.get(pick); v.text = g.text; v.mp3Path = mp3; v.skillPath = g.skillPaths.get(pick); v.exists = images.exists(mp3);
            out.add(v);
        }
        return out;
    }

    /** 统计全表 Effect 数组长度 >=2 的分组数（验证原版 t[1] 分支在当前数据中的真实触发次数）。 */
    private int countEffectArraysLenGe2() {
        Map<String, Set<String>> groups = new HashMap<>();
        try (BufferedReader br = Files.newBufferedReader(ws.resolve("work/m2_data/skin_voice_index.tsv"), StandardCharsets.UTF_8)) {
            String l = br.readLine();
            long rowNo = 0;
            while ((l = br.readLine()) != null) {
                rowNo++;
                String[] r = l.split("\t", -1);
                if (r.length < 12) continue;
                String key = r[1].isEmpty() ? "ROW:" + rowNo : r[0] + ":" + r[1] + ":" + r[5];
                groups.computeIfAbsent(key, k -> new HashSet<>()).add(r[6]);
            }
        } catch (Exception e) {
            System.out.println("[M2-SKIN] Effect 长度统计异常: " + e);
        }
        int n = 0;
        for (Set<String> s : groups.values()) if (s.size() >= 2) n++;
        return n;
    }

    /** 对齐原版 GameSoundConfiger.GetSoundRes：dubbingStyle=1(DSTClassical)取 CanonSound，0(DSTProfession)取 HighQualitySound。 */
    private Map<String, Object> dubbingStyleGameSoundTest(String styleForScreenshot) {
        Map<String, Object> out = new LinkedHashMap<>();
        String orig = settings.get("dubbingStyle");
        try {
            JsonValue root = new JsonReader().parse(Gdx.files.absolute(ws.resolve("data/datapack/config/app.config.sgs_game_sound.json").toString()));
            for (JsonValue row : root) {
                String canon = row.getString("CanonSound", ""), high = row.getString("HighQualitySound", "");
                if (canon.isEmpty() || high.isEmpty() || canon.equals(high)) continue;
                String canonPath = "res/assets/runtime/voice/spell/" + canon + ".mp3";
                String highPath = "res/assets/runtime/voice/spell/" + high + ".mp3";
                if (!images.exists(canonPath) || !images.exists(highPath)) continue;
                out.put("sourceTable", "GameSoundConfiger / app.config.sgs_game_sound.json");
                out.put("confId", row.getInt("ConfId", 0)); out.put("spellId", row.getInt("SpellID", 0)); out.put("eventId", row.getInt("EventID", 0));
                settings.set("dubbingStyle", "0");
                String proResolved = resolveGameSoundPath(canon, high, settings.get("dubbingStyle"));
                settings.set("dubbingStyle", "1");
                String clsResolved = resolveGameSoundPath(canon, high, settings.get("dubbingStyle"));
                out.put("professionalStyle", "0"); out.put("professionalPath", proResolved);
                out.put("classicStyle", "1"); out.put("classicPath", clsResolved);
                out.put("pathChanged", !proResolved.equals(clsResolved));
                out.put("bothLocalExist", images.exists(proResolved) && images.exists(clsResolved));
                break;
            }
        } catch (Exception e) {
            out.put("error", e.toString());
            System.out.println("[M2-SKIN] GameSound 风格测试异常: " + e);
        }
        settings.set("dubbingStyle", styleForScreenshot);
        out.put("restoredStyleForNextStep", settings.get("dubbingStyle"));
        out.put("originalStyleBeforeTest", orig);
        return out;
    }

    private static String resolveGameSoundPath(String canon, String high, String style) {
        return "res/assets/runtime/voice/spell/" + ("1".equals(style) ? canon : high) + ".mp3";
    }

    private SkinCatalog.Skin fallbackPrevSkin;
    private boolean fallbackPrevDyn;

    /** 实测纯 .sk（无 .skel）目录：不调用 Spine loader，停在降级静态画面供截图，随后由 restoreAfterPureSk 还原。 */
    private Map<String, Object> pureSkFallbackTest() {
        Map<String, Object> out = new LinkedHashMap<>();
        fallbackPrevSkin = selected;
        fallbackPrevDyn = useDynamic;
        Set<String> seenDirs = new HashSet<>();
        for (SkinCatalog.Skin cand : pool) {
            String res = dynDirResource(cand);
            if (!seenDirs.add(res)) continue;
            int[] dc = dynCountsFor(res);
            if (dc[0] > 0 && dc[1] == 0) {
                openSkin(cand);
                useDynamic = true;
                boolean ready = ensureSpineReady();
                String portrait = resolvedStaticPortrait();
                out.put("itemId", cand.itemId); out.put("skinId", cand.skinId);
                out.put("selectedStaticResource", cand.resource); out.put("dynamicDirResource", res);
                out.put("skOnlyDir", "res/assets/runtime/general/big/dynamic/" + res + "/");
                out.put("skCount", dc[0]); out.put("skelCount", dc[1]);
                out.put("spineReady", ready); out.put("spineError", spineError);
                out.put("dynamicModeNote", dynamicModeNote);
                out.put("staticPortraitKey", portrait); out.put("staticFallbackExists", images.exists(portrait));
                out.put("pass", !ready && dc[1] == 0 && images.exists(portrait));
                return out;
            }
        }
        out.put("pass", false);
        return out;
    }

    private void restoreAfterPureSk() {
        if (fallbackPrevSkin != null) openSkin(fallbackPrevSkin);
        useDynamic = fallbackPrevDyn;
        fallbackPrevSkin = null;
    }

    private int[] dynCountsFor(String res) {
        int[] c = new int[5];
        Path d = ws.resolve("assets_m2/res/assets/runtime/general/big/dynamic/" + res);
        if (Files.isDirectory(d)) {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(d)) {
                for (Path p : ds) {
                    String n = p.getFileName().toString();
                    if (n.endsWith(".sk")) c[0]++; else if (n.endsWith(".skel")) c[1]++;
                    else if (n.endsWith(".atlas")) c[2]++; else if (n.endsWith(".png")) c[3]++; else if (n.endsWith(".json")) c[4]++;
                }
            } catch (Exception e) { System.out.println("[M2-SKIN] 目录计数异常 " + d + ": " + e); }
        }
        return c;
    }

    private static String shortenPath(String skillPath, String sound) {
        String p = skillPath + "/" + sound + ".mp3";
        return p.length() > 44 ? ".." + p.substring(p.length() - 42) : p;
    }

    // ---------------- Spine .skel 实播 ----------------
    private boolean ensureSpineReady() {
        if (selected == null) return false;
        String key = dynDirResource(selected) + "|" + selected.skinId;
        if (spineLoadedKey.equals(key)) return spineReady;
        disposeSpine();
        spineLoadedKey = key;
        Path dir = dynLocalDir();
        Path skel = dir.resolve("daiji.skel");
        if (!Files.isRegularFile(skel)) {
            skel = null;
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.skel")) {
                List<Path> list = new ArrayList<>(); for (Path p : ds) list.add(p);
                list.sort(Comparator.comparing(p -> p.getFileName().toString()));
                for (Path p : list) if (!p.getFileName().toString().startsWith("beijing")) { skel = p; break; }
                if (skel == null && !list.isEmpty()) skel = list.get(0);
            } catch (Exception ignored) {}
        }
        if (skel == null) { spineError = "目录无 .skel（纯 .sk 目录）"; dynamicModeNote = "纯 .sk 目录，按格式红线未用 Spine loader，降级静态立绘并核验目录。"; return false; }
        Path atlasPath = skel.resolveSibling(skel.getFileName().toString().replace(".skel", ".atlas"));
        if (!Files.isRegularFile(atlasPath)) { spineError = "缺同名 .atlas"; dynamicModeNote = "缺同名 .atlas，降级静态立绘。"; return false; }
        try {
            spineAtlas = new TextureAtlas(Gdx.files.absolute(atlasPath.toString()));
            SkeletonBinary binary = new SkeletonBinary(spineAtlas);
            spineData = binary.readSkeletonData(Gdx.files.absolute(skel.toString()));
            skeleton = new Skeleton(spineData);
            spineState = new AnimationState(new AnimationStateData(spineData));
            spineVersion = spineData.getVersion();
            spineBones = spineData.getBones().size; spineSlots = spineData.getSlots().size; spineAnims = spineData.getAnimations().size;
            spineReady = true; spineError = "";
            dynamicModeNote = "Spine 4 运行时实播 .skel（SkeletonBinary 4.0.18.1）。";
            applySpineAction();
            System.out.println("[M2-SKIN] SPINE LOADED dir=" + dir + " skel=" + skel.getFileName() + " ver=" + spineVersion + " bones=" + spineBones + " anims=" + spineAnims);
        } catch (RuntimeException e) {
            spineError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            disposeSpine(); spineLoadedKey = key;
            dynamicModeNote = ".skel 加载异常已按红线降级静态：" + spineError;
            System.out.println("[M2-SKIN] SPINE DEGRADED " + spineError);
        }
        return spineReady;
    }

    private void applySpineAction() {
        if (!spineReady || spineState == null) return;
        List<ActionItem> acts = actionsForCurrent();
        ActionItem ai = acts.get(Math.floorMod(actionIdx, acts.size()));
        String chosen = null;
        for (String cand : new String[]{ai.animName, ai.fileName}) {
            if (cand != null && spineData.findAnimation(cand) != null) { chosen = cand; break; }
        }
        if (chosen == null && spineData.getAnimations().size > 0) {
            chosen = spineData.getAnimations().get(Math.floorMod(actionIdx, spineData.getAnimations().size)).getName();
        }
        if (chosen != null) { spineState.setAnimation(0, chosen, true); spineAnimation = chosen; }
    }

    private void drawSpinePreview(Batch batch, float x, float y, float w, float h) {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 0.05f);
        spineState.update(delta); spineState.apply(skeleton); skeleton.updateWorldTransform();
        skeleton.setPosition(0, 0); skeleton.setScale(1, 1); skeleton.updateWorldTransform();
        Vector2 off = new Vector2(), sz = new Vector2(); FloatArray tmp = new FloatArray();
        skeleton.getBounds(off, sz, tmp);
        float rw = sz.x > 1 ? sz.x : 500, rh = sz.y > 1 ? sz.y : 700;
        float scale = Math.min(w / rw, h / rh) * 0.88f;
        skeleton.setScale(scale, scale); skeleton.updateWorldTransform();
        off.set(0, 0); sz.set(0, 0); skeleton.getBounds(off, sz, tmp);
        float cx = off.x + sz.x * 0.5f, cy = off.y + sz.y * 0.5f;
        float screenCx = x + w * 0.5f, screenCy = H - (y + h * 0.5f);
        spineCam.setToOrtho(false, 1600, 900);
        spineCam.position.set(cx - (screenCx - 800f), cy - (screenCy - 450f), 0);
        spineCam.update();

        com.badlogic.gdx.math.Matrix4 proj = new com.badlogic.gdx.math.Matrix4(batch.getProjectionMatrix());
        boolean drawing = batch.isDrawing();
        if (drawing) batch.end();
        if (spineBatch == null) spineBatch = new TwoColorPolygonBatch();
        Gdx.gl.glEnable(com.badlogic.gdx.graphics.GL20.GL_SCISSOR_TEST);
        Gdx.gl.glScissor((int) (x + 2), (int) (H - y - h + 72), (int) (w - 4), (int) (h - 80));
        spineBatch.setProjectionMatrix(spineCam.combined);
        spineBatch.begin();
        spineRenderer.draw(spineBatch, skeleton);
        spineBatch.end();
        Gdx.gl.glDisable(com.badlogic.gdx.graphics.GL20.GL_SCISSOR_TEST);
        if (drawing) { batch.begin(); batch.setProjectionMatrix(proj); }
    }

    private static final float H = 900f;

    private void disposeSpine() {
        spineReady = false;
        if (spineAtlas != null) { spineAtlas.dispose(); spineAtlas = null; }
        skeleton = null; spineState = null; spineData = null;
    }

    @Override public void disposePage() { disposeSpine(); if (spineBatch != null) { spineBatch.dispose(); spineBatch = null; } pack.dispose(); }

    // ---------------- 交互与穿戴 ----------------
    private void openSkin(SkinCatalog.Skin s) {
        disposeSpine(); spineLoadedKey = ""; spineReady = false;
        selected = s;
        useDynamic = pack.spineSkinDir(String.valueOf(s.skinId)) != null;
        if (useDynamic) ensureSpineReady();
        awakeIdx = -1; colorIdx = -1; actionIdx = 0; playingVoice = -1;
        wearVerified = s.baseGenId != 0 && skins.defaultItemFor(s.baseGenId, -1) == s.itemId;
        beforePaths = capturePaths(s);
        System.out.println("[M2-SKIN] detail item=" + s.itemId + " skin=" + s.skinId + " name=" + s.name + " rel=" + s.relationItemId);
    }

    private int crystalCount() {
        TextureRegion r = pack.dynamicCrystal();
        return r == null ? 0 : 1;
    }

    private Map<String, String> capturePaths(SkinCatalog.Skin s) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("portrait", bestStaticImage(effectiveResource(s, false, -1, -1)));
        m.put("dynamicPortrait", bestStaticImage(effectiveResource(s, true, -1, -1)));
        m.put("dynDir", "res/assets/runtime/general/big/dynamic/" + dynDirResource(s) + "/");
        List<ActionItem> oldActs = actionsForCurrent();
        m.put("action", dynDirResource(s) + "/" + (oldActs.isEmpty() ? "daiji" : oldActs.get(0).fileName));
        List<VoiceOption> oldV = voiceOptions();
        m.put("voice", oldV.isEmpty() ? "-" : oldV.get(0).mp3Path);
        return m;
    }

    @Override
    protected void onBlankClick(float x, float y) {
        searchFocus = x >= 838 && x <= 1358 && y >= 106 && y <= 144;
    }

    public void onChar(char c) {
        if (!searchFocus || selected != null) return;
        if (c == 8 || c == 127) { if (!search.isEmpty()) search = search.substring(0, search.length() - 1); }
        else if (c != '\n' && c != '\r') search += c;
        refresh();
    }

    @Override
    public boolean handleBack() {
        if (selected != null) { disposeSpine(); selected = null; return true; }
        host.closeM2(); return true;
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) { host.closeM2(); return; }
        if ("diag:toggle".equals(id)) { diagOpen = !diagOpen; return; }
        if ("qualLeft".equals(id)) { qualityScroll = Math.max(0, qualityScroll - 1); return; }
        if ("qualRight".equals(id)) { qualityScroll = Math.min(2, qualityScroll + 1); return; }
        if (id.startsWith("l1:")) { l1Filter = Integer.parseInt(id.substring(3)); page = 0; refresh(); return; }
        if (id.startsWith("own:")) { ownMode = Integer.parseInt(id.substring(4)); page = 0; refresh(); return; }
        if ("dynOnly".equals(id)) { dynOnly = !dynOnly; refresh(); return; }
        if ("newOnly".equals(id)) { newOnly = !newOnly; refresh(); return; }
        if (id.startsWith("realSkin:")) {
            int sid = Integer.parseInt(id.substring(9));
            openSkin(skins.bySkinId.get(sid));
            return;
        }
        if ("skipAnim".equals(id)) { skipDrawAnim = !skipDrawAnim; return; }
        if ("quality".equals(id)) {
            qualityMode = switch (qualityMode) { case 0 -> 5; case 5 -> 4; case 4 -> 6; case 6 -> 7; default -> 0; }; refresh(); return;
        }
        if ("prev".equals(id)) { page = Math.max(0, page - 1); return; }
        if ("next".equals(id)) { page++; return; }
        if (id.startsWith("open:")) { openSkin(skins.byItemId.get(Integer.parseInt(id.substring(5)))); return; }
        if ("back".equals(id)) { selected = null; disposeSpine(); return; }
        if ("collectJump".equals(id)) { host.openM2("collect"); return; }
        if (id.startsWith("pick:")) { openSkin(skins.byItemId.get(Integer.parseInt(id.substring(5)))); return; }
        if (selected == null) return;
        if ("toggleDyn".equals(id)) {
            useDynamic = !useDynamic;
            if (useDynamic) { if (ensureSpineReady()) applySpineAction(); }
            status = useDynamic ? "已切换动态预览（UseDynamic=true 本地预览）" : "已切换静态立绘预览";
            return;
        }
        if ("awake".equals(id)) {
            int n = awakeList(selected).size(); if (n == 0) return;
            awakeIdx = awakeIdx < n - 1 ? awakeIdx + 1 : -1; status = "awakeType=" + currentAwakeType() + " 生效 Resource=" + effectiveResource(); return;
        }
        if ("color".equals(id)) {
            int n = colorList(selected).size(); if (n == 0) return;
            colorIdx = colorIdx < n - 1 ? colorIdx + 1 : -1; status = "炫彩 colorfulSkinID=" + (colorIdx < 0 ? 0 : colorList(selected).get(colorIdx)[0]); return;
        }
        if ("previewPose".equals(id)) {
            List<ActionItem> acts = actionsForCurrent(); actionIdx = (actionIdx + 1) % acts.size();
            if (useDynamic && ensureSpineReady()) applySpineAction();
            status = "动作切换：" + acts.get(actionIdx).label + " file=" + acts.get(actionIdx).fileName; return;
        }
        if (id.startsWith("act:")) {
            actionIdx = Integer.parseInt(id.substring(4));
            if (useDynamic && ensureSpineReady()) applySpineAction();
            status = "已选动作表项：" + actionsForCurrent().get(Math.floorMod(actionIdx, actionsForCurrent().size())).label; return;
        }
        if ("style".equals(id)) {
            settings.set("dubbingStyle", "0".equals(settings.get("dubbingStyle")) ? "1" : "0");
            status = "配音风格已写本地设置并即时影响语音候选选取"; return;
        }
        if (id.startsWith("v:")) {
            int idx = Integer.parseInt(id.substring(2));
            playingVoice = playingVoice == idx ? -1 : idx;
            List<VoiceOption> vs = voiceOptions();
            if (playingVoice >= 0 && playingVoice < vs.size()) {
                VoiceOption v = vs.get(playingVoice);
                if (v.exists) voiceVerifyCount++;
                status = (v.exists ? "语音路径核验 OK：" : "语音路径缺失：") + v.mp3Path;
            }
            return;
        }
        if ("wear".equals(id)) {
            int base = selected.baseGenId != 0 ? selected.baseGenId : (selected.genIds.length > 0 ? selected.genIds[0] : selected.skinId);
            skins.setDefaultItem(base, selected.itemId);
            String reread = new M2Settings(settings.file()).get("defaultSkin." + base);
            wearVerified = String.valueOf(selected.itemId).equals(reread);
            wearCount++;
            status = wearVerified ? "本地穿戴持久化成功（对应 CMSG_CREQSKINSETDEFAULT，未发服务端）" : "穿戴写盘回读失败";
            System.out.println("[M2-SKIN] WEAR local itemID=" + selected.itemId + " form=0 verified=" + wearVerified);
        }
    }

    private void cap(String n) { shot(n); screenshots.add(n); }

    private String dubbingBaselineStyle = "0";

    private Map<String, String> snapshotDetailPaths() {
        Map<String, String> m = new LinkedHashMap<>();
        String res = effectiveResource();
        m.put("portrait", resolvedStaticPortrait());
        m.put("seatThumb", "res/assets/runtime/general/seat/static/" + selected.resource + ".png");
        m.put("dynDir", "res/assets/runtime/general/big/dynamic/" + dynDirResource(selected) + "/");
        List<ActionItem> acts = actionsForCurrent();
        m.put("action", acts.get(Math.floorMod(actionIdx, acts.size())).fileName);
        List<VoiceOption> vs = voiceOptions();
        m.put("voice", vs.isEmpty() ? "-" : vs.get(Math.max(0, Math.min(playingVoice < 0 ? 0 : playingVoice, vs.size() - 1))).mp3Path);
        return m;
    }

    @Override
    public Map<String, Object> tickAuto() {
        ticks++;
        if (ticks == 3) {
            lastMetrics.put("sourceSkinItemRows", skins.list.size());
            lastMetrics.put("staticNonLimitPool", pool.size());
            lastMetrics.put("relationItemsExcluded", skins.list.stream().filter(s -> s.isRelation).count());
            boolean relInPool = false; for (SkinCatalog.Skin s : pool) if (s.isRelation) relInPool = true;
            lastMetrics.put("poolExcludesRelation", !relInPool);
            if (!openArgInfo.isEmpty()) {
                lastMetrics.put("initialOpenArgResolution", openArgInfo);
                boolean pass = ((Number) openArgInfo.get("resolvedItemId")).intValue() > 0;
                String arg = String.valueOf(openArgInfo.get("arg"));
                if (arg.startsWith("item:")) pass = pass && ((Number) openArgInfo.get("resolvedItemId")).intValue() == Integer.parseInt(arg.substring(5));
                lastMetrics.put("openArgResolutionPass", pass);
            }
        }
        if (ticks == 5) cap("01_skin_list_pool.png");
        if (ticks == 8) {
            SkinCatalog.Skin target = skins.byItemId.get(63240200);
            if (target == null || target.isLimit || target.isRelation) target = pool.stream().filter(s -> s.hasUpgrade).findFirst().orElse(pool.get(0));
            openSkin(target);
            beforePaths = snapshotDetailPaths();
        }
        if (ticks == 12) {
            cap("02_skin_detail_static_before_wear.png");
            lastMetrics.put("staticSelected", selected.itemId + ":" + selected.name);
            lastMetrics.put("staticBeforePaths", beforePaths);
        }
        if (ticks == 15) onButton("toggleDyn");
        if (ticks == 24) {
            cap("03_skin_dynamic_on.png");
            int[] dc = dynCounts();
            lastMetrics.put("dynamicUseDynamic", useDynamic);
            lastMetrics.put("dynamicDir", dynDirResource(selected) + "/");
            lastMetrics.put("dynamicFilesSkSkelAtlasPngJson", List.of(dc[0], dc[1], dc[2], dc[3], dc[4]));
            lastMetrics.put("dynamicRenderMode", spineReady ? "spine-skel-live" : "static-degrade-with-dir-audit");
            lastMetrics.put("spineReady", spineReady);
            lastMetrics.put("spineVersion", spineVersion);
            lastMetrics.put("spineBonesSlotsAnimations", List.of(spineBones, spineSlots, spineAnims));
            if (!spineReady) lastMetrics.put("spineFallbackReason", spineError);
            lastMetrics.put("actionCount", actionsForCurrent().size());
        }
        if (ticks == 28) onButton("previewPose");
        if (ticks == 33) {
            cap("04_skin_action_switched.png");
            Map<String, String> dynSnap = snapshotDetailPaths();
            lastMetrics.put("dynamicPathsAfterToggle", dynSnap);
            lastMetrics.put("spineAnimationAfterActionSwitch", spineAnimation);
            lastMetrics.put("portraitChangedByDynamicToggle",
                    !beforePaths.get("portrait").equals(bestStaticImage(effectiveResource())));
        }
        if (ticks == 36) {
            SkinCatalog.Skin awSkin = pool.stream().filter(s -> !awakeList(s).isEmpty()).findFirst().orElse(null);
            if (awSkin != null) {
                String r0 = effectiveResource(awSkin, false, -1, -1);
                String r1 = effectiveResource(awSkin, false, 0, -1);
                lastMetrics.put("awakeTypeTest", Map.of("skinId", awSkin.skinId, "awakeType", Integer.parseInt(awakeList(awSkin).get(0)[0]), "beforeResource", r0, "afterResource", r1, "changed", !r0.equals(r1)));
            }
            lastMetrics.put("colorfulTableSkinBase", 500290);
            SkinCatalog.Skin dummyColor = new SkinCatalog.Skin();
            dummyColor.skinId = 500290; dummyColor.resource = "500290";
            String c0 = effectiveResource(dummyColor, false, -1, -1);
            String c1 = effectiveResource(dummyColor, false, -1, 1);
            lastMetrics.put("colorfulOptionsCount", colorMap.getOrDefault(500290, List.of()).size());
            lastMetrics.put("colorfulResourceOverrideTest", Map.of("before", c0, "after", c1, "changed", !c0.equals(c1)));

            dubbingBaselineStyle = settings.get("dubbingStyle");
            settings.set("dubbingStyle", "0"); // 从已知 0 开始测真实按钮单次切换 + 磁盘回读
            onButton("style");
            String after1 = settings.get("dubbingStyle");
            String reread1 = new M2Settings(settings.file()).get("dubbingStyle");
            onButton("style");
            String after2 = settings.get("dubbingStyle");
            String reread2 = new M2Settings(settings.file()).get("dubbingStyle");
            Map<String, Object> btnTest = new LinkedHashMap<>();
            btnTest.put("startStyle", "0"); btnTest.put("afterFirstClick", after1); btnTest.put("rereadAfterFirstClick", reread1);
            btnTest.put("afterSecondClick", after2); btnTest.put("rereadAfterSecondClick", reread2);
            boolean singleTogglePass = "1".equals(after1) && "1".equals(reread1) && "0".equals(after2) && "0".equals(reread2);
            btnTest.put("singleTogglePass", singleTogglePass);
            lastMetrics.put("dubbingStyleButtonClicksTest", btnTest);

            // 当前选中皮肤对话路径在两种风格下的真实对比（按官方规则本版 Effect 长度恒为 1，应不变）
            settings.set("dubbingStyle", "0"); List<VoiceOption> proV = voiceOptions();
            settings.set("dubbingStyle", "1"); List<VoiceOption> clsV = voiceOptions();
            Map<String, Object> skinVoiceCmp = new LinkedHashMap<>();
            String p0 = proV.isEmpty() ? "-" : proV.get(0).mp3Path, c0v = clsV.isEmpty() ? "-" : clsV.get(0).mp3Path;
            skinVoiceCmp.put("professionalFirstPath", p0); skinVoiceCmp.put("classicFirstPath", c0v);
            skinVoiceCmp.put("changed", !p0.equals(c0v));
            skinVoiceCmp.put("unchangedExpectedByOriginalRule", !p0.equals(c0v) ? false : countEffectArraysLenGe2() == 0);
            lastMetrics.put("skinDialogVoiceStyleComparison", skinVoiceCmp);
            lastMetrics.put("effectArraysLenGe2Count", countEffectArraysLenGe2());

            onButton("style"); // 第三次点击：保持经典风格供 05 截图展示
            onButton("v:0");
            lastMetrics.put("gameSoundStyleTest", dubbingStyleGameSoundTest("1"));
        }
        if (ticks == 39) cap("05_skin_voice_style_switch.png");
        if (ticks == 40) {
            settings.set("dubbingStyle", dubbingBaselineStyle);
            lastMetrics.put("dubbingStyleRestoredAfterScreenshot", new M2Settings(settings.file()).get("dubbingStyle"));
        }
        if (ticks == 41) { onButton("wear"); }
        if (ticks == 45) {
            cap("06_skin_wear_persisted.png");
            lastMetrics.put("wearSimulatedProtocol", "CMSG_CREQSKINSETDEFAULT {itemID:" + selected.itemId + ", form:0} -> local defaultSkin." + selected.baseGenId);
            lastMetrics.put("wearPersistVerified", wearVerified);
            lastMetrics.put("wearCount", wearCount);
        }
        if (ticks == 48) {
            List<SkinCatalog.Skin> sib = new ArrayList<>();
            for (SkinCatalog.Skin x : pool) if (x.baseGenId == selected.baseGenId && x.itemId != selected.itemId) sib.add(x);
            if (!sib.isEmpty()) {
                Map<String, String> savedBefore = beforePaths;
                openSkin(sib.get(0));
                beforePaths = savedBefore;
                onButton("v:0");
            }
        }
        if (ticks == 53) {
            cap("07_skin_after_change_skin.png");
            Map<String, String> after = snapshotDetailPaths();
            Map<String, Object> cmp = new LinkedHashMap<>();
            for (String k : new String[]{"portrait", "dynDir", "action", "voice"}) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("before", beforePaths.get(k)); row.put("after", after.get(k)); row.put("changed", !java.util.Objects.equals(beforePaths.get(k), after.get(k)));
                cmp.put(k, row);
            }
            lastMetrics.put("changeSkinPathComparison", cmp);
            lastMetrics.put("portraitOrDirChanged", !beforePaths.get("portrait").equals(after.get("portrait")) || !beforePaths.get("dynDir").equals(after.get("dynDir")));
            lastMetrics.put("voiceVerifyCount", voiceVerifyCount);
            lastMetrics.put("pureSkFallbackTest", pureSkFallbackTest());
        }
        if (ticks == 55) cap("08_skin_pure_sk_fallback.png");
        if (ticks == 58) {
            restoreAfterPureSk();
            String restoredStyle = new M2Settings(settings.file()).get("dubbingStyle");
            lastMetrics.put("dubbingStyleFinalReread", restoredStyle);
            lastMetrics.put("styleRestoredToBaseline", restoredStyle.equals(dubbingBaselineStyle));
            List<VoiceOption> curVs = voiceOptions(); Set<String> uniq = new HashSet<>();
            for (VoiceOption v : curVs) uniq.add(v.mp3Path);
            lastMetrics.put("voiceOptionPathsUnique", uniq.size() == curVs.size());
            lastMetrics.put("screenshots", screenshots);

            Map<?, ?> btnT = (Map<?, ?>) lastMetrics.get("dubbingStyleButtonClicksTest");
            Map<?, ?> gsT = (Map<?, ?>) lastMetrics.get("gameSoundStyleTest");
            Map<?, ?> skT = (Map<?, ?>) lastMetrics.get("pureSkFallbackTest");
            boolean ok = Boolean.TRUE.equals(lastMetrics.get("poolExcludesRelation"))
                    && Boolean.TRUE.equals(lastMetrics.get("wearPersistVerified"))
                    && Boolean.TRUE.equals(lastMetrics.get("portraitOrDirChanged"))
                    && voiceVerifyCount >= 2
                    && Boolean.TRUE.equals(btnT.get("singleTogglePass"))
                    && Boolean.TRUE.equals(gsT.get("pathChanged")) && Boolean.TRUE.equals(gsT.get("bothLocalExist"))
                    && Boolean.TRUE.equals(skT.get("pass"))
                    && Boolean.TRUE.equals(lastMetrics.get("styleRestoredToBaseline"))
                    && Boolean.TRUE.equals(lastMetrics.get("voiceOptionPathsUnique"))
                    && (!lastMetrics.containsKey("openArgResolutionPass") || Boolean.TRUE.equals(lastMetrics.get("openArgResolutionPass")));
            Map<String, Object> out = baseResult(ok);
            out.putAll(lastMetrics);
            out.put("ok", ok);
            return out;
        }
        return null;
    }
}
