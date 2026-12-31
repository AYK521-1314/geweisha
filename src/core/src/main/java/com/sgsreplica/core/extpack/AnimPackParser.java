package com.sgsreplica.core.extpack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 双格式 AnimPack 清单/骨骼头解析（纯 Java，无 GL 依赖）：
 * Laya `.sk` 二进制（LAYAANIMATION:1.6.0，与 tools/sk_parse.py 头部游标一致）与
 * Spine `.skel` 二进制头（hash long + varint version 串）+ `.atlas` 文本页/region 统计。
 */
public final class AnimPackParser {
    public record LayaSkInfo(String version, String className, int aniCount, List<String> strList,
                             long publicDataPos, long publicExtDataPos, long fileSize) {
        public int strCount() { return strList.size(); }
        public boolean validPartition() {
            return publicDataPos > 0 && publicDataPos < publicExtDataPos && publicExtDataPos <= fileSize;
        }
        public boolean containsString(String s) { return strList.contains(s); }
    }

    public record SpineSkelInfo(long hash, String version, int atlasPages, int atlasRegions, String atlasPage0) {}

    private AnimPackParser() {}

    public static LayaSkInfo parseLayaSk(Path skFile) {
        byte[] b = readAll(skFile);
        int[] pos = {0};
        String version = readUtf(b, pos);
        String cls = readUtf(b, pos);
        String strListRaw = readUtf(b, pos);
        if (pos[0] >= b.length) throw new ExtPackException(".sk 头部截断: " + skFile);
        int aniCount = b[pos[0]] & 0xff; pos[0] += 1;
        long pub = readU32LE(b, pos);
        long pubExt = readU32LE(b, pos);
        pos[0] += 1; // useParent
        List<String> strs = strListRaw.isEmpty() ? List.of() : List.of(strListRaw.split("\n", -1));
        LayaSkInfo info = new LayaSkInfo(version, cls, aniCount, strs, pub, pubExt, b.length);
        if (!version.startsWith("LAYAANIMATION:")) throw new ExtPackException("非 LAYAANIMATION .sk: " + version);
        if (!info.validPartition()) throw new ExtPackException(".sk 分区偏移非法: " + info);
        return info;
    }

    public static SpineSkelInfo parseSpineSkel(Path skelFile, Path atlasFile) {
        byte[] b = readAll(skelFile);
        if (b.length < 12) throw new ExtPackException(".skel 文件过小，非有效二进制: " + skelFile);
        long hash = 0;
        for (int i = 0; i < 8; i++) hash = (hash << 8) | (b[i] & 0xffL);
        int[] pos = {8};
        String version = readVarIntString(b, pos);
        if (version == null || version.isBlank()) throw new ExtPackException(".skel 版本串为空: " + skelFile);
        int pages = 0, regions = 0;
        String page0 = "";
        if (atlasFile != null && Files.isRegularFile(atlasFile)) {
            try {
                List<String> lines = Files.readAllLines(atlasFile, StandardCharsets.UTF_8);
                for (int i = 0; i < lines.size(); i++) {
                    String raw = lines.get(i);
                    String line = raw.trim();
                    if (line.isEmpty() || line.contains(":") || !raw.equals(raw.stripLeading())) continue;
                    String next = "";
                    for (int j = i + 1; j < lines.size(); j++) {
                        if (!lines.get(j).trim().isEmpty()) { next = lines.get(j).trim(); break; }
                    }
                    if (next.startsWith("size:") || next.startsWith("format:")) {
                        pages++;
                        if (pages == 1) page0 = line;
                    } else {
                        regions++;
                    }
                }
            } catch (IOException e) {
                throw new ExtPackException("读取 atlas 失败: " + e.getMessage());
            }
        }
        return new SpineSkelInfo(hash, version, pages, regions, page0);
    }

    /** 按清单声明核对骨骼动画格式与版本兼容（不改写任何资源）。 */
    public static void validateAnimCompatibility(ExtPackManifest m, Path baseDir) {
        ExtPackValidator.requireValid(m);
        if (!m.animFormat.equals(m.animFormat.trim())) throw new ExtPackException("animFormat 含空白");
        Path skRoot = baseDir.resolve(m.skeletonRoot).normalize();
        if (!"laya_sk".equals(m.animFormat) && !"spine_skel_atlas".equals(m.animFormat)) {
            throw new ExtPackException("不支持 animFormat: " + m.animFormat);
        }
        if ("laya_sk".equals(m.animFormat)) {
            LayaSkInfo info = parseLayaSk(skRoot);
            for (ExtPackManifest.AttachPoint ap : m.attachPoints.values()) {
                if (!info.containsString(ap.bone()) && !ap.bone().equals("root")) {
                    throw new ExtPackException("挂点骨骼不在 Laya .sk 字符串表中: " + ap.bone());
                }
            }
        } else {
            String atlasPath = m.skeletonRoot.endsWith(".skel")
                    ? m.skeletonRoot.substring(0, m.skeletonRoot.length() - 5) + ".atlas" : "";
            Path atlas = atlasPath.isEmpty() ? null : baseDir.resolve(atlasPath).normalize();
            SpineSkelInfo info = parseSpineSkel(skRoot, atlas);
            if (!majorMinorCompatible(m.spineVersion, info.version())) {
                throw new ExtPackException("Spine 版本不兼容: 清单声明 " + m.spineVersion + " vs 骨骼 " + info.version());
            }
        }
    }

    static boolean majorMinorCompatible(String declared, String actual) {
        if (declared == null || declared.isBlank()) return false;
        String d = declared.trim().split("\\.")[0] + "." + minorOf(declared);
        String a = actual.trim().split("\\.")[0] + "." + minorOf(actual);
        return d.equals(a) || declared.trim().equals("LAYAANIMATION:1.6.0");
    }

    private static String minorOf(String v) {
        String[] p = v.trim().split("\\.");
        return p.length > 1 ? p[1] : "0";
    }

    private static byte[] readAll(Path p) {
        try { return Files.readAllBytes(p); }
        catch (IOException e) { throw new ExtPackException("读取文件失败: " + p + " (" + e.getMessage() + ")"); }
    }

    private static String readUtf(byte[] b, int[] pos) {
        if (pos[0] + 2 > b.length) throw new ExtPackException(".sk 字符串长度越界");
        int n = (b[pos[0]] & 0xff) | ((b[pos[0] + 1] & 0xff) << 8);
        pos[0] += 2;
        if (n < 0 || pos[0] + n > b.length) throw new ExtPackException(".sk 字符串字节越界: " + n);
        String s = new String(b, pos[0], n, StandardCharsets.UTF_8);
        pos[0] += n;
        return s;
    }

    private static long readU32LE(byte[] b, int[] pos) {
        if (pos[0] + 4 > b.length) throw new ExtPackException(".sk u32 越界");
        long v = (b[pos[0]] & 0xffL) | ((b[pos[0] + 1] & 0xffL) << 8)
                | ((b[pos[0] + 2] & 0xffL) << 16) | ((b[pos[0] + 3] & 0xffL) << 24);
        pos[0] += 4;
        return v;
    }

    private static String readVarIntString(byte[] b, int[] pos) {
        int result = 0, shift = 0;
        while (true) {
            if (pos[0] >= b.length) throw new ExtPackException(".skel 版本串 varint 越界");
            int bt = b[pos[0]++] & 0xff;
            result |= (bt & 0x7f) << shift;
            if ((bt & 0x80) == 0) break;
            shift += 7;
            if (shift > 28) throw new ExtPackException(".skel varint 过长");
        }
        int n = result;
        if (n == 0) return null;
        int byteLen = n - 1;
        if (byteLen < 0 || pos[0] + byteLen > b.length) throw new ExtPackException(".skel 版本串长度越界: " + byteLen);
        String s = new String(b, pos[0], byteLen, StandardCharsets.UTF_8);
        pos[0] += byteLen;
        return s;
    }

    /** 供测试构造最小合法 Spine 4.0 二进制头的编码辅助（仅供测试调用）。 */
    public static byte[] encodeTestSpineHeader(long hash, String version) {
        List<Byte> out = new ArrayList<>();
        for (int i = 7; i >= 0; i--) out.add((byte) ((hash >> (i * 8)) & 0xff));
        byte[] vb = version.getBytes(StandardCharsets.UTF_8);
        int len = vb.length + 1;
        int v = len;
        while ((v & 0x80) != 0) { out.add((byte) ((v & 0x7f) | 0x80)); v >>= 7; }
        out.add((byte) v);
        for (byte x : vb) out.add(x);
        byte[] res = new byte[out.size()];
        for (int i = 0; i < res.length; i++) res[i] = out.get(i);
        return res;
    }
}
