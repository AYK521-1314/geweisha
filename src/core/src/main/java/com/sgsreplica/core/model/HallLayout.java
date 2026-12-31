package com.sgsreplica.core.model;

import com.sgsreplica.core.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * data/hall_layout.json 的纯 Java 表示：26 个控件节点 + 其所需的本地资源清单。
 */
public final class HallLayout {
    public final int designWidth;
    public final int designHeight;
    public final List<HallControl> controls;
    public final Map<String, String> versionHashes;

    @SuppressWarnings("unchecked")
    private HallLayout(Map<String, Object> root, Map<String, String> versionHashes) {
        Map<String, Object> meta = (Map<String, Object>) root.get("meta");
        Map<String, Object> res = (Map<String, Object>) meta.get("design_resolution");
        this.designWidth = ((Number) res.get("width")).intValue();
        this.designHeight = ((Number) res.get("height")).intValue();
        this.controls = new ArrayList<>();
        for (Map<String, Object> c : (List<Map<String, Object>>) root.get("controls")) {
            controls.add(new HallControl(c));
        }
        this.versionHashes = versionHashes;
    }

    public static HallLayout parse(String json, Map<String, String> versionHashes) {
        return new HallLayout((Map<String, Object>) Json.parse(json), versionHashes);
    }

    public HallControl byId(String id) {
        for (HallControl c : controls) {
            if (c.id.equals(id)) {
                return c;
            }
        }
        return null;
    }

    /** 一个控件用到的贴图（去重，保持首次出现顺序）。 */
    public List<String> imageFilesOf(HallControl c) {
        List<String> out = new ArrayList<>();
        for (HallControl.ResourceDetail r : c.resources) {
            if (r.hasFrame() && !out.contains(r.imageLocal)) {
                out.add(r.imageLocal);
            }
        }
        return out;
    }

    /**
     * 加载大厅所需的全部本地文件：hall_layout.json、两张背景/图集贴图、两个 libGDX 图集描述。
     * libGDX 图集由 tools/laya_atlas_to_gdx.py 离线生成，放在 assets/web/gdx/ 下，与 Laya 原图同名。
     */
    public List<RequiredFile> requiredFiles() {
        Map<String, RequiredFile> out = new LinkedHashMap<>();
        for (HallControl c : controls) {
            for (HallControl.ResourceDetail r : c.resources) {
                if (!r.hasFrame()) {
                    continue;
                }
                String atlas = "assets/web/gdx/" + Path.of(r.atlasLocal).getFileName().toString();
                out.putIfAbsent(atlas, RequiredFile.local(atlas));
                out.putIfAbsent(r.imageLocal, RequiredFile.local(r.imageLocal));
            }
        }
        out.putIfAbsent("assets/web/modeGame/fuqinyizhou/fuqinyizhouHallBg.png",
                RequiredFile.local("assets/web/modeGame/fuqinyizhou/fuqinyizhouHallBg.png"));
        return new ArrayList<>(out.values());
    }

    /** 本地路径 → version.json 键 / CDN 资源路径：assets/web/x → res/assets/x。 */
    public static String resPathOf(String localRel) {
        if (!localRel.startsWith("assets/web/")) {
            return "res/assets/" + localRel; // 转换产物无 CDN 对应项，仅用于查 version.json（必然查不到）
        }
        return "res/assets/" + localRel.substring("assets/web/".length());
    }

    /** 某本地相对路径对应的 CDN 地址（version.json 的哈希作为 ?v= 参数）。 */
    public String cdnUrlOf(String localRel) {
        String resPath = resPathOf(localRel);
        String hash = versionHashes.get(resPath);
        return "https://web.sanguosha.com/10/pc/" + resPath + (hash == null ? "" : "?v=" + hash);
    }

    /** version.json：{资源相对路径: 8位16进制CRC32}。 */
    public static Map<String, String> loadVersionHashes(Path workspaceRoot) {
        Path p = workspaceRoot.resolve("work/m0/version.json");
        if (!Files.isRegularFile(p)) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> m = (Map<String, Object>) Json.parse(Files.readString(p, StandardCharsets.UTF_8));
            Map<String, String> out = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : m.entrySet()) {
                out.put(e.getKey(), String.valueOf(e.getValue()));
            }
            return out;
        } catch (IOException e) {
            throw new IllegalStateException("读取 version.json 失败: " + p, e);
        }
    }

    /** 一次加载所需的文件。 */
    public static final class RequiredFile {
        public final String localRel;

        private RequiredFile(String localRel) {
            this.localRel = localRel;
        }

        static RequiredFile local(String rel) {
            return new RequiredFile(rel);
        }
    }
}
