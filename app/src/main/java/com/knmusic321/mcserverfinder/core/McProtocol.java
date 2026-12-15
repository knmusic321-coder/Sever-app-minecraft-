package com.knmusic321.mcserverfinder.core;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Mã hóa/giải mã các gói tin của Minecraft Java Edition dùng cho Server List Ping
 * (trạng thái server, giao thức 1.7+ / protocol 4 trở lên). Không phụ thuộc Android.
 */
public final class McProtocol {

    /** Phiên bản giao thức gửi trong handshake (Minecraft 1.20.4). Server chỉ dùng để báo lại phiên bản của nó. */
    public static final int DEFAULT_PROTOCOL = 765;

    public static final int DEFAULT_PORT = 25565;

    /** Giới hạn kích thước một gói tin để tránh cấp phát bộ nhớ quá lớn từ dữ liệu không tin cậy. */
    public static final int MAX_PACKET_BYTES = 2 * 1024 * 1024;

    private McProtocol() {
    }

    /** Gói Handshake (id 0x00) với next state = 1 (status). Trả về dữ liệu đã đóng khung (length + payload). */
    public static byte[] handshake(int protocolVersion, String host, int port) throws IOException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream(64);
        VarInt.write(payload, 0x00);
        VarInt.write(payload, protocolVersion);
        writeString(payload, host);
        payload.write((port >>> 8) & 0xFF);
        payload.write(port & 0xFF);
        VarInt.write(payload, 1); // next state: status
        return frame(payload.toByteArray());
    }

    /** Gói Status Request (id 0x00, payload rỗng). */
    public static byte[] statusRequest() throws IOException {
        return frame(new byte[] {0x00});
    }

    /** Gói Ping (id 0x01) kèm 8 byte giá trị (long). */
    public static byte[] pingRequest(long value) throws IOException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream(9);
        payload.write(0x01);
        for (int i = 7; i >= 0; i--) {
            payload.write((int) ((value >>> (i * 8)) & 0xFF));
        }
        return frame(payload.toByteArray());
    }

    /** Thêm tiền tố độ dài VarInt cho một payload. */
    public static byte[] frame(byte[] payload) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(payload.length + 5);
        VarInt.write(out, payload.length);
        out.write(payload);
        return out.toByteArray();
    }

    public static void writeString(OutputStream out, String s) throws IOException {
        byte[] bytes = s.getBytes("UTF-8");
        VarInt.write(out, bytes.length);
        out.write(bytes);
    }

    /** Đọc một gói tin đã đóng khung và trả về phần payload (không gồm tiền tố độ dài). */
    public static byte[] readPacket(InputStream in, int maxBytes) throws IOException {
        int length = VarInt.read(in);
        if (length <= 0) {
            throw new IOException("Độ dài gói tin không hợp lệ: " + length);
        }
        if (length > maxBytes) {
            throw new IOException("Gói tin quá lớn: " + length + " byte");
        }
        byte[] buf = new byte[length];
        int off = 0;
        while (off < length) {
            int n = in.read(buf, off, length - off);
            if (n < 0) {
                throw new EOFException("Kết nối đóng giữa chừng khi đọc gói tin");
            }
            off += n;
        }
        return buf;
    }

    /** Bộ đọc tuần tự trên payload của một gói tin. */
    public static final class Packet {
        private final byte[] data;
        private int pos;

        public Packet(byte[] data) {
            this.data = data;
            this.pos = 0;
        }

        public int remaining() {
            return data.length - pos;
        }

        public int readVarInt() throws IOException {
            int result = 0;
            for (int i = 0; i < 5; i++) {
                if (pos >= data.length) {
                    throw new IOException("Gói tin bị cắt khi đọc VarInt");
                }
                int b = data[pos++] & 0xFF;
                result |= (b & 0x7F) << (7 * i);
                if ((b & 0x80) == 0) {
                    return result;
                }
            }
            throw new IOException("VarInt quá dài trong gói tin");
        }

        public String readString(int maxBytes) throws IOException {
            int len = readVarInt();
            if (len < 0 || len > maxBytes) {
                throw new IOException("Chuỗi có độ dài không hợp lệ: " + len);
            }
            if (pos + len > data.length) {
                throw new IOException("Gói tin bị cắt khi đọc chuỗi");
            }
            String s = new String(data, pos, len, "UTF-8");
            pos += len;
            return s;
        }

        public long readLong() throws IOException {
            if (pos + 8 > data.length) {
                throw new IOException("Gói tin bị cắt khi đọc long");
            }
            long v = 0;
            for (int i = 0; i < 8; i++) {
                v = (v << 8) | (data[pos++] & 0xFFL);
            }
            return v;
        }
    }
}
