package com.knmusic321.mcserverfinder.ui;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.HostPort;
import com.knmusic321.mcserverfinder.core.PortScanner;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Tab 4: Quét một dải cổng trên một host để tìm server Minecraft. */
public final class PortTab {

    private final MainActivity activity;
    private final LinearLayout root;
    private final ScrollView scroll;
    private final EditText hostInput;
    private final EditText rangeInput;
    private final TextView scanButton;
    private final TextView status;
    private final TextView resultTitle;
    private final LinearLayout resultArea;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private boolean busy = false;

    public PortTab(MainActivity activity) {
        this.activity = activity;
        Context c = activity;
        root = Ui.column(c);
        root.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 16));

        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(root);

        root.addView(Ui.text(c, "Quét cổng", 20, Ui.TEXT, true));
        TextView hint = Ui.text(c, "Quét nhiều cổng trên một địa chỉ để tìm nhiều server Minecraft (ví dụ khi máy chạy nhiều server hoặc dùng cổng khác 25565).",
                13, Ui.TEXT_DIM);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 4);
        hlp.bottomMargin = Ui.dp(c, 12);
        root.addView(hint, hlp);

        root.addView(Ui.text(c, "Địa chỉ (host hoặc IP)", 12, Ui.TEXT_DIM, true));
        hostInput = new EditText(c);
        hostInput.setTextColor(Ui.TEXT);
        hostInput.setHintTextColor(Ui.TEXT_FAINT);
        hostInput.setText("192.168.1.10");
        hostInput.setTextSize(15);
        hostInput.setSingleLine(true);
        hostInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        hostInput.setBackground(Ui.roundedStroke(Ui.BG_DARK, Ui.STROKE, 10, 1, c));
        hostInput.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp1.topMargin = Ui.dp(c, 6);
        lp1.bottomMargin = Ui.dp(c, 12);
        root.addView(hostInput, lp1);

        root.addView(Ui.text(c, "Dải cổng (ví dụ 25500-25600 hoặc 25565,25566)", 12, Ui.TEXT_DIM, true));
        rangeInput = new EditText(c);
        rangeInput.setTextColor(Ui.TEXT);
        rangeInput.setHintTextColor(Ui.TEXT_FAINT);
        rangeInput.setText("25560-25575");
        rangeInput.setTextSize(15);
        rangeInput.setSingleLine(true);
        rangeInput.setInputType(InputType.TYPE_CLASS_TEXT);
        rangeInput.setBackground(Ui.roundedStroke(Ui.BG_DARK, Ui.STROKE, 10, 1, c));
        rangeInput.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp2.topMargin = Ui.dp(c, 6);
        lp2.bottomMargin = Ui.dp(c, 14);
        root.addView(rangeInput, lp2);

        scanButton = Ui.button(c, "Quét cổng", Ui.ACCENT, Ui.TEXT);
        scanButton.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        scanButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startScan();
            }
        });
        root.addView(scanButton);

        status = Ui.text(c, "", 13, Ui.INFO);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(c, 14);
        root.addView(status, slp);

        resultTitle = Ui.text(c, "KẾT QUẢ", 11, Ui.TEXT_FAINT, true);
        LinearLayout.LayoutParams rtlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rtlp.topMargin = Ui.dp(c, 16);
        root.addView(resultTitle, rtlp);
        resultArea = Ui.column(c);
        root.addView(resultArea);
    }

    public View getView() {
        return scroll;
    }

    private void startScan() {
        if (busy) {
            cancelled.set(true);
            status.setText("Đang hủy...");
            return;
        }
        final HostPort hp = HostPort.parse(hostInput.getText().toString());
        if (hp == null || !HostPort.isValidHost(hp.host)) {
            status.setTextColor(Ui.OFFLINE);
            status.setText("Địa chỉ không hợp lệ.");
            return;
        }
        final int startPort;
        final int endPort;
        String raw = rangeInput.getText().toString().trim();
        try {
            if (raw.indexOf('-') > 0) {
                String[] p = raw.split("-");
                startPort = Integer.parseInt(p[0].trim());
                endPort = Integer.parseInt(p[1].trim());
            } else if (raw.indexOf(',') >= 0) {
                String[] p = raw.split(",");
                startPort = Integer.parseInt(p[0].trim());
                endPort = Integer.parseInt(p[p.length - 1].trim());
            } else {
                startPort = Integer.parseInt(raw);
                endPort = startPort;
            }
        } catch (Throwable t) {
            status.setTextColor(Ui.OFFLINE);
            status.setText("Dải cổng không hợp lệ. Ví dụ: 25560-25575");
            return;
        }
        if (!HostPort.isValidPort(startPort) || !HostPort.isValidPort(endPort)) {
            status.setTextColor(Ui.OFFLINE);
            status.setText("Cổng phải nằm trong khoảng 1-65535.");
            return;
        }
        final int lo = Math.min(startPort, endPort);
        final int hi = Math.max(startPort, endPort);
        if (hi - lo + 1 > 2000) {
            status.setTextColor(Ui.OFFLINE);
            status.setText("Dải quá rộng (" + (hi - lo + 1) + " cổng). Tối đa 2000 cổng mỗi lần quét.");
            return;
        }

        busy = true;
        cancelled.set(false);
        scanButton.setText("Đang quét... (chạm để hủy)");
        resultArea.removeAllViews();
        resultTitle.setText("KẾT QUẢ (đang quét...)");
        status.setTextColor(Ui.INFO);
        status.setText("Đang quét " + (hi - lo + 1) + " cổng trên " + hp.host + "...");

        Async.io(new Runnable() {
            public void run() {
                final long t0 = System.currentTimeMillis();
                List<CheckResult> found = PortScanner.scan(hp.host, lo, hi, 32, 400, cancelled, new PortScanner.Callback() {
                    private long lastUi = 0;

                    public void onProgress(int done, int total, int foundCount) {
                        long now = System.currentTimeMillis();
                        if (now - lastUi < 150 && done < total) {
                            return;
                        }
                        lastUi = now;
                        final int fd = done;
                        final int ft = total;
                        final int ff = foundCount;
                        Async.main(new Runnable() {
                            public void run() {
                                status.setText("Đã quét " + fd + "/" + ft + " cổng  •  Tìm thấy " + ff);
                            }
                        });
                    }

                    public void onFound(final CheckResult r) {
                        Async.main(new Runnable() {
                            public void run() {
                                resultArea.addView(buildCard(r));
                                resultTitle.setText("KẾT QUẢ (" + resultArea.getChildCount() + ")");
                            }
                        });
                    }
                });
                final int count = found == null ? 0 : found.size();
                Async.main(new Runnable() {
                    public void run() {
                        boolean wasCancelled = cancelled.get();
                        busy = false;
                        scanButton.setText("Quét cổng");
                        resultTitle.setText("KẾT QUẢ (" + resultArea.getChildCount() + ")");
                        long secs = (System.currentTimeMillis() - t0) / 1000;
                        if (wasCancelled) {
                            status.setTextColor(Ui.WARN);
                            status.setText("Đã hủy sau " + secs + " giây. Tìm thấy " + count + " server.");
                        } else if (count == 0) {
                            status.setTextColor(Ui.TEXT_DIM);
                            status.setText("Hoàn tất sau " + secs + " giây — không tìm thấy server Minecraft nào trong dải cổng này.");
                        } else {
                            status.setTextColor(Ui.ONLINE);
                            status.setText("Hoàn tất sau " + secs + " giây — tìm thấy " + count + " server.");
                        }
                    }
                });
            }
        });
    }

    private View buildCard(final CheckResult r) {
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
        card.setLayoutParams(lp);
        return card;
    }
}
