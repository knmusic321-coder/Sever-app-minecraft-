package com.knmusic321.mcserverfinder.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.knmusic321.mcserverfinder.data.HistoryStore;

import java.util.List;

/** Tab 5: Lịch sử các lần kiểm tra. */
public final class HistoryTab {

    private final MainActivity activity;
    private final ScrollView scroll;
    private final LinearLayout root;
    private final LinearLayout listArea;
    private final TextView emptyView;
    private final TextView clearButton;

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

        clearButton = Ui.button(c, "Xóa toàn bộ lịch sử", Ui.SURFACE_2, Ui.TEXT);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(c, 10);
        clp.bottomMargin = Ui.dp(c, 12);
        clearButton.setPadding(Ui.dp(c, 12), Ui.dp(c, 8), Ui.dp(c, 12), Ui.dp(c, 8));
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
        root.addView(clearButton, clp);

        emptyView = Ui.text(c, "Chưa có lịch sử. Hãy kiểm tra một server ở tab đầu tiên.", 13, Ui.TEXT_FAINT);
        root.addView(emptyView);

        listArea = Ui.column(c);
        root.addView(listArea);
    }

    public View getView() {
        return scroll;
    }

    public void refresh() {
        Context c = activity;
        listArea.removeAllViews();
        List<HistoryStore.Entry> entries = activity.getHistory().list();
        if (entries.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
            return;
        }
        emptyView.setVisibility(View.GONE);
        for (int i = 0; i < entries.size(); i++) {
            final HistoryStore.Entry e = entries.get(i);
            View row = ResultRenderer.renderHistoryRow(c, e.host, e.port, e.motdPlain, e.versionName,
                    e.playersOnline, e.playersMax, e.online, e.timeMs,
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
}
