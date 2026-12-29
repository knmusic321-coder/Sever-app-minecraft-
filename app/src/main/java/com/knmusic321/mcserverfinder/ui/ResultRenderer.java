package com.knmusic321.mcserverfinder.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.knmusic321.mcserverfinder.core.CheckResult;
import com.knmusic321.mcserverfinder.core.MotdFormatter;
import com.knmusic321.mcserverfinder.core.Whitelist;
import com.knmusic321.mcserverfinder.data.HistoryStore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Dựng thẻ hiển thị kết quả kiểm tra server (dùng lại cho kết quả trong tab Kiểm tra và Lịch sử). */
public final class ResultRenderer {

    /** Callback khi người dùng chạm chip ghi chú whitelist trên một hàng lịch sử. */
    public interface WhitelistToggleListener {
        /** @param newWhitelist 1=CÓ, 0=KHÔNG, 2=Chưa rõ */
        void onWhitelistChanged(String host, int port, int newWhitelist);
    }

    /** Callback khi người dùng chạm icon sao chép — dùng để tự động đánh dấu "đay sao chép". */
    public interface CopyMarkListener {
        void onCopied(String host, int port);
    }

    /** Callback khi người dùng chạm nút 🗑 xóa một server khỏi Lịch sử. */
    public interface DeleteListener {
        void onDelete(String host, int port);
    }

    private ResultRenderer() {
    }

    /** Dựng thẻ kết quả đầy đủ (không biết ♡/✅️). */
    public static View render(Context c, final CheckResult r) {
        return render(c, r, false, false, false, null);
    }

    /** Dựng thẻ kết quả đầy đủ. */
    public static View render(Context c, final CheckResult r, boolean scannedBefore, boolean found) {
        return render(c, r, scannedBefore, found, false, null);
    }

    /**
     * Dựng thẻ kết quả đầy đủ.
     *
     * @param scannedBefore cổng này đã từng được quét ở lần trước → tiền tố ♡ MÀU ĐỎ
     * @param found         server này đã từng được TÌM THẤY ONLINE ở LẦN TRƯỚC (đã có trong bộ nhớ ẩn)
     *                      → tiền tố ✅️ MÀU XANH (lần đầu tìm thấy KHÔNG đánh dấu)
     * @param wasCopied     server này đã từng được sao chép → hiện dòng chữ "đay sao chép"
     * @param copyMark      callback khi chạm icon sao chép (đánh dấu "đay sao chép"); có thể null
     */
    public static View render(Context c, final CheckResult r, boolean scannedBefore, boolean found,
                              boolean wasCopied, CopyMarkListener copyMark) {
        LinearLayout card = Ui.card(c);
        card.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // ---- Hàng tiêu đề: chấm trạng thái + host:port + nhãn ----
        LinearLayout head = Ui.row(c);

        View dot = new View(c);
        dot.setBackground(Ui.circle(r.online ? Ui.ONLINE : Ui.OFFLINE));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(Ui.dp(c, 10), Ui.dp(c, 10));
        dotLp.rightMargin = Ui.dp(c, 8);
        head.addView(dot, dotLp);

        TextView hostView = Ui.text(c,
                (scannedBefore ? "♡ " : "") + (found ? "✅️ " : "") + r.host + ":" + r.port, 16,
                found ? Ui.ONLINE : (scannedBefore ? Ui.OFFLINE : Ui.TEXT), true);
        hostView.setSingleLine(true);
        hostView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams hostLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        head.addView(hostView, hostLp);

        String badgeText;
        int badgeColor;
        int badgeBg;
        if (!r.online) {
            badgeText = "OFFLINE";
            badgeColor = Ui.OFFLINE;
            badgeBg = 0x22E57373;
        } else if (r.playersOnline > 0) {
            badgeText = "CÓ NGƯỜI CHƠI";
            badgeColor = Ui.ONLINE;
            badgeBg = 0x223BA55D;
        } else {
            badgeText = "HOẠT ĐỘNG";
            badgeColor = Ui.INFO;
            badgeBg = 0x2264B5F6;
        }
        TextView badge = Ui.text(c, badgeText, 10, badgeColor, true);
        badge.setPadding(Ui.dp(c, 8), Ui.dp(c, 3), Ui.dp(c, 8), Ui.dp(c, 3));
        badge.setBackground(Ui.roundedStroke(badgeBg, badgeColor, 20, 1, c));
        head.addView(badge);

        // Icon sao chép nhanh địa chỉ IP server (chạm tự đánh dấu "đay sao chép")
        TextView copyBtn = Ui.copyIconButton(c, r.host, r.port,
                copyMark != null ? new Runnable() {
                    public void run() {
                        copyMark.onCopied(r.host, r.port);
                    }
                } : null);

        // Dòng chữ "đay sao chép" — hiện nếu server này đã từng được sao chép (lưu ẩn vĩnh viễn)
        if (wasCopied) {
            TextView copiedMark = Ui.text(c, "đay sao chép", 11, Ui.ONLINE, true);
            copiedMark.setPadding(Ui.dp(c, 2), Ui.dp(c, 5), Ui.dp(c, 2), Ui.dp(c, 5));
            LinearLayout.LayoutParams cmlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cmlp.leftMargin = Ui.dp(c, 6);
            head.addView(copiedMark, cmlp);
        }
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        copyLp.leftMargin = Ui.dp(c, 8);
        head.addView(copyBtn, copyLp);

        card.addView(head);

        if (r.source != null && r.source.length() > 0) {
            TextView srcView = Ui.text(c, "Nguồn: " + r.source, 11, Ui.TEXT_DIM);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(c, 6);
            card.addView(srcView, slp);
        }

        if (r.online) {
            renderOnline(c, card, r);
        } else {
            renderOffline(c, card, r);
        }

        // Dòng chân: độ trễ + tổng thời gian + IP phân giải
        String meta = "Thời gian phản hồi: " + r.latencyMs + " ms  •  Tổng: " + r.totalMs + " ms";
        TextView metaView = Ui.text(c, meta, 11, Ui.TEXT_FAINT);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.dp(c, 10);
        card.addView(metaView, mlp);

        if (r.resolvedIps.size() > 0) {
            StringBuilder ips = new StringBuilder("IP: ");
            for (int i = 0; i < r.resolvedIps.size(); i++) {
                if (i > 0) {
                    ips.append(", ");
                }
                ips.append(r.resolvedIps.get(i));
            }
            TextView ipView = Ui.text(c, ips.toString(), 11, Ui.TEXT_FAINT);
            ipView.setSingleLine(false);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 3);
            card.addView(ipView, lp);
        }
        if (r.srvUsed) {
            TextView srv = Ui.text(c, "SRV: " + r.srvHost + ":" + r.srvPort, 11, Ui.INFO);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 3);
            card.addView(srv, lp);
        }
        return card;
    }

    private static void renderOnline(Context c, LinearLayout card, CheckResult r) {
        // ---- MOTD với màu sắc ----
        LinearLayout motdBox = new LinearLayout(c);
        motdBox.setOrientation(LinearLayout.VERTICAL);
        motdBox.setBackground(Ui.rounded(Ui.BG_DARK, 10, c));
        motdBox.setPadding(Ui.dp(c, 10), Ui.dp(c, 9), Ui.dp(c, 10), Ui.dp(c, 9));
        LinearLayout.LayoutParams mbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        mbLp.topMargin = Ui.dp(c, 10);
        motdBox.setLayoutParams(mbLp);

        String legacy = r.motdLegacy == null || r.motdLegacy.length() == 0 ? "§7(không có MOTD)" : r.motdLegacy;
        String[] lines = legacy.split("\n", -1);
        for (int i = 0; i < lines.length && i < 6; i++) {
            SpannableStringBuilder ssb = buildStyled(c, lines[i]);
            TextView tv = new TextView(c);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setTextColor(Ui.TEXT);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setLineSpacing(Ui.dp(c, 2), 1f);
            tv.setText(ssb);
            tv.setTextIsSelectable(false);
            motdBox.addView(tv);
        }
        card.addView(motdBox);

        // ---- Thông tin phiên bản / người chơi ----
        LinearLayout stats = Ui.row(c);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = Ui.dp(c, 10);
        stats.setLayoutParams(stLp);

        // Cột trái: phiên bản
        LinearLayout colV = Ui.column(c);
        colV.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        colV.addView(Ui.text(c, "PHIÊN BẢN", 10, Ui.TEXT_FAINT, true));
        String ver = r.versionName == null || r.versionName.length() == 0 ? "Không rõ" : r.versionName;
        TextView verView = Ui.text(c, ver, 13, Ui.TEXT);
        verView.setSingleLine(true);
        verView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        colV.addView(verView);
        colV.addView(Ui.text(c, "giao thức " + r.protocol, 11, Ui.TEXT_DIM));
        stats.addView(colV);

        // Cột phải: người chơi
        LinearLayout colP = Ui.column(c);
        colP.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        colP.addView(Ui.text(c, "NGƯỜI CHƠI", 10, Ui.TEXT_FAINT, true));
        LinearLayout pRow = Ui.row(c);
        TextView pCount = Ui.text(c, String.valueOf(r.playersOnline), 18, Ui.ACCENT, true);
        pRow.addView(pCount);
        TextView pMax = Ui.text(c, " / " + r.playersMax, 13, Ui.TEXT_DIM);
        LinearLayout.LayoutParams pmlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pmlp.leftMargin = Ui.dp(c, 2);
        pRow.addView(pMax, pmlp);
        colP.addView(pRow);

        // Thanh đầy
        LinearLayout barWrap = new LinearLayout(c);
        barWrap.setBackground(Ui.rounded(0xFF223040, 4, c));
        LinearLayout.LayoutParams bwLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 6));
        bwLp.topMargin = Ui.dp(c, 6);
        barWrap.setLayoutParams(bwLp);
        View fill = new View(c);
        float ratio = r.playersMax > 0 ? Math.min(1f, Math.max(0f, (float) r.playersOnline / r.playersMax)) : 0f;
        if (ratio > 0f) {
            fill.setBackground(Ui.rounded(r.playersMax > 0 && r.playersOnline >= r.playersMax ? Ui.WARN : Ui.ACCENT, 4, c));
            LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, ratio);
            View spacer = new View(c);
            barWrap.addView(fill, fLp);
            barWrap.addView(spacer, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f - ratio));
        }
        colP.addView(barWrap);
        stats.addView(colP);
        card.addView(stats);

        if (r.playersSample.size() > 0) {
            StringBuilder sb = new StringBuilder("Đang online: ");
            for (int i = 0; i < r.playersSample.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(r.playersSample.get(i));
            }
            TextView sample = Ui.text(c, sb.toString(), 12, Ui.TEXT_DIM);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 8);
            card.addView(sample, lp);
        }

        // ---- Plugin/mod mà server công bố (nếu có) ----
        if (r.plugins != null && !r.plugins.isEmpty()) {
            TextView pluginView = Ui.text(c, "🧩 Plugin (" + r.plugins.size() + "): " + joinPlugins(r.plugins), 12, Ui.TEXT_DIM);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 8);
            card.addView(pluginView, lp);
        }

        // ---- Ghi chú whitelist (nhận diện từ MOTD) ----
        if (r.whitelist != null) {
            boolean yes = r.whitelist.intValue() == Whitelist.YES;
            TextView wlView = Ui.text(c, (yes ? "🔒 Server CÓ whitelist" : "🔓 Server KHÔNG có whitelist")
                    + " (nhận diện từ MOTD)", 12, yes ? Ui.ONLINE : Ui.INFO);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(c, 8);
            card.addView(wlView, lp);
        }

        // ---- Biểu tượng server (favicon) ----
        if (r.faviconBase64 != null) {
            try {
                byte[] bytes = Base64.decode(r.faviconBase64, Base64.DEFAULT);
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bmp != null) {
                    ImageView iv = new ImageView(c);
                    iv.setImageBitmap(bmp);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    int size = Ui.dp(c, 48);
                    iv.setBackground(Ui.roundedStroke(Ui.BG_DARK, Ui.STROKE, 8, 1, c));
                    iv.setPadding(Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3));
                    iv.setAdjustViewBounds(false);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(size, size);
                    lp.topMargin = Ui.dp(c, 10);
                    card.addView(iv, lp);
                }
            } catch (Throwable ignored) {
                // favicon hỏng: bỏ qua
            }
        }
    }

    /** Gộp tên plugin thành một chuỗi hiển thị (giới hạn độ dài). */
    public static String joinPlugins(List<String> plugins) {
        if (plugins == null || plugins.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < plugins.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(plugins.get(i));
        }
        String s = sb.toString();
        if (s.length() > 220) {
            s = s.substring(0, 219) + "…";
        }
        return s;
    }

    private static void renderOffline(Context c, LinearLayout card, CheckResult r) {
        TextView err = Ui.text(c, r.error == null || r.error.length() == 0 ? "Không kết nối được tới server" : r.error,
                13, Ui.OFFLINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(c, 8);
        card.addView(err, lp);
    }

    /** Chuyển chuỗi legacy Minecraft thành Spannable nhiều màu/kiểu. */
    public static SpannableStringBuilder buildStyled(Context c, String legacy) {
        List<MotdFormatter.Segment> segs = MotdFormatter.parse(legacy);
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0; i < segs.size(); i++) {
            MotdFormatter.Segment s = segs.get(i);
            if (s.text == null || s.text.length() == 0) {
                continue;
            }
            int start = sb.length();
            sb.append(s.text);
            int end = sb.length();
            sb.setSpan(new ForegroundColorSpan(s.color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (s.bold) {
                sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (s.italic) {
                sb.setSpan(new StyleSpan(Typeface.ITALIC), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (s.underline) {
                sb.setSpan(new UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (s.strike) {
                sb.setSpan(new StrikethroughSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (s.color == 0xFF000000) {
                // màu đen trên nền tối: đổi sang xám đậm để đọc được
                sb.setSpan(new ForegroundColorSpan(0xFF6B7A8C), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        return sb;
    }

    /**
     * Dựng hàng rút gọn cho lịch sử.
     *
     * @param scannedBefore cổng này đã từng được quét ở lần trước → tiền tố ♡ MÀU ĐỎ
     * @param found         server này đã từng được TÌM THẤY ONLINE ở LẦN TRƯỚC → tiền tố ✅️ MÀU XANH
     * @param wasCopied     server này đã từng được sao chép (lưu ẩn vĩnh viễn, kể cả khi đã xóa rồi
     *                      được thêm lại) → hiện dòng chữ "đay sao chép"
     */
    public static View renderHistoryRow(Context c, HistoryStore.Entry e, boolean scannedBefore,
                                       boolean found, boolean wasCopied, CopyMarkListener copyMark,
                                       DeleteListener deleteListener,
                                       WhitelistToggleListener whitelistListener,
                                       View.OnClickListener onClick, View.OnLongClickListener onLongClick) {
        final String host = e.host;
        final int port = e.port;
        boolean up = e.online;
        LinearLayout row = Ui.row(c);
        row.setBackground(Ui.rounded(Ui.SURFACE, 12, c));
        row.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
        row.setClickable(true);
        row.setOnClickListener(onClick);
        if (onLongClick != null) {
            row.setOnLongClickListener(onLongClick);
        }

        View dot = new View(c);
        dot.setBackground(Ui.circle(up ? Ui.ONLINE : Ui.OFFLINE));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(Ui.dp(c, 10), Ui.dp(c, 10));
        dotLp.rightMargin = Ui.dp(c, 10);
        row.addView(dot, dotLp);

        LinearLayout col = Ui.column(c);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView title = Ui.text(c,
                (scannedBefore ? "♡ " : "") + (found ? "✅️ " : "") + host + ":" + port, 14,
                found ? Ui.ONLINE : (scannedBefore ? Ui.OFFLINE : Ui.TEXT), true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        col.addView(title);
        String sub;
        if (up) {
            sub = (e.motdPlain == null || e.motdPlain.length() == 0 ? "(không có MOTD)" : e.motdPlain)
                    + (e.versionName != null && e.versionName.length() > 0 ? "  •  " + e.versionName : "");
        } else {
            sub = "Ngoại tuyến lần kiểm tra gần nhất";
        }
        TextView subView = Ui.text(c, sub, 12, Ui.TEXT_DIM);
        subView.setSingleLine(true);
        subView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(subView);
        if (up && e.plugins != null && e.plugins.trim().length() > 0) {
            TextView pluginView = Ui.text(c, "🧩 " + e.plugins, 11, Ui.TEXT_FAINT);
            pluginView.setSingleLine(true);
            pluginView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            col.addView(pluginView);
        }
        row.addView(col);

        // Icon sao chép nhanh IP — chạm tự đánh dấu "đay sao chép"
        TextView copyBtn = Ui.copyIconButton(c, host, port,
                copyMark != null ? new Runnable() {
                    public void run() {
                        copyMark.onCopied(host, port);
                    }
                } : null);
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        copyLp.rightMargin = Ui.dp(c, 8);
        row.addView(copyBtn, copyLp);

        // Dòng chữ "đay sao chép" — hiện nếu đã sao chép (dòng này hoặc lưu ẩn vĩnh viễn,
        // kể cả khi mục đã bị xóa rồi được thêm lại)
        if (e.copied || wasCopied) {
            TextView copiedMark = Ui.text(c, "đã sao chép", 11, Ui.ONLINE, true);
            LinearLayout.LayoutParams cmlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cmlp.rightMargin = Ui.dp(c, 8);
            row.addView(copiedMark, cmlp);
        }

        // Nút XÓA từng server (🗑) — xóa riêng mục này khỏi Lịch sử
        if (deleteListener != null) {
            TextView delBtn = new TextView(c);
            delBtn.setText("🗑");
            delBtn.setTextSize(14);
            delBtn.setGravity(Gravity.CENTER);
            delBtn.setPadding(Ui.dp(c, 6), Ui.dp(c, 5), Ui.dp(c, 6), Ui.dp(c, 5));
            delBtn.setBackground(Ui.roundedStroke(0x22E57373, 0x44E57373, 18, 1, c));
            delBtn.setClickable(true);
            delBtn.setFocusable(true);
            delBtn.setContentDescription("Xóa server " + Ui.addressOf(host, port));
            delBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    deleteListener.onDelete(host, port);
                }
            });
            LinearLayout.LayoutParams dlmp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dlmp.rightMargin = Ui.dp(c, 8);
            row.addView(delBtn, dlmp);
        }

        LinearLayout right = Ui.column(c);
        right.setGravity(Gravity.END);
        if (up) {
            TextView cnt = Ui.text(c, e.playersOnline + "/" + e.playersMax, 13, Ui.ACCENT, true);
            cnt.setGravity(Gravity.END);
            right.addView(cnt);
        }
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm dd/MM", Locale.getDefault());
        TextView time = Ui.text(c, fmt.format(new Date(e.timeMs)), 11, Ui.TEXT_FAINT);
        right.addView(time);

        // Chip ghi chú whitelist: chạm để đổi Chưa rõ → CÓ → KHÔNG → Chưa rõ
        final int[] state = new int[] { Whitelist.normalize(e.whitelist) };
        TextView wlChip = new TextView(c);
        applyWhitelistLabel(c, wlChip, state[0]);
        wlChip.setPadding(Ui.dp(c, 8), Ui.dp(c, 3), Ui.dp(c, 8), Ui.dp(c, 3));
        wlChip.setTextSize(10);
        wlChip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = Ui.dp(c, 4);
        right.addView(wlChip, wlp);
        if (whitelistListener != null) {
            wlChip.setClickable(true);
            wlChip.setFocusable(true);
            wlChip.setContentDescription("Ghi chú whitelist — chạm để đổi");
            wlChip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    state[0] = state[0] == Whitelist.UNKNOWN ? Whitelist.YES
                            : (state[0] == Whitelist.YES ? Whitelist.NO : Whitelist.UNKNOWN);
                    applyWhitelistLabel(c, wlChip, state[0]);
                    whitelistListener.onWhitelistChanged(host, port, state[0]);
                }
            });
        }

        row.addView(right);
        return row;
    }

    /** Vẽ chip ghi chú whitelist theo trạng thái. */
    private static void applyWhitelistLabel(Context c, TextView chip, int whitelist) {
        String txt;
        int fg;
        int bg;
        if (whitelist == Whitelist.YES) {
            txt = "🔒 CÓ WHITELIST";
            fg = Ui.ONLINE;
            bg = 0x223BA55D;
        } else if (whitelist == Whitelist.NO) {
            txt = "🔓 KHÔNG";
            fg = Ui.INFO;
            bg = 0x2264B5F6;
        } else {
            txt = "❓ CHƯA RÕ";
            fg = Ui.TEXT_FAINT;
            bg = 0x14FFFFFF;
        }
        chip.setText(txt);
        chip.setTextColor(fg);
        chip.setBackground(Ui.roundedStroke(bg, fg, 14, 1, c));
    }
}
