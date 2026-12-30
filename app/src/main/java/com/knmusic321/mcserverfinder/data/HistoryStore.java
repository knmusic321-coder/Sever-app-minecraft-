package com.knmusic321.mcserverfinder.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.MotdFormatter;
import com.knmusic321.mcserverfinder.core.Plugins;
import com.knmusic321.mcserverfinder.core.Whitelist;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Lưu lịch sử kiểm tra server trong SharedPreferences (tối đa 200 mục, tự gộp trùng host:port). */
public final class HistoryStore {

    private static final String PREFS = "mc_finder_history";
    private static final String KEY = "entries";
    private static final int MAX_ENTRIES = 200;

    public static final class Entry {
        public String host;
        public int port;
        public String motdPlain;
        public String versionName;
        public int playersOnline;
        public int playersMax;
        public boolean online;
        public long timeMs;
        /** Danh sách plugin/mod đã gộp ("forge 47.2, luckperms 5.4") — rỗng nếu server không công bố. */
        public String plugins = "";

        /** Ghi chú whitelist: 1=CÓ, 0=KHÔNG, 2=Chưa rõ (mặc định). Nhận diện từ MOTD khi thêm mới. */
        public int whitelist = Whitelist.UNKNOWN;

        /** Đã được người dùng sao chép qua icon 📋 chưa — chỉ đổi khi người dùng chạm icon sao chép. */
        public boolean copied = false;

        /**
         * Đã được TÌM THẤY ONLINE ở LẦN QUÉT TRƯỚC (đánh dấu ✅️) chưa.
         * Ghi nhận giá trị chụp ở thời điểm thêm mục (xem bộ nhớ ẩn có trùng IP chưa) —
         * lần đầu tìm thấy = false (KHÔNG đánh dấu), lần quét lại có trùng = true.
         */
        public boolean verified = false;

        /** Có người chơi online không (nhóm "Có người chơi"). */
        public boolean hasPlayers() {
            return online && playersOnline > 0;
        }
    }

    private final SharedPreferences prefs;

    public HistoryStore(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized List<Entry> list() {
        List<Entry> out = new ArrayList<Entry>();
        String raw = prefs.getString(KEY, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Entry e = new Entry();
                e.host = o.optString("host", "");
                e.port = o.optInt("port", 25565);
                e.motdPlain = o.optString("motd", "");
                e.versionName = o.optString("version", "");
                e.playersOnline = o.optInt("online", 0);
                e.playersMax = o.optInt("max", 0);
                e.online = o.optBoolean("up", false);
                e.timeMs = o.optLong("time", 0L);
                e.plugins = o.optString("plugins", "");
                e.whitelist = Whitelist.normalize(o.optInt("wl", Whitelist.UNKNOWN));
                e.copied = o.optBoolean("cop", false);
                e.verified = o.optBoolean("ver", false);
                if (e.host.length() > 0) {
                    out.add(e);
                }
            }
        } catch (Throwable ignored) {
            // dữ liệu hỏng: trả về danh sách rỗng
        }
        return out;
    }

    public synchronized void add(CheckResult r) {
        add(r, false);
    }

    /**
     * Thêm server vào Lịch sử.
     *
     * @param verified true nếu server này ĐÃ TỪNG được tìm thấy ONLINE ở lần quét trước
     *                 (xem bộ nhớ ẩn có trùng IP chưa) → mục hiển thị ✅️; lần đầu tìm thấy
     *                 thì truyền false → KHÔNG đánh dấu.
     */
    public synchronized void add(CheckResult r, boolean verified) {
        if (r == null || r.host == null) {
            return;
        }
        List<Entry> entries = list();
        Entry e = new Entry();
        e.host = r.host;
        e.port = r.port > 0 ? r.port : 25565;
        e.motdPlain = MotdFormatter.strip(r.motdLegacy);
        if (e.motdPlain.length() > 80) {
            e.motdPlain = e.motdPlain.substring(0, 80) + "…";
        }
        e.versionName = r.versionName == null ? "" : r.versionName;
        e.playersOnline = r.online ? r.playersOnline : 0;
        e.playersMax = r.online ? r.playersMax : 0;
        e.online = r.online;
        e.timeMs = System.currentTimeMillis();
        e.plugins = r.plugins == null ? "" : Plugins.join(r.plugins);
        int detected = r.whitelist == null ? Whitelist.UNKNOWN
                : (r.whitelist.intValue() == Whitelist.YES ? Whitelist.YES : Whitelist.NO);
        e.whitelist = detected;
        e.verified = verified;
        // Xóa mục cũ trùng host:port rồi thêm lên đầu (giữ ghi chú whitelist cũ nếu đã ghi)
        List<Entry> next = new ArrayList<Entry>();
        next.add(e);
        for (int i = 0; i < entries.size(); i++) {
            Entry old = entries.get(i);
            if (old.host.equalsIgnoreCase(e.host) && old.port == e.port) {
                if (old.whitelist != Whitelist.UNKNOWN) {
                    e.whitelist = old.whitelist;
                }
                e.copied = old.copied;
                e.verified = verified || old.verified;
                continue;
            }
            if (next.size() < MAX_ENTRIES) {
                next.add(old);
            }
        }
        save(next);
    }

    /**
     * RELOAD: cập nhật thông tin một server đã có trong lịch sử (online, người chơi, phiên bản,
     * MOTD, plugin, thời gian) mà KHÔNG xóa bất kỳ mục nào. Nếu host:port chưa có thì thêm mới.
     */
    public synchronized void update(CheckResult r) {
        if (r == null || r.host == null) {
            return;
        }
        List<Entry> entries = list();
        boolean found = false;
        for (int i = 0; i < entries.size(); i++) {
            Entry old = entries.get(i);
            if (old.host.equalsIgnoreCase(r.host) && old.port == (r.port > 0 ? r.port : 25565)) {
                String motdPlain = MotdFormatter.strip(r.motdLegacy);
                if (motdPlain.length() > 80) {
                    motdPlain = motdPlain.substring(0, 80) + "…";
                }
                old.motdPlain = r.online ? motdPlain : old.motdPlain;
                old.versionName = r.online && r.versionName != null && r.versionName.length() > 0
                        ? r.versionName : old.versionName;
                old.playersOnline = r.online ? r.playersOnline : 0;
                old.playersMax = r.online ? r.playersMax : 0;
                old.online = r.online;
                if (r.online && r.plugins != null && !r.plugins.isEmpty()) {
                    old.plugins = Plugins.join(r.plugins);
                }
                // Chỉ tự điền whitelist khi chưa có ghi chú — KHÔNG đụng ghi chú đã ghi (cả khi Reload)
                if (old.whitelist == Whitelist.UNKNOWN && r.whitelist != null) {
                    old.whitelist = r.whitelist.intValue() == Whitelist.YES ? Whitelist.YES : Whitelist.NO;
                }
                old.timeMs = System.currentTimeMillis();
                found = true;
                break;
            }
        }
        if (found) {
            save(entries);
        } else {
            add(r);
        }
    }

    /**
     * Đánh dấu "đay sao chép" cho một server đã có trong lịch sử — tự động xảy ra khi
     * người dùng chạm icon 📋 sao chép. RELOAD KHÔNG đụng đánh dấu này.
     */
    public synchronized void markCopied(String host, int port) {
        List<Entry> entries = list();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.host.equalsIgnoreCase(host) && e.port == port) {
                e.copied = true;
                save(entries);
                return;
            }
        }
    }

    /** Server này đã được sao chép (đánh dấu "đay sao chép") chưa. */
    public synchronized boolean isCopied(String host, int port) {
        List<Entry> entries = list();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.host.equalsIgnoreCase(host) && e.port == port) {
                return e.copied;
            }
        }
        return false;
    }

    /** Ghi chú whitelist cho một server đã có trong lịch sử (1=CÓ, 0=KHÔNG, 2=Chưa rõ). */
    public synchronized void setWhitelist(String host, int port, int whitelist) {
        int wl = Whitelist.normalize(whitelist);
        List<Entry> entries = list();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            if (e.host.equalsIgnoreCase(host) && e.port == port) {
                e.whitelist = wl;
                save(entries);
                return;
            }
        }
    }

    /** Đọc nhanh số lượng mục đã lưu. */
    public synchronized int count() {
        return list().size();
    }

    public synchronized void remove(String host, int port) {
        List<Entry> entries = list();
        List<Entry> next = new ArrayList<Entry>();
        for (int i = 0; i < entries.size(); i++) {
            Entry old = entries.get(i);
            if (old.host.equalsIgnoreCase(host) && old.port == port) {
                continue;
            }
            next.add(old);
        }
        save(next);
    }

    public synchronized void clear() {
        prefs.edit().remove(KEY).apply();
    }

    private void save(List<Entry> entries) {
        try {
            JSONArray arr = new JSONArray();
            for (int i = 0; i < entries.size(); i++) {
                Entry e = entries.get(i);
                JSONObject o = new JSONObject();
                o.put("host", e.host);
                o.put("port", e.port);
                o.put("motd", e.motdPlain);
                o.put("version", e.versionName);
                o.put("online", e.playersOnline);
                o.put("max", e.playersMax);
                o.put("up", e.online);
                o.put("time", e.timeMs);
                if (e.plugins != null && e.plugins.length() > 0) {
                    o.put("plugins", e.plugins);
                }
                o.put("wl", e.whitelist);
                o.put("cop", e.copied);
                o.put("ver", e.verified);
                arr.put(o);
            }
            prefs.edit().putString(KEY, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }
}
