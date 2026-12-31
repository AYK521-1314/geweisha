package com.sgsreplica.game;

import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.sgsreplica.core.model.Workspace;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 对局资源与既有立绘回退链（head → seat/static → window → big/static，与 GeneralPage.cardImageKey 一致）。
 *
 * <p>精确命中与回退按“本局加载的不同武将首次解析结果”计数，不随渲染帧数膨胀；缺图时不绘制坏图，
 * 返回 null 由界面画首字色块兜底并计入 placeholderCount。
 */
public final class MatchAssets {
    private static final java.util.logging.Logger LOG = java.util.logging.Logger.getLogger(MatchAssets.class.getName());
    /** 立绘回退目录顺序（与既有图鉴卡片回退链相同）。 */
    public static final String[] PORTRAIT_DIRS = {"head", "seat/static", "window", "big/static"};

    private final M2TextureCache images;
    private final Map<Integer, String> resourceMap = new HashMap<>();
    private final Map<Integer, String> skillNames = new HashMap<>();
    private final Map<Integer, String> resolvedPortraitKey = new LinkedHashMap<>();
    private final Map<Integer, Boolean> countedGeneral = new HashMap<>();

    public int exactHits;
    public int fallbackHits;
    public int placeholderCount;

    public MatchAssets(Workspace ws) {
        this.images = new M2TextureCache(ws);
        loadGeneralResources(ws);
        loadSkillNames(ws);
    }

    public TextureRegion portrait(int generalId) {
        String key = resolveKey(generalId);
        return key == null ? null : images.region(key);
    }

    /** 返回该武将实际使用的立绘目录（如 head / seat/static），未命中返回 "(placeholder)"。 */
    public String portraitDirOf(int generalId) {
        String key = resolveKey(generalId);
        if (key == null) {
            return "(placeholder)";
        }
        for (String dir : PORTRAIT_DIRS) {
            if (key.startsWith("res/assets/runtime/general/" + dir + "/")) {
                return dir;
            }
        }
        return "other";
    }

    private String resolveKey(int generalId) {
        String res = resourceMap.getOrDefault(generalId, String.valueOf(generalId));
        String cached = resolvedPortraitKey.get(generalId);
        boolean counted = Boolean.TRUE.equals(countedGeneral.get(generalId));
        if (cached != null || (cached == null && resolvedPortraitKey.containsKey(generalId))) {
            return cached;
        }
        for (String dir : PORTRAIT_DIRS) {
            String k = "res/assets/runtime/general/" + dir + "/" + res + ".png";
            if (images.exists(k)) {
                resolvedPortraitKey.put(generalId, k);
                if (!counted) {
                    countedGeneral.put(generalId, true);
                    if (dir.equals(PORTRAIT_DIRS[0])) {
                        exactHits++;
                    } else {
                        fallbackHits++;
                    }
                }
                return k;
            }
        }
        resolvedPortraitKey.put(generalId, null);
        if (!counted) {
            countedGeneral.put(generalId, true);
            placeholderCount++;
        }
        return null;
    }

    public String skillName(int skillId) {
        String n = skillNames.get(skillId);
        return n != null ? n : ("技能" + skillId);
    }

    public String summaryText() {
        return "立绘精确命中 " + exactHits + " · 回退 " + fallbackHits + " · 占位 " + placeholderCount
                + "（贴图缓存命中 " + images.hits + " / 未命中 " + images.misses + "）";
    }

    public Map<String, Integer> stats() {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("portraitExactHits", exactHits);
        m.put("portraitFallbackHits", fallbackHits);
        m.put("portraitPlaceholderFallbacks", placeholderCount);
        m.put("textureCacheHits", images.hits);
        m.put("textureCacheMisses", images.misses);
        return m;
    }

    public void dispose() {
        images.dispose();
    }

    private void loadGeneralResources(Workspace ws) {
        Path p = ws.resolve("work/m2_data/general_ui.tsv");
        try {
            if (Files.isRegularFile(p)) {
                for (String line : Files.readAllLines(p)) {
                    String[] r = line.split("\t");
                    if (r.length >= 2 && r[0].trim().matches("\\d+")) {
                        resourceMap.put(Integer.parseInt(r[0].trim()), r[1].trim());
                    }
                }
            }
        } catch (Exception e) {
            LOG.info("[MATCH-ASSETS] general_ui.tsv 读取失败: " + e.getMessage());
        }
    }

    private void loadSkillNames(Workspace ws) {
        Path p = ws.resolve("data/datapack/config/app.config.spell_desc.json");
        try {
            if (Files.isRegularFile(p)) {
                String text = Files.readString(p);
                java.util.regex.Pattern idPat = java.util.regex.Pattern.compile(
                        "\"SpellId\"\\s*:\\s*(\\d+)");
                java.util.regex.Matcher m = idPat.matcher(text);
                while (m.find()) {
                    int sid = Integer.parseInt(m.group(1));
                    String before = text.substring(Math.max(0, m.start() - 1600), m.start());
                    int idx = before.lastIndexOf("\"Name\"");
                    if (idx >= 0) {
                        String tail = before.substring(idx + 6);
                        int q1 = tail.indexOf('"');
                        int q2 = q1 >= 0 ? tail.indexOf('"', q1 + 1) : -1;
                        if (q1 >= 0 && q2 > q1) {
                            skillNames.putIfAbsent(sid, tail.substring(q1 + 1, q2));
                        }
                    }
                }
            }
        } catch (Exception e) {
            LOG.info("[MATCH-ASSETS] 技能名读取跳过: " + e.getMessage());
        }
    }
}
