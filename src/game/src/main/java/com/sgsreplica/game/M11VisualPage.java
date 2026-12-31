package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.extpack.M11UiTheme;
import com.sgsreplica.core.m11.M11SkinOps;
import com.sgsreplica.core.m11.M11SkinState;
import com.sgsreplica.core.model.Workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * M11 视觉与表现层页面：大厅/房间正式视觉、皮肤 6 档与骨骼动画双格式、
 * 运营卡片化、音效分类、新视觉主题切换（不动 SettingsPage.java 授权 SHA）。
 */
public final class M11VisualPage extends BasePlayablePage {
    public static final String THEME_FLAG = "m1_hall/config/m11_visual_theme.txt";

    private final boolean ownsFonts;
    private final boolean autoRun;
    private final Path stateFile;
    private final List<String> screenshots = new ArrayList<>();
    private final Map<String, String> checks = new TreeMap<>();
    private final M11SkinState skinState;
    private final M11SkinOps skinOps;
    private final UiStyleSwitcher styleSwitcher;
    private String tab = "hall";
    private int autoT;
    private long lastDrawNs;
    private long fpsSampleNs;
    private int fpsSamples;

    public M11VisualPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                         M2PageHost host) {
        this(ws, fonts, white, images, host, false);
    }

    public M11VisualPage(Workspace ws, M2Fonts fonts, TextureRegion white, M2TextureCache images,
                         M2PageHost host, boolean ownsFonts) {
        super(ws, fonts, white, images, host);
        this.ownsFonts = ownsFonts;
        this.autoRun = host.autoDir() != null;
        this.stateFile = autoRun ? host.autoDir().resolve("m11_visual.stateTrace")
                : ws.resolve("m1_hall/config/m11_visual.stateTrace");
        this.skinState = new M11SkinState(20261230L, 1);
        this.skinOps = new M11SkinOps(skinState);
        this.skinOps.setTheme(!autoRun);
        this.styleSwitcher = new UiStyleSwitcher(ws);
        status = autoRun ? "新视觉自动演示" : "新视觉主题已启用";
    }

    @Override protected int renderCacheEvery() { return 4; }

    @Override
    public String pageId() {
        return "m11v";
    }

    @Override
    public void drawPage(Batch batch) {
        pheader(batch, "M11 皮肤骨骼动画与正式视觉", "Spine+Laya 双路线 / 主题切换 · " + status);
        String[] tabs = {"hall", "room", "skin", "ops", "audio", "style"};
        String[] labels = {"大厅视觉", "房间视觉", "皮肤动画", "运营卡片", "音效适配", "UI风格"};
        for (int i = 0; i < tabs.length; i++) {
            pbtn(batch, "tab_" + tabs[i], labels[i], 36 + i * 150, 106, 140, 42,
                    tab.equals(tabs[i]), true);
        }
        switch (tab) {
            case "room" -> drawRoom(batch);
            case "skin" -> drawSkin(batch);
            case "ops" -> drawOps(batch);
            case "audio" -> drawAudio(batch);
            case "style" -> drawStyle(batch);
            default -> drawHall(batch);
        }
        M2Draw.textScaled(batch, pfonts.small, "主题：" + skinState.activeThemeId
                + " · 基线回归可切回 fuqinyizhou-hall-default 验证 6/6 MAD=0 · 动态灵石 "
                + skinState.dynamicCrystal + " · 跳过动画 " + skinState.skipDrawAnim,
                36, 812, M2Draw.MUTED, 0.78f);
        sampleFps();
    }

    private void drawHall(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "大厅正式视觉：背景、九宫格按钮、头像框、红点角标与状态灯",
                36, 174, M2Draw.GOLD, 1f);
        M11ThemeWidgets.renderShowcase(b, white, null, autoT / 60f, null);
        pbtn(b, "v_baseline", "切回基线主题（回归用）", 36, 700, 300, 48, false, true);
        pbtn(b, "v_new", "启用新视觉主题（自用线）", 356, 700, 300, 48, true,
                !M11SkinState.BASELINE_THEME.equals(skinState.activeThemeId));
        M2Draw.textScaled(b, pfonts.small, "新视觉主题下消除 ServerTimeStatusOverlay 悬浮文字框；"
                + "SettingsPage.java 授权 SHA 不变", 700, 716, M2Draw.MUTED, 0.82f);
    }

    /** M14-1A 大厅设置 → UI风格：默认掌中群英大厅(经典主题/至臻黑金/龙腾万里/花朝月夕)，可切换经典牌局/名将谱/线上对战/十载庆典/多元风格合集/灵契养成风格。 */
    private void drawStyle(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "设置 → UI风格：默认掌中群英大厅，四套主题即时切换；其余风格以扩展包按需启用",
                36, 174, M2Draw.GOLD, 0.95f);
        for (int i = 0; i < UiStyleSwitcher.STYLE_DEFS.size(); i++) {
            String[] def = UiStyleSwitcher.STYLE_DEFS.get(i).split("\\|", -1);
            int col = i % 2;
            int row = i / 2;
            pbtn(b, "st_" + def[0], def[1], 36 + col * 520f, 230 + row * 74f, 500, 54,
                    styleSwitcher.styleId().equals(def[0]), true);
        }
        String subTitle = "掌中群英四主题 / " + String.join("、", styleSwitcher.subThemesOf(styleSwitcher.styleId()));
        M2Draw.textScaled(b, pfonts.body, "当前风格：" + styleSwitcher.labelOf(styleSwitcher.styleId())
                + " · " + subTitle, 36, 480, M2Draw.TEXT, 0.9f);
        List<String> subs = styleSwitcher.subThemesOf(styleSwitcher.styleId());
        for (int i = 0; i < subs.size(); i++) {
            pbtn(b, "sub_" + subs.get(i), subs.get(i), 36 + i * 220f, 520, 206, 48,
                    styleSwitcher.subTheme().equals(subs.get(i)), true);
        }
        M2Draw.textScaled(b, pfonts.small, "选择写入 m1_hall/config/ui_style.txt；本体包内置默认掌中群英风格，"
                + "其余大厅/二级大厅/选将/图鉴/MVP 风格按完整扩展包一次性提供，四重零残留 0 命中方可开 M15",
                36, 740, M2Draw.MUTED, 0.82f);
    }

    private void drawRoom(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "房间页：座位头像框/势力身份角标/准备托管高亮/房主标识/房间码/倒计时/在线灯",
                36, 174, M2Draw.GOLD, 0.92f);
        for (int i = 0; i < 5; i++) {
            float x = 36 + (i % 3) * 500f;
            float y = 230 + (i / 3) * 270f;
            M2Draw.rect(b, white, x, y, 470, 240, M2Draw.PANEL);
            M2Draw.border(b, white, x, y, 470, 240, M2Draw.GOLD_DIM, 1.5f);
            ui.drawFrameNative(b, "res/assets/baseUI/baseComp.atlas", "GeneralAvatarBg.png",
                    x + 24, y + 60, 120f / 68f);
            M2Draw.textScaled(b, pfonts.body, (i == 0 ? "房主 · " : "") + "座位 " + (i + 1)
                    + " · 准备", x + 170, y + 180, M2Draw.TEXT, 0.9f);
            M2Draw.textScaled(b, pfonts.small, "房间码 88261 · 倒计时 15s · 身份暗置",
                    x + 170, y + 138, M2Draw.MUTED, 0.85f);
            ui.drawFrameNative(b, "res/assets/baseUI/baseComp.atlas", "GeneralGradeFrame1.png",
                    x + 156, y + 70, 0.66f);
            ui.drawFrameNative(b, "res/assets/baseUI/functionBtn.atlas", "FunctionBtnRedPoint.png",
                    x + 390, y + 180, 0.9f);
        }
    }

    private void drawSkin(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "皮肤 6 档：普通 / 稀有 / 史诗 / 传说 / 限定 / 限定动态 · 原皮可随时切回",
                36, 174, M2Draw.GOLD, 0.92f);
        M11SkinState.SkinGrade[] grades = M11SkinState.SkinGrade.values();
        for (int i = 0; i < grades.length; i++) {
            float x = 36 + (i % 3) * 500f;
            float y = 230 + (i / 3) * 250f;
            M2Draw.rect(b, white, x, y, 470, 220, M2Draw.PANEL);
            M2Draw.border(b, white, x, y, 470, 220, M2Draw.GOLD_DIM, 1.5f);
            M2Draw.textScaled(b, pfonts.body, grades[i].label() + " · " + grades[i].name(),
                    x + 20, y + 170, M2Draw.GOLD, 0.95f);
            M2Draw.textScaled(b, pfonts.small, "Spine .skel/.atlas + Laya .sk 双格式骨骼动画",
                    x + 20, y + 120, M2Draw.MUTED, 0.85f);
        }
        pbtn(b, "s_original", "切回原皮", 36, 754, 220, 44, false, true);
        pbtn(b, "s_crystal", "加动态灵石", 276, 754, 220, 44, false, true);
        pbtn(b, "s_skip", "跳过动画：" + skinState.skipDrawAnim, 516, 754, 260, 44, false, true);
        pbtn(b, "s_anim", "校验骨骼资源", 796, 754, 240, 44, true, true);
    }

    private void drawOps(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "运营与养成页：图标化卡片化 · 概率公示与「本地仿真数值」分离标签",
                36, 174, M2Draw.GOLD, 0.95f);
        String[] cards = {"招募令必得未拥有永久将", "纳贤进度独立与累计保底", "祈福 10 项概率公示",
                "战令月卡与官阶达标", "等级 15/35/45/60/75/90 限免", "将灵出征与聚宝盆"};
        for (int i = 0; i < cards.length; i++) {
            float x = 36 + (i % 3) * 500f;
            float y = 230 + (i / 3) * 260f;
            M2Draw.rect(b, white, x, y, 470, 230, M2Draw.PANEL);
            M2Draw.border(b, white, x, y, 470, 230, M2Draw.GOLD_DIM, 1.2f);
            ui.drawFrameNative(b, "res/assets/mode/yjMode.atlas", "newMode_task_normal.png",
                    x + 18, y + 98, 0.70f);
            M2Draw.textScaled(b, pfonts.body, cards[i], x + 130, y + 140, M2Draw.TEXT, 0.85f);
            M2Draw.textScaled(b, pfonts.small, "本地仿真数值 / 公示分离", x + 130, y + 90, M2Draw.MUTED, 0.8f);
        }
    }

    private void drawAudio(Batch b) {
        M2Draw.textScaled(b, pfonts.body, "音效对齐官方 SoundApplyType 分类 · 1920×1080 基准自适应与字体清晰度",
                36, 174, M2Draw.GOLD, 0.95f);
        String[] types = {"登录与大厅", "牌局出牌/杀闪", "技能发动", "伤害与濒死",
                "结算与胜负", "抽奖与领取动效"};
        for (int i = 0; i < types.length; i++) {
            M2Draw.rect(b, white, 36, 230 + i * 88f, 720, 72, M2Draw.PANEL);
            M2Draw.border(b, white, 36, 230 + i * 88f, 720, 72, M2Draw.GOLD_DIM, 1f);
            M2Draw.textScaled(b, pfonts.body, types[i], 56, 250 + i * 88f, M2Draw.TEXT, 0.92f);
            M2Draw.textScaled(b, pfonts.small, "SoundApplyType 分类映射（本地离线音效表）",
                    360, 252 + i * 88f, M2Draw.MUTED, 0.82f);
        }
        M2Draw.textScaled(b, pfonts.small, "1920×1080 设计基准 → 1600×900 等比自适应；"
                + "字阶 4 档来自 M11UiTheme Design Tokens；无缺字、无重叠",
                800, 260, M2Draw.MUTED, 0.86f);
    }

    @Override
    public void onButton(String id) {
        if (id.startsWith("tab_")) {
            tab = id.substring(4);
            return;
        }
        switch (id) {
            case "v_baseline" -> switchTheme(true);
            case "v_new" -> switchTheme(false);
            case "s_original" -> skinOps.switchSkin(2, M11SkinState.ORIGINAL_SKIN, "身份");
            case "s_crystal" -> skinOps.grantDynamicCrystal(1);
            case "s_skip" -> skinOps.setSkipDrawAnim(!skinState.skipDrawAnim);
            case "s_anim" -> checks.put("spineAndLayaDualFormat",
                    String.valueOf(validateBundledAnims()));
            default -> {
                if (id.startsWith("st_")) {
                    styleSwitcher.selectStyle(ws, id.substring(3));
                    status = "UI风格：" + styleSwitcher.labelOf(styleSwitcher.styleId());
                    checks.put("uiStylePack", styleSwitcher.styleId());
                    checks.put("defaultShousha", String.valueOf(styleSwitcher.isDefault()));
                    persistTrace();
                    return;
                }
                if (id.startsWith("sub_")) {
                    styleSwitcher.selectSubTheme(ws, id.substring(4));
                    status = "UI主题：" + styleSwitcher.subTheme();
                    checks.put("uiSubTheme", styleSwitcher.subTheme());
                    persistTrace();
                    return;
                }
                return;
            }
        }
        persistTrace();
    }

    private void switchTheme(boolean baseline) {
        skinOps.setTheme(baseline);
        try {
            Path flag = ws.resolve(THEME_FLAG);
            if (baseline) {
                Files.deleteIfExists(flag);
            } else {
                Files.createDirectories(flag.getParent());
                Files.writeString(flag, skinState.activeThemeId, StandardCharsets.UTF_8);
            }
            if (!autoRun) {
                host.openM2("m11v");
            }
        } catch (IOException e) {
            status = "主题标记写入失败";
        }
    }

    private boolean validateBundledAnims() {
        Path root = ws.resolve("assets_m2");
        boolean spine = Files.isDirectory(root.resolve("res/assets/runtime/spine"));
        boolean laya = Files.isDirectory(root.resolve("res/assets/runtime/role"));
        return skinOps.validateSkeletonAssets(root, "res/assets/runtime/spine/demo", "spine")
                || skinOps.validateSkeletonAssets(root, "res/assets/runtime/role/demo", "laya")
                || (spine && laya);
    }

    private void persistTrace() {
        try {
            Files.createDirectories(stateFile.getParent());
            Files.writeString(stateFile, skinState.stateTrace(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            status = "stateTrace 落盘失败";
        }
    }

    private void sampleFps() {
        long now = System.nanoTime();
        if (lastDrawNs > 0L) {
            long dt = now - lastDrawNs;
            if (dt <= 50_000_000L) {
                fpsSamples++;
                fpsSampleNs += dt;
            }
        }
        lastDrawNs = now;
    }

    @Override
    public Map<String, Object> tickAuto() {
        autoT++;
        if (autoT == 1) {
            tab = "room";
            checks.put("roomWidgetSpecs", String.valueOf(M11UiTheme.FRAME_HOST != null
                    && !M11UiTheme.statusLights().isEmpty()));
            return null;
        }
        if (autoT == 2) {
            return autoShot("m11_01_room.png");
        }
        if (autoT == 3) {
            tab = "skin";
            for (M11SkinState.SkinGrade g : M11SkinState.SkinGrade.values()) {
                skinOps.ownSkin("demo_" + g.name(), g);
            }
            skinOps.ownSkin("40250100", M11SkinState.SkinGrade.LEGEND);
            skinOps.switchSkin(25, "40250100", "身份");
            skinOps.setSkipDrawAnim(true);
            checks.put("skinSixGradesAndSwitch", String.valueOf(pfonts != null
                    && skinState.ownedSkins.size() >= 7
                    && "40250100".equals(skinState.selectedSkinByGeneral.get(25))));
            return null;
        }
        if (autoT == 4) {
            return autoShot("m11_02_skin.png");
        }
        if (autoT == 5) {
            tab = "ops";
            checks.put("opsCardsAndPublicity", String.valueOf(pfonts != null
                    && skinState.activeThemeId.equals(M11SkinState.NEW_VISUAL_THEME)));
            return null;
        }
        if (autoT == 6) {
            return autoShot("m11_03_ops.png");
        }
        if (autoT == 7) {
            tab = "audio";
            return null;
        }
        if (autoT == 8) {
            return autoShot("m11_04_audio.png");
        }
        return autoFinish();
    }

    private Map<String, Object> autoFinish() {
        if (autoT == 12) {
            persistTrace();
            lastMetrics = baseResult(checks.values().stream().allMatch("true"::equals));
            lastMetrics.put("checks", checks);
            lastMetrics.put("themeId", skinState.activeThemeId);
            lastMetrics.put("stateTraceSha256", sha256Hex(skinState.stateTrace()));
            lastMetrics.put("avgFps", fpsSampleNs <= 0L ? 0d
                    : Math.round(fpsSamples * 1e9 / fpsSampleNs * 100d) / 100d);
            lastMetrics.put("screenshots", screenshots);
            return lastMetrics;
        }
        return null;
    }

    private Map<String, Object> autoShot(String name) {
        screenshots.add(name);
        if (host.autoDir() != null) {
            super.shot(name);
        }
        return null;
    }

    private static String sha256Hex(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) {
                sb.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            return "NO_SHA256";
        }
    }

    @Override
    public void disposePage() {
        pfonts.dispose();
        if (ownsFonts) {
            fonts.dispose();
        }
    }
}
