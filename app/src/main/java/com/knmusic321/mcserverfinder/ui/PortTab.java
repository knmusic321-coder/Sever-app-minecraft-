package com.knmusic321.mcserverfinder.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.HostPort;
import com.knmusic321.mcserverfinder.core.PortScanner;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tab "Quét cổng": quét một dải / danh sách cổng trên một địa chỉ để tìm server Minecraft.
 * KHÔNG giới hạn số cổng (tối đa toàn bộ 1–65535). Có log tiến độ, chạm để dừng,
 * và mọi server tìm được lưu ngay vào Lịch sử.
 */
public final class PortTab {

    private final MainActivity activity;
    private final LinearLayout root;
    private final ScrollView scroll;
    private final EditText hostInput;
    private final EditText rangeInput;
    private final TextView scanButton;
    private final TextView status;
    private final LinearLayout progressWrap;
    private final View progressFill;
    private final TextView logView;
    private final TextView resultTitle;
    private final LinearLayout resultArea;
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private boolean busy = false;

    private final StringBuffer logBuffer = new StringBuffer();
    private final AtomicBoolean logFlushScheduled = new AtomicBoolean(false);
    private final AtomicInteger foundTotal = new AtomicInteger(0);
    private final AtomicInteger doneCount = new AtomicInteger(0);
    private volatile int totalPorts = 0;
    private final AtomicBoolean lastFracInit = new AtomicBoolean(false);
    private float lastFrac = -1f;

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
        TextView hint = Ui.text(c, "Quét ĐỦ TỪNG cổng trong dải trên một địa chỉ (không giới hạn số cổng, tới toàn bộ 1–65535), "
                        + "không bỏ sót — kể cả cổng đã quét ở lần trước vẫn quét lại. Cổng đã từng quét mà nay tìm thấy "
                        + "server sẽ có dấu ♡ MÀU ĐỎ; server đã từng TÌM THẤY ONLINE (xác thực) có dấu ✅️ MÀU XANH.\n"
                        + "CƠ CHẾ DẢI CỔNG: một dải (ví dụ 25560-25575) CHỈ được coi là ĐÃ QUÉT THỰC SỰ khi có ÍT NHẤT 1 cổng "
                        + "trong dải hoạt động — không tìm thấy cổng hoạt động nào thì dải chưa được xác thực.",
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

        root.addView(Ui.text(c, "Dải cổng (ví dụ 31000-39900, 25565,25566, 1-65535)", 12, Ui.TEXT_DIM, true));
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

        logView = new TextView(c);
        logView.setText("");
        logView.setTextSize(10);
        logView.setTextColor(0xFF9FD8B0);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setLineSpacing(Ui.dp(c, 1), 1f);
        logView.setBackground(Ui.roundedStroke(0xFF0B1016, Ui.STROKE, 10, 1, c));
        logView.setPadding(Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8), Ui.dp(c, 8));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        llp.topMargin = Ui.dp(c, 10);
        root.addView(logView, llp);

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

    // ---------------- LOG ----------------

    private void appendLog(String line) {
        if (line == null) {
            return;
        }
        synchronized (logBuffer) {
            if (logBuffer.length() > 0) {
                logBuffer.append('\n');
            }
            logBuffer.append(line);
            if (logBuffer.length() > 60000) {
                int cut = logBuffer.indexOf("\n", Math.max(0, logBuffer.length() - 20000));
                if (cut > 0) {
                    logBuffer.delete(0, cut + 1);
                }
            }
        }
        if (logFlushScheduled.compareAndSet(false, true)) {
            Async.main(new Runnable() {
                public void run() {
                    logFlushScheduled.set(false);
                    synchronized (logBuffer) {
                        logView.setText(logBuffer.toString());
                    }
                }
            });
        }
    }

    // ---------------- QUÉT ----------------

    /**
     * Phân tích chuỗi cổng: hỗ trợ "a-b", "p1,p2,p3", kết hợp "25565, 31000-31010".
     * Trả về danh sách cổng (không trùng, giữ thứ tự); rỗng nếu không hợp lệ.
     */
    public static List<Integer> parsePorts(String raw) {
        List<Integer> rawPorts = new ArrayList<Integer>();
        if (raw == null) {
            return rawPorts;
        }
        String[] parts = raw.split(",");
        for (int i = 0; i < parts.length; i++) {
            String seg = parts[i].trim();
            if (seg.length() == 0) {
                continue;
            }
            if (seg.indexOf('-') > 0) {
                String[] ab = seg.split("-");
                int a;
                int b;
                try {
                    a = Integer.parseInt(ab[0].trim());
                    b = Integer.parseInt(ab[1].trim());
                } catch (NumberFormatException e) {
                    return new ArrayList<Integer>();
                }
                if (!HostPort.isValidPort(a) || !HostPort.isValidPort(b)) {
                    return new ArrayList<Integer>();
                }
                int lo = Math.min(a, b);
                int hi = Math.max(a, b);
                for (int p = lo; p <= hi; p++) {
                    rawPorts.add(Integer.valueOf(p));
                }
            } else {
                int p;
                try {
                    p = Integer.parseInt(seg);
                } catch (NumberFormatException e) {
                    return new ArrayList<Integer>();
                }
                if (!HostPort.isValidPort(p)) {
                    return new ArrayList<Integer>();
                }
                rawPorts.add(Integer.valueOf(p));
            }
        }
        // loại trùng giữ thứ tự
        List<Integer> uniq = new ArrayList<Integer>();
        boolean[] seen = new boolean[65536];
        for (int i = 0; i < rawPorts.size(); i++) {
            int p = rawPorts.get(i).intValue();
            if (!seen[p]) {
                seen[p] = true;
                uniq.add(Integer.valueOf(p));
            }
        }
        return uniq;
    }

    private void startScan() {
        if (busy) {
            cancelled.set(true);
            status.setText("Đang dừng...");
            return;
        }
        final HostPort hp = HostPort.parse(hostInput.getText().toString());
        if (hp == null || !HostPort.isValidHost(hp.host)) {
            status.setTextColor(Ui.OFFLINE);
            status.setText("Địa chỉ không hợp lệ.");
            return;
        }
        final List<Integer> ports = parsePorts(rangeInput.getText().toString());
        if (ports.isEmpty()) {
            status.setTextColor(Ui.OFFLINE);
            status.setText("Dải cổng không hợp lệ. Ví dụ: 25560-25575 hoặc 25565,25566 hoặc 31000-39900");
            return;
        }
        final int total = ports.size();
        totalPorts = total;

        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(hostInput.getWindowToken(), 0);
        }

        busy = true;
        cancelled.set(false);
        foundTotal.set(0);
        doneCount.set(0);
        lastFrac = -1f;
        synchronized (logBuffer) {
            logBuffer.setLength(0);
        }
        logView.setText("(bắt đầu quét " + total + " cổng trên " + hp.host + "...)");
        scanButton.setText("Đang quét... (chạm để DỪNG)");
        scanButton.setBackground(Ui.rounded(Ui.SURFACE_2, 10, activity));
        resultArea.removeAllViews();
        resultTitle.setText("KẾT QUẢ (đang quét...)");
        status.setTextColor(Ui.INFO);
        status.setText("Đang quét " + total + " cổng trên " + hp.host + "...");
        progressWrap.setVisibility(View.VISIBLE);
        setProgress(0f);

        Async.io(new Runnable() {
            public void run() {
                final long t0 = System.currentTimeMillis();
                final long[] lastProgressLog = new long[] { 0L };
                List<CheckResult> found = PortScanner.scanPorts(hp.host, ports, 128, 1000, cancelled,
                        new PortScanner.Callback() {
                            public void onProgress(int done, int totalAll, int foundCount) {
                                doneCount.set(done);
                                long now = System.currentTimeMillis();
                                if (now - lastProgressLog[0] >= 1500) {
                                    lastProgressLog[0] = now;
                                    appendLog("… đã quét " + done + "/" + total + " cổng · tìm thấy " + foundCount
                                            + " server · " + ((now - t0) / 1000) + " giây");
                                }
                                final float frac = total > 0 ? (float) done / (float) total : 0f;
                                if (frac - lastFrac < 0.002f && done < total) {
                                    return;
                                }
                                lastFrac = frac;
                                final int fd = done;
                                Async.main(new Runnable() {
                                    public void run() {
                                        if (!busy) {
                                            return;
                                        }
                                        setProgress(frac);
                                        status.setText("Đã quét " + fd + "/" + total + " cổng ("
                                                + (int) (frac * 100) + "%)  •  Tìm thấy " + foundTotal.get());
                                    }
                                });
                            }

                            public void onFound(final CheckResult r) {
                                foundTotal.incrementAndGet();
                                // ♡ đỏ nếu cổng này đã từng quét ở lần trước (nhưng lần này VẪN quét lại)
                                final boolean prev = activity.getScannedStore().wasScanned(r.host, r.port);
                                r.source = "Quét cổng";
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
                                appendLog("✔ ONLINE" + (prev ? " ♡" : "") + (found ? " ✅️" : "") + ": " + r.host + ":" + r.port + " · "
                                        + r.playersOnline + "/" + r.playersMax + " người chơi · " + r.latencyMs + "ms"
                                        + (r.versionName != null && r.versionName.length() > 0 ? " · " + r.versionName : "")
                                        + (prev ? " · ♡ đã từng quét" : ""));
                                Async.main(new Runnable() {
                                    public void run() {
                                        resultArea.addView(buildCard(r, prev, found));
                                        resultTitle.setText("KẾT QUẢ (" + resultArea.getChildCount() + ")");
                                    }
                                });
                            }
                        });
                final int count = found == null ? 0 : found.size();
                // CƠ CHẾ XÁC THỰC DẢI: một dải chỉ được coi là ĐÃ QUÉT THỰC SỰ khi có ÍT NHẤT 1 cổng hoạt động.
                // - Quét đủ + tìm thấy ≥1 server → mark toàn bộ dải (cho ♡ lần sau).
                // - Bị hủy + có tìm thấy → mark phần đã quét.
                // - KHÔNG tìm thấy cổng hoạt động nào → dải CHƯA được xác thực, KHÔNG mark (lần sau vẫn quét lại toàn bộ).
                boolean fullScan = !cancelled.get();
                boolean validated = count > 0;
                int covered = (fullScan && validated) ? total
                        : (cancelled.get() && validated ? Math.min(doneCount.get(), total) : 0);
                try {
                    if (covered > 0) {
                        activity.getScannedStore().markPorts(hp.host,
                                new ArrayList<Integer>(ports.subList(0, Math.min(covered, ports.size()))));
                    }
                } catch (Throwable ignored) {
                }
                if (validated) {
                    appendLog("■ Kết thúc: đã quét " + covered + "/" + total + " cổng"
                            + (covered >= total ? " (đủ 100%, không bỏ sót)" : "") + " · " + count
                            + " server online (đã lưu vào Lịch sử, đánh dấu ✅️ xác thực)");
                } else {
                    appendLog("■ Kết thúc: đã kiểm tra " + total + "/" + total + " cổng, KHÔNG tìm thấy cổng hoạt động nào — "
                            + "dải chưa được xác thực (cần ít nhất 1 cổng trong dải hoạt động để quét thực sự)");
                }
                final int coveredFinal = covered;
                Async.main(new Runnable() {
                    public void run() {
                        boolean wasCancelled = cancelled.get();
                        busy = false;
                        scanButton.setText("Quét cổng");
                        scanButton.setBackground(Ui.rounded(Ui.ACCENT, 10, activity));
                        progressWrap.setVisibility(View.GONE);
                        resultTitle.setText("KẾT QUẢ (" + resultArea.getChildCount() + ")");
                        long secs = (System.currentTimeMillis() - t0) / 1000;
                        if (wasCancelled) {
                            status.setTextColor(Ui.WARN);
                            status.setText("Đã dừng sau " + secs + " giây — đã quét " + coveredFinal + "/" + total
                                    + " cổng · tìm thấy " + count + " server (đã lưu vào Lịch sử).");
                        } else if (count == 0) {
                            status.setTextColor(Ui.TEXT_DIM);
                            status.setText("Hoàn tất sau " + secs + " giây — đã kiểm tra " + total + "/" + total
                                    + " cổng nhưng KHÔNG tìm thấy cổng hoạt động nào; dải chưa được xác thực "
                                    + "(cần ít nhất 1 cổng trong dải hoạt động để quét thực sự).");
                        } else {
                            status.setTextColor(Ui.ONLINE);
                            status.setText("Hoàn tất sau " + secs + " giây — đã quét " + total + "/" + total
                                    + " cổng (đủ 100%, không bỏ sót) · tìm thấy " + count
                                    + " server (đã lưu vào Lịch sử, đánh dấu ✅️ xác thực).");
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

    private View buildCard(final CheckResult r, boolean scannedBefore, boolean found) {
        View card = ResultRenderer.render(activity, r, scannedBefore, found,
                activity.getCopiedStore().wasCopied(r.host, r.port), activity.copyMarkListener());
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
