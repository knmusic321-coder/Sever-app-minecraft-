package com.knmusic321.mcserverfinder.core;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Đọc/ghi VarInt theo định dạng nhị phân của giao thức Minecraft. */
public final class VarInt {

    private VarInt() {
    }

    public static void write(OutputStream out, int value) throws IOException {
        int v = value;
        while ((v & ~0x7F) != 0) {
            out.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write(v & 0x7F);
    }

    public static int read(InputStream in) throws IOException {
        int result = 0;
        for (int i = 0; i < 5; i++) {
            int b = in.read();
            if (b < 0) {
                throw new EOFException("Kết thúc luồng không mong đợi khi đọc VarInt");
            }
            result |= (b & 0x7F) << (7 * i);
            if ((b & 0x80) == 0) {
                return result;
            }
        }
        throw new IOException("VarInt quá dài (nhiều hơn 5 byte)");
    }

    /** Số byte cần để mã hóa giá trị. */
    public static int size(int value) {
        int v = value;
        int n = 1;
        while ((v & ~0x7F) != 0) {
            n++;
            v >>>= 7;
        }
        return n;
    }
}
