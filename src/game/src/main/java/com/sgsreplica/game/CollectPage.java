package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.sgsreplica.core.model.Workspace;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** NSSkinCollectWindow：80 套装 / 8 故事组 / 766 摆位，三页签、详情、海报与奖励占位。 */
public final class CollectPage extends M2Page {
    private static final class Suit {
        int id, storyId, sortId, resource, max, dynMax, score;
        String name, type, startime;
        int taskId, dynTaskId;
        final List<int[]> skinItems = new ArrayList<>(); // {generalId, itemId, skinId}
        final List<JsonValue> poses = new ArrayList<>();
    }
    private static final class Story {
        int id;
        String name;
        int[] pos;
        final List<Suit> suits = new ArrayList<>();
    }

    private final SkinCatalog skins;
    private final List<Suit> suits = new ArrayList<>();
    private final List<Story> stories = new ArrayList<>();
    private final Map<Integer, Story> storyById = new HashMap<>();
    private final Map<Integer, Integer> posCountBySuit = new HashMap<>();
    private String tab = "treasure"; // treasure / biography / story
    private int page = 0;
    private Suit selectedSuit;
    private boolean storySuitListMode;
    private int activeStoryId = -1;
    private boolean showPoster, showReward;
    private int lastPosterPositions, lastPosterDrawn;
    private String lastPosterMode = "";
    private final List<String> screenshots = new ArrayList<>();

    public CollectPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images, M2PageHost host) {
        super(ws, fonts, white, images, host);
        skins = new SkinCatalog(ws);
        loadBundle();
    }

    private void loadBundle() {
        try {
            JsonValue root = new JsonReader().parse(Gdx.files.absolute(ws.resolve("work/m2_data/skin_suits_bundle.json").toString()));
            JsonValue posArr = root.get("SkinSuitPosConf");
            Map<Integer, List<JsonValue>> posesBySuit = new HashMap<>();
            for (JsonValue p : posArr) {
                int sid = p.getInt("SuitID");
                posesBySuit.computeIfAbsent(sid, k -> new ArrayList<>()).add(p);
            }
            for (JsonValue sv : root.get("SkinSuitStoryConf")) {
                Story st = new Story(); st.id = sv.getInt("StoryID"); st.name = sv.getString("TypeName");
                JsonValue sp = sv.get("StoryPos"); st.pos = new int[]{sp.getInt(0), sp.getInt(1)};
                stories.add(st); storyById.put(st.id, st);
            }
            for (JsonValue s : root.get("SkinSuitConf")) {
                Suit su = new Suit();
                su.id = s.getInt("SuitID"); su.name = s.getString("SkinSuitName"); su.type = s.getString("SkinSuitType", "");
                su.storyId = s.getInt("SkinSuitStoryID", 0); su.sortId = s.getInt("SkinSuitSortID", 0);
                su.resource = s.getInt("Resource", 0); su.max = s.getInt("SkinSuitMax", 0); su.dynMax = s.getInt("DynamicSkinSuitMax", 0);
                su.score = s.getInt("OfficialRankScore", 0); su.startime = s.getString("Startime", "");
                JsonValue task = s.get("SkinSuitTaskID"); if (task != null && task.size > 0) su.taskId = task.getInt(0);
                JsonValue dtask = s.get("DynamicSkinSuitTaskID"); if (dtask != null && dtask.size > 0) su.dynTaskId = dtask.getInt(0);
                JsonValue items = s.get("SkinItem");
                if (items != null) for (JsonValue it : items) {
                    int gid = it.getInt("GeneralID"), itemId = it.getInt("SkinItemID");
                    SkinCatalog.Skin sk = skins.byItemId.get(itemId);
                    su.skinItems.add(new int[]{gid, itemId, sk != null ? sk.skinId : 0});
                }
                List<JsonValue> ps = posesBySuit.get(su.id);
                if (ps != null) { su.poses.addAll(ps); posCountBySuit.put(su.id, ps.size()); }
                suits.add(su);
                if (su.type.equals("SSTStory")) { Story st = storyById.get(su.storyId); if (st != null) st.suits.add(su); }
            }
        } catch (Exception e) {
            throw new IllegalStateException("加载 skin_suits_bundle.json 失败", e);
        }
        System.out.println("[M2-COLLECT] suits=" + suits.size() + " stories=" + stories.size() + " poses=" + posCountBySuit.values().stream().mapToInt(Integer::intValue).sum());
    }

    private boolean isBiography(Suit s) { return "SSTBiography".equals(s.type) || "SSTTBiography".equals(s.type); }

    private boolean timeVisible(Suit s) {
        if (s.startime == null || s.startime.isBlank()) return true;
        String d = s.startime.length() >= 10 ? s.startime.substring(0, 10) : s.startime;
        try { return !LocalDate.parse(d).isAfter(LocalDate.now()); } catch (Exception e) { return true; }
    }

    private List<Suit> tabSuits(String t) {
        List<Suit> out = new ArrayList<>();
        for (Suit s : suits) {
            if (!timeVisible(s)) continue;
            if ("treasure".equals(t) && !isBiography(s) && !"SSTStory".equals(s.type)) out.add(s);
            else if ("biography".equals(t) && isBiography(s)) out.add(s);
        }
        out.sort(Comparator.comparingInt(s -> s.sortId));
        return out;
    }

    private int curValue(Suit s) {
        int n = 0;
        for (int[] it : s.skinItems) {
            SkinCatalog.Skin sk = skins.byItemId.get(it[1]);
            if (sk != null && !sk.isRelation && !sk.isLimit && skins.hasForeverSimulated(sk)) n++;
        }
        return Math.min(s.max, n);
    }

    private boolean filled(Suit s) {
        return s.skinItems.size() == s.max && posCountBySuit.getOrDefault(s.id, 0) > 0;
    }

    private String skinImageRes(int skinId, int fallbackItemId) {
        SkinCatalog.Skin sk = skins.bySkinId.get(skinId);
        if (sk == null) sk = skins.byItemId.get(fallbackItemId);
        return sk != null ? sk.resource : String.valueOf(skinId);
    }

    private TextureRegion posterImage(int skinId) {
        String res = skinImageRes(skinId, 0);
        for (String dir : new String[]{"seat/static", "window", "big/static", "head"}) {
            String k = "res/assets/runtime/general/" + dir + "/" + res + ".png";
            if (images.exists(k)) return images.region(k);
        }
        return null;
    }

    @Override public String pageId() { return "collect"; }

    @Override
    public void drawPage(Batch b) {
        if (showPoster && selectedSuit != null) { drawPoster(b); return; }
        if (selectedSuit != null) { drawSuitDetail(b); if (showReward) drawRewardModal(b); return; }
        header(b, "皮肤收藏册", "NSSkinCollectWindow · 80 套装 / 8 故事组 / 766 海报摆位 · 进度来自本地模拟永久拥有集");
        btn(b, "tab:treasure", "臻品", 36, 112, 130, 48, "treasure".equals(tab), true);
        btn(b, "tab:biography", "集传", 180, 112, 130, 48, "biography".equals(tab), true);
        btn(b, "tab:story", "故事", 324, 112, 130, 48, "story".equals(tab), true);
        M2Draw.text(b, fonts.body, "奖励与任务完成条件依赖服务端 TaskItem.CanGetReward，离线只展示收集进度与任务 ID，不伪造领奖。",
                490, 128, M2Draw.MUTED);

        if ("story".equals(tab) && storySuitListMode) { drawStorySuitList(b); return; }
        if ("story".equals(tab)) { drawStoryCanvas(b); return; }

        List<Suit> list = tabSuits(tab);
        int perPage = 12, pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        M2Draw.text(b, fonts.small, "共 " + list.size() + " 套 · 第 " + (page + 1) + "/" + pages + " 页", 1284, 184, M2Draw.GOLD);
        btn(b, "prev", "上一页", 1130, 172, 100, 36, false, page > 0);
        btn(b, "next", "下一页", 1440, 172, 100, 36, false, page < pages - 1);

        int from = page * perPage, to = Math.min(list.size(), from + perPage);
        for (int i = from; i < to; i++) {
            int k = i - from, col = k % 4, row = k / 4;
            drawSuitCard(b, list.get(i), 48 + col * 384, 222 + row * 202);
        }
    }

    private void drawSuitCard(Batch b, Suit s, float x, float y) {
        int cur = curValue(s);
        M2Draw.rect(b, white, x, y, 364, 188, M2Draw.PANEL2);
        M2Draw.border(b, white, x, y, 364, 188, filled(s) ? M2Draw.GOLD : M2Draw.GOLD_DIM, filled(s) ? 2f : 1f);
        String icon = "res/assets/runtime/window/skinCollect/80x80/" + s.resource + ".png";
        M2Draw.rect(b, white, x + 12, y + 14, 112, 112, M2Draw.PANEL);
        if (images.exists(icon)) {
            M2Draw.image(b, images.region(icon), x + 12, y + 14, 112, 112);
        } else if (!s.skinItems.isEmpty()) {
            TextureRegion fb = posterImage(s.skinItems.get(0)[2]);
            if (fb != null) M2Draw.image(b, fb, x + 12, y + 14, 112, 112);
        }
        M2Draw.text(b, fonts.title, s.name, x + 138, y + 16, M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "进度 " + cur + " / " + s.max + "  · 帅点 +" + s.score, x + 138, y + 58, M2Draw.TEXT);
        M2Draw.rect(b, white, x + 138, y + 90, 206, 12, M2Draw.PANEL);
        if (s.max > 0) M2Draw.rect(b, white, x + 138, y + 90, 206f * cur / s.max, 12, M2Draw.GREEN);
        String posterNote = !filled(s) ? " · 海报待集齐" : hasOfficialGroupLayers(s) ? " · 可查看官方海报" : " · 立绘拼贴预览";
        M2Draw.text(b, fonts.small, "摆位 " + s.poses.size() + posterNote, x + 138, y + 110, filled(s) ? M2Draw.GREEN : M2Draw.MUTED);
        btn(b, "suit:" + s.id, "查看套装详情", x + 16, y + 142, 332, 36, false, true);
    }

    private void drawStoryCanvas(Batch b) {
        M2Draw.rect(b, white, 36, 178, 1528, 650, new Color(0.14f, 0.17f, 0.24f, 1f));
        M2Draw.border(b, white, 36, 178, 1528, 650, M2Draw.GOLD_DIM, 1.5f);
        M2Draw.text(b, fonts.title, "故事长卷（按 StoryPos 比例摆位）", 64, 196, M2Draw.GOLD);
        int minX = stories.stream().mapToInt(s -> s.pos[0]).min().orElse(0), maxX = stories.stream().mapToInt(s -> s.pos[0]).max().orElse(1);
        int minY = stories.stream().mapToInt(s -> s.pos[1]).min().orElse(0), maxY = stories.stream().mapToInt(s -> s.pos[1]).max().orElse(1);
        for (Story st : stories) {
            float px = 110 + (st.pos[0] - minX) / (float) Math.max(1, maxX - minX) * 1220;
            float py = 270 + (st.pos[1] - minY) / (float) Math.max(1, maxY - minY) * 420;
            int total = 0, cur = 0;
            for (Suit s : st.suits) { total += s.max; cur += curValue(s); }
            M2Draw.rect(b, white, px, py, 190, 166, M2Draw.PANEL2);
            M2Draw.border(b, white, px, py, 190, 166, M2Draw.GOLD_DIM, 1.5f);
            String icon = "res/assets/runtime/window/skinCollect/80x80/" + st.id + ".png";
            M2Draw.image(b, images.region(icon), px + 55, py + 8, 80, 80);
            M2Draw.text(b, fonts.body, st.name, px + 16, py + 92, M2Draw.GOLD);
            M2Draw.text(b, fonts.small, st.suits.size() + " 套 · 模拟 " + cur + "/" + total, px + 14, py + 122, M2Draw.TEXT);
            buttons.add(new Btn("story:" + st.id, st.name, px, py, 190, 166, true, false));
        }
    }

    private void drawStorySuitList(Batch b) {
        Story st = storyById.get(activeStoryId);
        if (st == null) { storySuitListMode = false; return; }
        header(b, "故事套装 · " + st.name, "SkinSuitStoryConf -> SkinSuitConf（SkinSuitStoryID=" + st.id + "）· 该故事全部套装");
        btn(b, "storyBack", "返回故事长卷", 36, 106, 180, 42, false, true);
        int cur = 0, max = 0;
        for (Suit s : st.suits) { cur += curValue(s); max += s.max; }
        M2Draw.text(b, fonts.body, "共 " + st.suits.size() + " 套 · 模拟进度 " + cur + "/" + max + " · 点击套装卡进入详情，详情返回仍回本列表",
                240, 118, M2Draw.GOLD);
        List<Suit> list = new ArrayList<>(st.suits);
        list.sort(Comparator.comparingInt(s -> s.sortId));
        int perPage = 12, pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page * perPage, to = Math.min(list.size(), from + perPage);
        for (int i = from; i < to; i++) {
            int k = i - from, col = k % 4, row = k / 4;
            drawSuitCard(b, list.get(i), 48 + col * 384, 176 + row * 214);
        }
        M2Draw.text(b, fonts.small, "页 " + (page + 1) + "/" + pages, 1440, 822, M2Draw.MUTED);
        btn(b, "prev", "上一页", 1200, 814, 100, 34, false, page > 0);
        btn(b, "next", "下一页", 1320, 814, 100, 34, false, page < pages - 1);
    }

    private void drawSuitDetail(Batch b) {
        Suit s = selectedSuit;
        int cur = curValue(s);
        header(b, "套装详情 · " + s.name, "NSSkinCollectSuitInfoWindow · 轻量皮肤格复用（seat/static）");
        btn(b, "suitBack", storySuitListMode ? "返回故事列表" : "返回收藏册", 36, 106, 160, 42, false, true);
        btn(b, "poster", posterButtonLabel(s), 212, 106, 160, 42, false, filled(s));
        btn(b, "reward", "进度奖励", 388, 106, 160, 42, showReward, true);
        M2Draw.text(b, fonts.title, "已拥有(模拟)：" + cur + " / " + s.max, 580, 112, cur >= s.max ? M2Draw.GREEN : M2Draw.GOLD);
        M2Draw.text(b, fonts.body, "帅点 +" + s.score + " · 动态规格 " + s.dynMax + " · 海报坐标项 " + s.poses.size() + (filled(s) ? "（Filled=true）" : "（Filled=false）"), 900, 120, M2Draw.MUTED);

        int perPage = 12, pages = Math.max(1, (s.skinItems.size() + perPage - 1) / perPage);
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page * perPage, to = Math.min(s.skinItems.size(), from + perPage);
        for (int i = from; i < to; i++) {
            int[] it = s.skinItems.get(i);
            SkinCatalog.Skin sk = skins.byItemId.get(it[1]);
            int k = i - from, col = k % 6, row = k / 6;
            float x = 48 + col * 250, y = 172 + row * 312;
            SkinCardRenderer.draw(ui, b, white, fonts, images, sk, x, y, 232, 294, false);
            buttons.add(new Btn("suitSkin:" + it[1], "皮肤", x, y, 232, 294, true, false));
        }
        btn(b, "prev", "上一页", 1200, 816, 110, 30, false, page > 0);
        btn(b, "next", "下一页", 1324, 816, 110, 30, false, page < pages - 1);
        M2Draw.text(b, fonts.small, "页 " + (page + 1) + "/" + pages + " · 点击皮肤格可跳转皮肤详情预览", 44, 820, M2Draw.MUTED);
    }

    private void drawRewardModal(Batch b) {
        M2Draw.rect(b, white, 390, 200, 820, 480, new Color(0.10f, 0.12f, 0.18f, 0.99f));
        M2Draw.border(b, white, 390, 200, 820, 480, M2Draw.GOLD, 2.5f);
        M2Draw.text(b, fonts.title, "进度奖励（离线任务状态占位）", 430, 232, M2Draw.GOLD);
        Suit s = selectedSuit;
        M2Draw.wrapped(b, fonts.body, "当前套装收集进度（本地模拟永久拥有）：" + curValue(s) + " / " + s.max
                + "\n套装任务 SkinSuitTaskID：" + (s.taskId > 0 ? s.taskId : "无")
                + "    动态任务 DynamicSkinSuitTaskID：" + (s.dynTaskId > 0 ? s.dynTaskId : "无"), 430, 296, 740, 4, M2Draw.TEXT, 1f);
        M2Draw.wrapped(b, fonts.body, "原版奖励可领取状态由服务端下发的 TaskItem.CanGetReward 决定，且具体任务条件公式不在本地 SkinSuitConf 内。离线 Demo 不连接服务端、不伪造“可领取/领取成功”，因此本页只展示任务 ID、本地进度和状态占位。",
                430, 390, 740, 5, M2Draw.MUTED, 1f);
        btn(b, "closeReward", "关闭奖励面板", 650, 610, 260, 44, false, true);
    }

    private void drawPoster(Batch b) {
        Suit s = selectedSuit;
        header(b, "组合海报 · " + s.name, "GeneralSkinGroupMaxWindow · 官方海报分层 + PosX/PosY/Zorder + _1/_2 拥有态");
        btn(b, "posterBack", "返回套装详情", 36, 104, 180, 40, false, true);
        M2Draw.rect(b, white, 60, 154, 1480, 674, new Color(0.09f, 0.12f, 0.19f, 1f));
        M2Draw.border(b, white, 60, 154, 1480, 674, M2Draw.GOLD, 2f);
        s.poses.sort(Comparator.comparingInt(p -> p.getInt("Zorder", 0)));
        lastPosterPositions = s.poses.size(); lastPosterDrawn = 0;
        String groupBase = "res/assets/runtime/window/skinCollect/group/" + s.id + "/";
        boolean officialReady = hasOfficialGroupLayers(s);
        TextureRegion bgTex = officialReady ? images.region(groupBase + "bg.jpg") : null;
        lastPosterMode = officialReady ? "official_group_layers" : "fallback_portrait_mosaic";
        if (officialReady && bgTex != null) {
            float cw = 1168f, ch = 657f, cx = (1600f - cw) / 2f, cy = 160f, sc = cw / 1600f;
            b.flush();
            Gdx.gl.glEnable(com.badlogic.gdx.graphics.GL20.GL_SCISSOR_TEST);
            Gdx.gl.glScissor((int) cx, (int) (900f - cy - ch), (int) cw, (int) ch);
            M2Draw.imageExact(b, bgTex, cx, cy, cw, ch);
            for (JsonValue p : s.poses) {
                int skinId = p.getInt("SkinID", 0);
                boolean own = skins.hasForeverSimulated(skins.bySkinId.get(skinId));
                TextureRegion ri = images.region(groupBase + skinId + "_" + (own ? "1" : "2") + ".png");
                if (ri == null) ri = images.region(groupBase + skinId + "_" + (own ? "2" : "1") + ".png");
                if (ri != null) {
                    M2Draw.imageExact(b, ri, cx + p.getInt("PosX", 0) * sc, cy + p.getInt("PosY", 0) * sc,
                            ri.getRegionWidth() * sc, ri.getRegionHeight() * sc);
                    lastPosterDrawn++;
                }
            }
            TextureRegion ti = images.region(groupBase + "title.png");
            if (ti != null) M2Draw.imageExact(b, ti, cx + 29f * sc, cy + 17f * sc, ti.getRegionWidth() * sc, ti.getRegionHeight() * sc);
            b.flush();
            Gdx.gl.glDisable(com.badlogic.gdx.graphics.GL20.GL_SCISSOR_TEST);
            M2Draw.text(b, fonts.small, "官方分层原比例合成 · Zorder 升序 · 亮彩(_1)=本地模拟永久拥有、暗色(_2)=未拥有 · 图层 "
                    + lastPosterDrawn + "/" + lastPosterPositions, 236, 832, M2Draw.GOLD);
        } else {
            int minX = s.poses.stream().mapToInt(p -> p.getInt("PosX", 0)).min().orElse(0);
            int maxX = s.poses.stream().mapToInt(p -> p.getInt("PosX", 0)).max().orElse(1200);
            int minY = s.poses.stream().mapToInt(p -> p.getInt("PosY", 0)).min().orElse(0);
            int maxY = s.poses.stream().mapToInt(p -> p.getInt("PosY", 0)).max().orElse(600);
            for (JsonValue p : s.poses) {
                float px = 180 + (p.getInt("PosX", 0) - minX) / (float) Math.max(1, maxX - minX) * 1180;
                float py = 250 + (p.getInt("PosY", 0) - minY) / (float) Math.max(1, maxY - minY) * 430;
                M2Draw.rect(b, white, px - 52, py - 62, 104, 126, new Color(0.20f, 0.18f, 0.25f, 0.9f));
                TextureRegion ri = posterImage(p.getInt("SkinID", 0));
                if (ri != null) { M2Draw.image(b, ri, px - 50, py - 64, 100, 126); lastPosterDrawn++; }
            }
            M2Draw.text(b, fonts.small, "该套装海报分层未离线预置（完整分层预置：2018 时欢岁好 / 2027 景星庆云），显示立绘坐标回退 · 图层 "
                    + lastPosterDrawn + "/" + lastPosterPositions, 236, 832, M2Draw.MUTED);
        }
    }

    @Override
    public boolean handleBack() {
        if (showPoster) { showPoster = false; return true; }
        if (showReward) { showReward = false; return true; }
        if (selectedSuit != null) { selectedSuit = null; page = 0; return true; }
        if (storySuitListMode) { storySuitListMode = false; tab = "story"; return true; }
        host.closeM2(); return true;
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) { host.closeM2(); return; }
        if (id.startsWith("tab:")) { tab = id.substring(4); page = 0; selectedSuit = null; showPoster = false; showReward = false; storySuitListMode = false; return; }
        if ("prev".equals(id)) { page = Math.max(0, page - 1); return; }
        if ("next".equals(id)) { page++; return; }
        if (id.startsWith("suit:")) { openSuit(findSuit(Integer.parseInt(id.substring(5)))); return; }
        if (id.startsWith("story:")) { showStorySuits(Integer.parseInt(id.substring(6))); return; }
        if ("storyBack".equals(id)) { storySuitListMode = false; tab = "story"; selectedSuit = null; return; }
        if ("suitBack".equals(id)) { selectedSuit = null; showPoster = false; showReward = false; page = 0; return; }
        if ("poster".equals(id) && selectedSuit != null && filled(selectedSuit)) { showPoster = true; return; }
        if ("posterBack".equals(id)) { showPoster = false; return; }
        if ("reward".equals(id)) { showReward = !showReward; return; }
        if ("closeReward".equals(id)) { showReward = false; return; }
        if (id.startsWith("suitSkin:")) { host.openM2("skin", "item:" + id.substring(9)); return; }
    }

    public int crossCheckSampleItemId() {
        for (Suit s : suits) {
            if (!filled(s)) continue;
            for (int[] it : s.skinItems) if (skins.byItemId.get(it[1]) != null) return it[1];
        }
        return suits.isEmpty() || suits.get(0).skinItems.isEmpty() ? 0 : suits.get(0).skinItems.get(0)[1];
    }

    private String posterButtonLabel(Suit s) { return hasOfficialGroupLayers(s) ? "查看官方海报" : "立绘拼贴预览"; }

    private boolean hasOfficialGroupLayers(Suit s) {
        if (s == null) return false;
        String base = "res/assets/runtime/window/skinCollect/group/" + s.id + "/";
        if (!images.exists(base + "bg.jpg") || !images.exists(base + "title.png")) return false;
        for (JsonValue p : s.poses) {
            int skinId = p.getInt("SkinID", 0);
            if (!images.exists(base + skinId + "_1.png") && !images.exists(base + skinId + "_2.png")) return false;
        }
        return true;
    }

    private Suit findSuit(int id) { for (Suit s : suits) if (s.id == id) return s; return null; }
    private void openSuit(Suit s) { selectedSuit = s; page = 0; showPoster = false; showReward = false; }

    private void showStorySuits(int storyId) {
        Story st = storyById.get(storyId);
        if (st == null || st.suits.isEmpty()) { status = "故事组暂无套装"; return; }
        activeStoryId = storyId; storySuitListMode = true;
        selectedSuit = null; showPoster = false; showReward = false; page = 0;
        status = "故事「" + st.name + "」共 " + st.suits.size() + " 套（点击套装卡进入详情）";
    }

    private void cap(String n) { shot(n); screenshots.add(n); }

    @Override
    public Map<String, Object> tickAuto() {
        ticks++;
        if (ticks == 3) {
            List<Suit> tr = tabSuits("treasure"), bi = tabSuits("biography");
            lastMetrics.put("suitsTotal", suits.size());
            lastMetrics.put("storyGroups", stories.size());
            lastMetrics.put("posRows", posCountBySuit.values().stream().mapToInt(Integer::intValue).sum());
            lastMetrics.put("treasureTimeVisible", tr.size());
            lastMetrics.put("biographyTimeVisible", bi.size());
            lastMetrics.put("biographyRawSSTTBiography", suits.stream().filter(this::isBiography).count());
            long icon80 = suits.stream().filter(s -> images.exists("res/assets/runtime/window/skinCollect/80x80/" + s.resource + ".png")).count();
            lastMetrics.put("suitOfficial80x80IconLocal", icon80 + "/" + suits.size());
            lastMetrics.put("suitIconFallbackNote", "Resource=2033 官方 CDN 80x80 返回 404，卡片回退该套装首皮肤立绘");
            lastMetrics.put("officialPosterReadySuitCount", suits.stream().filter(this::hasOfficialGroupLayers).count());
        }
        if (ticks == 5) cap("01_collect_treasure.png");
        if (ticks == 8) onButton("tab:biography");
        if (ticks == 12) { cap("02_collect_biography.png"); page = 0; }
        if (ticks == 15) onButton("tab:story");
        if (ticks == 19) cap("03_collect_story.png");
        Story firstStory = stories.stream().filter(s -> !s.suits.isEmpty()).max(Comparator.comparingInt(s -> s.suits.size())).orElse(stories.get(0));
        if (ticks == 22) {
            showStorySuits(firstStory.id);
            lastMetrics.put("storySuitListShown", storySuitListMode && selectedSuit == null);
            lastMetrics.put("storySuitListStory", firstStory.id + ":" + firstStory.name);
            lastMetrics.put("storySuitListCount", firstStory.suits.size());
            lastMetrics.put("storySuitListCountMatches", firstStory.suits.size() > 1 && selectedSuit == null && storySuitListMode);
        }
        if (ticks == 25) {
            cap("04_collect_story_suit_list.png");
            // 从故事列表进首个套装再返回，验证回到故事列表而非丢状态
            Suit first = firstStory.suits.stream().sorted(Comparator.comparingInt(s -> s.sortId)).findFirst().orElse(firstStory.suits.get(0));
            onButton("suit:" + first.id);
            boolean enteredDetail = selectedSuit != null && selectedSuit.id == first.id;
            onButton("suitBack");
            boolean backToList = storySuitListMode && selectedSuit == null;
            handleBack(); // 返回故事长卷
            boolean backToCanvas = !storySuitListMode && selectedSuit == null && "story".equals(tab);
            lastMetrics.put("storyDetailBackToListPass", enteredDetail && backToList);
            lastMetrics.put("storyListBackToCanvasPass", backToCanvas);
        }
        if (ticks == 28) {
            selectedSuit = null; showPoster = false; storySuitListMode = false;
            Suit best = suits.stream().filter(this::filled).max(Comparator.comparingInt(s -> s.poses.size())).orElse(suits.get(0));
            openSuit(best);
        }
        if (ticks == 32) {
            cap("05_collect_suit_detail.png");
            lastMetrics.put("selectedSuit", selectedSuit.id + ":" + selectedSuit.name);
            lastMetrics.put("selectedSuitProgress", curValue(selectedSuit) + "/" + selectedSuit.max);
            lastMetrics.put("selectedSuitFilled", filled(selectedSuit));
            lastMetrics.put("selectedSuitPosRows", selectedSuit.poses.size());
            lastMetrics.put("selectedSuitPosterButtonLabel", posterButtonLabel(selectedSuit));
            Suit unfilledOrNoGroup = suits.stream().filter(s -> !hasOfficialGroupLayers(s)).findFirst().orElse(selectedSuit);
            lastMetrics.put("nonPresetPosterButtonLabel", posterButtonLabel(unfilledOrNoGroup));
        }
        if (ticks == 35) { if (filled(selectedSuit)) showPoster = true; }
        if (ticks == 39) {
            cap("06_collect_poster.png");
            lastMetrics.put("posterMode", lastPosterMode);
            lastMetrics.put("posterPositionsDrawn", lastPosterPositions + " coords / " + lastPosterDrawn + " images loaded");
            lastMetrics.put("posterLoadedImages", lastPosterDrawn);
            showPoster = false; showReward = true;
        }
        if (ticks == 43) {
            cap("07_collect_reward_placeholder.png");
            lastMetrics.put("rewardOfflineNoFakeClaim", true);
            lastMetrics.put("sharedSkinCardComponent", "SkinCardRenderer.draw");
            boolean ok = suits.size() == 80 && stories.size() == 8
                    && lastMetrics.get("posRows").equals(766)
                    && (Long) lastMetrics.get("biographyRawSSTTBiography") == 7L
                    && lastPosterPositions > 0 && lastPosterDrawn == lastPosterPositions
                    && "official_group_layers".equals(lastPosterMode)
                    && Boolean.TRUE.equals(lastMetrics.get("storySuitListShown"))
                    && Boolean.TRUE.equals(lastMetrics.get("storySuitListCountMatches"))
                    && Boolean.TRUE.equals(lastMetrics.get("storyDetailBackToListPass"))
                    && Boolean.TRUE.equals(lastMetrics.get("storyListBackToCanvasPass"))
                    && !"立绘拼贴预览".equals(lastMetrics.get("selectedSuitPosterButtonLabel"))
                    && "立绘拼贴预览".equals(lastMetrics.get("nonPresetPosterButtonLabel"));
            lastMetrics.put("screenshots", screenshots);
            Map<String, Object> out = baseResult(ok);
            out.putAll(lastMetrics);
            return out;
        }
        return null;
    }
}
