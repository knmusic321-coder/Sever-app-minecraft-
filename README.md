# MC Server Finder

Ứng dụng Android **tự động dò tìm** và kiểm tra **server Minecraft Java Edition** — không cần nhập IP thủ công, không tài khoản, không quảng cáo, không thư viện ngoài.

## Cách hoạt động: bấm 1 nút để tự dò tìm

Tab **Dò tìm** (mặc định khi mở app) chỉ cần bấm **"BẮT ĐẦU DÒ TÌM TỰ ĐỘNG"**. Ứng dụng tự quét mọi nguồn trong mạng/Internet của bạn:

| Nguồn | Cách dò |
|---|---|
| **Thế giới Open to LAN** | Nghe multicast `224.0.2.60:4445` (có MulticastLock) — bắt thế giới đang mở cho LAN trong Minecraft Java |
| **Máy này** | Kiểm tra `127.0.0.1` trên cổng 25565–25575 |
| **Mạng Wi-Fi hiện tại** | Quét toàn bộ `/24` của điện thoại (vd. `192.168.1.1–254`) trên cổng 25565–25570, song song 64 luồng |
| **Server công cộng nổi tiếng** | Kiểm tra danh sách server phổ biến (Hypixel, CubeCraft, Pika, Wynncraft, 2b2t, …) — xem `PopularServers.java` |

Kết quả được **gộp trùng và tự phân loại, sắp xếp**:

- 🟢 **CÓ NGƯỜI CHƠI** — server đang hoạt động và có người online (xếp người đông nhất trước)
- 🔵 **ĐANG HOẠT ĐỘNG** — server online nhưng hiện chưa có ai (xếp theo độ trễ ping)
- ⚪ **KHÔNG PHẢN HỒI** — không kết nối được (hiện rút gọn, tối đa 15 dòng)

Mỗi kết quả hiện: địa chỉ `host:port`, nhãn phân loại, nguồn dò tìm, MOTD có màu, phiên bản, số người chơi + thanh đầy, danh sách người chơi, favicon, độ trễ, IP. Chạm để xem chi tiết/kiểm tra lại, chạm giữ để sao chép địa chỉ.

## Các tab khác

| Tab | Chức năng |
|---|---|
| **Quét mạng** | Quét dải mạng tùy chọn (`192.168.1.0/24`, `192.168.1.10-60`, `192.168.1`) trên các cổng bạn nhập — khi cần quét sâu ngoài mặc định |
| **Quét cổng** | Quét một dải cổng (`25560-25575`) trên một host |
| **Nhập tay** | Kiểm tra một địa chỉ cụ thể (tên miền/IPv4/IPv6/`minecraft://…`) — có tra SRV qua DoH |
| **Lịch sử** | Tự lưu 50 lần kiểm tra gần nhất (chạm để kiểm tra lại, chạm giữ để xóa) |

## Cách hoạt động kỹ thuật

- **Server List Ping** (giao thức 1.7+): mã hóa/giải mã VarInt, gói Handshake `0x00`, Status Request `0x00`, Status Response (JSON), Ping/Pong `0x01`. JSON parser và MOTD màu viết tay, giới hạn gói 2 MB.
- **SRV**: khi không chỉ định cổng, tra `_minecraft._tcp.<host>` qua DNS-over-HTTPS (Cloudflare, dự phòng Google); lỗi mạng thì bỏ qua và dùng cổng 25565.
- **Tự dò tìm** (`core/AutoDiscovery.java`): chạy tuần tự các nguồn, gọi lại `onStage/onProgress/onFound` để UI cập nhật trực tiếp; gộp trùng theo `host:port` (giữ kết quả tốt nhất), sắp xếp theo nhóm.
- **Thế giới LAN**: `MulticastSocket` join nhóm `224.0.2.60:4445`, lọc `[MOTD]…[/MOTD][AD]port[/AD]`, sau đó ping từng thế giới.
- Hủy giữa chừng bằng cờ `AtomicBoolean`, giới hạn an toàn: 2000 cổng / 16384 đích cho quét tùy chọn.

## Yêu cầu

- Android **7.0 (API 24)** trở lên, target API 34
- Quyền: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` (nghe multicast LAN)
- Ứng dụng thuần Java, **không thư viện native** → chạy trên mọi ABI (arm64-v8a, arm, x86_64…)

## Build & tải APK

### Tải APK dựng sẵn (GitHub Actions)

Workflow `.github/workflows/build-apk.yml` tự chạy khi push: unit test → build debug → (tùy chọn) release có ký → upload Release `apk-v1.0.0`.

```
https://github.com/knmusic321-coder/Sever-app-minecraft-/releases/download/apk-v1.0.0/mc-server-finder-1.0.0-arm64-v8a.apk
```
(Chạy lại thủ công: tab **Actions** → **Build APK** → **Run workflow**.)

### Android Studio

Mở thư mục project (AGP 8.5.2 / Gradle 8.7 / JDK 17+), sau đó:

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # chạy unit test (JUnit 4)
```

### APK thủ công trong repo

`dist/mc-server-finder-1.0.0.apk` — bản build tay (aapt2 → javac → D8 → ký v1+v2+v3) để thử nhanh; bản trong Release là bản mới nhất do CI build.

> Khi phát hành thật, thêm 4 secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` để CI ký bằng keystore riêng (xem `app/build.gradle`).

## Cấu trúc mã nguồn

```
app/src/main/java/com/knmusic321/mcserverfinder/
├── core/                      # Thuần Java — không phụ thuộc Android, dễ unit test
│   ├── AutoDiscovery.java         # ★ Dò tìm tự động: LAN + Open to LAN + localhost + công cộng
│   ├── PopularServers.java        # Danh sách server công cộng nổi tiếng
│   ├── ServerPinger.java          # Server List Ping đầy đủ (DNS → SRV → TCP → JSON → ping)
│   ├── LanWorldListener.java      # Nghe multicast thế giới LAN 224.0.2.60:4445
│   ├── SubnetScanner.java         # Quét danh sách IP × cổng (dùng cho AutoDiscovery)
│   ├── PortScanner.java           # Quét dải cổng trên một host
│   ├── NetInfo.java               # Liệt kê mạng LAN / sinh danh sách IP /24
│   ├── McProtocol.java / VarInt.java / Json.java   # Giao thức Minecraft & JSON parser
│   ├── StatusJson.java / MotdFormatter.java        # JSON status → CheckResult, MOTD màu §
│   ├── HostPort.java              # Phân tích "host[:port]" / IPv6 / URL
│   ├── DohSrvResolver.java        # Tra bản ghi SRV qua DoH
│   └── CheckResult.java           # Kết quả kiểm tra (+ trường source)
├── data/HistoryStore.java     # Lịch sử (SharedPreferences, tối đa 50 mục)
└── ui/
    ├── MainActivity.java      # 5 tab: Dò tìm, Quét mạng, Quét cổng, Nhập tay, Lịch sử
    ├── DiscoverTab.java       # ★ Tab chính: 1 nút tự dò tìm, nhóm kết quả theo trạng thái
    ├── ResultRenderer.java    # Thẻ kết quả: nhãn CÓ NGƯỜI CHƠI / HOẠT ĐỘNG / OFFLINE, MOTD màu, favicon
    ├── ScanTab.java / PortTab.java / CheckTab.java / HistoryTab.java
    ├── Ui.java / Async.java

app/src/test/java/.../core/
├── ProtocolTest.java     # JSON, VarInt, gói tin, StatusJson, MOTD, HostPort, SRV, LAN parse
├── NetworkTest.java      # ServerPinger, PortScanner, SubnetScanner, NetInfo (server giả lập loopback)
├── DiscoveryTest.java    # ★ Phân loại, gộp trùng, sắp xếp, chạy AutoDiscovery với server giả lập
└── TestSupport.java      # FakeMcServer / SilentServer
```

## Kiểm thử

**54 unit test** (JUnit 4), không cần mạng ngoài (server Minecraft giả lập trên `127.0.0.1`):

- JSON/VarInt/gói tin lỗi cắt, quá khổ
- Ping server online, đóng sau status, cổng từ chối, server im lặng (timeout), dịch vụ không phải Minecraft
- Quét cổng/dải mạng, hủy giữa chừng, callback tiến trình
- MOTD màu/hex/kiểu, `host:port`, IPv6, SRV, gói LAN
- **AutoDiscovery**: phân loại CÓ NGƯỜI CHƠI / HOẠT ĐỘNG / OFFLINE, gộp trùng `host:port` giữ kết quả tốt nhất, sắp xếp (nhiều người chơi → ít → độ trễ), chạy end-to-end với 2 server giả lập, hủy giữa chừng

## Giới hạn đã biết

- Android không có API DNS SRV công khai → dùng DoH; mạng chặn DoH thì bỏ qua SRV (vẫn ping bằng cổng 25565).
- Một số router/AP chặn multicast → nguồn "Open to LAN" không thấy gì; nguồn "Quét mạng LAN" vẫn tìm được thế giới LAN (nó mở cổng ngẫu nhiên 1024–65535 — nếu cổng ngoài 25565–25570, dùng tab **Quét cổng** cho dải rộng).
- Danh sách server công cộng nổi tiếng là tĩnh, có thể lỗi thời theo thời gian — sửa trong `core/PopularServers.java`.
- Chỉ quét mạng LAN của chính máy (mặc định `/24`), không quét Internet ngoài danh sách công cộng.

## Giấy phép

MIT — xem [LICENSE](LICENSE).
