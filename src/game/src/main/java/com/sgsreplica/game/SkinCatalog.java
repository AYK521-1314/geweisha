package com.sgsreplica.game;

import com.sgsreplica.core.model.Workspace;

import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** skin_ui.tsv 共享只读目录：收藏册轻量卡片与皮肤页共用。 */
public final class SkinCatalog {
    public static final class Skin {
        public int itemId, skinId, grade, baseGenId, relationItemId;
        public String name, fullName, resource, searchkey, awakeCsv = "";
        public boolean isLimit, isRelation, hasUpgrade;
        public int[] genIds = new int[0];
    }

    public final List<Skin> list = new ArrayList<>();
    public final Map<Integer, Skin> byItemId = new HashMap<>();
    public final Map<Integer, Skin> bySkinId = new HashMap<>();
    private final M2Settings state;

    public SkinCatalog(Workspace ws) {
        state = new M2Settings(ws.resolve("m1_hall/config/user_settings.properties"));
        PathRead(ws.resolve("work/m2_data/skin_ui.tsv"));
    }

    private void PathRead(java.nio.file.Path p) {
        try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            String line = br.readLine();
            while ((line = br.readLine()) != null) {
                String[] r = line.split("\t", -1);
                if (r.length < 14) continue;
                Skin s = new Skin();
                s.itemId = Integer.parseInt(r[0]); s.skinId = Integer.parseInt(r[1]);
                s.name = r[2]; s.fullName = r[3]; s.resource = r[4].isEmpty() ? String.valueOf(s.skinId) : r[4];
                s.grade = Integer.parseInt(r[5]); s.isLimit = "1".equals(r[6]);
                List<Integer> ids = new ArrayList<>();
                for (String x : r[7].split("\\|")) if (!x.isEmpty()) try { ids.add(Integer.parseInt(x)); } catch (NumberFormatException ignored) {}
                s.genIds = ids.stream().mapToInt(Integer::intValue).toArray();
                s.baseGenId = Integer.parseInt(r[8]); s.relationItemId = Integer.parseInt(r[9]);
                s.isRelation = "1".equals(r[10]); s.hasUpgrade = "1".equals(r[11]);
                s.awakeCsv = r[12]; s.searchkey = r[13];
                list.add(s); byItemId.put(s.itemId, s); bySkinId.putIfAbsent(s.skinId, s);
            }
        } catch (Exception e) {
            throw new IllegalStateException("读取 skin_ui.tsv 失败", e);
        }
    }

    /** 本地模拟拥有集：经典品质与部分道具哈希模拟永久拥有，非服务端背包。 */
    public boolean hasForeverSimulated(Skin s) {
        if (s == null) return false;
        if (s.grade == 1) return true;
        return Math.floorMod(s.itemId * 13 + 7, 10) < 3;
    }

    public int defaultItemFor(int baseGenId, int fallback) {
        String v = state.get("defaultSkin." + baseGenId);
        if (v != null && !v.isEmpty()) try { return Integer.parseInt(v); } catch (NumberFormatException ignored) {}
        return fallback;
    }

    public void setDefaultItem(int baseGenId, int itemId) {
        state.set("defaultSkin." + baseGenId, String.valueOf(itemId));
    }

    public static String gradeName(int g) {
        return switch (g) {
            case 1 -> "经典"; case 2 -> "普通"; case 3 -> "稀有"; case 4 -> "史诗"; case 5 -> "传说";
            case 6 -> "限定"; case 7 -> "动态传说"; case 8 -> "动态限定"; case 9 -> "绝版";
            case 10 -> "动态绝版"; case 11 -> "联动"; default -> "品质" + g;
        };
    }
}
