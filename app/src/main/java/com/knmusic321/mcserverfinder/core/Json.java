package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bộ phân tích JSON tối giản, thuần Java (không phụ thuộc Android) để dùng cho
 * phản hồi Server List Ping của Minecraft Java Edition.
 */
public final class Json {

    private final String s;
    private int pos;

    private Json(String s) {
        this.s = s;
        this.pos = 0;
    }

    /** Phân tích chuỗi JSON. Trả về Map cho object, List cho array, String, Long/Double, Boolean hoặc null. */
    public static Object parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("Dữ liệu JSON rỗng");
        }
        Json p = new Json(text);
        p.skipWs();
        Object v = p.readValue();
        p.skipWs();
        if (p.pos < text.length()) {
            throw p.error("Dữ liệu thừa sau giá trị JSON");
        }
        return v;
    }

    private IllegalArgumentException error(String msg) {
        return new IllegalArgumentException(msg + " (vị trí " + pos + ")");
    }

    private void skipWs() {
        while (pos < s.length()) {
            char c = s.charAt(pos);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\uFEFF') {
                pos++;
            } else {
                break;
            }
        }
    }

    private Object readValue() {
        if (pos >= s.length()) {
            throw error("Hết dữ liệu JSON");
        }
        char c = s.charAt(pos);
        if (c == '{') {
            return readObject();
        }
        if (c == '[') {
            return readArray();
        }
        if (c == '"') {
            return readString();
        }
        if (c == 't') {
            expectWord("true");
            return Boolean.TRUE;
        }
        if (c == 'f') {
            expectWord("false");
            return Boolean.FALSE;
        }
        if (c == 'n') {
            expectWord("null");
            return null;
        }
        return readNumber();
    }

    private void expectWord(String word) {
        if (!s.startsWith(word, pos)) {
            throw error("Giá trị không hợp lệ");
        }
        pos += word.length();
    }

    private Map<String, Object> readObject() {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        pos++; // {
        skipWs();
        if (pos < s.length() && s.charAt(pos) == '}') {
            pos++;
            return map;
        }
        while (true) {
            skipWs();
            if (pos >= s.length() || s.charAt(pos) != '"') {
                throw error("Thiếu tên khóa trong object");
            }
            String key = readString();
            skipWs();
            if (pos >= s.length() || s.charAt(pos) != ':') {
                throw error("Thiếu dấu ':' trong object");
            }
            pos++;
            skipWs();
            Object value = readValue();
            map.put(key, value);
            skipWs();
            if (pos >= s.length()) {
                throw error("Object chưa đóng");
            }
            char c = s.charAt(pos);
            if (c == ',') {
                pos++;
                skipWs();
                if (pos < s.length() && s.charAt(pos) == '}') {
                    pos++;
                    return map;
                }
                continue;
            }
            if (c == '}') {
                pos++;
                return map;
            }
            throw error("Ký tự không mong đợi trong object");
        }
    }

    private List<Object> readArray() {
        List<Object> list = new ArrayList<Object>();
        pos++; // [
        skipWs();
        if (pos < s.length() && s.charAt(pos) == ']') {
            pos++;
            return list;
        }
        while (true) {
            skipWs();
            list.add(readValue());
            skipWs();
            if (pos >= s.length()) {
                throw error("Mảng chưa đóng");
            }
            char c = s.charAt(pos);
            if (c == ',') {
                pos++;
                skipWs();
                if (pos < s.length() && s.charAt(pos) == ']') {
                    pos++;
                    return list;
                }
                continue;
            }
            if (c == ']') {
                pos++;
                return list;
            }
            throw error("Ký tự không mong đợi trong mảng");
        }
    }

    private String readString() {
        pos++; // opening quote
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (pos >= s.length()) {
                throw error("Chuỗi chưa đóng");
            }
            char c = s.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\\') {
                if (pos >= s.length()) {
                    throw error("Thoát ký tự không đầy đủ");
                }
                char e = s.charAt(pos++);
                switch (e) {
                    case '"':
                        sb.append('"');
                        break;
                    case '\\':
                        sb.append('\\');
                        break;
                    case '/':
                        sb.append('/');
                        break;
                    case 'b':
                        sb.append('\b');
                        break;
                    case 'f':
                        sb.append('\f');
                        break;
                    case 'n':
                        sb.append('\n');
                        break;
                    case 'r':
                        sb.append('\r');
                        break;
                    case 't':
                        sb.append('\t');
                        break;
                    case 'u':
                        if (pos + 4 > s.length()) {
                            throw error("Thoát \\u không đầy đủ");
                        }
                        String hex = s.substring(pos, pos + 4);
                        pos += 4;
                        try {
                            sb.append((char) Integer.parseInt(hex, 16));
                        } catch (NumberFormatException ex) {
                            throw error("Mã \\u không hợp lệ");
                        }
                        break;
                    default:
                        // khoan dung: giữ nguyên ký tự sau dấu gạch chéo
                        sb.append(e);
                        break;
                }
            } else {
                sb.append(c);
            }
        }
    }

    private Object readNumber() {
        int start = pos;
        while (pos < s.length()) {
            char c = s.charAt(pos);
            if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                pos++;
            } else {
                break;
            }
        }
        if (pos == start) {
            throw error("Giá trị không hợp lệ");
        }
        String num = s.substring(start, pos);
        try {
            if (num.indexOf('.') >= 0 || num.indexOf('e') >= 0 || num.indexOf('E') >= 0) {
                return Double.valueOf(Double.parseDouble(num));
            }
            return Long.valueOf(Long.parseLong(num));
        } catch (NumberFormatException e) {
            throw error("Số không hợp lệ: " + num);
        }
    }

    // ------------------------------------------------------------------
    // Truy cập an toàn
    // ------------------------------------------------------------------

    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> array(Object o) {
        return o instanceof List ? (List<Object>) o : null;
    }

    public static String string(Object o) {
        return o instanceof String ? (String) o : null;
    }

    public static int integer(Object o, int def) {
        if (o instanceof Number) {
            return ((Number) o).intValue();
        }
        if (o instanceof String) {
            try {
                return Integer.parseInt(((String) o).trim());
            } catch (NumberFormatException ignored) {
                return def;
            }
        }
        return def;
    }

    public static boolean bool(Object o, boolean def) {
        if (o instanceof Boolean) {
            return ((Boolean) o).booleanValue();
        }
        return def;
    }
}
