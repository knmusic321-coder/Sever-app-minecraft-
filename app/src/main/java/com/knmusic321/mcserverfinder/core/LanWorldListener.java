package com.knmusic321.mcserverfinder.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.InetAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lắng nghe thông báo thế giới LAN của Minecraft Java (multicast 224.0.2.60:4445).
 * Khi người chơi mở thế giới cho mạng LAN, client phát gói dạng:
 * {@code [MOTD]Tên thế giới[/MOTD][AD]12345[/AD]} với cổng server ở [AD].
 */
public final class LanWorldListener {

    public static final String MULTICAST_GROUP = "224.0.2.60";
    public static final int MULTICAST_PORT = 4445;

    public static final class LanWorld {
        public final String motd;
        public final int port;
        public final String sourceIp;
        /** Thời điểm (ms) nhận được thông báo gần nhất. */
        public final long lastSeenMs;
        /** Có phải là client Minecraft LAN phát trên cùng máy hay không (IP nguồn = IP máy). */
        public final boolean localMachine;

        public LanWorld(String motd, int port, String sourceIp, long lastSeenMs, boolean localMachine) {
            this.motd = motd;
            this.port = port;
            this.sourceIp = sourceIp;
            this.lastSeenMs = lastSeenMs;
            this.localMachine = localMachine;
        }
    }

    private LanWorldListener() {
    }

    /** Phân tích một gói multicast. Trả về null nếu không phải định dạng LAN của Minecraft. */
    public static LanWorld parse(String text, String sourceIp, long nowMs, boolean localMachine) {
        if (text == null) {
            return null;
        }
        int m0 = text.indexOf("[MOTD]");
        int m1 = text.indexOf("[/MOTD]");
        int a0 = text.indexOf("[AD]");
        int a1 = text.indexOf("[/AD]");
        if (m0 < 0 || m1 < 0 || a0 < 0 || a1 < 0 || m1 < m0 || a1 < a0) {
            return null;
        }
        String motd = text.substring(m0 + "[MOTD]".length(), m1).trim();
        String ad = text.substring(a0 + "[AD]".length(), a1).trim();
        int port;
        try {
            port = Integer.parseInt(ad);
        } catch (NumberFormatException e) {
            return null;
        }
        if (port < 1 || port > 65535) {
            return null;
        }
        return new LanWorld(motd, port, sourceIp, nowMs, localMachine);
    }

    /**
     * Lắng nghe trong khoảng {@code durationMs} và trả về danh sách thế giới LAN (loại trùng theo IP+cổng).
     */
    public static List<LanWorld> listen(int durationMs, int socketTimeoutMs) {
        Map<String, LanWorld> seen = new LinkedHashMap<String, LanWorld>();
        MulticastSocket socket = null;
        try {
            socket = new MulticastSocket(MULTICAST_PORT);
            socket.setSoTimeout(Math.max(100, socketTimeoutMs));
            socket.setReuseAddress(true);
            InetAddress group = InetAddress.getByName(MULTICAST_GROUP);
            try {
                socket.joinGroup(group);
            } catch (IOException e) {
                // Một số thiết bị không cho join nhóm multicast: vẫn thử đọc gói unicast nếu có
            }
            long end = System.currentTimeMillis() + Math.max(100, durationMs);
            byte[] buf = new byte[4096];
            while (System.currentTimeMillis() < end) {
                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                try {
                    socket.receive(pkt);
                } catch (SocketTimeoutException e) {
                    continue;
                } catch (IOException e) {
                    break;
                }
                String text = new String(pkt.getData(), pkt.getOffset(), pkt.getLength(), "UTF-8");
                String src = pkt.getAddress() != null ? pkt.getAddress().getHostAddress() : "";
                LanWorld w = parse(text, src, System.currentTimeMillis(), isLocalAddress(src));
                if (w != null) {
                    seen.put(src + ":" + w.port, w);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (socket != null) {
                try {
                    socket.close();
                } catch (Throwable ignored) {
                }
            }
        }
        return new ArrayList<LanWorld>(seen.values());
    }

    private static boolean isLocalAddress(String ip) {
        if (ip == null) {
            return false;
        }
        try {
            java.util.Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                java.util.Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a.getHostAddress().equals(ip)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
