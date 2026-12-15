package com.knmusic321.mcserverfinder.core;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;

/**
 * Kiểm tra một server Minecraft Java bằng giao thức Server List Ping (1.7+).
 * Hoạt động theo từng bước:
 *  1. Phân giải DNS (và SRV nếu không chỉ định cổng).
 *  2. Mở kết nối TCP.
 *  3. Handshake + Status Request, đọc JSON trạng thái.
 *  4. Ping/Pong để đo độ trễ (bỏ qua nếu server đóng kết nối).
 */
public final class ServerPinger {

    public interface Listener {
        /** Được gọi mỗi khi có tiến triển (trên luồng gọi). Có thể null. */
        void onStep(String stepMessage, CheckResult partial);
    }

    private ServerPinger() {
    }

    /**
     * Kiểm tra server.
     *
     * @param host        hostname hoặc IP
     * @param explicitPort cổng người dùng chỉ định, hoặc 0 để dùng SRV / 25565
     * @param timeoutMs   thời gian chờ kết nối/đọc (ms)
     * @param listener    callback tiến trình, có thể null
     */
    public static CheckResult ping(String host, int explicitPort, int timeoutMs, Listener listener) {
        CheckResult r = new CheckResult();
        r.host = host;
        long start = System.currentTimeMillis();
        int timeout = Math.max(150, timeoutMs);

        // 1. Phân giải DNS
        step(listener, "Đang phân giải tên miền...", r);
        String connectHost = host;
        int port = explicitPort > 0 ? explicitPort : McProtocol.DEFAULT_PORT;
        if (explicitPort <= 0) {
            // Thử SRV trước (chỉ cho hostname, bỏ qua IP)
            if (!isIpLiteral(host)) {
                step(listener, "Đang tra bản ghi SRV...", r);
                DohSrvResolver.SrvRecord srv = null;
                try {
                    srv = DohSrvResolver.lookup(host);
                } catch (Throwable ignored) {
                    // DoH thất bại: dùng mặc định
                }
                if (srv != null) {
                    r.srvUsed = true;
                    r.srvHost = srv.target;
                    r.srvPort = srv.port;
                    connectHost = srv.target;
                    port = srv.port;
                }
            }
        }
        r.connectHost = connectHost;
        r.port = port;

        InetAddress[] addrs;
        try {
            addrs = InetAddress.getAllByName(connectHost);
        } catch (UnknownHostException e) {
            r.error = "Không phân giải được tên miền \"" + connectHost + "\" (kiểm tra lại địa chỉ hoặc kết nối mạng)";
            r.totalMs = System.currentTimeMillis() - start;
            return r;
        }
        for (int i = 0; i < addrs.length; i++) {
            String ip = addrs[i].getHostAddress();
            if (!r.resolvedIps.contains(ip)) {
                r.resolvedIps.add(ip);
            }
        }
        if (r.resolvedIps.size() == 0) {
            r.error = "Không phân giải được địa chỉ IP";
            r.totalMs = System.currentTimeMillis() - start;
            return r;
        }

        // 2. Kết nối TCP (thử lần lượt từng IP phân giải được)
        Socket socket = null;
        IOException lastIo = null;
        for (int i = 0; i < addrs.length && socket == null; i++) {
            Socket s = new Socket();
            try {
                step(listener, "Đang kết nối " + addrs[i].getHostAddress() + ":" + port + "...", r);
                InetSocketAddress addr = new InetSocketAddress(addrs[i], port);
                s.connect(addr, timeout);
                s.setSoTimeout(timeout);
                s.setTcpNoDelay(true);
                socket = s;
            } catch (IOException e) {
                lastIo = e;
                try {
                    s.close();
                } catch (IOException ignored) {
                }
            }
        }
        if (socket == null) {
            r.error = describeConnectError(lastIo, port);
            r.totalMs = System.currentTimeMillis() - start;
            return r;
        }

        InputStream in = null;
        OutputStream out = null;
        try {
            in = new BufferedInputStream(socket.getInputStream());
            out = new BufferedOutputStream(socket.getOutputStream());

            // 3. Handshake + Status Request
            step(listener, "Đang gửi yêu cầu trạng thái (Server List Ping)...", r);
            out.write(McProtocol.handshake(McProtocol.DEFAULT_PROTOCOL, host, port));
            out.write(McProtocol.statusRequest());
            out.flush();

            byte[] packet = McProtocol.readPacket(in, McProtocol.MAX_PACKET_BYTES);
            McProtocol.Packet p = new McProtocol.Packet(packet);
            int packetId = p.readVarInt();
            if (packetId != 0x00) {
                r.error = "Phản hồi không đúng giao thức Minecraft (mã gói " + packetId + ") — có thể cổng này chạy dịch vụ khác";
                r.totalMs = System.currentTimeMillis() - start;
                return r;
            }
            String json = p.readString(McProtocol.MAX_PACKET_BYTES);
            try {
                StatusJson.fill(r, json);
            } catch (Throwable t) {
                r.error = "Không đọc được JSON trạng thái: " + t.getMessage();
                r.totalMs = System.currentTimeMillis() - start;
                return r;
            }
            if (r.motdLegacy == null) {
                r.motdLegacy = "";
            }
            r.online = true;

            // 4. Ping/Pong để đo độ trễ
            int latency = (int) (System.currentTimeMillis() - start);
            try {
                long nonce = 0x4D4353464C495354L; // "MCSFLIST"
                step(listener, "Đang đo độ trễ (ping)...", r);
                long t0 = System.currentTimeMillis();
                out.write(McProtocol.pingRequest(nonce));
                out.flush();
                byte[] pong = McProtocol.readPacket(in, 64);
                McProtocol.Packet pp = new McProtocol.Packet(pong);
                int pid = pp.readVarInt();
                if (pid == 0x01) {
                    long echoed = pp.readLong();
                    if (echoed == nonce) {
                        latency = (int) (System.currentTimeMillis() - t0);
                    }
                }
            } catch (IOException ignored) {
                // Một số server đóng kết nối ngay sau status: dùng thời gian tới lúc nhận status làm độ trễ
            }
            r.latencyMs = Math.max(0, latency);
            r.totalMs = System.currentTimeMillis() - start;
            return r;
        } catch (SocketTimeoutException e) {
            r.error = "Hết thời gian chờ phản hồi từ server (cổng " + port + ")";
        } catch (IOException e) {
            r.error = describeReadError(e);
        } catch (Throwable t) {
            r.error = "Lỗi không xác định: " + t.getClass().getSimpleName()
                    + (t.getMessage() != null ? " - " + t.getMessage() : "");
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
        r.totalMs = System.currentTimeMillis() - start;
        return r;
    }

    /** Kiểm tra nhanh: chỉ cần biết có phải server Minecraft Java đang mở hay không. */
    public static boolean isOnline(String host, int port, int timeoutMs) {
        CheckResult r = ping(host, port, timeoutMs, null);
        return r.online;
    }

    private static void step(Listener l, String msg, CheckResult r) {
        if (l != null) {
            try {
                l.onStep(msg, r);
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean isIpLiteral(String host) {
        if (host == null) {
            return false;
        }
        if (host.indexOf(':') >= 0) {
            return true; // IPv6
        }
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            boolean ok = (c >= '0' && c <= '9') || c == '.';
            if (!ok) {
                return false;
            }
        }
        return host.length() > 0;
    }

    private static String describeConnectError(IOException e, int port) {
        if (e == null) {
            return "Không kết nối được tới cổng " + port;
        }
        if (e instanceof SocketTimeoutException) {
            return "Hết thời gian kết nối — cổng " + port + " bị chặn hoặc server không phản hồi";
        }
        if (e instanceof ConnectException) {
            return "Kết nối bị từ chối — không có server nào lắng nghe ở cổng " + port;
        }
        if (e instanceof NoRouteToHostException) {
            return "Không có tuyến tới địa chỉ này (kiểm tra Wi-Fi/dữ liệu di động)";
        }
        if (e instanceof UnknownHostException) {
            return "Không phân giải được địa chỉ";
        }
        String msg = e.getMessage();
        return "Không kết nối được tới cổng " + port + (msg != null ? " (" + msg + ")" : "");
    }

    private static String describeReadError(IOException e) {
        String msg = e.getMessage();
        if (msg == null || msg.length() == 0) {
            return "Kết nối bị đóng trước khi nhận được dữ liệu (cổng có thể chạy dịch vụ khác)";
        }
        if (msg.indexOf("EOF") >= 0 || msg.indexOf("Kết nối") >= 0 && msg.indexOf("đóng") >= 0) {
            return "Kết nối bị đóng trước khi nhận được phản hồi Minecraft";
        }
        return "Lỗi đọc dữ liệu: " + msg;
    }
}
