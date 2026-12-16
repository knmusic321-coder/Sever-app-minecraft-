package com.knmusic321.mcserverfinder.core;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Máy chủ Minecraft giả lập cho kiểm thử (chạy trên loopback). */
final class TestSupport {

    private TestSupport() {
    }

    /**
     * Một server Minecraft giả lập trả lời Server List Ping.
     * Nếu {@code respondToPing == false} thì đóng kết nối ngay sau khi gửi status.
     */
    static final class FakeMcServer {
        final ServerSocket server;
        final Thread thread;
        final boolean respondToPing;
        final String statusJson;
        volatile boolean stopped;
        final CountDownLatch started = new CountDownLatch(1);

        FakeMcServer(String statusJson, boolean respondToPing) throws IOException {
            this(statusJson, respondToPing, 0);
        }

        /** fixedPort > 0: bind đúng cổng đó (dùng cho test tất định với bộ bài cổng seed cố định). */
        FakeMcServer(String statusJson, boolean respondToPing, int fixedPort) throws IOException {
            this.statusJson = statusJson;
            this.respondToPing = respondToPing;
            this.server = fixedPort > 0
                    ? new ServerSocket(fixedPort, 8, InetAddress.getByName("127.0.0.1"))
                    : new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            this.thread = new Thread(new Runnable() {
                public void run() {
                    serve();
                }
            }, "fake-mc-server");
            this.thread.setDaemon(true);
            this.thread.start();
            started.countDown();
        }

        int port() {
            return server.getLocalPort();
        }

        void close() {
            stopped = true;
            try {
                server.close();
            } catch (IOException ignored) {
            }
        }

        private void serve() {
            while (!stopped) {
                try {
                    final Socket s = server.accept();
                    Thread t = new Thread(new Runnable() {
                        public void run() {
                            handle(s);
                        }
                    });
                    t.setDaemon(true);
                    t.start();
                } catch (IOException e) {
                    return;
                }
            }
        }

        private void handle(Socket s) {
            try {
                s.setSoTimeout(2000);
                DataInputStream in = new DataInputStream(s.getInputStream());
                OutputStream out = s.getOutputStream();
                // Handshake
                int len = VarInt.read(in);
                byte[] hs = new byte[len];
                in.readFully(hs);
                // Status request
                int len2 = VarInt.read(in);
                byte[] req = new byte[len2];
                in.readFully(req);
                // Response: packet id 0, string json
                java.io.ByteArrayOutputStream payload = new java.io.ByteArrayOutputStream();
                VarInt.write(payload, 0x00);
                McProtocol.writeString(payload, statusJson);
                out.write(McProtocol.frame(payload.toByteArray()));
                out.flush();
                if (!respondToPing) {
                    s.close();
                    return;
                }
                // Ping
                int len3 = VarInt.read(in);
                byte[] ping = new byte[len3];
                in.readFully(ping);
                McProtocol.Packet p = new McProtocol.Packet(ping);
                int id = p.readVarInt();
                if (id == 0x01) {
                    long nonce = p.readLong();
                    java.io.ByteArrayOutputStream pong = new java.io.ByteArrayOutputStream();
                    VarInt.write(pong, 0x01);
                    for (int i = 7; i >= 0; i--) {
                        pong.write((int) ((nonce >>> (i * 8)) & 0xFF));
                    }
                    out.write(McProtocol.frame(pong.toByteArray()));
                    out.flush();
                }
                s.close();
            } catch (Throwable t) {
                try {
                    s.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    /** Server nhận kết nối nhưng không bao giờ trả lời (để kiểm tra timeout). */
    static final class SilentServer {
        final ServerSocket server;
        final Thread thread;
        volatile boolean stopped;

        SilentServer() throws IOException {
            server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
            thread = new Thread(new Runnable() {
                public void run() {
                    while (!stopped) {
                        try {
                            final Socket s = server.accept();
                            Thread t = new Thread(new Runnable() {
                                public void run() {
                                    try {
                                        Thread.sleep(30000);
                                    } catch (InterruptedException ignored) {
                                    }
                                    try {
                                        s.close();
                                    } catch (IOException ignored) {
                                    }
                                }
                            });
                            t.setDaemon(true);
                            t.start();
                        } catch (IOException e) {
                            return;
                        }
                    }
                }
            });
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return server.getLocalPort();
        }

        void close() {
            stopped = true;
            try {
                server.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Cổng chắc chắn đóng: lấy cổng trống rồi đóng socket. */
    static int unusedPort() throws IOException {
        ServerSocket ss = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"));
        int p = ss.getLocalPort();
        ss.close();
        return p;
    }

    static String sampleStatusJson() {
        return "{\"version\":{\"name\":\"Paper 1.20.4\",\"protocol\":765},"
                + "\"players\":{\"max\":20,\"online\":2,\"sample\":[{\"name\":\"Steve\",\"id\":\"1\"},{\"name\":\"Alex\",\"id\":\"2\"}]},"
                + "\"description\":{\"text\":\"Hello \",\"color\":\"green\",\"extra\":[{\"text\":\"World\",\"color\":\"gold\",\"bold\":true}]},"
                + "\"favicon\":\"data:image/png;base64,iVBORw0KGgo=\"}";
    }

    static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ignored) {
        }
    }

    static boolean await(CountDownLatch latch, long ms) {
        try {
            return latch.await(ms, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            return false;
        }
    }
}
