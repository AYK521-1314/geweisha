package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.sgsreplica.core.sgs.ai.StandardHeroes;
import com.sgsreplica.core.sgs.model.Hero;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 武将谱与皮肤页：core 26 名标准武将 + APK 内置武将库（heroes/index.tsv，2,200+ 名）。
 *
 * <p>标准 26 将可真实对局；武将库其余条目为图鉴与皮肤原画，分页浏览，每页纹理独立加载并在翻页时释放。
 */
final class CodexView {
    private static final String[][] PINYIN = {
        {"liubei", "guanyu", "zhangfei", "zhugeliang", "zhaoyun", "machao", "huangyueying"},
        {"tw_sunquan", "ganning", "lvmeng", "huanggai", "zhouyu", "daqiao", "luxun"},
        {"sp_sunshangxiang", "caocao", "simayi", "xiahoudun", "zhangliao", "xuchu", "guojia"},
        {"zhenji", "huatuo", "lvbu", "diaochan", "huaxiong"}
    };
    private static final String[][] SKILLS = {
        {"仁德", "激将"}, {"武圣"}, {"咆哮"}, {"观星", "空城"}, {"龙胆"}, {"马术", "铁骑"}, {"集智", "奇才"},
        {"制衡", "救援"}, {"奇袭"}, {"克己"}, {"苦肉"}, {"英姿", "反间"}, {"国色", "流离"}, {"谦逊", "连营"},
        {"枭姬", "结姻"}, {"奸雄", "护驾"}, {"反馈", "鬼才"}, {"刚烈"}, {"突袭"}, {"裸衣"}, {"天妒", "遗计"},
        {"洛神", "倾国"}, {"急救", "青囊"}, {"无双"}, {"闭月", "离间"}, {"耀武"}
    };
    private static final String[] COUNTRY_NAME = {"", "魏", "蜀", "吴", "群"};
    private static final Color[] COUNTRY_COLOR = {
        Color.GRAY, new Color(0x5a7fb8ff), new Color(0xb85a52ff), new Color(0x5f9a8cff), new Color(0x9a8fb0ff)
    };
    private static final String BASE = "Mogara__QQunyingce-v2/image/generals/";
    private static final String LIB_TSV = "heroes/index.tsv";
    private static final int PER_PAGE = 28;
    private static final int COLS = 7;

    /** 一条可浏览的武将（core 标准将或武将库条目）。 */
    private static final class Entry {
        int coreIndex = -1;
        int hp;
        String id, name, faction, skills, art;
    }

    private final AndroidHallGame g;
    private final UiKit ui;
    private final BitmapFont f;
    private final List<Hero> heroes = new ArrayList<>();
    private final List<Entry> entries = new ArrayList<>();
    private final Map<Integer, String> pinyin = new HashMap<>();
    private int page = 0;
    private int selected = 0;
    private float skinFade = 0f;

    /** 当前页立绘纹理（翻页整体释放，避免 2,000+ 张贴图常驻显存）。 */
    private final Map<String, Texture> pageTex = new HashMap<>();

    CodexView(AndroidHallGame game) {
        this.g = game;
        this.ui = game.ui;
        this.f = game.bodyFont;
        try {
            heroes.addAll(StandardHeroes.all());
        } catch (Throwable t) {
            Gdx.app.error("Geweisha", "load heroes failed", t);
        }
        int idx = 0;
        for (String[] row : PINYIN) {
            for (String p : row) {
                if (idx < heroes.size()) pinyin.put(idx, p);
                idx++;
            }
        }
        for (int i = 0; i < heroes.size(); i++) {
            Hero h = heroes.get(i);
            Entry e = new Entry();
            e.coreIndex = i;
            e.id = String.valueOf(h.getGeneralId());
            e.name = h.getName();
            e.faction = h.getCountry() == 0 ? "群" : COUNTRY_NAME[h.getCountry()];
            e.hp = h.getHpLimit();
            e.skills = joinSkills(skillsOf(h.getGeneralId()));
            entries.add(e);
        }
        loadLibrary();
    }

    private static String joinSkills(String[] sk) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < sk.length; i++) {
            if (i > 0) sb.append(" · ");
            sb.append(sk[i]);
        }
        return sb.toString();
    }

    private void loadLibrary() {
        try {
            if (!Gdx.files.internal(LIB_TSV).exists()) return;
            String[] lines = Gdx.files.internal(LIB_TSV).readString("UTF-8").split("\n");
            for (String line : lines) {
                String s = line.trim();
                if (s.isEmpty()) continue;
                String[] p = s.split("\t");
                if (p.length < 6) continue;
                Entry e = new Entry();
                e.id = p[0];
                e.name = p[1];
                e.faction = p[2];
                try {
                    e.hp = Integer.parseInt(p[3]);
                } catch (NumberFormatException ex) {
                    e.hp = 4;
                }
                e.skills = p[4].replace("，", " · ");
                e.art = p[5];
                entries.add(e);
            }
        } catch (Throwable t) {
            Gdx.app.error("Geweisha", "load hero library failed", t);
        }
    }

    /** 供 WebView 武将谱/皮肤鉴赏渲染：26 名标准武将 JSON（其余 2,200+ 由 heroes/index.js 提供）。 */
    public String heroesJson() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < heroes.size(); i++) {
            if (i > 0) sb.append(',');
            Hero h = heroes.get(i);
            String faction = h.getCountry() == 0 ? "群" : COUNTRY_NAME[h.getCountry()];
            String avatar = avatarPath(i);
            String card = cardPath(i);
            sb.append("{\"id\":").append(h.getGeneralId())
              .append(",\"name\":\"").append(esc(h.getName())).append('"')
              .append(",\"faction\":\"").append(faction).append('"')
              .append(",\"hp\":").append(h.getHpLimit())
              .append(",\"skills\":[");
            String[] sk = skillsOf(h.getGeneralId());
            for (int k = 0; k < sk.length; k++) {
                if (k > 0) sb.append(',');
                sb.append('"').append(esc(sk[k])).append('"');
            }
            sb.append("],\"avatar\":\"").append(avatar == null ? "" : "../" + avatar)
              .append("\",\"card\":\"").append(card == null ? "" : "../" + card)
              .append("\",\"skins\":").append(skinsJson(i)).append("}");
        }
        return sb.append(']').toString();
    }

    /** 皮肤原画清单（assets/skins/index.tsv：拼音\t数量\t标签,标签…）。 */
    private Map<String, String[]> skinLabels;

    private Map<String, String[]> loadSkinLabels() {
        if (skinLabels != null) return skinLabels;
        skinLabels = new HashMap<>();
        try {
            String[] lines = Gdx.files.internal("skins/index.tsv").readString("UTF-8").split("\n");
            for (String line : lines) {
                String s = line.trim();
                if (s.isEmpty()) continue;
                String[] parts = s.split("\t");
                if (parts.length < 3) continue;
                String[] labels = parts[2].split(",");
                if (labels.length > 0) skinLabels.put(parts[0], labels);
            }
        } catch (Throwable ignored) {
            // 无皮肤包时返回空，页面自动回退为「暂无皮肤原画」
        }
        return skinLabels;
    }

    private String skinsJson(int heroIndex) {
        String py = pinyin.get(heroIndex);
        if (py == null) return "[]";
        String[] labels = loadSkinLabels().get(py);
        if (labels == null) return "[]";
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < labels.length; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"file\":\"../skins/").append(py).append('/').append(i).append(".webp\"")
              .append(",\"label\":\"").append(esc(labels[i])).append("\"}");
        }
        return sb.append(']').toString();
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    int availableHeroPortraits() {
        int n = 0;
        for (int i = 0; i < heroes.size(); i++) {
            if (avatarPath(i) != null) n++;
        }
        return n;
    }

    /** 图鉴武将总数（26 标准将 + 武将库）。 */
    int totalHeroes() {
        return entries.size();
    }

    int libraryHeroes() {
        return Math.max(0, entries.size() - heroes.size());
    }

    /** 按 core generalId（1..26）返回技能名；对局页据此显示玩家真实武将技能。 */
    public static String[] skillsOf(int generalId) {
        if (generalId < 1 || generalId > SKILLS.length) return new String[0];
        return SKILLS[generalId - 1];
    }

    String avatarPath(int index) {
        String p = pinyin.get(index);
        if (p == null) return null;
        String path = BASE + "avatar/" + p + ".png";
        return Gdx.files.internal(path).exists() ? path : null;
    }

    String cardPath(int index) {
        String p = pinyin.get(index);
        if (p == null) return null;
        String path = BASE + "card/" + p + ".jpg";
        return Gdx.files.internal(path).exists() ? path : null;
    }

    void step(float dt) {
        if (skinFade < 1f) skinFade = Math.min(1f, skinFade + dt * 6f);
    }

    // ================= 纹理管理 =================

    private Texture tex(String path) {
        if (path == null) return null;
        if (pageTex.containsKey(path)) return pageTex.get(path);
        Texture t = null;
        if (Gdx.files.internal(path).exists()) {
            try {
                t = new Texture(Gdx.files.internal(path));
                t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            } catch (RuntimeException ignored) {
                t = null;
            }
        }
        pageTex.put(path, t);
        return t;
    }

    private void releasePage() {
        for (Texture t : pageTex.values()) {
            if (t != null) t.dispose();
        }
        pageTex.clear();
    }

    private int pageCount() {
        return Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
    }

    private void goPage(int p) {
        int np = Math.max(0, Math.min(pageCount() - 1, p));
        if (np == page) return;
        page = np;
        releasePage();
    }

    // ================= 武将谱 / 皮肤页 共用绘制 =================

    void drawCodex(float a) {
        drawCatalog(false);
    }

    void drawSkins(float a) {
        drawCatalog(true);
    }

    private void drawCatalog(boolean skins) {
        ui.rect(ui.offX, 0, ui.worldW, 1080, new Color(0.02f, 0.015f, 0.01f, 0.86f));
        ui.panelTop(ui.panelHiNp, 90, 56, 1740, 968);
        String title = skins ? "皮肤 · 立绘鉴赏" : "武将谱";
        ui.text(f, 1.05f, UiKit.GOLD_HI, 136, 1080 - 124, title);
        String sub = skins
            ? "全部 " + fmt(entries.size()) + " 名武将的皮肤原画（其中 26 名标准武将各 3 款）· 分页浏览"
            : "收录 " + fmt(entries.size()) + " 名武将（26 名标准武将可对局 + " + fmt(libraryHeroes()) + " 名图鉴）· 分页浏览";
        ui.text(f, 0.32f, UiKit.SAND, 396, 1080 - 120, sub);

        // 网格：4 行 × 7 列
        float x0 = 136, y0 = 166, cw = 152, ch = 158, gx = 12, gy = 8;
        int start = page * PER_PAGE;
        for (int n = 0; n < PER_PAGE; n++) {
            int gi = start + n;
            if (gi >= entries.size()) break;
            Entry e = entries.get(gi);
            int col = n % COLS, row = n / COLS;
            float x = x0 + col * (cw + gx), dy = y0 + row * (ch + gy);
            boolean sel = gi == selected;
            ui.panelTop(sel ? ui.panelHiNp : ui.buttonNp, x, dy, cw, ch);
            if (sel) ui.rectTop(x, dy, cw, 3, UiKit.GOLD_HI);
            float ax = x + 14, ady = dy + 8, as = 116;
            boolean drew = false;
            if (e.coreIndex >= 0) {
                String av = skins ? cardPath(e.coreIndex) : avatarPath(e.coreIndex);
                if (av == null) av = avatarPath(e.coreIndex);
                if (av != null) drew = ui.drawCover(av, ax, 1080 - ady - as, as, as);
            } else if (e.art != null) {
                Texture t = tex(e.art);
                if (t != null) drew = ui.drawCoverTex(t, ax, 1080 - ady - as, as, as);
            }
            if (!drew) {
                ui.rectTop(ax, ady, as, as, new Color(0.12f, 0.09f, 0.07f, 1f));
                ui.textC(g.titleFont, 0.5f, UiKit.GOLD, ax + as / 2, 1080 - ady - as / 2 - 18,
                        e.name.isEmpty() ? "?" : e.name.substring(0, 1));
            }
            ui.rectTop(ax, dy + ch - 32, as, 24, new Color(0.04f, 0.03f, 0.02f, 0.74f));
            ui.textC(f, 0.30f, UiKit.CREAM, ax + as / 2, 1080 - (dy + ch - 14),
                    e.name.length() > 5 ? e.name.substring(0, 5) : e.name);
        }

        // 分页条
        float py = 872;
        ui.panelTop(ui.buttonNp, 136, py, 150, 46);
        ui.textC(f, 0.34f, page > 0 ? UiKit.CREAM : UiKit.MUTED, 211, 1080 - py - 29, "上一页");
        ui.textC(f, 0.34f, UiKit.SAND, 386, 1080 - py - 29,
                "第 " + (page + 1) + " / " + pageCount() + " 页");
        ui.panelTop(ui.buttonNp, 486, py, 150, 46);
        ui.textC(f, 0.34f, page < pageCount() - 1 ? UiKit.CREAM : UiKit.MUTED, 561, 1080 - py - 29, "下一页");

        // 右侧详情
        float dx = 1294, dy = 160, dw = 490, dh = 768;
        ui.panelTop(ui.panelNp, dx, dy, dw, dh);
        if (selected >= 0 && selected < entries.size()) {
            Entry e = entries.get(selected);
            float avSize = skins ? 360 : 320;
            float avx = dx + (dw - avSize) / 2, avdy = dy + 24;
            boolean drew = false;
            if (e.coreIndex >= 0) {
                String p = skins ? cardPath(e.coreIndex) : avatarPath(e.coreIndex);
                if (p == null) p = avatarPath(e.coreIndex);
                if (p != null) drew = ui.drawCover(p, avx, 1080 - avdy - avSize, avSize, avSize);
            } else if (e.art != null) {
                Texture t = tex(e.art);
                if (t != null) drew = ui.drawCoverTex(t, avx, 1080 - avdy - avSize, avSize, avSize);
            }
            if (!drew) {
                ui.rectTop(avx, avdy, avSize, avSize, new Color(0.12f, 0.09f, 0.07f, 1f));
                ui.textC(g.titleFont, 1.5f, UiKit.GOLD, dx + dw / 2, 1080 - avdy - avSize / 2 - 40,
                        e.name.isEmpty() ? "?" : e.name.substring(0, 1));
            }
            float ty = avdy + avSize + 16;
            ui.sepLine(dx + 30, ty, dw - 60, new Color(0.784f, 0.643f, 0.361f, 0.25f));
            ui.textC(f, 0.86f, UiKit.GOLD_HI, dx + dw / 2, 1080 - (ty + 46), e.name);
            String meta = e.faction + " 势力 · 体力 " + e.hp + (e.coreIndex >= 0 ? " · 标准将（可对局）" : " · 图鉴武将");
            Color cc = factionColor(e.faction);
            ui.textC(f, 0.36f, cc, dx + dw / 2, 1080 - (ty + 92), meta);
            ui.text(f, 0.34f, UiKit.GOLD, dx + 36, 1080 - (ty + 146), "技能");
            String skText = e.skills == null || e.skills.isEmpty()
                    ? "暂无技能数据" : "【" + e.skills.replace(" · ", "】【") + "】";
            ui.wrap(f, 0.44f, UiKit.CREAM, dx + 36, 1080 - (ty + 188), dw - 72, 30, skText, 4);
            String hint = e.coreIndex >= 0
                    ? "进入任意场次即可用 26 名标准武将进行真实身份局；技能在出牌/判定/响应阶段自动生效。"
                    : "武将库图鉴条目：可查看立绘与技能；当前对局由 26 名标准武将出战。";
            ui.wrap(f, 0.28f, UiKit.MUTED, dx + 36, 1080 - (ty + 318), dw - 72, 26, hint, 3);
        }

        drawBackButton();
    }

    private static String fmt(int n) {
        return String.format("%,d", n);
    }

    private static Color factionColor(String fac) {
        if (fac == null) return COUNTRY_COLOR[4];
        if (fac.contains("魏")) return COUNTRY_COLOR[1];
        if (fac.contains("蜀")) return COUNTRY_COLOR[2];
        if (fac.contains("吴")) return COUNTRY_COLOR[3];
        if (fac.contains("群")) return COUNTRY_COLOR[4];
        if (fac.contains("晋")) return new Color(0x8f7fc0ff);
        if (fac.contains("神")) return new Color(0xd8b25aff);
        return UiKit.SAND;
    }

    private void drawBackButton() {
        float bx = 1590, by = 944;
        ui.panelTop(ui.buttonOnNp, bx, by, 200, 54);
        ui.textC(f, 0.42f, new Color(0x2b1a0bff), bx + 100, 1080 - by - 35, "返回大厅");
    }

    // ================= 点击 =================

    boolean tap(float tx, float ty) {
        if (ui.hit(tx, ty, 1590, 944, 200, 54)) {
            g.go(AndroidHallGame.Page.HALL);
            return true;
        }
        if (ui.hit(tx, ty, 136, 872, 150, 46)) {
            goPage(page - 1);
            return true;
        }
        if (ui.hit(tx, ty, 486, 872, 150, 46)) {
            goPage(page + 1);
            return true;
        }
        float x0 = 136, y0 = 166, cw = 152, ch = 158, gx = 12, gy = 8;
        int start = page * PER_PAGE;
        for (int n = 0; n < PER_PAGE; n++) {
            int gi = start + n;
            if (gi >= entries.size()) break;
            int col = n % COLS, row = n / COLS;
            float x = x0 + col * (cw + gx), dy = y0 + row * (ch + gy);
            if (ui.hit(tx, ty, x, dy, cw, ch)) {
                if (g.page == AndroidHallGame.Page.SKINS) {
                    skinFade = 0f;
                }
                selected = gi;
                return true;
            }
        }
        // 点击面板外关闭
        if (!ui.hit(tx, ty, 90, 56, 1740, 968)) {
            g.go(AndroidHallGame.Page.HALL);
        }
        return true;
    }

    void dispose() {
        releasePage();
    }
}
