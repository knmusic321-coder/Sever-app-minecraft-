package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dò tìm server Minecraft Java tự động, không cần người dùng nhập địa chỉ IP.
 *
 * Các nguồn dò tìm:
 *  1. Thế giới "Open to LAN" qua multicast 224.0.2.60:4445.
 *  2. Máy này (127.0.0.1) trên các cổng Minecraft phổ biến.
 *  3. Mạng LAN hiện tại (/24) trên các cổng phổ biến.
 *  4. Danh sách server công cộng nổi tiếng ({@link PopularServers}).
 *  5. Danh sách địa chỉ bổ sung (extraHosts) — dùng cho kiểm thử hoặc tùy chỉnh.
 *
 * Kết quả được gộp, loại trùng và sắp xếp theo nhóm:
 *  - {@link #CATEGORY_PLAYERS}: đang online và CÓ người chơi
 *  - {@link #CATEGORY_ACTIVE}: đang online nhưng chưa có người chơi
 *  - {@link #CATEGORY_OFFLINE}: không phản hồi
 */
public final class AutoDiscovery {

    /** Server đang hoạt động và có người chơi online. */
    public static final int CATEGORY_PLAYERS = 0;
    /** Server đang hoạt động nhưng hiện không có người chơi. */
    public static final int CATEGORY_ACTIVE = 1;
    /** Không kết nối được / không phải server Minecraft. */
    public static final int CATEGORY_OFFLINE = 2;

    /** Các cổng Minecraft phổ biến để quét trong mạng LAN. */
    public static final int[] LAN_PORTS = new int[] {25565, 25566, 25567, 25568, 25569, 25570};

    /** Các cổng kiểm tra trên chính máy (localhost). */
    public static final int[] LOCALHOST_PORTS = new int[] {
            25565, 25566, 25567, 25568, 25569, 25570, 25571, 25572, 25573, 25574, 25575};

    public static final String SOURCE_LAN = "LAN";
    public static final String SOURCE_LAN_WORLD = "Open to LAN";
    public static final String SOURCE_LOCALHOST = "Máy này";
    public static final String SOURCE_POPULAR = "Công cộng";
    public static final String SOURCE_EXTRA = "Tùy chỉnh";

    public interface Listener {
        /** Đang ở giai đoạn nào (mô tả tiếng Việt). */
        void onStage(String stage);

        /** Tiến độ trong giai đoạn hiện tại. */
        void onProgress(int done, int total);

        /** Phát hiện một server ONLINE (streaming ngay khi tìm thấy). */
        void onFound(CheckResult result);

        /** Kết thúc: danh sách đầy đủ (cả offline), đã gộp trùng và sắp xếp. */
        void onDone(List<CheckResult> sorted, int totalChecked);
    }

    public static final class Options {
        public boolean scanLanWorlds = true;
        public boolean scanLocalhost = true;
        public boolean scanLocalNetwork = true;
        public boolean scanPopular = true;
        public List<String> extraHosts = new ArrayList<String>();
        public int lanListenMs = 4000;
        public int localTimeoutMs = 300;
        public int localhostTimeoutMs = 400;
        public int popularTimeoutMs = 3500;
        public int threads = 64;
    }

    private AutoDiscovery() {
    }

    /** Phân loại một kết quả theo nhóm hiển thị. */
    public static int categoryOf(CheckResult r) {
        if (r == null || !r.online) {
            return CATEGORY_OFFLINE;
        }
        return r.playersOnline > 0 ? CATEGORY_PLAYERS : CATEGORY_ACTIVE;
    }

    /** Khóa gộp trùng: host (không phân biệt hoa thường) + cổng. */
    public static String keyOf(CheckResult r) {
        String host = r.host == null ? "" : r.host.toLowerCase(Locale.ROOT);
        return host + ":" + r.port;
    }

    /** Gộp các kết quả trùng host:port và sắp xếp: có người chơi → hoạt động → offline. */
    public static List<CheckResult> mergeAndSort(List<CheckResult> input) {
        Map<String, CheckResult> best = new LinkedHashMap<String, CheckResult>();
        if (input != null) {
            for (int i = 0; i < input.size(); i++) {
                CheckResult r = input.get(i);
                if (r == null) {
                    continue;
                }
                String k = keyOf(r);
                CheckResult cur = best.get(k);
                if (cur == null || isBetter(r, cur)) {
                    best.put(k, r);
                }
            }
        }
        List<CheckResult> out = new ArrayList<CheckResult>(best.values());
        Collections.sort(out, new Comparator<CheckResult>() {
            public int compare(CheckResult a, CheckResult b) {
                int ca = categoryOf(a);
                int cb = categoryOf(b);
                if (ca != cb) {
                    return ca < cb ? -1 : 1;
                }
                if (ca == CATEGORY_PLAYERS && a.playersOnline != b.playersOnline) {
                    return a.playersOnline > b.playersOnline ? -1 : 1;
                }
                if (ca != CATEGORY_OFFLINE && a.latencyMs != b.latencyMs) {
                    return a.latencyMs < b.latencyMs ? -1 : 1;
                }
                return keyOf(a).compareTo(keyOf(b));
            }
        });
        return out;
    }

    private static boolean isBetter(CheckResult cand, CheckResult cur) {
        int cc = categoryOf(cand);
        int cu = categoryOf(cur);
        if (cc != cu) {
            return cc < cu;
        }
        if (cc == CATEGORY_PLAYERS && cand.playersOnline != cur.playersOnline) {
            return cand.playersOnline > cur.playersOnline;
        }
        if (cc != CATEGORY_OFFLINE && cand.latencyMs != cur.latencyMs) {
            return cand.latencyMs < cur.latencyMs;
        }
        return false;
    }

    /**
     * Chạy toàn bộ quy trình dò tìm tự động. Hàm chặn cho đến khi xong (gọi từ luồng nền).
     *
     * @return danh sách kết quả đầy đủ đã sắp xếp (có người chơi trước, offline cuối)
     */
    public static List<CheckResult> run(final Options o, final AtomicBoolean cancelled, final Listener listener) {
        final Options opts = o == null ? new Options() : o;
        final AtomicBoolean cancel = cancelled == null ? new AtomicBoolean(false) : cancelled;
        final List<CheckResult> found = Collections.synchronizedList(new ArrayList<CheckResult>());
        final AtomicInteger checked = new AtomicInteger(0);

        // 1. Thế giới Open to LAN (multicast)
        if (opts.scanLanWorlds && !cancel.get()) {
            stage(listener, "Đang nghe thế giới Open to LAN (multicast 224.0.2.60:4445)...");
            List<LanWorldListener.LanWorld> worlds = LanWorldListener.listen(opts.lanListenMs, 500);
            for (int i = 0; i < worlds.size(); i++) {
                if (cancel.get()) {
                    break;
                }
                LanWorldListener.LanWorld w = worlds.get(i);
                checked.incrementAndGet();
                CheckResult r = ServerPinger.ping(w.sourceIp, w.port, Math.max(800, opts.localTimeoutMs * 3), null);
                if (!r.online) {
                    // Thế giới LAN vẫn hiển thị dù ping thất bại (một số thế giới chặn ping)
                    r.host = w.sourceIp;
                    r.port = w.port;
                    r.online = true;
                    r.error = "";
                }
                if (r.motdLegacy == null || r.motdLegacy.length() == 0) {
                    r.motdLegacy = w.motd;
                }
                r.source = SOURCE_LAN_WORLD;
                add(found, r, listener);
            }
        }

        // 2. Máy này (localhost)
        if (opts.scanLocalhost && !cancel.get()) {
            stage(listener, "Đang kiểm tra server trên máy này (127.0.0.1)...");
            List<String> hosts = new ArrayList<String>(1);
            hosts.add("127.0.0.1");
            List<Integer> ports = new ArrayList<Integer>();
            for (int i = 0; i < LOCALHOST_PORTS.length; i++) {
                ports.add(Integer.valueOf(LOCALHOST_PORTS[i]));
            }
            final int base = checked.get();
            SubnetScanner.scan(hosts, ports, 16, opts.localhostTimeoutMs, cancel, new SubnetScanner.Callback() {
                public void onProgress(int done, int total, int foundCount) {
                    progress(listener, done, total);
                }

                public void onFound(CheckResult r) {
                    r.source = SOURCE_LOCALHOST;
                    add(found, r, listener);
                }
            });
            checked.addAndGet(ports.size());
        }

        // 3. Mạng LAN hiện tại
        if (opts.scanLocalNetwork && !cancel.get()) {
            List<NetInfo.LocalNetwork> nets = NetInfo.localNetworks();
            if (nets.isEmpty()) {
                stage(listener, "Không phát hiện mạng Wi-Fi/LAN — bỏ qua quét LAN.");
            } else {
                NetInfo.LocalNetwork net = nets.get(0);
                stage(listener, "Đang quét mạng LAN " + net.cidr24() + " trên " + LAN_PORTS.length + " cổng phổ biến...");
                List<String> hosts = NetInfo.hostsIn24(net.prefix24);
                List<Integer> ports = new ArrayList<Integer>();
                for (int i = 0; i < LAN_PORTS.length; i++) {
                    ports.add(Integer.valueOf(LAN_PORTS[i]));
                }
                SubnetScanner.scan(hosts, ports, opts.threads, opts.localTimeoutMs, cancel, new SubnetScanner.Callback() {
                    public void onProgress(int done, int total, int foundCount) {
                        progress(listener, done, total);
                    }

                    public void onFound(CheckResult r) {
                        r.source = SOURCE_LAN;
                        add(found, r, listener);
                    }
                });
                checked.addAndGet(hosts.size() * ports.size());
            }
        }

        // 4. Server công cộng nổi tiếng
        if (opts.scanPopular && !cancel.get()) {
            stage(listener, "Đang kiểm tra " + PopularServers.HOSTS.length + " server công cộng nổi tiếng...");
            final int base = checked.get();
            final int total = PopularServers.HOSTS.length;
            final AtomicInteger donePop = new AtomicInteger(0);
            pingHosts(PopularServers.HOSTS, opts.popularTimeoutMs, 8, cancel, new HostResult() {
                public void onResult(CheckResult r) {
                    r.source = SOURCE_POPULAR;
                    add(found, r, listener);
                    progress(listener, donePop.incrementAndGet(), total);
                }
            });
            checked.addAndGet(total);
        }

        // 5. Địa chỉ bổ sung
        if (!opts.extraHosts.isEmpty() && !cancel.get()) {
            stage(listener, "Đang kiểm tra " + opts.extraHosts.size() + " địa chỉ bổ sung...");
            final List<HostPort> targets = new ArrayList<HostPort>();
            for (int i = 0; i < opts.extraHosts.size(); i++) {
                HostPort hp = HostPort.parse(opts.extraHosts.get(i));
                if (hp != null) {
                    targets.add(hp);
                }
            }
            final int total = targets.size();
            final AtomicInteger doneExtra = new AtomicInteger(0);
            int nThreads = Math.max(1, Math.min(8, total));
            ExecutorService pool = newFixedPool(nThreads, "discover-extra");
            try {
                for (int i = 0; i < total; i++) {
                    final HostPort hp = targets.get(i);
                    pool.execute(new Runnable() {
                        public void run() {
                            if (cancel.get()) {
                                return;
                            }
                            CheckResult r = ServerPinger.ping(hp.host, hp.explicitPort, opts.popularTimeoutMs, null);
                            // Địa chỉ không có cổng: nếu ping được thì giữ cổng thực tế (25565/SRV)
                            r.source = SOURCE_EXTRA;
                            add(found, r, listener);
                            progress(listener, doneExtra.incrementAndGet(), total);
                        }
                    });
                }
            } finally {
                pool.shutdown();
                try {
                    pool.awaitTermination(60, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                pool.shutdownNow();
            }
            checked.addAndGet(total);
        }

        List<CheckResult> sorted = mergeAndSort(found);
        if (listener != null) {
            try {
                listener.onDone(sorted, checked.get());
            } catch (Throwable ignored) {
            }
        }
        return sorted;
    }

    /** Gọi lại cho từng kết quả khi ping một danh sách host (dùng nội bộ). */
    private interface HostResult {
        void onResult(CheckResult r);
    }

    private static void pingHosts(String[] hosts, final int timeoutMs, int threads, final AtomicBoolean cancel,
                                  final HostResult cb) {
        if (hosts == null || hosts.length == 0) {
            return;
        }
        ExecutorService pool = newFixedPool(Math.max(1, Math.min(threads, hosts.length)), "discover-pop");
        try {
            for (int i = 0; i < hosts.length; i++) {
                final String entry = hosts[i];
                pool.execute(new Runnable() {
                    public void run() {
                        HostPort hp = HostPort.parse(entry);
                        if (hp == null) {
                            CheckResult bad = new CheckResult();
                            bad.host = entry;
                            bad.port = McProtocol.DEFAULT_PORT;
                            bad.online = false;
                            bad.error = "Địa chỉ không hợp lệ";
                            cb.onResult(bad);
                            return;
                        }
                        if (cancel.get()) {
                            CheckResult c = new CheckResult();
                            c.host = hp.host;
                            c.port = hp.explicitPort > 0 ? hp.explicitPort : McProtocol.DEFAULT_PORT;
                            c.online = false;
                            c.error = "Đã hủy";
                            cb.onResult(c);
                            return;
                        }
                        CheckResult r = ServerPinger.ping(hp.host, hp.explicitPort, timeoutMs, null);
                        cb.onResult(r);
                    }
                });
            }
        } finally {
            pool.shutdown();
        }
        try {
            pool.awaitTermination(90, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        pool.shutdownNow();
        // Đảm bảo mọi host đều có kết quả dù bị hủy giữa chừng
    }

    private static ExecutorService newFixedPool(int n, final String prefix) {
        final AtomicInteger count = new AtomicInteger(0);
        return Executors.newFixedThreadPool(n, new ThreadFactory() {
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, prefix + "-" + count.incrementAndGet());
                t.setDaemon(true);
                return t;
            }
        });
    }

    private static void add(List<CheckResult> found, CheckResult r, Listener listener) {
        found.add(r);
        if (r.online && listener != null) {
            try {
                listener.onFound(r);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void stage(Listener l, String msg) {
        if (l != null) {
            try {
                l.onStage(msg);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void progress(Listener l, int done, int total) {
        if (l != null) {
            try {
                l.onProgress(done, total);
            } catch (Throwable ignored) {
            }
        }
    }
}
