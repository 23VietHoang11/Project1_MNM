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
├── network/ApiClient.java   Các lời gọi HTTP REST lên server, ghép trận PvP và đồng bộ phòng (kèm dự phòng ntfy.sh)
├── model/                   Các lớp dữ liệu (Item, Guild, UserProfile, PvpRoomSyncState...)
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

- **Ghép trận trực tuyến (HTTP + dự phòng `ntfy.sh`):**
  - `PvpMatchmakingWaitingView` gọi `PvpViewModel.joinPvpQueue(...)` mỗi 900 ms trên `Dispatchers.IO`.
  - `ApiClient.joinPvpQueue` ưu tiên ghép trận qua server nội bộ (`/api/pvp/queue/join`, tự dò LAN Wi-Fi / Emulator và tunnel HTTPS) và đồng thời kiểm tra sảnh công cộng `ntfy.sh` khi không có server hoặc 2 máy khác mạng. Hệ thống chỉ ghép cặp khi cả hai người chơi chọn cùng bài tập và cùng thời gian.
- **Đồng bộ điểm số & ảnh JPEG qua HTTP ~85 ms (khi có server cùng Wi-Fi):**
  - Trong trận đấu, `PvpBattleView.kt` chạy vòng lặp đồng bộ mỗi **85 ms** (`delay(85L)`) qua `PvpViewModel.syncPvpRoom(...)` → `PvpRepository.syncRoomRemote(...)` → `ApiClient.syncPvpRoom(...)` trên `Dispatchers.IO`.
  - Mỗi chu kỳ gửi số rep, điểm số, góc khớp, gợi ý tư thế và khung hình mới nhất (`frameBase64`, chỉ đính kèm khi có khung mới) tới `/api/pvp/room/sync`, đồng thời nhận lại điểm số, ảnh đối thủ và trạng thái bỏ cuộc (`forfeitedBy`).
  - Khung hình **JPEG 240×320** mã hóa Base64 đạt khoảng **8–10 FPS** khi hai máy kết nối qua server cùng Wi-Fi.
- **Dự phòng qua `ntfy.sh` 6 kênh xoay vòng (~1,5 FPS khi không có server):**
  - Khi không có server nội bộ (hoặc phòng ghép qua Cloud `vigil_room_`), `ApiClient.syncCloudPvpRoom` tách riêng kênh điểm số (`<roomId>_s`, chỉ đăng khi tăng rep/điểm hoặc khi bỏ cuộc) và **6 kênh video xoay vòng** (`<roomId>_v0` đến `_v5`).
  - Ảnh được tự thu nhỏ về **220×300** JPEG và gửi cách nhau tối thiểu 650 ms (**~1,5 FPS**) để tránh giới hạn băng thông; phía nhận đọc gộp cả 7 kênh chỉ bằng một yêu cầu HTTP GET duy nhất.
- **Chụp khung hình CameraX, AI Pose và giải mã nền:**
  - `PvpCameraComponents.kt` (`PvpSafeCameraPreview`) trích xuất bitmap từ CameraX `ImageAnalysis` (`proxy.toBitmap()`, ~8,5 FPS mỗi 120 ms) kết hợp nhánh dự phòng lấy `previewView.bitmap` mỗi **180 ms** nếu thiết bị không hỗ trợ `proxy.toBitmap()`, thu nhỏ về **240×320**, nén JPEG chất lượng **58** (hạ xuống **46** nếu vượt 14 KB) sang Base64, đồng thời chạy ML Kit Pose Detection đếm rep tự động và có watchdog 1,5 giây tự đổi camera trước/sau nếu camera mặc định không trả khung hình.
  - `OpponentLiveVideoFeed` giải mã chuỗi Base64 thành `Bitmap` trên `Dispatchers.Default` để giữ giao diện mượt, và hiển thị khung xương AI theo góc khớp của đối thủ trong lúc chờ khung hình đầu tiên.
- **Bỏ cuộc & kết thúc trận đấu:**
  - Bấm "Rời phòng" / "Kết Thúc" gửi tín hiệu bỏ cuộc qua `PvpViewModel.forfeitPvpRoom(...)` → `ApiClient.forfeitPvpRoom(...)` (`/api/pvp/room/forfeit` và kênh `<roomId>_s`) để dừng trận trên cả hai thiết bị.
  - Khi đồng hồ đếm ngược về `00:00`, app đồng bộ lần cuối (tối đa 750 ms) để chốt điểm cuối cùng rồi lưu kết quả vào SQLite (`pvp_matches`) và đồng bộ nền lên `/api/pvp/finish`.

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
