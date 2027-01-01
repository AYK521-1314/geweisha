package com.sgsreplica.core.extslot;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * M26 导入器命令行验收入口（纯 Java，不依赖 Android）。
 *
 * <pre>
 *   probe &lt;apk|zip|dir&gt; [--preset &lt;data-file&gt;]
 *   install &lt;apk|zip|dir&gt; &lt;csv&gt; --root &lt;extensionRoot&gt; [--preset &lt;data-file&gt;] [--ui-auto]
 *   preset &lt;data-file&gt; [--root &lt;nonameDir&gt;]
 *   state &lt;extensionRoot&gt;
 * </pre>
 *
 * 由 tools/m26_acceptance.py 调用；测试基准物为用户自备夜雨四件套，不随分发物入库。
 */
public final class M26Cli {
    private M26Cli() {
    }

    public static void main(String[] args) {
        try {
            if (args.length < 2) {
                throw new IllegalArgumentException("用法: probe|install|preset|state ...");
            }
            String cmd = args[0];
            if ("probe".equals(cmd)) {
                runProbe(args);
            } else if ("install".equals(cmd)) {
                runInstall(args);
            } else if ("preset".equals(cmd)) {
                runPreset(args);
            } else if ("state".equals(cmd)) {
                runState(args);
            } else {
                throw new IllegalArgumentException("未知命令：" + cmd);
            }
        } catch (Throwable t) {
            System.out.println("{\"ok\":false,\"error\":\"" + ExtSlotManager.J.esc(String.valueOf(t.getMessage())) + "\"}");
            System.exit(1);
        }
    }

    private static void runProbe(String[] args) throws Exception {
        Path src = Paths.get(args[1]);
        ExtSlotManager.ProbeResult pr = detect(src);
        String presetEntry = findPreset(src);
        String presetJson = "null";
        if (!presetEntry.isEmpty()) {
            presetJson = ExtSlotManager.J.esc(presetEntry);
            presetJson = "{\"entry\":\"" + presetJson + "\",\"decoded\":"
                    + PresetConfig.decode(readPreset(src, presetEntry)).toJson() + "}";
        }
        String extraPreset = opt(args, "--preset");
        if (extraPreset != null && presetEntry.isEmpty()) {
            presetJson = "{\"entry\":\"" + ExtSlotManager.J.esc(extraPreset) + "\",\"decoded\":"
                    + PresetConfig.decode(Files.readAllBytes(Paths.get(extraPreset))).toJson() + "}";
        }
        System.out.println("{\"ok\":true,\"source\":\"" + ExtSlotManager.J.esc(src.getFileName().toString())
                + "\",\"probe\":" + ExtSlotManager.probeJson(pr) + ",\"preset\":" + presetJson + "}");
    }

    private static void runInstall(String[] args) throws Exception {
        Path src = Paths.get(args[1]);
        String csv = args[2];
        String rootOpt = opt(args, "--root");
        if (rootOpt == null) {
            throw new IllegalArgumentException("缺少 --root");
        }
        Path extRoot = Paths.get(rootOpt);
        ExtSlotManager mgr = new ExtSlotManager(extRoot);
        boolean uiAuto = has(args, "--ui-auto");
        mgr.setAutoEnableUiExtensions(uiAuto);
        Set<String> want = new LinkedHashSet<>();
        for (String s : csv.split(",")) {
            if (!s.trim().isEmpty()) want.add(s.trim());
        }
        ExtSlotManager.InstallReport rep = mgr.installAny(src, want, null, null);
        // 预设合入：优先包内预设，其次 --preset 指定的同目录 0.75 MB 数据文件
        String presetEntry = findPreset(src);
        String applied = "null";
        if (!presetEntry.isEmpty()) {
            applied = mgr.applyPresetBytes(readPreset(src, presetEntry), presetEntry).toJson();
        }
        String extra = opt(args, "--preset");
        if (extra != null) {
            applied = mgr.applyPresetBytes(Files.readAllBytes(Paths.get(extra)), Paths.get(extra).getFileName().toString()).toJson();
        }
        System.out.println("{\"ok\":true,\"report\":" + ExtSlotManager.reportJson(rep)
                + ",\"presetApplied\":" + applied + ",\"state\":" + mgr.statusJson() + "}");
    }

    private static void runPreset(String[] args) throws Exception {
        byte[] raw = Files.readAllBytes(Paths.get(args[1]));
        PresetConfig.Decoded d = PresetConfig.decode(raw);
        String rootOpt = opt(args, "--root");
        String merged = "false";
        if (rootOpt != null) {
            Path noname = Paths.get(rootOpt);
            merged = String.valueOf(PresetConfig.mergeInto(noname, d,
                    PresetConfig.readEnabledExtensions(noname)));
        }
        System.out.println("{\"ok\":true,\"decoded\":" + d.toJson() + ",\"mergedKeys\":" + merged + "}");
    }

    private static void runState(String[] args) {
        ExtSlotManager mgr = new ExtSlotManager(Paths.get(args[1]));
        System.out.println("{\"ok\":true,\"status\":" + mgr.statusJson() + ",\"list\":" + mgr.listJson() + "}");
    }

    private static ExtSlotManager.ProbeResult detect(Path src) {
        ExtSlotManager mgr = ExtSlotManager.forProbeOnly();
        if (Files.isDirectory(src)) return mgr.probeDirectory(src);
        String low = src.getFileName().toString().toLowerCase();
        return low.endsWith(".apk") ? mgr.probeApk(src) : mgr.probe(src);
    }

    private static String findPreset(Path src) {
        if (Files.isDirectory(src)) {
            try (java.util.stream.Stream<Path> st = Files.walk(src)) {
                for (Path p : (Iterable<Path>) st.filter(Files::isRegularFile)::iterator) {
                    if (PresetConfig.isPresetName(p.getFileName().toString())
                            && Files.size(p) <= PresetConfig.MAX_PRESET_LIMIT) {
                        return src.relativize(p).toString().replace('\\', '/');
                    }
                }
            } catch (Exception ignored) {
            }
            return "";
        }
        String low = src.getFileName().toString().toLowerCase();
        return low.endsWith(".apk") ? ExtSlotManager.findPresetInApk(src) : ExtSlotManager.findPresetInZip(src);
    }

    private static byte[] readPreset(Path src, String entry) throws Exception {
        if (Files.isDirectory(src)) return Files.readAllBytes(src.resolve(entry));
        String low = src.getFileName().toString().toLowerCase();
        return low.endsWith(".apk")
                ? ExtSlotManager.readPresetFromApk(src, entry)
                : ExtSlotManager.readPresetFromZip(src, entry);
    }

    private static String opt(String[] args, String key) {
        for (int i = 0; i < args.length - 1; i++) {
            if (key.equals(args[i])) return args[i + 1];
        }
        return null;
    }

    private static boolean has(String[] args, String key) {
        for (String a : args) if (key.equals(a)) return true;
        return false;
    }
}
