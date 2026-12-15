package com.knmusic321.mcserverfinder.core;

/** Kết quả tách chuỗi "host[:port]" do người dùng nhập. */
public final class HostPort {

    public final String host;
    /** 0 nếu người dùng không chỉ định cổng (dùng mặc định 25565 / SRV). */
    public final int explicitPort;

    public HostPort(String host, int explicitPort) {
        this.host = host;
        this.explicitPort = explicitPort;
    }

    public static boolean isValidPort(int p) {
        return p >= 1 && p <= 65535;
    }

    /** Kiểm tra ký tự hợp lệ của hostname/IPv4 (không kiểm tra DNS). */
    public static boolean isValidHost(String host) {
        if (host == null) {
            return false;
        }
        String h = host.trim();
        if (h.length() == 0 || h.length() > 253) {
            return false;
        }
        // IPv6 thô (có dấu ':')
        if (h.indexOf(':') >= 0) {
            for (int i = 0; i < h.length(); i++) {
                char c = h.charAt(i);
                boolean ok = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')
                        || (c >= 'A' && c <= 'F') || c == ':' || c == '.';
                if (!ok) {
                    return false;
                }
            }
            return true;
        }
        if (h.startsWith(".") || h.endsWith(".")) {
            return false;
        }
        for (int i = 0; i < h.length(); i++) {
            char c = h.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '.';
            if (!ok) {
                return false;
            }
        }
        // Mỗi nhãn không được bắt đầu/kết thúc bằng dấu '-'
        String[] labels = h.split("\\.", -1);
        for (int i = 0; i < labels.length; i++) {
            String label = labels[i];
            if (label.length() == 0 || label.startsWith("-") || label.endsWith("-")) {
                return false;
            }
        }
        return true;
    }

    /**
     * Tách chuỗi người dùng nhập thành host và cổng.
     * Hỗ trợ: "host", "host:port", "[ipv6]:port", "ipv6" thô.
     *
     * @return null nếu chuỗi không hợp lệ
     */
    public static HostPort parse(String input) {
        if (input == null) {
            return null;
        }
        String s = input.trim();
        if (s.length() == 0) {
            return null;
        }
        // Bỏ tiền tố scheme nếu người dùng dán cả URL
        if (s.startsWith("minecraft://")) {
            s = s.substring("minecraft://".length());
        }
        // Bỏ đường dẫn sau dấu '/'
        int slash = s.indexOf('/');
        if (slash >= 0) {
            s = s.substring(0, slash);
        }
        if (s.length() == 0) {
            return null;
        }
        if (s.charAt(0) == '[') {
            int close = s.indexOf(']');
            if (close < 0) {
                return null;
            }
            String host = s.substring(1, close);
            if (!isValidHost(host)) {
                return null;
            }
            if (close == s.length() - 1) {
                return new HostPort(host, 0);
            }
            if (s.charAt(close + 1) != ':') {
                return null;
            }
            int port = parsePort(s.substring(close + 2));
            if (port < 0) {
                return null;
            }
            return new HostPort(host, port);
        }
        // IPv6 thô (nhiều dấu ':')
        int firstColon = s.indexOf(':');
        if (firstColon >= 0 && s.indexOf(':', firstColon + 1) >= 0) {
            if (!isValidHost(s)) {
                return null;
            }
            return new HostPort(s, 0);
        }
        if (firstColon >= 0) {
            String host = s.substring(0, firstColon);
            String portStr = s.substring(firstColon + 1);
            if (!isValidHost(host)) {
                return null;
            }
            int port = parsePort(portStr);
            if (port < 0) {
                return null;
            }
            return new HostPort(host, port);
        }
        if (!isValidHost(s)) {
            return null;
        }
        return new HostPort(s, 0);
    }

    private static int parsePort(String s) {
        if (s.length() == 0 || s.length() > 5) {
            return -1;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
        }
        int p = Integer.parseInt(s);
        return isValidPort(p) ? p : -1;
    }
}
