package com.knmusic321.mcserverfinder.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.knmusic321.mcserverfinder.core.AutoDiscovery;
import com.knmusic321.mcserverfinder.core.CheckResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tab chính: TỰ ĐỘNG dò tìm server Minecraft Java trên mạng LAN, thế giới Open to LAN
 * và máy này — không cần nhập IP thủ công.
 *
 * - Chạy LIÊN TỤC không giới hạn vòng cho đến khi người dùng bấm dừng: mỗi vòng tự đổi
 *   bộ cổng ngẫu nhiên (1024–65534) và đảo thứ tự IP.
 * - Đích không online bị BỎ QUA im lặng; LOG chỉ ghi các mốc tiến độ + server ONLINE tìm được.
 * - Mỗi server ONLINE tìm được được LƯU NGAY vào tab Lịch sử.
 */
public final class DiscoverTab {

    private final MainActivity activity;
    private final ScrollView scroll;
    private final LinearLayout root;
    private final TextView startButton;
    private final TextView status;
    private final LinearLayout progressWrap;
    private final View progressFill;
    private final TextView logHeader;
    private final TextView logToggle;
    private final ScrollView logScroll;
    private final TextView logView;
    private final LinearLayout resultArea;
    private final TextView summaryView;

    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final List<CheckResult> liveFound = new ArrayList<CheckResult>();
    private final java.util.HashMap<String, Boolean> verifiedMap = new java.util.HashMap<String, Boolean>();
    private boolean busy = false;
    private boolean logVisible = true;

    private final StringBuffer logBuffer = new StringBuffer();
    private final AtomicBoolean logFlushScheduled = new AtomicBoolean(false);
    private volatile int totalChecked = 0;
    private volatile int totalFound = 0;

    public DiscoverTab(MainActivity activity) {
        this.activity = activity;
        final Context c = activity;
        root = Ui.column(c);
        root.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 16));

        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(root);

        root.addView(Ui.text(c, "Dò tìm server", 20, Ui.TEXT, true));
        TextView hint = Ui.text(c,
                "Tự động quét mạng LAN, thế giới \"Open to LAN\" và máy này để tìm server Minecraft Java đang hoạt động "
                        + "hoặc đang có người chơi. Không cần nhập IP.\n"
                        + "Quét LIÊN TỤC không giới hạn vòng: vòng đầu cổng phổ biến, các vòng sau tự ĐỔI BỘ CỔNG ngẫu nhiên "
                        + "(1024–65534, không lặp) và ĐẢO THỨ TỰ IP. Đích không online được bỏ qua im lặng — log chỉ hiện "
                        + "tiến độ và các server ONLINE. Server tìm được lưu ngay vào Lịch sử.",
                13, Ui.TEXT_DIM);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 4);
        hlp.bottomMargin = Ui.dp(c, 14);
        root.addView(hint, hlp);

        startButton = Ui.button(c, "BẮT ĐẦU DÒ TÌM TỰ ĐỘNG", Ui.ACCENT, Ui.TEXT);
        startButton.setTextSize(15);
        startButton.setPadding(Ui.dp(c, 16), Ui.dp(c, 14), Ui.dp(c, 16), Ui.dp(c, 14));
        startButton.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        startButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busy) {
                    cancelled.set(true);
                    status.setText("Đang dừng...");
                } else {
                    startDiscovery();
                }
            }
        });
        root.addView(startButton);

        status = Ui.text(c, "Chạm nút trên để bắt đầu dò tìm tự động.", 13, Ui.INFO);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(c, 12);
        root.addView(status, slp);

        progressWrap = new LinearLayout(c);
        progressWrap.setBackground(Ui.rounded(0xFF223040, 4, c));
        LinearLayout.LayoutParams pwlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 6));
        pwlp.topMargin = Ui.dp(c, 8);
        root.addView(progressWrap, pwlp);
        progressFill = new View(c);
        progressFill.setBackground(Ui.rounded(Ui.ACCENT, 4, c));
        progressWrap.addView(progressFill, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT));
        progressWrap.setVisibility(View.GONE);

        // ---- Khung LOG tiến độ ----
        LinearLayout logHeadRow = Ui.row(c);
        LinearLayout.LayoutParams lhrLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lhrLp.topMargin = Ui.dp(c, 14);
        root.addView(logHeadRow, lhrLp);
        logHeader = Ui.text(c, "LOG TIẾN ĐỘ", 12, Ui.TEXT_DIM, true);
        LinearLayout.LayoutParams lhLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        logHeadRow.addView(logHeader, lhLp);
        logToggle = Ui.text(c, "Ẩn log", 12, Ui.INFO, true);
        logToggle.setPadding(Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4));
        logToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                logVisible = !logVisible;
                logScroll.setVisibility(logVisible ? View.VISIBLE : View.GONE);
                logToggle.setText(logVisible ? "Ẩn log" : "Hiện log");
            }
        });
        logHeadRow.addView(logToggle);

        logScroll = new ScrollView(c);
        logScroll.setBackground(Ui.roundedStroke(0xFF0B1016, Ui.STROKE, 10, 1, c));
        logScroll.setPadding(Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8));
        LinearLayout.LayoutParams lsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 190));
        lsLp.topMargin = Ui.dp(c, 6);
        root.addView(logScroll, lsLp);
        logView = new TextView(c);
        logView.setText("");
        logView.setTextSize(10);
        logView.setTextColor(0xFF9FD8B0);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setLineSpacing(Ui.dp(c, 1), 1f);
        logScroll.addView(logView);
        logView.setText("(log sẽ hiện ở đây khi bắt đầu dò tìm: tiến độ từng vòng và các server ONLINE tìm được)");

        summaryView = Ui.text(c, "", 12, Ui.TEXT_DIM);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sumLp.topMargin = Ui.dp(c, 12);
        root.addView(summaryView, sumLp);

        resultArea = Ui.column(c);
        root.addView(resultArea);

        TextView note = Ui.text(c,
                "Nguồn dò tìm: thế giới Open to LAN (multicast 224.0.2.60:4445) • máy này (127.0.0.1: cổng phổ biến + cổng ngẫu nhiên) • "
                        + "mạng Wi-Fi hiện tại (/24, quét liên tục — mỗi vòng đổi bộ cổng ngẫu nhiên 1024–65534 và đảo thứ tự IP).\n"
                        + "Không dùng danh sách server cố định nào. Đích không online bị bỏ qua; server online được lưu ngay vào Lịch sử.\n"
                        + "Chạm vào kết quả để xem chi tiết/kiểm tra lại • chạm giữ để sao chép địa chỉ.",
                11, Ui.TEXT_FAINT);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(c, 16);
        root.addView(note, nlp);
    }

    public View getView() {
        return scroll;
    }

    // ---------------- LOG ----------------

    /** Ghi một dòng log (gọi được từ bất kỳ luồng nào); gom lại và cập nhật UI tối đa ~7 lần/giây. */
    private void appendLog(String line) {
        if (line == null) {
            return;
        }
        synchronized (logBuffer) {
            if (logBuffer.length() > 0) {
                logBuffer.append('\n');
            }
            logBuffer.append(line);
            // giới hạn bộ nhớ: cắt bớt phần đầu nếu quá dài
            if (logBuffer.length() > 160000) {
                int cut = logBuffer.indexOf("\n", logBuffer.length() - 120000);
                if (cut > 0) {
                    logBuffer.delete(0, cut + 1);
                }
            }
        }
        if (logFlushScheduled.compareAndSet(false, true)) {
            Async.main(new Runnable() {
                public void run() {
                    logFlushScheduled.set(false);
                    flushLog();
                }
            });
        }
    }

    private void flushLog() {
        String text;
        synchronized (logBuffer) {
            text = logBuffer.toString();
        }
        logView.setText(text);
        logHeader.setText("LOG TIẾN ĐỘ — đã kiểm tra " + totalChecked + " đích · " + totalFound + " server online");
        if (logVisible) {
            logScroll.post(new Runnable() {
                public void run() {
                    logScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    // ---------------- DÒ TÌM ----------------

    private void startDiscovery() {
        if (busy) {
            return;
        }
        final Context c = activity;
        busy = true;
        cancelled.set(false);
        totalChecked = 0;
        totalFound = 0;
        liveFound.clear();
        verifiedMap.clear();
        synchronized (logBuffer) {
            logBuffer.setLength(0);
        }
        logView.setText("(đang chuẩn bị...)");
        logHeader.setText("LOG TIẾN ĐỘ — đã kiểm tra 0 đích · 0 server online");
        startButton.setText("ĐANG DÒ TÌM LIÊN TỤC... (chạm để DỪNG)");
        startButton.setBackground(Ui.rounded(Ui.SURFACE_2, 12, c));
        resultArea.removeAllViews();
        summaryView.setText("");
        status.setTextColor(Ui.INFO);
        status.setText("Bắt đầu dò tìm...");
        progressWrap.setVisibility(View.VISIBLE);
        setProgress(0f);

        final AutoDiscovery.Options opts = new AutoDiscovery.Options();
        opts.scanLanWorlds = true;
        opts.scanLocalhost = true;
        opts.scanLocalNetwork = true;
        opts.lanListenMs = 4000;
        opts.localTimeoutMs = 250;
        opts.localhostTimeoutMs = 400;
        opts.extraTimeoutMs = 2500;
        opts.threads = 128;
        opts.continuous = true;
        opts.lanRandomPorts = 6;
        opts.localhostRandomPorts = 8;
        opts.relistenEveryRounds = 8;

        Async.io(new Runnable() {
            public void run() {
                final long t0 = System.currentTimeMillis();
                android.net.wifi.WifiManager.MulticastLock lock = null;
                try {
                    android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager)
                            c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                    if (wm != null) {
                        lock = wm.createMulticastLock("mcserverfinder-discover");
                        lock.setReferenceCounted(false);
                        lock.acquire();
                    }
                } catch (Throwable ignored) {
                }
                List<CheckResult> all;
                try {
                    all = AutoDiscovery.run(opts, cancelled, new AutoDiscovery.Listener() {
                        private long lastUi = 0;
                        private long lastProgressLog = 0;

                        public void onStage(final String stage) {
                            appendLog("▶ " + stage);
                            Async.main(new Runnable() {
                                public void run() {
                                    status.setText(stage);
                                }
                            });
                        }

                        public void onProgress(final int done, final int total) {
                            long now = System.currentTimeMillis();
                            if (now - lastProgressLog >= 2500) {
                                lastProgressLog = now;
                                appendLog("   … tiến độ vòng này: " + done + "/" + total + " đích");
                            }
                            if (now - lastUi < 140 && done < total) {
                                return;
                            }
                            lastUi = now;
                            Async.main(new Runnable() {
                                public void run() {
                                    if (!busy) {
                                        return;
                                    }
                                    setProgress(total > 0 ? (float) done / (float) total : 0f);
                                }
                            });
                        }

                        public void onLog(String line) {
                            appendLog(line);
                        }

                        public void onStats(int checkedTotal, int foundTotal) {
                            totalChecked = checkedTotal;
                            totalFound = foundTotal;
                            Async.main(new Runnable() {
                                public void run() {
                                    if (busy) {
                                        logHeader.setText("LOG TIẾN ĐỘ — đã kiểm tra " + totalChecked
                                                + " đích · " + totalFound + " server online");
                                    }
                                }
                            });
                        }

                        public void onFound(final CheckResult r) {
                            // ✅️ CHỈ đánh dấu nếu server ĐÃ TỪNG tìm thấy ở lần trước —
                            // xem bộ nhớ ẩn có trùng không; lần đầu tìm thấy KHÔNG đánh dấu.
                            final boolean found = activity.getFoundStore().isFound(r.host, r.port);
                            // Lưu NGAY vào Lịch sử — ghi nhận "đã xác thực từ lần trước" (verified)
                            try {
                                activity.getHistory().add(r, found);
                            } catch (Throwable ignored) {
                            }
                            // Vẫn lưu vào bộ nhớ ẩn để lần sau quét trúng đánh dấu ✅️
                            try {
                                activity.getFoundStore().markFound(r.host, r.port);
                            } catch (Throwable ignored) {
                            }
                            // Ghi nhớ giá trị đã chụp (cho thẻ tổng kết ở cuối)
                            try {
                                verifiedMap.put(r.host + ":" + r.port, Boolean.valueOf(found));
                            } catch (Throwable ignored) {
                            }
                            Async.main(new Runnable() {
                                public void run() {
                                    liveFound.add(r);
                                    resultArea.addView(buildCard(r, found));
                                }
                            });
                        }

                        public void onDone(List<CheckResult> sorted, int totalChecked) {
                            int online = 0;
                            int players = 0;
                            for (int i = 0; i < sorted.size(); i++) {
                                if (sorted.get(i).online) {
                                    online++;
                                    if (sorted.get(i).playersOnline > 0) {
                                        players++;
                                    }
                                }
                            }
                            appendLog("■ Đã dừng: kiểm tra " + totalChecked + " đích · " + online
                                    + " server online · " + players + " server có người chơi");
                        }
                    });
                } catch (Throwable t) {
                    all = new ArrayList<CheckResult>();
                    appendLog("! Lỗi khi dò tìm: " + t);
                } finally {
                    if (lock != null) {
                        try {
                            lock.release();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                final List<CheckResult> results = all;
                final long secs = (System.currentTimeMillis() - t0) / 1000;
                Async.main(new Runnable() {
                    public void run() {
                        boolean wasCancelled = cancelled.get();
                        busy = false;
                        startButton.setText("BẮT ĐẦU DÒ TÌM TỰ ĐỘNG");
                        startButton.setBackground(Ui.rounded(Ui.ACCENT, 12, c));
                        progressWrap.setVisibility(View.GONE);
                        flushLog();
                        renderResults(results, secs, wasCancelled);
                    }
                });
            }
        });
    }

    private void renderResults(List<CheckResult> results, long secs, boolean wasCancelled) {
        Context c = activity;
        resultArea.removeAllViews();
        List<CheckResult> withPlayers = new ArrayList<CheckResult>();
        List<CheckResult> active = new ArrayList<CheckResult>();
        List<CheckResult> offline = new ArrayList<CheckResult>();
        for (int i = 0; i < results.size(); i++) {
            CheckResult r = results.get(i);
            int cat = AutoDiscovery.categoryOf(r);
            if (cat == AutoDiscovery.CATEGORY_PLAYERS) {
                withPlayers.add(r);
            } else if (cat == AutoDiscovery.CATEGORY_ACTIVE) {
                active.add(r);
            } else {
                offline.add(r);
            }
        }

        if (withPlayers.isEmpty() && active.isEmpty()) {
            status.setTextColor(Ui.TEXT_DIM);
            status.setText((wasCancelled ? "Đã dừng" : "Hoàn tất") + " sau " + secs + " giây — chưa tìm thấy server Minecraft Java nào đang online. "
                    + "Hãy chắc chắn điện thoại đang cùng mạng Wi-Fi với máy chạy server (nếu là server LAN).");
            summaryView.setText("");
            return;
        }

        status.setTextColor(Ui.ONLINE);
        status.setText((wasCancelled ? "Đã dừng (kết quả tạm thời)" : "Hoàn tất") + " sau " + secs + " giây — "
                + withPlayers.size() + " server có người chơi, " + active.size() + " server đang hoạt động. Đã lưu vào Lịch sử.");
        summaryView.setText("🟢 CÓ NGƯỜI CHƠI: " + withPlayers.size() + "   •   🔵 ĐANG HOẠT ĐỘNG: " + active.size()
                + "   •   Đã lưu Lịch sử: " + (withPlayers.size() + active.size()));

        addSection(c, "🟢 CÓ NGƯỜI CHƠI (" + withPlayers.size() + ")", Ui.ONLINE, withPlayers, false);
        addSection(c, "🔵 ĐANG HOẠT ĐỘNG — chưa có người (" + active.size() + ")", Ui.INFO, active, false);
    }

    private void addSection(Context c, String title, int color, List<CheckResult> items, boolean collapsed) {
        if (items.isEmpty()) {
            return;
        }
        TextView header = Ui.text(c, title, 13, color, true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 14);
        hlp.bottomMargin = Ui.dp(c, 8);
        resultArea.addView(header, hlp);

        final int limit = collapsed ? Math.min(items.size(), 15) : items.size();
        for (int i = 0; i < limit; i++) {
            // ✅️ dùng giá trị đã chụp ở lần tìm thấy (không hỏi lại bộ nhớ ẩn — tránh đánh dấu lần đầu)
            Boolean v = verifiedMap.get(items.get(i).host + ":" + items.get(i).port);
            View card = buildCard(items.get(i), v != null && v.booleanValue());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(c, 10);
            card.setLayoutParams(lp);
            resultArea.addView(card);
        }
        if (collapsed && items.size() > limit) {
            TextView more = Ui.text(c, "… và " + (items.size() - limit) + " địa chỉ không phản hồi khác", 12, Ui.TEXT_FAINT);
            resultArea.addView(more);
        }
    }

    private View buildCard(final CheckResult r, boolean found) {
        View card = ResultRenderer.render(activity, r,
                activity.getScannedStore().wasScanned(r.host, r.port), found,
                activity.getCopiedStore().wasCopied(r.host, r.port), activity.copyMarkListener());
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                activity.openCheckWithAddress(r.host + (r.port != 25565 ? ":" + r.port : ""));
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                Ui.copyToClipboard(activity, "server", Ui.addressOf(r.host, r.port));
                return true;
            }
        });
        return card;
    }

    private void setProgress(float frac) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) progressFill.getLayoutParams();
        lp.width = 0;
        lp.weight = Math.max(0.0001f, Math.min(1f, frac));
        progressFill.setLayoutParams(lp);
    }
}
