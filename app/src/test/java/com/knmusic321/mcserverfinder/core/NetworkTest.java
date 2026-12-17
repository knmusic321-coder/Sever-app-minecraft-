package com.knmusic321.mcserverfinder.core;

import org.junit.Test;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Kiểm thử mạng trên loopback: ServerPinger, PortScanner, SubnetScanner, NetInfo. */
public class NetworkTest {

    // ---------------- ServerPinger ----------------

    @Test
    public void pingOnlineServerReturnsAllFields() throws Exception {
        TestSupport.FakeMcServer srv = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true);
        try {
            final AtomicInteger steps = new AtomicInteger(0);
            CheckResult r = ServerPinger.ping("127.0.0.1", srv.port(), 2000, new ServerPinger.Listener() {
                public void onStep(String msg, CheckResult partial) {
                    steps.incrementAndGet();
                }
            });
            assertTrue(r.online);
            assertEquals("", r.error);
            assertEquals("127.0.0.1", r.host);
            assertEquals(srv.port(), r.port);
            assertEquals("Paper 1.20.4", r.versionName);
            assertEquals(765, r.protocol);
            assertEquals(2, r.playersOnline);
            assertEquals(20, r.playersMax);
            assertEquals(2, r.playersSample.size());
            assertEquals("Steve", r.playersSample.get(0));
            assertEquals("\u00A7aHello \u00A76\u00A7lWorld\u00A7r\u00A7r", r.motdLegacy);
            assertEquals("iVBORw0KGgo=", r.faviconBase64);
            assertTrue("phải có IP phân giải", r.resolvedIps.size() >= 1);
            assertTrue("ping phải >= 0", r.latencyMs >= 0);
            assertTrue("phải có bước tiến trình", steps.get() >= 2);
            assertTrue("totalMs >= 0", r.totalMs >= 0);
        } finally {
            srv.close();
        }
    }

    @Test
    public void pingHandlesServerThatClosesAfterStatus() throws Exception {
        TestSupport.FakeMcServer srv = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), false);
        try {
            CheckResult r = ServerPinger.ping("127.0.0.1", srv.port(), 2000, null);
            assertTrue("server phải được coi là online dù đóng sau status", r.online);
            assertEquals("Paper 1.20.4", r.versionName);
            assertTrue(r.latencyMs >= 0);
        } finally {
            srv.close();
        }
    }

    @Test
    public void pingRefusedConnectionIsOffline() throws Exception {
        int port = TestSupport.unusedPort();
        CheckResult r = ServerPinger.ping("127.0.0.1", port, 1500, null);
        assertFalse(r.online);
        assertTrue(r.error.length() > 0);
        assertEquals(port, r.port);
    }

    @Test
    public void pingSilentServerTimesOut() throws Exception {
        TestSupport.SilentServer srv = new TestSupport.SilentServer();
        try {
            CheckResult r = ServerPinger.ping("127.0.0.1", srv.port(), 400, null);
            assertFalse(r.online);
            assertTrue("phải báo lỗi", r.error.length() > 0);
            assertTrue("không được chờ quá lâu", r.totalMs < 3000);
        } finally {
            srv.close();
        }
    }

    @Test
    public void pingUnknownHostIsOffline() {
        CheckResult r = ServerPinger.ping("khong-ton-tai.invalid", 0, 1500, null);
        assertFalse(r.online);
        assertTrue(r.error.length() > 0);
    }

    @Test
    public void pingNonMinecraftServiceIsOffline() throws Exception {
        // Server TCP trả về dữ liệu rác => không phải Minecraft
        final ServerSocket ss = new ServerSocket(0);
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    java.net.Socket s = ss.accept();
                    s.getOutputStream().write("HTTP/1.1 400 Bad Request\r\n\r\n".getBytes("UTF-8"));
                    s.getOutputStream().flush();
                    s.close();
                } catch (IOException ignored) {
                }
            }
        });
        t.setDaemon(true);
        t.start();
        try {
            CheckResult r = ServerPinger.ping("127.0.0.1", ss.getLocalPort(), 1000, null);
            assertFalse(r.online);
        } finally {
            ss.close();
        }
    }

    @Test
    public void isOnlineMatchesPing() throws Exception {
        TestSupport.FakeMcServer srv = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true);
        try {
            assertTrue(ServerPinger.isOnline("127.0.0.1", srv.port(), 2000));
        } finally {
            srv.close();
        }
        assertFalse(ServerPinger.isOnline("127.0.0.1", TestSupport.unusedPort(), 500));
    }

    // ---------------- PortScanner ----------------

    @Test
    public void portScannerFindsOpenServerInRange() throws Exception {
        TestSupport.FakeMcServer srv = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true);
        try {
            int p = srv.port();
            List<CheckResult> found = PortScanner.scan("127.0.0.1", p, p, 4, 1500, new AtomicBoolean(false), null);
            assertEquals(1, found.size());
            assertEquals(p, found.get(0).port);
            assertTrue(found.get(0).online);
        } finally {
            srv.close();
        }
    }

    @Test
    public void portScannerHandlesEmptyRange() {
        List<CheckResult> found = PortScanner.scan("127.0.0.1", 0, 0, 2, 200, new AtomicBoolean(false), null);
        assertEquals(0, found.size());
    }

    @Test
    public void portScannerRespectsCancel() throws Exception {
        AtomicBoolean cancel = new AtomicBoolean(true);
        List<CheckResult> found = PortScanner.scan("127.0.0.1", 1, 100, 4, 100, cancel, null);
        assertEquals(0, found.size());
    }

    /** Bao phủ: quét ĐỦ từng cổng trong dải lớn, server hoạt động ở GIỮA dải không được bỏ sót. */
    @Test
    public void scanPortsProbesEveryPortAndFindsActiveServerInLargeRange() throws Exception {
        TestSupport.FakeMcServer srv = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true);
        try {
            int active = srv.port();
            List<Integer> ports = new ArrayList<Integer>();
            int lo = Math.max(1, active - 200);
            int hi = Math.min(65535, active + 200);
            for (int p = lo; p <= hi; p++) {
                ports.add(Integer.valueOf(p));
            }
            final AtomicInteger progressCalls = new AtomicInteger(0);
            final List<Integer> foundPorts = new ArrayList<Integer>();
            List<CheckResult> found = PortScanner.scanPorts("127.0.0.1", ports, 32, 400,
                    new AtomicBoolean(false), new PortScanner.Callback() {
                        public void onProgress(int done, int total, int foundCount) {
                            progressCalls.incrementAndGet();
                        }

                        public void onFound(CheckResult result) {
                            synchronized (foundPorts) {
                                foundPorts.add(Integer.valueOf(result.port));
                            }
                        }
                    });
            // Mỗi cổng báo cáo đúng 1 lần => không bỏ sót cổng nào trong dải
            assertEquals(ports.size(), progressCalls.get());
            // Server đang hoạt động ở giữa dải PHẢI xuất hiện trong kết quả
            assertTrue("server hoạt động phải được tìm thấy", foundPorts.contains(Integer.valueOf(active)));
            assertTrue(found.size() >= 1);
        } finally {
            srv.close();
        }
    }

    /** Không có gì hoạt động vẫn phải quét ĐỦ từng cổng (không ràng buộc "phải hoạt động mới quét"). */
    @Test
    public void scanPortsProbesEveryPortEvenWhenNothingIsActive() {
        List<Integer> ports = new ArrayList<Integer>();
        for (int p = 45000; p <= 45299; p++) {
            ports.add(Integer.valueOf(p));
        }
        final AtomicInteger progressCalls = new AtomicInteger(0);
        List<CheckResult> found = PortScanner.scanPorts("127.0.0.1", ports, 32, 300,
                new AtomicBoolean(false), new PortScanner.Callback() {
                    public void onProgress(int done, int total, int foundCount) {
                        progressCalls.incrementAndGet();
                    }

                    public void onFound(CheckResult result) {
                    }
                });
        assertEquals(300, progressCalls.get());
        assertEquals(0, found.size());
    }

    // ---------------- SubnetScanner ----------------

    @Test
    public void subnetScannerFindsServerOnListedHostAndPort() throws Exception {
        TestSupport.FakeMcServer srv = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true);
        try {
            List<String> hosts = Arrays.asList("127.0.0.1");
            List<Integer> ports = Arrays.asList(Integer.valueOf(srv.port()), Integer.valueOf(TestSupport.unusedPort()));
            final AtomicInteger foundCb = new AtomicInteger(0);
            List<CheckResult> found = SubnetScanner.scan(hosts, ports, 4, 1500, new AtomicBoolean(false),
                    new SubnetScanner.Callback() {
                        public void onProgress(int done, int total, int foundCount) {
                        }

                        public void onFound(CheckResult result) {
                            foundCb.incrementAndGet();
                        }
                    });
            assertEquals(1, found.size());
            assertEquals(srv.port(), found.get(0).port);
            assertEquals(1, foundCb.get());
        } finally {
            srv.close();
        }
    }

    /** Bao phủ đa-IP: mọi cặp IP × cổng đều bị quét — không bỏ sót IP nào. */
    @Test
    public void subnetScannerProbesEveryHostPortPairWithoutSkipping() throws Exception {
        TestSupport.FakeMcServer srv = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true);
        try {
            int active = srv.port();
            List<String> hosts = Arrays.asList("127.0.0.1", "127.0.0.2");
            List<Integer> ports = new ArrayList<Integer>();
            int lo = Math.max(1, active - 50);
            int hi = Math.min(65535, active + 50);
            for (int p = lo; p <= hi; p++) {
                ports.add(Integer.valueOf(p));
            }
            final int totalExpected = hosts.size() * ports.size();
            final AtomicInteger progressCalls = new AtomicInteger(0);
            final List<String> foundKeys = new ArrayList<String>();
            List<CheckResult> found = SubnetScanner.scan(hosts, ports, 16, 400, new AtomicBoolean(false),
                    new SubnetScanner.Callback() {
                        public void onProgress(int done, int total, int foundCount) {
                            progressCalls.incrementAndGet();
                        }

                        public void onFound(CheckResult result) {
                            synchronized (foundKeys) {
                                foundKeys.add(result.host + ":" + result.port);
                            }
                        }
                    });
            // Mọi cặp (IP, cổng) báo cáo đúng 1 lần => không bỏ sót IP/cổng nào
            assertEquals(totalExpected, progressCalls.get());
            assertTrue("server trên 127.0.0.1 phải được tìm thấy",
                    foundKeys.contains("127.0.0.1:" + active));
            assertFalse("127.0.0.2 không có server", foundKeys.contains("127.0.0.2:" + active));
        } finally {
            srv.close();
        }
    }

    @Test
    public void subnetScannerReturnsEmptyForNothingFound() throws Exception {
        List<String> hosts = Arrays.asList("127.0.0.1");
        List<Integer> ports = Arrays.asList(Integer.valueOf(TestSupport.unusedPort()));
        List<CheckResult> found = SubnetScanner.scan(hosts, ports, 2, 400, new AtomicBoolean(false), null);
        assertEquals(0, found.size());
    }

    // ---------------- NetInfo ----------------

    @Test
    public void hostsIn24Generates254Hosts() {
        List<String> hosts = NetInfo.hostsIn24("192.168.10");
        assertEquals(254, hosts.size());
        assertEquals("192.168.10.1", hosts.get(0));
        assertEquals("192.168.10.254", hosts.get(253));
    }

    @Test
    public void parseRangeSupportsCidrDashAndPrefix() {
        List<String> cidr = NetInfo.parseRange("192.168.1.0/24");
        assertEquals(254, cidr.size());
        assertEquals("192.168.1.1", cidr.get(0));
        assertEquals("192.168.1.254", cidr.get(253));

        List<String> dash = NetInfo.parseRange("192.168.1.10-12");
        assertEquals(Arrays.asList("192.168.1.10", "192.168.1.11", "192.168.1.12"), dash);

        List<String> prefix = NetInfo.parseRange("10.0.5");
        assertEquals(254, prefix.size());
        assertEquals("10.0.5.254", prefix.get(253));

        List<String> single = NetInfo.parseRange("192.168.1.7/32");
        assertEquals(Arrays.asList("192.168.1.7"), single);
    }

    @Test
    public void parseRangeRejectsInvalid() {
        assertEquals(0, NetInfo.parseRange(null).size());
        assertEquals(0, NetInfo.parseRange("").size());
        assertEquals(0, NetInfo.parseRange("abc").size());
        assertEquals(0, NetInfo.parseRange("192.168.1.0/16").size());
        assertEquals(0, NetInfo.parseRange("192.168.1.20-10").size());
        assertEquals(0, NetInfo.parseRange("192.168.1.0-999").size());
    }

    @Test
    public void localNetworksReturnsList() {
        List<NetInfo.LocalNetwork> nets = NetInfo.localNetworks();
        assertNotNull(nets);
        for (int i = 0; i < nets.size(); i++) {
            NetInfo.LocalNetwork n = nets.get(i);
            assertTrue(n.cidr24().endsWith(".0/24"));
            assertFalse(n.ip.startsWith("127."));
        }
    }
    // ---------------- Plugins ----------------

    @Test
    public void statusJsonExtractsPluginsFromModinfo() {
        CheckResult r = new CheckResult();
        r.host = "127.0.0.1";
        StatusJson.fill(r, "{\"version\":{\"name\":\"Forge 1.20.1\",\"protocol\":763},"
                + "\"players\":{\"max\":20,\"online\":0},\"description\":\"Forge\","
                + "\"plugins\":{\"modinfo\":{\"type\":\"FML\",\"modList\":[{\"modid\":\"forge\",\"version\":\"47.2.0\"},{\"modid\":\"luckperms\",\"version\":\"5.4\"}]}}}");
        assertEquals(2, r.plugins.size());
        assertEquals("forge 47.2.0", r.plugins.get(0));
        assertEquals("luckperms 5.4", r.plugins.get(1));
    }

    @Test
    public void statusJsonExtractsPluginsFromArrayAndDedupes() {
        CheckResult r = new CheckResult();
        r.host = "127.0.0.1";
        StatusJson.fill(r, "{\"version\":{\"name\":\"Paper\",\"protocol\":765},"
                + "\"players\":{\"max\":20,\"online\":1},\"description\":\"Paper\","
                + "\"plugins\":[\"EssentialsX\",\"essentialsx\",\"Vault\",\"\"]}");
        assertEquals(2, r.plugins.size());
        assertEquals("EssentialsX", r.plugins.get(0));
        assertEquals("Vault", r.plugins.get(1));
    }

    @Test
    public void statusJsonWithoutPluginsLeavesEmpty() {
        CheckResult r = new CheckResult();
        r.host = "127.0.0.1";
        StatusJson.fill(r, TestSupport.sampleStatusJson());
        assertNotNull(r.plugins);
        assertEquals(0, r.plugins.size());
    }

    @Test
    public void pluginsJoinAndSplitRoundTrip() {
        List<String> in = new ArrayList<String>(Arrays.asList("forge 47.2.0", "luckperms 5.4", "Vault"));
        String joined = Plugins.join(in);
        assertEquals("forge 47.2.0, luckperms 5.4, Vault", joined);
        List<String> back = Plugins.split(joined);
        assertEquals(in, back);
        assertEquals("", Plugins.join(new ArrayList<String>()));
        assertEquals(0, Plugins.split("").size());
    }

    @Test
    public void pluginsExtractCapsAtMax() {
        StringBuilder sb = new StringBuilder("{\"plugins\":[");
        for (int i = 0; i < 40; i++) {
            if (i > 0) {
                sb.append(",");
            }
            sb.append("\"plugin").append(i).append("\"");
        }
        sb.append("]}");
        CheckResult r = new CheckResult();
        StatusJson.fill(r, sb.toString());
        assertEquals(Plugins.MAX_PLUGINS, r.plugins.size());
    }
}
