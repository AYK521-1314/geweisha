package com.sgsreplica.game;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;

/**
 * 戈帷杀原创国风默认大厅（按《原创国风大厅样张 v2》1920×1080 坐标落地）。
 *
 * <p>分区：顶栏 / 左活动栏＋成长卡 / 品牌区 / 右运营栏 / 模式区五页签 / 底栏八入口 / 更多面板 / 主题页。
 * 全部图标为程序化菱形印章，左侧主视觉为原创美术轮播。
 */
final class HallView {
    private static final String[] LEFT = {"赛季", "回归礼", "全民赛", "将星录", "年度战报"};
    private static final String[] LEFT_GLYPH = {"季", "礼", "赛", "录", "报"};
    private static final String[] MODES = {"历练场", "玉璧场", "排位赛", "经典场", "开房间"};
    private static final String[] MODE_SUB = {"4 人 · 入门", "5 人 · 玉璧", "赛季积分", "5 人 · 标准", "离线房间"};
    private static final String[] BOTTOM = {"官阶", "武将", "皮肤", "将灵", "招募", "公会", "包裹", "更多"};
    private static final String[] BOTTOM_GLYPH = {"官", "将", "肤", "灵", "募", "会", "囊", "…"};
    private static final String[] MORE_MINE = {"将印", "形象", "徽章", "战功", "战绩"};
    private static final String[] MORE_MINE_GLYPH = {"印", "形", "章", "功", "绩"};
    private static final String[] MORE_SOCIAL = {"好友", "师徒", "排行榜"};
    private static final String[] MORE_SOCIAL_GLYPH = {"友", "师", "榜"};
    private static final String[] MORE_SYS = {"社群", "公告", "赛事", "商城", "兑换码", "反馈", "设置", "账号", "隐私"};
    private static final String[] MORE_SYS_GLYPH = {"群", "告", "赛", "铺", "码", "馈", "设", "号", "隐"};

    private static final String[] THEME_NAMES = {
        "原创国风 · 默认", "palm_hall", "classic_table", "hero_codex",
        "online_table", "tenyear_hall", "multi_hall", "spirit_hall"
    };
    private static final String[] THEME_DESC = {
        "玄墨 · 朱砂 · 鎏金", "掌中群英大厅", "经典牌桌", "名将谱",
        "在线牌桌", "十年大厅", "多人大厅", "将灵大厅"
    };
    private static final String[] THEME_TAGS = {
        "默认", "保留", "保留", "保留", "保留", "保留", "保留", "保留"
    };

    private final AndroidHallGame g;
    private final UiKit ui;
    private int carouselIndex = 0;
    private float carouselTimer = 0f;
    private float moreAnim = 0f;
    private int themeHover = -1;

    HallView(AndroidHallGame game) {
        this.g = game;
        this.ui = game.ui;
    }

    void step(float dt) {
        carouselTimer += dt;
        if (carouselTimer >= 4.5f) {
            carouselTimer = 0f;
            carouselIndex = (carouselIndex + 1) % 3;
        }
        float target = g.page == AndroidHallGame.Page.MORE ? 1f : 0f;
        moreAnim += (target - moreAnim) * Math.min(1f, dt * 14f);
    }

    // ================= 大厅 =================

    void draw() {
        drawBackground();
        drawBrand();
        drawTopBar();
        drawLeftRail();
        drawGrowCard();
        drawRightRail();
        drawModes();
        drawBottomBar();
        if (moreAnim > 0.02f) drawMorePanel(moreAnim);
        if (g.page == AndroidHallGame.Page.CODEX) {
            g.codex.drawCodex(0f);
        } else if (g.page == AndroidHallGame.Page.SKINS) {
            g.codex.drawSkins(0f);
        }
    }

    private void drawBackground() {
        String[] art = {"hall_orig/art/hall_main.png", "hall_orig/art/hall_curtain.png", "hall_orig/art/hall_halberd.png"};
        if (!ui.drawCover(art[carouselIndex], ui.offX, 0, ui.worldW, 1080)) {
            ui.rect(ui.offX, 0, ui.worldW, 1080, UiKit.INK);
        }
        // 整体压暗，保证文字可读
        ui.rect(ui.offX, 0, ui.worldW, 1080, new Color(0.02f, 0.015f, 0.01f, 0.34f));
        ui.vignetteTop(300, 0.78f);
        ui.vignetteBottom(420, 0.92f);
        // 左侧渐暗，托住品牌标题
        ui.rect(0, 420, 900, 660, new Color(0.03f, 0.022f, 0.016f, 0.36f));
        // 轮播指示
        for (int i = 0; i < 3; i++) {
            ui.rect(196 + i * 26, 1080 - 536, 18, 3, i == carouselIndex ? UiKit.GOLD_HI : new Color(1f, 1f, 1f, 0.22f));
        }
    }

    private void drawBrand() {
        BitmapFont f = g.bodyFont;
        ui.text(f, 0.42f, UiKit.GOLD, 198, 1080 - 172, "GEWEISHA  ·  原创国风卡牌");
        // 标题阴影 + 鎏金
        BitmapFont tf = g.titleFont;
        ui.text(tf, 1f, new Color(0f, 0f, 0f, 0.72f), 202, 1080 - 330 - 6, "戈帷杀");
        ui.text(tf, 1f, UiKit.GOLD_HI, 198, 1080 - 330, "戈帷杀");
        ui.rect(198, 1080 - 396, 118, 2, UiKit.GOLD);
        ui.text(f, 0.58f, UiKit.CREAM, 198, 1080 - 452, "兵戈为骨  ·  帷幄为谋");
        ui.text(f, 0.42f, UiKit.SAND, 198, 1080 - 496,
                "离线同人 · 免费非商业 · 原创美术 0" + (carouselIndex + 1) + " / 03");
    }

    private void drawTopBar() {
        // 顶栏底
        ui.full(0, 96, new Color(0.03f, 0.02f, 0.015f, 0.86f));
        ui.sepLine(ui.offX, 96, ui.worldW, new Color(0.784f, 0.643f, 0.361f, 0.22f));
        // 头像（印章 + 等级条，互不压字）
        ui.panelTop(ui.buttonNp, 24, 10, 68, 66);
        ui.textC(g.bodyFont, 0.80f, UiKit.GOLD_HI, 58, 1080 - 58, "旅");
        ui.rectTop(22, 72, 72, 18, UiKit.GOLD);
        ui.textC(g.bodyFont, 0.23f, UiKit.INK, 58, 1080 - 85, "Lv.12");
        // 名称与徽章
        ui.text(g.bodyFont, 0.58f, UiKit.CREAM, 108, 1080 - 46, "旅人");
        ui.panelTop(ui.chipNp, 330, 26, 136, 32);
        ui.textC(g.bodyFont, 0.32f, UiKit.SAND, 398, 1080 - 49, "免费非商业");
        // 4 枚圆徽
        String[] mini = {"印", "形", "章", "功"};
        for (int i = 0; i < 4; i++) {
            float cx = 196 + i * 36, cy = 1080 - 72;
            ui.diamond(cx, cy, 26, new Color(0.784f, 0.643f, 0.361f, 0.55f));
            ui.diamond(cx, cy, 23, new Color(0.10f, 0.07f, 0.05f, 0.9f));
            ui.textC(g.bodyFont, 0.26f, UiKit.GOLD_HI, cx, cy + 6, mini[i]);
            if (i == 1) {
                batchDot(cx + 10, cy + 9, 4, UiKit.RED_ALERT);
            }
        }
        // 资源校验
        ui.panelTop(ui.chipNp, 486, 28, 132, 36);
        ui.textC(g.bodyFont, 0.32f, UiKit.SAND, 552, 1080 - 53, "资源校验");
        if (g.resourceCheckNote != null) {
            ui.text(g.bodyFont, 0.28f, UiKit.JADE, 632, 1080 - 53, g.resourceCheckNote);
        }

        // 右侧：三货币 + 月俸/信件 + 商城
        String[] coinGlyph = {"铜", "璧", "魂"};
        Color[] coinColor = {new Color(0xd8d2c4ff), new Color(0x9fd0c0ff), new Color(0xe9c48aff)};
        String[] coinVal = {"12,800", "320", "56"};
        for (int i = 0; i < 3; i++) {
            float x = 1040 + i * 190;
            ui.panelTop(ui.chipNp, x, 26, 176, 44);
            batchDot(x + 24, 1080 - 48, 15, coinColor[i]);
            ui.textC(g.bodyFont, 0.26f, UiKit.INK, x + 24, 1080 - 43, coinGlyph[i]);
            ui.text(g.bodyFont, 0.44f, UiKit.CREAM, x + 46, 1080 - 56, coinVal[i]);
            ui.diamond(x + 158, 1080 - 48, 22, UiKit.GOLD);
            ui.textC(g.bodyFont, 0.40f, UiKit.INK, x + 158, 1080 - 54, "+");
        }
        // 月俸 / 信件
        ui.panelTop(ui.buttonNp, 1636, 20, 56, 56);
        ui.textC(g.bodyFont, 0.38f, UiKit.GOLD_HI, 1664, 1080 - 54, "俸");
        ui.panelTop(ui.buttonNp, 1706, 20, 56, 56);
        ui.textC(g.bodyFont, 0.38f, UiKit.GOLD_HI, 1734, 1080 - 54, "信");
        batchDot(1750, 1080 - 26, 5, UiKit.RED_ALERT);
        // 商城
        ui.panelTop(ui.buttonOnNp, 1780, 25, 116, 46);
        ui.textC(g.bodyFont, 0.44f, new Color(0x2b1a0bff), 1838, 1080 - 57, "商城");
    }

    private void drawLeftRail() {
        for (int i = 0; i < LEFT.length; i++) {
            float cx = 65, cy = 1080 - (150 + i * 108);
            ui.diamond(cx, cy, 60, new Color(0.784f, 0.643f, 0.361f, 0.5f));
            ui.diamond(cx, cy, 55, new Color(0.09f, 0.06f, 0.04f, 0.92f));
            ui.textC(g.bodyFont, 0.62f, UiKit.GOLD_HI, cx, cy + 12, LEFT_GLYPH[i]);
            ui.textC(g.bodyFont, 0.30f, UiKit.CREAM, cx, cy - 34, LEFT[i]);
            if (i == 0 || i == 2) batchDot(cx + 26, cy + 28, 4.5f, UiKit.RED_ALERT);
        }
    }

    private void drawGrowCard() {
        ui.panelTop(ui.panelNp, 16, 848, 252, 118);
        ui.diamond(38, 1080 - 870, 12, UiKit.JADE);
        ui.text(g.bodyFont, 0.38f, UiKit.GOLD_HI, 54, 1080 - 878, "成长之路");
        ui.text(g.bodyFont, 0.28f, UiKit.SAND, 32, 1080 - 908, "完成日常 · 提升官阶与将魂");
        // 进度条 60%
        ui.rectTop(32, 928, 220, 8, new Color(1f, 1f, 1f, 0.10f));
        ui.rectTop(32, 928, 132, 8, UiKit.GOLD);
        ui.text(g.bodyFont, 0.26f, UiKit.MUTED, 32, 1080 - 962, "进度 60%  ·  再升 1 级得将魂");
    }

    private void drawRightRail() {
        // 两枚方块入口 86×86
        String[] sq = {"累计馈赠", "觅贤"};
        for (int i = 0; i < 2; i++) {
            float x = 1666 + i * 122;
            ui.panelTop(ui.panelHiNp, x, 104, 86, 86);
            ui.textC(g.bodyFont, 0.48f, UiKit.GOLD_HI, x + 43, 1080 - 140, i == 0 ? "馈" : "贤");
            ui.textC(g.bodyFont, 0.28f, UiKit.CREAM, x + 43, 1080 - 176, sq[i]);
        }
        // 限时礼卡 236×92
        ui.panelTop(ui.panelHiNp, 1666, 236, 236, 92);
        ui.rect(1680, 1080 - 316, 5, 72, UiKit.CINNABAR_HI);
        ui.text(g.bodyFont, 0.42f, UiKit.GOLD_HI, 1700, 1080 - 272, "帷幄礼");
        ui.text(g.bodyFont, 0.30f, UiKit.CREAM, 1700, 1080 - 300, "限定外观 · 即将结束");
        ui.text(g.bodyFont, 0.26f, UiKit.SAND, 1700, 1080 - 322, "12 : 48 : 06");
        // 活动菱形
        ui.diamond(1784, 1080 - 404, 62, new Color(0.784f, 0.643f, 0.361f, 0.55f));
        ui.diamond(1784, 1080 - 404, 56, new Color(0.10f, 0.07f, 0.05f, 0.92f));
        ui.textC(g.bodyFont, 0.48f, UiKit.GOLD_HI, 1784, 1080 - 396, "活");
        ui.textC(g.bodyFont, 0.28f, UiKit.CREAM, 1784, 1080 - 448, "活动");
        // 加速提示 + 将令
        float ax = 1666, ay = 1080 - 510;
        ui.text(g.bodyFont, 0.34f, UiKit.GOLD_HI, ax, ay, "新途加速升级~");
        ui.text(g.bodyFont, 0.26f, UiKit.SAND, ax, ay - 26, "离线演练同样计入进度");
        ui.panelTop(ui.buttonOnNp, 1666, 556, 222, 46);
        ui.textC(g.bodyFont, 0.42f, new Color(0x2b1a0bff), 1777, 1080 - 588, "令 · 将令");
    }

    private void drawModes() {
        // 2v2 活动条
        ui.panelTop(ui.chipNp, 470, 726, 1112, 44);
        ui.diamond(492, 1080 - 748, 12, UiKit.RED_ALERT);
        ui.text(g.bodyFont, 0.34f, UiKit.GOLD_HI, 508, 1080 - 756, "2v2 玉璧场 · 限时开放");
        ui.text(g.bodyFont, 0.28f, UiKit.SAND, 760, 1080 - 756, "双将协同 · 离线演练可开 5 人身份局");
        ui.textR(g.bodyFont, 0.28f, UiKit.GOLD, 1560, 1080 - 756, "查看规则 ›");

        float[] xs = {466, 662, 856, 1166, 1362};
        float[] ws = {186, 184, 300, 186, 186};
        float[] ys = {806, 806, 792, 806, 806};
        float[] hs = {82, 82, 104, 82, 82};
        for (int i = 0; i < MODES.length; i++) {
            boolean center = i == 2;
            float x = xs[i], w = ws[i], dy = ys[i], h = hs[i];
            float y = 1080 - dy - h;
            if (center) {
                ui.shadow(x + w / 2, y + h / 2, w + 70, h + 70);
                ui.panelTop(ui.buttonOnNp, x, dy, w, h);
                ui.textC(g.bodyFont, 0.70f, new Color(0x2b1a0bff), x + w / 2, 1080 - dy - 46, MODES[i]);
                ui.textC(g.bodyFont, 0.30f, new Color(0x5a3a18ff), x + w / 2, 1080 - dy - 78, MODE_SUB[i]);
            } else {
                ui.panelTop(ui.buttonNp, x, dy, w, h);
                ui.textC(g.bodyFont, 0.56f, UiKit.GOLD_HI, x + w / 2, 1080 - dy - 40, MODES[i]);
                ui.textC(g.bodyFont, 0.26f, UiKit.SAND, x + w / 2, 1080 - dy - 66, MODE_SUB[i]);
            }
        }
    }

    private void drawBottomBar() {
        ui.rect(ui.offX, 0, ui.worldW, 108, new Color(0.03f, 0.02f, 0.015f, 0.92f));
        ui.sepLine(ui.offX, 972, ui.worldW, new Color(0.784f, 0.643f, 0.361f, 0.28f));
        // 聊天
        ui.panelTop(ui.buttonNp, 24, 998, 58, 56);
        ui.textC(g.bodyFont, 0.38f, UiKit.GOLD_HI, 53, 1080 - 1033, "聊");
        ui.text(g.bodyFont, 0.26f, UiKit.MUTED, 96, 1080 - 1032, "点击输入聊天内容");
        // 8 入口
        for (int i = 0; i < BOTTOM.length; i++) {
            float cx = 380 + i * 198;
            float cy = 1080 - 1020;
            ui.diamond(cx, cy, 42, new Color(0.784f, 0.643f, 0.361f, 0.55f));
            ui.diamond(cx, cy, 37, new Color(0.10f, 0.075f, 0.05f, 0.95f));
            ui.textC(g.bodyFont, 0.34f, UiKit.GOLD_HI, cx, cy + 7, BOTTOM_GLYPH[i]);
            ui.textC(g.bodyFont, 0.36f, UiKit.CREAM, cx, 1080 - 1060, BOTTOM[i]);
            if (i == 2 || i == 4 || i == 7) batchDot(cx + 18, cy + 16, 4, UiKit.RED_ALERT);
        }
    }

    // ================= 更多面板 =================

    private void drawMorePanel(float a) {
        // 半透明遮罩
        ui.rect(0, 0, 1920, 1080, new Color(0f, 0f, 0f, 0.55f * a));
        float px = 504, py = 96, pw = 1360, ph = 780;
        ui.panelTop(ui.panelHiNp, px, py, pw, ph);
        ui.text(g.bodyFont, 0.62f, UiKit.GOLD_HI, px + 36, 1080 - py - 46, "更多");
        ui.text(g.bodyFont, 0.28f, UiKit.MUTED, px + 160, 1080 - py - 44, "我的 · 社交 · 系统（全部原创功能，离线演示）");
        ui.panelTop(ui.chipNp, px + pw - 90, py + 20, 54, 40);
        ui.textC(g.bodyFont, 0.46f, UiKit.CREAM, px + pw - 63, 1080 - py - 49, "×");
        ui.sepLine(px + 24, py + 78, pw - 48, new Color(0.784f, 0.643f, 0.361f, 0.25f));

        drawMoreGroup("我的", MORE_MINE, MORE_MINE_GLYPH, px + 40, py + 100);
        drawMoreGroup("社交", MORE_SOCIAL, MORE_SOCIAL_GLYPH, px + 40, py + 300);
        drawMoreGroup("系统", MORE_SYS, MORE_SYS_GLYPH, px + 40, py + 470);
    }

    private void drawMoreGroup(String title, String[] labels, String[] glyphs, float x, float dy) {
        ui.text(g.bodyFont, 0.34f, UiKit.GOLD, x, 1080 - dy, title);
        ui.sepLine(x + 64, dy - 10, 1200, new Color(0.784f, 0.643f, 0.361f, 0.18f));
        for (int i = 0; i < labels.length; i++) {
            float cx = x + 62 + i * 140;
            float itemDy = dy + 44;
            ui.panelTop(ui.buttonNp, cx - 52, itemDy, 104, 104);
            ui.diamond(cx, 1080 - itemDy - 40, 46, new Color(0.784f, 0.643f, 0.361f, 0.55f));
            ui.diamond(cx, 1080 - itemDy - 40, 41, new Color(0.10f, 0.07f, 0.05f, 0.95f));
            ui.textC(g.bodyFont, 0.40f, UiKit.GOLD_HI, cx, 1080 - itemDy - 30, glyphs[i]);
            ui.textC(g.bodyFont, 0.30f, UiKit.CREAM, cx, 1080 - itemDy - 82, labels[i]);
        }
    }

    // ================= 主题页 =================

    void drawThemes() {
        drawBackground();
        ui.rect(0, 0, 1920, 1080, new Color(0.02f, 0.015f, 0.01f, 0.55f));
        ui.text(g.titleFont, 0.54f, UiKit.GOLD_HI, 80, 1080 - 140, "主题切换");
        ui.sepLine(84, 170, 440, new Color(0.784f, 0.643f, 0.361f, 0.35f));
        ui.text(g.bodyFont, 0.36f, UiKit.SAND, 84, 1080 - 214, "原创国风默认 1 套 + 合规开源 7 套（原样保留，不删除不改名）· 双击大厅可随时回到本页");

        String[] themeGlyph = {"戈", "掌", "经", "谱", "桌", "年", "众", "灵"};
        for (int i = 0; i < THEME_NAMES.length; i++) {
            int col = i % 4, row = i / 4;
            float w = 416, h = 290, gap = 28;
            float x = 84 + col * (w + gap), dy = 246 + row * (h + gap);
            boolean active = (i == 0 && AndroidHallGame.DEFAULT_THEME.equals(g.themeName)) || (i > 0 && THEME_NAMES[i].equals(g.themeName));
            ui.panelTop(active ? ui.panelHiNp : ui.panelNp, x, dy, w, h);
            if (active) {
                ui.rectTop(x, dy, w, 4, UiKit.GOLD_HI);
            }
            // 预览图
            if (i == 0) {
                ui.drawCover("hall_orig/art/hall_main.png", x + 14, 1080 - (dy + 14) - 160, w - 28, 160);
            } else {
                ui.rectTop(x + 14, dy + 14, w - 28, 160, new Color(0.09f, 0.07f, 0.05f, 0.92f));
                float cx = x + w / 2, cy = 1080 - (dy + 94);
                ui.diamond(cx, cy, 76, new Color(0.784f, 0.643f, 0.361f, 0.55f));
                ui.diamond(cx, cy, 70, new Color(0.11f, 0.08f, 0.05f, 0.96f));
                ui.textC(g.bodyFont, 0.72f, UiKit.GOLD_HI, cx, cy + 15, themeGlyph[i]);
            }
            ui.text(g.bodyFont, 0.42f, UiKit.GOLD_HI, x + 20, 1080 - (dy + 206), THEME_NAMES[i]);
            ui.text(g.bodyFont, 0.28f, UiKit.SAND, x + 20, 1080 - (dy + 234), THEME_DESC[i]);
            ui.panelTop(ui.chipNp, x + w - 96, dy + 216, 76, 32);
            ui.textC(g.bodyFont, 0.28f, i == 0 ? UiKit.JADE : UiKit.CREAM, x + w - 58, 1080 - (dy + 239), THEME_TAGS[i]);
            if (active) {
                ui.textR(g.bodyFont, 0.28f, UiKit.GOLD_HI, x + w - 20, 1080 - (dy + 272), "当前使用");
            }
        }
        // 返回大厅
        ui.panelTop(ui.buttonOnNp, 84, 990, 220, 56);
        ui.textC(g.bodyFont, 0.44f, new Color(0x2b1a0bff), 194, 1080 - 1026, "返回大厅");
    }

    // ================= 设置 / 说明页 =================

    void drawInfoPage() {
        drawBackground();
        ui.rect(0, 0, 1920, 1080, new Color(0.02f, 0.015f, 0.01f, 0.72f));
        ui.panelTop(ui.panelHiNp, 240, 120, 1440, 840);
        ui.text(g.bodyFont, 1.5f, UiKit.GOLD_HI, 292, 1080 - 216, g.infoTitle);
        ui.sepLine(292, 250, 1336, new Color(0.784f, 0.643f, 0.361f, 0.25f));
        float by = 1080 - 310;
        for (String line : g.infoLines) {
            if (line.isEmpty()) { by -= 16; continue; }
            boolean head = line.startsWith("#");
            String s = head ? line.substring(1) : line;
            ui.text(g.bodyFont, head ? 0.48f : 0.36f, head ? UiKit.GOLD_HI : UiKit.CREAM, 292, by, s);
            by -= head ? 46 : 36;
        }
        ui.panelTop(ui.buttonOnNp, 292, 870, 220, 56);
        ui.textC(g.bodyFont, 0.44f, new Color(0x2b1a0bff), 402, 1080 - 906, "返回大厅");
    }

    /** 原有 7 套开源 UI 主题（KEEP）：保留背景与名称，一键切回默认大厅。 */
    void drawLegacyTheme() {
        String bg = g.legacyBackgroundPath();
        if (bg == null || !ui.drawCover(bg, ui.offX, 0, ui.worldW, 1080)) {
            ui.rect(ui.offX, 0, ui.worldW, 1080, UiKit.INK);
        }
        ui.rect(ui.offX, 0, ui.worldW, 1080, new Color(0f, 0f, 0f, 0.45f));
        ui.panelTop(ui.panelHiNp, 360, 200, 1200, 640);
        ui.text(g.titleFont, 0.48f, UiKit.GOLD_HI, 420, 1080 - 300, "原有开源 UI 主题");
        ui.text(g.bodyFont, 0.56f, UiKit.CREAM, 424, 1080 - 372, "KEEP 原样保留：" + g.themeName);
        ui.text(g.bodyFont, 0.34f, UiKit.SAND, 424, 1080 - 428, "7 套开源主题均保留原名与背景，双击大厅或点下方按钮可返回原创国风默认大厅。");
        String[] styles = AndroidHallGame.STYLES;
        for (int i = 0; i < styles.length; i++) {
            float x = 424 + (i % 4) * 280, dy = 490 + (i / 4) * 96;
            boolean on = styles[i].equals(g.themeName);
            ui.panelTop(on ? ui.buttonOnNp : ui.buttonNp, x, dy, 252, 72);
            ui.textC(g.bodyFont, 0.34f, on ? new Color(0x2b1a0bff) : UiKit.CREAM, x + 126, 1080 - dy - 44, styles[i]);
        }
        ui.panelTop(ui.buttonOnNp, 424, 720, 300, 58);
        ui.textC(g.bodyFont, 0.42f, new Color(0x2b1a0bff), 574, 1080 - 757, "返回原创默认大厅");
    }

    // ================= 点击 =================

    boolean tap(float tx, float ty) {
        switch (g.page) {
            case THEMES: return tapThemes(tx, ty);
            case MORE: return tapMore(tx, ty);
            case INFO: return tapInfo(tx, ty);
            case LEGACY: return tapLegacy(tx, ty);
            default: break;
        }
        if (g.page == AndroidHallGame.Page.CODEX || g.page == AndroidHallGame.Page.SKINS) {
            return g.codex.tap(tx, ty);
        }
        // 顶栏
        if (ui.hit(tx, ty, 486, 28, 132, 40)) { g.runResourceCheck(); return true; }
        if (ui.hit(tx, ty, 1780, 23, 120, 50)) { g.showInfo("商城", "离线演示：无真实充值。", "#商城", "商城仅消耗游戏内货币（铜钱/玉璧/将魂），不提供任何充值渠道。", "当前为离线同人版本，所有货币均为本地演示数值。"); return true; }
        for (int i = 0; i < 3; i++) {
            float x = 1040 + i * 190;
            if (ui.hit(tx, ty, x, 24, 180, 48)) { g.showToast("货币为离线演示数值，无真实充值"); return true; }
        }
        if (ui.hit(tx, ty, 1636, 20, 56, 56)) { g.showToast("月俸：离线演示，每日登录即可领取将魂"); return true; }
        if (ui.hit(tx, ty, 1706, 20, 56, 56)) { g.showToast("信件：离线演示，暂无新消息"); return true; }
        // 左栏
        for (int i = 0; i < LEFT.length; i++) {
            if (ui.hit(tx, ty, 20, 118 + i * 108, 90, 96)) {
                g.showInfo(LEFT[i], "", "#" + LEFT[i], "原创国风运营位（离线演示）。", "当前为离线版本，未接入联网活动与排行数据。", "", "对局与武将谱可直接体验。");
                return true;
            }
        }
        // 右栏
        if (ui.hit(tx, ty, 1666, 104, 86, 122)) { g.showInfo("累计馈赠", "", "#累计馈赠", "离线演示：累计登录与对局进度可在「成长之路」查看。"); return true; }
        if (ui.hit(tx, ty, 1788, 104, 86, 122)) { g.showInfo("觅贤", "", "#觅贤", "离线演示：武将谱已内置 26 名标准武将，可直接查看立绘与技能。"); return true; }
        if (ui.hit(tx, ty, 1666, 236, 236, 96)) { g.showToast("帷幄礼：限时外观为离线演示，无真实售卖"); return true; }
        if (ui.hit(tx, ty, 1740, 372, 90, 90)) { g.showInfo("活动", "", "#活动", "离线演示：活动签到/排行/祈福包裹均为原创展示位，不联网。"); return true; }
        if (ui.hit(tx, ty, 1666, 550, 226, 56)) { g.showToast("将令：离线演示，暂无可用将令任务"); return true; }
        // 2v2 活动条
        if (ui.hit(tx, ty, 470, 726, 1112, 44)) { g.showInfo("2v2 玉璧场", "", "#2v2 玉璧场 · 限时开放", "离线版本提供 5 人身份局与 4 人身份局；", "2v2 双将协同规则为联网玩法，当前为离线演示。", "", "可先进入「排位赛 / 经典场」完成一局完整对局。"); return true; }
        // 模式页签
        float[] xs = {466, 662, 856, 1166, 1362};
        float[] ws = {186, 184, 300, 186, 186};
        for (int i = 0; i < MODES.length; i++) {
            if (ui.hit(tx, ty, xs[i], 790, ws[i], 112)) {
                tappMode(i);
                return true;
            }
        }
        // 底栏
        if (ui.hit(tx, ty, 20, 996, 66, 60)) { g.showToast("聊天：离线演示，暂无联机聊天"); return true; }
        for (int i = 0; i < BOTTOM.length; i++) {
            float cx = 380 + i * 198;
            if (ui.hit(tx, ty, cx - 60, 984, 120, 94)) {
                tapBottom(i);
                return true;
            }
        }
        return false;
    }

    private void tappMode(int i) {
        switch (i) {
            case 0: g.startBattle("历练场", 4); break;   // 4 人身份局
            case 1: g.startBattle("玉璧场", 5); break;
            case 2: g.startBattle("排位赛", 5); break;
            case 3: g.startBattle("经典场", 5); break;
            default: g.showToast("开房间：离线版本不提供房间码联机，请选择左侧场次直接开局"); break;
        }
    }

    private void tapBottom(int i) {
        switch (i) {
            case 0: g.showInfo("官阶", "", "#官阶", "当前官阶：校尉（Lv.12）", "通过离线对局与日常任务提升经验。", "", "离线演示，无排行榜数据。"); break;
            case 1: g.go(AndroidHallGame.Page.CODEX); break;
            case 2: g.go(AndroidHallGame.Page.SKINS); break;
            case 3: g.showInfo("将灵", "", "#将灵", "将灵系统为 M13 资料层内容，离线版本尚未接入对局。", "可在对局中体验 26 名标准武将的完整技能。"); break;
            case 4: g.showInfo("招募", "", "#招募", "离线演示：暂无抽卡/招募逻辑，26 名标准武将已全部开放使用。"); break;
            case 5: g.showInfo("公会", "", "#公会", "离线演示：未接入联网公会系统。"); break;
            case 6: g.showInfo("包裹", "", "#包裹", "离线演示：暂无道具背包数据。", "资源下载器请在大厅双击主题页或官网查看按需分包说明。"); break;
            default: g.go(AndroidHallGame.Page.MORE); break;
        }
    }

    private boolean tapThemes(float tx, float ty) {
        for (int i = 0; i < THEME_NAMES.length; i++) {
            int col = i % 4, row = i / 4;
            float x = 84 + col * 444, dy = 246 + row * 318;
            if (ui.hit(tx, ty, x, dy, 416, 290)) {
                g.setTheme(i == 0 ? AndroidHallGame.DEFAULT_THEME : THEME_NAMES[i]);
                return true;
            }
        }
        if (ui.hit(tx, ty, 84, 990, 220, 56)) { g.go(AndroidHallGame.Page.HALL); return true; }
        return true;
    }

    private boolean tapMore(float tx, float ty) {
        if (ui.hit(tx, ty, 504 + 1360 - 96, 96 + 16, 60, 48) || !ui.hit(tx, ty, 504, 96, 1360, 780)) {
            g.go(AndroidHallGame.Page.HALL);
            return true;
        }
        String[][] groups = {MORE_MINE, MORE_SOCIAL, MORE_SYS};
        float[] baseDy = {96 + 100, 96 + 300, 96 + 470};
        for (int gi = 0; gi < groups.length; gi++) {
            for (int i = 0; i < groups[gi].length; i++) {
                float cx = 504 + 40 + 62 + i * 140;
                if (ui.hit(tx, ty, cx - 52, baseDy[gi] + 44, 104, 104)) {
                    if ("设置".equals(groups[gi][i])) {
                        g.showInfo("设置", "", "#设置", "画质：原生横屏渲染，逻辑 60Hz 固定步长。", "主题：大厅双击可进入主题页，切回 7 套开源 UI 主题。", "声音：离线演示版本暂未开启背景音乐。", "", "版本：戈帷杀 Android v0.1.0 · 免费非商业");
                    } else {
                        g.showToast(groups[gi][i] + "：离线演示，暂未接入联网功能");
                    }
                    return true;
                }
            }
        }
        return true;
    }

    private boolean tapInfo(float tx, float ty) {
        if (ui.hit(tx, ty, 292, 870, 220, 56) || !ui.hit(tx, ty, 240, 120, 1440, 840)) {
            g.go(AndroidHallGame.Page.HALL);
            return true;
        }
        return true;
    }

    private boolean tapLegacy(float tx, float ty) {
        if (ui.hit(tx, ty, 424, 720, 300, 58)) {
            g.backToHall();
            return true;
        }
        String[] styles = AndroidHallGame.STYLES;
        for (int i = 0; i < styles.length; i++) {
            float x = 424 + (i % 4) * 280, dy = 490 + (i / 4) * 96;
            if (ui.hit(tx, ty, x, dy, 252, 72)) {
                g.setTheme(styles[i]);
                return true;
            }
        }
        return true;
    }

    private void batchDot(float cx, float cy, float r, Color c) {
        ui.batch.setColor(c);
        ui.batch.draw(ui.whiteTex, cx - r, cy - r, r * 2, r * 2);
        ui.batch.setColor(Color.WHITE);
    }
}
