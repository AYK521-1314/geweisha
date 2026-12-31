package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.Batch;
import com.sgsreplica.core.model.Workspace;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * M11-V6 场景资源组通用驱动：
 * 读 docs/official_scene_resource_map.tsv 与 docs/m11v6_frame_binding_map.tsv，
 * 按图集 frames 裁切 TextureRegion，查「场景→group→帧→控件→屏幕坐标」映射并渲染。
 * 每个控件槽位仅呈现其默认规范帧，其余状态/变体帧在台账中逐条登记绑定与原因。
 */
public final class SceneResourceDriver {
    public record Binding(String scene, String group, String atlas, String frame,
                          float sx, float sy, float x, float y, float w, float h,
                          String control, String mode) {}

    private static volatile SceneResourceDriver instance;
    private final Map<String, java.util.List<Binding>> byGroup = new HashMap<>();
    private final Map<String, Integer> frameCount = new HashMap<>();
    private final Map<String, Integer> boundCount = new HashMap<>();
    private volatile boolean ready;
    private int totalFrames, totalBound;

    private SceneResourceDriver(Workspace ws) {
        // V7：2,836 行帧绑定台账后台解析，首帧不阻塞（解析完成前 drawGroup 返回 0）
        Thread t = new Thread(() -> load(ws), "m11v6-binding-parse");
        t.setDaemon(true);
        t.start();
    }

    private void load(Workspace ws) {
        java.nio.file.Path p = ws.resolve("docs/m11v6_frame_binding_map.tsv");
        if (!Files.isRegularFile(p)) { ready = true; return; }
        try {
            String[] lines = Files.readString(p, StandardCharsets.UTF_8).split("\\r?\\n");
            String[] hdr = lines[0].split("\t", -1);
            Map<String, Integer> col = new HashMap<>();
            for (int i = 0; i < hdr.length; i++) col.put(hdr[i], i);
            for (int i = 1; i < lines.length; i++) {
                if (lines[i].isEmpty()) continue;
                String[] r = lines[i].split("\t", -1);
                String group = get(r, col, "group");
                String status = get(r, col, "status");
                frameCount.merge(group, 1, Integer::sum);
                totalFrames++;
                if (!"BOUND".equals(status)) continue;
                boundCount.merge(group, 1, Integer::sum);
                totalBound++;
                Binding b = new Binding(get(r, col, "scene"), group,
                        get(r, col, "atlas"), get(r, col, "frame"),
                        Float.parseFloat(get(r, col, "screen_x")), Float.parseFloat(get(r, col, "screen_y")),
                        Float.parseFloat(get(r, col, "x")), Float.parseFloat(get(r, col, "y")),
                        Float.parseFloat(get(r, col, "w")), Float.parseFloat(get(r, col, "h")),
                        get(r, col, "bound_control"), get(r, col, "draw_mode"));
                byGroup.computeIfAbsent(group, k -> new java.util.ArrayList<>()).add(b);
            }
        } catch (Exception ignored) {
            // 台账不可读时退化为零附加绘制，核心页面不受影响
        }
        ready = true;
    }

    public static SceneResourceDriver get(Workspace ws) {
        if (instance == null) instance = new SceneResourceDriver(ws);
        return instance;
    }

    private static String get(String[] r, Map<String, Integer> c, String k) {
        Integer i = c.get(k);
        return i == null || i >= r.length ? "" : r[i];
    }

    /** 按场景组渲染每控件规范帧（零拉伸，缺帧自动跳过）。 */
    public int drawGroup(Batch batch, String group, OfficialUiPack ui) {
        if (!ready) return 0;
        var list = byGroup.get(group);
        if (list == null || list.isEmpty()) return 0;
        Set<String> drawnControls = new HashSet<>();
        int n = 0;
        for (Binding b : list) {
            if (!drawnControls.add(b.control())) continue;
            switch (b.mode()) {
                case "NinePatch" -> ui.drawFrameNinePatch(batch, b.atlas(), b.frame(),
                        b.sx(), b.sy(), Math.max(24f, b.w()), Math.max(20f, b.h()), 8, 8);
                case "Contain" -> ui.drawFrameContain(batch, b.atlas(), b.frame(),
                        b.sx(), b.sy(), Math.max(24f, b.w()), Math.max(20f, b.h()), 1.4f);
                default -> ui.drawFrameNative(batch, b.atlas(), b.frame(), b.sx(), b.sy(), 1f);
            }
            n++;
        }
        return n;
    }

    public int frames(String group) { return frameCount.getOrDefault(group, 0); }
    public int bound(String group) { return boundCount.getOrDefault(group, 0); }
    public int totalFrames() { return totalFrames; }
    public int totalBound() { return totalBound; }
}
