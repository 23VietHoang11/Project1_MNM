# Kiến trúc ứng dụng Vigil (Android)

## Tóm tắt trong một câu

> Mỗi tính năng nằm trong một thư mục `feature/<tên>` gồm 3 tầng: **Screen** vẽ giao diện, **ViewModel** giữ trạng thái, **Repository** lấy và lưu dữ liệu. Dữ liệu chính nằm trong **SQLite trên máy**, server chỉ **đồng bộ chạy nền**.

## 1. Ba tầng và quy tắc gọi

```
┌──────────────────────┐
│  Screen (Composable) │  Vẽ giao diện, nhận thao tác người dùng
└──────────┬───────────┘
           │ chỉ gọi ↓
┌──────────▼───────────┐
│      ViewModel       │  Giữ trạng thái màn hình (mutableStateOf), xử lý logic
└──────────┬───────────┘
           │ chỉ gọi ↓
┌──────────▼───────────┐
│      Repository      │  Nơi DUY NHẤT được gọi SQLite và server
└─────┬──────────┬─────┘
      ↓          ↓
 VigilSqlDb   ApiClient
 (SQLite,     (REST server,
  nguồn chính) đồng bộ nền)
```

Quy tắc (chỉ cho giảng viên thấy bằng cách tìm trong code):
1. File `*Screen.kt` **không** import `VigilSqlDb` hay `ApiClient`.
2. File `*ViewModel.kt` **không** chạy câu SQL và **không** gọi `ApiClient`.
3. Chỉ file `*Repository.kt` (và `core/`) mới được chạm vào dữ liệu.

## 2. Bản đồ thư mục

```
com.example.vigil
├── MainActivity.kt          Điều hướng (NavHost), thanh tab dưới, thông báo toàn cục
├── core/
│   ├── AppContainer.kt      Tạo DB + mọi Repository đúng 1 lần (tự làm DI, không dùng thư viện)
│   ├── PlayerSession.kt     Dữ liệu người chơi đang đăng nhập, dùng chung cho mọi tính năng
│   └── PlayerRepository.kt  Đọc hồ sơ + túi đồ của người chơi từ SQLite
├── feature/
│   ├── auth/     Đăng nhập, đăng ký, đăng xuất
│   ├── home/     Màn hình Hôm nay, điểm danh tuần, nhiệm vụ ngày/tuần/tháng
│   ├── workout/  Phiêu lưu, tập luyện bằng camera AI, rớt đồ
│   ├── shop/     Cửa hàng: mua, bán vật phẩm
│   ├── hero/     Anh hùng: trang bị, chỉ số, túi đồ
│   ├── friend/   Bạn bè, lời mời kết bạn, bảng xếp hạng
│   ├── guild/    Bang hội, thành viên, lời mời, đơn xin vào, Boss thế giới
│   ├── pvp/      Đấu trường 1v1: ghép trận, video, tính điểm
│   └── admin/    Trang quản trị: người dùng, quái vật, bài tập, chống gian lận, vật phẩm
├── data/VigilSqlDb.java     Toàn bộ câu SQL (SQLite)
├── network/
│   ├── ApiClient.java       Các lời gọi HTTP REST lên server và ghép trận PvP
│   ├── PvpTransport.kt      Giao diện chung cho tầng truyền tải PvP thời gian thực
│   ├── PvpSocket.kt         Client WebSocket trực tiếp (/ws/pvp): điểm số, signaling WebRTC & JPEG dự phòng
│   ├── PvpVideoCall.kt      Luồng video WebRTC 1v1 (24–30 FPS, mã hóa phần cứng, P2P/TURN)
│   └── PvpCloudRelay.kt     Kênh Cloud Relay (WebSocket ntfy.sh: điểm số `_s`, JPEG dự phòng `_v`, signaling WebRTC `_r`)
├── model/                   Các lớp dữ liệu (Item, Guild, UserProfile, PvpLiveState...)
├── pose/                    AI đếm rep (ML Kit): PoseCalculator, RepCounter
└── ui/                      Theme + thành phần giao diện dùng chung
```

Mỗi thư mục `feature/` đều có:

| File | Tầng | Vai trò |
|---|---|---|
| `XxxScreen.kt` (và `XxxComponents.kt`, `XxxDialogs.kt`) | Screen | Giao diện |
| `XxxViewModel.kt` | ViewModel | Trạng thái + logic |
| `XxxRepository.kt` | Repository | Dữ liệu (SQLite + server) |

Đầu mỗi file có vài dòng chú thích ghi rõ file thuộc tầng nào, dùng bảng SQLite nào và đồng bộ API nào.

## 3. Vì sao chọn SQLite làm nguồn chính?

- **Chạy được khi không có mạng.** Đi tập ở phòng gym sóng yếu vẫn đếm rep, nhận thưởng bình thường.
- **Giao diện phản hồi ngay.** Ghi SQLite rất nhanh, không phải chờ server trả lời.
- **Demo dễ.** Không cần bật server vẫn chạy được toàn bộ app.
- Server dùng để **đồng bộ** (bảng xếp hạng chung, bang hội nhiều người, PvP, trang admin web). Lời gọi server chạy trong `Dispatchers.IO` nên không làm đơ giao diện.

Đánh đổi (nên tự nói ra trước khi bị hỏi): dữ liệu trên máy và trên server có thể lệch nhau nếu đồng bộ lỗi, và việc kiểm tra gian lận phía server còn yếu. Hướng cải tiến là để server làm nguồn chính và SQLite chỉ làm bộ nhớ đệm.

## 4. Ví dụ luồng dữ liệu: mua một vật phẩm

```
ShopScreen.kt          người dùng bấm "Mua"  →  vm.buyItem(item)
ShopViewModel.kt       kiểm tra đủ vàng/kim cương
                       →  repo.buyItemLocal(userId, item)
ShopRepository.kt      →  db.buyItem(...)                (SQLite: trừ tiền, thêm vào user_inventory)
ShopViewModel.kt       session.refresh()                (cập nhật vàng, túi đồ cho mọi màn hình)
                       ioLaunch { repo.syncBuyItemRemote(...) }  (gửi lên server ở luồng nền)
ShopScreen.kt          Compose tự vẽ lại vì trạng thái đã đổi
```

Mọi tính năng khác đi theo đúng khuôn này.

## 5. Dữ liệu dùng chung giữa các tính năng

Vàng, cấp, túi đồ, chỉ số sức mạnh... được nhiều màn hình dùng (Cửa hàng, Anh hùng, Tập luyện, PvP). Thay vì mỗi ViewModel giữ một bản riêng, chúng nằm ở **một chỗ duy nhất**: `core/PlayerSession.kt`.

`AppContainer` là singleton, nên mọi ViewModel lấy ra **cùng một** `PlayerSession`. Sau mỗi thao tác làm thay đổi người chơi (mua, bán, trang bị, tập xong, nhận thưởng), ViewModel gọi `session.refresh()` và mọi màn hình tự cập nhật.

## 6. Giao diện thích ứng nhiều màn hình (responsive)

Toàn bộ nằm trong `ui/adaptive/WindowSize.kt`. App phân loại màn hình theo bề rộng (chuẩn Material 3 Window Size Class):

| Loại | Bề rộng | Thiết bị | Giao diện |
|---|---|---|---|
| Compact | < 600dp | Điện thoại | Thanh tab dưới đáy, như cũ |
| Medium | 600–839dp | Màn gập mở ra, máy tính bảng nhỏ | Thanh tab chuyển sang bên trái (`SideRail`) |
| Expanded | ≥ 840dp | Máy tính bảng | Thanh bên trái + nội dung căn giữa, rộng tối đa 840dp |

Ba công cụ chính:
- `rememberWindowWidthClass()` đọc bề rộng màn hình và trả về Compact / Medium / Expanded. Kết quả được đưa xuống mọi màn hình qua `LocalWindowWidthClass`.
- `AdaptiveContent` giới hạn bề rộng nội dung để chữ không bị kéo dài cả màn hình máy tính bảng.
- `AdaptiveGrid` là lưới tự tính số cột theo chỗ trống: túi đồ có 4 cột trên điện thoại và nhiều hơn trên máy tính bảng; thẻ "Luyện tập tự do" có 2 cột trên điện thoại, 3–4 cột trên màn lớn.

Ngoài ra, trên **điện thoại nhỏ** (< 360dp) phần đầu màn hình Hôm nay đưa vàng và kim cương xuống dòng riêng. Tên quái và tên người chơi quá dài thì tự cắt bằng dấu "…" thay vì tràn ra ngoài.

Màn tập luyện và PvP vẫn để toàn màn hình vì camera cần khung lớn. Lưu ý: từ Android 16, trên màn hình ≥ 600dp hệ điều hành bỏ qua việc khóa màn hình dọc, nên các bố cục trên là cần thiết để app hiển thị đúng trên máy tính bảng.

## 7. Đồng bộ PvP thời gian thực

- **Video bằng WebRTC (chất lượng tương đương Messenger/Zalo):**
  - Trước đây video gửi từng ảnh JPEG rời rạc (240×320, ≤9 FPS) qua WebSocket nên băng thông cao mà vẫn giật. Nay `network/PvpVideoCall.kt` dùng **WebRTC** (chỉ video, không xin quyền micro): nén luồng hình ảnh 640×480 ở **24–30 FPS** bằng **codec phần cứng** (VP8/H.264), truyền thẳng **P2P** giữa 2 máy nên độ trễ thấp, và **tự động thích ứng bitrate** (150 kbps – 1,2 Mbps, ưu tiên giữ mượt khung hình `MAINTAIN_FRAMERATE`) khi mạng yếu.
- **Signaling WebRTC cho cả phòng server lẫn phòng cloud (`vigil_room_`):**
  - Với phòng server: kết nối WebSocket `/ws/pvp` (`PvpSocket`) giữ kết nối song công liên tục để truyền ngay các gói text JSON nhẹ: điểm số (`state`), bỏ cuộc (`forfeit`), kết thúc (`end`/`bye`/`peer_left`), đo độ trễ (`ping`/`pong`) và các gói **bắt tay WebRTC (signaling)** gồm `rtc_offer`, `rtc_answer`, `rtc_ice`, `rtc_restart`, `rtc_flowing` (giữ nguyên SDP thuần; server chỉ chuyển tiếp nguyên văn, không đổi giao thức server).
  - Với phòng cloud `vigil_room_` (khi 2 điện thoại khác mạng như **4G + Wi-Fi** không chạm được server LAN nên ghép trận qua sảnh `ntfy.sh`): `PvpRepository` vẫn khởi tạo `PvpVideoCall` và định tuyến signaling qua `PvpCloudRelay` trên kênh mới `<roomId>_r`, ghép chung trong cùng 1 WebSocket `wss://ntfy.sh/<roomId>_s,<roomId>_v,<roomId>_r/ws` (gửi ngay không bị giới hạn tốc độ khung JPEG 250 ms). Vì `ntfy.sh` tự biến body > 4096 byte thành file đính kèm, `PvpCloudRelay` nén trường `sdp` của `rtc_offer`/`rtc_answer` bằng raw Deflate (`BEST_COMPRESSION`, `nowrap=true`) → Base64 vào trường `"z"` (bỏ `"sdp"`), phía nhận giải nén lại (và cả hai tầng nhận đều chấp nhận `"sdp"` hoặc `"z"`). Nếu JSON sau khi nén vẫn vượt 3500 byte, gói được tách thành các mảnh `rtc_chunk` (≤ 3000 ký tự/mảnh, gồm `id`, `n`, `of`, `p`) rồi ghép lại ở phía nhận (tự bỏ bộ mảnh chưa đủ sau 10 giây). Nhờ vậy 2 máy khác mạng (4G + Wi-Fi) vẫn nối thẳng video **P2P** 24–30 FPS thay vì kẹt ở JPEG.
  - Quy tắc chọn vai trò đồng nhất cho cả phòng server và phòng cloud: người chơi có `username` (viết thường) nhỏ hơn giữ vai trò OFFERER (hòa tên → so `deviceId`), tự gửi lại offer mỗi 2 giây cho tới khi nhận được answer và tự ICE restart tối đa 3 lần nếu mất kết nối. Khi mở song song cả `PvpSocket` và `PvpCloudRelay`, signaling đi qua mọi kênh đang hoạt động và `PvpVideoCall` tự loại trùng lặp offer/answer/ICE.
- **STUN, cấu hình TURN trong `local.properties` và tự quay về JPEG:**
  - **STUN** (`stun.l.google.com:19302`, `stun1.l.google.com:19302`) giúp 2 máy tìm địa chỉ mạng công cộng để nối thẳng **P2P** — hoạt động tốt khi cùng Wi-Fi và trên đa số mạng 4G + Wi-Fi.
  - Khi nhà mạng 4G/CGNAT chặn nối thẳng P2P (NAT đối xứng khắt khe), có thể cấu hình máy chủ trung chuyển **TURN** trong file `local.properties` ở thư mục gốc dự án (đã nằm trong `.gitignore`, tuyệt đối không commit thông tin đăng nhập):
    ```properties
    vigil.turn.urls=turn:host:3478?transport=udp,turns:host:443?transport=tcp
    vigil.turn.user=<username>
    vigil.turn.pass=<password>
    ```
    `app/build.gradle.kts` tự nạp 3 khóa trên vào `BuildConfig.TURN_URLS`, `BuildConfig.TURN_USER`, `BuildConfig.TURN_PASS` (mặc định rỗng `""`), và `PvpVideoCall` thêm 1 `IceServer` chứa toàn bộ danh sách URL khi không rỗng.
  - Trong lúc WebRTC đang bắt tay ở phòng cloud (hoặc khi chưa cấu hình TURN mà mạng chặn P2P), hệ thống giữ kênh dự phòng JPEG (huy hiệu `JPEG`, hiện `đang kết nối…` thay cho `0 fps` khi đang đàm phán). Ngay khi luồng WebRTC thông cả hai chiều (`mediaFlowing` + `rtc_flowing` từ đối thủ), app dừng hẳn nén/gửi JPEG lên `_v` (tiết kiệm dữ liệu 4G) và tự bật lại nếu WebRTC ngắt, trong khi điểm số vẫn chạy liên tục qua `_s`.
- **Điểm số & trạng thái trận đấu qua WebRTC DataChannel P2P:**
  - Sau khi WebRTC kết nối, điểm số/rep (`state`), `forfeit`, `end`, nhịp giữ luồng `rtc_flowing` (mỗi 3 giây) và đo RTT (`ping`/`pong` mỗi 2 giây) đi thẳng P2P qua một `DataChannel` thương lượng sẵn (`"game"`, `id = 0`, `ordered = true`) — không qua máy chủ trung gian và không chạm giới hạn tốc độ (`HTTP 429`) của `ntfy.sh`. Kênh `ntfy.sh` và WebSocket `/ws/pvp` chỉ còn dùng để bắt tay (signaling), gửi bản sao an toàn cho `forfeit`/`end`, giữ nhịp trạng thái thưa mỗi 10 giây và tự động làm dự phòng khi DataChannel đóng.
- **Tách riêng tốc độ AI và tốc độ Video:**
  - Trong `PvpCameraComponents.kt`, `ImageAnalysis` chạy 640×480 ở 24–30 FPS (`YUV_420_888`). Mỗi khung hình được sao chép nhanh sang `JavaI420Buffer` (tái sử dụng buffer pool) để đẩy ngay vào WebRTC ở đủ 24–30 FPS, sau đó `ImageProxy` được đóng ngay lập tức.
  - ML Kit Pose Detection chạy bất đồng bộ trên bản sao `NV21` chỉ khi bộ dò đang rảnh (`AtomicBoolean`); nếu AI đang bận xử lý khung trước thì khung mới bỏ qua AI nhưng vẫn đi vào video bình thường. Nhờ vậy video luôn mượt 24–30 FPS mà không bị kéo chậm theo tốc độ suy luận AI.

## 8. Câu hỏi giảng viên hay hỏi

**Hỏi: Kiến trúc này là gì?**
MVVM kết hợp Repository pattern, tổ chức theo tính năng (feature-based packaging).

**Hỏi: ViewModel được tạo ra thế nào? Có dùng Hilt/Dagger không?**
Không. Mỗi ViewModel kế thừa `AndroidViewModel(app)` và lấy phụ thuộc qua `AppContainer.from(app)`. Đây là cách tiêm phụ thuộc thủ công (manual DI). Màn hình gọi `viewModel<XxxViewModel>()` để Android tạo và giữ ViewModel qua các lần xoay màn hình.

**Hỏi: Câu SQL của tính năng bang hội nằm ở đâu?**
`feature/guild/GuildRepository.kt` liệt kê mọi thao tác; mỗi hàm gọi một hàm tương ứng trong `data/VigilSqlDb.java` (ví dụ `createGuild`, `joinGuild`).

**Hỏi: Vì sao Screen không gọi thẳng database?**
Để tách giao diện khỏi dữ liệu. Có thể đổi nguồn dữ liệu (ví dụ chuyển sang server làm chính) mà không phải sửa giao diện, và dễ kiểm thử ViewModel riêng.

**Hỏi: AI đếm rep hoạt động thế nào?**
`pose/PoseCalculator.java`: ML Kit trả về 33 điểm khớp. Code lấy 3 điểm (ví dụ vai – khuỷu – cổ tay khi hít đất), tính góc khớp, làm mượt bằng trung bình 5 khung hình. Đầu tiên người tập phải duỗi thẳng vào tư thế chuẩn bị. Sau đó một rep được tính khi góc đi từ "co" (dưới ngưỡng `contract`) sang "duỗi" (trên ngưỡng `extend`). Mỗi trạng thái phải giữ ít nhất 2 khung hình liên tiếp, và hai rep phải cách nhau ít nhất 0,85 giây, để không đếm nhầm khi rung tay. Code bỏ qua khung hình bị che khớp hoặc sai tư thế. Plank thì tính theo số giây giữ thân thẳng.
