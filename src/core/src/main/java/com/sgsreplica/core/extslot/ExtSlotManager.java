package com.sgsreplica.core.extslot;

import java.io.ByteArrayOutputStream;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.InflaterInputStream;

/**
 * V1 扩展插槽管理器（纯 Java，无 Android/libGDX 依赖）。
 *
 * <p>契约与无名杀 1:1：扩展目录为 {@code extension/<扩展名>/extension.js} 及自有资源。
 * 本类只做「探测 → 流式解压落盘 → 写启用列表」与基础管理（启用/停用/排序/删除/回滚），
 * 不执行扩展 JS、不识别或修改扩展内素材版权信息、不内置任何官方域名或 CDN。
 *
 * <p>安全约束：
 * <ul>
 *   <li>ZIP-Slip：所有条目名做规范化，含 {@code ..} 或绝对路径的条目一律拒绝落盘；</li>
 *   <li>只写 {@code extension/<勾选扩展>/} 下的条目，ZIP 的 {@code game/character/image/audio/mode} 等主体目录一律跳过；</li>
 *   <li>先解到 {@code extension/.tmp_<名>/}，成功后再原子改名；失败/取消清理临时目录并回滚备份；</li>
 *   <li>覆盖安装前把旧目录备份到 {@code extension/.bak_<名>/}，可回滚到上一版；</li>
 *   <li>安装后默认不启用（{@code enabled=false}），必须显式 {@link #setEnabled(String, boolean)}。</li>
 * </ul>
 */
public final class ExtSlotManager {
    private static final String EXT_SEG = "extension/";
    private static final String INDEX_NAME = ".index.json";

    /** 探测到的单个扩展（只读自 ZIP 中央目录，不解压）。 */
    public static final class ProbeItem {
        public final String name;
        public final long files;
        public final long bytes;
        public final boolean hasEntry;
        public final boolean installed;

        ProbeItem(String name, long files, long bytes, boolean hasEntry, boolean installed) {
            this.name = name;
            this.files = files;
            this.bytes = bytes;
            this.hasEntry = hasEntry;
            this.installed = installed;
        }
    }

    /** 一次 ZIP 探测结果：剥离外层壳后的前缀 + 扩展清单。 */
    public static final class ProbeResult {
        public final String prefix;
        public final List<ProbeItem> items;
        public final boolean hasExtensionSection;

        ProbeResult(String prefix, List<ProbeItem> items, boolean hasExtensionSection) {
            this.prefix = prefix;
            this.items = Collections.unmodifiableList(items);
            this.hasExtensionSection = hasExtensionSection;
        }
    }

    /** 已安装扩展条目（索引持久化）。 */
    public static final class Entry {
        public String name = "";
        public String source = "";
        public long installedAt;
        public long files;
        public long bytes;
        public boolean hasEntry = true;
        public String sha = "";
        public boolean enabled = false;
        public int order = 0;

        public String toJson() {
            return "{\"name\":\"" + J.esc(name) + "\",\"source\":\"" + J.esc(source) + "\",\"installedAt\":"
                    + installedAt + ",\"files\":" + files + ",\"bytes\":" + bytes + ",\"hasEntry\":" + hasEntry
                    + ",\"sha\":\"" + J.esc(sha) + "\",\"enabled\":" + enabled + ",\"order\":" + order + "}";
        }
    }

    /** 安装进度回调（在调用线程触发）。 */
    public interface ProgressListener {
        void onProgress(String name, long doneBytes, long totalBytes, int doneFiles, int totalFiles);
    }

    /** 安装结果。 */
    public static final class InstallReport {
        public final List<String> installed = new ArrayList<>();
        public final List<String> skipped = new ArrayList<>();
        public final List<String> failed = new ArrayList<>();
        public boolean cancelled;
        public long bytesWritten;
    }

    private final Path root;
    private final List<Entry> entries = new ArrayList<>();
    private String lastError = "";
    /** M26：默认启用导入的 UI 扩展（运行时由 AndroidLauncher 打开；core 单测保持 V1 默认关）。 */
    private boolean autoEnableUiExtensions = false;
    private String lastPresetJson = "";

    public ExtSlotManager(Path extensionRoot) {
        this.probeOnly = false;
        this.root = extensionRoot.toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new ExtSlotException("无法创建扩展目录: " + root, e);
        }
        loadIndex();
    }

    /** 只读探测专用实例：不创建目录、不写索引，保证「非扩展包零落盘」。 */
    public static ExtSlotManager forProbeOnly() {
        return new ExtSlotManager(Paths.get(""), true);
    }

    private ExtSlotManager(Path ignored, boolean probeOnly) {
        this.root = Paths.get("/__m26_probe_only__");
        this.probeOnly = probeOnly;
    }

    private final boolean probeOnly;

    /** JSON 字符串转义（供 Android 层拼装桥接 JSON）。 */
    public static String escape(String s) {
        return J.esc(s);
    }

    public Path root() {
        return root;
    }

    public String lastError() {
        return lastError;
    }

    /** M26：打开后，导入的 UI 扩展默认启用并写入 lib.config.extensions。 */
    public void setAutoEnableUiExtensions(boolean on) {
        this.autoEnableUiExtensions = on;
    }

    public boolean isAutoEnableUiExtensions() {
        return autoEnableUiExtensions;
    }

    /** 最近一次合入的设置预设摘要（供状态条/UI 显示）。 */
    public String lastPresetJson() {
        return lastPresetJson;
    }

    /** 判断扩展名是否为 UI / 皮肤 / 主题类（M26 自动启用目标）。 */
    public static boolean isUiExtension(String name) {
        if (name == null) {
            return false;
        }
        String n = name.toLowerCase();
        return n.contains("ui") || n.contains("手杀") || n.contains("十周年")
                || n.contains("皮肤") || n.contains("主题") || n.contains("如真似幻")
                || n.contains("decade") || n.contains("skin") || n.contains("theme");
    }

    // ================= 探测 =================

    /**
     * 探测 ZIP 是否为无名杀扩展包：找 {@code [外层壳/]extension/<名>/extension.js}。
     * 不带 {@code extension/} 段的包直接报错，不写任何文件。
     */
    public ProbeResult probe(Path zipFile) {
        if (zipFile == null || !Files.isRegularFile(zipFile)) {
            throw new ExtSlotException("文件不存在或不可读：" + zipFile);
        }
        String fileName = zipFile.getFileName().toString();
        if (!fileName.toLowerCase().endsWith(".zip")) {
            throw new ExtSlotException("仅支持 .zip 格式的扩展包：" + fileName);
        }
        List<String> names = new ArrayList<>();
        Map<String, Long> sizes = new LinkedHashMap<>();
        try (ZipFile zf = new ZipFile(zipFile.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry ze = en.nextElement();
                String n = cleanName(ze.getName());
                if (n.isEmpty()) {
                    continue;
                }
                names.add(n);
                if (!ze.isDirectory()) {
                    sizes.put(n, ze.getSize() < 0 ? 0L : ze.getSize());
                }
            }
        } catch (IOException e) {
            throw new ExtSlotException("不是有效的 ZIP 文件：" + fileName, e);
        }
        return aggregate(fileName, names, sizes);
    }

    /**
     * 三源一等入口：目录 / .zip / .apk（懒人包双层解析）/ .7z（明确报错）。
     * 与规格第五节一致：格式自动探测，无需用户区分。
     */
    public ProbeResult probeAny(Path source) {
        if (source == null) {
            throw new ExtSlotException("未选择导入来源");
        }
        if (Files.isDirectory(source)) {
            return probeDirectory(source);
        }
        String fn = source.getFileName().toString().toLowerCase();
        if (fn.endsWith(".zip")) {
            return probe(source);
        }
        if (fn.endsWith(".apk")) {
            return probeApk(source);
        }
        if (fn.endsWith(".7z")) {
            throw new ExtSlotException("暂不支持 .7z 资源包：请先把 7z 解压出 extension/ 目录用「从文件夹导入」，或转存为 ZIP 后导入");
        }
        // 其他扩展名按 ZIP 试一次（懒人包作者命名随意），失败给出统一口径
        try {
            return probe(source);
        } catch (ExtSlotException e) {
            throw new ExtSlotException("不支持的导入来源（仅支持 ZIP / 懒人包 APK / 目录）：" + source.getFileName());
        }
    }

    /**
     * 三源安装入口：按来源类型分发到 ZIP / APK 双层 / 目录安装。
     */
    public InstallReport installAny(Path source, Set<String> selected, ProgressListener listener, AtomicBoolean cancel) {
        if (source == null) {
            throw new ExtSlotException("未选择导入来源");
        }
        if (Files.isDirectory(source)) {
            return installFromDirectory(source, selected, listener, cancel);
        }
        String fn = source.getFileName().toString().toLowerCase();
        if (fn.endsWith(".apk")) {
            return installApk(source, selected, listener, cancel);
        }
        return install(source, selected, listener, cancel);
    }

    /**
     * 探测目录：递归遍历，找 {@code [外层壳/]extension/<名>/extension.js}（目录本身就是扩展根时前缀为空）。
     */
    public ProbeResult probeDirectory(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            throw new ExtSlotException("目录不存在或不可读：" + dir);
        }
        List<String> names = new ArrayList<>();
        Map<String, Long> sizes = new LinkedHashMap<>();
        final Path baseDir = dir.toAbsolutePath().normalize();
        try {
            Files.walk(baseDir).filter(Files::isRegularFile).forEach(f -> {
                String rel = baseDir.relativize(f.toAbsolutePath().normalize()).toString().replace('\\', '/');
                if (rel.isEmpty()) {
                    return;
                }
                names.add(rel);
                try {
                    sizes.put(rel, Files.size(f));
                } catch (IOException ignored) {
                    sizes.put(rel, 0L);
                }
            });
        } catch (IOException e) {
            throw new ExtSlotException("无法遍历目录：" + dir, e);
        }
        return aggregate(dir.getFileName().toString(), names, sizes);
    }

    /** 共用聚合：从「文件名 → 大小」清单中剥离外层壳并汇总各扩展。 */
    private ProbeResult aggregate(String sourceName, List<String> names, Map<String, Long> sizes) {
        String prefix = null;
        Set<String> extNames = new LinkedHashSet<>();
        for (String n : names) {
            int idx = n.indexOf(EXT_SEG);
            if (idx < 0) {
                continue;
            }
            String pre = n.substring(0, idx);
            String rest = n.substring(idx + EXT_SEG.length());
            int slash = rest.indexOf('/');
            if (slash <= 0) {
                continue;
            }
            String extName = rest.substring(0, slash);
            String tail = rest.substring(slash + 1);
            if ("extension.js".equals(tail) && !extName.startsWith(".")) {
                if (prefix == null) {
                    prefix = pre;
                }
                if (!pre.equals(prefix)) {
                    // 多根：以出现最多的那个为准，其余忽略（保守）
                    continue;
                }
                extNames.add(extName);
            }
        }
        if (prefix == null || extNames.isEmpty()) {
            throw new ExtSlotException("不是无名杀扩展包：未找到 extension/<扩展名>/extension.js（来源：" + sourceName + "）");
        }

        Map<String, long[]> agg = new LinkedHashMap<>(); // name -> {files, bytes}
        for (String ex : extNames) {
            agg.put(ex, new long[] {0L, 0L});
        }
        String base = prefix + EXT_SEG;
        for (String n : names) {
            if (!n.startsWith(base)) {
                continue;
            }
            String rest = n.substring(base.length());
            int slash = rest.indexOf('/');
            if (slash <= 0) {
                continue;
            }
            String ex = rest.substring(0, slash);
            long[] a = agg.get(ex);
            if (a == null) {
                continue;
            }
            if (n.endsWith("/")) {
                continue;
            }
            a[0]++;
            a[1] += sizes.getOrDefault(n, 0L);
        }
        List<ProbeItem> items = new ArrayList<>();
        for (Map.Entry<String, long[]> e : agg.entrySet()) {
            String ex = e.getKey();
            items.add(new ProbeItem(ex, e.getValue()[0], e.getValue()[1], true, findEntry(ex) != null));
        }
        items.sort(Comparator.comparingLong((ProbeItem p) -> p.bytes).reversed());
        return new ProbeResult(prefix, items, true);
    }

    // ================= 安装 =================

    /**
     * 流式安装：仅解压选中扩展的 {@code extension/<名>/...} 条目。
     *
     * @param zipFile 源 ZIP
     * @param selected 勾选的扩展名（必须来自 {@link #probe(Path)}）
     * @param listener 进度回调，可为 null
     * @param cancel 取消标志，可为 null
     */
    public InstallReport install(Path zipFile, Set<String> selected, ProgressListener listener, AtomicBoolean cancel) {
        if (selected == null || selected.isEmpty()) {
            throw new ExtSlotException("未勾选任何扩展");
        }
        ProbeResult pr = probe(zipFile);
        Map<String, ProbeItem> wanted = new LinkedHashMap<>();
        for (ProbeItem it : pr.items) {
            if (selected.contains(it.name)) {
                wanted.put(it.name, it);
            }
        }
        if (wanted.isEmpty()) {
            throw new ExtSlotException("勾选的扩展不在该 ZIP 中");
        }
        long need = 0;
        int totalFiles = 0;
        for (ProbeItem it : wanted.values()) {
            need += it.bytes;
            totalFiles += (int) it.files;
        }
        long usable = root.toFile().getUsableSpace();
        if (usable > 0 && need > 0 && usable < need + 8L * 1024 * 1024) {
            throw new ExtSlotException("存储空间不足：需 " + fmtBytes(need) + " / 剩余 " + fmtBytes(usable));
        }

        InstallReport report = new InstallReport();
        String base = pr.prefix + EXT_SEG;
        String srcName = zipFile.getFileName().toString();
        long doneBytes = 0;
        int doneFiles = 0;
        MessageDigest digest = sha256();

        // 每个扩展先清临时目录
        Map<String, Path> tmpDirs = new LinkedHashMap<>();
        for (String name : wanted.keySet()) {
            Path tmp = root.resolve(".tmp_" + name);
            deleteTree(tmp);
            try {
                Files.createDirectories(tmp);
            } catch (IOException e) {
                throw new ExtSlotException("无法创建临时目录: " + tmp, e);
            }
            tmpDirs.put(name, tmp);
        }

        boolean ok = false;
        try (ZipFile zf = new ZipFile(zipFile.toFile())) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                if (cancel != null && cancel.get()) {
                    report.cancelled = true;
                    ok = true; // 走正常清理流程
                    break;
                }
                ZipEntry ze = en.nextElement();
                String n = cleanName(ze.getName());
                if (!n.startsWith(base)) {
                    continue;
                }
                String rest = n.substring(base.length());
                int slash = rest.indexOf('/');
                if (slash <= 0) {
                    continue;
                }
                String extName = rest.substring(0, slash);
                ProbeItem item = wanted.get(extName);
                if (item == null) {
                    continue;
                }
                if (rest.endsWith("/")) {
                    continue; // 目录条目按需创建
                }
                String rel = rest.substring(slash + 1);
                if (!safeRelative(rel)) {
                    report.skipped.add(extName + ":" + rel + "（非法路径，已拒绝）");
                    continue;
                }
                Path tmp = tmpDirs.get(extName);
                Path target = tmp.resolve(rel).normalize();
                if (!target.startsWith(tmp)) {
                    report.skipped.add(extName + ":" + rel + "（路径越界，已拒绝）");
                    continue;
                }
                try {
                    Path parent = target.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    long written;
                    try (InputStream in = new BufferedInputStream(zf.getInputStream(ze))) {
                        written = copy(in, target, cancel);
                    }
                    doneFiles++;
                    doneBytes += written;
                    report.bytesWritten += written;
                    digest.update((extName + "/" + rel + "\n").getBytes(StandardCharsets.UTF_8));
                    if (listener != null) {
                        listener.onProgress(extName, doneBytes, need, doneFiles, totalFiles);
                    }
                } catch (IOException ioe) {
                    throw new ExtSlotException("解压失败：" + extName + "/" + rel + " - " + ioe.getMessage(), ioe);
                }
            }
            ok = true;
        } catch (IOException e) {
            throw new ExtSlotException("读取 ZIP 失败：" + e.getMessage(), e);
        } finally {
            if (!ok) {
                for (Path tmp : tmpDirs.values()) {
                    deleteTree(tmp);
                }
            }
        }

        if (report.cancelled) {
            for (Path tmp : tmpDirs.values()) {
                deleteTree(tmp);
            }
            return report;
        }
        commitAll(tmpDirs, wanted, zipFile.getFileName().toString(), report, hex(digest.digest()));
        return report;
    }

    /** 共用提交：临时目录 → 原子改名落盘（覆盖前备份 .bak_，可回滚），并更新索引。 */
    private void commitAll(Map<String, Path> tmpDirs, Map<String, ProbeItem> wanted, String srcName,
            InstallReport report, String sha) {
        for (Map.Entry<String, Path> e : tmpDirs.entrySet()) {
            String name = e.getKey();
            Path tmp = e.getValue();
            ProbeItem item = wanted.get(name);
            try {
                if (!Files.exists(tmp.resolve("extension.js"))) {
                    deleteTree(tmp);
                    report.failed.add(name + "：缺少 extension.js");
                    continue;
                }
                Path dest = root.resolve(name);
                Path bak = root.resolve(".bak_" + name);
                if (Files.exists(dest)) {
                    deleteTree(bak);
                    Files.move(dest, bak, StandardCopyOption.ATOMIC_MOVE);
                }
                try {
                    Files.move(tmp, dest, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException moveErr) {
                    // 回滚：恢复备份
                    if (Files.exists(bak) && !Files.exists(dest)) {
                        try {
                            Files.move(bak, dest, StandardCopyOption.ATOMIC_MOVE);
                        } catch (IOException ignored) {
                            // 已尽力恢复
                        }
                    }
                    throw moveErr;
                }
                Entry entry = findEntry(name);
                if (entry == null) {
                    entry = new Entry();
                    entry.name = name;
                    entries.add(entry);
                }
                entry.source = srcName;
                entry.installedAt = System.currentTimeMillis();
                entry.files = item == null ? 0 : item.files;
                entry.bytes = item == null ? 0 : item.bytes;
                entry.hasEntry = true;
                entry.sha = sha;
                // V1 默认不自动启用；M26 运行时开启后，UI/皮肤/主题扩展默认启用
                entry.enabled = autoEnableUiExtensions && isUiExtension(name);
                normalizeOrder();
                saveIndex();
                report.installed.add(name);
            } catch (IOException ioe) {
                deleteTree(tmp);
                report.failed.add(name + "：" + ioe.getMessage());
            }
        }
        writeEnabledList();
    }

    /**
     * 从目录安装：只复制 {@code [外层壳/]extension/<勾选扩展>/} 下的文件到临时目录，
     * 成功后原子改名落盘（与 ZIP 安装同一套备份/回滚/索引逻辑）。
     */
    public InstallReport installFromDirectory(Path dir, Set<String> selected, ProgressListener listener,
            AtomicBoolean cancel) {
        if (selected == null || selected.isEmpty()) {
            throw new ExtSlotException("未勾选任何扩展");
        }
        ProbeResult pr = probeDirectory(dir);
        Map<String, ProbeItem> wanted = new LinkedHashMap<>();
        for (ProbeItem it : pr.items) {
            if (selected.contains(it.name)) {
                wanted.put(it.name, it);
            }
        }
        if (wanted.isEmpty()) {
            throw new ExtSlotException("勾选的扩展不在该目录中");
        }
        return copyTreeAndCommit(dir, pr.prefix + EXT_SEG, wanted, dir.getFileName().toString(), listener, cancel);
    }

    /** 目录源共用拷贝流程：建临时目录 → 逐文件复制 → 提交。 */
    private InstallReport copyTreeAndCommit(Path dir, String base, Map<String, ProbeItem> wanted, String srcName,
            ProgressListener listener, AtomicBoolean cancel) {
        long need = 0;
        int totalFiles = 0;
        for (ProbeItem it : wanted.values()) {
            need += it.bytes;
            totalFiles += (int) it.files;
        }
        long usable = root.toFile().getUsableSpace();
        if (usable > 0 && need > 0 && usable < need + 8L * 1024 * 1024) {
            throw new ExtSlotException("存储空间不足：需 " + fmtBytes(need) + " / 剩余 " + fmtBytes(usable));
        }
        InstallReport report = new InstallReport();
        MessageDigest digest = sha256();
        Map<String, Path> tmpDirs = new LinkedHashMap<>();
        for (String name : wanted.keySet()) {
            Path tmp = root.resolve(".tmp_" + name);
            deleteTree(tmp);
            try {
                Files.createDirectories(tmp);
            } catch (IOException e) {
                throw new ExtSlotException("无法创建临时目录: " + tmp, e);
            }
            tmpDirs.put(name, tmp);
        }
        boolean ok = false;
        long doneBytes = 0;
        int doneFiles = 0;
        final Path baseDir = dir.toAbsolutePath().normalize();
        try {
            List<Path> files;
            try {
                files = Files.walk(baseDir).filter(Files::isRegularFile).collect(java.util.stream.Collectors.toList());
            } catch (IOException e) {
                throw new ExtSlotException("无法遍历目录：" + dir, e);
            }
            for (Path f : files) {
                if (cancel != null && cancel.get()) {
                    report.cancelled = true;
                    break;
                }
                String rel = baseDir.relativize(f).toString().replace('\\', '/');
                if (!rel.startsWith(base)) {
                    continue;
                }
                String rest = rel.substring(base.length());
                int slash = rest.indexOf('/');
                if (slash <= 0) {
                    continue;
                }
                String extName = rest.substring(0, slash);
                if (!wanted.containsKey(extName)) {
                    continue;
                }
                String fileRel = rest.substring(slash + 1);
                if (!safeRelative(fileRel)) {
                    report.skipped.add(extName + ":" + fileRel + "（非法路径，已拒绝）");
                    continue;
                }
                Path tmp = tmpDirs.get(extName);
                Path target = tmp.resolve(fileRel).normalize();
                if (!target.startsWith(tmp)) {
                    report.skipped.add(extName + ":" + fileRel + "（路径越界，已拒绝）");
                    continue;
                }
                try {
                    Path parent = target.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    long written;
                    try (InputStream in = new BufferedInputStream(Files.newInputStream(f))) {
                        written = copy(in, target, cancel);
                    }
                    doneFiles++;
                    doneBytes += written;
                    report.bytesWritten += written;
                    digest.update((extName + "/" + fileRel + "\n").getBytes(StandardCharsets.UTF_8));
                    if (listener != null) {
                        listener.onProgress(extName, doneBytes, need, doneFiles, totalFiles);
                    }
                } catch (IOException ioe) {
                    throw new ExtSlotException("复制失败：" + extName + "/" + fileRel + " - " + ioe.getMessage(), ioe);
                }
            }
            ok = true;
        } finally {
            if (!ok) {
                for (Path tmp : tmpDirs.values()) {
                    deleteTree(tmp);
                }
            }
        }
        if (report.cancelled) {
            for (Path tmp : tmpDirs.values()) {
                deleteTree(tmp);
            }
            return report;
        }
        commitAll(tmpDirs, wanted, srcName, report, hex(digest.digest()));
        return report;
    }

    // ================= APK 双层解析（懒人包：APK=ZIP，内嵌 assets/*.zip） =================

    /** 中央目录条目：懒人包双层解析 / 29 GB ZIP64 探测所需的最小字段集。 */
    static final class CdEntry {
        final String name;
        final long compSize;
        final long uncompSize;
        final int method; // 0=STORE, 8=DEFLATE
        final long localOffset; // 本地头在宿主文件中的绝对偏移
        private long dataOffset = -1; // 懒解析：探测中央目录时不做 14 万次随机读

        CdEntry(String name, long compSize, long uncompSize, int method, long localOffset) {
            this.name = name;
            this.compSize = compSize;
            this.uncompSize = uncompSize;
            this.method = method;
            this.localOffset = localOffset;
        }

        long dataOffset(FileChannel ch) throws IOException {
            if (dataOffset < 0) {
                ByteBuffer lfh = ByteBuffer.allocate(30);
                ch.position(localOffset);
                readFully(ch, lfh);
                byte[] l = lfh.array();
                if (u32(l, 0) != LFH_SIG) {
                    throw new IOException("本地头签名错误：" + name);
                }
                dataOffset = localOffset + 30L + u16(l, 26) + u16(l, 28);
            }
            return dataOffset;
        }

        @Override
        public String toString() {
            return name + " comp=" + compSize + " method=" + method + " local@" + localOffset;
        }
    }

    private static final long EOCD_SIG = 0x06054b50L;
    private static final long ZIP64_EOCD_SIG = 0x06064b50L;
    private static final long ZIP64_LOC_SIG = 0x07064b50L;
    private static final long CDH_SIG = 0x02014b50L;
    private static final long LFH_SIG = 0x04034b50L;

    /**
     * 解析一份 ZIP 的中央目录（base=0 时为普通 ZIP；base>0 时为内嵌在 APK 里的资源包，
     * size 为内嵌包字节数，所有偏移都以 base 为基准换算成宿主文件绝对偏移）。
     * 支持 ZIP64（29 GB / 14 万条目懒人包必需）与 UTF-8 / GBK 文件名。
     * 探测只读中央目录，不对每个条目做随机读。
     */
    private static List<CdEntry> parseCentralDir(FileChannel ch, long base, long size) throws IOException {
        int scanLen = (int) Math.min(size, 22L + 65535L);
        ByteBuffer tail = ByteBuffer.allocate(scanLen);
        ch.position(base + size - scanLen);
        readFully(ch, tail);
        byte[] b = tail.array();
        int eocd = -1;
        for (int i = b.length - 22; i >= 0; i--) {
            if (u32(b, i) == EOCD_SIG) {
                eocd = i;
                break;
            }
        }
        if (eocd < 0) {
            throw new IOException("找不到 ZIP 中央目录（EOCD）");
        }
        long total = u16(b, eocd + 10);
        long cdOffset = u32(b, eocd + 16);
        long cdSize = u32(b, eocd + 12);
        // ZIP64 EOCD Locator 紧邻 EOCD 前 20 字节
        int loc = eocd - 20;
        if (loc >= 0 && u32(b, loc) == ZIP64_LOC_SIG) {
            long z64Eocd = u64(b, loc + 8);
            ByteBuffer z64 = ByteBuffer.allocate(56);
            ch.position(z64Eocd);
            readFully(ch, z64);
            byte[] z = z64.array();
            if (u32(z, 0) == ZIP64_EOCD_SIG) {
                total = u64(z, 32);
                cdSize = u64(z, 40);
                cdOffset = u64(z, 48);
            }
        }
        if (cdSize < 0 || cdSize > 512L * 1024 * 1024) {
            throw new IOException("中央目录尺寸异常：" + cdSize);
        }
        ByteBuffer cd = ByteBuffer.allocate((int) cdSize);
        ch.position(base + cdOffset);
        readFully(ch, cd);
        byte[] c = cd.array();
        List<CdEntry> out = new ArrayList<>((int) Math.min(total, 200_000L));
        int p = 0;
        for (long i = 0; i < total && p + 46 <= c.length; i++) {
            if (u32(c, p) != CDH_SIG) {
                break;
            }
            int flags = u16(c, p + 8);
            int method = u16(c, p + 10);
            long compSize = u32(c, p + 20);
            long uncompSize = u32(c, p + 24);
            int nameLen = u16(c, p + 28);
            int extraLen = u16(c, p + 30);
            int commentLen = u16(c, p + 32);
            long localOffset = u32(c, p + 42);
            if (p + 46 + nameLen > c.length) {
                break;
            }
            int extraStart = p + 46 + nameLen;
            if (extraStart + extraLen > c.length) {
                break;
            }
            if (compSize == 0xFFFFFFFFL || uncompSize == 0xFFFFFFFFL || localOffset == 0xFFFFFFFFL) {
                int ep = extraStart;
                while (ep + 4 <= extraStart + extraLen) {
                    int hid = u16(c, ep);
                    int hsz = u16(c, ep + 2);
                    int vp = ep + 4;
                    if (hid == 0x0001) {
                        if (uncompSize == 0xFFFFFFFFL && vp + 8 <= ep + 4 + hsz) {
                            uncompSize = u64(c, vp);
                            vp += 8;
                        }
                        if (compSize == 0xFFFFFFFFL && vp + 8 <= ep + 4 + hsz) {
                            compSize = u64(c, vp);
                            vp += 8;
                        }
                        if (localOffset == 0xFFFFFFFFL && vp + 8 <= ep + 4 + hsz) {
                            localOffset = u64(c, vp);
                        }
                        break;
                    }
                    ep += 4 + hsz;
                }
            }
            String name = decodeZipName(c, p + 46, nameLen, flags);
            out.add(new CdEntry(name, compSize, uncompSize, method, base + localOffset));
            p += 46 + nameLen + extraLen + commentLen;
        }
        return out;
    }

    private static String decodeZipName(byte[] b, int off, int len, int flags) {
        byte[] raw = new byte[len];
        System.arraycopy(b, off, raw, 0, len);
        if ((flags & 0x800) != 0) {
            return new String(raw, StandardCharsets.UTF_8);
        }
        try {
            return java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(raw)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            // 未设 UTF-8 标志且含中文的旧 ZIP 多为 GBK（夜雨懒人包常见）
            try {
                return new String(raw, "GBK");
            } catch (java.io.UnsupportedEncodingException ignored) {
                return new String(raw, StandardCharsets.UTF_8);
            }
        }
    }

    private static void readFully(FileChannel ch, ByteBuffer buf) throws IOException {
        while (buf.hasRemaining()) {
            int n = ch.read(buf);
            if (n < 0) {
                throw new IOException("文件被截断");
            }
        }
    }

    private static int u16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static long u32(byte[] b, int off) {
        return (b[off] & 0xFFL) | ((b[off + 1] & 0xFFL) << 8) | ((b[off + 2] & 0xFFL) << 16)
                | ((b[off + 3] & 0xFFL) << 24);
    }

    private static long u64(byte[] b, int off) {
        return u32(b, off) | (u32(b, off + 4) << 32);
    }

    /** 在宿主文件的 [dataOffset, dataOffset+compSize) 区间上打开条目流；STORE 直取、DEFLATE 边读边解压。 */
    private static InputStream entryStream(FileChannel ch, long dataOffset, long compSize, int method) {
        InputStream raw = new BoundedChannelStream(ch, dataOffset, compSize);
        return method == 8 ? new InflaterInputStream(raw, new java.util.zip.Inflater(true), 64 * 1024) : raw;
    }

    /** 定界通道流：单线程顺序读，read 前定位，最多读到 dataOffset+limit。 */
    private static final class BoundedChannelStream extends InputStream {
        private final FileChannel ch;
        private long pos;
        private final long limit;
        private final byte[] one = new byte[1];

        BoundedChannelStream(FileChannel ch, long start, long limit) {
            this.ch = ch;
            this.pos = start;
            this.limit = start + limit;
        }

        @Override
        public int read() throws IOException {
            int n = read(one, 0, 1);
            return n < 0 ? -1 : (one[0] & 0xFF);
        }

        @Override
        public int read(byte[] buf, int off, int len) throws IOException {
            if (len == 0) {
                return 0;
            }
            long remain = limit - pos;
            if (remain <= 0) {
                return -1;
            }
            int want = (int) Math.min(len, remain);
            ch.position(pos);
            ByteBuffer bb = ByteBuffer.wrap(buf, off, want);
            int total = 0;
            while (bb.hasRemaining()) {
                int n = ch.read(bb);
                if (n < 0) {
                    break;
                }
                total += n;
                pos += n;
            }
            return total == 0 ? -1 : total;
        }
    }

    /**
     * 探测懒人包 APK：APK 本身就是 ZIP。读外层中央目录定位内嵌资源包
     * （优先 assets/noname-decade.zip，其次 assets/*.zip / *.obb；*.7z 明确报错），
     * 内嵌包 STORE 直取（零拷贝）再解析其中央目录，找出 extension/ 段。
     * 全程只读两份中央目录，不整体解压 APK。
     */
    public ProbeResult probeApk(Path apkFile) {
        try (RandomAccessFile raf = new RandomAccessFile(apkFile.toFile(), "r");
             FileChannel ch = raf.getChannel()) {
            long size = raf.length();
            List<CdEntry> outer = parseCentralDir(ch, 0, size);
            CdEntry inner = findInnerPack(outer);
            if (inner.method == 8) {
                // DEFLATE 内嵌包回退：把外层条目解压还原成内嵌 zip 再按普通 ZIP 探测
                Path tmpZip = java.nio.file.Files.createTempFile("ext_inner_", ".zip");
                extractEntry(ch, inner, tmpZip);
                try (ZipFile zf = new ZipFile(tmpZip.toFile())) {
                    List<String> names = new ArrayList<>();
                    Map<String, Long> sizes = new LinkedHashMap<>();
                    Enumeration<? extends ZipEntry> en = zf.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry ze = en.nextElement();
                        String n = cleanName(ze.getName());
                        if (n.isEmpty()) {
                            continue;
                        }
                        names.add(n);
                        if (!ze.isDirectory()) {
                            sizes.put(n, ze.getSize() < 0 ? 0L : ze.getSize());
                        }
                    }
                    return aggregate(apkFile.getFileName().toString(), names, sizes);
                } finally {
                    java.nio.file.Files.deleteIfExists(tmpZip);
                }
            }
            List<CdEntry> innerCd = parseCentralDir(ch, inner.dataOffset(ch), inner.compSize);
            List<String> names = new ArrayList<>();
            Map<String, Long> sizes = new LinkedHashMap<>();
            for (CdEntry e : innerCd) {
                String n = cleanName(e.name);
                if (n.isEmpty() || n.endsWith("/")) {
                    continue;
                }
                names.add(n);
                sizes.put(n, e.uncompSize);
            }
            return aggregate(apkFile.getFileName().toString(), names, sizes);
        } catch (ExtSlotException e) {
            throw e;
        } catch (IOException e) {
            throw new ExtSlotException("不是有效的懒人包 APK（ZIP 解析失败）：" + apkFile.getFileName(), e);
        }
    }

    /** 在外层中央目录中找内嵌资源包：优先 assets/noname-decade.zip，其次 assets/*.zip / *.obb / *.7z。 */
    private static CdEntry findInnerPack(List<CdEntry> outer) {
        CdEntry fallback = null;
        CdEntry sevenZ = null;
        for (CdEntry e : outer) {
            String n = e.name.toLowerCase();
            if ("assets/noname-decade.zip".equals(e.name)) {
                return e;
            }
            if (fallback == null && n.startsWith("assets/") && n.endsWith(".zip")) {
                fallback = e;
            } else if (fallback == null && sevenZ == null && n.startsWith("assets/") && n.endsWith(".7z")) {
                sevenZ = e;
            }
        }
        if (fallback != null) {
            return fallback;
        }
        if (sevenZ != null) {
            throw new ExtSlotException("APK 内嵌的是 .7z 资源包（" + sevenZ.name
                    + "）：请先解压出 extension/ 目录用「从文件夹导入」，或转存为 ZIP 后导入");
        }
        throw new ExtSlotException("不是懒人包 APK：assets/ 下未找到内嵌资源包（noname-decade.zip / *.zip / *.obb）");
    }

    /** 把宿主文件中某条目的数据区（自动处理 STORE/DEFLATE）流式写到目标文件（DEFLATE 内嵌包回退用）。 */
    private static void extractEntry(FileChannel ch, CdEntry entry, Path target) throws IOException {
        try (InputStream in = entryStream(ch, entry.dataOffset(ch), entry.compSize, entry.method);
             OutputStream out = new BufferedOutputStream(Files.newOutputStream(target))) {
            byte[] buf = new byte[128 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }

    /**
     * 从懒人包 APK 安装：跨两层 ZIP 直取勾选条目（STORE 直取零拷贝，DEFLATE 边读边解压），
     * 不安装、不运行该 APK，不整体解压；落盘流程与 ZIP 安装一致（临时目录 → 原子改名 → 备份可回滚）。
     */
    public InstallReport installApk(Path apkFile, Set<String> selected, ProgressListener listener,
            AtomicBoolean cancel) {
        if (selected == null || selected.isEmpty()) {
            throw new ExtSlotException("未勾选任何扩展");
        }
        try (RandomAccessFile raf = new RandomAccessFile(apkFile.toFile(), "r");
             FileChannel ch = raf.getChannel()) {
            long size = raf.length();
            List<CdEntry> outer = parseCentralDir(ch, 0, size);
            CdEntry inner = findInnerPack(outer);
            if (inner.method == 8) {
                // DEFLATE 内嵌包回退：解到临时 zip 再按普通 ZIP 安装
                Path tmpZip = Files.createTempFile("ext_inner_", ".zip");
                try {
                    extractEntry(ch, inner, tmpZip);
                    return install(tmpZip, selected, listener, cancel);
                } finally {
                    Files.deleteIfExists(tmpZip);
                }
            }
            List<CdEntry> innerCd = parseCentralDir(ch, inner.dataOffset(ch), inner.compSize);
            List<String> names = new ArrayList<>();
            Map<String, Long> sizes = new LinkedHashMap<>();
            for (CdEntry e : innerCd) {
                String n = cleanName(e.name);
                if (n.isEmpty() || n.endsWith("/")) {
                    continue;
                }
                names.add(n);
                sizes.put(n, e.uncompSize);
            }
            ProbeResult pr = aggregate(apkFile.getFileName().toString(), names, sizes);
            Map<String, ProbeItem> wanted = new LinkedHashMap<>();
            for (ProbeItem it : pr.items) {
                if (selected.contains(it.name)) {
                    wanted.put(it.name, it);
                }
            }
            if (wanted.isEmpty()) {
                throw new ExtSlotException("勾选的扩展不在该 APK 内嵌包中");
            }
            long need = 0;
            int totalFiles = 0;
            for (ProbeItem it : wanted.values()) {
                need += it.bytes;
                totalFiles += (int) it.files;
            }
            long usable = root.toFile().getUsableSpace();
            if (usable > 0 && need > 0 && usable < need + 8L * 1024 * 1024) {
                throw new ExtSlotException("存储空间不足：需 " + fmtBytes(need) + " / 剩余 " + fmtBytes(usable));
            }

            InstallReport report = new InstallReport();
            String base = pr.prefix + EXT_SEG;
            MessageDigest digest = sha256();
            Map<String, Path> tmpDirs = new LinkedHashMap<>();
            for (String name : wanted.keySet()) {
                Path tmp = root.resolve(".tmp_" + name);
                deleteTree(tmp);
                Files.createDirectories(tmp);
                tmpDirs.put(name, tmp);
            }
            boolean ok = false;
            long doneBytes = 0;
            int doneFiles = 0;
            try {
                for (CdEntry e : innerCd) {
                    if (cancel != null && cancel.get()) {
                        report.cancelled = true;
                        break;
                    }
                    String n = cleanName(e.name);
                    if (!n.startsWith(base)) {
                        continue;
                    }
                    String rest = n.substring(base.length());
                    int slash = rest.indexOf('/');
                    if (slash <= 0) {
                        continue;
                    }
                    String extName = rest.substring(0, slash);
                    if (!wanted.containsKey(extName)) {
                        continue;
                    }
                    String rel = rest.substring(slash + 1);
                    if (!safeRelative(rel)) {
                        report.skipped.add(extName + ":" + rel + "（非法路径，已拒绝）");
                        continue;
                    }
                    Path tmp = tmpDirs.get(extName);
                    Path target = tmp.resolve(rel).normalize();
                    if (!target.startsWith(tmp)) {
                        report.skipped.add(extName + ":" + rel + "（路径越界，已拒绝）");
                        continue;
                    }
                    Path parent = target.getParent();
                    if (parent != null) {
                        Files.createDirectories(parent);
                    }
                    long written;
                    try (InputStream in = entryStream(ch, e.dataOffset(ch), e.compSize, e.method)) {
                        written = copy(in, target, null);
                    }
                    doneFiles++;
                    doneBytes += written;
                    report.bytesWritten += written;
                    digest.update((extName + "/" + rel + "\n").getBytes(StandardCharsets.UTF_8));
                    if (listener != null) {
                        listener.onProgress(extName, doneBytes, need, doneFiles, totalFiles);
                    }
                }
                ok = true;
            } catch (IOException ioe) {
                throw new ExtSlotException("从 APK 提取失败：" + ioe.getMessage(), ioe);
            } finally {
                if (!ok) {
                    for (Path tmp : tmpDirs.values()) {
                        deleteTree(tmp);
                    }
                }
            }
            if (report.cancelled) {
                for (Path tmp : tmpDirs.values()) {
                    deleteTree(tmp);
                }
                return report;
            }
            commitAll(tmpDirs, wanted, apkFile.getFileName().toString(), report, hex(digest.digest()));
            return report;
        } catch (ExtSlotException e) {
            throw e;
        } catch (IOException e) {
            throw new ExtSlotException("读取懒人包 APK 失败：" + e.getMessage(), e);
        }
    }

    // ================= 管理 =================

    /**
     * SAF 目录源的探测：Android 侧遍历文档树拿到「相对路径 → 大小」清单（不复制文件），
     * 由本方法做剥壳与聚合。清单必须含 {@code [壳/]extension/<名>/extension.js}。
     */
    public ProbeResult probeFromManifest(String sourceName, List<String> names, Map<String, Long> sizes) {
        return aggregate(sourceName == null ? "目录" : sourceName, names, sizes);
    }

    /**
     * SAF 目录源的提交：调用方已把勾选扩展的文件直接写入 {@code root/.tmp_<名>/}（流式直写，
     * 避免整目录双倍拷贝），本方法仅校验入口文件并原子改名落盘。
     *
     * <p>M26/HarmonyOS 7：不做解压后全量二次校验（29 GB 重扫会长时间阻塞 UI）；
     * 摘要由解压过程流式累计后经 {@link #commitStaged(Set, String, Map, String)} 传入。
     */
    public InstallReport commitStaged(Set<String> names, String srcName, Map<String, ProbeItem> wanted) {
        MessageDigest digest = sha256();
        for (String name : names) {
            Path entryFile = root.resolve(".tmp_" + name).resolve("extension.js");
            if (Files.isRegularFile(entryFile)) {
                digest.update((name + "/extension.js\n").getBytes(StandardCharsets.UTF_8));
                try (InputStream in = Files.newInputStream(entryFile)) {
                    byte[] buf = new byte[32 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        digest.update(buf, 0, n);
                    }
                } catch (IOException ignored) {
                    // 入口校验交给 commitAll
                }
            }
        }
        return commitStaged(names, srcName, wanted, hex(digest.digest()));
    }

    /** 传入流式解压阶段累计的 SHA256 摘要，跳过任何落盘后二次全量扫描。 */
    public InstallReport commitStaged(Set<String> names, String srcName, Map<String, ProbeItem> wanted,
            String streamingSha) {
        InstallReport report = new InstallReport();
        Map<String, Path> tmpDirs = new LinkedHashMap<>();
        for (String name : names) {
            Path tmp = root.resolve(".tmp_" + name);
            if (!Files.isDirectory(tmp)) {
                report.failed.add(name + "：暂存目录不存在");
                continue;
            }
            tmpDirs.put(name, tmp);
        }
        commitAll(tmpDirs, wanted, srcName, report, streamingSha);
        return report;
    }

    /** 清理 SAF 直写暂存目录（重试/取消/失败时调用，保证 extension/ 下无 .tmp_ 残留）。 */
    public void clearStaged(Set<String> names) {
        for (String n : names) {
            deleteTree(root.resolve(".tmp_" + n));
        }
    }

    public List<Entry> installed() {
        List<Entry> out = new ArrayList<>(entries);
        out.sort(Comparator.comparingInt((Entry e) -> e.order).thenComparing(e -> e.name));
        return out;
    }

    public Entry findEntry(String name) {
        for (Entry e : entries) {
            if (e.name.equals(name)) {
                return e;
            }
        }
        return null;
    }

    public boolean setEnabled(String name, boolean on) {
        Entry e = findEntry(name);
        if (e == null) {
            return false;
        }
        if (on && !Files.exists(root.resolve(name).resolve("extension.js"))) {
            lastError = "扩展缺少 extension.js，无法启用：" + name;
            return false;
        }
        e.enabled = on;
        saveIndex();
        writeEnabledList();
        return true;
    }

    /** 上移/下移（delta = -1 上移，+1 下移）。返回是否发生变化。 */
    public boolean move(String name, int delta) {
        List<Entry> list = installed();
        int i = -1;
        for (int k = 0; k < list.size(); k++) {
            if (list.get(k).name.equals(name)) {
                i = k;
                break;
            }
        }
        if (i < 0) {
            return false;
        }
        int j = i + delta;
        if (j < 0 || j >= list.size()) {
            return false;
        }
        Collections.swap(list, i, j);
        for (int k = 0; k < list.size(); k++) {
            list.get(k).order = k;
        }
        saveIndex();
        writeEnabledList();
        return true;
    }

    /** 删除扩展目录并移除索引（.bak_ 备份若存在一并删除）。 */
    public boolean uninstall(String name) {
        Entry e = findEntry(name);
        Path dir = root.resolve(name);
        if (e == null && !Files.exists(dir)) {
            return false;
        }
        deleteTree(dir);
        deleteTree(root.resolve(".bak_" + name));
        entries.removeIf(x -> x.name.equals(name));
        normalizeOrder();
        saveIndex();
        writeEnabledList();
        return true;
    }

    /** 覆盖安装后可回滚到上一版：.bak_<名> → <名>。 */
    public boolean rollback(String name) {
        Path bak = root.resolve(".bak_" + name);
        Path dest = root.resolve(name);
        if (!Files.exists(bak)) {
            lastError = "没有可回滚的备份：" + name;
            return false;
        }
        Path tmp = root.resolve(".tmp_rollback_" + name);
        deleteTree(tmp);
        try {
            if (Files.exists(dest)) {
                Files.move(dest, tmp, StandardCopyOption.ATOMIC_MOVE);
            }
            Files.move(bak, dest, StandardCopyOption.ATOMIC_MOVE);
            deleteTree(tmp);
            Entry e = findEntry(name);
            if (e == null) {
                e = new Entry();
                e.name = name;
                e.installedAt = System.currentTimeMillis();
                entries.add(e);
            }
            long[] stat = countDir(dest);
            e.files = stat[0];
            e.bytes = stat[1];
            e.hasEntry = Files.exists(dest.resolve("extension.js"));
            normalizeOrder();
            saveIndex();
            writeEnabledList();
            return true;
        } catch (IOException ex) {
            lastError = "回滚失败：" + ex.getMessage();
            return false;
        }
    }

    /** 是否有可回滚备份。 */
    public boolean canRollback(String name) {
        return Files.exists(root.resolve(".bak_" + name));
    }

    /** 状态条：已启用数量 / 已用空间 / 上次导入时间 / 已安装数量。 */
    public String statusJson() {
        int enabled = 0;
        long used = 0;
        long last = 0;
        for (Entry e : entries) {
            if (e.enabled) {
                enabled++;
            }
            used += e.bytes;
            last = Math.max(last, e.installedAt);
        }
        return "{\"installed\":" + entries.size() + ",\"enabled\":" + enabled + ",\"usedBytes\":" + used
                + ",\"lastInstallAt\":" + last + ",\"root\":\"" + J.esc(root.toString()) + "\"}";
    }

    /** 已启用条目快照（M27 房间扩展一致性清单用，按 order 排序）。 */
    public List<Entry> enabledEntries() {
        List<Entry> out = new ArrayList<>();
        for (Entry e : installed()) {
            if (e.enabled) out.add(e);
        }
        return out;
    }

    /** 已安装扩展 + 启用状态 JSON（供 WebView 扩展管理页渲染）。 */
    public String listJson() {
        StringBuilder sb = new StringBuilder("[");
        List<Entry> list = installed();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            Entry e = list.get(i);
            sb.append("{\"name\":\"").append(J.esc(e.name)).append("\",\"source\":\"").append(J.esc(e.source))
                    .append("\",\"installedAt\":").append(e.installedAt)
                    .append(",\"files\":").append(e.files).append(",\"bytes\":").append(e.bytes)
                    .append(",\"hasEntry\":").append(e.hasEntry).append(",\"sha\":\"").append(J.esc(e.sha))
                    .append("\",\"enabled\":").append(e.enabled).append(",\"order\":").append(e.order)
                    .append(",\"rollback\":").append(canRollback(e.name)).append('}');
        }
        return sb.append(']').toString();
    }

    /** 探测结果 JSON（供 WebView 勾选清单渲染）。 */
    public static String probeJson(ProbeResult pr) {
        StringBuilder sb = new StringBuilder("{\"prefix\":\"").append(J.esc(pr.prefix)).append("\",\"items\":[");
        for (int i = 0; i < pr.items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            ProbeItem it = pr.items.get(i);
            sb.append("{\"name\":\"").append(J.esc(it.name)).append("\",\"files\":").append(it.files)
                    .append(",\"bytes\":").append(it.bytes).append(",\"hasEntry\":").append(it.hasEntry)
                    .append(",\"installed\":").append(it.installed).append('}');
        }
        return sb.append("]}").toString();
    }

    public static String reportJson(InstallReport r) {
        StringBuilder sb = new StringBuilder("{\"installed\":[");
        for (int i = 0; i < r.installed.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(J.esc(r.installed.get(i))).append('"');
        }
        sb.append("],\"skipped\":[");
        for (int i = 0; i < r.skipped.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(J.esc(r.skipped.get(i))).append('"');
        }
        sb.append("],\"failed\":[");
        for (int i = 0; i < r.failed.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(J.esc(r.failed.get(i))).append('"');
        }
        return sb.append("],\"cancelled\":").append(r.cancelled).append(",\"bytesWritten\":")
                .append(r.bytesWritten).append('}').toString();
    }

    // ================= 索引 =================

    private void loadIndex() {
        Path idx = root.resolve(INDEX_NAME);
        if (!Files.isRegularFile(idx)) {
            recoverFromDirs();
            return;
        }
        try {
            String text = new String(Files.readAllBytes(idx), StandardCharsets.UTF_8);
            List<Entry> parsed = J.parseIndex(text);
            entries.clear();
            entries.addAll(parsed);
            normalizeOrder();
        } catch (RuntimeException | IOException e) {
            recoverFromDirs();
        }
    }

    /** 索引丢失时按目录恢复（只有含 extension.js 的目录才算扩展）。 */
    private void recoverFromDirs() {
        entries.clear();
        File[] kids = root.toFile().listFiles();
        if (kids == null) {
            return;
        }
        List<File> dirs = new ArrayList<>();
        for (File f : kids) {
            if (f.isDirectory() && !f.getName().startsWith(".") && new File(f, "extension.js").isFile()) {
                dirs.add(f);
            }
        }
        dirs.sort(Comparator.comparing(File::getName));
        int order = 0;
        for (File d : dirs) {
            Entry e = new Entry();
            e.name = d.getName();
            e.installedAt = d.lastModified();
            long[] st = countDir(d.toPath());
            e.files = st[0];
            e.bytes = st[1];
            e.hasEntry = true;
            e.enabled = false;
            e.order = order++;
            entries.add(e);
        }
        if (!entries.isEmpty()) {
            saveIndex();
        }
    }

    private void saveIndex() {
        StringBuilder sb = new StringBuilder("{\"extensions\":[");
        List<Entry> list = installed();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(list.get(i).toJson());
        }
        sb.append("]}");
        try {
            Files.createDirectories(root);
            Path tmp = root.resolve(INDEX_NAME + ".tmp");
            Files.write(tmp, sb.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, root.resolve(INDEX_NAME), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            lastError = "写入扩展索引失败：" + e.getMessage();
        }
    }

    private void normalizeOrder() {
        entries.sort(Comparator.comparingInt((Entry e) -> e.order).thenComparing(e -> e.name));
        for (int i = 0; i < entries.size(); i++) {
            entries.get(i).order = i;
        }
    }

    /** 写引擎启用列表（lib.config.extensions：按启用顺序每行一个扩展名）。 */
    private void writeEnabledList() {
        StringBuilder sb = new StringBuilder();
        for (Entry e : installed()) {
            if (e.enabled) {
                sb.append(e.name).append('\n');
            }
        }
        Path target = root.getParent() == null ? root.resolve("lib.config.extensions") : root.getParent().resolve("lib.config.extensions");
        try {
            Files.write(target, sb.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException ex) {
            lastError = "写入启用列表失败：" + ex.getMessage();
        }
    }

    // ================= M26：键位/设置预设自动识别与合入 =================

    /** 在 ZIP 中央目录里找「无名杀 - 数据 - ...」类设置预设条目，找不到返回空串。 */
    public static String findPresetInZip(Path zipFile) {
        try (RandomAccessFile raf = new RandomAccessFile(zipFile.toFile(), "r");
             FileChannel ch = raf.getChannel()) {
            for (CdEntry e : parseCentralDir(ch, 0, raf.length())) {
                if (PresetConfig.isPresetName(e.name)) {
                    return e.name;
                }
            }
        } catch (Throwable ignored) {
            // 由调用方走普通 ZIP 回退
        }
        return "";
    }

    /** 在懒人包 APK 的外层与内嵌包中央目录里找设置预设条目。 */
    public static String findPresetInApk(Path apkFile) {
        try (RandomAccessFile raf = new RandomAccessFile(apkFile.toFile(), "r");
             FileChannel ch = raf.getChannel()) {
            List<CdEntry> outer = parseCentralDir(ch, 0, raf.length());
            for (CdEntry e : outer) {
                if (PresetConfig.isPresetName(e.name)) {
                    return e.name;
                }
            }
            CdEntry inner = findInnerPack(outer);
            if (inner.method == 8) {
                Path tmpZip = Files.createTempFile("ext_preset_", ".zip");
                try {
                    extractEntry(ch, inner, tmpZip);
                    return findPresetInZip(tmpZip);
                } finally {
                    Files.deleteIfExists(tmpZip);
                }
            }
            for (CdEntry e : parseCentralDir(ch, inner.dataOffset(ch), inner.compSize)) {
                if (PresetConfig.isPresetName(e.name)) {
                    return e.name;
                }
            }
        } catch (Throwable ignored) {
            // 没有预设视为正常
        }
        return "";
    }

    /** 从 ZIP 读取设置预设字节（≤16 MB，流式上限保护）。 */
    public static byte[] readPresetFromZip(Path zipFile, String entryName) throws ExtSlotException {
        try (ZipFile zf = new ZipFile(zipFile.toFile())) {
            ZipEntry ze = zf.getEntry(entryName);
            if (ze == null) {
                throw new ExtSlotException("预设条目不存在：" + entryName);
            }
            return readBounded(zf.getInputStream(ze), PresetConfig.MAX_PRESET_LIMIT);
        } catch (IOException e) {
            throw new ExtSlotException("读取设置预设失败：" + e.getMessage(), e);
        }
    }

    /** 从懒人包 APK 读取内嵌包内的设置预设字节。 */
    public static byte[] readPresetFromApk(Path apkFile, String entryName) throws ExtSlotException {
        try (RandomAccessFile raf = new RandomAccessFile(apkFile.toFile(), "r");
             FileChannel ch = raf.getChannel()) {
            List<CdEntry> outer = parseCentralDir(ch, 0, raf.length());
            for (CdEntry e : outer) {
                if (e.name.equals(entryName)) {
                    return readBounded(entryStream(ch, e.dataOffset(ch), e.compSize, e.method),
                            PresetConfig.MAX_PRESET_LIMIT);
                }
            }
            CdEntry inner = findInnerPack(outer);
            if (inner.method == 8) {
                Path tmpZip = Files.createTempFile("ext_preset_", ".zip");
                try {
                    extractEntry(ch, inner, tmpZip);
                    return readPresetFromZip(tmpZip, entryName);
                } finally {
                    Files.deleteIfExists(tmpZip);
                }
            }
            long base = inner.dataOffset(ch);
            for (CdEntry e : parseCentralDir(ch, base, inner.compSize)) {
                if (e.name.equals(entryName)) {
                    return readBounded(entryStream(ch, e.dataOffset(ch), e.compSize, e.method),
                            PresetConfig.MAX_PRESET_LIMIT);
                }
            }
            throw new ExtSlotException("APK 内未找到预设条目：" + entryName);
        } catch (IOException e) {
            throw new ExtSlotException("读取设置预设失败：" + e.getMessage(), e);
        }
    }

    private static byte[] readBounded(InputStream in, long max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[64 * 1024];
        long total = 0;
        try (InputStream src = in) {
            int n;
            while ((n = src.read(buf)) > 0) {
                total += n;
                if (total > max) {
                    throw new IOException("设置预设超过 " + (max / 1024 / 1024) + " MB 上限");
                }
                out.write(buf, 0, n);
            }
        }
        return out.toByteArray();
    }

    /**
     * M26 一键合入：解码 base64 JSON 设置预设，逐键合入 {@code <noname>/lib.config}，
     * 键位绑定逐键落到原位置、启动设置/显示项一并生效，并同步扩展启用列表。
     */
    public PresetConfig.Decoded applyPresetBytes(byte[] raw, String sourceName) throws ExtSlotException {
        PresetConfig.Decoded d = PresetConfig.decode(raw);
        Path nonameDir = root.getParent() == null ? root : root.getParent();
        List<String> active = new ArrayList<>(PresetConfig.readEnabledExtensions(nonameDir));
        for (Entry e : installed()) {
            if (e.enabled && !active.contains(e.name)) {
                active.add(e.name);
            }
        }
        int keys = PresetConfig.mergeInto(nonameDir, d, active);
        lastPresetJson = "{\"source\":\"" + J.esc(sourceName == null ? "" : sourceName) + "\",\"keys\":" + keys
                + ",\"keybindCount\":" + d.keybindKeys.size()
                + ",\"extensions\":" + d.extensions.size() + "}";
        return d;
    }

    // ================= 工具 =================

    static String cleanName(String raw) {
        if (raw == null) {
            return "";
        }
        String n = raw.replace('\\', '/');
        while (n.startsWith("./")) {
            n = n.substring(2);
        }
        while (n.startsWith("/")) {
            n = n.substring(1);
        }
        return n;
    }

    /** 相对路径安全：拒绝 .. 段、空段、绝对路径、控制字符（SAF 目录导入也用它把关）。 */
    public static boolean safeRelative(String rel) {
        if (rel == null || rel.isEmpty() || rel.startsWith("/") || rel.indexOf('\0') >= 0) {
            return false;
        }
        String[] parts = rel.split("/");
        for (String p : parts) {
            if (p.equals("..") || p.equals(".")) {
                return false;
            }
        }
        return true;
    }

    /**
     * 分块流式写入：>1 GB 单文件使用 1 MiB 块、不整文件读入内存、不借助共享目录交换；
     * 每块检查取消标志，取消立即抛 {@link ExtSlotException} 让上层清理临时目录。
     */
    private static long copy(InputStream in, Path target, AtomicBoolean cancel) throws IOException {
        long total = 0;
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(target), 256 * 1024)) {
            byte[] buf = new byte[256 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cancel != null && cancel.get()) {
                    throw new ExtSlotException("已取消安装");
                }
                out.write(buf, 0, n);
                total += n;
            }
        }
        return total;
    }

    static void deleteTree(Path p) {
        if (p == null || !Files.exists(p)) {
            return;
        }
        try {
            Files.walk(p).sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // 删除失败留待下一次覆盖清理
                }
            });
        } catch (IOException ignored) {
            // 忽略
        }
    }

    private static long[] countDir(Path dir) {
        long[] st = new long[] {0L, 0L};
        if (dir == null || !Files.isDirectory(dir)) {
            return st;
        }
        try {
            Files.walk(dir).filter(Files::isRegularFile).forEach(f -> {
                st[0]++;
                try {
                    st[1] += Files.size(f);
                } catch (IOException ignored) {
                    // 忽略
                }
            });
        } catch (IOException ignored) {
            // 忽略
        }
        return st;
    }

    /** 供原生流式解压边写边累计摘要（避免解压后全量二次重扫阻塞 UI）。 */
    public static MessageDigest newSha256() {
        return sha256();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** 将流式累计的摘要对象转为十六进制，供原生提交时传入（跳过二次全量校验）。 */
    public static String hexSha256(MessageDigest digest) {
        return hex(digest.digest());
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder(b.length * 2);
        for (byte x : b) {
            sb.append(Character.forDigit((x >> 4) & 0xF, 16)).append(Character.forDigit(x & 0xF, 16));
        }
        return sb.toString();
    }

    public static String fmtBytes(long b) {
        if (b >= (1L << 30)) {
            return String.format("%.2f GB", b / (double) (1L << 30));
        }
        if (b >= (1L << 20)) {
            return String.format("%.2f MB", b / (double) (1L << 20));
        }
        if (b >= 1024) {
            return String.format("%.1f KB", b / 1024.0);
        }
        return b + " B";
    }

    /** 极简 JSON 辅助：只处理本类的索引结构与转义。 */
    static final class J {
        private J() {
        }

        static String esc(String s) {
            if (s == null) {
                return "";
            }
            StringBuilder sb = new StringBuilder(s.length() + 8);
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        if (c < 0x20) {
                            sb.append(String.format("\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                }
            }
            return sb.toString();
        }

        static List<Entry> parseIndex(String text) {
            List<Entry> out = new ArrayList<>();
            if (text == null) {
                return out;
            }
            int a = text.indexOf("\"extensions\"");
            if (a < 0) {
                return out;
            }
            int arrStart = text.indexOf('[', a);
            if (arrStart < 0) {
                return out;
            }
            int i = arrStart + 1;
            while (i < text.length()) {
                int objStart = text.indexOf('{', i);
                if (objStart < 0) {
                    break;
                }
                int depth = 0;
                int objEnd = -1;
                boolean inStr = false;
                boolean esc = false;
                for (int k = objStart; k < text.length(); k++) {
                    char c = text.charAt(k);
                    if (inStr) {
                        if (esc) {
                            esc = false;
                        } else if (c == '\\') {
                            esc = true;
                        } else if (c == '"') {
                            inStr = false;
                        }
                    } else if (c == '"') {
                        inStr = true;
                    } else if (c == '{') {
                        depth++;
                    } else if (c == '}') {
                        depth--;
                        if (depth == 0) {
                            objEnd = k;
                            break;
                        }
                    }
                }
                if (objEnd < 0) {
                    break;
                }
                String obj = text.substring(objStart, objEnd + 1);
                Entry e = new Entry();
                e.name = str(obj, "name");
                e.source = str(obj, "source");
                e.installedAt = num(obj, "installedAt");
                e.files = num(obj, "files");
                e.bytes = num(obj, "bytes");
                e.hasEntry = "true".equals(raw(obj, "hasEntry"));
                e.sha = str(obj, "sha");
                e.enabled = "true".equals(raw(obj, "enabled"));
                e.order = (int) num(obj, "order");
                if (!e.name.isEmpty()) {
                    out.add(e);
                }
                i = objEnd + 1;
                int next = text.indexOf(']', i);
                int nextObj = text.indexOf('{', i);
                if (nextObj < 0 || (next >= 0 && next < nextObj)) {
                    break;
                }
            }
            return out;
        }

        private static String raw(String obj, String key) {
            int k = obj.indexOf("\"" + key + "\"");
            if (k < 0) {
                return "";
            }
            int c = obj.indexOf(':', k);
            if (c < 0) {
                return "";
            }
            int i = c + 1;
            while (i < obj.length() && Character.isWhitespace(obj.charAt(i))) {
                i++;
            }
            if (i >= obj.length()) {
                return "";
            }
            if (obj.charAt(i) == '"') {
                StringBuilder sb = new StringBuilder();
                boolean esc = false;
                for (int p = i + 1; p < obj.length(); p++) {
                    char ch = obj.charAt(p);
                    if (esc) {
                        switch (ch) {
                            case 'n':
                                sb.append('\n');
                                break;
                            case 'r':
                                sb.append('\r');
                                break;
                            case 't':
                                sb.append('\t');
                                break;
                            default:
                                sb.append(ch);
                        }
                        esc = false;
                    } else if (ch == '\\') {
                        esc = true;
                    } else if (ch == '"') {
                        break;
                    } else {
                        sb.append(ch);
                    }
                }
                return sb.toString();
            }
            int end = i;
            while (end < obj.length()) {
                char ch = obj.charAt(end);
                if (ch == ',' || ch == '}' || Character.isWhitespace(ch)) {
                    break;
                }
                end++;
            }
            String v = obj.substring(i, end);
            return v;
        }

        private static String str(String obj, String key) {
            return raw(obj, key);
        }

        private static long num(String obj, String key) {
            try {
                return Long.parseLong(raw(obj, key));
            } catch (NumberFormatException e) {
                return 0L;
            }
        }
    }
}
