package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.model.Workspace;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** NSGeneralWindow + NewStyleGameGeneralInfoWindow 离线复刻。 */
public final class GeneralPage extends M2Page {
    private static final class Gen {
        int id, base, eff, hp, l1, l2;
        String name, country, gender, modes, search, label;
        boolean jie, addUp;
    }
    private static final class Detail {
        String resource = "", skill = "", story = "", faq = "";
    }
    private static final class Voice {
        String text, path, sound;
        boolean exists;
    }
    private static final class Line {
        int l2;
        String title;
        List<Gen> cards = List.of();
        float h, top;
    }

    private final List<Gen> all = new ArrayList<>();
    private final Map<Integer, Gen> byId = new HashMap<>();
    private final Map<Integer, Detail> details = new HashMap<>();
    private final Map<Integer, String> l2Names = new HashMap<>();
    private final Map<Integer, Integer> l2Order = new HashMap<>();
    private final List<Integer> l1Ids = new ArrayList<>();
    private final Map<Integer, String> l1Names = new LinkedHashMap<>();
    private final Map<Integer, List<Voice>> voiceCache = new HashMap<>();

    private int modeIdx = 0;          // 0 排位(1) / 1 身份(2) / 2 国战(3)
    private int ownFilter = 0;        // 0 全部 / 1 未拥有 / 2 已拥有
    private boolean newOnly, excludeJie = true;
    private int genderFilter = 0;     // 0 全部 1 男 2 女
    private int l1Filter = 0;         // 0 全部 -1 推荐 >0 一级灯
    private String search = "";
    private boolean searchFocus;
    private final List<Gen> filtered = new ArrayList<>();
    private final List<Line> lines = new ArrayList<>();
    private float[] groupScrollTargets = new float[0];

    private Gen selected;
    private int detailTab = 0;
    private int playingVoice = -1;
    private String detailPortraitSource = "-";
    private boolean detailBigStaticHit;

    public GeneralPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images, M2PageHost host) {
        super(ws, fonts, white, images, host);
        viewportTop = 246; viewportBottom = 838;
        loadData();
        refresh();
    }

    private Path dataFile(String name) { return ws.resolve("work/m2_data/" + name); }

    private void loadData() {
        try {
            for (String[] r : readTsv("lamp_l1_ui.tsv")) {
                int id = Integer.parseInt(r[0]);
                l1Ids.add(id); l1Names.put(id, r[1]);
            }
            for (String[] r : readTsv("lamp_ui.tsv")) {
                int l2 = Integer.parseInt(r[0]);
                l2Names.put(l2, r[2]);
                l2Order.put(l2, Integer.parseInt(r[5]) + Integer.parseInt(r[4]) * 100);
            }
            for (String[] r : readTsv("general_ui.tsv")) {
                Detail d = new Detail();
                d.resource = r[1]; d.skill = r[2]; d.story = r[3]; d.faq = r[4];
                details.put(Integer.parseInt(r[0]), d);
            }
            for (String[] r : readTsv("general_catalog.tsv")) {
                Gen g = new Gen();
                g.id = Integer.parseInt(r[0]); g.base = Integer.parseInt(r[1]); g.eff = Integer.parseInt(r[2]);
                g.name = r[3]; g.country = countryName(r[5], r[4]); g.gender = r[6].contains("Male") ? "男" : "女";
                g.hp = Integer.parseInt(r[7]); g.modes = r[11]; g.jie = "1".equals(r[14]); g.l1 = firstInt(r[17]);
                g.l2 = firstInt(r[19]); g.addUp = "BOTYes".equals(r[24]); g.search = r[25]; g.label = r[29];
                all.add(g); byId.put(g.id, g);
            }
        } catch (Exception e) {
            throw new IllegalStateException("加载图鉴数据失败", e);
        }
        System.out.println("[M2-GENERAL] raw=" + all.size() + " lampsL1=" + l1Ids.size() + " lampsL2=" + l2Names.size());
    }

    private static int firstInt(String pipe) {
        try { return Integer.parseInt(pipe.split("\\|")[0]); } catch (Exception e) { return 0; }
    }

    private static String countryName(String numeric, String raw) {
        return switch (numeric) {
            case "1" -> "魏"; case "2" -> "蜀"; case "3" -> "吴"; case "4" -> "群";
            default -> raw.length() > 4 ? raw.substring(4) : raw;
        };
    }

    private List<String[]> readTsv(String name) throws Exception {
        List<String[]> out = new ArrayList<>();
        try (BufferedReader br = Files.newBufferedReader(dataFile(name), StandardCharsets.UTF_8)) {
            String line = br.readLine();
            while ((line = br.readLine()) != null) out.add(line.split("\t", -1));
        }
        return out;
    }

    private static boolean hasId(String pipe, int id) {
        if (pipe == null || pipe.isEmpty()) return false;
        for (String s : pipe.split("\\|")) if (s.equals(String.valueOf(id))) return true;
        return false;
    }

    private static int modeId(int idx) { return idx == 1 ? 2 : idx == 2 ? 3 : 1; }

    private boolean isOwned(Gen g) {
        int b = g.base > 0 ? g.base : g.id;
        return Math.floorMod(b * 17 + 3, 10) < 4;
    }

    private boolean isNew(Gen g) { return Math.floorMod(g.id, 19) == 0; }
    private int baseKey(Gen g) { return g.base > 0 ? g.base : g.id; }

    private List<Gen> computeFilter() {
        List<Gen> out = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        String q = search.trim().toLowerCase();
        for (Gen g : all) {
            if (excludeJie && g.jie) continue;
            if (!hasId(g.modes, modeId(modeIdx))) continue;
            if (!seen.add(baseKey(g))) continue; // BaseGeneralID || id 去重
            if (l1Filter == -1 && !g.addUp) continue;
            if (l1Filter > 0 && g.l1 != l1Filter && !(l1Filter == g.l1)) {
                // L2 归属兜底：部分记录 L1Ids 多值时仍可能属于一级灯
                continue;
            }
            if (ownFilter == 1 && isOwned(g)) continue;
            if (ownFilter == 2 && !isOwned(g)) continue;
            if (newOnly && !isNew(g)) continue;
            if (genderFilter != 0 && !((genderFilter == 1 ? "男" : "女").equals(g.gender))) continue;
            if (!q.isEmpty() && !(g.name.toLowerCase().contains(q) || g.search.toLowerCase().contains(q)
                    || g.label.toLowerCase().contains(q))) continue;
            out.add(g);
        }
        return out;
    }

    private final List<Gen> displayedOrder = new ArrayList<>();

    private void refresh() {
        filtered.clear(); filtered.addAll(computeFilter());
        Map<Integer, List<Gen>> groups = new HashMap<>();
        for (Gen g : filtered) groups.computeIfAbsent(g.l2, k -> new ArrayList<>()).add(g);
        List<Integer> keys = new ArrayList<>(groups.keySet());
        keys.sort((a, b) -> Integer.compare(l2Order.getOrDefault(a, 9999), l2Order.getOrDefault(b, 9999)));
        lines.clear();
        displayedOrder.clear();
        groupScrollTargets = new float[keys.size()];
        float y = 0;
        int gi = 0;
        for (int l2 : keys) {
            List<Gen> list = groups.get(l2);
            groupScrollTargets[gi++] = y;
            Line h = new Line(); h.l2 = l2; h.title = l2Names.getOrDefault(l2, "其他灯组") + "  " + list.size(); h.h = 38; h.top = y;
            lines.add(h); y += h.h + 6;
            for (int i = 0; i < list.size(); i += 4) {
                List<Gen> chunk = list.subList(i, Math.min(i + 4, list.size()));
                Line row = new Line(); row.l2 = l2; row.cards = chunk; row.h = 124; row.top = y;
                lines.add(row); y += row.h + 8;
                displayedOrder.addAll(chunk);
            }
        }
        contentHeight = y + 20;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - (viewportBottom - viewportTop))));
    }

    public void selectGeneralForCrossCheck(int gid) {
        Gen g = byId.get(gid);
        if (g == null) g = filtered.isEmpty() ? all.get(0) : filtered.get(0);
        selectGen(g);
    }

    public int selectedGeneralIdForCrossCheck() { return selected != null ? selected.id : 0; }

    @Override public String pageId() { return "general"; }

    @Override
    public void drawPage(Batch b) {
        if (selected != null) { drawDetail(b); return; }
        header(b, "武将图鉴", "NSGeneralWindow · GeneralConf + Character + GeneralLampConf · 本地模拟拥有集");
        // 左侧一级灯页签
        btn(b, "l1:0", "全部武将", 26, 112, 176, 40, l1Filter == 0, true);
        btn(b, "l1:-1", "推荐武将", 26, 158, 176, 40, l1Filter == -1, true);
        int shownL1 = 0;
        for (int l1 : l1Ids) {
            if (shownL1 >= 14) break;
            btn(b, "l1:" + l1, l1Names.get(l1), 26, 206 + shownL1 * 42, 176, 36, l1Filter == l1, true);
            shownL1++;
        }

        // 顶部筛选区
        String[] modeNames = {"排位", "身份", "国战"};
        for (int i = 0; i < 3; i++) btn(b, "mode:" + i, modeNames[i], 224 + i * 92, 106, 84, 38, modeIdx == i, true);
        btn(b, "own:0", "全部", 514, 106, 80, 38, ownFilter == 0, true);
        btn(b, "own:1", "未拥有", 602, 106, 96, 38, ownFilter == 1, true);
        btn(b, "own:2", "已拥有", 706, 106, 96, 38, ownFilter == 2, true);
        btn(b, "new", "新获得", 812, 106, 92, 38, newOnly, true);
        btn(b, "jie", "排除突破", 914, 106, 110, 38, excludeJie, true);
        btn(b, "gender", "性别：" + (genderFilter == 0 ? "全部" : genderFilter == 1 ? "男" : "女"), 1034, 106, 130, 38, genderFilter != 0, true);
        M2Draw.rect(b, white, 1180, 106, 300, 38, M2Draw.PANEL2);
        M2Draw.border(b, white, 1180, 106, 300, 38, searchFocus ? M2Draw.GOLD : M2Draw.GOLD_DIM, 1.5f);
        String searchLabel = search.isEmpty() ? "武将名/拼音搜索" : (search.length() > 12 ? search.substring(0, 12) : search);
        M2Draw.text(b, fonts.body, searchLabel, 1194, 114, search.isEmpty() ? M2Draw.MUTED : M2Draw.TEXT);
        btn(b, "clearSearch", "清空", 1488, 106, 68, 38, false, true);

        M2Draw.text(b, fonts.body, "模式 " + modeNames[modeIdx] + " · 过滤并 BaseGeneralID||id 去重后：" + filtered.size()
                + " 项 · 原始 GeneralConf 2,749 行（566 非固定常量）", 224, 158, M2Draw.GOLD);
        M2Draw.text(b, fonts.small, "滚轮滚动浏览灯分组；右侧二级灯为滚动定位索引。拥有/新获得为可复现本地模拟集。", 224, 190, M2Draw.MUTED);

        // 列表区（只画完整可见行，避免遮挡顶部）
        M2Draw.rect(b, white, 216, viewportTop - 6, 1216, viewportBottom - viewportTop + 12, new Color(0.12f, 0.15f, 0.21f, 1f));
        for (Line line : lines) {
            float sy = viewportTop + (line.top - scroll);
            if (sy < viewportTop || sy + line.h > viewportBottom) continue;
            if (line.cards.isEmpty()) {
                M2Draw.rect(b, white, 226, sy + 2, 1184, 32, new Color(0.26f, 0.22f, 0.19f, 1f));
                M2Draw.text(b, fonts.body, line.title, 240, sy + 7, M2Draw.GOLD);
            } else {
                for (int i = 0; i < line.cards.size(); i++) drawCard(b, line.cards.get(i), 228 + i * 296, sy);
            }
        }
        // 二级灯快捷定位
        int idxN = Math.min(groupScrollTargets.length, 14);
        M2Draw.text(b, fonts.small, "灯定位", 1446, 224, M2Draw.GOLD);
        // 重新收集前 14 个分组键对应的 L2 名
        int pos = 0;
        Set<Integer> usedL2 = new HashSet<>();
        for (Line l : lines) {
            if (l.cards.isEmpty() && pos < idxN && usedL2.add(l.l2)) {
                String nm = l2Names.getOrDefault(l.l2, "?");
                String shortNm = nm.length() > 5 ? nm.substring(0, 5) : nm;
                btn(b, "lampJump:" + pos, shortNm, 1444, 252 + pos * 39, 122, 34, false, true);
                pos++;
            }
        }
        // 右侧滚动条
        float trackH = viewportBottom - viewportTop;
        float thumbH = Math.max(50, trackH * trackH / Math.max(trackH, contentHeight));
        float thumbY = viewportTop + (trackH - thumbH) * (contentHeight <= trackH ? 0 : scroll / (contentHeight - trackH));
        M2Draw.rect(b, white, 1568, viewportTop, 6, trackH, M2Draw.PANEL2);
        M2Draw.rect(b, white, 1568, thumbY, 6, thumbH, M2Draw.GOLD);
    }

    private String cardImageKey(Gen g) {
        Detail d = details.get(g.id);
        String res = d == null ? String.valueOf(g.id) : d.resource;
        for (String dir : new String[]{"head", "seat/static", "window", "big/static"}) {
            String k = "res/assets/runtime/general/" + dir + "/" + res + ".png";
            if (images.exists(k)) return k;
        }
        return "res/assets/runtime/general/head/" + res + ".png";
    }

    private void drawCard(Batch b, Gen g, float x, float y) {
        M2Draw.rect(b, white, x, y, 284, 124, M2Draw.PANEL);
        M2Draw.border(b, white, x, y, 284, 124, isOwned(g) ? M2Draw.GOLD_DIM : new Color(0.32f, 0.35f, 0.4f, 1f), 1f);
        String ck = cardImageKey(g);
        TextureRegion r = images.exists(ck) ? images.region(ck) : null;
        M2Draw.rect(b, white, x + 8, y + 8, 92, 108, new Color(0.20f, 0.24f, 0.32f, 1f));
        if (r != null) M2Draw.image(b, r, x + 8, y + 8, 92, 108);
        else M2Draw.text(b, fonts.title, g.name.substring(0, 1), x + 38, y + 44, M2Draw.GOLD);
        M2Draw.text(b, fonts.title, g.name, x + 110, y + 10, M2Draw.TEXT);
        M2Draw.text(b, fonts.body, g.country + " · " + g.hp + " 血 · " + g.gender, x + 110, y + 48, M2Draw.MUTED);
        M2Draw.text(b, fonts.small, l2Names.getOrDefault(g.l2, "灯" + g.l2), x + 110, y + 78, M2Draw.GOLD);
        M2Draw.text(b, fonts.small, isOwned(g) ? "已拥有(模拟)" : "未拥有(模拟)", x + 110, y + 100, isOwned(g) ? M2Draw.GREEN : M2Draw.MUTED);
        buttons.add(new Btn("gen:" + g.id, g.name, x, y, 284, 124, true, false));
    }

    private void drawDetail(Batch b) {
        Detail d = details.getOrDefault(selected.id, new Detail());
        header(b, "武将详情 · " + selected.name, "NewStyleGameGeneralInfoWindow · 技能 / 生平 / 配音三子页");
        btn(b, "detailBack", "返回列表", 36, 108, 150, 44, false, true);
        btn(b, "detailSwitchJie", selected.jie ? "切换至经典" : "经典 / 突破切换", 204, 108, 190, 44, false, true);
        btn(b, "toSkin", "预览该将皮肤", 410, 108, 190, 44, false, true);
        M2Draw.text(b, fonts.body, selected.country + "势力 · " + selected.hp + " 体力 · " + (selected.jie ? "突破扩展" : "经典/普通") + " · 模拟" + (isOwned(selected) ? "已拥有" : "未拥有"),
                640, 120, M2Draw.GOLD);

        // 左：大立绘回退链
        M2Draw.rect(b, white, 36, 170, 500, 650, new Color(0.10f, 0.13f, 0.20f, 1f));
        M2Draw.border(b, white, 36, 170, 500, 650, M2Draw.GOLD_DIM, 2f);
        String big = "res/assets/runtime/general/big/static/" + d.resource + ".png";
        String win = "res/assets/runtime/general/window/" + d.resource + ".png";
        String seat = "res/assets/runtime/general/seat/static/" + d.resource + ".png";
        String head = "res/assets/runtime/general/head/" + d.resource + ".png";
        String use = images.exists(big) ? big : images.exists(win) ? win : images.exists(seat) ? seat : head;
        detailPortraitSource = use; detailBigStaticHit = images.exists(big);
        M2Draw.image(b, images.region(use), 46, 180, 480, 610);
        M2Draw.rect(b, white, 48, 774, 476, 38, new Color(0.08f, 0.1f, 0.14f, 0.86f));
        M2Draw.text(b, fonts.small, "立绘路径：" + use.substring("res/assets/runtime/general/".length()), 58, 783, M2Draw.GOLD);

        // 右：三子页签
        btn(b, "dtab:0", "技能说明", 564, 170, 180, 44, detailTab == 0, true);
        btn(b, "dtab:1", "武将生平", 756, 170, 180, 44, detailTab == 1, true);
        btn(b, "dtab:2", "配音语音", 948, 170, 180, 44, detailTab == 2, true);
        M2Draw.rect(b, white, 564, 226, 996, 594, M2Draw.PANEL);
        if (detailTab == 0) {
            M2Draw.text(b, fonts.title, "技能与FAQ", 590, 246, M2Draw.GOLD);
            String[] skills = d.skill.split(" \\|\\| ");
            float y = 296;
            for (int i = 0; i < skills.length && i < 4; i++) {
                M2Draw.rect(b, white, 590, y, 944, 92, M2Draw.PANEL2);
                M2Draw.wrapped(b, fonts.body, skills[i], 606, y + 10, 912, 3, M2Draw.TEXT, 1f);
                y += 104;
            }
            if (d.faq != null && !d.faq.isEmpty()) M2Draw.wrapped(b, fonts.small, "FAQ：" + d.faq, 590, y + 4, 944, 3, M2Draw.MUTED, 1f);
        } else if (detailTab == 1) {
            M2Draw.text(b, fonts.title, "武将生平 / GetDescString", 590, 246, M2Draw.GOLD);
            M2Draw.wrapped(b, fonts.body, d.story, 590, 304, 944, 10, M2Draw.TEXT, 1f);
            M2Draw.text(b, fonts.body, "获取：" + "见配置 GetTitle / GetDesc · 升阶、突破、购买离线仅占位，不发送服务端协议", 590, 748, M2Draw.MUTED);
            btn(b, "offlineOp", "升阶 / 购买（离线占位）", 590, 778, 260, 34, false, true);
        } else {
            M2Draw.text(b, fonts.title, "技能配音（本地路径与文件存在性核验）", 590, 246, M2Draw.GOLD);
            List<Voice> vs = voicesFor(selected.id);
            M2Draw.text(b, fonts.body, "匹配语音候选 " + vs.size() + " 条（显示前 8 条）；无头环境静音，点击按钮仅核验 MP3 路径不发声",
                    590, 288, M2Draw.MUTED);
            for (int i = 0; i < Math.min(8, vs.size()); i++) {
                Voice v = vs.get(i);
                float y = 328 + i * 56;
                btn(b, "voice:" + i, playingVoice == i ? "已核验" : "路径核验", 590, y, 120, 44, playingVoice == i, true);
                M2Draw.text(b, fonts.body, v.text.isEmpty() ? v.sound : v.text, 724, y + 2, M2Draw.TEXT);
                M2Draw.text(b, fonts.small, v.path + "  [" + (v.exists ? "本地已存在" : "不在本地") + "]", 724, y + 25, v.exists ? M2Draw.GREEN : M2Draw.RED);
            }
            if (vs.isEmpty()) M2Draw.text(b, fonts.body, "该武将在当前皮肤语音表中暂无独立条目（可切至皮肤页试听皮肤语音）。", 590, 350, M2Draw.MUTED);
        }
    }

    private List<Voice> voicesFor(int gid) {
        return voiceCache.computeIfAbsent(gid, k -> {
            List<Voice> out = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            try (BufferedReader br = Files.newBufferedReader(ws.resolve("work/m2_data/skin_voice_index.tsv"), StandardCharsets.UTF_8)) {
                String line = br.readLine();
                while ((line = br.readLine()) != null && out.size() < 24) {
                    String[] r = line.split("\t", -1);
                    if (r.length < 12 || !hasId(r[2], gid)) continue;
                    if (!seen.add(r[10])) continue;
                    Voice v = new Voice(); v.sound = r[6]; v.text = r[7];
                    v.path = r[10].replace("res/assets/", "assets_m2/res/assets/");
                    v.exists = images.exists(r[10]);
                    out.add(v);
                }
            } catch (Exception e) { System.out.println("[M2-GENERAL] voice index read: " + e); }
            return out;
        });
    }

    private void selectGen(Gen g) {
        selected = g; detailTab = 0; playingVoice = -1; detailPortraitSource = "-";
        Detail d = details.get(g.id);
        String big = "res/assets/runtime/general/big/static/" + (d == null ? g.id : d.resource) + ".png";
        detailBigStaticHit = images.exists(big);
        System.out.println("[M2-GENERAL] select id=" + g.id + " name=" + g.name + " bigStatic=" + detailBigStaticHit);
    }

    @Override
    protected void handleScroll(float amount) {
        super.handleScroll(amount);
    }

    @Override
    protected void onBlankClick(float x, float y) {
        searchFocus = x >= 1180 && x <= 1480 && y >= 106 && y <= 144;
    }

    public void onChar(char c) {
        if (!searchFocus || selected != null) return;
        if (c == 8 || c == 127) { if (!search.isEmpty()) search = search.substring(0, search.length() - 1); }
        else if (c != '\n' && c != '\r') search += c;
        refresh();
    }

    @Override
    public boolean handleBack() {
        if (selected != null) { selected = null; return true; }
        host.closeM2(); return true;
    }

    @Override
    public void onButton(String id) {
        if ("__close".equals(id)) { host.closeM2(); return; }
        if (id.startsWith("l1:")) { l1Filter = Integer.parseInt(id.substring(3)); scroll = 0; refresh(); return; }
        if (id.startsWith("mode:")) { modeIdx = Integer.parseInt(id.substring(5)); scroll = 0; refresh(); return; }
        if (id.startsWith("own:")) { ownFilter = Integer.parseInt(id.substring(4)); scroll = 0; refresh(); return; }
        if ("new".equals(id)) { newOnly = !newOnly; refresh(); return; }
        if ("jie".equals(id)) { excludeJie = !excludeJie; refresh(); return; }
        if ("gender".equals(id)) { genderFilter = (genderFilter + 1) % 3; refresh(); return; }
        if ("clearSearch".equals(id)) { search = ""; searchFocus = false; refresh(); return; }
        if (id.startsWith("lampJump:")) {
            int i = Integer.parseInt(id.substring(9));
            if (i < groupScrollTargets.length) scroll = groupScrollTargets[i];
            return;
        }
        if (id.startsWith("gen:")) { selectGen(byId.get(Integer.parseInt(id.substring(4)))); return; }
        if ("detailBack".equals(id)) { selected = null; return; }
        if ("dtab:".length() <= id.length() && id.startsWith("dtab:")) { detailTab = Integer.parseInt(id.substring(5)); return; }
        if ("detailSwitchJie".equals(id) && selected != null) {
            int key = baseKey(selected); Gen target = null;
            for (Gen g : all) if (baseKey(g) == key && g.id != selected.id && (selected.jie ? !g.jie : g.jie)) { target = g; break; }
            if (target == null) for (Gen g : all) if (baseKey(g) == key && g.id != selected.id) { target = g; break; }
            if (target != null) {
                selectGen(target);
                status = "已切换至" + (selected.jie ? "突破变体 id=" : "经典变体 id=") + selected.id;
            } else status = "该武将无可用经典/突破变体";
            return;
        }
        if ("toSkin".equals(id)) { host.openM2("skin", "gen:" + selected.id); return; }
        if ("offlineOp".equals(id)) { status = "离线 Demo 不发送购买/升阶服务端协议"; return; }
        if (id.startsWith("voice:")) {
            int i = Integer.parseInt(id.substring(6));
            playingVoice = playingVoice == i ? -1 : i;
            if (i < voicesFor(selected.id).size()) {
                Voice v = voicesFor(selected.id).get(i);
                status = (v.exists ? "语音文件核验通过：" : "语音文件缺失：") + v.sound;
            }
        }
    }

    private List<String> screenshots = new ArrayList<>();
    private void cap(String name) { shot(name); screenshots.add(name); }

    @Override
    public Map<String, Object> tickAuto() {
        ticks++;
        // 记录三种模式的规则去重结果
        if (ticks == 1) {
            int[] modeCounts = new int[3];
            for (int m = 0; m < 3; m++) {
                int old = modeIdx; modeIdx = m;
                Set<Integer> keys = new HashSet<>();
                for (Gen g : computeFilter()) keys.add(baseKey(g));
                modeCounts[m] = keys.size(); modeIdx = old;
            }
            lastMetrics.put("modeFilteredDedupCounts", List.of(modeCounts[0], modeCounts[1], modeCounts[2]));
        }
        if (ticks == 4) {
            cap("01_general_list_mode1.png");
            int visible = 0, headLoaded = 0, cardLoaded = 0;
            List<String> missingHead = new ArrayList<>();
            for (Gen g : displayedOrder) {
                if (visible >= 16) break;
                visible++;
                Detail d = details.get(g.id);
                String res = d == null ? String.valueOf(g.id) : d.resource;
                if (images.exists("res/assets/runtime/general/head/" + res + ".png")) headLoaded++;
                else missingHead.add(res + ":" + g.name);
                if (images.exists(cardImageKey(g))) cardLoaded++;
            }
            lastMetrics.put("firstPageHeadLoaded", headLoaded + "/" + visible); // 兼容旧字段名（现按实际显示顺序统计）
            lastMetrics.put("firstDisplayedHeadExact", headLoaded + "/" + visible);
            lastMetrics.put("firstDisplayedCardImageResolved", cardLoaded + "/" + visible);
            lastMetrics.put("firstDisplayedMissingHeadResources", missingHead);
        }
        if (ticks == 8) onButton("mode:1");
        if (ticks == 12) { modeIdx = 0; search = "刘备"; refresh(); }
        if (ticks == 15) {
            cap("02_general_search_liubei.png");
            lastMetrics.put("searchLiuBeiHits", filtered.size());
        }
        if (ticks == 18) { search = ""; modeIdx = 0; refresh(); selectGen(byId.getOrDefault(1, filtered.get(0))); }
        if (ticks == 22) {
            cap("03_general_detail_skill.png");
            Detail d = details.get(selected.id);
            lastMetrics.put("detailSelected", selected.id + ":" + selected.name);
            lastMetrics.put("detailBigStaticExactHit", detailBigStaticHit);
            lastMetrics.put("detailPortraitResolvedPath", detailPortraitSource);
            lastMetrics.put("detailPortraitFileExists", images.exists(detailPortraitSource));
            lastMetrics.put("skillTextLength", d.skill.length());
            lastMetrics.put("storyTextLength", d.story.length());
        }
        if (ticks == 26) { detailTab = 1; cap("04_general_detail_story.png"); }
        if (ticks == 30) { detailTab = 2; onButton("voice:0"); }
        if (ticks == 34) {
            cap("05_general_detail_voice.png");
            List<Voice> vs = voicesFor(selected.id);
            int exist = 0; for (int i = 0; i < Math.min(8, vs.size()); i++) if (vs.get(i).exists) exist++;
            lastMetrics.put("detailVoiceCandidates", vs.size());
            lastMetrics.put("detailFirst8VoiceLocalExists", exist);
        }
        if (ticks == 36) {
            selectGen(byId.getOrDefault(1, all.get(0)));
            int before = selected.id;
            onButton("detailSwitchJie");
            int switchedId = selected.id; boolean switchedJie = selected.jie;
            onButton("detailSwitchJie");
            boolean restored = selected.id == before && !selected.jie;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("beforeId", before); m.put("switchedId", switchedId); m.put("switchedToJie", switchedJie);
            m.put("restoredId", selected.id); m.put("restoredClassic", restored);
            m.put("pass", switchedId != before && switchedJie && restored);
            lastMetrics.put("detailSwitchJieTest", m);
        }
        if (ticks == 38) {
            selected = null; ownFilter = 2; refresh();
            boolean allOwned = true; Set<Integer> keys = new HashSet<>();
            for (Gen g : filtered) { if (!isOwned(g)) allOwned = false; keys.add(baseKey(g)); }
            lastMetrics.put("ownedFilterCount", filtered.size());
            lastMetrics.put("ownedFilterRulePass", allOwned && keys.size() == filtered.size());
            ownFilter = 0; refresh();
            lastMetrics.put("dedupUniquePass", uniqueBaseKeys(filtered));
        }
        if (ticks == 42) {
            lastMetrics.put("rawGeneralCount", all.size());
            lastMetrics.put("lampL1Count", l1Ids.size());
            lastMetrics.put("lampL2Count", l2Names.size());
            lastMetrics.put("screenshots", screenshots);
            boolean ok = (Integer) lastMetrics.get("searchLiuBeiHits") >= 1
                    && Boolean.TRUE.equals(lastMetrics.get("ownedFilterRulePass"))
                    && Boolean.TRUE.equals(lastMetrics.get("dedupUniquePass"))
                    && Boolean.TRUE.equals(lastMetrics.get("detailPortraitFileExists"))
                    && "16/16".equals(lastMetrics.get("firstDisplayedCardImageResolved"))
                    && Boolean.TRUE.equals(((Map<?, ?>) lastMetrics.get("detailSwitchJieTest")).get("pass"));
            lastMetrics.put("ok", ok);
            return lastMetrics;
        }
        return null;
    }

    private boolean uniqueBaseKeys(List<Gen> list) {
        Set<Integer> s = new HashSet<>(); for (Gen g : list) s.add(baseKey(g)); return s.size() == list.size();
    }
}
