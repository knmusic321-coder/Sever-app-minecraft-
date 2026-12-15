package com.knmusic321.mcserverfinder.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.knmusic321.mcserverfinder.core.AutoDiscovery;
import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.PopularServers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tab chính: TỰ ĐỘNG dò tìm server Minecraft Java trên mạng LAN, thế giới Open to LAN,
 * máy này và danh sách server công cộng nổi tiếng — không cần nhập IP thủ công.
 */
public final class DiscoverTab {

    private final MainActivity activity;
    private final ScrollView scroll;
    private final LinearLayout root;
    private final TextView startButton;
    private final TextView status;
    private final LinearLayout progressWrap;
    private final View progressFill;
    private final LinearLayout resultArea;
    private final TextView summaryView;

    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final List<CheckResult> liveFound = new ArrayList<CheckResult>();
    private boolean busy = false;
    private boolean hasRun = false;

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
                "Tự động quét mạng LAN, thế giới \"Open to LAN\", máy này và các server công cộng nổi tiếng "
                        + "để tìm server Minecraft Java đang hoạt động hoặc đang có người chơi. Không cần nhập IP.",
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
                    status.setText("Đang hủy...");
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

        summaryView = Ui.text(c, "", 12, Ui.TEXT_DIM);
        LinearLayout.LayoutParams sumLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sumLp.topMargin = Ui.dp(c, 12);
        root.addView(summaryView, sumLp);

        resultArea = Ui.column(c);
        root.addView(resultArea);

        TextView note = Ui.text(c,
                "Nguồn dò tìm: thế giới Open to LAN (multicast) • máy này (127.0.0.1) • mạng Wi-Fi hiện tại (/24, cổng 25565-25570) • "
                        + PopularServers.count() + " server công cộng nổi tiếng.\n"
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

    private void startDiscovery() {
        if (busy) {
            return;
        }
        final Context c = activity;
        busy = true;
        hasRun = true;
        cancelled.set(false);
        liveFound.clear();
        startButton.setText("ĐANG DÒ TÌM... (chạm để hủy)");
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
        opts.scanPopular = true;
        opts.lanListenMs = 4000;
        opts.localTimeoutMs = 300;
        opts.localhostTimeoutMs = 400;
        opts.popularTimeoutMs = 3500;
        opts.threads = 64;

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

                        public void onStage(final String stage) {
                            Async.main(new Runnable() {
                                public void run() {
                                    status.setText(stage);
                                }
                            });
                        }

                        public void onProgress(final int done, final int total) {
                            long now = System.currentTimeMillis();
                            if (now - lastUi < 150 && done < total) {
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

                        public void onFound(final CheckResult r) {
                            Async.main(new Runnable() {
                                public void run() {
                                    liveFound.add(r);
                                    resultArea.addView(buildCard(r));
                                }
                            });
                        }

                        public void onDone(List<CheckResult> sorted, int totalChecked) {
                        }
                    });
                } catch (Throwable t) {
                    all = new ArrayList<CheckResult>();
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
                        renderResults(results, secs, wasCancelled);
                        for (int i = 0; i < results.size(); i++) {
                            if (results.get(i).online) {
                                activity.getHistory().add(results.get(i));
                            }
                        }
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
            status.setText((wasCancelled ? "Đã hủy" : "Hoàn tất") + " sau " + secs + " giây — không tìm thấy server Minecraft Java nào đang hoạt động. "
                    + "Hãy chắc chắn điện thoại đang cùng mạng Wi-Fi với máy chạy server (nếu là server LAN).");
            summaryView.setText("");
            return;
        }

        status.setTextColor(Ui.ONLINE);
        status.setText((wasCancelled ? "Đã hủy (kết quả tạm thời)" : "Hoàn tất") + " sau " + secs + " giây — "
                + withPlayers.size() + " server có người chơi, " + active.size() + " server đang hoạt động.");
        summaryView.setText("🟢 CÓ NGƯỜI CHƠI: " + withPlayers.size() + "   •   🔵 ĐANG HOẠT ĐỘNG: " + active.size()
                + "   •   ⚪ KHÔNG PHẢN HỒI: " + offline.size());

        addSection(c, "🟢 CÓ NGƯỜI CHƠI (" + withPlayers.size() + ")", Ui.ONLINE, withPlayers, false);
        addSection(c, "🔵 ĐANG HOẠT ĐỘNG — chưa có người (" + active.size() + ")", Ui.INFO, active, false);
        if (!offline.isEmpty()) {
            addSection(c, "⚪ KHÔNG PHẢN HỒI (" + offline.size() + ")", Ui.TEXT_FAINT, offline, true);
        }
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
            View card = buildCard(items.get(i));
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

    private View buildCard(final CheckResult r) {
        View card = ResultRenderer.render(activity, r);
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                activity.openCheckWithAddress(r.host + (r.port != 25565 ? ":" + r.port : ""));
            }
        });
        card.setOnLongClickListener(new View.OnLongClickListener() {
            public boolean onLongClick(View v) {
                try {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        String addr = r.host + (r.port != 25565 ? ":" + r.port : "");
                        cm.setPrimaryClip(ClipData.newPlainText("server", addr));
                        Toast.makeText(activity, "Đã sao chép: " + addr, Toast.LENGTH_SHORT).show();
                    }
                } catch (Throwable ignored) {
                }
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
