package com.knmusic321.mcserverfinder.core;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/** Kiểm thử ghi chú whitelist: nhận diện từ MOTD + nhãn 3 trạng thái. */
public class WhitelistTest {

    @Test
    public void detectOnKeywords() {
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("⚡ Whitelist ON"));
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("Welcome! whitelist: enabled"));
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("WHITELIST: BẬT"));
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("whitelist: true"));
    }

    @Test
    public void detectOffKeywords() {
        assertEquals(Integer.valueOf(Whitelist.NO), Whitelist.detect("Whitelist: OFF — tự do tham gia"));
        assertEquals(Integer.valueOf(Whitelist.NO), Whitelist.detect("Server này tắt whitelist"));
        assertEquals(Integer.valueOf(Whitelist.NO), Whitelist.detect("no whitelist here"));
        assertEquals(Integer.valueOf(Whitelist.NO), Whitelist.detect("không có whitelist"));
        assertEquals(Integer.valueOf(Whitelist.NO), Whitelist.detect("whitelist disabled"));
    }

    @Test
    public void detectVietnameseOnPhrases() {
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("⚡ Whitelist bật — vào Discord để đăng ký"));
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("Bật whitelist cho thành viên"));
    }

    @Test
    public void detectAbsentKeywordIsNull() {
        assertNull(Whitelist.detect("Giới hạn 20 người chơi, version 1.20.4"));
        assertNull(Whitelist.detect(""));
        assertNull(Whitelist.detect(null));
    }

    @Test
    public void detectBareKeywordMeansYes() {
        // MOTD chỉ ghi "Whitelist" thường là đang bật — người dùng vẫn chỉnh tay được
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("⚡ Whitelist"));
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("Chỉ whitelisted player được vào"));
    }

    @Test
    public void detectStripsColorCodes() {
        assertEquals(Integer.valueOf(Whitelist.YES), Whitelist.detect("§aWhitelist§f: §bON"));
        assertEquals(Integer.valueOf(Whitelist.NO), Whitelist.detect("§cWhitelist: OFF§7"));
    }

    @Test
    public void statusJsonFillsWhitelistFromMotd() {
        CheckResult r = new CheckResult();
        r.host = "127.0.0.1";
        StatusJson.fill(r, "{\"version\":{\"name\":\"Paper\",\"protocol\":765},"
                + "\"players\":{\"max\":20,\"online\":1},\"description\":\"§bWhitelist: ON §7| Play\"}");
        assertEquals(Integer.valueOf(Whitelist.YES), r.whitelist);
    }

    @Test
    public void statusJsonLeavesWhitelistNullWhenMotdSilent() {
        CheckResult r = new CheckResult();
        r.host = "127.0.0.1";
        StatusJson.fill(r, TestSupport.sampleStatusJson());
        assertNull(r.whitelist);
    }

    @Test
    public void labelAndNormalizeCoverThreeStates() {
        assertEquals("CÓ whitelist", Whitelist.label(Whitelist.YES));
        assertEquals("KHÔNG whitelist", Whitelist.label(Whitelist.NO));
        assertEquals("Chưa rõ whitelist", Whitelist.label(Whitelist.UNKNOWN));
        assertEquals("Chưa rõ whitelist", Whitelist.label(99));
        assertEquals(Whitelist.YES, Whitelist.normalize(1));
        assertEquals(Whitelist.NO, Whitelist.normalize(0));
        assertEquals(Whitelist.UNKNOWN, Whitelist.normalize(7));
    }
}
