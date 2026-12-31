package com.sgsreplica.m10.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 零第三方依赖的 JSON 解析与规范化序列化（Map 键排序保证 canonical JSON 与哈希稳定）。 */
public final class MiniJson {
    private final String s;
    private int pos;

    private MiniJson(String s) {
        this.s = s;
    }

    public static Object parse(String text) {
        MiniJson p = new MiniJson(text == null ? "" : text);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.pos != p.s.length()) {
            throw new IllegalArgumentException("JSON 尾部存在多余字符");
        }
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Object v) {
        return v instanceof Map<?, ?> ? (Map<String, Object>) v : new TreeMap<>();
    }

    public static String stringify(Object v) {
        StringBuilder sb = new StringBuilder();
        write(sb, v);
        return sb.toString();
    }

    private Object value() {
        ws();
        if (pos >= s.length()) {
            throw new IllegalArgumentException("JSON 意外结束");
        }
        char c = s.charAt(pos);
        return switch (c) {
            case '{' -> readObj();
            case '[' -> readArr();
            case '"' -> readStr();
            case 't' -> { expect("true"); yield Boolean.TRUE; }
            case 'f' -> { expect("false"); yield Boolean.FALSE; }
            case 'n' -> { expect("null"); yield null; }
            default -> readNum();
        };
    }

    private Map<String, Object> readObj() {
        Map<String, Object> m = new TreeMap<>();
        pos++;
        ws();
        if (peek('}')) {
            pos++;
            return m;
        }
        while (true) {
            ws();
            String k = readStr();
            ws();
            if (!peek(':')) {
                throw new IllegalArgumentException("JSON 对象缺少冒号");
            }
            pos++;
            m.put(k, value());
            ws();
            if (peek('}')) {
                pos++;
                return m;
            }
            if (!peek(',')) {
                throw new IllegalArgumentException("JSON 对象缺少逗号");
            }
            pos++;
        }
    }

    private List<Object> readArr() {
        List<Object> list = new ArrayList<>();
        pos++;
        ws();
        if (peek(']')) {
            pos++;
            return list;
        }
        while (true) {
            list.add(value());
            ws();
            if (peek(']')) {
                pos++;
                return list;
            }
            if (!peek(',')) {
                throw new IllegalArgumentException("JSON 数组缺少逗号");
            }
            pos++;
        }
    }

    private String readStr() {
        if (!peek('"')) {
            throw new IllegalArgumentException("JSON 期望字符串");
        }
        pos++;
        StringBuilder sb = new StringBuilder();
        while (pos < s.length()) {
            char c = s.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (pos >= s.length()) {
                break;
            }
            char e = s.charAt(pos++);
            switch (e) {
                case '"' -> sb.append('"');
                case '\\' -> sb.append('\\');
                case '/' -> sb.append('/');
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (pos + 4 > s.length()) {
                        throw new IllegalArgumentException("JSON unicode 转义不完整");
                    }
                    sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                    pos += 4;
                }
                default -> throw new IllegalArgumentException("非法 JSON 转义字符");
            }
        }
        throw new IllegalArgumentException("JSON 字符串未闭合");
    }

    private Object readNum() {
        int st = pos;
        while (pos < s.length() && "-+0123456789.eE".indexOf(s.charAt(pos)) >= 0) {
            pos++;
        }
        String n = s.substring(st, pos);
        try {
            if (!n.contains(".") && !n.contains("e") && !n.contains("E")) {
                return Long.parseLong(n);
            }
            return Double.parseDouble(n);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("非法 JSON 数值");
        }
    }

    private void expect(String word) {
        if (!s.startsWith(word, pos)) {
            throw new IllegalArgumentException("非法 JSON 字面量");
        }
        pos += word.length();
    }

    private boolean peek(char c) {
        return pos < s.length() && s.charAt(pos) == c;
    }

    private void ws() {
        while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
            pos++;
        }
    }

    private static void write(StringBuilder sb, Object v) {
        if (v == null) {
            sb.append("null");
        } else if (v instanceof Number || v instanceof Boolean) {
            sb.append(v);
        } else if (v instanceof Map<?, ?> m) {
            sb.append('{');
            Map<String, Object> sorted = new TreeMap<>();
            for (var e : m.entrySet()) {
                sorted.put(String.valueOf(e.getKey()), e.getValue());
            }
            boolean first = true;
            for (var e : sorted.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                write(sb, e.getKey());
                sb.append(':');
                write(sb, e.getValue());
            }
            sb.append('}');
        } else if (v instanceof Iterable<?> list) {
            sb.append('[');
            boolean first = true;
            for (Object o : list) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                write(sb, o);
            }
            sb.append(']');
        } else {
            String str = String.valueOf(v);
            sb.append('"');
            for (int i = 0; i < str.length(); i++) {
                char c = str.charAt(i);
                switch (c) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    default -> {
                        if (c < 0x20) {
                            sb.append(String.format("\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                    }
                }
            }
            sb.append('"');
        }
    }
}
