package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Phân tích mã định dạng legacy của Minecraft ('§' + ký tự) thành các đoạn văn bản
 * có màu/kiểu, kể cả mã màu hex (§x§r§r§g§g§b§b).
 */
public final class MotdFormatter {

    /** Màu mặc định khi không có mã màu (trắng, dùng trên nền tối). */
    public static final int DEFAULT_COLOR = 0xFFFFFFFF;

    /** Bảng màu 16 màu chuẩn của Minecraft (chỉ số = mã 0-9, a-f). */
    public static final int[] PALETTE = new int[] {
            0xFF000000, 0xFF0000AA, 0xFF00AA00, 0xFF00AAAA,
            0xFFAA0000, 0xFFAA00AA, 0xFFFFAA00, 0xFFAAAAAA,
            0xFF555555, 0xFF5555FF, 0xFF55FF55, 0xFF55FFFF,
            0xFFFF5555, 0xFFFF55FF, 0xFFFFFF55, 0xFFFFFFFF
    };

    private MotdFormatter() {
    }

    public static final class Segment {
        public final String text;
        public final int color;
        public final boolean bold;
        public final boolean italic;
        public final boolean underline;
        public final boolean strike;

        public Segment(String text, int color, boolean bold, boolean italic, boolean underline, boolean strike) {
            this.text = text;
            this.color = color;
            this.bold = bold;
            this.italic = italic;
            this.underline = underline;
            this.strike = strike;
        }
    }

    /** Phân tích chuỗi legacy thành danh sách các đoạn. */
    public static List<Segment> parse(String legacy) {
        List<Segment> out = new ArrayList<Segment>();
        if (legacy == null || legacy.length() == 0) {
            return out;
        }
        int color = DEFAULT_COLOR;
        boolean bold = false;
        boolean italic = false;
        boolean underline = false;
        boolean strike = false;
        StringBuilder cur = new StringBuilder();
        int i = 0;
        int n = legacy.length();
        while (i < n) {
            char c = legacy.charAt(i);
            if (c == '\u00A7' && i + 1 < n) {
                char code = Character.toLowerCase(legacy.charAt(i + 1));
                if (code == 'x' && isHexSequence(legacy, i + 2)) {
                    flush(out, cur, color, bold, italic, underline, strike);
                    color = 0xFF000000 | parseHexPairs(legacy, i + 2);
                    i += 14;
                    continue;
                }
                if (code >= '0' && code <= '9') {
                    flush(out, cur, color, bold, italic, underline, strike);
                    color = PALETTE[code - '0'];
                    i += 2;
                    continue;
                }
                if (code >= 'a' && code <= 'f') {
                    flush(out, cur, color, bold, italic, underline, strike);
                    color = PALETTE[10 + (code - 'a')];
                    i += 2;
                    continue;
                }
                if (code == 'r') {
                    flush(out, cur, color, bold, italic, underline, strike);
                    color = DEFAULT_COLOR;
                    bold = false;
                    italic = false;
                    underline = false;
                    strike = false;
                    i += 2;
                    continue;
                }
                if (code == 'l') {
                    flush(out, cur, color, bold, italic, underline, strike);
                    bold = true;
                    i += 2;
                    continue;
                }
                if (code == 'o') {
                    flush(out, cur, color, bold, italic, underline, strike);
                    italic = true;
                    i += 2;
                    continue;
                }
                if (code == 'n') {
                    flush(out, cur, color, bold, italic, underline, strike);
                    underline = true;
                    i += 2;
                    continue;
                }
                if (code == 'm') {
                    flush(out, cur, color, bold, italic, underline, strike);
                    strike = true;
                    i += 2;
                    continue;
                }
                if (code == 'k') {
                    // hiệu ứng nhấp nháy: bỏ qua mã, giữ nguyên văn bản
                    i += 2;
                    continue;
                }
                // mã không xác định: bỏ dấu §, giữ ký tự sau
                cur.append(legacy.charAt(i + 1));
                i += 2;
                continue;
            }
            cur.append(c);
            i++;
        }
        flush(out, cur, color, bold, italic, underline, strike);
        return out;
    }

    /** Trả về văn bản thuần (không mã màu/kiểu). */
    public static String strip(String legacy) {
        if (legacy == null) {
            return "";
        }
        List<Segment> segs = parse(legacy);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segs.size(); i++) {
            sb.append(segs.get(i).text);
        }
        return sb.toString().trim();
    }

    private static void flush(List<Segment> out, StringBuilder cur, int color, boolean bold,
                              boolean italic, boolean underline, boolean strike) {
        if (cur.length() > 0) {
            out.add(new Segment(cur.toString(), color, bold, italic, underline, strike));
            cur.setLength(0);
        }
    }

    private static boolean isHexSequence(String s, int start) {
        if (start + 12 > s.length()) {
            return false;
        }
        for (int k = 0; k < 6; k++) {
            if (s.charAt(start + 2 * k) != '\u00A7') {
                return false;
            }
            char h = Character.toLowerCase(s.charAt(start + 2 * k + 1));
            boolean ok = (h >= '0' && h <= '9') || (h >= 'a' && h <= 'f');
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static int parseHexPairs(String s, int start) {
        StringBuilder hex = new StringBuilder(6);
        for (int k = 0; k < 6; k++) {
            hex.append(Character.toLowerCase(s.charAt(start + 2 * k + 1)));
        }
        return Integer.parseInt(hex.toString(), 16);
    }
}
