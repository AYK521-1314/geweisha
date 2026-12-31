package com.sgsreplica.game;

import com.sgsreplica.core.model.Workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * M14-1A 公开线大厅 UI 风格切换器：默认掌中群英大厅（含 4 套主题），
 * 可在设置/视觉页签切换经典牌局、名将谱、线上对战、十载庆典、多元合集与灵契养成风格。
 * 仅读写 m1_hall/config/ui_style.txt，不触碰 SettingsPage/HallGame 受保护 SHA。
 */
public final class UiStyleSwitcher {
    public static final String CONFIG_REL = "m1_hall/config/ui_style.txt";
    public static final String DEFAULT_STYLE = "orig_guofeng";
    public static final String DEFAULT_SUB_THEME = "原创国风默认大厅";

    public static final List<String> STYLE_IDS = List.of(
            "orig_guofeng", "palm_hall", "classic_table", "hero_codex", "online_table", "tenyear_hall", "multi_hall", "spirit_hall");

    /** id|公开显示名|子主题（逗号分隔）。默认掌中群英大厅 4 主题。 */
    public static final List<String> STYLE_DEFS = List.of(
            "orig_guofeng|原创国风默认大厅(默认)|原创国风默认大厅",
            "palm_hall|掌中群英大厅|经典主题,至臻黑金,龙腾万里,花朝月夕",
            "classic_table|经典牌局风格|经典",
            "hero_codex|名将谱风格|名将谱",
            "online_table|线上对战风格|线上经典版,线上重制版",
            "tenyear_hall|十载庆典风格|十载庆典",
            "multi_hall|多元风格合集|十载庆典,移动端,名将谱,线上版,欢乐对弈,群英争锋",
            "spirit_hall|灵契养成风格|灵契重置版");

    private String styleId = DEFAULT_STYLE;
    private String subTheme = DEFAULT_SUB_THEME;

    public UiStyleSwitcher(Workspace ws) {
        load(ws);
    }

    public void load(Workspace ws) {
        styleId = DEFAULT_STYLE;
        subTheme = DEFAULT_SUB_THEME;
        Path p = ws.resolve(CONFIG_REL);
        if (!Files.isRegularFile(p)) {
            return;
        }
        try {
            List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
            if (!lines.isEmpty() && !lines.get(0).isBlank()) {
                String id = lines.get(0).trim();
                if (STYLE_IDS.contains(id)) {
                    styleId = id;
                }
            }
            if (lines.size() > 1 && !lines.get(1).isBlank()) {
                subTheme = lines.get(1).trim();
            }
        } catch (IOException ignored) {
            // 配置损坏时回退默认掌中群英大厅风格
        }
        if (subThemesOf(styleId).isEmpty() || !subThemesOf(styleId).contains(subTheme)) {
            List<String> subs = subThemesOf(styleId);
            subTheme = subs.isEmpty() ? "" : subs.get(0);
        }
    }

    public void save(Workspace ws) {
        try {
            Path p = ws.resolve(CONFIG_REL);
            Files.createDirectories(p.getParent());
            Files.writeString(p, styleId + "\n" + subTheme + "\n", StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // 只读环境下保持内存态
        }
    }

    public String styleId() {
        return styleId;
    }

    public String subTheme() {
        return subTheme;
    }

    public String labelOf(String id) {
        for (String def : STYLE_DEFS) {
            String[] p = def.split("\\|", -1);
            if (p[0].equals(id)) {
                return p[1];
            }
        }
        return id;
    }

    public List<String> subThemesOf(String id) {
        for (String def : STYLE_DEFS) {
            String[] p = def.split("\\|", -1);
            if (p[0].equals(id)) {
                return p.length > 2 && !p[2].isBlank() ? List.of(p[2].split(",")) : List.of();
            }
        }
        return List.of();
    }

    public String selectStyle(Workspace ws, String id) {
        if (!STYLE_IDS.contains(id)) {
            return styleId;
        }
        styleId = id;
        List<String> subs = subThemesOf(id);
        subTheme = subs.isEmpty() ? "" : subs.get(0);
        save(ws);
        return styleId;
    }

    public String selectSubTheme(Workspace ws, String sub) {
        if (subThemesOf(styleId).contains(sub)) {
            subTheme = sub;
            save(ws);
        }
        return subTheme;
    }

    public boolean isDefault() {
        return DEFAULT_STYLE.equals(styleId) && DEFAULT_SUB_THEME.equals(subTheme);
    }
}
