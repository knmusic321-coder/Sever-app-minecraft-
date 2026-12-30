# MC Server Finder

Ứng dụng Android **tự động dò tìm** và kiểm tra **server Minecraft Java Edition** — không cần nhập IP thủ công, không tài khoản, không quảng cáo, không thư viện ngoài.

## Cách hoạt động: bấm 1 nút để tự dò tìm

Tab **Dò tìm** (mặc định khi mở app) chỉ cần bấm **"BẮT ĐẦU DÒ TÌM TỰ ĐỘNG"**. Ứng dụng tự quét mọi nguồn trong mạng của bạn (không dùng danh sách server cố định nào):

| Nguồn | Cách dò |
|---|---|
| **Thế giới Open to LAN** | Nghe multicast `224.0.2.60:4445` (có MulticastLock) — bắt thế giới đang mở cho LAN trong Minecraft Java; tự nghe lại định kỳ trong lúc quét |
| **Máy này** | Kiểm tra `127.0.0.1` trên cổng phổ biến 25565–25575 **+ 8 cổng ngẫu nhiên** (1024–65534) |
| **Mạng Wi-Fi hiện tại** | Quét **LIÊN TỤC không giới hạn vòng** toàn bộ `/24` (vd. `192.168.1.1–254`): vòng 1 cổng phổ biến 25565–25570; các vòng sau rút **6 cổng ngẫu nhiên mới** từ bộ bài 1024–65534 (không lặp cho đến khi dùng hết) và **đảo thứ tự IP** mỗi vòng. Song song 128 luồng. Chỉ dừng khi bấm **DỪNG** |

**Cơ chế ghi nhận:** đích nào không online thì **bỏ qua im lặng** (không log "hết thời gian chờ", không đưa vào kết quả). Chỉ server **ONLINE** mới được ghi log và hiển thị. **Mọi server dò được lưu NGAY vào tab Lịch sử** (kể cả khi đang quét tiếp).

Khung **LOG TIẾN ĐỘ** chỉ hiện các mốc tiến độ + server online:

```
▶ Bước 3/4 · Mạng LAN 192.168.1.0/24 (192.168.1.23) — vòng 1: cổng phổ biến 25565,25566,25567,25568,25569,25570 — 254 IP × 6 cổng
   … tiến độ vòng này: 1524/1524 đích
✔ ONLINE #1: 192.168.1.7:25565 · CÓ NGƯỜI CHƠI 3/20 · 14ms · Paper 1.20.4 · [LAN]
↳ vòng 1 xong: kiểm tra 1524 đích, tìm thấy 1 server (tổng: 1540 đích, 1 server)
▶ Bước 3/4 · Mạng LAN 192.168.1.0/24 — vòng 2: đổi 6 cổng ngẫu nhiên (48312, 29104, …) + đảo thứ tự IP
✔ ONLINE #2: 192.168.1.9:51234 · HOẠT ĐỘNG 0/20 người chơi · 22ms · Vanilla 1.21 · [LAN]
```

(Header đếm "đã kiểm tra N đích · M server online"; log tự cuộn, có nút **Ẩn log / Hiện log**, giới hạn 160k ký tự.)

Kết quả được **gộp trùng và tự phân loại, sắp xếp**:

- 🟢 **CÓ NGƯỜI CHƠI** — server đang hoạt động và có người online (xếp người đông nhất trước)
- 🔵 **ĐANG HOẠT ĐỘNG** — server online nhưng hiện chưa có ai (xếp theo độ trễ ping)
- ⚪ **KHÔNG PHẢN HỒI** — không kết nối được (hiện rút gọn, tối đa 15 dòng)

Mỗi kết quả hiện: địa chỉ `host:port`, nhãn phân loại, nguồn dò tìm, MOTD có màu, phiên bản, số người chơi + thanh đầy, danh sách người chơi, favicon, độ trễ, IP. Chạm để xem chi tiết/kiểm tra lại, chạm giữ để sao chép địa chỉ.

## Các tab khác

| Tab | Chức năng |
|---|---|
| **Quét mạng** | Quét dải mạng tùy chọn (`192.168.1.0/24`, `192.168.1.10-60`, `192.168.1`) trên các cổng bạn nhập — không giới hạn số đích, lưu ngay Lịch sử |
| **Quét cổng** | Quét dải/danh sách cổng (`31000-39900`, `25565,25566`, `1-65535`) trên một host — **không giới hạn số cổng, quét ĐỦ từng cổng trong dải, không bỏ sót** (kể cả cổng đã quét lần trước vẫn quét lại); timeout 1000ms để server hoạt động không bị bỏ lỡ. **Cơ chế dải:** một dải (ví dụ `25560-25575`) **chỉ được coi là ĐÃ QUÉT THỰC SỰ khi có ít nhất 1 cổng trong dải hoạt động** — không tìm thấy cổng hoạt động nào thì dải chưa được xác thực, không ghi nhớ ♡; cổng đã từng quét mà nay tìm thấy server hiện **♡ đỏ**, server **đã từng tìm thấy ONLINE ở lần trước** hiện **✅️ xanh** (lần đầu tìm thấy KHÔNG đánh dấu); log + trạng thái "đã quét N/N (đủ 100%)", chạm để dừng, lưu ngay Lịch sử |
| **Nhập tay** | Kiểm tra một địa chỉ cụ thể (tên miền/IPv4/IPv6/`minecraft://…`) — có tra SRV qua DoH |
| **Lịch sử** | Tự lưu mọi server dò được (tối đa 200 mục, gộp trùng `host:port`), chia **2 nhóm**: 🟢 CÓ NGƯỜI CHƠI / ⚪ KHÔNG CÓ NGƯỜI CHƠI. Nút **🔄 Reload** kiểm tra lại từng server và **chỉ cập nhật** thông tin (online/người chơi/phiên bản/plugin/thời gian) — **không xóa mục nào**, không đụng ghi chú whitelist, không đụng đánh dấu "đay sao chép". Chip **🔒/🔓/❓ whitelist** bên phải từng dòng: chạm để ghi chú; icon **📋** sao chép IP: chạm để sao chép — **tự đánh dấu dòng chữ "đay sao chép"** trên dòng đó. Server đã xác thực có icon **✅️** xanh trước tên; cổng đã từng quét có **♡ đỏ**. Chạm dòng để kiểm tra lại, chạm **🗑** để XÓA từng server (xác nhận), chạm giữ cũng xóa từng mục, nút **Xóa toàn bộ lịch sử** để xóa hết — **bản ghi ẨN (✅️/\"đay sao chép\") KHÔNG bị xóa** |

Mọi thẻ kết quả và hàng lịch sử đều có **icon 📋 sao chép nhanh địa chỉ IP** (chạm là sao chép ngay, không cần chạm giữ). Thẻ kết quả còn hiện **🧩 danh sách plugin/mod** mà server công bố (trường JSON `plugins`/`modinfo` — server không công bố thì không hiện).

**✅️ Xác thực server + đánh dấu "đay sao chép"**:
- **✅️ Xác thực (đánh dấu từ LẦN THỨ 2)**: mỗi server tìm thấy ONLINE (Quét cổng, Quét mạng, Dò tìm, Kiểm tra) được **lưu riêng** vào bộ nhớ đệm ẩn (`data/FoundStore`, SharedPreferences `mc_finder_found`, tách khỏi Lịch sử, tối đa 300 mục). **Lần đầu quét tìm thấy → KHÔNG đánh dấu**; khi **quét lại lần 2** mà tìm thấy → app **xem lại bộ nhớ ẩn có trùng IP server không** → có trùng thì tự động hiện icon **✅️ xanh** trước địa chỉ trên thẻ kết quả **và hàng Lịch sử** (IP vẫn kèm icon đánh dấu), dễ phân biệt server "đã xác thực" với server mới tìm thấy. Quyết định đánh dấu được **ghi nhận vào chính mục lịch sử** (`HistoryStore.Entry.verified`, JSON `ver`) — hàng Lịch sử/thẻ render **từ giá trị này** (không hỏi lại bộ nhớ ẩn), nên **lần đầu tìm thấy KHÔNG hiện ✅️** ngay cả khi bộ nhớ ẩn đã chứa IP; chỉ **lần quét lại có trùng** mới hiện ✅️. Bộ nhớ ẩn **lưu vĩnh viễn dưới dạng ẩn** — **không bị xóa** khi nhấn "Xóa toàn bộ lịch sử" hay xóa từng mục.
- **Đánh dấu "đay sao chép"**: thay thế đánh dấu ⭐ yêu thích. Chạm icon **📋** sao chép trên hàng Lịch sử (hoặc thẻ kết quả) → sao chép IP + **tự ghi nhớ** đánh dấu "đay sao chép" — vừa trên dòng lịch sử (`HistoryStore.Entry.copied`, JSON `cop`), vừa **lưu ẨN vĩnh viễn** vào `data/CopiedStore` (SharedPreferences `mc_finder_copied`, tách khỏi Lịch sử). **Lần sau gặp lại** (kể cả khi mục đã bị xóa rồi được thêm lại) → biết ngay IP server **đã từng sao chép chưa**, dòng hiện dòng chữ **"đay sao chép"**. **Reload và quét lại KHÔNG đụng** đánh dấu này; bản ghi ẩn **không bị xóa** khi xóa lịch sử/từng mục.
- **🗑 Xóa từng server**: mỗi dòng Lịch sử có nút **🗑** — chạm → xác nhận → xóa riêng mục đó khỏi Lịch sử (chỉ xóa lịch sử, **không** đụng bản ghi ẩn ✅️/đay sao chép).

**Ghi chú whitelist**: app **tự nhận diện từ MOTD** (`Whitelist: ON/OFF`, `⚡ Whitelist bật`, `tắt whitelist`, `no whitelist`… — mã màu `§` được bỏ trước khi dò) và hiện dòng `🔒 Server CÓ whitelist / 🔓 Server KHÔNG có whitelist` trên thẻ kết quả. Trong **Lịch sử**, mỗi dòng có chip **🔒 CÓ WHITELIST / 🔓 KHÔNG / ❓ CHƯA RÕ** — **chạm chip để đổi** (Chưa rõ → CÓ → KHÔNG → Chưa rõ), ghi chú lưu cùng server; **Reload không đụng tới ghi chú đã ghi** (chỉ tự điền khi mục còn "Chưa rõ").

## Cách hoạt động kỹ thuật

- **Server List Ping** (giao thức 1.7+): mã hóa/giải mã VarInt, gói Handshake `0x00`, Status Request `0x00`, Status Response (JSON), Ping/Pong `0x01`. JSON parser và MOTD màu viết tay, giới hạn gói 2 MB.
- **SRV**: khi không chỉ định cổng, tra `_minecraft._tcp.<host>` qua DNS-over-HTTPS (Cloudflare, dự phòng Google); lỗi mạng thì bỏ qua và dùng cổng 25565.
- **Tự dò tìm** (`core/AutoDiscovery.java`): chạy các nguồn, gọi lại `onStage/onProgress/onLog/onStats/onFound` để UI cập nhật trực tiếp; chỉ server ONLINE mới được thêm vào kết quả/log; gộp trùng theo `host:port`, sắp xếp theo nhóm.
- **Đổi cổng + đảo IP**: chế độ `Options.continuous = true` quét LAN **liên tục** — `shuffledPortDeck()` xáo bộ bài toàn bộ cổng 1024–65534, mỗi vòng `drawPorts()` rút 6 cổng mới (không lặp cho tới khi dùng hết bộ bài, bỏ qua cổng phổ biến đã quét vòng 1), `shuffled()` đảo thứ tự IP mỗi vòng; hạt giống ngẫu nhiên theo thời gian. Chạy `planRounds()` cho chế độ hữu hạn.
- **Chờ xong mới chuyển**: `PortScanner`/`SubnetScanner` chờ đến khi các luồng quét xong (hoặc bị hủy) thay vì cắt ở 60/90 giây.
- **Log**: `AutoDiscovery.formatFoundLog()` tạo dòng `✔ ONLINE #n: host:port · CÓ NGƯỜI CHƠI x/y · ping · phiên bản · [nguồn]`; đích offline không ghi log.
- **Sao chép nhanh**: `Ui.copyIconButton()` — nút 📋 trên thẻ kết quả/hàng lịch sử, chạm là sao chép `host[:port]` vào clipboard.
- **Plugin**: `core/Plugins.extract()` đọc `plugins.modinfo.modList[].modid` / `plugins[]` / `modinfo` từ JSON status (giới hạn 24 tên, loại trùng), `StatusJson.fill()` đổ vào `CheckResult.plugins`; thẻ kết quả hiện `🧩 Plugin (n): …`, `HistoryStore` lưu chuỗi gộp vào lịch sử.
- **✅️ Xác thực (lần 2 mới đánh dấu)**: `data/FoundStore` (SharedPreferences `mc_finder_found`, JSON `[{"h":...,"p":...}]`), API `markFound()/isFound()/count()` — server tìm thấy ONLINE lưu riêng. **Trước khi `markFound`, UI đọc `isFound` để chụp giá trị** (lần đầu tìm thấy → chưa có trong bộ nhớ ẩn → KHÔNG đánh dấu; lần 2 → có trùng → đánh dấu) và **ghi nhận vào mục lịch sử** (`HistoryStore.Entry.verified`, JSON `ver`; `add(r, verified)`, gộp trùng giữ `verified || old.verified`); hàng Lịch sử/thẻ render từ giá trị chụp này — **không hỏi lại bộ nhớ ẩn**, tránh hiện ✅️ trên lần đầu. `markFound` loại trùng + giới hạn 300 mục; lưu **vĩnh viễn dưới dạng ẩn**, không bị xóa cùng lịch sử.
- **Đánh dấu "đay sao chép"**: `HistoryStore.Entry.copied` (JSON `cop`) + **`data/CopiedStore`** (SharedPreferences `mc_finder_copied`, lưu ẨN vĩnh viễn, API `markCopied()/wasCopied()/count()`); `add()` giữ đánh dấu khi gộp trùng, `update()` (Reload) không đụng; icon 📋 sao chép (`Ui.copyIconButton` + `ResultRenderer.CopyMarkListener`) chạm → sao chép + tự đánh dấu **cả hai nơi**, hàng lịch sử hiện dòng chữ "đay sao chép" khi `e.copied || wasCopied` (biết đã sao chép dù mục đã xóa).
- **🗑 Xóa từng server**: nút 🗑 trên từng dòng Lịch sử (`ResultRenderer.DeleteListener`) → xác nhận → `HistoryStore.remove()` — chỉ xóa lịch sử, bản ghi ẩn ✅️/đay sao chép giữ nguyên.
- **Dấu ♡ đã từng quét**: `core/ScannedRanges` (gộp/kiểm tra khoảng `[lo,hi]`, nén danh sách cổng thành khoảng — thuần Java, có test) + `data/ScannedStore` (SharedPreferences `mc_finder_scanned`, host → khoảng đã gộp, tối đa 300 host). Quét cổng ghi nhớ sau khi quét (đủ ⇒ cả dải, hủy ⇒ phần đã quét), Quét mạng ghi nhớ từng host khi quét đủ; thẻ kết quả/hàng lịch sử có tiền tố **♡ đỏ** nếu đích đã từng quét. Dữ liệu CHỈ để hiển thị — lần sau vẫn quét lại toàn bộ. Timeout: Quét cổng 250→1000ms, Quét mạng 250→600ms (LAN nhanh 400→800ms) để server hoạt động không bị bỏ sót do trễ.
- **Whitelist**: `core/Whitelist.detect()` dò MOTD bằng regex (ON/OFF/bật/tắt/no…, `CASE_INSENSITIVE + UNICODE_CASE`, bỏ mã `§` trước) → `CheckResult.whitelist` (1/0/null); `HistoryStore.Entry.whitelist` (1=CÓ, 0=KHÔNG, 2=Chưa rõ) lưu trong JSON `wl`, `setWhitelist()` ghi chú tay, `add()` giữ ghi chú cũ khi gộp trùng, `update()` (Reload) chỉ tự điền khi còn "Chưa rõ"; chip `ResultRenderer.applyWhitelistLabel()`. 
- **Lịch sử 2 nhóm + Reload**: `HistoryTab.refresh()` chia `hasPlayers()` (online + có người chơi) / còn lại; `HistoryStore.update()` cập nhật tại chỗ một mục (không xóa), `reloadAll()` ping lại từng server rồi `update()` + vẽ lại dần.
- **Thế giới LAN**: `MulticastSocket` join nhóm `224.0.2.60:4445`, lọc `[MOTD]…[/MOTD][AD]port[/AD]`, sau đó ping từng thế giới.
- Hủy giữa chừng bằng cờ `AtomicBoolean`: quét cổng không giới hạn số cổng (tối đa 1–65535), dò tìm chạy liên tục đến khi bấm DỪNG.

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
│   ├── AutoDiscovery.java         # ★ Dò tìm tự động: LAN (liên tục, đổi cổng/đảo IP) + Open to LAN + localhost, log server online
│   ├── ServerPinger.java          # Server List Ping đầy đủ (DNS → SRV → TCP → JSON → ping)
│   ├── LanWorldListener.java      # Nghe multicast thế giới LAN 224.0.2.60:4445
│   ├── SubnetScanner.java         # Quét danh sách IP × cổng (chờ đến khi xong)
│   ├── PortScanner.java           # Quét dải/danh sách cổng trên một host (không giới hạn, scanPorts())
│   ├── NetInfo.java               # Liệt kê mạng LAN / sinh danh sách IP /24
│   ├── McProtocol.java / VarInt.java / Json.java   # Giao thức Minecraft & JSON parser
│   ├── StatusJson.java / MotdFormatter.java        # JSON status → CheckResult, MOTD màu §
│   ├── Plugins.java / Whitelist.java               # Plugin/mod từ JSON + ghi chú whitelist từ MOTD
│   ├── ScannedRanges.java                          # Khoảng cổng đã quét (dấu ♡) — gộp/kiểm tra khoảng
│   ├── HostPort.java              # Phân tích "host[:port]" / IPv6 / URL
│   ├── DohSrvResolver.java        # Tra bản ghi SRV qua DoH
│   └── CheckResult.java           # Kết quả kiểm tra (+ source, plugins, whitelist)
├── data/HistoryStore.java     # Lịch sử (tối đa 200 mục, ghi chú whitelist + đánh dấu "đay sao chép")
├── data/ScannedStore.java     # Các (host, cổng) đã từng quét → vẽ ♡ đỏ (chỉ hiển thị)
├── data/FoundStore.java       # Các server đã TÌM THẤY ONLINE (xác thực) → vẽ ✅️ xanh (lưu ẩn vĩnh viễn)
├── data/CopiedStore.java      # Các server đã TỪNG SAO CHÉP → "đay sao chép" (lưu ẩn vĩnh viễn)
└── ui/
    ├── MainActivity.java      # 5 tab: Dò tìm, Quét mạng, Quét cổng, Nhập tay, Lịch sử
    ├── DiscoverTab.java       # ★ Tab chính: dò tìm liên tục, khung LOG, lưu ngay vào Lịch sử
    ├── ResultRenderer.java    # Thẻ kết quả: nhãn CÓ NGƯỜI CHƠI / HOẠT ĐỘNG / OFFLINE, MOTD màu, favicon
    ├── ScanTab.java / PortTab.java / CheckTab.java / HistoryTab.java
    ├── Ui.java / Async.java

app/src/test/java/.../core/
├── ProtocolTest.java     # JSON, VarInt, gói tin, StatusJson, MOTD, HostPort, SRV, LAN parse
├── NetworkTest.java      # ServerPinger, PortScanner, SubnetScanner, NetInfo (server giả lập loopback)
├── DiscoveryTest.java    # ★ Phân loại, gộp trùng, sắp xếp, randomPorts/shuffled/planRounds, bộ bài cổng, chế độ liên tục (tất định), log
├── WhitelistTest.java    # Nhận diện whitelist từ MOTD (ON/OFF, bật/tắt, mã màu §) + nhãn 3 trạng thái
├── ScannedRangesTest.java # Khoảng cổng đã quét: gộp khoảng chồng/liền kề, bao phủ biên, nén danh sách cổng
└── TestSupport.java      # FakeMcServer (bind cổng tùy chọn) / SilentServer
```

## Kiểm thử

**83 unit test** (JUnit 4), không cần mạng ngoài (server Minecraft giả lập trên `127.0.0.1`):

- JSON/VarInt/gói tin lỗi cắt, quá khổ
- Ping server online, đóng sau status, cổng từ chối, server im lặng (timeout), dịch vụ không phải Minecraft
- Quét cổng/dải mạng, hủy giữa chừng, callback tiến trình
- MOTD màu/hex/kiểu, `host:port`, IPv6, SRV, gói LAN
- **AutoDiscovery**: phân loại CÓ NGƯỜI CHƠI / HOẠT ĐỘNG / OFFLINE, gộp trùng `host:port` giữ kết quả tốt nhất, sắp xếp (nhiều người chơi → ít → độ trễ), chạy end-to-end với 2 server giả lập, hủy giữa chừng
- **Đổi cổng / đảo IP**: cổng ngẫu nhiên nằm trong 1024–65534, không trùng nhau, không trùng cổng phổ biến hay vòng trước; `shuffled` giữ đủ IP và đổi thứ tự; `planRounds` đúng số vòng; bộ bài cổng đủ 64511 cổng không lặp; `drawPorts` rút không lặp qua 50 vòng
- **Liên tục**: `continuousModeScansWithoutLimitUntilCancelled` — chạy nhiều vòng không tự dừng, tìm được server giả lập, chỉ kết thúc khi bị hủy, có log tổng kết vòng
- **Log**: đích offline bị bỏ qua hoàn toàn (không log timeout/từ chối), chỉ log server ONLINE `✔ ONLINE #n …`
- **Plugin**: trích xuất từ `plugins.modinfo.modList` (có version), từ mảng `plugins[]`, loại trùng theo tên, giới hạn 24; `join/split` lưu lịch sử không mất tên
- **Whitelist**: nhận diện ON/OFF/bật/tắt/no/không có (kể cả mã màu `§`, hoa thường, tiếng Việt), từ khóa mập mờ → CÓ, không nhắc tới → null; StatusJson đổ vào CheckResult
- **Bao phủ quét**: `scanPortsProbesEveryPortAndFindsActiveServerInLargeRange` (dải 401 cổng có server ở giữa → mọi cổng báo cáo đúng 1 lần, server tìm thấy), `scanPortsProbesEveryPortEvenWhenNothingIsActive` (300 cổng không gì hoạt động → vẫn quét đủ, 0 kết quả), `subnetScannerProbesEveryHostPortPairWithoutSkipping` (2 IP × 101 cổng = 202 đích, không bỏ sót cặp nào)

## Giới hạn đã biết

- Android không có API DNS SRV công khai → dùng DoH; mạng chặn DoH thì bỏ qua SRV (vẫn ping bằng cổng 25565).
- Một số router/AP chặn multicast → nguồn "Open to LAN" không thấy gì; nguồn "Quét mạng LAN" vẫn tìm được thế giới LAN vì quét liên tục với cổng ngẫu nhiên mới mỗi vòng (rút dần từ bộ bài 64511 cổng).
- Không quét Internet công cộng: ứng dụng chỉ dò trong mạng LAN của chính máy + máy này + thế giới Open to LAN (không có danh sách server cố định nào).

## Giấy phép

MIT — xem [LICENSE](LICENSE).
