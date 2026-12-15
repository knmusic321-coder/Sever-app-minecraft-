package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Quét tìm server Minecraft Java trong mạng LAN (danh sách IP x cổng cố định). */
public final class SubnetScanner {

    public interface Callback {
        void onProgress(int done, int total, int found);

        void onFound(CheckResult result);
    }

    /** Nhận thông báo cho TỪNG đích (host:port) vừa kiểm tra xong — dùng để ghi log tiến độ. */
    public interface ProbeListener {
        void onProbe(String host, int port, CheckResult result, int done, int total);
    }

    private SubnetScanner() {
    }

    /**
     * Quét các IP với các cổng cho trước.
     *
     * @param hosts     danh sách IP máy chủ
     * @param ports     danh sách cổng (ví dụ 25565)
     * @param threads   số luồng song song
     * @param timeoutMs thời gian chờ mỗi lần kiểm tra
     * @param cancelled cờ hủy
     */
    public static List<CheckResult> scan(final List<String> hosts, final List<Integer> ports,
                                         int threads, final int timeoutMs,
                                         final AtomicBoolean cancelled, final Callback callback) {
        return scan(hosts, ports, threads, timeoutMs, cancelled, callback, null);
    }

    /**
     * Quét các IP với các cổng cho trước, có thể nhận log cho từng đích qua {@link ProbeListener}.
     */
    public static List<CheckResult> scan(final List<String> hosts, final List<Integer> ports,
                                         int threads, final int timeoutMs,
                                         final AtomicBoolean cancelled, final Callback callback,
                                         final ProbeListener probeListener) {
        final List<CheckResult> found = new ArrayList<CheckResult>();
        final List<String> targets = new ArrayList<String>();
        for (int i = 0; i < hosts.size(); i++) {
            for (int j = 0; j < ports.size(); j++) {
                targets.add(hosts.get(i) + "|" + ports.get(j));
            }
        }
        final int total = targets.size();
        final Object lock = new Object();
        if (total == 0) {
            return found;
        }
        final AtomicInteger next = new AtomicInteger(0);
        final AtomicInteger done = new AtomicInteger(0);
        final AtomicInteger foundCount = new AtomicInteger(0);
        int nThreads = Math.max(1, Math.min(threads, total));
        ExecutorService pool = Executors.newFixedThreadPool(nThreads, new ThreadFactory() {
            private int count = 0;

            public Thread newThread(Runnable r) {
                count++;
                Thread t = new Thread(r, "subnet-scan-" + count);
                t.setDaemon(true);
                return t;
            }
        });
        for (int i = 0; i < nThreads; i++) {
            pool.execute(new Runnable() {
                public void run() {
                    while (!cancelled.get()) {
                        int idx = next.getAndIncrement();
                        if (idx >= total) {
                            break;
                        }
                        String t = targets.get(idx);
                        int bar = t.indexOf('|');
                        String host = t.substring(0, bar);
                        int port = Integer.parseInt(t.substring(bar + 1));
                        CheckResult r = ServerPinger.ping(host, port, timeoutMs, null);
                        if (r.online) {
                            synchronized (lock) {
                                found.add(r);
                            }
                            int fc = foundCount.incrementAndGet();
                            if (callback != null) {
                                try {
                                    callback.onFound(r);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        int d = done.incrementAndGet();
                        if (probeListener != null) {
                            try {
                                probeListener.onProbe(host, port, r, d, total);
                            } catch (Throwable ignored) {
                            }
                        }
                        if (callback != null) {
                            try {
                                callback.onProgress(d, total, foundCount.get());
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            });
        }
        pool.shutdown();
        while (!pool.isTerminated()) {
            try {
                if (pool.awaitTermination(1, TimeUnit.SECONDS)) {
                    break;
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                break;
            }
            if (cancelled.get()) {
                break;
            }
        }
        pool.shutdownNow();
        synchronized (lock) {
            return new ArrayList<CheckResult>(found);
        }
    }

    /** Quét thế giới LAN multicast và trả về kết quả đầy đủ (đã ping từng thế giới). */
    public static List<CheckResult> scanLanWorlds(int listenMs, int pingTimeoutMs) {
        List<LanWorldListener.LanWorld> worlds = LanWorldListener.listen(listenMs, 600);
        return scanLanWorldsFrom(worlds, pingTimeoutMs);
    }

    /** Ping từng thế giới LAN đã phát hiện để lấy thông tin đầy đủ. */
    public static List<CheckResult> scanLanWorldsFrom(List<LanWorldListener.LanWorld> worlds, int pingTimeoutMs) {
        List<CheckResult> out = new ArrayList<CheckResult>();
        for (int i = 0; i < worlds.size(); i++) {
            LanWorldListener.LanWorld w = worlds.get(i);
            CheckResult r = ServerPinger.ping(w.sourceIp, w.port, pingTimeoutMs, null);
            if (!r.online) {
                // Vẫn hiển thị thông báo LAN dù ping thất bại (một số thế giới LAN chặn ping)
                r.host = w.sourceIp;
                r.port = w.port;
                r.online = true;
                r.motdLegacy = w.motd;
                r.error = "";
            }
            if (r.motdLegacy == null || r.motdLegacy.length() == 0) {
                r.motdLegacy = w.motd;
            }
            out.add(r);
        }
        return out;
    }
}
