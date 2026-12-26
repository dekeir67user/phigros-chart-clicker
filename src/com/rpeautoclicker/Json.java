package com.rpeautoclicker;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class Json {
    private final String s;
    private int i;

    private Json(String s) {
        this.s = s;
    }

    static Object parse(String s) {
        if (s == null) throw new IllegalArgumentException("JSON 为空");
        Json p = new Json(s);
        if (!s.isEmpty() && s.charAt(0) == '\uFEFF') p.i = 1;
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.i != s.length()) throw p.err("多余内容");
        return v;
    }

    private Object value() {
        ws();
        if (i >= s.length()) throw err("意外结束");
        char c = s.charAt(i);
        if (c == '{') return object();
        if (c == '[') return array();
        if (c == '"') return string();
        if (c == 't') {
            expect("true");
            return Boolean.TRUE;
        }
        if (c == 'f') {
            expect("false");
            return Boolean.FALSE;
        }
        if (c == 'n') {
            expect("null");
            return null;
        }
        if (c == '-' || (c >= '0' && c <= '9')) return number();
        throw err("非法字符: " + c);
    }

    private Map<String, Object> object() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        i++;
        ws();
        if (peek('}')) {
            i++;
            return m;
        }
        while (true) {
            ws();
            if (!peek('"')) throw err("对象的键必须是字符串");
            String k = string();
            ws();
            if (!peek(':')) throw err("缺少冒号");
            i++;
            m.put(k, value());
            ws();
            if (peek(',')) {
                i++;
                continue;
            }
            if (peek('}')) {
                i++;
                return m;
            }
            throw err("对象缺少逗号或右括号");
        }
    }

    private List<Object> array() {
        List<Object> a = new ArrayList<Object>();
        i++;
        ws();
        if (peek(']')) {
            i++;
            return a;
        }
        while (true) {
            a.add(value());
            ws();
            if (peek(',')) {
                i++;
                continue;
            }
            if (peek(']')) {
                i++;
                return a;
            }
            throw err("数组缺少逗号或右括号");
        }
    }

    private String string() {
        i++;
        StringBuilder b = new StringBuilder();
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c == '\\') {
                if (i >= s.length()) throw err("字符串转义不完整");
                char e = s.charAt(i++);
                switch (e) {
                    case '"': b.append('"'); break;
                    case '\\': b.append('\\'); break;
                    case '/': b.append('/'); break;
                    case 'b': b.append('\b'); break;
                    case 'f': b.append('\f'); break;
                    case 'n': b.append('\n'); break;
                    case 'r': b.append('\r'); break;
                    case 't': b.append('\t'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw err("Unicode 转义不完整");
                        int cp = 0;
                        for (int k = 0; k < 4; k++) {
                            int d = Character.digit(s.charAt(i++), 16);
                            if (d < 0) throw err("Unicode 转义错误");
                            cp = (cp << 4) | d;
                        }
                        b.append((char) cp);
                        break;
                    default:
                        throw err("未知转义");
                }
            } else {
                b.append(c);
            }
        }
        throw err("字符串未结束");
    }

    private Object number() {
        int start = i;
        if (peek('-')) i++;
        while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        if (peek('.')) {
            i++;
            while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        }
        if (peek('e') || peek('E')) {
            i++;
            if (peek('+') || peek('-')) i++;
            while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        }
        try {
            return Double.valueOf(s.substring(start, i));
        } catch (NumberFormatException ex) {
            throw err("数字格式错误");
        }
    }

    private void expect(String t) {
        if (!s.startsWith(t, i)) throw err("缺少 " + t);
        i += t.length();
    }

    private boolean peek(char c) {
        return i < s.length() && s.charAt(i) == c;
    }

    private void ws() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }

    private IllegalArgumentException err(String m) {
        return new IllegalArgumentException("JSON 解析失败（位置 " + i + "）：" + m);
    }
}
