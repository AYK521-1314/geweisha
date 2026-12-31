package com.sgsreplica.core.extpack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * M6 扩展包清单（不可变）：id、版本、层、依赖、文件 SHA256、素材来源/作者/许可证台账，
 * 以及 AnimPack 的 animFormat/spineVersion/skeletonRoot/attachPoints 与公开线预留字段。
 */
public final class ExtPackManifest {
    public record Dependency(String id, String versionRange) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", id);
            m.put("versionRange", versionRange);
            return m;
        }
    }

    public record PackFile(String path, long size, String sha256) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("path", path);
            m.put("size", size);
            m.put("sha256", sha256);
            return m;
        }
    }

    public record LedgerEntry(String assetId, String source, String author, String license, String licenseUrl,
                              String attribution) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("assetId", assetId);
            m.put("source", source);
            m.put("author", author);
            m.put("license", license);
            m.put("licenseUrl", licenseUrl);
            m.put("attribution", attribution);
            return m;
        }
    }

    public record AttachPoint(String bone, double offsetX, double offsetY, double scale, double rotation) {
        public Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("bone", bone);
            m.put("offsetX", offsetX);
            m.put("offsetY", offsetY);
            m.put("scale", scale);
            m.put("rotation", rotation);
            return m;
        }
    }

    public final String id;
    public final ExtPackLayer layer;
    public final String version;
    public final String minClientVersion;
    public final boolean enabledByDefault;
    public final List<Dependency> dependencies;
    public final List<PackFile> files;
    public final List<LedgerEntry> assetsLedger;
    public final String animFormat;
    public final String spineVersion;
    public final String skeletonRoot;
    public final Map<String, AttachPoint> attachPoints;
    public final List<Integer> cidList;
    public final String portraitPath;
    public final String themeId;
    public final boolean genericFallback;
    public final Map<String, Object> rulepackConfig;
    public final Map<String, Object> publicLine;

    private ExtPackManifest(Builder b) {
        this.id = b.id;
        this.layer = b.layer;
        this.version = b.version;
        this.minClientVersion = b.minClientVersion;
        this.enabledByDefault = b.enabledByDefault;
        this.dependencies = List.copyOf(b.dependencies);
        this.files = List.copyOf(b.files);
        this.assetsLedger = List.copyOf(b.assetsLedger);
        this.animFormat = b.animFormat;
        this.spineVersion = b.spineVersion;
        this.skeletonRoot = b.skeletonRoot;
        this.attachPoints = Map.copyOf(b.attachPoints);
        this.cidList = List.copyOf(b.cidList);
        this.portraitPath = b.portraitPath;
        this.themeId = b.themeId;
        this.genericFallback = b.genericFallback;
        this.rulepackConfig = Map.copyOf(b.rulepackConfig);
        this.publicLine = Map.copyOf(b.publicLine);
    }

    public static final class Builder {
        private String id;
        private ExtPackLayer layer;
        private String version = "1.0.0";
        private String minClientVersion = "0.1.0";
        private boolean enabledByDefault = true;
        private final List<Dependency> dependencies = new ArrayList<>();
        private final List<PackFile> files = new ArrayList<>();
        private final List<LedgerEntry> assetsLedger = new ArrayList<>();
        private String animFormat;
        private String spineVersion;
        private String skeletonRoot;
        private final Map<String, AttachPoint> attachPoints = new LinkedHashMap<>();
        private final List<Integer> cidList = new ArrayList<>();
        private String portraitPath = "";
        private String themeId = "";
        private boolean genericFallback = false;
        private Map<String, Object> rulepackConfig = Map.of();
        private Map<String, Object> publicLine = Map.of();

        public Builder id(String v) { this.id = v; return this; }
        public Builder layer(ExtPackLayer v) { this.layer = v; return this; }
        public Builder version(String v) { this.version = v; return this; }
        public Builder enabledByDefault(boolean v) { this.enabledByDefault = v; return this; }
        public Builder addDependency(String id, String range) { this.dependencies.add(new Dependency(id,
                range)); return this; }
        public Builder addFile(String path, long size, String sha256) { this.files.add(new PackFile(path, size,
                sha256)); return this; }
        public Builder addLedger(String assetId, String source, String author, String license, String url,
                String attr) {
            this.assetsLedger.add(new LedgerEntry(assetId, source, author, license, url, attr)); return this;
        }
        public Builder animFormat(String v) { this.animFormat = v; return this; }
        public Builder spineVersion(String v) { this.spineVersion = v; return this; }
        public Builder skeletonRoot(String v) { this.skeletonRoot = v; return this; }
        public Builder putAttach(String name, String bone, double ox, double oy, double scale, double rot) {
            this.attachPoints.put(name, new AttachPoint(bone, ox, oy, scale, rot)); return this;
        }
        public Builder cidList(List<Integer> v) { this.cidList.clear(); if (v != null) this.cidList.addAll(
                v); return this; }
        public Builder portraitPath(String v) { this.portraitPath = v == null ? "" : v; return this; }
        public Builder themeId(String v) { this.themeId = v == null ? "" : v; return this; }
        public Builder genericFallback(boolean v) { this.genericFallback = v; return this; }
        public Builder minClientVersion(String v) { this.minClientVersion = v; return this; }
        public Builder rulepackConfig(Map<String, Object> v) { this.rulepackConfig = v == null ? Map.of() :
                v; return this; }
        public Builder publicLine(Map<String, Object> v) { this.publicLine = v == null ? Map.of() : v; return this; }
        public ExtPackManifest build() { return new ExtPackManifest(this); }
    }

    public static Builder builder(String id, ExtPackLayer layer) {
        return new Builder().id(id).layer(layer);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("layer", layer.code());
        m.put("version", version);
        m.put("minClientVersion", minClientVersion);
        m.put("enabledByDefault", enabledByDefault);
        List<Object> deps = new ArrayList<>();
        for (Dependency d : dependencies) deps.add(d.toMap());
        m.put("dependencies", deps);
        List<Object> fs = new ArrayList<>();
        for (PackFile f : files) fs.add(f.toMap());
        m.put("files", fs);
        List<Object> lg = new ArrayList<>();
        for (LedgerEntry e : assetsLedger) lg.add(e.toMap());
        m.put("assetsLedger", lg);
        m.put("animFormat", animFormat);
        m.put("spineVersion", spineVersion);
        m.put("skeletonRoot", skeletonRoot);
        Map<String, Object> ap = new LinkedHashMap<>();
        for (Map.Entry<String, AttachPoint> e : attachPoints.entrySet()) ap.put(e.getKey(), e.getValue().toMap());
        m.put("attachPoints", ap);
        m.put("cidList", new ArrayList<Object>(cidList));
        m.put("portraitPath", portraitPath);
        m.put("themeId", themeId);
        m.put("genericFallback", genericFallback);
        m.put("rulepackConfig", new LinkedHashMap<String, Object>(rulepackConfig));
        m.put("publicLine", new LinkedHashMap<String, Object>(publicLine));
        return m;
    }

    public String toJson() { return ExtPackJson.write(toMap()); }

    @SuppressWarnings("unchecked")
    public static ExtPackManifest fromMap(Map<String, Object> m) {
        Builder b = builder(str(m.get("id")), ExtPackLayer.fromCode(str(m.get("layer"))));
        if (m.get("version") != null) b.version(str(m.get("version")));
        if (m.get("minClientVersion") != null) b.minClientVersion(str(m.get("minClientVersion")));
        b.enabledByDefault(!Boolean.FALSE.equals(m.get("enabledByDefault")));
        Object deps = m.get("dependencies");
        if (deps instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> dm) {
                    b.addDependency(str(dm.get("id")), dm.get("versionRange") == null ? "" : str(dm.get(
                            "versionRange")));
                } else if (o != null) {
                    b.addDependency(str(o), "");
                }
            }
        }
        Object files = m.get("files");
        if (files instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> fm) {
                    long size = fm.get("size") == null ? -1L : ((Number) fm.get("size")).longValue();
                    b.addFile(str(fm.get("path")), size, fm.get("sha256") == null ? "" : str(fm.get("sha256")));
                }
            }
        }
        Object led = m.get("assetsLedger");
        if (led instanceof List<?> list) {
            for (Object o : list) {
                if (o instanceof Map<?, ?> em) {
                    b.addLedger(str(em.get("assetId")), str(em.get("source")), str(em.get("author")),
                            str(em.get("license")), str(em.get("licenseUrl")), str(em.get("attribution")));
                }
            }
        }
        if (m.get("animFormat") != null) b.animFormat(str(m.get("animFormat")));
        if (m.get("spineVersion") != null) b.spineVersion(str(m.get("spineVersion")));
        if (m.get("skeletonRoot") != null) b.skeletonRoot(str(m.get("skeletonRoot")));
        Object ap = m.get("attachPoints");
        if (ap instanceof Map<?, ?> am) {
            for (Map.Entry<?, ?> en : am.entrySet()) {
                if (en.getValue() instanceof Map<?, ?> pm) {
                    b.putAttach(str(en.getKey()), str(pm.get("bone")), num(pm.get("offsetX")), num(pm.get("offsetY")),
                            pm.get("scale") == null ? 1.0 : num(pm.get("scale")), num(pm.get("rotation")));
                }
            }
        }
        Object cids = m.get("cidList");
        if (cids instanceof List<?> list) {
            List<Integer> out = new ArrayList<>();
            for (Object o : list) if (o instanceof Number n) out.add(n.intValue());
            b.cidList(out);
        }
        b.portraitPath(m.get("portraitPath") == null ? "" : str(m.get("portraitPath")));
        b.themeId(m.get("themeId") == null ? "" : str(m.get("themeId")));
        if (m.get("genericFallback") != null) b.genericFallback(Boolean.TRUE.equals(m.get("genericFallback")));
        if (m.get("rulepackConfig") instanceof Map<?, ?> rc) b.rulepackConfig((Map<String, Object>) rc);
        if (m.get("publicLine") instanceof Map<?, ?> pl) b.publicLine((Map<String, Object>) pl);
        return b.build();
    }

    public static ExtPackManifest fromJson(String json) {
        Object o = com.sgsreplica.core.util.Json.parse(json);
        if (!(o instanceof Map<?, ?> m)) throw new ExtPackException("清单 JSON 根节点不是对象");
        return fromMap((Map<String, Object>) m);
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o); }
    private static double num(Object o) { return o instanceof Number n ? n.doubleValue() : 0.0; }
}
