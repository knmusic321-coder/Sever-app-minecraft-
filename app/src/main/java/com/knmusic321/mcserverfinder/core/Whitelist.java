package com.knmusic321.mcserverfinder.core;

import java.util.regex.Pattern;

/**
 * Ghi chú whitelist của server: nhận diện TỰ ĐỘNG từ MOTD (Server List Ping không có trường
 * whitelist chuẩn, nên các server thường ghi vào MOTD: "Whitelist: ON", "⚡ Whitelist bật",
 * "tắt whitelist", "no whitelist"…) và cho phép người dùng CHỈNH TAY trong tab Lịch sử.
 *
 * Giá trị: {@link #YES} = CÓ whitelist, {@link #NO} = KHÔNG whitelist, {@link #UNKNOWN} = chưa rõ.
 */
public final class Whitelist {

    /** Server CÓ whitelist. */
    public static final int YES = 1;
    /** Server KHÔNG có whitelist. */
    public static final int NO = 0;
    /** Chưa rõ / chưa ghi chú. */
    public static final int UNKNOWN = 2;

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    /** "whitelist: off", "whitelist disabled", "tắt whitelist", "no whitelist", "không có whitelist"… */
    private static final Pattern OFF = Pattern.compile(
            "white[ -]?list\\s*[:\\-]?\\s*(off|disable[d]?|false|0|tắt)(?![a-z])"
                    + "|(tắt|no|không\\s+(?:có|bật)?)\\s+white[ -]?list",
            FLAGS);

    /** "whitelist: on", "whitelist enabled", "bật whitelist", "whitelist bật", "whitelist: bật"… */
    private static final Pattern ON = Pattern.compile(
            "white[ -]?list\\s*[:\\-]?\\s*(on\\b|enable[d]?\\b|true|1|bật|đang bật)"
                    + "|(bật|đang bật)\\s+white[ -]?list",
            FLAGS);

    private static final Pattern KEYWORD = Pattern.compile("white[ -]?list", FLAGS);

    private Whitelist() {
    }

    /**
     * Nhận diện trạng thái whitelist từ MOTD (legacy có mã '§').
     *
     * @return {@link #YES} / {@link #NO} nếu MOTD nhắc tới whitelist, {@code null} nếu không nhắc tới.
     *         Ghi chú: nhắc tới nhưng không rõ trạng thái (VD "⚡ Whitelist") → {@link #YES}
     *         vì MOTD hầu như chỉ ghi từ này khi whitelist đang bật; người dùng có thể chỉnh tay.
     */
    public static Integer detect(String motdLegacy) {
        if (motdLegacy == null) {
            return null;
        }
        String s = MotdFormatter.strip(motdLegacy);
        if (s.length() == 0) {
            return null;
        }
        if (!KEYWORD.matcher(s).find()) {
            return null;
        }
        if (OFF.matcher(s).find()) {
            return Integer.valueOf(NO);
        }
        if (ON.matcher(s).find()) {
            return Integer.valueOf(YES);
        }
        return Integer.valueOf(YES);
    }

    /** Nhãn tiếng Việt cho một giá trị whitelist (mặc định: "Chưa rõ whitelist"). */
    public static String label(int whitelist) {
        if (whitelist == YES) {
            return "CÓ whitelist";
        }
        if (whitelist == NO) {
            return "KHÔNG whitelist";
        }
        return "Chưa rõ whitelist";
    }

    /** Chuẩn hóa giá trị về 3 trạng thái hợp lệ. */
    public static int normalize(int whitelist) {
        return whitelist == YES || whitelist == NO ? whitelist : UNKNOWN;
    }
}
