package com.sgsreplica.core.extslot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * M26：无名杀设置预设（「无名杀 - 数据 - by夜雨触花开」，0.75 MB base64 JSON）解码与合入。
 *
 * <p>规格由 libnoname/noname v1.11.7 源码实证：
 * <pre>
 *   game.export(lib.init.encode(JSON.stringify(data)), "无名杀 - 数据 - " + date)
 *   lib.init.encode = str -&gt; btoa(utf8(str))     // 标准 Base64(UTF-8)
 *   !lib.db : data = { "noname_0.9_&lt;key&gt;": "&lt;value&gt;", ... }   // localStorage 全量
 *    lib.db : data = { "config": {...}, "data": {...} }
 *   导入端  : JSON.parse(lib.init.decode(text)) -&gt; 逐键写回 -&gt; game.reload()
 * </pre>
 *
 * <p>本解码器按原格式逐键还原，不做键名改写、不丢键位绑定；合入 {@code lib.config} 时
 * 保留设备身份键（{@code noname_inited} / {@code noname_0.9_key}）与当前已启用扩展的并集。
 * 全程在应用私有目录内操作，不触碰共享存储。
 */
public final class PresetConfig {
    private static final String PREFIX = "noname_0.9_";
    /** M32：默认预置的腾讯云 CloudBase 云托管联机服务端（已部署，用户可在联机入口随时改）。 */
    public static final String DEFAULT_ONLINE_SERVER = "wss://noname-server-377465-6-1564448086.sh.run.tcloudbase.com/";
    public static final long MAX_PRESET_LIMIT = 16L * 1024 * 1024;
    private static final long MAX_PRESET_BYTES = MAX_PRESET_LIMIT;

    private PresetConfig() {
    }

    /** 解码结果。flat 保持原始键顺序（逐键落到原位置）。 */
    public static final class Decoded {
        public final Map<String, String> flat = new LinkedHashMap<>();
        public final List<String> extensions = new ArrayList<>();
        public final List<String> keybindKeys = new ArrayList<>();
        public String format;
        public final int rawBytes;

        Decoded(String format, int rawBytes) {
            this.format = format;
            this.rawBytes = rawBytes;
        }

        public String toJson() {
            StringBuilder sb = new StringBuilder(1024);
            sb.append("{\"format\":\"").append(ExtSlotManager.J.esc(format))
                    .append("\",\"bytes\":").append(rawBytes)
                    .append(",\"keyCount\":").append(flat.size())
                    .append(",\"keybindCount\":").append(keybindKeys.size())
                    .append(",\"extensions\":[");
            for (int i = 0; i < extensions.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append('"').append(ExtSlotManager.J.esc(extensions.get(i))).append('"');
            }
            sb.append("],\"keybindKeys\":[");
            for (int i = 0; i < keybindKeys.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append('"').append(ExtSlotManager.J.esc(keybindKeys.get(i))).append('"');
            }
            return sb.append("]}").toString();
        }
    }

    /** 识别「无名杀 - 数据 - by夜雨触花开」类设置预设文件名。 */
    public static boolean isPresetName(String name) {
        if (name == null) {
            return false;
        }
        String n = name.trim().toLowerCase();
        String base = n.substring(n.lastIndexOf('/') + 1);
        if (n.startsWith("无名杀 - 数据") || n.startsWith("无名杀-数据")
                || n.startsWith("无名杀_数据") || n.startsWith("noname - 数据")) {
            return true;
        }
        return base.endsWith(".noname_data") || base.endsWith(".noname-preset")
                || (n.contains("无名杀") && n.contains("数据"));
    }

    /** 解码 base64 JSON（或已是明文 JSON）的预设字节。 */
    public static Decoded decode(byte[] raw) throws ExtSlotException {
        if (raw == null || raw.length == 0) {
            throw new ExtSlotException("设置预设为空");
        }
        if (raw.length > MAX_PRESET_BYTES) {
            throw new ExtSlotException("设置预设超过 16 MB 上限");
        }
        String text = new String(raw, StandardCharsets.UTF_8).trim();
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1).trim();
        }
        String format;
        if (text.startsWith("{") || text.startsWith("[")) {
            format = "json";
        } else {
            // lib.init.encode = btoa(utf8(json))；允许换行/空格
            String b64 = text.replaceAll("\\s+", "");
            try {
                text = new String(Base64.getMimeDecoder().decode(b64), StandardCharsets.UTF_8).trim();
            } catch (IllegalArgumentException e) {
                throw new ExtSlotException("设置预设不是合法 base64 JSON：" + e.getMessage(), e);
            }
            format = "base64";
        }
        Object root;
        try {
            root = MiniJson.parse(text);
        } catch (RuntimeException e) {
            throw new ExtSlotException("设置预设 JSON 解析失败：" + e.getMessage(), e);
        }
        if (!(root instanceof Map)) {
            throw new ExtSlotException("设置预设根节点不是对象");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> obj = (Map<String, Object>) root;
        Decoded d = new Decoded(format, raw.length);
        if (obj.containsKey("config") && obj.get("config") instanceof Map
                && obj.containsKey("data") && obj.get("data") instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> cfg = (Map<String, Object>) obj.get("config");
            for (Map.Entry<String, Object> e : cfg.entrySet()) {
                String k = e.getKey();
                d.flat.put(k.startsWith(PREFIX) ? k : PREFIX + k, scalar(e.getValue()));
            }
            d.format = format + "+db";
        } else {
            for (Map.Entry<String, Object> e : obj.entrySet()) {
                d.flat.put(e.getKey(), scalar(e.getValue()));
            }
        }
        // 扩展列表：优先 extensions 键，兼容数组 / JSON 字符串 / 换行分隔
        for (Map.Entry<String, String> e : d.flat.entrySet()) {
            String k = e.getKey();
            String v = e.getValue();
            String low = k.toLowerCase();
            if (low.endsWith("extensions") || low.endsWith("extensionlist")) {
                for (String ext : parseExtensions(v)) {
                    if (!d.extensions.contains(ext)) {
                        d.extensions.add(ext);
                    }
                }
            }
            if (isKeybindKey(k) || isKeybindValue(v)) {
                d.keybindKeys.add(k);
            }
        }
        return d;
    }

    private static boolean isKeybindKey(String k) {
        if (k.equals(PREFIX + "key") || k.equals("noname_inited")) {
            return false; // 联机身份键 / 初始化标记，不是键位绑定
        }
        String low = k.toLowerCase();
        return low.contains("keybind") || low.contains("keymap") || low.contains("hotkey")
                || low.contains("keyboard") || low.endsWith("_key") || low.contains("键位")
                || low.contains("快捷键");
    }

    private static boolean isKeybindValue(String v) {
        if (v == null || v.length() > 4096) {
            return false;
        }
        String low = v.toLowerCase();
        return low.contains("keybind") || low.contains("hotkey") || low.contains("keymap")
                || low.contains("键位") || low.contains("快捷键");
    }

    private static List<String> parseExtensions(String v) {
        List<String> out = new ArrayList<>();
        if (v == null || v.trim().isEmpty()) {
            return out;
        }
        String s = v.trim();
        if (s.startsWith("[")) {
            try {
                Object parsed = MiniJson.parse(s);
                if (parsed instanceof List) {
                    for (Object o : (List<?>) parsed) {
                        String name = String.valueOf(o).trim();
                        if (!name.isEmpty()) out.add(name);
                    }
                    return out;
                }
            } catch (RuntimeException ignored) {
                // 回落普通文本
            }
        }
        for (String part : s.split("[,\\n\\r]+")) {
            String name = part.trim();
            if (!name.isEmpty()) out.add(name);
        }
        return out;
    }

    private static String scalar(Object o) {
        if (o == null) {
            return "";
        }
        if (o instanceof String) {
            return (String) o;
        }
        if (o instanceof Map || o instanceof List) {
            return MiniJson.stringify(o);
        }
        return String.valueOf(o);
    }

    /**
     * 把解码后的设置预设逐键合入 {@code <noname>/lib.config}（JSON）与
     * {@code <noname>/lib.config.extensions}（启用列表）。
     *
     * @param nonameDir 应用私有目录下的 noname 根
     * @param d         解码结果
     * @param activeExts 当前已启用扩展（用于并集，避免丢失本地已有启用项）
     * @return 合入后的键总数
     */
    public static int mergeInto(Path nonameDir, Decoded d, List<String> activeExts) throws ExtSlotException {
        Path cfgFile = nonameDir.resolve("lib.config");
        Map<String, String> merged = new LinkedHashMap<>();
        String existingInited = null;
        String existingKey = null;
        if (Files.isRegularFile(cfgFile)) {
            try {
                String text = new String(Files.readAllBytes(cfgFile), StandardCharsets.UTF_8).trim();
                if (text.startsWith("{")) {
                    Object parsed = MiniJson.parse(text);
                    if (parsed instanceof Map) {
                        for (Map.Entry<?, ?> e : ((Map<?, ?>) parsed).entrySet()) {
                            merged.put(String.valueOf(e.getKey()), scalar(e.getValue()));
                        }
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                // 损坏的旧配置从空表重建
            }
        }
        existingInited = merged.get("noname_inited");
        existingKey = merged.get(PREFIX + "key");
        // 逐键覆盖：键位绑定与启动/显示项逐键落到原位置
        merged.putAll(d.flat);
        // 设备身份键不被预设覆盖（与官方导入端 optionsMenu.js 一致）
        if (existingInited != null) {
            merged.put("noname_inited", existingInited);
        }
        if (existingKey != null) {
            merged.put(PREFIX + "key", existingKey);
        }
        // 扩展启用列表：预设清单 ∪ 本地已启用，且只保留磁盘上真实存在的扩展
        Set<String> extUnion = new LinkedHashSet<>();
        if (activeExts != null) {
            extUnion.addAll(activeExts);
        }
        extUnion.addAll(d.extensions);
        List<String> validExts = new ArrayList<>();
        Path extRoot = nonameDir.resolve("extension");
        for (String ext : extUnion) {
            if (ExtSlotManager.cleanName(ext).equals(ext) && Files.isRegularFile(extRoot.resolve(ext).resolve("extension.js"))) {
                validExts.add(ext);
            }
        }
        merged.put(PREFIX + "extensions", MiniJson.stringify(validExts));
        try {
            Files.createDirectories(nonameDir);
            Path tmp = nonameDir.resolve(".lib.config.tmp");
            Files.write(tmp, MiniJson.stringify(merged).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(tmp, cfgFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException noAtomic) {
                Files.move(tmp, cfgFile, StandardCopyOption.REPLACE_EXISTING);
            }
            Path listFile = nonameDir.resolve("lib.config.extensions");
            StringBuilder sb = new StringBuilder();
            for (String ext : validExts) {
                sb.append(ext).append('\n');
            }
            Path listTmp = nonameDir.resolve(".lib.config.extensions.tmp");
            Files.write(listTmp, sb.toString().getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(listTmp, listFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException noAtomic) {
                Files.move(listTmp, listFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new ExtSlotException("合入设置预设失败：" + e.getMessage(), e);
        }
        return merged.size();
    }

    /**
     * M32：若本机尚无联机地址，预填咱们的 CloudBase 云托管服务端地址到 {@code lib.config}。
     * 对应本体 v1.11.7 联机入口读取的 {@code last_ip} / {@code hall_ip}，仅填默认值，
     * 用户一旦改过就不覆盖。
     */
    public static void ensureOnlineDefaults(Path nonameDir) throws ExtSlotException {
        Path cfgFile = nonameDir.resolve("lib.config");
        Map<String, String> merged = new LinkedHashMap<>();
        if (Files.isRegularFile(cfgFile)) {
            try {
                String text = new String(Files.readAllBytes(cfgFile), StandardCharsets.UTF_8).trim();
                if (text.startsWith("{")) {
                    Object parsed = MiniJson.parse(text);
                    if (parsed instanceof Map) {
                        for (Map.Entry<?, ?> e : ((Map<?, ?>) parsed).entrySet()) {
                            merged.put(String.valueOf(e.getKey()), scalar(e.getValue()));
                        }
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                // 损坏的旧配置按空处理
            }
        }
        boolean changed = false;
        for (String key : new String[] { PREFIX + "last_ip", PREFIX + "hall_ip" }) {
            String cur = merged.get(key);
            if (cur == null || cur.trim().isEmpty()) {
                merged.put(key, DEFAULT_ONLINE_SERVER);
                changed = true;
            }
        }
        if (!changed) {
            return;
        }
        try {
            Files.createDirectories(nonameDir);
            Path tmp = nonameDir.resolve(".lib.config.tmp");
            Files.write(tmp, MiniJson.stringify(merged).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(tmp, cfgFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException noAtomic) {
                Files.move(tmp, cfgFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new ExtSlotException("写入默认联机地址失败：" + e.getMessage(), e);
        }
    }

    /** M27：保存用户在联机入口填写的服务端地址（同时写 last_ip 与 hall_ip，供本体预填）。 */
    public static void setOnlineServer(Path nonameDir, String url) throws ExtSlotException {
        if (url == null || url.trim().isEmpty()) {
            throw new ExtSlotException("联机地址不能为空");
        }
        String clean = url.trim().replaceAll("\\s+", "");
        String low = clean.toLowerCase();
        if (!low.startsWith("ws://") && !low.startsWith("wss://")
                && !low.startsWith("http://") && !low.startsWith("https://")) {
            clean = "wss://" + clean;
        }
        ensureOnlineDefaults(nonameDir);
        Path cfgFile = nonameDir.resolve("lib.config");
        Map<String, String> merged = new LinkedHashMap<>();
        try {
            Object parsed = MiniJson.parse(new String(Files.readAllBytes(cfgFile), StandardCharsets.UTF_8));
            if (parsed instanceof Map) {
                for (Map.Entry<?, ?> e : ((Map<?, ?>) parsed).entrySet()) {
                    merged.put(String.valueOf(e.getKey()), scalar(e.getValue()));
                }
            }
        } catch (IOException | RuntimeException e) {
            throw new ExtSlotException("读取 lib.config 失败：" + e.getMessage(), e);
        }
        merged.put(PREFIX + "last_ip", clean);
        merged.put(PREFIX + "hall_ip", clean);
        try {
            Path tmp = nonameDir.resolve(".lib.config.tmp");
            Files.write(tmp, MiniJson.stringify(merged).getBytes(StandardCharsets.UTF_8));
            try {
                Files.move(tmp, cfgFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException noAtomic) {
                Files.move(tmp, cfgFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new ExtSlotException("保存联机地址失败：" + e.getMessage(), e);
        }
    }

    /** 读取当前预置的联机地址；未设置时返回默认 CloudBase 地址。 */
    public static String readOnlineServer(Path nonameDir) {
        Path cfgFile = nonameDir.resolve("lib.config");
        if (Files.isRegularFile(cfgFile)) {
            try {
                Object parsed = MiniJson.parse(new String(Files.readAllBytes(cfgFile), StandardCharsets.UTF_8));
                if (parsed instanceof Map) {
                    Object v = ((Map<?, ?>) parsed).get(PREFIX + "last_ip");
                    if (v != null && !String.valueOf(v).trim().isEmpty()) {
                        return String.valueOf(v).trim();
                    }
                }
            } catch (IOException | RuntimeException ignored) {
                // 回落默认地址
            }
        }
        return DEFAULT_ONLINE_SERVER;
    }

    /** 读取 lib.config 中任意配置键（如 noname_0.9_key）。 */
    public static String readConfigValue(Path nonameDir, String key) {
        Path cfgFile = nonameDir.resolve("lib.config");
        if (!Files.isRegularFile(cfgFile)) {
            return "";
        }
        try {
            Object parsed = MiniJson.parse(new String(Files.readAllBytes(cfgFile), StandardCharsets.UTF_8));
            if (parsed instanceof Map) {
                Object v = ((Map<?, ?>) parsed).get(key);
                return v == null ? "" : String.valueOf(v);
            }
        } catch (IOException | RuntimeException ignored) {
            // 无效配置返回空
        }
        return "";
    }

    /** 读取 lib.config 中的启用扩展列表。 */
    public static List<String> readEnabledExtensions(Path nonameDir) {
        Path list = nonameDir.resolve("lib.config.extensions");
        if (!Files.isRegularFile(list)) {
            return Collections.emptyList();
        }
        try {
            List<String> out = new ArrayList<>();
            for (String line : Files.readAllLines(list, StandardCharsets.UTF_8)) {
                String v = line.trim();
                if (!v.isEmpty()) out.add(v);
            }
            return out;
        } catch (IOException e) {
            return Collections.emptyList();
        }
    }

    /** 极简递归下降 JSON 解析器（零外部依赖，覆盖预设全量 JSON 语法）。 */
    static final class MiniJson {
        private final String s;
        private int i;

        private MiniJson(String s) {
            this.s = s;
        }

        static Object parse(String text) {
            MiniJson p = new MiniJson(text);
            p.ws();
            Object v = p.value();
            p.ws();
            if (p.i != text.length()) {
                throw new IllegalArgumentException("JSON 尾部多余内容 @" + p.i);
            }
            return v;
        }

        private void ws() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        private Object value() {
            ws();
            if (i >= s.length()) throw new IllegalArgumentException("JSON 意外结尾");
            char c = s.charAt(i);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't' && s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (c == 'f' && s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (c == 'n' && s.startsWith("null", i)) { i += 4; return null; }
            return number();
        }

        private Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; // {
            ws();
            if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
            while (true) {
                ws();
                String key = string();
                ws();
                if (i >= s.length() || s.charAt(i) != ':') throw new IllegalArgumentException("缺少 : @" + i);
                i++;
                m.put(key, value());
                ws();
                if (i >= s.length()) throw new IllegalArgumentException("对象未闭合");
                char c = s.charAt(i++);
                if (c == '}') return m;
                if (c != ',') throw new IllegalArgumentException("缺少 , 或 } @" + (i - 1));
            }
        }

        private List<Object> array() {
            List<Object> l = new ArrayList<>();
            i++; // [
            ws();
            if (i < s.length() && s.charAt(i) == ']') { i++; return l; }
            while (true) {
                l.add(value());
                ws();
                if (i >= s.length()) throw new IllegalArgumentException("数组未闭合");
                char c = s.charAt(i++);
                if (c == ']') return l;
                if (c != ',') throw new IllegalArgumentException("缺少 , 或 ] @" + (i - 1));
            }
        }

        private String string() {
            if (i >= s.length() || s.charAt(i) != '"') throw new IllegalArgumentException("期望字符串 @" + i);
            i++;
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (i >= s.length()) throw new IllegalArgumentException("转义未闭合");
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (i + 4 > s.length()) throw new IllegalArgumentException("\\u 转义不完整");
                            sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default: sb.append(e);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("字符串未闭合");
        }

        private Number number() {
            int start = i;
            while (i < s.length() && "-+0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            String num = s.substring(start, i);
            if (num.isEmpty()) throw new IllegalArgumentException("期望数字 @" + start);
            try {
                if (num.indexOf('.') >= 0 || num.indexOf('e') >= 0 || num.indexOf('E') >= 0) {
                    return Double.parseDouble(num);
                }
                return Long.parseLong(num);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("非法数字：" + num, e);
            }
        }

        static String stringify(Object o) {
            StringBuilder sb = new StringBuilder();
            write(o, sb);
            return sb.toString();
        }

        private static void write(Object o, StringBuilder sb) {
            if (o == null) { sb.append("null"); return; }
            if (o instanceof String) {
                sb.append('"').append(ExtSlotManager.J.esc((String) o)).append('"');
            } else if (o instanceof Map) {
                sb.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> e : ((Map<?, ?>) o).entrySet()) {
                    if (!first) sb.append(',');
                    first = false;
                    sb.append('"').append(ExtSlotManager.J.esc(String.valueOf(e.getKey()))).append('"').append(':');
                    write(e.getValue(), sb);
                }
                sb.append('}');
            } else if (o instanceof List) {
                sb.append('[');
                for (int k = 0; k < ((List<?>) o).size(); k++) {
                    if (k > 0) sb.append(',');
                    write(((List<?>) o).get(k), sb);
                }
                sb.append(']');
            } else {
                sb.append(String.valueOf(o));
            }
        }
    }
}
