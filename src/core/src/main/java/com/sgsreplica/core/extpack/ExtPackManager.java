package com.sgsreplica.core.extpack;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * M6 四层扩展包状态机（纯 Java）：注册、开关、依赖拓扑+用户优先级排序、独立挂载/卸载、
 * 文件 SHA256 校验与加载失败回退、按角色粒度资产回退（AnimPack → PortraitPack → 通用待机）。
 */
public final class ExtPackManager {
    public record PackState(String id, String layer, String version, boolean enabled, boolean mounted,
                            boolean shaOk, boolean fallbackActive, String reason) {}

    public record AssetResolution(int cid, String kind, String layer, String packId, String resourcePath,
                                  String animFormat, double attachScale, String reason) {}

    private static final class Entry {
        final ExtPackManifest m;
        final Path baseDir;
        boolean enabled;
        boolean mounted;
        boolean shaOk;
        boolean fallbackActive;
        String reason = "未启用";
        PackState state() {
            return new PackState(m.id, m.layer.code(), m.version, enabled, mounted, shaOk, fallbackActive, reason);
        }
        Entry(ExtPackManifest m, Path baseDir) {
            this.m = m; this.baseDir = baseDir; this.shaOk = m.files.isEmpty();
        }
    }

    private final Map<String, Entry> registry = new LinkedHashMap<>();
    private final List<String> userOrder = new ArrayList<>();
    private final String genericStandbyPath;
    private final List<String> failureLog = new ArrayList<>();

    public ExtPackManager(String genericStandbyPath) {
        this.genericStandbyPath = genericStandbyPath == null || genericStandbyPath.isBlank()
                ? "builtin:generic-standby" : genericStandbyPath;
    }

    /** 注册包清单（先做清单字段校验；校验不过抛 ExtPackException，不进入注册表）。 */
    public void register(ExtPackManifest m, Path baseDir) {
        ExtPackValidator.requireValid(m);
        if (registry.containsKey(m.id)) throw new ExtPackException("重复注册扩展包: " + m.id);
        registry.put(m.id, new Entry(m, baseDir));
        userOrder.add(m.id);
    }

    /** 仅解析依赖引用；不挂载任何包。 */
    public boolean isRegistered(String id) { return registry.containsKey(id); }

    public ExtPackManifest manifest(String id) {
        Entry e = registry.get(id);
        return e == null ? null : e.m;
    }

    public List<String> registeredIds() { return new ArrayList<>(registry.keySet()); }

    /**
     * 设置开关：开启前核对依赖启用、文件 SHA256 与动画格式/版本兼容；失败自动回退（禁用并标 fallbackActive），
     * 绝不把异常抛给 UI 导致卡死。返回是否成功开启。
     */
    public boolean setEnabled(String id, boolean on) {
        Entry e = registry.get(id);
        if (e == null) return false;
        if (!on) {
            e.enabled = false;
            e.mounted = false;
            if (!e.fallbackActive) e.reason = "已关闭并卸载";
            return true;
        }
        try {
            for (ExtPackManifest.Dependency d : e.m.dependencies) {
                Entry dep = registry.get(d.id());
                if (dep == null) throw new ExtPackException("缺失依赖包: " + d.id());
                if (!ExtPackValidator.versionMatches(dep.m.version, d.versionRange())) {
                    throw new ExtPackException("依赖版本不匹配: " + d.id() + " 需 " + d.versionRange() + " 实际 " +
                            dep.m.version);
                }
                if (!dep.enabled || !dep.mounted) throw new ExtPackException("依赖包未启用挂载: " + d.id());
            }
            ExtPackValidator.ShaReport sr = ExtPackValidator.verifyFiles(e.baseDir, e.m);
            e.shaOk = sr.ok();
            if (!sr.ok()) throw new ExtPackException("SHA/文件校验失败: missing=" + sr.missing() + " mismatched=" +
                    sr.mismatched());
            if (e.m.layer == ExtPackLayer.AnimPack) AnimPackParser.validateAnimCompatibility(e.m, e.baseDir);
            e.enabled = true;
            e.mounted = true;
            e.fallbackActive = false;
            e.reason = "已启用挂载";
            return true;
        } catch (RuntimeException ex) {
            e.enabled = false;
            e.mounted = false;
            e.shaOk = false;
            e.fallbackActive = true;
            e.reason = "加载失败已回退内置默认: " + ex.getMessage();
            failureLog.add(id + " -> " + e.reason);
            return false;
        }
    }

    /** 启用全部依赖后启用（依赖先按拓扑开启）。 */
    public boolean enableWithDependencies(String id) {
        for (String dep : dependenciesOf(id)) if (!enableWithDependencies(dep)) return false;
        return setEnabled(id, true);
    }

    public List<String> dependenciesOf(String id) {
        Entry e = registry.get(id);
        List<String> out = new ArrayList<>();
        if (e != null) for (ExtPackManifest.Dependency d : e.m.dependencies) out.add(d.id());
        return out;
    }

    /** 独立挂载（层间互不干扰）：仅对已启用且通过校验的包生效。 */
    public boolean mount(String id) {
        Entry e = registry.get(id);
        if (e == null || !e.enabled) return false;
        e.mounted = true;
        return true;
    }

    /** 独立卸载：卸载单层不影响其他层启用/挂载状态。 */
    public boolean unmount(String id) {
        Entry e = registry.get(id);
        if (e == null) return false;
        e.mounted = false;
        e.reason = "已手动卸载";
        return true;
    }

    /** 设置用户优先级（前=高）；随后拓扑排序时同层无依赖冲突者按此序。 */
    public void setPriorityOrder(List<String> order) {
        List<String> clean = new ArrayList<>();
        for (String id : order) if (registry.containsKey(id) && !clean.contains(id)) clean.add(id);
        for (String id : registry.keySet()) if (!clean.contains(id)) clean.add(id);
        userOrder.clear();
        userOrder.addAll(clean);
        validateCycleFree(resolveOrder());
    }

    public boolean moveUp(String id) {
        int i = userOrder.indexOf(id);
        if (i <= 0) return false;
        userOrder.set(i, userOrder.get(i - 1));
        userOrder.set(i - 1, id);
        return true;
    }

    public boolean moveDown(String id) {
        int i = userOrder.indexOf(id);
        if (i < 0 || i >= userOrder.size() - 1) return false;
        userOrder.set(i, userOrder.get(i + 1));
        userOrder.set(i + 1, id);
        return true;
    }

    public List<String> priorityOrder() { return new ArrayList<>(userOrder); }

    /** 拓扑排序（依赖先序，同优先级按用户序）；循环依赖抛 ExtPackException。 */
    public List<String> resolveOrder() {
        Map<String, Integer> rank = new LinkedHashMap<>();
        for (int i = 0; i < userOrder.size(); i++) rank.put(userOrder.get(i), i);
        List<String> all = new ArrayList<>(registry.keySet());
        all.sort(Comparator.comparing(rank::get));
        List<String> result = new ArrayList<>();
        Set<String> done = new LinkedHashSet<>();
        while (result.size() < all.size()) {
            boolean progressed = false;
            for (String id : all) {
                if (done.contains(id)) continue;
                boolean depsOk = true;
                for (String dep : dependenciesOf(id)) {
                    if (registry.containsKey(dep) && !done.contains(dep)) { depsOk = false; break; }
                }
                if (depsOk) { done.add(id); result.add(id); progressed = true; }
            }
            if (!progressed) throw new ExtPackException("扩展包依赖存在循环，无法解析加载顺序");
        }
        return result;
    }

    private static void validateCycleFree(List<String> order) { if (order == null) throw new ExtPackException(
            "排序为空"); }

    public List<PackState> states() {
        List<PackState> out = new ArrayList<>();
        for (String id : resolveOrder()) out.add(registry.get(id).state());
        return out;
    }

    public PackState state(String id) {
        Entry e = registry.get(id);
        return e == null ? null : e.state();
    }

    public List<String> failureLog() { return new ArrayList<>(failureLog); }

    /** 重新执行全量 SHA256 核对（不改变开关，仅刷新 shaOk 字段）。 */
    public boolean recheckSha(String id) {
        Entry e = registry.get(id);
        if (e == null) return false;
        ExtPackValidator.ShaReport sr = ExtPackValidator.verifyFiles(e.baseDir, e.m);
        e.shaOk = sr.ok();
        if (!sr.ok() && e.enabled) {
            e.enabled = false; e.mounted = false; e.fallbackActive = true;
            e.reason = "运行中 SHA 失配，已回退内置默认";
            failureLog.add(id + " -> " + e.reason);
        }
        return e.shaOk;
    }

    /** 按角色粒度资产回退：AnimPack（覆盖 cid 且已挂载可用）→ PortraitPack（覆盖 cid 或 genericFallback）→ 通用待机。 */
    public AssetResolution resolveForCid(int cid) {
        String reasonAnim = "无覆盖该角色的可用 AnimPack";
        for (String id : resolveOrder()) {
            Entry e = registry.get(id);
            if (e.m.layer != ExtPackLayer.AnimPack) continue;
            if (!usable(e)) continue;
            if (e.m.cidList.contains(cid)) {
                String root = e.m.skeletonRoot;
                double sc = computeAttachScale(id, 160f, 160f);
                return new AssetResolution(cid, "ANIM", e.m.layer.code(), id, root, e.m.animFormat, sc,
                        "命中角色 AnimPack");
            }
        }
        for (int pass = 0; pass < 2; pass++) {
            for (String id : resolveOrder()) {
                Entry e = registry.get(id);
                if (e.m.layer != ExtPackLayer.PortraitPack || !usable(e)) continue;
                boolean covers = pass == 0 ? e.m.cidList.contains(cid)
                        : (e.m.cidList.isEmpty() && e.m.genericFallback);
                if (covers && e.m.portraitPath != null && !e.m.portraitPath.isBlank()) {
                    return new AssetResolution(cid, "PORTRAIT", e.m.layer.code(), id, e.m.portraitPath, "", 1.0,
                            reasonAnim + "，回退静态立绘");
                }
            }
        }
        return new AssetResolution(cid, "FALLBACK", "", "", genericStandbyPath, "generic", 1.0,
                "无可用 AnimPack/静态立绘，降级通用待机，不卡死");
    }

    private boolean usable(Entry e) {
        return e.enabled && e.mounted && e.shaOk && !e.fallbackActive;
    }

    /** 挂点缩放适配：按目标框与骨骼基准 160x160 等比缩放并乘挂点自身 scale。 */
    public double computeAttachScale(String packId, float targetW, float targetH) {
        Entry e = registry.get(packId);
        double base = 160.0;
        if (e != null) for (ExtPackManifest.AttachPoint ap : e.m.attachPoints.values()) {
            return Math.min(targetW, targetH) / base * ap.scale();
        }
        return Math.min(targetW, targetH) / base;
    }
}
