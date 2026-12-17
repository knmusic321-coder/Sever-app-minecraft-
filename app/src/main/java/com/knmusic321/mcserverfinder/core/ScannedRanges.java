package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Khoảng cổng ĐÃ TỪNG QUÉT (bao gồm hai đầu, [lo,hi]) — dùng để đánh dấu ♡ đỏ cho
 * các cổng/host đã quét ở lần trước, đồng thời đảm bảo lần quét sau VẪN quét lại
 * toàn bộ (dấu ♡ chỉ để hiển thị, KHÔNG dùng để bỏ qua).
 *
 * Thao tác thuần trên danh sách, không phụ thuộc Android — dễ unit test.
 */
public final class ScannedRanges {

    private ScannedRanges() {
    }

    /** Sắp xếp và gộp các khoảng chồng nhau hoặc liền kề thành danh sách gọn. */
    public static List<int[]> normalize(List<int[]> raw) {
        List<int[]> out = new ArrayList<int[]>();
        if (raw == null) {
            return out;
        }
        for (int i = 0; i < raw.size(); i++) {
            int[] r = raw.get(i);
            if (r == null || r.length < 2) {
                continue;
            }
            out.add(new int[] { Math.min(r[0], r[1]), Math.max(r[0], r[1]) });
        }
        Collections.sort(out, new Comparator<int[]>() {
            public int compare(int[] a, int[] b) {
                return a[0] != b[0] ? (a[0] < b[0] ? -1 : 1) : (a[1] < b[1] ? -1 : (a[1] > b[1] ? 1 : 0));
            }
        });
        List<int[]> merged = new ArrayList<int[]>();
        for (int i = 0; i < out.size(); i++) {
            int[] cur = out.get(i);
            if (merged.isEmpty()) {
                merged.add(cur);
                continue;
            }
            int[] last = merged.get(merged.size() - 1);
            if (cur[0] <= last[1] + 1) {
                // chồng lên nhau hoặc liền kề (vd [10,20] + [21,30] → [10,30])
                if (cur[1] > last[1]) {
                    last[1] = cur[1];
                }
            } else {
                merged.add(cur);
            }
        }
        return merged;
    }

    /** Danh sách khoảng có chứa {@code port} không? (bao gồm hai đầu) */
    public static boolean covers(List<int[]> ranges, int port) {
        if (ranges == null) {
            return false;
        }
        for (int i = 0; i < ranges.size(); i++) {
            int[] r = ranges.get(i);
            if (r != null && r.length >= 2 && port >= r[0] && port <= r[1]) {
                return true;
            }
        }
        return false;
    }

    /** Trả về danh sách mới = existing∪ [lo,hi], đã gộp khoảng. */
    public static List<int[]> add(List<int[]> existing, int lo, int hi) {
        List<int[]> all = new ArrayList<int[]>();
        if (existing != null) {
            all.addAll(existing);
        }
        all.add(new int[] { lo, hi });
        return normalize(all);
    }

    /**
     * Nén một danh sách cổng (bất kỳ thứ tự, có thể trùng) thành các khoảng liên tiếp.
     * Vd [25566, 25565, 25570] → [[25565,25566], [25570,25570]].
     */
    public static List<int[]> fromPorts(List<Integer> ports) {
        List<int[]> out = new ArrayList<int[]>();
        if (ports == null || ports.isEmpty()) {
            return out;
        }
        List<Integer> sorted = new ArrayList<Integer>(ports);
        Collections.sort(sorted);
        int lo = sorted.get(0).intValue();
        int hi = lo;
        for (int i = 1; i < sorted.size(); i++) {
            int p = sorted.get(i).intValue();
            if (p == hi) {
                continue;
            }
            if (p == hi + 1) {
                hi = p;
            } else {
                out.add(new int[] { lo, hi });
                lo = p;
                hi = p;
            }
        }
        out.add(new int[] { lo, hi });
        return out;
    }
}
