package com.sgsreplica.game;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.sgsreplica.core.sgs.ai.StandardHeroes;
import com.sgsreplica.core.sgs.model.Hero;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 武将谱与皮肤页：26 名标准武将的真实数据（core StandardHeroes）＋ APK 内置开源立绘。
 *
 * <p>立绘来自授权清理后的 88 仓资源（Mogara__QQunyingce-v2），只读取不改写；无立绘时显示印章占位。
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

    private final AndroidHallGame g;
    private final UiKit ui;
    private final BitmapFont f;
    private final List<Hero> heroes = new ArrayList<>();
    private final Map<Integer, String> pinyin = new HashMap<>();
    private int selectedHero = 0;
    private int selectedSkin = 0;
    private float skinFade = 0f;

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
    }

    /** 供 WebView 武将谱/皮肤鉴赏渲染：与原生 CodexView 同源的 26 将 JSON。 */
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
              .append("\",\"card\":\"").append(card == null ? "" : "../" + card).append("\"}");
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

    // ================= 武将谱 =================

    void drawCodex(float a) {
        ui.rect(ui.offX, 0, ui.worldW, 1080, new Color(0.02f, 0.015f, 0.01f, 0.82f));
        ui.panelTop(ui.panelHiNp, 90, 56, 1740, 968);
        ui.text(f, 1.05f, UiKit.GOLD_HI, 136, 1080 - 124, "武将谱");
        ui.text(f, 0.34f, UiKit.SAND, 330, 1080 - 120, "标准 26 将 · 点击查看立绘与技能 · 首次进入对局由系统分配武将");

        float x0 = 136, y0 = 160, cw = 152, ch = 176, gx = 12, gy = 10;
        int cols = 7;
        for (int i = 0; i < heroes.size(); i++) {
            int col = i % cols, row = i / cols;
            float x = x0 + col * (cw + gx), dy = y0 + row * (ch + gy);
            boolean sel = i == selectedHero;
            ui.panelTop(sel ? ui.panelHiNp : ui.buttonNp, x, dy, cw, ch);
            if (sel) ui.rectTop(x, dy, cw, 3, UiKit.GOLD_HI);
            String av = avatarPath(i);
            float ax = x + 14, ady = dy + 10, as = 124;
            if (av != null) {
                ui.drawCover(av, ax, 1080 - ady - as, as, as);
            } else {
                ui.rectTop(ax, ady, as, as, new Color(0.12f, 0.09f, 0.07f, 1f));
                ui.textC(g.titleFont, 0.55f, UiKit.GOLD, ax + as / 2, 1080 - ady - as / 2 - 20, heroes.get(i).getName().substring(0, 1));
            }
            ui.rectTop(ax, dy + ch - 38, as, 28, new Color(0.04f, 0.03f, 0.02f, 0.72f));
            ui.textC(f, 0.34f, UiKit.CREAM, ax + as / 2, 1080 - (dy + ch - 18), heroes.get(i).getName());
        }

        // 右侧详情
        float dx = 1294, dy = 160, dw = 490, dh = 768;
        ui.panelTop(ui.panelNp, dx, dy, dw, dh);
        if (selectedHero < heroes.size()) {
            Hero h = heroes.get(selectedHero);
            float avSize = 340;
            float avx = dx + (dw - avSize) / 2, avdy = dy + 26;
            String av = avatarPath(selectedHero);
            if (av != null) {
                ui.drawCover(av, avx, 1080 - avdy - avSize, avSize, avSize);
            } else {
                ui.rectTop(avx, avdy, avSize, avSize, new Color(0.12f, 0.09f, 0.07f, 1f));
                ui.textC(f, 1.6f, UiKit.GOLD, dx + dw / 2, 1080 - avdy - avSize / 2, h.getName());
            }
            ui.sepLine(dx + 30, avdy + avSize + 18, dw - 60, new Color(0.784f, 0.643f, 0.361f, 0.25f));
            ui.textC(f, 1.05f, UiKit.GOLD_HI, dx + dw / 2, 1080 - (avdy + avSize + 74), h.getName());
            Color cc = COUNTRY_COLOR[Math.max(0, Math.min(4, h.getCountry()))];
            String meta = (h.getCountry() == 0 ? "群" : COUNTRY_NAME[h.getCountry()]) + " · 体力 " + h.getHpLimit();
            ui.textC(f, 0.42f, cc, dx + dw / 2, 1080 - (avdy + avSize + 124), meta);
            ui.text(f, 0.34f, UiKit.GOLD, dx + 36, 1080 - (avdy + avSize + 190), "技能");
            String[] sk = skillsOf(h.getGeneralId());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < sk.length; i++) {
                if (i > 0) sb.append("  ·  ");
                sb.append("【").append(sk[i]).append("】");
            }
            ui.wrap(f, 0.48f, UiKit.CREAM, dx + 36, 1080 - (avdy + avSize + 244), dw - 72, 38, sb.toString(), 3);
            ui.wrap(f, 0.30f, UiKit.MUTED, dx + 36, 1080 - (avdy + avSize + 340), dw - 72, 30,
                    "进入任意场次即可用 26 将进行真实身份局对局；技能在出牌/判定/响应阶段自动生效。", 3);
        }

        drawBackButton();
    }

    // ================= 皮肤页 =================

    void drawSkins(float a) {
        ui.rect(ui.offX, 0, ui.worldW, 1080, new Color(0.02f, 0.015f, 0.01f, 0.82f));
        ui.panelTop(ui.panelHiNp, 90, 56, 1740, 968);
        ui.text(f, 1.05f, UiKit.GOLD_HI, 136, 1080 - 124, "皮肤 · 开源立绘鉴赏");
        ui.text(f, 0.30f, UiKit.SAND, 660, 1080 - 120, "88 仓授权开源立绘（Mogara__QQunyingce-v2）· 点击查看大图");

        float x0 = 136, y0 = 160, cw = 152, ch = 176, gx = 12, gy = 10;
        int cols = 7;
        for (int i = 0; i < heroes.size(); i++) {
            int col = i % cols, row = i / cols;
            float x = x0 + col * (cw + gx), dy = y0 + row * (ch + gy);
            boolean sel = i == selectedSkin;
            ui.panelTop(sel ? ui.panelHiNp : ui.buttonNp, x, dy, cw, ch);
            if (sel) ui.rectTop(x, dy, cw, 3, UiKit.GOLD_HI);
            String card = cardPath(i);
            float ax = x + 14, ady = dy + 10, as = 124;
            if (card != null) {
                ui.drawCover(card, ax, 1080 - ady - as, as, as);
            } else {
                String av = avatarPath(i);
                if (av != null) ui.drawCover(av, ax, 1080 - ady - as, as, as);
            }
            ui.rectTop(ax, dy + ch - 38, as, 28, new Color(0.04f, 0.03f, 0.02f, 0.72f));
            ui.textC(f, 0.34f, UiKit.CREAM, ax + as / 2, 1080 - (dy + ch - 18), heroes.get(i).getName());
        }

        float dx = 1294, dy = 160, dw = 490, dh = 768;
        ui.panelTop(ui.panelNp, dx, dy, dw, dh);
        if (selectedSkin < heroes.size()) {
            Hero h = heroes.get(selectedSkin);
            float iw = 420, ih = 500;
            float ix = dx + (dw - iw) / 2, idy = dy + 30;
            String card = cardPath(selectedSkin);
            if (card != null) {
                ui.drawCover(card, ix, 1080 - idy - ih, iw, ih);
            } else {
                String av = avatarPath(selectedSkin);
                if (av != null) ui.drawCover(av, ix, 1080 - idy - ih, iw, ih);
            }
            ui.sepLine(dx + 30, idy + ih + 16, dw - 60, new Color(0.784f, 0.643f, 0.361f, 0.25f));
            ui.textC(f, 0.86f, UiKit.GOLD_HI, dx + dw / 2, 1080 - (idy + ih + 72), h.getName() + " · 默认立绘");
            ui.textC(f, 0.32f, UiKit.SAND, dx + dw / 2, 1080 - (idy + ih + 118), "来源：开源仓库授权资源（88 仓），非官方素材");
            ui.textC(f, 0.32f, UiKit.MUTED, dx + dw / 2, 1080 - (idy + ih + 160), "更多皮肤可在资源下载器获取扩展分包");
        }
        drawBackButton();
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
        float x0 = 136, y0 = 160, cw = 152, ch = 176, gx = 12, gy = 10;
        int cols = 7;
        for (int i = 0; i < heroes.size(); i++) {
            int col = i % cols, row = i / cols;
            float x = x0 + col * (cw + gx), dy = y0 + row * (ch + gy);
            if (ui.hit(tx, ty, x, dy, cw, ch)) {
                if (g.page == AndroidHallGame.Page.SKINS) {
                    selectedSkin = i;
                    skinFade = 0f;
                } else {
                    selectedHero = i;
                }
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
        // 纹理缓存由 UiKit 统一释放
    }
}
