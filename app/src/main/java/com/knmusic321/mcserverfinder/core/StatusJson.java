package com.knmusic321.mcserverfinder.core;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Chuyển phản hồi JSON của Server List Ping thành {@link CheckResult}. */
public final class StatusJson {

    private static final Map<String, Character> COLOR_CODES = new HashMap<String, Character>();

    static {
        COLOR_CODES.put("black", Character.valueOf('0'));
        COLOR_CODES.put("dark_blue", Character.valueOf('1'));
        COLOR_CODES.put("dark_green", Character.valueOf('2'));
        COLOR_CODES.put("dark_aqua", Character.valueOf('3'));
        COLOR_CODES.put("dark_red", Character.valueOf('4'));
        COLOR_CODES.put("dark_purple", Character.valueOf('5'));
        COLOR_CODES.put("gold", Character.valueOf('6'));
        COLOR_CODES.put("gray", Character.valueOf('7'));
        COLOR_CODES.put("dark_gray", Character.valueOf('8'));
        COLOR_CODES.put("blue", Character.valueOf('9'));
        COLOR_CODES.put("green", Character.valueOf('a'));
        COLOR_CODES.put("aqua", Character.valueOf('b'));
        COLOR_CODES.put("red", Character.valueOf('c'));
        COLOR_CODES.put("light_purple", Character.valueOf('d'));
        COLOR_CODES.put("yellow", Character.valueOf('e'));
        COLOR_CODES.put("white", Character.valueOf('f'));
    }

    private StatusJson() {
    }

    public static void fill(CheckResult r, String json) {
        Object root = Json.parse(json);
        Map<String, Object> m = Json.object(root);
        if (m == null) {
            throw new IllegalArgumentException("Phản hồi không phải đối tượng JSON");
        }
        Map<String, Object> version = Json.object(m.get("version"));
        if (version != null) {
            String name = Json.string(version.get("name"));
            if (name != null) {
                r.versionName = name;
            }
            r.protocol = Json.integer(version.get("protocol"), 0);
        }
        Map<String, Object> players = Json.object(m.get("players"));
        if (players != null) {
            r.playersMax = Json.integer(players.get("max"), 0);
            r.playersOnline = Json.integer(players.get("online"), 0);
            List<Object> sample = Json.array(players.get("sample"));
            if (sample != null) {
                for (int i = 0; i < sample.size(); i++) {
                    Map<String, Object> sm = Json.object(sample.get(i));
                    if (sm != null) {
                        String n = Json.string(sm.get("name"));
                        if (n != null && n.length() > 0 && r.playersSample.size() < 8) {
                            r.playersSample.add(n);
                        }
                    }
                }
            }
        }
        r.motdLegacy = descriptionToLegacy(m.get("description"));
        r.whitelist = Whitelist.detect(r.motdLegacy);
        List<String> plugins = Plugins.extract(m);
        for (int i = 0; i < plugins.size(); i++) {
            r.plugins.add(plugins.get(i));
        }
        String favicon = Json.string(m.get("favicon"));
        if (favicon != null && favicon.startsWith("data:image/png;base64,")) {
            String b64 = favicon.substring("data:image/png;base64,".length()).trim();
            if (b64.length() > 0 && b64.length() <= 400000) {
                r.faviconBase64 = b64;
            }
        }
    }

    /** Chuyển "description" (chuỗi legacy hoặc chat component) thành chuỗi legacy có mã '§'. */
    public static String descriptionToLegacy(Object d) {
        StringBuilder sb = new StringBuilder();
        appendComponent(d, sb);
        return sb.toString();
    }

    private static void appendComponent(Object c, StringBuilder sb) {
        if (c == null) {
            return;
        }
        if (c instanceof String) {
            sb.append((String) c);
            return;
        }
        if (c instanceof List) {
            List<Object> list = Json.array(c);
            for (int i = 0; i < list.size(); i++) {
                appendComponent(list.get(i), sb);
            }
            return;
        }
        Map<String, Object> m = Json.object(c);
        if (m == null) {
            return;
        }
        boolean styled = false;
        String hex = Json.string(m.get("hex"));
        String colorName = Json.string(m.get("color"));
        if (hex == null && colorName != null && colorName.length() == 7 && colorName.charAt(0) == '#') {
            hex = colorName.substring(1);
        }
        if (hex != null && hex.length() == 6 && isHex(hex)) {
            sb.append("\u00A7x");
            for (int i = 0; i < 6; i++) {
                sb.append('\u00A7').append(Character.toLowerCase(hex.charAt(i)));
            }
            styled = true;
        } else if (colorName != null && colorName.length() > 0 && colorName.charAt(0) != '#') {
            Character code = COLOR_CODES.get(colorName.toLowerCase(Locale.ROOT));
            if (code != null) {
                sb.append('\u00A7').append(code.charValue());
                styled = true;
            }
        }
        if (Json.bool(m.get("bold"), false)) {
            sb.append("\u00A7l");
            styled = true;
        }
        if (Json.bool(m.get("italic"), false)) {
            sb.append("\u00A7o");
            styled = true;
        }
        if (Json.bool(m.get("underlined"), false)) {
            sb.append("\u00A7n");
            styled = true;
        }
        if (Json.bool(m.get("strikethrough"), false)) {
            sb.append("\u00A7m");
            styled = true;
        }
        if (Json.bool(m.get("obfuscated"), false)) {
            sb.append("\u00A7k");
            styled = true;
        }
        String text = Json.string(m.get("text"));
        if (text == null) {
            String translate = Json.string(m.get("translate"));
            if (translate != null) {
                text = translate;
            }
        }
        if (text == null) {
            String keybind = Json.string(m.get("keybind"));
            if (keybind != null) {
                text = keybind;
            }
        }
        if (text != null) {
            sb.append(text);
        }
        List<Object> extra = Json.array(m.get("extra"));
        if (extra != null) {
            for (int i = 0; i < extra.size(); i++) {
                appendComponent(extra.get(i), sb);
            }
        }
        if (styled) {
            sb.append("\u00A7r");
        }
    }

    private static boolean isHex(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = Character.toLowerCase(s.charAt(i));
            boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}
