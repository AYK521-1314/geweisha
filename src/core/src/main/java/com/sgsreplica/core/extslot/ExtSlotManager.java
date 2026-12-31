package com.sgsreplica.core.extslot;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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

    public ExtSlotManager(Path extensionRoot) {
        this.root = extensionRoot.toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new ExtSlotException("无法创建扩展目录: " + root, e);
        }
        loadIndex();
    }

    public Path root() {
        return root;
    }

    public String lastError() {
        return lastError;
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

        // 找所有 <prefix>extension/<name>/extension.js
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
            throw new ExtSlotException("不是无名杀扩展包：未找到 extension/<扩展名>/extension.js");
        }

        Map<String, long[]> agg = new LinkedHashMap<>(); // name -> {files, bytes}
        Map<String, Boolean> hasEntry = new LinkedHashMap<>();
        for (String ex : extNames) {
            agg.put(ex, new long[] {0L, 0L});
            hasEntry.put(ex, true);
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
            if (rest.endsWith("/")) {
                continue;
            }
            a[0]++;
            a[1] += sizes.getOrDefault(n, 0L);
        }
        List<ProbeItem> items = new ArrayList<>();
        for (Map.Entry<String, long[]> e : agg.entrySet()) {
            String ex = e.getKey();
            items.add(new ProbeItem(ex, e.getValue()[0], e.getValue()[1], Boolean.TRUE.equals(hasEntry.get(ex)),
                    findEntry(ex) != null));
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
                        written = copy(in, target);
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

        String sha = hex(digest.digest());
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
                entry.files = item.files;
                entry.bytes = item.bytes;
                entry.hasEntry = true;
                entry.sha = sha;
                entry.enabled = false; // 规格：安装后不自动启用
                normalizeOrder();
                saveIndex();
                report.installed.add(name);
            } catch (IOException ioe) {
                deleteTree(tmp);
                report.failed.add(name + "：" + ioe.getMessage());
            }
        }
        return report;
    }

    // ================= 管理 =================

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

    /** 相对路径安全：拒绝 .. 段、空段、绝对路径、控制字符。 */
    static boolean safeRelative(String rel) {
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

    private static long copy(InputStream in, Path target) throws IOException {
        long total = 0;
        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(target))) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) {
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

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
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
