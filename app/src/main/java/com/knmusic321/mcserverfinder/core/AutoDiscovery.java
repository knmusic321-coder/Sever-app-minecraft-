package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dò tìm server Minecraft Java tự động, không cần người dùng nhập địa chỉ IP.
 *
 * Các nguồn dò tìm (không dùng danh sách server cố định nào):
 *  1. Thế giới "Open to LAN" qua multicast 224.0.2.60:4445.
 *  2. Máy này (127.0.0.1): cổng phổ biến + cổng ngẫu nhiên.
 *  3. Mạng LAN hiện tại (/24 của từng interface): quét NHIỀU VÒNG — mỗi vòng tự động
 *     đổi bộ cổng (vòng đầu: cổng phổ biến; vòng sau: cổng ngẫu nhiên trong 1024–65534)
 *     và đảo thứ tự danh sách IP.
 *  4. Danh sách địa chỉ bổ sung (extraHosts) — dùng cho kiểm thử hoặc tùy chỉnh.
 *
 * Trong lúc quét, {@link Listener#onLog(String)} nhận một dòng log cho từng đích
 * (host:port) vừa kiểm tra để xem tiến độ và các IP server.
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

    /** Cổng Minecraft phổ biến để quét trong mạng LAN (vòng 1). */
    public static final int[] LAN_PORTS = new int[] {25565, 25566, 25567, 25568, 25569, 25570};

    /** Các cổng phổ biến kiểm tra trên chính máy (localhost). */
    public static final int[] LOCALHOST_PORTS = new int[] {
            25565, 25566, 25567, 25568, 25569, 25570, 25571, 25572, 25573, 25574, 25575};

    /** Dải cổng ngẫu nhiên tối thiểu / tối đa (Minecraft LAN mở cổng ngẫu nhiên trong dải này). */
    public static final int RANDOM_PORT_MIN = 1024;
    public static final int RANDOM_PORT_MAX = 65534;

    public static final String SOURCE_LAN = "LAN";
    public static final String SOURCE_LAN_WORLD = "Open to LAN";
    public static final String SOURCE_LOCALHOST = "Máy này";
    public static final String SOURCE_EXTRA = "Tùy chỉnh";

    public interface Listener {
        /** Đang ở giai đoạn nào (mô tả tiếng Việt). */
        void onStage(String stage);

        /** Tiến độ trong giai đoạn hiện tại. */
        void onProgress(int done, int total);

        /** Một dòng log cho từng đích vừa kiểm tra / sự kiện (tiếng Việt). */
        void onLog(String line);

        /** Phát hiện một server ONLINE (streaming ngay khi tìm thấy). */
        void onFound(CheckResult result);

        /** Kết thúc: danh sách đầy đủ (cả offline), đã gộp trùng và sắp xếp. */
        void onDone(List<CheckResult> sorted, int totalChecked);
    }

    public static final class Options {
        public boolean scanLanWorlds = true;
        public boolean scanLocalhost = true;
        public boolean scanLocalNetwork = true;
        public List<String> extraHosts = new ArrayList<String>();
        public int lanListenMs = 4000;
        public int localTimeoutMs = 250;
        public int localhostTimeoutMs = 400;
        public int extraTimeoutMs = 2000;
        public int threads = 96;
        /** Số vòng quét thêm trên mạng LAN với cổng ngẫu nhiên (mỗi vòng đổi cổng + đảo IP). */
        public int lanRandomRounds = 1;
        /** Số cổng ngẫu nhiên mỗi host trong mỗi vòng quét thêm. */
        public int lanRandomPorts = 6;
        /** Số cổng ngẫu nhiên kiểm tra thêm trên 127.0.0.1. */
        public int localhostRandomPorts = 8;
        /** Hạt giống sinh cổng/đảo IP; 0 = tự sinh theo thời gian mỗi lần quét. */
        public long randomSeed = 0L;
    }

    /** Kế hoạch một vòng quét LAN: danh sách IP (đã đảo thứ tự) và bộ cổng của vòng đó. */
    public static final class RoundPlan {
        public final List<String> hosts;
        public final List<Integer> ports;
        public final boolean commonPorts;

        public RoundPlan(List<String> hosts, List<Integer> ports, boolean commonPorts) {
            this.hosts = hosts;
            this.ports = ports;
            this.commonPorts = commonPorts;
        }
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

    /** Đổi mảng cổng cố định thành danh sách. */
    public static List<Integer> toPortList(int[] ports) {
        List<Integer> out = new ArrayList<Integer>(ports.length);
        for (int i = 0; i < ports.length; i++) {
            out.add(Integer.valueOf(ports[i]));
        }
        return out;
    }

    /**
     * Sinh {@code count} cổng ngẫu nhiên (không trùng nhau) trong dải
     * {@link #RANDOM_PORT_MIN}–{@link #RANDOM_PORT_MAX}, bỏ qua các cổng trong {@code exclude}.
     */
    public static List<Integer> randomPorts(Random rng, int count, Collection<Integer> exclude) {
        List<Integer> out = new ArrayList<Integer>();
        if (count <= 0 || rng == null) {
            return out;
        }
        LinkedHashSet<Integer> set = new LinkedHashSet<Integer>();
        int guard = 0;
        int span = RANDOM_PORT_MAX - RANDOM_PORT_MIN + 1;
        while (set.size() < count && guard < count * 50) {
            guard++;
            int p = RANDOM_PORT_MIN + rng.nextInt(span);
            if (exclude != null && exclude.contains(Integer.valueOf(p))) {
                continue;
            }
            set.add(Integer.valueOf(p));
        }
        out.addAll(set);
        return out;
    }

    /** Bản sao danh sách đã được đảo thứ tự ngẫu nhiên. */
    public static List<String> shuffled(List<String> hosts, Random rng) {
        List<String> copy = new ArrayList<String>(hosts == null ? new ArrayList<String>() : hosts);
        if (rng != null) {
            Collections.shuffle(copy, rng);
        }
        return copy;
    }

    /**
     * Lập kế hoạch các vòng quét LAN:
     *  - Vòng 0: cổng phổ biến ({@code commonPorts}), thứ tự IP đảo ngẫu nhiên.
     *  - Mỗi vòng sau: một bộ cổng ngẫu nhiên mới ({@code randomPortsPerHost} cổng, khác vòng trước
     *    và khác cổng phổ biến) + thứ tự IP đảo lại.
     */
    public static List<RoundPlan> planRounds(List<String> hosts, List<Integer> commonPorts,
                                             int extraRounds, int randomPortsPerHost, Random rng) {
        List<RoundPlan> out = new ArrayList<RoundPlan>();
        List<String> base = hosts == null ? new ArrayList<String>() : hosts;
        List<Integer> common = commonPorts == null ? new ArrayList<Integer>() : new ArrayList<Integer>(commonPorts);
        out.add(new RoundPlan(shuffled(base, rng), new ArrayList<Integer>(common), true));

        List<Integer> used = new ArrayList<Integer>(common);
        for (int r = 0; r < extraRounds && randomPortsPerHost > 0; r++) {
            List<Integer> ports = randomPorts(rng, randomPortsPerHost, used);
            used.addAll(ports);
            out.add(new RoundPlan(shuffled(base, rng), ports, false));
        }
        return out;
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

    /** Một dòng log cho kết quả kiểm tra một đích (host:port). */
    public static String formatProbeLog(int done, int total, CheckResult r) {
        StringBuilder sb = new StringBuilder();
        sb.append('[').append(done).append('/').append(total).append("] ");
        sb.append(r.host).append(':').append(r.port).append("  ");
        if (r.online) {
            sb.append("✔ ONLINE");
            sb.append(" · ").append(r.playersOnline).append('/').append(r.playersMax).append(" người chơi");
            sb.append(" · ").append(r.latencyMs).append("ms");
            if (r.versionName != null && r.versionName.length() > 0) {
                sb.append(" · ").append(r.versionName);
            }
        } else {
            sb.append("✘ ").append(shortReason(r));
        }
        return sb.toString();
    }

    /** Rút gọn mô tả lỗi của kết quả thành một cụm ngắn để đưa vào log. */
    public static String shortReason(CheckResult r) {
        String e = r == null || r.error == null ? "" : r.error;
        if (e.length() == 0) {
            return "không phản hồi";
        }
        if (e.indexOf("từ chối") >= 0) {
            return "kết nối bị từ chối";
        }
        if (e.indexOf("thời gian") >= 0) {
            return "hết thời gian chờ";
        }
        if (e.indexOf("đóng") >= 0) {
            return "kết nối bị đóng";
        }
        if (e.indexOf("Không phân giải") >= 0) {
            return "không phân giải được tên miền";
        }
        if (e.indexOf("Không có tuyến") >= 0) {
            return "không có tuyến tới IP";
        }
        return e.length() > 48 ? e.substring(0, 47) + "…" : e;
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
        final Random rng = new Random(opts.randomSeed != 0L
                ? opts.randomSeed : (System.nanoTime() ^ System.currentTimeMillis()));
        final int stageCount = 4;

        // 1. Thế giới Open to LAN (multicast)
        if (opts.scanLanWorlds && !cancel.get()) {
            stage(listener, "1/" + stageCount + " · Nghe thế giới Open to LAN (multicast 224.0.2.60:4445) trong "
                    + (opts.lanListenMs / 1000) + " giây...");
            List<LanWorldListener.LanWorld> worlds = LanWorldListener.listen(opts.lanListenMs, 500);
            if (worlds.isEmpty()) {
                log(listener, "  (không nghe được thông báo Open to LAN nào trong "
                        + (opts.lanListenMs / 1000) + " giây)");
            }
            for (int i = 0; i < worlds.size(); i++) {
                if (cancel.get()) {
                    break;
                }
                LanWorldListener.LanWorld w = worlds.get(i);
                log(listener, "  ↳ Thế giới LAN \"" + w.motd + "\" tại " + w.sourceIp + ":" + w.port);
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
                log(listener, formatProbeLog(i + 1, worlds.size(), r));
                add(found, r, listener);
            }
        }

        // 2. Máy này (localhost): cổng phổ biến + cổng ngẫu nhiên
        if (opts.scanLocalhost && !cancel.get()) {
            List<Integer> ports = toPortList(LOCALHOST_PORTS);
            List<Integer> randomLocal = randomPorts(rng, opts.localhostRandomPorts, ports);
            ports.addAll(randomLocal);
            StringBuilder desc = new StringBuilder();
            for (int i = 0; i < randomLocal.size(); i++) {
                if (i > 0) {
                    desc.append(", ");
                }
                desc.append(randomLocal.get(i));
            }
            stage(listener, "2/" + stageCount + " · Kiểm tra máy này (127.0.0.1) trên " + ports.size()
                    + " cổng (cổng phổ biến 25565–25575" + (randomLocal.isEmpty() ? "" : " + cổng ngẫu nhiên: " + desc) + ")");
            List<String> hosts = new ArrayList<String>(1);
            hosts.add("127.0.0.1");
            scanOnePass(hosts, ports, 16, opts.localhostTimeoutMs, cancel, listener, found, SOURCE_LOCALHOST);
            checked.addAndGet(ports.size());
        }

        // 3. Mạng LAN hiện tại: nhiều vòng, mỗi vòng đổi cổng + đảo thứ tự IP
        if (opts.scanLocalNetwork && !cancel.get()) {
            List<NetInfo.LocalNetwork> nets = NetInfo.localNetworks();
            if (nets.isEmpty()) {
                stage(listener, "3/" + stageCount + " · Không phát hiện mạng Wi-Fi/LAN — bỏ qua quét LAN.");
                log(listener, "  (không có interface IPv4 cục bộ nào đang bật)");
            } else {
                int maxNets = Math.min(nets.size(), 2);
                for (int ni = 0; ni < maxNets && !cancel.get(); ni++) {
                    NetInfo.LocalNetwork net = nets.get(ni);
                    List<String> hosts = NetInfo.hostsIn24(net.prefix24);
                    List<Integer> common = toPortList(LAN_PORTS);
                    List<RoundPlan> plans = planRounds(hosts, common, opts.lanRandomRounds, opts.lanRandomPorts, rng);
                    for (int ri = 0; ri < plans.size() && !cancel.get(); ri++) {
                        RoundPlan plan = plans.get(ri);
                        String desc = plan.commonPorts
                                ? "vòng " + (ri + 1) + "/" + plans.size() + ": cổng phổ biến "
                                + describePorts(plan.ports)
                                : "vòng " + (ri + 1) + "/" + plans.size() + ": đổi " + plan.ports.size()
                                + " cổng ngẫu nhiên (" + describePorts(plan.ports) + ") + đảo thứ tự IP";
                        stage(listener, "3/" + stageCount + " · Quét mạng LAN " + net.cidr24() + " (" + net.ip + ") — "
                                + desc + " — " + plan.hosts.size() + " IP × " + plan.ports.size() + " cổng");
                        scanOnePass(plan.hosts, plan.ports, opts.threads, opts.localTimeoutMs, cancel, listener, found, SOURCE_LAN);
                        checked.addAndGet(plan.hosts.size() * plan.ports.size());
                    }
                }
            }
        }

        // 4. Địa chỉ bổ sung
        if (opts.extraHosts != null && !opts.extraHosts.isEmpty() && !cancel.get()) {
            final List<HostPort> targets = new ArrayList<HostPort>();
            for (int i = 0; i < opts.extraHosts.size(); i++) {
                HostPort hp = HostPort.parse(opts.extraHosts.get(i));
                if (hp != null) {
                    targets.add(hp);
                }
            }
            final int total = targets.size();
            stage(listener, "4/" + stageCount + " · Kiểm tra " + total + " địa chỉ bổ sung...");
            final AtomicInteger doneExtra = new AtomicInteger(0);
            ExecutorService pool = newFixedPool(Math.max(1, Math.min(8, total)), "discover-extra");
            try {
                for (int i = 0; i < total; i++) {
                    final HostPort hp = targets.get(i);
                    pool.execute(new Runnable() {
                        public void run() {
                            CheckResult r;
                            if (cancel.get()) {
                                r = new CheckResult();
                                r.host = hp.host;
                                r.port = hp.explicitPort > 0 ? hp.explicitPort : McProtocol.DEFAULT_PORT;
                                r.error = "Đã hủy";
                            } else {
                                r = ServerPinger.ping(hp.host, hp.explicitPort, opts.extraTimeoutMs, null);
                            }
                            r.source = SOURCE_EXTRA;
                            log(listener, formatProbeLog(doneExtra.incrementAndGet(), total, r));
                            add(found, r, listener);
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

    /** Quét một lượt (hosts × ports) và chuyển log từng đích + kết quả tìm thấy ra listener. */
    private static void scanOnePass(List<String> hosts, List<Integer> ports, int threads, int timeoutMs,
                                    final AtomicBoolean cancel, final Listener listener,
                                    final List<CheckResult> found, final String source) {
        SubnetScanner.scan(hosts, ports, threads, timeoutMs, cancel, new SubnetScanner.Callback() {
            public void onProgress(int done, int total, int foundCount) {
                progress(listener, done, total);
            }

            public void onFound(CheckResult r) {
                r.source = source;
                add(found, r, listener);
            }
        }, new SubnetScanner.ProbeListener() {
            public void onProbe(String host, int port, CheckResult result, int done, int total) {
                log(listener, formatProbeLog(done, total, result));
            }
        });
    }

    private static String describePorts(List<Integer> ports) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ports.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(ports.get(i));
        }
        return sb.toString();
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

    private static void log(Listener l, String line) {
        if (l != null) {
            try {
                l.onLog(line);
            } catch (Throwable ignored) {
            }
        }
    }
}
