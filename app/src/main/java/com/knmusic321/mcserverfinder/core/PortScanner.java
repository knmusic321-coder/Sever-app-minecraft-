package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/** Quét một dải cổng trên một host để tìm server Minecraft Java. */
public final class PortScanner {

    public interface Callback {
        /** Số cổng đã quét xong. Được gọi từ luồng nền. */
        void onProgress(int done, int total, int found);

        /** Tìm thấy một server (được gọi từ luồng nền). */
        void onFound(CheckResult result);
    }

    private PortScanner() {
    }

    /**
     * Quét cổng từ {@code startPort} đến {@code endPort} (bao gồm hai đầu) trên host.
     * Chặn cho đến khi xong hoặc bị hủy. KHÔNG giới hạn số cổng (tối đa 1–65535).
     *
     * @return danh sách các server tìm thấy (sắp xếp theo cổng)
     */
    public static List<CheckResult> scan(final String host, int startPort, int endPort,
                                         final int threads, final int timeoutMs,
                                         final AtomicBoolean cancelled, final Callback callback) {
        final List<Integer> ports = new ArrayList<Integer>();
        int a = Math.max(1, Math.min(startPort, endPort));
        int b = Math.min(65535, Math.max(startPort, endPort));
        for (int p = a; p <= b; p++) {
            ports.add(Integer.valueOf(p));
        }
        return scanPorts(host, ports, threads, timeoutMs, cancelled, callback);
    }

    /**
     * Quét một DANH SÁCH cổng bất kỳ trên host (không giới hạn số lượng, tối đa 65535 cổng).
     * Chặn cho đến khi xong hoặc bị hủy.
     *
     * @return danh sách các server tìm thấy (sắp xếp theo cổng)
     */
    public static List<CheckResult> scanPorts(final String host, final List<Integer> ports,
                                              final int threads, final int timeoutMs,
                                              final AtomicBoolean cancelled, final Callback callback) {
        final List<CheckResult> found = Collections.synchronizedList(new ArrayList<CheckResult>());
        final int total = ports == null ? 0 : ports.size();
        if (total == 0) {
            return found;
        }
        final AtomicInteger next = new AtomicInteger(0);
        final AtomicInteger done = new AtomicInteger(0);
        int nThreads = Math.max(1, Math.min(threads, total));
        ExecutorService pool = Executors.newFixedThreadPool(nThreads, new ThreadFactory() {
            private int count = 0;

            public Thread newThread(Runnable r) {
                count++;
                Thread t = new Thread(r, "port-scan-" + count);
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
                        int port = ports.get(idx).intValue();
                        CheckResult r = ServerPinger.ping(host, port, timeoutMs, null);
                        if (r.online) {
                            found.add(r);
                            if (callback != null) {
                                try {
                                    callback.onFound(r);
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        int d = done.incrementAndGet();
                        if (callback != null) {
                            try {
                                callback.onProgress(d, total, found.size());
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
        synchronized (found) {
            Collections.sort(found, new java.util.Comparator<CheckResult>() {
                public int compare(CheckResult x, CheckResult y) {
                    return x.port < y.port ? -1 : (x.port > y.port ? 1 : 0);
                }
            });
            return new ArrayList<CheckResult>(found);
        }
    }
}
