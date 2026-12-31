package com.sgsreplica.core.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 极简严格 JSON 解析器（仅 JDK 标准库）。
 *
 * <p>core 模块禁止依赖 libGDX，而 hall_layout.json 需要在模型层被读取，故自带解析器。
 * 返回值类型：对象 → {@link LinkedHashMap}，数组 → {@link ArrayList}，字符串 → {@link String}，
 * 布尔 → {@link Boolean}，null → null，整数 → {@link Long}，小数 → {@link Double}。
 */
public final class Json {
    private final String src;
    private int pos;

    private Json(String src) {
        this.src = src;
    }

    public static Object parse(String text) {
        Json p = new Json(text);
        p.skipWs();
        Object v = p.value();
        p.skipWs();
        if (p.pos != p.src.length()) {
            throw p.err("尾部有多余字符");
        }
        return v;
    }

    private Object value() {
        skipWs();
        if (pos >= src.length()) {
            throw err("意外结束");
        }
        char c = src.charAt(pos);
        switch (c) {
            case '{': return object();
            case '[': return array();
            case '"': return string();
            case 't': expect("true"); return Boolean.TRUE;
            case 'f': expect("false"); return Boolean.FALSE;
            case 'n': expect("null"); return null;
            default: return number();
        }
    }

    private Map<String, Object> object() {
        Map<String, Object> map = new LinkedHashMap<>();
        pos++; // {
        skipWs();
        if (peek() == '}') {
            pos++;
            return map;
        }
        while (true) {
            skipWs();
            if (peek() != '"') {
                throw err("期望键名");
            }
            String key = string();
            skipWs();
            if (peek() != ':') {
                throw err("期望 ':'");
            }
            pos++;
            map.put(key, value());
            skipWs();
            char c = peek();
            if (c == ',') {
                pos++;
                continue;
            }
            if (c == '}') {
                pos++;
                return map;
            }
            throw err("期望 ',' 或 '}'");
        }
    }

    private List<Object> array() {
        List<Object> list = new ArrayList<>();
        pos++; // [
        skipWs();
        if (peek() == ']') {
            pos++;
            return list;
        }
        while (true) {
            list.add(value());
            skipWs();
            char c = peek();
            if (c == ',') {
                pos++;
                continue;
            }
            if (c == ']') {
                pos++;
                return list;
            }
            throw err("期望 ',' 或 ']'");
        }
    }

    private String string() {
        pos++; // 开引号
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = src.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\\') {
                char e = src.charAt(pos++);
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
                        sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                        pos += 4;
                        break;
                    default: throw err("非法转义 \\" + e);
                }
            } else if (c < 0x20) {
                throw err("字符串内出现控制字符");
            } else {
                sb.append(c);
            }
        }
    }

    private Object number() {
        int start = pos;
        while (pos < src.length() && "+-0123456789.eE".indexOf(src.charAt(pos)) >= 0) {
            pos++;
        }
        String num = src.substring(start, pos);
        if (num.isEmpty()) {
            throw err("期望值");
        }
        try {
            if (num.indexOf('.') < 0 && num.indexOf('e') < 0 && num.indexOf('E') < 0) {
                return Long.parseLong(num);
            }
            return Double.parseDouble(num);
        } catch (NumberFormatException e) {
            throw err("非法数字 '" + num + "'");
        }
    }

    private void expect(String word) {
        if (!src.startsWith(word, pos)) {
            throw err("期望 '" + word + "'");
        }
        pos += word.length();
    }

    private char peek() {
        if (pos >= src.length()) {
            throw err("意外结束");
        }
        return src.charAt(pos);
    }

    private void skipWs() {
        while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
            pos++;
        }
    }

    private IllegalArgumentException err(String msg) {
        return new IllegalArgumentException("JSON 解析错误(偏移 " + pos + "): " + msg);
    }
}
