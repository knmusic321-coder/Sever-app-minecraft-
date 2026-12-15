package com.knmusic321.mcserverfinder.core;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
    public void runFindsExtraHostsAndClassifiesThem() throws Exception {
        TestSupport.FakeMcServer busy = new TestSupport.FakeMcServer(TestSupport.sampleStatusJson(), true);
        TestSupport.FakeMcServer empty = new TestSupport.FakeMcServer(
                "{\"version\":{\"name\":\"Paper\",\"protocol\":765},\"players\":{\"max\":20,\"online\":0},\"description\":\"Empty\"}", true);
        try {
            AutoDiscovery.Options o = new AutoDiscovery.Options();
            o.scanLanWorlds = false;
            o.scanLocalhost = false;
            o.scanLocalNetwork = false;
            o.scanPopular = false;
            o.extraHosts = new ArrayList<String>(Arrays.asList(
                    "127.0.0.1:" + busy.port(),
                    "127.0.0.1:" + empty.port(),
                    "127.0.0.1:" + TestSupport.unusedPort()));
            o.popularTimeoutMs = 1200;

            final AtomicInteger foundCb = new AtomicInteger(0);
            final AtomicInteger stages = new AtomicInteger(0);
            final AtomicBoolean doneCb = new AtomicBoolean(false);
            List<CheckResult> all = AutoDiscovery.run(o, new AtomicBoolean(false), new AutoDiscovery.Listener() {
                public void onStage(String stage) {
                    stages.incrementAndGet();
                }

                public void onProgress(int done, int total) {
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
            assertEquals(2, foundCb.get());
            List<CheckResult> sorted = AutoDiscovery.mergeAndSort(all);
            assertEquals(3, sorted.size());
            // có người chơi trước
            assertEquals(AutoDiscovery.CATEGORY_PLAYERS, AutoDiscovery.categoryOf(sorted.get(0)));
            assertEquals(busy.port(), sorted.get(0).port);
            assertEquals(2, sorted.get(0).playersOnline);
            assertEquals(AutoDiscovery.SOURCE_EXTRA, sorted.get(0).source);
            // hoạt động nhưng rỗng
            assertEquals(AutoDiscovery.CATEGORY_ACTIVE, AutoDiscovery.categoryOf(sorted.get(1)));
            assertEquals(empty.port(), sorted.get(1).port);
            // offline cuối cùng
            assertEquals(AutoDiscovery.CATEGORY_OFFLINE, AutoDiscovery.categoryOf(sorted.get(2)));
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
        o.scanPopular = false;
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
        o.scanPopular = false;
        List<CheckResult> all = AutoDiscovery.run(o, new AtomicBoolean(false), null);
        assertNotNull(all);
        assertEquals(0, all.size());
    }

    // ---------------- PopularServers ----------------

    @Test
    public void popularServersListIsValidAndNonEmpty() {
        assertTrue(PopularServers.count() >= 5);
        for (int i = 0; i < PopularServers.HOSTS.length; i++) {
            assertTrue("invalid: " + PopularServers.HOSTS[i], PopularServers.isValidEntry(PopularServers.HOSTS[i]));
        }
    }
}
