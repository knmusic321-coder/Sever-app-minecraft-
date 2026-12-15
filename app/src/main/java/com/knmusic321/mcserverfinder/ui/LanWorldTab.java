package com.knmusic321.mcserverfinder.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.LanWorldListener;
import com.knmusic321.mcserverfinder.core.SubnetScanner;

import java.util.List;

/** Tab 3: Phát hiện "thế giới mở cho LAN" (multicast 224.0.2.60:4445). */
public final class LanWorldTab {

    private final MainActivity activity;
    private final ScrollView scroll;
    private final LinearLayout root;
    private final TextView startButton;
    private final TextView status;
    private final LinearLayout resultArea;
    private boolean busy = false;

    public LanWorldTab(MainActivity activity) {
        this.activity = activity;
        Context c = activity;
        root = Ui.column(c);
        root.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 16));

        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(root);

        root.addView(Ui.text(c, "Thế giới LAN", 20, Ui.TEXT, true));
        TextView hint = Ui.text(c,
                "Phát hiện thế giới Minecraft Java đang được mở cho mạng LAN (\"Open to LAN\"). "
                        + "Ứng dụng lắng nghe gói multicast 224.0.2.60:4445 mà client Minecraft phát ra khi mở thế giới.",
                13, Ui.TEXT_DIM);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 4);
        hlp.bottomMargin = Ui.dp(c, 14);
        root.addView(hint, hlp);

        startButton = Ui.button(c, "Bắt đầu dò tìm (10 giây)", Ui.ACCENT, Ui.TEXT);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        startButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startListen();
            }
        });
        root.addView(startButton, blp);

        status = Ui.text(c, "", 13, Ui.INFO);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(c, 14);
        root.addView(status, slp);

        root.addView(Ui.text(c, "LƯU Ý", 10, Ui.TEXT_FAINT, true));
        TextView note = Ui.text(c,
                "• Thiết bị phải cùng mạng Wi-Fi với máy đang mở thế giới LAN.\n"
                        + "• Bản thân client Minecraft đang mở thế giới trên máy tính cũng có thể xuất hiện trong kết quả (cùng IP máy).\n"
                        + "• Một số router chặn multicast — khi đó hãy dùng tab Quét LAN thay thế.",
                12, Ui.TEXT_DIM);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(c, 4);
        nlp.bottomMargin = Ui.dp(c, 14);
        root.addView(note, nlp);

        root.addView(Ui.text(c, "KẾT QUẢ", 10, Ui.TEXT_FAINT, true));
        resultArea = Ui.column(c);
        root.addView(resultArea);
    }

    public View getView() {
        return scroll;
    }

    private void startListen() {
        if (busy) {
            return;
        }
        busy = true;
        startButton.setEnabled(false);
        startButton.setAlpha(0.5f);
        startButton.setText("Đang lắng nghe...");
        resultArea.removeAllViews();
        status.setTextColor(Ui.INFO);
        status.setText("Đang lắng nghe multicast 224.0.2.60:4445 trong 10 giây... Hãy mở thế giới LAN ngay lúc này.");

        Async.io(new Runnable() {
            public void run() {
                final long t0 = System.currentTimeMillis();
                android.net.wifi.WifiManager.MulticastLock lock = null;
                try {
                    android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager)
                            activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                    if (wm != null) {
                        lock = wm.createMulticastLock("mcserverfinder");
                        lock.setReferenceCounted(false);
                        lock.acquire();
                    }
                } catch (Throwable ignored) {
                }
                List<LanWorldListener.LanWorld> worlds;
                try {
                    worlds = LanWorldListener.listen(10000, 500);
                } finally {
                    if (lock != null) {
                        try {
                            lock.release();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                final List<CheckResult> results = SubnetScanner.scanLanWorldsFrom(worlds, 1500);
                Async.main(new Runnable() {
                    public void run() {
                        busy = false;
                        startButton.setEnabled(true);
                        startButton.setAlpha(1f);
                        startButton.setText("Bắt đầu dò tìm (10 giây)");
                        resultArea.removeAllViews();
                        if (results.isEmpty()) {
                            status.setTextColor(Ui.TEXT_DIM);
                            status.setText("Không phát hiện thế giới LAN nào. Hãy thử lại trong khi mở \"Open to LAN\" trên Minecraft.");
                        } else {
                            status.setTextColor(Ui.ONLINE);
                            status.setText("Tìm thấy " + results.size() + " thế giới LAN. Chạm để kiểm tra chi tiết.");
                        }
                        for (int i = 0; i < results.size(); i++) {
                            final CheckResult r = results.get(i);
                            View card = ResultRenderer.render(activity, r);
                            card.setClickable(true);
                            card.setOnClickListener(new View.OnClickListener() {
                                public void onClick(View v) {
                                    activity.openCheckWithAddress(r.host + ":" + r.port);
                                }
                            });
                            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                            lp.bottomMargin = Ui.dp(activity, 10);
                            resultArea.addView(card, lp);
                        }
                    }
                });
            }
        });
    }
}
