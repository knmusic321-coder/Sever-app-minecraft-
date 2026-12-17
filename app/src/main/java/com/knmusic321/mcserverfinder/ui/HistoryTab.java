package com.knmusic321.mcserverfinder.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.ServerPinger;
import com.knmusic321.mcserverfinder.core.Whitelist;
import com.knmusic321.mcserverfinder.data.HistoryStore;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tab Lịch sử: mọi server dò được tự lưu vào đây, phân thành 2 nhóm:
 *  - 🟢 CÓ NGƯỜI CHƠI (online và có người chơi)
 *  - ⚪ KHÔNG CÓ NGƯỜI CHƠI (online rỗng hoặc offline)
 * Nút 🔄 Reload cập nhật lại trạng thái từng server (CHỈ CẬP NHẬT — không xóa mục nào).
 */
public final class HistoryTab {

    private final MainActivity activity;
    private final ScrollView scroll;
    private final LinearLayout root;
    private final LinearLayout listArea;
    private final TextView emptyView;
    private final TextView reloadButton;
    private final TextView clearButton;
    private final TextView status;
    private final AtomicBoolean reloading = new AtomicBoolean(false);
    private boolean showOnlyStarred = false;
    private TextView starFilterButton;

    public HistoryTab(MainActivity activity) {
        this.activity = activity;
        Context c = activity;
        root = Ui.column(c);
        root.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 16));

        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(root);

        root.addView(Ui.text(c, "Lịch sử", 20, Ui.TEXT, true));
        TextView hint = Ui.text(c, "Mọi server dò được tự lưu vào đây, chia 2 nhóm: có người chơi / không có người chơi. "
                + "Nút Reload cập nhật lại trạng thái từng server (chỉ cập nhật, không xóa).\n"
                + "Chạm chip 🔒/🔓/❓ bên phải từng dòng để ghi chú whitelist (Chưa rõ → CÓ → KHÔNG); "
                + "app tự nhận diện từ MOTD khi lưu.\n"
                + "Chạm nút ⭐/☆ bên trái từng dòng để ĐÁNH DẤU server yêu thích — server đã sao được "
                + "đưa lên đầu nhóm; nút ⭐ Chỉ hiện đã sao để lọc riêng những server đã đánh dấu.",
                12, Ui.TEXT_DIM);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 4);
        hlp.bottomMargin = Ui.dp(c, 12);
        root.addView(hint, hlp);

        // Hàng nút: Reload + Xóa toàn bộ
        LinearLayout btnRow = Ui.row(c);
        reloadButton = Ui.button(c, "🔄 Reload", Ui.ACCENT, Ui.TEXT);
        reloadButton.setPadding(Ui.dp(c, 14), Ui.dp(c, 9), Ui.dp(c, 14), Ui.dp(c, 9));
        reloadButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                reloadAll();
            }
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnRow.addView(reloadButton, rlp);

        clearButton = Ui.button(c, "Xóa toàn bộ lịch sử", Ui.SURFACE_2, Ui.TEXT);
        clearButton.setPadding(Ui.dp(c, 12), Ui.dp(c, 9), Ui.dp(c, 12), Ui.dp(c, 9));
        clearButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                new android.app.AlertDialog.Builder(activity)
                        .setTitle("Xóa lịch sử?")
                        .setMessage("Toàn bộ lịch sử kiểm tra server sẽ bị xóa. Bạn chắc chứ?")
                        .setPositiveButton("Xóa", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface dialog, int which) {
                                activity.getHistory().clear();
                                refresh();
                            }
                        })
                        .setNegativeButton("Hủy", null)
                        .show();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = Ui.dp(c, 10);
        btnRow.addView(clearButton, clp);

        starFilterButton = Ui.button(c, "☆ Chỉ hiện đã sao", Ui.SURFACE_2, Ui.TEXT_DIM);
        starFilterButton.setPadding(Ui.dp(c, 12), Ui.dp(c, 9), Ui.dp(c, 12), Ui.dp(c, 9));
        starFilterButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showOnlyStarred = !showOnlyStarred;
                applyStarFilterLabel();
                refresh();
            }
        });
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp2.leftMargin = Ui.dp(c, 10);
        btnRow.addView(starFilterButton, slp2);
        root.addView(btnRow);

        status = Ui.text(c, "", 12, Ui.INFO);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(c, 10);
        root.addView(status, slp);

        emptyView = Ui.text(c, "Chưa có lịch sử. Hãy kiểm tra một server ở tab đầu tiên.", 13, Ui.TEXT_FAINT);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        elp.topMargin = Ui.dp(c, 12);
        root.addView(emptyView, elp);

        listArea = Ui.column(c);
        root.addView(listArea);
    }

    public View getView() {
        return scroll;
    }

    private void applyStarFilterLabel() {
        if (showOnlyStarred) {
            starFilterButton.setText("⭐ Đang lọc: chỉ đã sao (chạm tắt)");
            starFilterButton.setBackground(Ui.rounded(Ui.ACCENT, 10, activity));
            starFilterButton.setTextColor(Ui.TEXT);
        } else {
            starFilterButton.setText("☆ Chỉ hiện đã sao");
            starFilterButton.setBackground(Ui.rounded(Ui.SURFACE_2, 10, activity));
            starFilterButton.setTextColor(Ui.TEXT_DIM);
        }
    }

    /** Hiển thị lịch sử chia 2 nhóm: 🟢 có người chơi / ⚪ không có người chơi (server ⭐ lên đầu). */
    public void refresh() {
        Context c = activity;
        listArea.removeAllViews();
        List<HistoryStore.Entry> entries = activity.getHistory().list();
        if (showOnlyStarred) {
            List<HistoryStore.Entry> starredOnly = new ArrayList<HistoryStore.Entry>();
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).starred) {
                    starredOnly.add(entries.get(i));
                }
            }
            entries = starredOnly;
            if (entries.isEmpty()) {
                emptyView.setText("Chưa có server nào được đánh dấu ⭐. Chạm nút ☆ bên trái dòng để đánh dấu.");
                emptyView.setVisibility(View.VISIBLE);
                return;
            }
            emptyView.setText("Chưa có lịch sử. Hãy kiểm tra một server ở tab đầu tiên.");
        } else if (entries.isEmpty()) {
            emptyView.setText("Chưa có lịch sử. Hãy kiểm tra một server ở tab đầu tiên.");
            emptyView.setVisibility(View.VISIBLE);
            return;
        }
        emptyView.setVisibility(View.GONE);

        List<HistoryStore.Entry> withPlayers = new ArrayList<HistoryStore.Entry>();
        List<HistoryStore.Entry> noPlayers = new ArrayList<HistoryStore.Entry>();
        for (int i = 0; i < entries.size(); i++) {
            HistoryStore.Entry e = entries.get(i);
            if (e.hasPlayers()) {
                withPlayers.add(e);
            } else {
                noPlayers.add(e);
            }
        }

        addGroup(c, "🟢 CÓ NGƯỜI CHƠI (" + withPlayers.size() + ")", Ui.ONLINE, withPlayers);
        addGroup(c, "⚪ KHÔNG CÓ NGƯỜI CHƠI (" + noPlayers.size() + ")", Ui.TEXT_FAINT, noPlayers);
    }

    private void addGroup(Context c, String title, int color, List<HistoryStore.Entry> items) {
        if (items.isEmpty()) {
            return;
        }
        // Server đã đánh dấu ⭐ đưa lên đầu nhóm
        List<HistoryStore.Entry> ordered = new ArrayList<HistoryStore.Entry>();
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).starred) {
                ordered.add(items.get(i));
            }
        }
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).starred) {
                ordered.add(items.get(i));
            }
        }
        items = ordered;
        TextView header = Ui.text(c, title, 12, color, true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 16);
        hlp.bottomMargin = Ui.dp(c, 8);
        listArea.addView(header, hlp);
        for (int i = 0; i < items.size(); i++) {
            final HistoryStore.Entry e = items.get(i);
            View row = ResultRenderer.renderHistoryRow(c, e,
                    activity.getScannedStore().wasScanned(e.host, e.port),
                    new ResultRenderer.WhitelistToggleListener() {
                        public void onWhitelistChanged(String host, int port, int wl) {
                            // Ghi chú whitelist — chỉ cập nhật ghi chú, không xóa/thay đổi mục khác
                            activity.getHistory().setWhitelist(host, port, wl);
                            android.widget.Toast.makeText(activity,
                                    "Đã ghi chú " + host + ":" + port + " — " + Whitelist.label(wl),
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                    },
                    new ResultRenderer.StarToggleListener() {
                        public void onStarChanged(String host, int port, boolean starred) {
                            activity.getHistory().setStarred(host, port, starred);
                            android.widget.Toast.makeText(activity,
                                    (starred ? "Đã đánh dấu ⭐ " : "Đã bỏ đánh dấu ") + host + ":" + port,
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                    },
                    new View.OnClickListener() {
                        public void onClick(View v) {
                            activity.openCheckWithAddress(e.host + (e.port != 25565 ? ":" + e.port : ""));
                        }
                    }, new View.OnLongClickListener() {
                        public boolean onLongClick(View v) {
                            new android.app.AlertDialog.Builder(activity)
                                    .setTitle("Xóa mục này?")
                                    .setMessage(e.host + ":" + e.port)
                                    .setPositiveButton("Xóa", new android.content.DialogInterface.OnClickListener() {
                                        public void onClick(android.content.DialogInterface dialog, int which) {
                                            activity.getHistory().remove(e.host, e.port);
                                            refresh();
                                        }
                                    })
                                    .setNegativeButton("Hủy", null)
                                    .show();
                            return true;
                        }
                    });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(c, 8);
            listArea.addView(row, lp);
        }
    }

    /**
     * 🔄 Reload: kiểm tra lại từng server trong lịch sử và CẬP NHẬT thông tin
     * (online/người chơi/phiên bản/plugin/thời gian). Không xóa bất kỳ mục nào.
     */
    private void reloadAll() {
        if (!reloading.compareAndSet(false, true)) {
            return;
        }
        final List<HistoryStore.Entry> snapshot = activity.getHistory().list();
        if (snapshot.isEmpty()) {
            reloading.set(false);
            status.setTextColor(Ui.TEXT_DIM);
            status.setText("Lịch sử đang trống — không có gì để cập nhật.");
            return;
        }
        final int total = snapshot.size();
        final AtomicInteger done = new AtomicInteger(0);
        final AtomicInteger onlineCount = new AtomicInteger(0);
        reloadButton.setText("Đang cập nhật 0/" + total + "...");
        status.setTextColor(Ui.INFO);
        status.setText("Đang cập nhật lại " + total + " server (chỉ cập nhật, không xóa)...");

        Async.io(new Runnable() {
            public void run() {
                for (int i = 0; i < snapshot.size(); i++) {
                    final HistoryStore.Entry e = snapshot.get(i);
                    final int idx = i;
                    CheckResult r = ServerPinger.ping(e.host, e.port, 3000, null);
                    // Cập nhật tại chỗ — KHÔNG xóa mục nào khỏi lịch sử
                    activity.getHistory().update(r);
                    if (r.online) {
                        onlineCount.incrementAndGet();
                    }
                    final int d = done.incrementAndGet();
                    Async.main(new Runnable() {
                        public void run() {
                            reloadButton.setText("Đang cập nhật " + d + "/" + total + "...");
                            status.setText("Đã cập nhật " + d + "/" + total + " server · " + onlineCount.get()
                                    + " đang online (chỉ cập nhật, không xóa)");
                            // Cập nhật hiển thị dần theo từng mục xong
                            refresh();
                        }
                    });
                }
                Async.main(new Runnable() {
                    public void run() {
                        reloading.set(false);
                        reloadButton.setText("🔄 Reload");
                        status.setTextColor(Ui.ONLINE);
                        status.setText("Hoàn tất cập nhật " + total + " server · " + onlineCount.get()
                                + " đang online. Lịch sử đã được làm mới (không xóa mục nào).");
                        refresh();
                    }
                });
            }
        });
    }
}
