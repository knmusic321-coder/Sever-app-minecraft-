package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Trích xuất tên plugin/mod từ JSON trạng thái Server List Ping.
 *
 * Một số server (Paper/Spigot/Bukkit có plugin "ServerListPlus", "MiniMOTD", "Vault"...;
 * hoặc server Forge/Fabric) công bố danh sách plugin trong trường {@code plugins} (dạng
 * {@code {"modinfo": {"type": "FML", "modList": [{"modid": "forge", "version": "..."}]}}})
 * hoặc {@code modinfo}. Hàm ở đây đọc các trường đó một cách phòng thủ — server không công bố
 * thì trả về danh sách rỗng.
 */
public final class Plugins {

    private Plugins() {
    }

    /** Số plugin tối đa giữ lại (tránh chuỗi quá dài trong lịch sử / UI). */
    public static final int MAX_PLUGINS = 24;

    /**
     * Đọc danh sách plugin/mod từ đối tượng JSON gốc của status.
     * Hỗ trợ:
     *  - {@code plugins.modinfo.modList[].modid} (+ version nếu có)
     *  - {@code plugins.modList[].modid}
     *  - {@code modinfo.modList[].modid}
     *  - {@code plugins[]} (mảng chuỗi tên plugin)
     * Trả về danh sách tên hiển thị (không trùng, tối đa {@link #MAX_PLUGINS}).
     */
    public static List<String> extract(Map<String, Object> root) {
        List<String> out = new ArrayList<String>();
        if (root == null) {
            return out;
        }
        Object plugins = root.get("plugins");
        if (plugins instanceof List) {
            List<Object> arr = Json.array(plugins);
            if (arr != null) {
                for (int i = 0; i < arr.size() && out.size() < MAX_PLUGINS; i++) {
                    String s = Json.string(arr.get(i));
                    addName(out, s);
                }
            }
        }
        Map<String, Object> pluginsObj = Json.object(plugins);
        if (pluginsObj != null) {
            collectFromModInfo(out, Json.object(pluginsObj.get("modinfo")));
            collectFromModList(out, Json.array(pluginsObj.get("modList")));
            collectFromModList(out, Json.array(pluginsObj.get("modlist")));
        }
        collectFromModInfo(out, Json.object(root.get("modinfo")));
        collectFromModList(out, Json.array(root.get("modList")));
        return out;
    }

    private static void collectFromModInfo(List<String> out, Map<String, Object> modinfo) {
        if (modinfo == null) {
            return;
        }
        collectFromModList(out, Json.array(modinfo.get("modList")));
        collectFromModList(out, Json.array(modinfo.get("modlist")));
    }

    private static void collectFromModList(List<String> out, List<Object> modList) {
        if (modList == null) {
            return;
        }
        for (int i = 0; i < modList.size() && out.size() < MAX_PLUGINS; i++) {
            Map<String, Object> m = Json.object(modList.get(i));
            if (m != null) {
                String id = Json.string(m.get("modid"));
                if (id == null) {
                    id = Json.string(m.get("name"));
                }
                String ver = Json.string(m.get("version"));
                if (id != null && id.length() > 0) {
                    addName(out, ver != null && ver.length() > 0 ? id + " " + ver : id);
                }
            } else {
                addName(out, Json.string(modList.get(i)));
            }
        }
    }

    private static void addName(List<String> out, String name) {
        if (name == null) {
            return;
        }
        String s = name.trim();
        if (s.length() == 0 || s.length() > 48) {
            return;
        }
        String low = s.toLowerCase(Locale.ROOT);
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).toLowerCase(Locale.ROOT).equals(low)) {
                return;
            }
        }
        out.add(s);
    }

    /** Chuỗi gộp để lưu lịch sử: "forge 47.2.0, luckperms 5.4, ...". */
    public static String join(List<String> plugins) {
        if (plugins == null || plugins.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < plugins.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(plugins.get(i));
        }
        String s = sb.toString();
        if (s.length() > 400) {
            s = s.substring(0, 399) + "…";
        }
        return s;
    }

    /** Tách chuỗi đã gộp trở lại thành danh sách (dùng khi đọc lịch sử). */
    public static List<String> split(String joined) {
        List<String> out = new ArrayList<String>();
        if (joined == null || joined.trim().length() == 0) {
            return out;
        }
        String[] parts = joined.split(", ");
        for (int i = 0; i < parts.length && out.size() < MAX_PLUGINS; i++) {
            String s = parts[i].trim();
            if (s.length() > 0) {
                out.add(s);
            }
        }
        return out;
    }
}
