package com.knmusic321.mcserverfinder.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Bảng màu và các hàm dựng view dùng chung cho giao diện. */
public final class Ui {

    public static final int BG = 0xFF0F1419;
    public static final int BG_DARK = 0xFF0B0F14;
    public static final int SURFACE = 0xFF1A222D;
    public static final int SURFACE_2 = 0xFF223040;
    public static final int STROKE = 0xFF2B3847;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int TEXT_DIM = 0xFF8FA3B8;
    public static final int TEXT_FAINT = 0xFF5D7186;
    public static final int ACCENT = 0xFF3BA55D;
    public static final int ACCENT_DARK = 0xFF2E7D32;
    public static final int ONLINE = 0xFF4CAF50;
    public static final int OFFLINE = 0xFFE57373;
    public static final int WARN = 0xFFFFB74D;
    public static final int INFO = 0xFF64B5F6;

    private Ui() {
    }

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable rounded(int fillColor, float radiusDp, Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fillColor);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundedStroke(int fillColor, int strokeColor, float radiusDp, float strokeDp, Context c) {
        GradientDrawable d = rounded(fillColor, radiusDp, c);
        d.setStroke(Math.max(1, dp(c, strokeDp)), strokeColor);
        return d;
    }

    public static GradientDrawable circle(int fillColor) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fillColor);
        return d;
    }

    public static TextView text(Context c, String s, float sp, int color) {
        return text(c, s, sp, color, false);
    }

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setLineSpacing(dp(c, 2), 1f);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** Tạo nút bấm với nền bo góc, màu chữ, kích thước chữ cho trước. */
    public static TextView button(Context c, String label, int bgColor, int textColor) {
        TextView b = new TextView(c);
        b.setText(label);
        b.setTextColor(textColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(bgColor, 10, c));
        b.setPadding(dp(c, 16), dp(c, 11), dp(c, 16), dp(c, 11));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** Thẻ nền bo góc có đệm trong. */
    public static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(roundedStroke(SURFACE, STROKE, 14, 1, c));
        l.setPadding(dp(c, 14), dp(c, 14), dp(c, 14), dp(c, 14));
        return l;
    }

    public static void margins(View v, int left, int top, int right, int bottom) {
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        if (lp == null) {
            lp = new ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        lp.setMargins(left, top, right, bottom);
        v.setLayoutParams(lp);
    }

    public static void matchWidth(View v) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null) {
            lp = new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        v.setLayoutParams(lp);
    }

    /** Sao chép một chuỗi vào clipboard và hiện Toast xác nhận. */
    public static void copyToClipboard(Context c, String label, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) c.getApplicationContext()
                    .getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, text));
                Toast.makeText(c, "Đã sao chép: " + text, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    public static String addressOf(String host, int port) {
        return host + (port != 25565 ? ":" + port : "");
    }

    /**
     * Nút ICON sao chép nhanh địa chỉ IP server (dùng trong thẻ kết quả, hàng lịch sử…).
     * Chạm là sao chép ngay, không cần giữ lâu. Nếu có {@code afterCopy} thì chạy thêm
     * sau khi sao chép xong (dùng để tự động đánh dấu "đã sao chép").
     */
    public static TextView copyIconButton(final Context c, final String host, final int port,
                                         final Runnable afterCopy) {
        final String addr = addressOf(host, port);
        TextView b = new TextView(c);
        b.setText("📋");
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 8), dp(c, 5), dp(c, 8), dp(c, 5));
        b.setBackground(roundedStroke(0x1A64B5F6, 0x4464B5F6, 18, 1, c));
        b.setClickable(true);
        b.setFocusable(true);
        b.setContentDescription("Sao chép IP " + addr);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                copyToClipboard(c, "server", addr);
                if (afterCopy != null) {
                    afterCopy.run();
                }
            }
        });
        return b;
    }

    public static void divider(Context c, LinearLayout parent) {
        View v = new View(c);
        v.setBackgroundColor(0xFF253140);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 1)));
        lp.topMargin = dp(c, 10);
        lp.bottomMargin = dp(c, 10);
        parent.addView(v, lp);
    }
}
