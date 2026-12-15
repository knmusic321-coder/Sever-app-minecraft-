package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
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
 *  3. Mạng LAN hiện tại (/24 của từng interface): quét nhiều vòng — mỗi vòng tự động
 *     đổi bộ cổng (cổng phổ biến → cổng ngẫu nhiên trong 1024–65534) và đảo thứ tự IP.
 *     Ở chế độ {@link Options#continuous} quét LIÊN TỤC không giới hạn vòng đến khi bị hủy.
 *  4. Danh sách địa chỉ bổ sung (extraHosts) — dùng cho kiểm thử hoặc tùy chỉnh.
 *
 * Cơ chế ghi nhận: mỗi đích (host:port) được ping; nếu server ONLINE thì GHI LOG ngay
 * và báo {@link Listener#onFound(CheckResult)}; nếu KHÔNG online thì BỎ QUA (không ghi log
 * "hết thời gian chờ", không đưa vào kết quả). Vì vậy kết quả trả về chỉ gồm server online.
 *
 * Kết quả được gộp, loại trùng và sắp xếp theo nhóm:
 *  - {@link #CATEGORY_PLAYERS}: đang online và CÓ người chơi
 *  - {@link #CATEGORY_ACTIVE}: đang online nhưng chưa có người chơi
 */
public final class AutoDiscovery {

    /** Server đang hoạt động và có người chơi online. */
    public static final int CATEGORY_PLAYERS = 0;
    /** Server đang hoạt động nhưng hiện không có người chơi. */
    public static final int CATEGORY_ACTIVE = 1;
    /** Không kết nối được / không phải server Minecraft. */
    public static final int CATEGORY_OFFLINE = 2;

    /** Cổng Minecraft phổ biến để quét trong mạng LAN (vòng đầu). */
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

        /** Tiến độ trong vòng quét hiện tại (done/total). */
        void onProgress(int done, int total);

        /** Một dòng log (chỉ ghi các mốc quan trọng + server ONLINE tìm được). */
        void onLog(String line);

        /** Thống kê luỹ kế: tổng số đích đã kiểm tra và tổng số server online tìm được. */
        void onStats(int totalChecked, int totalFound);

        /** Phát hiện một server ONLINE (streaming ngay khi tìm thấy). */
        void onFound(CheckResult result);

        /** Kết thúc: danh sách các server ONLINE đã gộp trùng và sắp xếp. */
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
        /** Số vòng quét thêm trên mạng LAN với cổng ngẫu nhiên (khi continuous = false). */
        public int lanRandomRounds = 1;
        /** Số cổng ngẫu nhiên mỗi host trong mỗi vòng quét LAN (khi continuous = true). */
        public int lanRandomPorts = 6;
        /** Số cổng ngẫu nhiên kiểm tra thêm trên 127.0.0.1. */
        public int localhostRandomPorts = 8;
        /** Hạt giống sinh cổng/đảo IP; 0 = tự sinh theo thời gian mỗi lần quét. */
        public long randomSeed = 0L;
        /**
         * true: quét LAN LIÊN TỤC không giới hạn vòng — mỗi vòng đổi bộ cổng ngẫu nhiên mới
         * (rút từ bộ bài đủ 1024–65534, không lặp cho đến khi dùng hết) + đảo thứ tự IP,
         * chỉ dừng khi bị hủy. false: quét 1 lượt hữu hạn (mặc định).
         */
        public boolean continuous = false;
        /** Chế độ liên tục: cứ sau mỗi bao nhiêu vòng thì nghe lại multicast Open to LAN (0 = không nghe lại). */
        public int relistenEveryRounds = 8;
        /** (Kiểm thử/tùy chỉnh) thay danh sách mạng LAN phát hiện được bằng các tiền tố /24, ví dụ "192.168.1". */
        public List<String> lanPrefixesOverride = null;
        /** (Kiểm thử/tùy chỉnh) thay toàn bộ danh sách host của từng vòng quét LAN. */
        public List<String> lanHostsOverride = null;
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

    /** Bộ bài gồm toàn bộ cổng 1024–65534 đã xáo trộn ngẫu nhiên; mỗi lần rút lấy 1 cổng từ cuối. */
    public static List<Integer> shuffledPortDeck(Random rng) {
        List<Integer> deck = new ArrayList<Integer>(RANDOM_PORT_MAX - RANDOM_PORT_MIN + 1);
        for (int p = RANDOM_PORT_MIN; p <= RANDOM_PORT_MAX; p++) {
            deck.add(Integer.valueOf(p));
        }
        if (rng != null) {
            Collections.shuffle(deck, rng);
        }
        return deck;
    }

    /**
     * Rút {@code count} cổng từ bộ bài (xóa khỏi bộ bài để không lặp lại giữa các vòng),
     * bỏ qua các cổng trong {@code reserved} (ví dụ cổng phổ biến đã quét ở vòng đầu).
     */
    public static List<Integer> drawPorts(List<Integer> deck, int count, Collection<Integer> reserved) {
        List<Integer> out = new ArrayList<Integer>();
        if (deck == null || count <= 0) {
            return out;
        }
        while (out.size() < count && !deck.isEmpty()) {
            Integer p = deck.remove(deck.size() - 1);
            if (reserved != null && reserved.contains(p)) {
                continue;
            }
            out.add(p);
        }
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
     * Lập kế hoạch các vòng quét LAN hữu hạn:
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

    /** Dòng log cho một server ONLINE vừa tìm thấy. */
    public static String formatFoundLog(int index, CheckResult r) {
        StringBuilder sb = new StringBuilder();
        sb.append("✔ ONLINE #").append(index).append(": ").append(r.host).append(':').append(r.port);
        if (r.playersOnline > 0) {
            sb.append(" · CÓ NGƯỜI CHƠI ").append(r.playersOnline).append('/').append(r.playersMax);
        } else {
            sb.append(" · HOẠT ĐỘNG ").append(r.playersOnline).append('/').append(r.playersMax).append(" người chơi");
        }
        sb.append(" · ").append(r.latencyMs).append("ms");
        if (r.versionName != null && r.versionName.length() > 0) {
            sb.append(" · ").append(r.versionName);
        }
        if (r.source != null && r.source.length() > 0) {
            sb.append(" · [").append(r.source).append(']');
        }
        return sb.toString();
    }

    /** Danh sách mạng LAN cần quét (dùng lanPrefixesOverride nếu có, ngược lại phát hiện thật). */
    public static List<NetInfo.LocalNetwork> localNetworks(Options opts) {
        if (opts != null && opts.lanPrefixesOverride != null && !opts.lanPrefixesOverride.isEmpty()) {
            List<NetInfo.LocalNetwork> out = new ArrayList<NetInfo.LocalNetwork>();
            for (int i = 0; i < opts.lanPrefixesOverride.size(); i++) {
                String prefix = opts.lanPrefixesOverride.get(i);
                if (prefix != null && prefix.length() > 0) {
                    out.add(new NetInfo.LocalNetwork("custom", prefix + ".1", prefix));
                }
            }
            return out;
        }
        return NetInfo.localNetworks();
    }

    /** Danh sách host của một mạng LAN (dùng lanHostsOverride nếu có — cho kiểm thử/tùy chỉnh). */
    private static List<String> hostsFor(Options opts, NetInfo.LocalNetwork net) {
        if (opts != null && opts.lanHostsOverride != null && !opts.lanHostsOverride.isEmpty()) {
            return new ArrayList<String>(opts.lanHostsOverride);
        }
        return NetInfo.hostsIn24(net.prefix24);
    }

    /**
     * Chạy quy trình dò tìm tự động. Hàm chặn cho đến khi xong (hoặc bị hủy — với chế độ liên tục
     * thì chỉ kết thúc khi {@code cancelled} được bật).
     *
     * @return danh sách các server ONLINE đã gộp trùng và sắp xếp (server không online bị bỏ qua)
     */
    public static List<CheckResult> run(final Options o, final AtomicBoolean cancelled, final Listener listener) {
        final Options opts = o == null ? new Options() : o;
        final AtomicBoolean cancel = cancelled == null ? new AtomicBoolean(false) : cancelled;
        final List<CheckResult> found = Collections.synchronizedList(new ArrayList<CheckResult>());
        final AtomicInteger checked = new AtomicInteger(0);
        final AtomicInteger foundCount = new AtomicInteger(0);
        final Random rng = new Random(opts.randomSeed != 0L
                ? opts.randomSeed : (System.nanoTime() ^ System.currentTimeMillis()));
        final Set<String> seenWorlds = Collections.synchronizedSet(new HashSet<String>());

        // 1. Thế giới Open to LAN (multicast)
        if (opts.scanLanWorlds && !cancel.get()) {
            stage(listener, "Bước 1/4 · Nghe thế giới Open to LAN (multicast 224.0.2.60:4445) trong "
                    + Math.max(1, opts.lanListenMs / 1000) + " giây...");
            int n = checkLanWorlds(opts.lanListenMs, opts, cancel, listener, found, checked, foundCount, seenWorlds);
            if (n == 0) {
                log(listener, "  (chưa nghe được thế giới Open to LAN nào — sẽ nghe lại định kỳ trong lúc quét LAN)");
            }
        }

        // 2. Máy này (localhost): cổng phổ biến + cổng ngẫu nhiên
        if (opts.scanLocalhost && !cancel.get()) {
            List<Integer> ports = toPortList(LOCALHOST_PORTS);
            List<Integer> randomLocal = randomPorts(rng, opts.localhostRandomPorts, ports);
            ports.addAll(randomLocal);
            stage(listener, "Bước 2/4 · Kiểm tra máy này (127.0.0.1) — " + ports.size() + " cổng"
                    + (randomLocal.isEmpty() ? "" : " (cổng phổ biến 25565–25575 + cổng ngẫu nhiên: "
                    + describePorts(randomLocal) + ")"));
            List<String> hosts = new ArrayList<String>(1);
            hosts.add("127.0.0.1");
            scanOnePass(hosts, ports, 16, opts.localhostTimeoutMs, cancel, listener, found, foundCount, SOURCE_LOCALHOST);
            checked.addAndGet(ports.size());
            stats(listener, checked.get(), foundCount.get());
        }

        // 3. Mạng LAN
        if (opts.scanLocalNetwork && !cancel.get()) {
            List<NetInfo.LocalNetwork> nets = localNetworks(opts);
            if (nets.isEmpty()) {
                stage(listener, "Bước 3/4 · Không phát hiện mạng Wi-Fi/LAN — bỏ qua quét LAN.");
                log(listener, "  (không có interface IPv4 cục bộ nào đang bật)");
            } else if (opts.continuous) {
                runLanContinuous(nets, opts, cancel, listener, found, checked, foundCount, rng, seenWorlds);
            } else {
                runLanFixed(nets, opts, cancel, listener, found, checked, foundCount, rng);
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
            stage(listener, "Bước 4/4 · Kiểm tra " + total + " địa chỉ bổ sung...");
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
                            add(found, r, listener, foundCount);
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
            stats(listener, checked.get(), foundCount.get());
        }

        List<CheckResult> sorted = mergeAndSort(new ArrayList<CheckResult>(found));
        if (listener != null) {
            try {
                listener.onDone(sorted, checked.get());
            } catch (Throwable ignored) {
            }
        }
        return sorted;
    }

    // ---------------- các giai đoạn ----------------

    /** Nghe multicast Open to LAN, kiểm tra các thế giới mới; trả về số thế giới online thêm được. */
    private static int checkLanWorlds(int listenMs, Options opts, AtomicBoolean cancel, Listener listener,
                                      List<CheckResult> found, AtomicInteger checked, AtomicInteger foundCount,
                                      Set<String> seen) {
        List<LanWorldListener.LanWorld> worlds = LanWorldListener.listen(listenMs, 500);
        int added = 0;
        for (int i = 0; i < worlds.size() && !cancel.get(); i++) {
            LanWorldListener.LanWorld w = worlds.get(i);
            String key = w.sourceIp + ":" + w.port;
            if (!seen.add(key)) {
                continue;
            }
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
            if (add(found, r, listener, foundCount)) {
                added++;
            }
        }
        return added;
    }

    /** Chế độ hữu hạn: vài vòng cố định (cổng phổ biến + lanRandomRounds vòng cổng ngẫu nhiên). */
    private static void runLanFixed(List<NetInfo.LocalNetwork> nets, Options opts, AtomicBoolean cancel,
                                    Listener listener, List<CheckResult> found, AtomicInteger checked,
                                    AtomicInteger foundCount, Random rng) {
        for (int ni = 0; ni < nets.size() && !cancel.get(); ni++) {
            NetInfo.LocalNetwork net = nets.get(ni);
            List<String> hosts = hostsFor(opts, net);
            List<Integer> common = toPortList(LAN_PORTS);
            List<RoundPlan> plans = planRounds(hosts, common, opts.lanRandomRounds, opts.lanRandomPorts, rng);
            for (int ri = 0; ri < plans.size() && !cancel.get(); ri++) {
                RoundPlan plan = plans.get(ri);
                String desc = plan.commonPorts
                        ? "cổng phổ biến " + describePorts(plan.ports)
                        : "đổi " + plan.ports.size() + " cổng ngẫu nhiên (" + describePorts(plan.ports)
                        + ") + đảo thứ tự IP";
                stage(listener, "Bước 3/4 · Mạng LAN " + net.cidr24() + " (" + net.ip + ") — vòng "
                        + (ri + 1) + "/" + plans.size() + ": " + desc + " — " + plan.hosts.size() + " IP × "
                        + plan.ports.size() + " cổng");
                int before = foundCount.get();
                scanOnePass(plan.hosts, plan.ports, opts.threads, opts.localTimeoutMs, cancel, listener, found, foundCount, SOURCE_LAN);
                int passChecked = plan.hosts.size() * plan.ports.size();
                checked.addAndGet(passChecked);
                log(listener, "↳ vòng " + (ri + 1) + " xong: kiểm tra " + passChecked + " đích, tìm thấy "
                        + (foundCount.get() - before) + " server (tổng: " + checked.get() + " đích, "
                        + foundCount.get() + " server)");
                stats(listener, checked.get(), foundCount.get());
            }
        }
    }

    /**
     * Chế độ LIÊN TỤC (không giới hạn): lặp các vòng quét LAN cho đến khi bị hủy.
     * Vòng 1 dùng cổng phổ biến; các vòng sau rút cổng ngẫu nhiên từ bộ bài 1024–65534
     * (không lặp lại cho đến khi dùng hết bộ bài) và đảo thứ tự IP mỗi vòng.
     */
    private static void runLanContinuous(List<NetInfo.LocalNetwork> nets, Options opts, AtomicBoolean cancel,
                                         Listener listener, List<CheckResult> found, AtomicInteger checked,
                                         AtomicInteger foundCount, Random rng, Set<String> seenWorlds) {
        final int randomPortsCount = Math.max(1, opts.lanRandomPorts);
        List<Integer> reserved = toPortList(LAN_PORTS);
        List<Integer> deck = shuffledPortDeck(rng);
        int round = 0;
        while (!cancel.get()) {
            int roundChecked = 0;
            int before = foundCount.get();
            for (int ni = 0; ni < nets.size() && !cancel.get(); ni++) {
                NetInfo.LocalNetwork net = nets.get(ni);
                boolean common = (round == 0);
                List<Integer> ports;
                if (common) {
                    ports = new ArrayList<Integer>(reserved);
                } else {
                    ports = drawPorts(deck, randomPortsCount, reserved);
                    if (ports.size() < randomPortsCount) {
                        deck = shuffledPortDeck(rng);
                        ports = drawPorts(deck, randomPortsCount, reserved);
                    }
                }
                List<String> hosts = shuffled(hostsFor(opts, net), rng);
                String desc = common
                        ? "cổng phổ biến " + describePorts(ports)
                        : "đổi " + ports.size() + " cổng ngẫu nhiên (" + describePorts(ports) + ") + đảo thứ tự IP";
                stage(listener, "Bước 3/4 · Mạng LAN " + net.cidr24() + " (" + net.ip + ") — vòng " + (round + 1)
                        + ": " + desc + " — " + hosts.size() + " IP × " + ports.size() + " cổng");
                scanOnePass(hosts, ports, opts.threads, opts.localTimeoutMs, cancel, listener, found, foundCount, SOURCE_LAN);
                int passChecked = hosts.size() * ports.size();
                checked.addAndGet(passChecked);
                roundChecked += passChecked;
            }
            round++;
            int roundFound = foundCount.get() - before;
            log(listener, "↳ vòng " + round + " xong: kiểm tra " + roundChecked + " đích, tìm thấy " + roundFound
                    + " server (tổng: " + checked.get() + " đích, " + foundCount.get() + " server)");
            stats(listener, checked.get(), foundCount.get());
            if (cancel.get()) {
                break;
            }
            if (opts.scanLanWorlds && opts.relistenEveryRounds > 0 && round % opts.relistenEveryRounds == 0) {
                stage(listener, "↻ Nghe lại thế giới Open to LAN (multicast 224.0.2.60:4445) trong 2 giây...");
                checkLanWorlds(1500, opts, cancel, listener, found, checked, foundCount, seenWorlds);
                stats(listener, checked.get(), foundCount.get());
            }
        }
    }

    /** Quét một lượt (hosts × ports); đích không online bị bỏ qua hoàn toàn. */
    private static void scanOnePass(List<String> hosts, List<Integer> ports, int threads, int timeoutMs,
                                    final AtomicBoolean cancel, final Listener listener,
                                    final List<CheckResult> found, final AtomicInteger foundCount,
                                    final String source) {
        SubnetScanner.scan(hosts, ports, threads, timeoutMs, cancel, new SubnetScanner.Callback() {
            public void onProgress(int done, int total, int foundInPass) {
                progress(listener, done, total);
            }

            public void onFound(CheckResult r) {
                r.source = source;
                add(found, r, listener, foundCount);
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

    /**
     * Ghi nhận kết quả: nếu server ONLINE thì thêm vào danh sách, ghi log và báo listener;
     * nếu KHÔNG online thì bỏ qua (không log, không thêm vào kết quả).
     */
    private static boolean add(List<CheckResult> found, CheckResult r, Listener listener, AtomicInteger foundCount) {
        if (r == null || !r.online) {
            return false;
        }
        found.add(r);
        int n = foundCount == null ? 1 : foundCount.incrementAndGet();
        log(listener, formatFoundLog(n, r));
        if (listener != null) {
            try {
                listener.onFound(r);
            } catch (Throwable ignored) {
            }
        }
        return true;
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

    private static void stats(Listener l, int totalChecked, int totalFound) {
        if (l != null) {
            try {
                l.onStats(totalChecked, totalFound);
            } catch (Throwable ignored) {
            }
        }
    }
}
