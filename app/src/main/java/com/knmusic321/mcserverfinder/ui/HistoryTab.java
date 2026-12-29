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
                + "Chạm icon 📋 bên phải từng dòng để sao chép IP — app tự đánh dấu dòng chữ \"đay sao chép\" "
                + "trên dòng đó (lưu ẨN vĩnh viễn, kể cả khi đã xóa). Chạm 🗑 để XÓA từng server khỏi Lịch sử.\n"
                + "Icon ✅️ xanh trước tên = server ĐÃ TỪNG tìm thấy ONLINE ở lần trước (lần đầu tìm thấy KHÔNG đánh dấu); "
                + "icon ♡ đỏ = cổng đã từng quét. Cả hai đều lưu ẨN vĩnh viễn — không bị xóa khi xóa lịch sử.",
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
                        .setMessage("Toàn bộ lịch sử kiểm tra server sẽ bị xóa. Các bản ghi ẨN (✅️ đã xác thực, \"đay sao chép\") "
                                + "sẽ KHÔNG bị xóa. Bạn chắc chứ?")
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

    /** Hiển thị lịch sử chia 2 nhóm: 🟢 có người chơi / ⚪ không có người chơi. */
    public void refresh() {
        Context c = activity;
        listArea.removeAllViews();
        List<HistoryStore.Entry> entries = activity.getHistory().list();
        if (entries.isEmpty()) {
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
                    activity.getFoundStore().isFound(e.host, e.port),
                    activity.getCopiedStore().wasCopied(e.host, e.port),
                    new ResultRenderer.CopyMarkListener() {
                        public void onCopied(String host, int port) {
                            // Sao chép xong → tự đánh dấu "đay sao chép": vừa trên dòng, vừa LƯU ẨN VINH VIỄN
                            activity.getHistory().markCopied(host, port);
                            activity.getCopiedStore().markCopied(host, port);
                            android.widget.Toast.makeText(activity,
                                    "Đã đánh dấu: đã sao chép " + Ui.addressOf(host, port),
                                    android.widget.Toast.LENGTH_SHORT).show();
                            refresh();
                        }
                    },
                    new ResultRenderer.DeleteListener() {
                        public void onDelete(String host, int port) {
                            new android.app.AlertDialog.Builder(activity)
                                    .setTitle("Xóa server này?")
                                    .setMessage("Xóa " + Ui.addressOf(host, port) + " khỏi Lịch sử. "
                                            + "Bản ghi ẨN (✅️/\"đay sao chép\") sẽ được giữ lại.")
                                    .setPositiveButton("Xóa", new android.content.DialogInterface.OnClickListener() {
                                        public void onClick(android.content.DialogInterface dialog, int which) {
                                            activity.getHistory().remove(host, port);
                                            android.widget.Toast.makeText(activity,
                                                    "Đã xóa " + Ui.addressOf(host, port) + " khỏi Lịch sử",
                                                    android.widget.Toast.LENGTH_SHORT).show();
                                            refresh();
                                        }
                                    })
                                    .setNegativeButton("Hủy", null)
                                    .show();
                        }
                    },
                    new ResultRenderer.WhitelistToggleListener() {
                        public void onWhitelistChanged(String host, int port, int wl) {
                            // Ghi chú whitelist — chỉ cập nhật ghi chú, không xóa/thay đổi mục khác
                            activity.getHistory().setWhitelist(host, port, wl);
                            android.widget.Toast.makeText(activity,
                                    "Đã ghi chú " + host + ":" + port + " — " + Whitelist.label(wl),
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
