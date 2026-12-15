package com.knmusic321.mcserverfinder.core;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

/** Tiện ích lấy thông tin mạng nội bộ (IPv4 /24 subnet) không cần API Android (chạy được cả trên JVM). */
public final class NetInfo {

    public static final class LocalNetwork {
        public final String interfaceName;
        /** IPv4 của thiết bị, dạng "192.168.1.23". */
        public final String ip;
        /** Tiền tố mạng dạng "192.168.1" (24 bit đầu). */
        public final String prefix24;

        public LocalNetwork(String interfaceName, String ip, String prefix24) {
            this.interfaceName = interfaceName;
            this.ip = ip;
            this.prefix24 = prefix24;
        }

        /** Ví dụ "192.168.1.0/24". */
        public String cidr24() {
            return prefix24 + ".0/24";
        }
    }

    private NetInfo() {
    }

    /** Danh sách các mạng IPv4 cục bộ (bỏ loopback và link-local 169.254.x.x). */
    public static List<LocalNetwork> localNetworks() {
        List<LocalNetwork> out = new ArrayList<LocalNetwork>();
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            if (ifaces == null) {
                return out;
            }
            while (ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                try {
                    if (!ni.isUp() || ni.isLoopback()) {
                        continue;
                    }
                } catch (Throwable ignored) {
                }
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (!(a instanceof Inet4Address)) {
                        continue;
                    }
                    String ip = a.getHostAddress();
                    if (ip == null || ip.startsWith("127.") || ip.startsWith("169.254.")) {
                        continue;
                    }
                    String[] parts = ip.split("\\.");
                    if (parts.length != 4) {
                        continue;
                    }
                    out.add(new LocalNetwork(ni.getName(), ip, parts[0] + "." + parts[1] + "." + parts[2]));
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Tạo danh sách tất cả IP trong subnet /24 từ tiền tố "192.168.1" (trừ .0 và .255). */
    public static List<String> hostsIn24(String prefix24) {
        List<String> hosts = new ArrayList<String>(254);
        for (int i = 1; i <= 254; i++) {
            hosts.add(prefix24 + "." + i);
        }
        return hosts;
    }

    /** Tạo danh sách IP từ chuỗi CIDR đơn giản, ví dụ "192.168.1.0/24" hoặc "192.168.1.10-20". */
    public static List<String> parseRange(String input) {
        List<String> out = new ArrayList<String>();
        if (input == null) {
            return out;
        }
        String s = input.trim();
        if (s.length() == 0) {
            return out;
        }
        try {
            if (s.indexOf('/') > 0) {
                String base = s.substring(0, s.indexOf('/'));
                int bits;
                try {
                    bits = Integer.parseInt(s.substring(s.indexOf('/') + 1).trim());
                } catch (NumberFormatException e) {
                    return out;
                }
                if (bits < 24 || bits > 32) {
                    // giới hạn an toàn: tối đa 256 địa chỉ
                    return out;
                }
                String[] p = base.split("\\.");
                if (p.length != 4) {
                    return out;
                }
                int start = bits == 32 ? Integer.parseInt(p[3]) : 1;
                int end = bits == 32 ? start : 254;
                for (int i = start; i <= end; i++) {
                    out.add(p[0] + "." + p[1] + "." + p[2] + "." + i);
                }
                return out;
            }
            int dash = s.lastIndexOf('-');
            if (dash > 0 && s.indexOf('.') > 0) {
                String head = s.substring(0, dash);
                int lastDot = head.lastIndexOf('.');
                int from = Integer.parseInt(head.substring(lastDot + 1));
                int to = Integer.parseInt(s.substring(dash + 1).trim());
                String prefix = head.substring(0, lastDot);
                if (from > to || from < 0 || to > 255) {
                    return out;
                }
                for (int i = from; i <= to; i++) {
                    out.add(prefix + "." + i);
                }
                return out;
            }
            // Cho phép nhập tiền tố "192.168.1"
            if (s.matches("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")) {
                return hostsIn24(s);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** Danh sách tên interface để hiển thị. */
    public static List<String> describeLocalNetworks() {
        List<LocalNetwork> nets = localNetworks();
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < nets.size(); i++) {
            LocalNetwork n = nets.get(i);
            out.add(n.interfaceName + ": " + n.ip + " (" + n.cidr24() + ")");
        }
        Collections.sort(out);
        return out;
    }
}
