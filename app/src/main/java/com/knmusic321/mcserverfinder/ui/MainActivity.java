package com.knmusic321.mcserverfinder.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.knmusic321.mcserverfinder.data.CopiedStore;
import com.knmusic321.mcserverfinder.data.FoundStore;
import com.knmusic321.mcserverfinder.data.HistoryStore;
import com.knmusic321.mcserverfinder.data.ScannedStore;

/**
 * Màn hình chính với 5 tab:
 *  - Dò tìm: tự động quét LAN + Open to LAN + máy này + server công cộng (mặc định, không cần nhập IP)
 *  - Quét mạng: quét dải mạng/cổng tùy chọn
 *  - Quét cổng: quét một dải cổng trên máy
 *  - Nhập tay: kiểm tra một địa chỉ do người dùng nhập
 *  - Lịch sử
 */
public final class MainActivity extends Activity {

    private static final String STATE_TAB = "tab";

    private HistoryStore history;
    private ScannedStore scannedStore;
    private FoundStore foundStore;
    private CopiedStore copiedStore;
    private DiscoverTab discoverTab;
    private ScanTab scanTab;
    private PortTab portTab;
    private CheckTab checkTab;
    private HistoryTab historyTab;
    private TabDef[] tabs;
    private FrameLayout content;
    private LinearLayout tabBar;
    private int current = 0;

    private static final class TabDef {
        final String shortLabel;

        TabDef(String shortLabel) {
            this.shortLabel = shortLabel;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        history = new HistoryStore(this);
        scannedStore = new ScannedStore(this);
        foundStore = new FoundStore(this);
        copiedStore = new CopiedStore(this);
        discoverTab = new DiscoverTab(this);
        scanTab = new ScanTab(this);
        portTab = new PortTab(this);
        checkTab = new CheckTab(this);
        historyTab = new HistoryTab(this);
        tabs = new TabDef[] {
                new TabDef("Dò tìm"),
                new TabDef("Quét mạng"),
                new TabDef("Quét cổng"),
                new TabDef("Nhập tay"),
                new TabDef("Lịch sử")
        };

        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(Ui.BG);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Thanh tiêu đề
        LinearLayout header = Ui.row(this);
        header.setBackgroundColor(Ui.BG_DARK);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        View logo = new View(this);
        logo.setBackground(Ui.rounded(Ui.ACCENT, 8, this));
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22));
        logoLp.rightMargin = Ui.dp(this, 10);
        header.addView(logo, logoLp);
        TextView title = Ui.text(this, "MC Server Finder", 18, Ui.TEXT, true);
        header.addView(title);
        root.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // Nội dung
        content = new FrameLayout(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0);
        clp.weight = 1f;
        root.addView(content, clp);

        // Thanh tab dưới cùng
        tabBar = Ui.row(this);
        tabBar.setBackgroundColor(Ui.BG_DARK);
        tabBar.setGravity(Gravity.CENTER);
        tabBar.setPadding(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            TextView v = new TextView(this);
            v.setText(tabs[i].shortLabel);
            v.setTextSize(11);
            v.setGravity(Gravity.CENTER);
            v.setTypeface(Typeface.DEFAULT_BOLD);
            v.setPadding(Ui.dp(this, 2), Ui.dp(this, 8), Ui.dp(this, 2), Ui.dp(this, 8));
            v.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    selectTab(idx);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = Ui.dp(this, 2);
            lp.rightMargin = Ui.dp(this, 2);
            tabBar.addView(v, lp);
        }
        root.addView(tabBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        selectTab(savedInstanceState != null ? savedInstanceState.getInt(STATE_TAB, 0) : 0);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_TAB, current);
    }

    /** Các (host, cổng) đã từng quét — dùng để vẽ dấu ♡ đỏ (chỉ hiển thị, không bỏ sót lần sau). */
    public ScannedStore getScannedStore() {
        return scannedStore;
    }

    /**
     * Các server ĐÃ TÌM THẤY ONLINE (xác thực) — lưu riêng trong bộ nhớ đệm.
     * Lần sau quét trúng sẽ tự động đánh dấu ✅️ trên kết quả và Lịch sử.
     */
    public FoundStore getFoundStore() {
        return foundStore;
    }

    /**
     * Các server ĐÃ TỪNG SAO CHÉP — lưu ẨN VINH VIỄN, tách khỏi Lịch sử:
     * không bị xóa khi xóa lịch sử/từng mục, để lần sau gặp lại vẫn biết đã sao chép chưa.
     */
    public CopiedStore getCopiedStore() {
        return copiedStore;
    }

    public HistoryStore getHistory() {
        return history;
    }

    /**
     * Callback đánh dấu "đay sao chép": dùng cho icon sao chép trên thẻ kết quả —
     * sao chép xong tự ghi nhớ vào lịch sử (RELOAD không đụng).
     */
    public ResultRenderer.CopyMarkListener copyMarkListener() {
        return new ResultRenderer.CopyMarkListener() {
            public void onCopied(String host, int port) {
                try {
                    // Ghi nhớ vào Lịch sử (hiển thị trên dòng) + LƯU ẨN VINH VIỄN (tách khỏi lịch sử)
                    history.markCopied(host, port);
                    copiedStore.markCopied(host, port);
                    android.widget.Toast.makeText(MainActivity.this,
                            "Đã đánh dấu: đã sao chép " + Ui.addressOf(host, port),
                            android.widget.Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {
                }
            }
        };
    }

    private View viewFor(int index) {
        switch (index) {
            case 0:
                return discoverTab.getView();
            case 1:
                return scanTab.getView();
            case 2:
                return portTab.getView();
            case 3:
                return checkTab.getView();
            default:
                return historyTab.getView();
        }
    }

    private void selectTab(int index) {
        if (index < 0 || index >= tabs.length) {
            index = 0;
        }
        current = index;
        content.removeAllViews();
        View v = viewFor(index);
        if (v.getParent() != null) {
            ((ViewGroup) v.getParent()).removeView(v);
        }
        content.addView(v, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (index == 4) {
            historyTab.refresh();
        }
        for (int i = 0; i < tabBar.getChildCount(); i++) {
            TextView tv = (TextView) tabBar.getChildAt(i);
            boolean sel = i == index;
            tv.setTextColor(sel ? Ui.ACCENT : Ui.TEXT_DIM);
            tv.setBackground(Ui.rounded(sel ? 0xFF1B2A22 : 0x00000000, 10, this));
        }
    }

    /** Chuyển sang tab Nhập tay và tự động kiểm tra địa chỉ. */
    public void openCheckWithAddress(String address) {
        selectTab(3);
        checkTab.setAddressAndCheck(address);
    }
}
