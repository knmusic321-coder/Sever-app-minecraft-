package com.knmusic321.mcserverfinder.ui;

import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.HostPort;
import com.knmusic321.mcserverfinder.core.NetInfo;
import com.knmusic321.mcserverfinder.core.SubnetScanner;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Tab 2: Quét tìm server trong mạng LAN. */
public final class ScanTab {

    private final MainActivity activity;
    private final LinearLayout root;
    private final EditText networkInput;
    private final EditText portsInput;
    private final TextView scanLanButton;
    private final TextView scanRangeButton;
    private final TextView status;
    private final TextView resultTitle;
    private final LinearLayout resultArea;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private boolean busy = false;
    private List<String> detectedNets = new ArrayList<String>();

    public ScanTab(MainActivity activity) {
        this.activity = activity;
        Context c = activity;
        root = Ui.column(c);
        root.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 16));

        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(root);
        this.scroll = scroll;

        root.addView(Ui.text(c, "Quét mạng LAN", 20, Ui.TEXT, true));
        TextView hint = Ui.text(c, "Tìm server Minecraft Java đang mở trong cùng mạng Wi-Fi với điện thoại của bạn.",
                13, Ui.TEXT_DIM);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 4);
        hlp.bottomMargin = Ui.dp(c, 12);
        root.addView(hint, hlp);

        // Mạng phát hiện được
        detectedNets = NetInfo.describeLocalNetworks();
        LinearLayout card = Ui.card(c);
        card.addView(Ui.text(c, "MẠNG HIỆN TẠI", 10, Ui.TEXT_FAINT, true));
        if (detectedNets.isEmpty()) {
            card.addView(Ui.text(c, "Không phát hiện mạng IPv4 (Wi-Fi đang tắt?)", 13, Ui.WARN));
        } else {
            for (int i = 0; i < detectedNets.size(); i++) {
                card.addView(Ui.text(c, "• " + detectedNets.get(i), 13, Ui.TEXT));
            }
        }
        root.addView(card);

        // Ô nhập dải mạng
        root.addView(Ui.text(c, "Dải mạng cần quét", 12, Ui.TEXT_DIM, true));
        networkInput = new EditText(c);
        networkInput.setTextColor(Ui.TEXT);
        networkInput.setHintTextColor(Ui.TEXT_FAINT);
        networkInput.setTextSize(15);
        networkInput.setSingleLine(true);
        networkInput.setBackground(Ui.roundedStroke(Ui.BG_DARK, Ui.STROKE, 10, 1, c));
        networkInput.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
        if (!detectedNets.isEmpty()) {
            // Lấy tiền tố /24 từ mạng đầu tiên
            List<NetInfo.LocalNetwork> nets = NetInfo.localNetworks();
            if (!nets.isEmpty()) {
                networkInput.setText(nets.get(0).prefix24 + ".0/24");
            }
        } else {
            networkInput.setText("192.168.1.0/24");
        }
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(c, 6);
        root.addView(networkInput, nlp);
        root.addView(Ui.text(c, "Hỗ trợ: 192.168.1.0/24  •  192.168.1.10-60  •  192.168.1 (cả /24)", 11, Ui.TEXT_FAINT));

        // Cổng
        LinearLayout portsRow = Ui.row(c);
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        prlp.topMargin = Ui.dp(c, 12);
        TextView pLabel = Ui.text(c, "Cổng: ", 13, Ui.TEXT_DIM, true);
        portsRow.addView(pLabel);
        portsInput = new EditText(c);
        portsInput.setTextColor(Ui.TEXT);
        portsInput.setTextSize(14);
        portsInput.setSingleLine(true);
        portsInput.setInputType(InputType.TYPE_CLASS_TEXT);
        portsInput.setText("25565,25566,19132");
        portsInput.setHintTextColor(Ui.TEXT_FAINT);
        portsInput.setBackground(Ui.roundedStroke(Ui.BG_DARK, Ui.STROKE, 10, 1, c));
        portsInput.setPadding(Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10), Ui.dp(c, 8));
        portsRow.addView(portsInput, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(portsRow, prlp);

        // Nút quét LAN nhanh
        scanLanButton = Ui.button(c, "Quét nhanh mạng LAN (chỉ cổng 25565)", Ui.ACCENT, Ui.TEXT);
        LinearLayout.LayoutParams b1lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        b1lp.topMargin = Ui.dp(c, 14);
        scanLanButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startScan(true);
            }
        });
        root.addView(scanLanButton, b1lp);

        // Nút quét theo dải/cổng tùy chọn
        scanRangeButton = Ui.button(c, "Quét theo dải & cổng ở trên", Ui.SURFACE_2, Ui.TEXT);
        LinearLayout.LayoutParams b2lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        b2lp.topMargin = Ui.dp(c, 8);
        scanRangeButton.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startScan(false);
            }
        });
        root.addView(scanRangeButton, b2lp);

        status = Ui.text(c, "", 13, Ui.INFO);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(c, 14);
        root.addView(status, slp);

        // Thanh tiến trình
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

        resultTitle = Ui.text(c, "KẾT QUẢ", 11, Ui.TEXT_FAINT, true);
        LinearLayout.LayoutParams rtlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rtlp.topMargin = Ui.dp(c, 16);
        root.addView(resultTitle, rtlp);

        resultArea = Ui.column(c);
        root.addView(resultArea);
    }

    private final ScrollView scroll;
    private final LinearLayout progressWrap;
    private final View progressFill;

    public View getView() {
        return scroll;
    }

    private void startScan(boolean quickLan) {
        if (busy) {
            // Đang quét: bấm lại để hủy
            cancelled.set(true);
            status.setText("Đang hủy...");
            return;
        }
        final List<String> hosts;
        final List<Integer> ports = new ArrayList<Integer>();
        final int threads;
        final int timeoutMs;

        if (quickLan) {
            List<NetInfo.LocalNetwork> nets = NetInfo.localNetworks();
            if (nets.isEmpty()) {
                Toast.makeText(activity, "Không tìm thấy mạng Wi-Fi/LAN", Toast.LENGTH_SHORT).show();
                return;
            }
            hosts = NetInfo.hostsIn24(nets.get(0).prefix24);
            ports.add(Integer.valueOf(25565));
            threads = 48;
            timeoutMs = 800;
        } else {
            hosts = NetInfo.parseRange(networkInput.getText().toString());
            if (hosts.isEmpty()) {
                status.setTextColor(Ui.OFFLINE);
                status.setText("Dải mạng không hợp lệ. Ví dụ: 192.168.1.0/24 hoặc 192.168.1.10-60");
                return;
            }
            String pRaw = portsInput.getText().toString();
            String[] parts = pRaw.split("[,\\s]+");
            for (int i = 0; i < parts.length; i++) {
                String p = parts[i].trim();
                if (p.length() == 0) {
                    continue;
                }
                try {
                    int v = Integer.parseInt(p);
                    if (HostPort.isValidPort(v) && !ports.contains(Integer.valueOf(v))) {
                        ports.add(Integer.valueOf(v));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            if (ports.isEmpty()) {
                ports.add(Integer.valueOf(25565));
            }
            threads = 64;
            timeoutMs = 600;
        }

        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(networkInput.getWindowToken(), 0);
        }

        busy = true;
        cancelled.set(false);
        scanLanButton.setEnabled(false);
        scanLanButton.setAlpha(0.5f);
        scanRangeButton.setText("Đang quét... (chạm để hủy)");
        resultArea.removeAllViews();
        resultTitle.setText("KẾT QUẢ (đang quét...)");
        status.setTextColor(Ui.INFO);
        status.setText("Đang quét " + hosts.size() + " địa chỉ × " + ports.size() + " cổng...");
        progressWrap.setVisibility(View.VISIBLE);
        setProgress(0f);

        final int[] coveredRef = new int[1];
        Async.io(new Runnable() {
            public void run() {
                final long start = System.currentTimeMillis();
                SubnetScanner.scan(hosts, ports, threads, timeoutMs, cancelled, new SubnetScanner.Callback() {
                    private long lastUi = 0;

                    public void onProgress(int done, int total, int found) {
                        coveredRef[0] = done;
                        long now = System.currentTimeMillis();
                        if (now - lastUi < 120 && done < total) {
                            return;
                        }
                        lastUi = now;
                        final float frac = (float) done / (float) total;
                        final int fDone = done;
                        final int fTotal = total;
                        final int fFound = found;
                        final long elapsed = now - start;
                        Async.main(new Runnable() {
                            public void run() {
                                if (!busy) {
                                    return;
                                }
                                setProgress(frac);
                                status.setText("Đã quét " + fDone + "/" + fTotal + " (" + (int) (frac * 100)
                                        + "%)  •  Tìm thấy " + fFound + "  •  " + (elapsed / 1000) + " giây");
                            }
                        });
                    }

                    public void onFound(final CheckResult r) {
                        // ♡ đỏ nếu đích này đã từng quét ở lần trước (nhưng lần này VẪN quét lại)
                        final boolean prev = activity.getScannedStore().wasScanned(r.host, r.port);
                        r.source = "Quét mạng";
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
                        Async.main(new Runnable() {
                            public void run() {
                                resultArea.addView(buildFoundCard(r, prev, found));
                                resultTitle.setText("KẾT QUẢ (" + resultArea.getChildCount() + ")");
                            }
                        });
                    }
                });
                final int totalTargets = hosts.size() * ports.size();
                // Ghi nhớ host đã quét (cho ♡ ở lần sau) — CHỈ khi quét đủ; KHÔNG dùng để bỏ sót lần sau
                if (!cancelled.get()) {
                    try {
                        for (int i = 0; i < hosts.size(); i++) {
                            activity.getScannedStore().markPorts(hosts.get(i), ports);
                        }
                    } catch (Throwable ignored) {
                    }
                }
                final int coveredFinal = cancelled.get() ? Math.min(coveredRef[0], totalTargets) : totalTargets;
                Async.main(new Runnable() {
                    public void run() {
                        boolean wasCancelled = cancelled.get();
                        busy = false;
                        scanLanButton.setEnabled(true);
                        scanLanButton.setAlpha(1f);
                        scanRangeButton.setText("Quét theo dải & cổng ở trên");
                        progressWrap.setVisibility(View.GONE);
                        int n = resultArea.getChildCount();
                        resultTitle.setText("KẾT QUẢ (" + n + ")");
                        long secs = (System.currentTimeMillis() - start) / 1000;
                        String coverage = "đã quét " + coveredFinal + "/" + totalTargets + " đích (IP × cổng)"
                                + (coveredFinal >= totalTargets ? " — đủ 100%, không bỏ sót" : "");
                        if (wasCancelled) {
                            status.setTextColor(Ui.WARN);
                            status.setText("Đã hủy sau " + secs + " giây — " + coverage + " · tìm thấy " + n + " server.");
                        } else if (n == 0) {
                            status.setTextColor(Ui.TEXT_DIM);
                            status.setText("Hoàn tất sau " + secs + " giây — " + coverage
                                    + ", không tìm thấy server Minecraft Java nào.");
                        } else {
                            status.setTextColor(Ui.ONLINE);
                            status.setText("Hoàn tất sau " + secs + " giây — " + coverage + " · tìm thấy " + n
                                    + " server. Chạm vào kết quả để kiểm tra chi tiết.");
                        }
                    }
                });
            }
        });
    }

    private void setProgress(float frac) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) progressFill.getLayoutParams();
        lp.width = 0;
        lp.weight = Math.max(0.0001f, Math.min(1f, frac));
        progressFill.setLayoutParams(lp);
    }

    private View buildFoundCard(final CheckResult r, boolean scannedBefore, boolean found) {
        View card = ResultRenderer.render(activity, r, scannedBefore, found,
                activity.getCopiedStore().wasCopied(r.host, r.port), activity.copyMarkListener());
        card.setClickable(true);
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                activity.openCheckWithAddress(r.host + (r.port != 25565 ? ":" + r.port : ""));
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(activity, 10);
        card.setLayoutParams(lp);
        return card;
    }
}
