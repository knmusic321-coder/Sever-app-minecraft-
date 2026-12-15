# MC Server Finder

Ứng dụng Android dò tìm và kiểm tra **server Minecraft Java Edition** — không cần tài khoản, không quảng cáo, không thư viện ngoài.

## Tính năng

| Tab | Chức năng |
|---|---|
| **Kiểm tra** | Nhập `host` hoặc `host:port` (tên miền, IPv4, IPv6, kể cả `minecraft://...`), thực hiện Server List Ping: phiên bản, số người chơi, danh sách người chơi, MOTD có màu (§), favicon, độ trễ (ping), IP phân giải được, bản ghi SRV. |
| **Quét LAN** | Quét dải mạng Wi-Fi hiện tại (`192.168.1.0/24`, `192.168.1.10-60`, hoặc tiền tố `192.168.1`) trên các cổng bạn chọn để tìm server Minecraft Java. Có thanh tiến trình, hủy giữa chừng, kết quả hiện trực tiếp. |
| **Thế giới LAN** | Lắng nghe multicast `224.0.2.60:4445` để phát hiện thế giới đang mở **"Open to LAN"** trong Minecraft Java (kèm MOTD, cổng, IP máy chủ). Có `MulticastLock` để Wi-Fi không lọc gói. |
| **Cổng** | Quét một dải cổng trên một host (ví dụ `25560-25575`) để tìm nhiều server cùng lúc. |
| **Lịch sử** | Tự lưu 50 lần kiểm tra gần nhất; chạm để kiểm tra lại, chạm giữ để xóa/sao chép địa chỉ. |

Giao diện tối, tiếng Việt, một Activity duy nhất (dùng `android.*` thuần — **không cần AndroidX**, không kéo thư viện mạng bên thứ ba).

## Cách hoạt động

- **Server List Ping** (giao thức 1.7+): mã hóa/giải mã VarInt, gói Handshake (`0x00`), Status Request (`0x00`), Status Response (JSON), Ping/Pong (`0x01`). Bộ phân tích JSON và MOTD màu viết tay, có giới hạn kích thước gói để chống dữ liệu độc hại.
- **SRV**: khi không chỉ định cổng, tra `_minecraft._tcp.<host>` qua DNS-over-HTTPS (Cloudflare, dự phòng Google). Nếu mạng không có DoH, tự động bỏ qua và dùng cổng 25565.
- **Quét mạng**: thread pool song song, timeout ngắn cho từng đích (400–500 ms), hỗ trợ hủy; quét tối đa 2000 cổng / 16384 đích mỗi lần.
- **Thế giới LAN**: `MulticastSocket` join nhóm `224.0.2.60:4445`, lọc gói `[MOTD]...[/MOTD][AD]port[/AD]`, sau đó ping từng thế giới để lấy thông tin đầy đủ.

## Yêu cầu

- Android **7.0 (API 24)** trở lên, target API 34
- Quyền: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` (chỉ để nghe multicast LAN)

## Build

### 1. Android Studio (khuyến nghị)

Mở thư mục project trong Android Studio (Ladybug trở lên). Project dùng AGP 8.5.2 / Gradle 8.7 (JDK 17+).
Nếu máy chưa có Gradle wrapper (`gradlew`), chạy `gradle wrapper` một lần hoặc để Android Studio tự tạo.

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # chạy unit test (JUnit 4)
```

### 2. APK dựng sẵn

APK đã được build và ký bằng toolchain thủ công (aapt2 → javac → D8 → ký v1+v2+v3), nằm tại:

```
dist/mc-server-finder-1.0.0.apk
```

Cài đặt:

```bash
adb install -r dist/mc-server-finder-1.0.0.apk
```

> APK trong `dist/` được ký bằng khóa thử nghiệm tạm thời (không đưa khóa vào repo). Khi phát hành thật, hãy tạo keystore riêng, thêm vào `local.properties` / biến môi trường và cấu hình `signingConfigs` trong `app/build.gradle`.

## Cấu trúc mã nguồn

```
app/src/main/java/com/knmusic321/mcserverfinder/
├── core/                 # Thuần Java, không phụ thuộc Android — dễ unit test
│   ├── Json.java             # Parser JSON tối giản
│   ├── VarInt.java           # VarInt giao thức Minecraft
│   ├── McProtocol.java       # Đóng gói Handshake / Status / Ping
│   ├── ServerPinger.java     # Server List Ping đầy đủ (DNS → SRV → TCP → JSON → ping)
│   ├── StatusJson.java       # JSON status → CheckResult, chuẩn hóa MOTD
│   ├── MotdFormatter.java    # Phân tích mã màu § (16 màu + hex + kiểu chữ)
│   ├── HostPort.java         # Phân tích "host[:port]" / IPv6 / URL
│   ├── DohSrvResolver.java   # Tra bản ghi SRV qua DNS-over-HTTPS
│   ├── NetInfo.java          # Liệt kê mạng LAN / sinh danh sách IP /24
│   ├── PortScanner.java      # Quét dải cổng trên một host
│   ├── SubnetScanner.java    # Quét danh sách IP × cổng
│   ├── LanWorldListener.java # Nghe multicast thế giới LAN 224.0.2.60:4445
│   └── CheckResult.java      # Kết quả kiểm tra
├── data/HistoryStore.java    # Lưu lịch sử (SharedPreferences, tối đa 50 mục)
└── ui/                       # Giao diện (1 Activity + 5 tab)
    ├── MainActivity.java
    ├── CheckTab.java / ScanTab.java / LanWorldTab.java / PortTab.java / HistoryTab.java
    ├── ResultRenderer.java   # Thẻ kết quả: MOTD màu, thanh người chơi, favicon
    ├── Ui.java               # Màu sắc, view builder
    └── Async.java            # Luồng nền + Handler

app/src/test/java/.../core/
├── ProtocolTest.java     # JSON, VarInt, gói tin, StatusJson, MOTD, HostPort, SRV, LAN parse
├── NetworkTest.java      # ServerPinger, PortScanner, SubnetScanner, NetInfo (dùng server giả lập loopback)
└── TestSupport.java      # FakeMcServer / SilentServer cho kiểm thử
```

## Kiểm thử

44 unit test độc lập mạng ngoài (máy chủ Minecraft giả lập chạy trên `127.0.0.1`) bao gồm:

- Phân tích/cắt lỗi JSON, VarInt, gói tin quá khổ
- Ping server online, server đóng sau status, cổng từ chối kết nối, server im lặng (timeout), dịch vụ không phải Minecraft
- Quét cổng/dải mạng, hủy giữa chừng, callback tiến trình
- Phân tích MOTD màu/hex/kiểu chữ, `host:port`, IPv6, bản ghi SRV, gói LAN

```bash
JAVA_HOME=/path/to/jdk ./gradlew testDebugUnitTest
```

## Giới hạn đã biết

- Android không có API DNS SRV công khai → dùng DoH; một số mạng chặn DoH thì bản ghi SRV bị bỏ qua (vẫn kiểm tra được bằng cổng 25565).
- Một số router/AP chặn multicast → tab **Thế giới LAN** không thấy gì; dùng tab **Quét LAN** thay thế.
- Ứng dụng chỉ đọc thông tin công khai của server (Server List Ping). Không quét mạng ngoài ý muốn: tab Scan LAN mặc định chỉ quét /24 của chính máy.
- "Open to LAN" trong Minecraft hiện đại dùng cổng ngẫu nhiên và chỉ hoạt động trong cùng mạng — đó cũng là phạm vi dò tìm.

## Giấy phép

MIT — xem [LICENSE](LICENSE).
