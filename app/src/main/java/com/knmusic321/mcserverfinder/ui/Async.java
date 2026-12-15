package com.knmusic321.mcserverfinder.ui;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/** Luồng nền dùng chung và tiện ích đẩy công việc về luồng UI. */
public final class Async {

    private static final AtomicInteger COUNT = new AtomicInteger(0);

    private static final ExecutorService IO = Executors.newCachedThreadPool(new ThreadFactory() {
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "mcfinder-io-" + COUNT.incrementAndGet());
            t.setDaemon(true);
            return t;
        }
    });

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Async() {
    }

    public static void io(Runnable r) {
        IO.execute(r);
    }

    public static void main(Runnable r) {
        MAIN.post(r);
    }
}
