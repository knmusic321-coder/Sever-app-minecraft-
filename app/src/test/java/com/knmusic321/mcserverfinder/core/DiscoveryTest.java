package com.knmusic321.mcserverfinder.core;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** Kiểm thử logic dò tìm tự động: phân loại, gộp trùng, sắp xếp và chạy với server giả lập. */
public class DiscoveryTest {

    private static CheckResult mk(String host, int port, boolean online, int players, int latency) {
        CheckResult r = new CheckResult();
        r.host = host;
        r.port = port;
        r.online = online;
        r.playersOnline = online ? players : 0;
        r.playersMax = online ? 100 : 0;
        r.latencyMs = latency;
        if (!online) {
            r.error = "offline";
        }
        return r;
    }

    // ---------------- phân loại ----------------

    @Test
    public void categoryOfDistinguishesPlayersActiveOffline() {
        assertEquals(AutoDiscovery.CATEGORY_PLAYERS, AutoDiscovery.categoryOf(mk("a", 25565, true, 5, 10)));
        assertEquals(AutoDiscovery.CATEGORY_ACTIVE, AutoDiscovery.categoryOf(mk("b", 25565, true, 0, 10)));
        assertEquals(AutoDiscovery.CATEGORY_OFFLINE, AutoDiscovery.categoryOf(mk("c", 25565, false, 0, 10)));
        assertEquals(AutoDiscovery.CATEGORY_OFFLINE, AutoDiscovery.categoryOf(null));
    }

    // ---------------- gộp trùng + sắp xếp ----------------

    @Test
    public void mergeAndSortOrdersPlayersFirstThenActiveThenOffline() {
        List<CheckResult> in = new ArrayList<CheckResult>();
        in.add(mk("offline.example", 25565, false, 0, 0));
        in.add(mk("active.example", 25565, true, 0, 20));
        in.add(mk("busy-small.example", 25565, true, 2, 50));
        in.add(mk("busy-big.example", 25565, true, 500, 90));
        List<CheckResult> out = AutoDiscovery.mergeAndSort(in);
        assertEquals(4, out.size());
        assertEquals("busy-big.example", out.get(0).host);
        assertEquals("busy-small.example", out.get(1).host);
        assertEquals("active.example", out.get(2).host);
        assertEquals("offline.example", out.get(3).host);
    }

    @Test
    public void mergeAndSortDeduplicatesByHostPortKeepingBest() {
        List<CheckResult> in = new ArrayList<CheckResult>();
        in.add(mk("Dup.Example", 25565, false, 0, 0));
        in.add(mk("dup.example", 25565, true, 3, 30));
        in.add(mk("dup.example", 25566, true, 0, 10));
        List<CheckResult> out = AutoDiscovery.mergeAndSort(in);
        assertEquals(2, out.size());
        assertEquals("dup.example", out.get(0).host);
        assertEquals(25565, out.get(0).port);
        assertTrue(out.get(0).online);
        assertEquals(25566, out.get(1).port);
    }

    @Test
    public void mergeAndSortActiveOrderedByLatency() {
        List<CheckResult> in = new ArrayList<CheckResult>();
        in.add(mk("slow.example", 25565, true, 0, 400));
        in.add(mk("fast.example", 25565, true, 0, 15));
        List<CheckResult> out = AutoDiscovery.mergeAndSort(in);
        assertEquals("fast.example", out.get(0).host);
        assertEquals("slow.example", out.get(1).host);
    }

    @Test
    public void mergeAndSortHandlesEmptyAndNull() {
        assertEquals(0, AutoDiscovery.mergeAndSort(null).size());
        assertEquals(0, AutoDiscovery.mergeAndSort(new ArrayList<CheckResult>()).size());
    }

    @Test
    public void keyOfNormalizesHostCase() {
        assertEquals(AutoDiscovery.keyOf(mk("Play.Example.COM", 25565, true, 1, 5)),
                AutoDiscovery.keyOf(mk("play.example.com", 25565, true, 0, 9)));
    }

    // ---------------- chạy dò tìm với server giả lập ----------------

    @Test
    public void runFindsExtraHostsAndSkipsOfflineOnes() throws Exception {
        TestSupport.FakeMcServer busy = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true);
        TestSupport.FakeMcServer empty = new TestSupport.FakeMcServer(
                "{\"version\":{\"name\":\"Paper\",\"protocol\":765},\"players\":{\"max\":20,\"online\":0},\"description\":\"Empty\"}", true);
        try {
            AutoDiscovery.Options o = new AutoDiscovery.Options();
            o.scanLanWorlds = false;
            o.scanLocalhost = false;
            o.scanLocalNetwork = false;
            final List<String> logs = Collections.synchronizedList(new ArrayList<String>());
            o.extraHosts = new ArrayList<String>(Arrays.asList(
                    "127.0.0.1:" + busy.port(),
                    "127.0.0.1:" + empty.port(),
                    "127.0.0.1:" + TestSupport.unusedPort()));
            o.extraTimeoutMs = 1200;

            final AtomicInteger foundCb = new AtomicInteger(0);
            final AtomicInteger stages = new AtomicInteger(0);
            final AtomicBoolean doneCb = new AtomicBoolean(false);
            final AtomicInteger statsFound = new AtomicInteger(-1);
            final AtomicInteger statsChecked = new AtomicInteger(-1);
            List<CheckResult> all = AutoDiscovery.run(o, new AtomicBoolean(false), new AutoDiscovery.Listener() {
                public void onStage(String stage) {
                    stages.incrementAndGet();
                }

                public void onProgress(int done, int total) {
                }

                public void onLog(String line) {
                    logs.add(line);
                }

                public void onStats(int totalChecked, int totalFound) {
                    statsFound.set(totalFound);
                    statsChecked.set(totalChecked);
                }

                public void onFound(CheckResult result) {
                    foundCb.incrementAndGet();
                }

                public void onDone(List<CheckResult> sorted, int totalChecked) {
                    doneCb.set(true);
                }
            });
            assertTrue(doneCb.get());
            assertTrue(stages.get() >= 1);
            // 2 server online (1 có người chơi, 1 rỗng); đích offline bị bỏ qua hoàn toàn
            assertEquals(2, foundCb.get());
            assertEquals(2, all.size());
            assertTrue(statsFound.get() >= 2);
            assertTrue(statsChecked.get() >= 3);
            // log chỉ có server ONLINE (không log "hết thời gian chờ" cho đích offline)
            assertEquals(2, logs.size());
            boolean sawBusy = false;
            boolean sawEmpty = false;
            boolean sawOfflineLog = false;
            for (int i = 0; i < logs.size(); i++) {
                String l = logs.get(i);
                if (l.contains("127.0.0.1:" + busy.port()) && l.contains("ONLINE") && l.contains("CÓ NGƯỜI CHƠI")) {
                    sawBusy = true;
                }
                if (l.contains("127.0.0.1:" + empty.port()) && l.contains("ONLINE") && l.contains("HOẠT ĐỘNG")) {
                    sawEmpty = true;
                }
                if (l.contains("hết thời gian") || l.contains("từ chối")) {
                    sawOfflineLog = true;
                }
            }
            assertTrue("phải có dòng log ONLINE cho server có người chơi", sawBusy);
            assertTrue("phải có dòng log ONLINE cho server rỗng", sawEmpty);
            assertFalse("không được log lỗi 'hết thời gian chờ' của đích offline", sawOfflineLog);
            // kết quả: không còn mục offline
            List<CheckResult> sorted = AutoDiscovery.mergeAndSort(all);
            assertEquals(2, sorted.size());
            // có người chơi trước
            assertEquals(AutoDiscovery.CATEGORY_PLAYERS, AutoDiscovery.categoryOf(sorted.get(0)));
            assertEquals(busy.port(), sorted.get(0).port);
            assertEquals(2, sorted.get(0).playersOnline);
            assertEquals(AutoDiscovery.SOURCE_EXTRA, sorted.get(0).source);
            // hoạt động nhưng rỗng
            assertEquals(AutoDiscovery.CATEGORY_ACTIVE, AutoDiscovery.categoryOf(sorted.get(1)));
            assertEquals(empty.port(), sorted.get(1).port);
        } finally {
            busy.close();
            empty.close();
        }
    }

    @Test
    public void runRespectsCancelFlag() throws Exception {
        AutoDiscovery.Options o = new AutoDiscovery.Options();
        o.scanLanWorlds = false;
        o.scanLocalhost = false;
        o.scanLocalNetwork = false;
        o.extraHosts = new ArrayList<String>(Arrays.asList("127.0.0.1:25565"));
        AtomicBoolean cancel = new AtomicBoolean(true);
        List<CheckResult> all = AutoDiscovery.run(o, cancel, null);
        assertEquals(0, all.size());
    }

    @Test
    public void runWithAllSourcesDisabledReturnsEmpty() {
        AutoDiscovery.Options o = new AutoDiscovery.Options();
        o.scanLanWorlds = false;
        o.scanLocalhost = false;
        o.scanLocalNetwork = false;
        List<CheckResult> all = AutoDiscovery.run(o, new AtomicBoolean(false), null);
        assertNotNull(all);
        assertEquals(0, all.size());
    }

    // ---------------- đổi cổng / đảo IP ngẫu nhiên ----------------

    @Test
    public void randomPortsReturnsDistinctPortsInRangeExcludingGiven() {
        Random rng = new Random(42);
        List<Integer> exclude = new ArrayList<Integer>();
        exclude.add(Integer.valueOf(25565));
        for (int trial = 0; trial < 20; trial++) {
            List<Integer> ports = AutoDiscovery.randomPorts(rng, 8, exclude);
            assertEquals(8, ports.size());
            Set<Integer> uniq = new HashSet<Integer>(ports);
            assertEquals(8, uniq.size());
            for (int i = 0; i < ports.size(); i++) {
                int p = ports.get(i).intValue();
                assertTrue(p >= AutoDiscovery.RANDOM_PORT_MIN && p <= AutoDiscovery.RANDOM_PORT_MAX);
                assertFalse(p == 25565);
            }
        }
        assertEquals(0, AutoDiscovery.randomPorts(rng, 0, null).size());
        assertEquals(0, AutoDiscovery.randomPorts(null, 5, null).size());
    }

    @Test
    public void randomPortsDoNotRepeatAcrossRounds() {
        Random rng = new Random(7);
        List<Integer> used = new ArrayList<Integer>(AutoDiscovery.toPortList(AutoDiscovery.LAN_PORTS));
        int before = used.size();
        for (int r = 0; r < 5; r++) {
            List<Integer> extra = AutoDiscovery.randomPorts(rng, 6, used);
            assertEquals(6, extra.size());
            for (int i = 0; i < extra.size(); i++) {
                assertFalse(used.contains(extra.get(i)));
            }
            used.addAll(extra);
        }
        assertEquals(before + 30, used.size());
        assertEquals(36, new HashSet<Integer>(used).size());
    }

    @Test
    public void shuffledKeepsAllHostsAndOrderCanChange() {
        List<String> hosts = new ArrayList<String>();
        for (int i = 1; i <= 30; i++) {
            hosts.add("192.168.1." + i);
        }
        Random rng = new Random(123);
        List<String> a = AutoDiscovery.shuffled(hosts, rng);
        List<String> b = AutoDiscovery.shuffled(hosts, rng);
        assertEquals(30, a.size());
        assertEquals(new HashSet<String>(hosts), new HashSet<String>(a));
        // hai lần đảo liên tiếp (khác seed) phải khác thứ tự với xác suất gần như tuyệt đối
        assertFalse(a.equals(b));
        // không làm thay đổi danh sách gốc
        assertEquals("192.168.1.1", hosts.get(0));
        assertEquals("192.168.1.30", hosts.get(29));
    }

    @Test
    public void planRoundsFirstCommonThenRandomPortsWithNewOrderEachRound() {
        List<String> hosts = new ArrayList<String>();
        for (int i = 1; i <= 50; i++) {
            hosts.add("10.0.0." + i);
        }
        List<Integer> common = AutoDiscovery.toPortList(AutoDiscovery.LAN_PORTS);
        List<AutoDiscovery.RoundPlan> plans = AutoDiscovery.planRounds(hosts, common, 2, 6, new Random(99));
        assertEquals(3, plans.size());

        // vòng 0: cổng phổ biến
        assertTrue(plans.get(0).commonPorts);
        assertEquals(common, plans.get(0).ports);
        assertEquals(50, plans.get(0).hosts.size());

        // vòng 1, 2: cổng ngẫu nhiên, không trùng cổng phổ biến, không trùng vòng trước
        for (int r = 1; r < 3; r++) {
            assertFalse(plans.get(r).commonPorts);
            assertEquals(6, plans.get(r).ports.size());
            for (int i = 0; i < plans.get(r).ports.size(); i++) {
                int p = plans.get(r).ports.get(i).intValue();
                assertFalse(common.contains(Integer.valueOf(p)));
            }
            Set<Integer> prev = new HashSet<Integer>(plans.get(r - 1).ports);
            for (int i = 0; i < plans.get(r).ports.size(); i++) {
                assertFalse(prev.contains(plans.get(r).ports.get(i)));
            }
            // thứ tự IP vẫn đủ 50 địa chỉ
            assertEquals(new HashSet<String>(hosts), new HashSet<String>(plans.get(r).hosts));
        }
        // đảo IP: các vòng liên tiếp không giữ nguyên thứ tự
        assertFalse(plans.get(0).hosts.equals(plans.get(1).hosts));
        assertFalse(plans.get(1).hosts.equals(plans.get(2).hosts));

        // extraRounds = 0 => chỉ vòng cổng phổ biến
        List<AutoDiscovery.RoundPlan> single = AutoDiscovery.planRounds(hosts, common, 0, 6, new Random(1));
        assertEquals(1, single.size());
    }

    // ---------------- log ----------------

    @Test
    public void formatFoundLogShowsPlayersAndActive() {
        CheckResult online = mk("192.168.1.7", 25565, true, 3, 42);
        online.versionName = "Paper 1.20.4";
        online.source = AutoDiscovery.SOURCE_LAN;
        String line = AutoDiscovery.formatFoundLog(4, online);
        assertTrue(line.contains("ONLINE #4"));
        assertTrue(line.contains("192.168.1.7:25565"));
        assertTrue(line.contains("CÓ NGƯỜI CHƠI 3/100"));
        assertTrue(line.contains("42ms"));
        assertTrue(line.contains("Paper 1.20.4"));
        assertTrue(line.contains("[LAN]"));

        CheckResult empty = mk("10.0.0.5", 25570, true, 0, 15);
        String line2 = AutoDiscovery.formatFoundLog(1, empty);
        assertTrue(line2.contains("HOẠT ĐỘNG 0/100"));
    }

    @Test
    public void runLogsOnlyOnlineServersAndNeverTimeoutMessages() {
        AutoDiscovery.Options o = new AutoDiscovery.Options();
        o.scanLanWorlds = false;
        o.scanLocalhost = true;
        o.scanLocalNetwork = false;
        o.localhostTimeoutMs = 200;
        o.localhostRandomPorts = 2;
        final List<String> lines = Collections.synchronizedList(new ArrayList<String>());
        List<CheckResult> all = AutoDiscovery.run(o, new AtomicBoolean(false), new AutoDiscovery.Listener() {
            public void onStage(String stage) {
            }

            public void onProgress(int done, int total) {
            }

            public void onLog(String line) {
                lines.add(line);
            }

            public void onStats(int totalChecked, int totalFound) {
            }

            public void onFound(CheckResult result) {
            }

            public void onDone(List<CheckResult> sorted, int totalChecked) {
            }
        });
        // Không có server trên 127.0.0.1 (cổng ngẫu nhiên/ phổ biến) => không có kết quả, không log lỗi
        assertEquals(0, all.size());
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            assertFalse("không được log đích offline: " + l, l.indexOf("hết thời gian") >= 0 || l.indexOf("từ chối") >= 0);
        }
    }

    // ---------------- bộ bài cổng + chế độ liên tục ----------------

    @Test
    public void shuffledPortDeckCoversAllPortsOnce() {
        List<Integer> deck = AutoDiscovery.shuffledPortDeck(new Random(5));
        int expected = AutoDiscovery.RANDOM_PORT_MAX - AutoDiscovery.RANDOM_PORT_MIN + 1;
        assertEquals(expected, deck.size());
        Set<Integer> uniq = new HashSet<Integer>(deck);
        assertEquals(expected, uniq.size());
        // cổng đầu và cuối đều nằm trong dải
        assertTrue(deck.get(0) >= AutoDiscovery.RANDOM_PORT_MIN && deck.get(0) <= AutoDiscovery.RANDOM_PORT_MAX);
        assertTrue(deck.contains(Integer.valueOf(AutoDiscovery.RANDOM_PORT_MIN)));
        assertTrue(deck.contains(Integer.valueOf(AutoDiscovery.RANDOM_PORT_MAX)));
    }

    @Test
    public void drawPortsPullsWithoutRepeatingAndSkipsReserved() {
        Random rng = new Random(11);
        List<Integer> deck = AutoDiscovery.shuffledPortDeck(rng);
        List<Integer> reserved = AutoDiscovery.toPortList(AutoDiscovery.LAN_PORTS);
        Set<Integer> drawn = new HashSet<Integer>();
        int rounds = 50;
        int perRound = 6;
        for (int r = 0; r < rounds; r++) {
            List<Integer> ports = AutoDiscovery.drawPorts(deck, perRound, reserved);
            assertEquals(perRound, ports.size());
            for (int i = 0; i < ports.size(); i++) {
                int p = ports.get(i).intValue();
                assertFalse("không trùng cổng phổ biến", reserved.contains(Integer.valueOf(p)));
                assertTrue("không lặp lại giữa các vòng: " + p, drawn.add(Integer.valueOf(p)));
            }
        }
        assertEquals(rounds * perRound, drawn.size());
        assertEquals(AutoDiscovery.RANDOM_PORT_MAX - AutoDiscovery.RANDOM_PORT_MIN + 1, deck.size() + rounds * perRound);
    }

    @Test
    public void continuousModeScansWithoutLimitUntilCancelled() throws Exception {
        // Tất định: tính trước cổng sẽ được rút ở vòng 2 (bộ bài xáo bằng seed 12345 —
        // rng chưa bị dùng trước runLanContinuous nên chuỗi rút giống hệt) rồi bind
        // server giả lập vào đúng cổng đó để vòng quét liên tục chắc chắn tìm thấy.
        Random probeRng = new Random(12345L);
        List<Integer> probeDeck = AutoDiscovery.shuffledPortDeck(probeRng);
        int targetPort = AutoDiscovery.drawPorts(probeDeck, 1,
                AutoDiscovery.toPortList(AutoDiscovery.LAN_PORTS)).get(0).intValue();
        TestSupport.FakeMcServer srv = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true, targetPort);
        try {
            final int port = srv.port();
            AutoDiscovery.Options o = new AutoDiscovery.Options();
            o.scanLanWorlds = false;
            o.scanLocalhost = false;
            o.scanLocalNetwork = true;          // bật quét LAN
            o.continuous = true;                // chế độ liên tục không giới hạn
            o.threads = 4;
            o.localTimeoutMs = 300;
            o.lanRandomPorts = 1;
            o.relistenEveryRounds = 0;
            o.randomSeed = 12345L;
            o.lanPrefixesOverride = new ArrayList<String>(Arrays.asList("10.9.9"));
            o.lanHostsOverride = new ArrayList<String>(Arrays.asList("127.0.0.1"));

            final AtomicBoolean cancel = new AtomicBoolean(false);
            final AtomicInteger onFoundCount = new AtomicInteger(0);
            final AtomicInteger stages = new AtomicInteger(0);
            final AtomicBoolean done = new AtomicBoolean(false);
            final List<String> logs = Collections.synchronizedList(new ArrayList<String>());

            Thread worker = new Thread(new Runnable() {
                public void run() {
                    AutoDiscovery.run(o, cancel, new AutoDiscovery.Listener() {
                        public void onStage(String stage) {
                            stages.incrementAndGet();
                        }

                        public void onProgress(int done, int total) {
                        }

                        public void onLog(String line) {
                            logs.add(line);
                        }

                        public void onStats(int totalChecked, int totalFound) {
                        }

                        public void onFound(CheckResult result) {
                            onFoundCount.incrementAndGet();
                        }

                        public void onDone(List<CheckResult> sorted, int totalChecked) {
                            done.set(true);
                        }
                    });
                }
            });
            worker.setDaemon(true);
            worker.start();

            // Vòng 1: cổng phổ biến 25565–25570; vòng 2 rút đúng targetPort → tìm thấy server giả lập
            long deadline = System.currentTimeMillis() + 8000;
            while (onFoundCount.get() == 0 && System.currentTimeMillis() < deadline) {
                Thread.sleep(50);
            }
            // chạy thêm vài vòng nữa (mỗi vòng rút 1 cổng ngẫu nhiên mới) rồi mới hủy
            long deadline2 = System.currentTimeMillis() + 4000;
            while (stages.get() < 4 && System.currentTimeMillis() < deadline2) {
                Thread.sleep(50);
            }
            // không tự kết thúc khi chưa hủy
            assertFalse("chế độ liên tục không được tự dừng", done.get());
            cancel.set(true);
            worker.join(9000);
            assertTrue("phải kết thúc khi bị hủy", done.get());
            assertTrue("phải tìm thấy server giả lập ở ít nhất 1 vòng", onFoundCount.get() >= 1);
            assertTrue("phải chạy nhiều vòng liên tục: " + stages.get(), stages.get() >= 4);
            boolean roundLog = false;
            for (int i = 0; i < logs.size(); i++) {
                if (logs.get(i).startsWith("↳ vòng ")) {
                    roundLog = true;
                }
            }
            assertTrue("phải có log tổng kết vòng", roundLog);
        } finally {
            srv.close();
        }
    }
}
