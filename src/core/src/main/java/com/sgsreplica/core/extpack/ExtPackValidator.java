package com.sgsreplica.core.extpack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** 扩展包清单字段校验与文件级 SHA256 / size 完整性核对。 */
public final class ExtPackValidator {
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{1,63}");
    private static final Pattern SEMVER = Pattern.compile("\\d+\\.\\d+\\.\\d+([+-][0-9A-Za-z.-]+)?");
    private static final Pattern HEX64 = Pattern.compile("[0-9a-fA-F]{64}");

    private ExtPackValidator() {}

    public static List<String> validate(ExtPackManifest m) {
        List<String> errs = new ArrayList<>();
        if (m == null) { errs.add("清单为空"); return errs; }
        if (m.id == null || !ID.matcher(m.id).matches()) errs.add("id 非法: " + m.id);
        if (m.layer == null) errs.add("layer 缺失");
        if (m.version == null || !SEMVER.matcher(m.version).matches()) errs.add("版本非 semver: " + m.version);
        for (ExtPackManifest.Dependency d : m.dependencies) {
            if (d.id() == null || d.id().isBlank()) errs.add("依赖 id 为空");
            if (d.id() != null && d.id().equals(m.id)) errs.add("禁止自依赖: " + m.id);
        }
        for (ExtPackManifest.PackFile f : m.files) {
            if (!safeRelPath(f.path())) errs.add("文件路径不安全: " + f.path());
            if (f.size() < 0) errs.add("文件 size 未声明: " + f.path());
            if (f.sha256() == null || !HEX64.matcher(f.sha256()).matches()) errs.add("SHA256 非 64 位 hex: " + f.path(
                    ));
        }
        for (ExtPackManifest.LedgerEntry e : m.assetsLedger) {
            if (e.license() == null || e.license().isBlank()) errs.add("台账缺少许可证: " + e.assetId());
            if (e.author() == null || e.author().isBlank()) errs.add("台账缺少作者: " + e.assetId());
            if (e.source() == null || e.source().isBlank()) errs.add("台账缺少来源: " + e.assetId());
        }
        for (var en : m.attachPoints.entrySet()) {
            if (en.getValue().bone() == null || en.getValue().bone().isBlank()) errs.add("挂点骨骼名为空: " + en.getKey());
            if (en.getValue().scale() <= 0) errs.add("挂点缩放必须 >0: " + en.getKey());
        }
        if (m.layer == ExtPackLayer.AnimPack) {
            if (!"laya_sk".equals(m.animFormat) && !"spine_skel_atlas".equals(m.animFormat)) {
                errs.add("AnimPack animFormat 非法: " + m.animFormat);
            }
            if (m.spineVersion == null || m.spineVersion.isBlank()) errs.add("AnimPack spineVersion 未声明");
            if (m.skeletonRoot == null || !safeRelPath(m.skeletonRoot)) errs.add("AnimPack skeletonRoot 未声明或不安全");
        }
        return errs;
    }

    public static boolean isValid(ExtPackManifest m) { return validate(m).isEmpty(); }

    public static void requireValid(ExtPackManifest m) {
        List<String> errs = validate(m);
        if (!errs.isEmpty()) throw new ExtPackException("清单校验失败: " + String.join("; ", errs));
    }

    public static boolean safeRelPath(String p) {
        if (p == null || p.isBlank()) return false;
        String s = p.trim().replace('\\', '/');
        if (s.startsWith("/") || s.startsWith("~") || s.matches("^[A-Za-z]:.*")) return false;
        for (String seg : s.split("/")) if (seg.equals("..")) return false;
        return true;
    }

    public static String sha256Hex(Path p) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(p)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            StringBuilder sb = new StringBuilder(64);
            for (byte b : md.digest()) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new ExtPackException("SHA256 计算失败: " + p + " (" + e.getMessage() + ")");
        }
    }

    public record ShaReport(int checked, List<String> missing, List<String> mismatched) {
        public boolean ok() { return missing.isEmpty() && mismatched.isEmpty(); }
    }

    public static ShaReport verifyFiles(Path baseDir, ExtPackManifest m) {
        List<String> missing = new ArrayList<>();
        List<String> mismatched = new ArrayList<>();
        int checked = 0;
        for (ExtPackManifest.PackFile f : m.files) {
            if (!safeRelPath(f.path())) { missing.add(f.path()); continue; }
            Path p = baseDir.resolve(f.path()).normalize();
            if (!Files.isRegularFile(p)) { missing.add(f.path()); continue; }
            try {
                long size = Files.size(p);
                String sha = sha256Hex(p);
                checked++;
                if ((f.size() >= 0 && f.size() != size) || !sha.equalsIgnoreCase(f.sha256())) mismatched.add(f.path(
                        ));
            } catch (IOException | ExtPackException e) {
                mismatched.add(f.path());
            }
        }
        return new ShaReport(checked, missing, mismatched);
    }

    /** 版本范围匹配：支持空（任意）、精确 1.2.3、^1.2.0（同主版本）、>=1.2.0。 */
    public static boolean versionMatches(String version, String range) {
        if (range == null || range.isBlank() || range.trim().equals("*")) return true;
        int[] v = parseVer(version);
        if (v == null) return false;
        String r = range.trim();
        if (r.startsWith(">=")) {
            int[] t = parseVer(r.substring(2).trim());
            return t != null && cmp(v, t) >= 0;
        }
        if (r.startsWith("^")) {
            int[] t = parseVer(r.substring(1).trim());
            return t != null && v[0] == t[0] && cmp(v, t) >= 0;
        }
        int[] t = parseVer(r.replace("=", "").trim());
        return t != null && cmp(v, t) == 0;
    }

    private static int[] parseVer(String s) {
        if (s == null) return null;
        String[] parts = s.trim().split("[-+ ]")[0].split("\\.");
        if (parts.length < 3) return null;
        try {
            return new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int cmp(int[] a, int[] b) {
        for (int i = 0; i < 3; i++) if (a[i] != b[i]) return Integer.compare(a[i], b[i]);
        return 0;
    }
}
