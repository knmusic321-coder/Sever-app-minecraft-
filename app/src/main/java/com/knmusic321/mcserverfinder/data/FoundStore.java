package com.knmusic321.mcserverfinder.data;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * LƯU RIÊNG các (host, cổng) server đã TÌM THẤY ONLINE (xác thực thành công) vào bộ nhớ đệm
 * (SharedPreferences riêng, tách khỏi Lịch sử) — để lần sau quét trúng lại thì tự động
 * đánh dấu icon ✅️ trên kết quả và Lịch sử, dễ phân biệt server "đã xác thực" với server mới tìm thấy.
 *
 * Dạng lưu: [{"h":"192.168.1.10","p":25565}, ...] — tối đa 300 mục, mục cũ nhất bị quên trước.
 */
public final class FoundStore {

    private static final String PREFS = "mc_finder_found";
    private static final String KEY = "entries";
    private static final int MAX_ENTRIES = 300;

    /** Một bản ghi: host + cổng đã tìm thấy ONLINE. */
    public static final class Rec {
        public String host;
        public int port;
    }

    private final SharedPreferences prefs;

    public FoundStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private List<Rec> load() {
        List<Rec> out = new ArrayList<Rec>();
        String raw = prefs.getString(KEY, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Rec rec = new Rec();
                rec.host = o.optString("h", "");
                rec.port = o.optInt("p", 25565);
                if (rec.host.length() > 0) {
                    out.add(rec);
                }
            }
        } catch (Throwable ignored) {
            // dữ liệu hỏng: coi như chưa tìm thấy gì
        }
        return out;
    }

    private void save(List<Rec> list) {
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < list.size(); i++) {
                Rec rec = list.get(i);
                JSONObject o = new JSONObject();
                o.put("h", rec.host);
                o.put("p", rec.port);
                arr.put(o);
            }
            prefs.edit().putString(KEY, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /**
     * Ghi nhớ: server này đã được tìm thấy ONLINE (xác thực thành công) — lần sau quét trúng
     * sẽ tự động được đánh dấu ✅️. Tự loại trùng host:port.
     */
    public synchronized void markFound(String host, int port) {
        if (host == null || host.length() == 0) {
            return;
        }
        List<Rec> list = load();
        // loại trùng: bỏ bản ghi cũ rồi thêm lên đầu
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).host.equalsIgnoreCase(host) && list.get(i).port == port) {
                list.remove(i);
                break;
            }
        }
        Rec rec = new Rec();
        rec.host = host;
        rec.port = port > 0 ? port : 25565;
        list.add(0, rec);
        while (list.size() > MAX_ENTRIES) {
            list.remove(list.size() - 1);
        }
        save(list);
    }

    /** Server này đã được tìm thấy ONLINE (xác thực) trước đây chưa? → đánh dấu ✅️. */
    public synchronized boolean isFound(String host, int port) {
        if (host == null) {
            return false;
        }
        List<Rec> list = load();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).host.equalsIgnoreCase(host) && list.get(i).port == port) {
                return true;
            }
        }
        return false;
    }

    /** Đọc nhanh số lượng server đã xác thực. */
    public synchronized int count() {
        return load().size();
    }

    public synchronized void clear() {
        prefs.edit().remove(KEY).apply();
    }
}
