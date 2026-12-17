package com.knmusic321.mcserverfinder.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.knmusic321.mcserverfinder.core.ScannedRanges;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Ghi nhớ các (host, cổng) ĐÃ TỪNG QUÉT để hiển thị dấu ♡ đỏ trên kết quả/lịch sử.
 *
 * QUAN TRỌNG: dữ liệu này CHỈ dùng để HIỂN THỊ — lần quét sau vẫn quét lại toàn bộ,
 * không bao giờ bỏ qua cổng/host nào vì "đã quét rồi".
 *
 * Dạng lưu: [{"h":"192.168.1.10","r":[[26499,29870]]}, ...] — khoảng đã gộp nên rất gọn
 * (quét lại cùng dải không làm dữ liệu phình to).
 */
public final class ScannedStore {

    private static final String PREFS = "mc_finder_scanned";
    private static final String KEY = "entries";
    /** Giới hạn số host nhớ được (host cũ nhất bị quên trước). */
    private static final int MAX_HOSTS = 300;

    /** Một bản ghi: host + các khoảng cổng đã quét (đã gộp). */
    public static final class Rec {
        public String host;
        public List<int[]> ranges = new ArrayList<int[]>();
    }

    private final SharedPreferences prefs;

    public ScannedStore(Context context) {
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
                JSONArray ranges = o.optJSONArray("r");
                if (ranges != null) {
                    for (int j = 0; j < ranges.length(); j++) {
                        JSONArray pair = ranges.optJSONArray(j);
                        if (pair != null && pair.length() >= 2) {
                            rec.ranges.add(new int[] { pair.optInt(0, -1), pair.optInt(1, -1) });
                        }
                    }
                }
                if (rec.host.length() > 0) {
                    out.add(rec);
                }
            }
        } catch (Throwable ignored) {
            // dữ liệu hỏng: coi như chưa quét gì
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
                JSONArray ranges = new JSONArray();
                for (int j = 0; j < rec.ranges.size(); j++) {
                    int[] r = rec.ranges.get(j);
                    JSONArray pair = new JSONArray();
                    pair.put(r[0]);
                    pair.put(r[1]);
                    ranges.put(pair);
                }
                o.put("r", ranges);
                arr.put(o);
            }
            prefs.edit().putString(KEY, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    /** Cổng {@code port} trên {@code host} này đã từng được quét trước đây chưa? */
    public synchronized boolean wasScanned(String host, int port) {
        if (host == null) {
            return false;
        }
        List<Rec> list = load();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).host.equalsIgnoreCase(host)) {
                return ScannedRanges.covers(list.get(i).ranges, port);
            }
        }
        return false;
    }

    /** Đánh dấu: host này đã quét xong các cổng trong danh sách (tự gộp khoảng). */
    public synchronized void markPorts(String host, List<Integer> ports) {
        if (host == null || ports == null || ports.isEmpty()) {
            return;
        }
        List<Rec> list = load();
        Rec rec = findOrAdd(list, host);
        List<int[]> all = new ArrayList<int[]>(rec.ranges);
        List<int[]> more = ScannedRanges.fromPorts(ports);
        all.addAll(more);
        rec.ranges = ScannedRanges.normalize(all);
        save(list);
    }

    /** Đánh dấu host đã quét các khoảng [lo,hi] cho trước. */
    public synchronized void markRanges(String host, List<int[]> ranges) {
        if (host == null || ranges == null || ranges.isEmpty()) {
            return;
        }
        List<Rec> list = load();
        Rec rec = findOrAdd(list, host);
        List<int[]> all = new ArrayList<int[]>(rec.ranges);
        all.addAll(ranges);
        rec.ranges = ScannedRanges.normalize(all);
        save(list);
    }

    private Rec findOrAdd(List<Rec> list, String host) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).host.equalsIgnoreCase(host)) {
                return list.get(i);
            }
        }
        Rec rec = new Rec();
        rec.host = host;
        list.add(0, rec);
        while (list.size() > MAX_HOSTS) {
            list.remove(list.size() - 1);
        }
        return rec;
    }
}
