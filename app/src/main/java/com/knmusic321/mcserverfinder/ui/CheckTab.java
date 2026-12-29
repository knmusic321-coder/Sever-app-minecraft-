package com.knmusic321.mcserverfinder.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.HostPort;
import com.knmusic321.mcserverfinder.core.ServerPinger;
import com.knmusic321.mcserverfinder.core.Whitelist;
import com.knmusic321.mcserverfinder.data.HistoryStore;

/** Tab 1: Kiểm tra một server Minecraft Java theo địa chỉ. */
public final class CheckTab {

    private final MainActivity activity;
    private final LinearLayout root;
    private final ScrollView scroll;
    private final EditText input;
    private final TextView button;
    private final TextView status;
    private final LinearLayout resultArea;
    private boolean busy = false;

    public CheckTab(MainActivity activity) {
        this.activity = activity;
        Context c = activity;
        root = Ui.column(c);
        root.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 16));

        scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(root);

        // Tiêu đề
        root.addView(Ui.text(c, "Kiểm tra server", 20, Ui.TEXT, true));
        TextView hint = Ui.text(c, "Nhập địa chỉ server Minecraft Java, ví dụ: play.hypixel.net hoặc 192.168.1.10:25565",
                13, Ui.TEXT_DIM);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(c, 4);
        hlp.bottomMargin = Ui.dp(c, 12);
        root.addView(hint, hlp);

        // Ô nhập + nút
        LinearLayout inputRow = Ui.row(c);
        input = new EditText(c);
        input.setHint("Địa chỉ server (host hoặc host:port)");
        input.setHintTextColor(Ui.TEXT_FAINT);
        input.setTextColor(Ui.TEXT);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setImeOptions(EditorInfo.IME_ACTION_GO);
        input.setBackground(Ui.roundedStroke(Ui.BG_DARK, Ui.STROKE, 10, 1, c));
        input.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                startCheck();
                return true;
            }
        });
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        inputRow.addView(input, ilp);

        button = Ui.button(c, "Kiểm tra", Ui.ACCENT, Ui.TEXT);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = Ui.dp(c, 8);
        button.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startCheck();
            }
        });
        inputRow.addView(button, blp);
        root.addView(inputRow);

        // Nút nhanh
        LinearLayout quick = Ui.row(c);
        quick.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView q1 = quickChip(c, "LAN: 192.168.1.10");
        quick.addView(q1);
        TextView q2 = quickChip(c, "Hypixel");
        LinearLayout.LayoutParams q2lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        q2lp.leftMargin = Ui.dp(c, 8);
        quick.addView(q2, q2lp);
        TextView q3 = quickChip(c, "localhost");
        LinearLayout.LayoutParams q3lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        q3lp.leftMargin = Ui.dp(c, 8);
        quick.addView(q3, q3lp);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qlp.topMargin = Ui.dp(c, 10);
        root.addView(quick, qlp);

        status = Ui.text(c, "", 13, Ui.INFO);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(c, 14);
        root.addView(status, slp);

        resultArea = Ui.column(c);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(c, 10);
        root.addView(resultArea, rlp);

        // Lịch sử gần đây
        root.addView(Ui.text(c, "Lịch sử gần đây", 13, Ui.TEXT_FAINT, true));
        LinearLayout.LayoutParams hh = (LinearLayout.LayoutParams) root.getChildAt(root.getChildCount() - 1).getLayoutParams();
        hh.topMargin = Ui.dp(c, 20);
        hh.bottomMargin = Ui.dp(c, 8);
        HistoryStore store = activity.getHistory();
        java.util.List<HistoryStore.Entry> entries = store.list();
        if (entries.isEmpty()) {
            root.addView(Ui.text(c, "Chưa có lịch sử. Hãy kiểm tra một server để bắt đầu.", 13, Ui.TEXT_FAINT));
        } else {
            int max = Math.min(8, entries.size());
            for (int i = 0; i < max; i++) {
                final HistoryStore.Entry e = entries.get(i);
                View row = ResultRenderer.renderHistoryRow(c, e,
                        activity.getScannedStore().wasScanned(e.host, e.port),
                        activity.getFoundStore().isFound(e.host, e.port),
                        activity.getCopiedStore().wasCopied(e.host, e.port),
                        activity.copyMarkListener(),
                        null,
                        new ResultRenderer.WhitelistToggleListener() {
                            public void onWhitelistChanged(String host, int port, int wl) {
                                activity.getHistory().setWhitelist(host, port, wl);
                                Toast.makeText(activity,
                                        "Đã ghi chú " + host + ":" + port + " — " + Whitelist.label(wl),
                                        Toast.LENGTH_SHORT).show();
                            }
                        },
                        new View.OnClickListener() {
                            public void onClick(View v) {
                                input.setText(e.host + (e.port != 25565 ? ":" + e.port : ""));
                                input.setSelection(input.getText().length());
                                startCheck();
                            }
                        }, new View.OnLongClickListener() {
                            public boolean onLongClick(View v) {
                                InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                                if (imm != null) {
                                    imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
                                }
                                copyToClipboard(e.host + (e.port != 25565 ? ":" + e.port : ""));
                                return true;
                            }
                        });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = Ui.dp(c, 8);
                root.addView(row, lp);
            }
        }

        root.addView(Ui.text(c, "Mẹo: chạm 📋 để sao chép địa chỉ (tự đánh dấu \"đay sao chép\") • chạm chip 🔒/🔓 để ghi chú whitelist • chạm giữ để sao chép địa chỉ.",
                11, Ui.TEXT_FAINT));
    }

    public View getView() {
        return scroll;
    }

    /** Điền sẵn địa chỉ và tự kiểm tra (dùng khi bấm từ tab khác). */
    public void setAddressAndCheck(String address) {
        if (address == null) {
            return;
        }
        input.setText(address);
        input.setSelection(input.getText().length());
        startCheck();
    }

    private TextView quickChip(final Context c, final String text) {
        TextView chip = Ui.text(c, text, 12, Ui.INFO, true);
        chip.setPadding(Ui.dp(c, 10), Ui.dp(c, 5), Ui.dp(c, 10), Ui.dp(c, 5));
        chip.setBackground(Ui.roundedStroke(0x1A64B5F6, 0x4464B5F6, 20, 1, c));
        chip.setClickable(true);
        chip.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (text.startsWith("LAN")) {
                    java.util.List<com.knmusic321.mcserverfinder.core.NetInfo.LocalNetwork> nets =
                            com.knmusic321.mcserverfinder.core.NetInfo.localNetworks();
                    if (nets.isEmpty()) {
                        Toast.makeText(c, "Không tìm thấy mạng LAN", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    input.setText(nets.get(0).prefix24 + ".10");
                } else if (text.equals("Hypixel")) {
                    input.setText("mc.hypixel.net");
                } else {
                    input.setText(text);
                }
                input.setSelection(input.getText().length());
                startCheck();
            }
        });
        return chip;
    }

    private void startCheck() {
        if (busy) {
            return;
        }
        final String raw = input.getText().toString().trim();
        if (raw.length() == 0) {
            status.setText("Vui lòng nhập địa chỉ server.");
            return;
        }
        final HostPort hp = HostPort.parse(raw);
        if (hp == null) {
            status.setText("Địa chỉ không hợp lệ. Ví dụ đúng: play.hypixel.net hoặc 192.168.1.10:25565");
            return;
        }
        // Ẩn bàn phím
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        }
        busy = true;
        button.setEnabled(false);
        button.setAlpha(0.5f);
        button.setText("Đang kiểm tra...");
        resultArea.removeAllViews();
        status.setText("Bắt đầu kiểm tra " + hp.host + (hp.explicitPort > 0 ? ":" + hp.explicitPort : "") + "...");
        status.setTextColor(Ui.INFO);

        Async.io(new Runnable() {
            public void run() {
                final CheckResult r = ServerPinger.ping(hp.host, hp.explicitPort, 5000, new ServerPinger.Listener() {
                    public void onStep(String msg, CheckResult partial) {
                        final String m = msg;
                        Async.main(new Runnable() {
                            public void run() {
                                status.setText(m);
                            }
                        });
                    }
                });
                Async.main(new Runnable() {
                    public void run() {
                        busy = false;
                        button.setEnabled(true);
                        button.setAlpha(1f);
                        button.setText("Kiểm tra");
                        // ✅️ CHỈ đánh dấu nếu server ĐÃ TỪNG tìm thấy ở lần trước —
                        // xem bộ nhớ ẩn có trùng không; lần đầu tìm thấy KHÔNG đánh dấu.
                        final boolean found = r.online && activity.getFoundStore().isFound(r.host, r.port);
                        // Vẫn lưu vào bộ nhớ ẩn để lần sau quét trúng đánh dấu ✅️
                        try {
                            if (r.online) {
                                activity.getFoundStore().markFound(r.host, r.port);
                            }
                        } catch (Throwable ignored) {
                        }
                        // Lưu vào Lịch sử trước khi vẽ thẻ — icon sao chép trên thẻ có thể đánh dấu ngay
                        activity.getHistory().add(r);
                        resultArea.removeAllViews();
                        resultArea.addView(ResultRenderer.render(activity, r,
                                activity.getScannedStore().wasScanned(r.host, r.port),
                                found, activity.getCopiedStore().wasCopied(r.host, r.port),
                                activity.copyMarkListener()));
                        if (r.online) {
                            status.setText("Kiểm tra hoàn tất — server ONLINE" + (found ? " ✅️ đã xác thực" : ""));
                            status.setTextColor(Ui.ONLINE);
                        } else {
                            status.setText("Kiểm tra hoàn tất — không kết nối được");
                            status.setTextColor(Ui.OFFLINE);
                        }
                    }
                });
            }
        });
    }

    private void copyToClipboard(String s) {
        try {
            Ui.copyToClipboard(activity, "server", s);
        } catch (Throwable ignored) {
        }
    }
}
