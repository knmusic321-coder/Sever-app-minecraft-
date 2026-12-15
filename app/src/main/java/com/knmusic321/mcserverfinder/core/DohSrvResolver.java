package com.knmusic321.mcserverfinder.core;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Map;

/**
 * Tra cứu bản ghi SRV {@code _minecraft._tcp.<host>} qua DNS-over-HTTPS (Cloudflare, dự phòng Google).
 * Trên Android không có API DNS SRV công khai nên dùng DoH; nếu thất bại thì bỏ qua (không coi là lỗi).
 */
public final class DohSrvResolver {

    private static final int CONNECT_TIMEOUT_MS = 1500;
    private static final int READ_TIMEOUT_MS = 2000;

    private DohSrvResolver() {
    }

    public static final class SrvRecord {
        public final int priority;
        public final int weight;
        public final int port;
        public final String target;

        public SrvRecord(int priority, int weight, int port, String target) {
            this.priority = priority;
            this.weight = weight;
            this.port = port;
            this.target = target;
        }
    }

    /** Trả về bản ghi SRV ưu tiên nhất (priority nhỏ nhất, rồi weight lớn nhất), hoặc null. */
    public static SrvRecord lookup(String host) {
        if (host == null || host.length() == 0) {
            return null;
        }
        String query = "_minecraft._tcp." + host;
        String json = fetch("https://cloudflare-dns.com/dns-query?name=" + encode(query) + "&type=SRV");
        SrvRecord rec = parse(json);
        if (rec == null) {
            json = fetch("https://dns.google/resolve?name=" + encode(query) + "&type=SRV");
            rec = parse(json);
        }
        return rec;
    }

    private static String encode(String s) {
        return s.replace(" ", "%20");
    }

    private static String fetch(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("Accept", "application/dns-json");
            conn.setRequestProperty("User-Agent", "MC-Server-Finder/1.0");
            int code = conn.getResponseCode();
            if (code != 200) {
                return null;
            }
            InputStream in = conn.getInputStream();
            BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            int guard = 0;
            while ((line = br.readLine()) != null && guard < 1000) {
                sb.append(line);
                guard++;
            }
            br.close();
            return sb.toString();
        } catch (Throwable t) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    static SrvRecord parse(String json) {
        if (json == null) {
            return null;
        }
        try {
            Map<String, Object> root = Json.object(Json.parse(json));
            if (root == null) {
                return null;
            }
            List<Object> answers = Json.array(root.get("Answer"));
            if (answers == null) {
                return null;
            }
            SrvRecord best = null;
            for (int i = 0; i < answers.size(); i++) {
                Map<String, Object> ans = Json.object(answers.get(i));
                if (ans == null) {
                    continue;
                }
                // type 33 = SRV
                if (Json.integer(ans.get("type"), 0) != 33) {
                    continue;
                }
                String data = Json.string(ans.get("data"));
                if (data == null) {
                    continue;
                }
                // Định dạng: "priority weight port target" (target có thể có dấu chấm cuối)
                String[] parts = data.trim().split("\\s+");
                if (parts.length < 4) {
                    continue;
                }
                try {
                    int priority = Integer.parseInt(parts[0]);
                    int weight = Integer.parseInt(parts[1]);
                    int port = Integer.parseInt(parts[2]);
                    String target = parts[3];
                    if (target.endsWith(".")) {
                        target = target.substring(0, target.length() - 1);
                    }
                    if (target.length() == 0 || port < 1 || port > 65535) {
                        continue;
                    }
                    if (best == null || priority < best.priority
                            || (priority == best.priority && weight > best.weight)) {
                        best = new SrvRecord(priority, weight, port, target);
                    }
                } catch (NumberFormatException ignored) {
                    // bỏ qua bản ghi lỗi
                }
            }
            return best;
        } catch (Throwable t) {
            return null;
        }
    }
}
