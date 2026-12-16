package com.knmusic321.mcserverfinder.core;

import java.util.ArrayList;
import java.util.List;

/** Kết quả kiểm tra một server Minecraft Java. */
public final class CheckResult {

    public boolean online;

    /** Mô tả lỗi (tiếng Việt) nếu online == false. */
    public String error = "";

    /** Host người dùng nhập (tên miền hoặc IP). */
    public String host = "";

    /** Cổng thực tế đã kết nối (sau khi áp dụng mặc định 25565 hoặc bản ghi SRV). */
    public int port;

    /** Host thực tế đã kết nối (có thể khác host nhập nếu dùng SRV). */
    public String connectHost = "";

    /** Địa chỉ IP phân giải được. */
    public final List<String> resolvedIps = new ArrayList<String>();

    /** Thông tin bản ghi SRV nếu có. */
    public boolean srvUsed;
    public String srvHost = "";
    public int srvPort;

    // Thông tin từ phản hồi status
    public String versionName = "";
    public int protocol;
    public int playersOnline;
    public int playersMax;
    public final List<String> playersSample = new ArrayList<String>();
    /** MOTD dạng legacy với mã màu '§'. */
    public String motdLegacy = "";
    /** Ảnh favicon dạng base64 (không gồm tiền tố data URI), có thể null. */
    public String faviconBase64;

    /** Độ trễ ping (ms). */
    public int latencyMs;
    /** Tổng thời gian kiểm tra (ms). */
    public long totalMs;

    /** Nguồn phát hiện (ví dụ "LAN", "Open to LAN", "Công cộng", "Máy này"), rỗng nếu kiểm tra thủ công. */
    public String source = "";

    /** Tên plugin/mod mà server công bố (từ trường JSON plugins/modinfo), có thể rỗng. */
    public final List<String> plugins = new ArrayList<String>();

    /** Ghi chú whitelist nhận diện từ MOTD: 1=CÓ, 0=KHÔNG, null=không nhận diện được (chưa rõ). */
    public Integer whitelist = null;
}
