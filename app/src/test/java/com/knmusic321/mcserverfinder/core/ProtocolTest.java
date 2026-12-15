package com.knmusic321.mcserverfinder.core;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** Kiểm thử không cần mạng: JSON, MOTD, VarInt, gói tin, HostPort, SRV, cấu hình mặc định. */
public class ProtocolTest {

    // ---------------- Json ----------------

    @Test
    public void jsonParsesNestedStructures() {
        Object root = Json.parse("{\"a\":1,\"b\":\"x\\ny\",\"c\":[true,false,null],\"d\":{\"e\":-2.5},\"u\":\"\\u0041\"}");
        java.util.Map<String, Object> m = Json.object(root);
        assertNotNull(m);
        assertEquals(1L, m.get("a"));
        assertEquals("x\ny", m.get("b"));
        List<Object> c = Json.array(m.get("c"));
        assertEquals(3, c.size());
        assertEquals(Boolean.TRUE, c.get(0));
        assertEquals(Boolean.FALSE, c.get(1));
        assertNull(c.get(2));
        assertEquals(-2.5, ((Number) Json.object(m.get("d")).get("e")).doubleValue(), 0.0001);
        assertEquals("A", m.get("u"));
    }

    @Test
    public void jsonHandlesUnicodeEscapesAndWhitespace() {
        Object root = Json.parse("  \n\t{ \"k\" : \"\\u00A7aXin ch\\u00E0o\" }  ");
        assertEquals("\u00A7aXin ch\u00E0o", Json.object(root).get("k"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void jsonRejectsTrailingGarbage() {
        Json.parse("{\"a\":1} trailing");
        // parser đọc xong object đầu tiên; nếu không ném lỗi thì test này thất bại
    }

    @Test(expected = IllegalArgumentException.class)
    public void jsonRejectsTruncated() {
        Json.parse("{\"a\":[1,2");
    }

    @Test
    public void jsonAccessorsAreSafe() {
        assertNull(Json.string(null));
        assertEquals(5, Json.integer(null, 5));
        assertEquals(5, Json.integer("abc", 5));
        assertEquals(7, Json.integer("7", 5));
        assertEquals(3, Json.integer(3L, 5));
        assertFalse(Json.bool(null, false));
        assertTrue(Json.bool(Boolean.TRUE, false));
        assertNull(Json.object("not a map"));
        assertNull(Json.array("not a list"));
    }

    // ---------------- VarInt / gói tin ----------------

    @Test
    public void varIntRoundTrips() throws IOException {
        int[] values = {0, 1, 127, 128, 255, 25565, 2097151, 2147483647, -1};
        for (int i = 0; i < values.length; i++) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            VarInt.write(out, values[i]);
            byte[] enc = out.toByteArray();
            assertEquals("size mismatch for " + values[i], VarInt.size(values[i]), enc.length);
            int dec = VarInt.read(new ByteArrayInputStream(enc));
            assertEquals("value mismatch for " + values[i], values[i], dec);
        }
    }

    @Test(expected = IOException.class)
    public void varIntRejectsOverlong() throws IOException {
        VarInt.read(new ByteArrayInputStream(new byte[] {(byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, (byte) 0x80, 0x01}));
    }

    @Test
    public void handshakePacketFramingIsCorrect() throws IOException {
        byte[] framed = McProtocol.handshake(765, "localhost", 25565);
        byte[] payload = McProtocol.readPacket(new ByteArrayInputStream(framed), McProtocol.MAX_PACKET_BYTES);
        McProtocol.Packet p = new McProtocol.Packet(payload);
        assertEquals(0x00, p.readVarInt());
        assertEquals(765, p.readVarInt());
        assertEquals("localhost", p.readString(256));
        // còn 2 byte cổng (25565 = 0x63DD) + 1 byte next-state (1)
        assertEquals(3, p.remaining());
    }

    @Test
    public void statusRequestIsSingleZeroBytePayload() throws IOException {
        byte[] framed = McProtocol.statusRequest();
        assertEquals(2, framed.length);
        assertEquals(1, framed[0]);
        assertEquals(0, framed[1]);
    }

    @Test(expected = IOException.class)
    public void readPacketRejectsOversizedLength() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        VarInt.write(out, McProtocol.MAX_PACKET_BYTES + 1);
        McProtocol.readPacket(new ByteArrayInputStream(out.toByteArray()), McProtocol.MAX_PACKET_BYTES);
    }

    // ---------------- StatusJson ----------------

    @Test
    public void statusJsonFillsResult() {
        CheckResult r = new CheckResult();
        StatusJson.fill(r, TestSupport.sampleStatusJson());
        assertEquals("Paper 1.20.4", r.versionName);
        assertEquals(765, r.protocol);
        assertEquals(2, r.playersOnline);
        assertEquals(20, r.playersMax);
        assertEquals(2, r.playersSample.size());
        assertEquals("Steve", r.playersSample.get(0));
        assertEquals("\u00A7aHello \u00A76\u00A7lWorld\u00A7r\u00A7r", r.motdLegacy);
        assertEquals("iVBORw0KGgo=", r.faviconBase64);
    }

    @Test
    public void statusJsonHandlesLegacyStringDescriptionAndMissingFields() {
        CheckResult r = new CheckResult();
        StatusJson.fill(r, "{\"description\":\"Plain \u00A7cmotd\",\"version\":{\"name\":\"1.8.9\"}}");
        assertEquals("Plain \u00A7cmotd", r.motdLegacy);
        assertEquals("1.8.9", r.versionName);
        assertEquals(0, r.protocol);
        assertEquals(0, r.playersMax);
        assertNull(r.faviconBase64);
    }

    @Test
    public void statusJsonSupportsHexColorsAndArrays() {
        String json = "{\"description\":[{\"text\":\"A\",\"color\":\"#FF00AA\"},{\"text\":\"B\",\"italic\":true,\"underlined\":true}]}";
        CheckResult r = new CheckResult();
        StatusJson.fill(r, json);
        assertEquals("\u00A7x\u00A7f\u00A7f\u00A70\u00A70\u00A7a\u00A7aA\u00A7r\u00A7o\u00A7nB\u00A7r", r.motdLegacy);
    }

    @Test
    public void statusJsonIgnoresBadFavicon() {
        CheckResult r = new CheckResult();
        StatusJson.fill(r, "{\"favicon\":\"data:image/jpeg;base64,AAAA\"}");
        assertNull(r.faviconBase64);
    }

    // ---------------- MotdFormatter ----------------

    @Test
    public void motdFormatterParsesColorsAndStyles() {
        List<MotdFormatter.Segment> segs = MotdFormatter.parse("\u00A7aGreen \u00A7lBold\u00A7r Normal");
        assertEquals(3, segs.size());
        assertEquals("Green ", segs.get(0).text);
        assertEquals(0xFF55FF55, segs.get(0).color);
        assertFalse(segs.get(0).bold);
        assertEquals("Bold", segs.get(1).text);
        assertTrue(segs.get(1).bold);
        assertEquals(" Normal", segs.get(2).text);
        assertEquals(MotdFormatter.DEFAULT_COLOR, segs.get(2).color);
        assertFalse(segs.get(2).bold);
    }

    @Test
    public void motdFormatterParsesHexColor() {
        // §x§f§f§8§0§0§0 = màu #FF8000 (ghép chuỗi để tránh lỗi escape \u00A78)
        String hex = "\u00A7x" + "\u00A7f" + "\u00A7f" + "\u00A78" + "\u00A70" + "\u00A70" + "\u00A70" + "Hex";
        List<MotdFormatter.Segment> segs = MotdFormatter.parse(hex);
        assertEquals(1, segs.size());
        assertEquals(0xFFFF8000, segs.get(0).color);
        assertEquals("Hex", segs.get(0).text);
    }

    @Test
    public void motdFormatterStripsFormatting() {
        assertEquals("Hello World", MotdFormatter.strip("\u00A7aHello \u00A7l\u00A7nWorld\u00A7r"));
        assertEquals("", MotdFormatter.strip(null));
        assertEquals("", MotdFormatter.strip(""));
    }

    @Test
    public void motdFormatterKeepsNewlinesAndUnknownCodes() {
        List<MotdFormatter.Segment> segs = MotdFormatter.parse("line1\nline2");
        assertEquals(1, segs.size());
        assertEquals("line1\nline2", segs.get(0).text);
        // mã lạ: bỏ dấu §, giữ ký tự theo sau
        assertEquals("qX", MotdFormatter.strip("\u00A7qX"));
    }

    // ---------------- HostPort ----------------

    @Test
    public void hostPortParsesHost() {
        HostPort hp = HostPort.parse("play.example.com");
        assertNotNull(hp);
        assertEquals("play.example.com", hp.host);
        assertEquals(0, hp.explicitPort);
    }

    @Test
    public void hostPortParsesHostWithPort() {
        HostPort hp = HostPort.parse(" 192.168.1.10:25566 ");
        assertNotNull(hp);
        assertEquals("192.168.1.10", hp.host);
        assertEquals(25566, hp.explicitPort);
    }

    @Test
    public void hostPortParsesIpv6Forms() {
        HostPort a = HostPort.parse("[::1]:25565");
        assertNotNull(a);
        assertEquals("::1", a.host);
        assertEquals(25565, a.explicitPort);
        HostPort b = HostPort.parse("2001:db8::1");
        assertNotNull(b);
        assertEquals("2001:db8::1", b.host);
        assertEquals(0, b.explicitPort);
    }

    @Test
    public void hostPortStripsSchemeAndPath() {
        HostPort hp = HostPort.parse("minecraft://mc.example.org:25566/some/path");
        assertNotNull(hp);
        assertEquals("mc.example.org", hp.host);
        assertEquals(25566, hp.explicitPort);
    }

    @Test
    public void hostPortRejectsInvalidInput() {
        assertNull(HostPort.parse(null));
        assertNull(HostPort.parse(""));
        assertNull(HostPort.parse("   "));
        assertNull(HostPort.parse("bad host name"));
        assertNull(HostPort.parse("host:0"));
        assertNull(HostPort.parse("host:65536"));
        assertNull(HostPort.parse("host:abc"));
        assertNull(HostPort.parse("host:"));
        assertNull(HostPort.parse("http://host"));
        assertNull(HostPort.parse("-bad.example.com"));
    }

    @Test
    public void hostPortValidatesPorts() {
        assertTrue(HostPort.isValidPort(1));
        assertTrue(HostPort.isValidPort(65535));
        assertFalse(HostPort.isValidPort(0));
        assertFalse(HostPort.isValidPort(65536));
    }

    // ---------------- DohSrvResolver ----------------

    @Test
    public void srvParserChoosesLowestPriorityThenHighestWeight() {
        String json = "{\"Answer\":["
                + "{\"name\":\"_minecraft._tcp.example.com\",\"type\":33,\"data\":\"10 5 25566 srv-b.example.com.\"},"
                + "{\"name\":\"_minecraft._tcp.example.com\",\"type\":33,\"data\":\"0 1 25565 srv-a.example.com.\"},"
                + "{\"name\":\"_minecraft._tcp.example.com\",\"type\":33,\"data\":\"0 9 25567 srv-c.example.com.\"},"
                + "{\"name\":\"_minecraft._tcp.example.com\",\"type\":16,\"data\":\"ignored\"}]}";
        DohSrvResolver.SrvRecord rec = DohSrvResolver.parse(json);
        assertNotNull(rec);
        assertEquals(0, rec.priority);
        assertEquals(9, rec.weight);
        assertEquals(25567, rec.port);
        assertEquals("srv-c.example.com", rec.target);
    }

    @Test
    public void srvParserHandlesMalformedAndEmpty() {
        assertNull(DohSrvResolver.parse(null));
        assertNull(DohSrvResolver.parse("not json"));
        assertNull(DohSrvResolver.parse("{}"));
        assertNull(DohSrvResolver.parse("{\"Answer\":[]}"));
        assertNull(DohSrvResolver.parse("{\"Answer\":[{\"type\":33,\"data\":\"garbage\"}]}"));
        assertNull(DohSrvResolver.parse("{\"Answer\":[{\"type\":33,\"data\":\"0 5 0 bad.\"}]}"));
    }

    // ---------------- LanWorldListener.parse ----------------

    @Test
    public void lanWorldParseReadsMotdAndPort() {
        LanWorldListener.LanWorld w = LanWorldListener.parse(
                "\uFEFF[MOTD]My World[/MOTD][AD]51234[/AD]", "192.168.1.5", 1000L, false);
        assertNotNull(w);
        assertEquals("My World", w.motd);
        assertEquals(51234, w.port);
        assertEquals("192.168.1.5", w.sourceIp);
        assertFalse(w.localMachine);
    }

    @Test
    public void lanWorldParseRejectsInvalid() {
        assertNull(LanWorldListener.parse(null, "1.2.3.4", 0, false));
        assertNull(LanWorldListener.parse("hello", "1.2.3.4", 0, false));
        assertNull(LanWorldListener.parse("[MOTD]x[/MOTD][AD]notaport[/AD]", "1.2.3.4", 0, false));
        assertNull(LanWorldListener.parse("[MOTD]x[/MOTD][AD]70000[/AD]", "1.2.3.4", 0, false));
        assertNull(LanWorldListener.parse("[MOTD]x[AD]25565[/AD]", "1.2.3.4", 0, false));
        assertNull(LanWorldListener.parse("[MOTD]x[/MOTD][AD]25565", "1.2.3.4", 0, false));
    }
}
