package com.example.vigil.network

import com.example.vigil.model.PvpLiveState
import com.google.gson.JsonObject
import kotlinx.coroutines.flow.StateFlow

/**
 * Giao diện chung cho tầng truyền tải PvP 1v1 thời gian thực.
 * Cho phép PvpRepository chuyển đổi linh hoạt giữa PvpSocket (WebSocket trực tiếp tới server)
 * và PvpCloudRelay (kênh dự phòng qua ntfy.sh WebSocket) mà không thay đổi ViewModel hay giao diện.
 */
interface PvpTransport {
    /** Luồng trạng thái thời gian thực của trận đấu (điểm đối thủ, khung hình JPEG, độ trễ RTT). */
    val state: StateFlow<PvpLiveState>

    /** Bộ lắng nghe gói tin báo hiệu WebRTC (`rtc_offer`, `rtc_answer`, `rtc_ice`, `rtc_restart`, `rtc_flowing`) từ đối thủ. */
    var onSignal: ((JsonObject) -> Unit)?

    /** Mở kết nối thời gian thực vào phòng PvP theo roomId và tên người chơi. */
    fun connect(roomId: String, username: String)

    /** Đóng kết nối và giải phóng tài nguyên chạy nền. */
    fun close()

    /** Gửi ngay trạng thái điểm số, số rep, góc khớp và gợi ý tư thế sang đối thủ. */
    fun sendState(reps: Int, score: Int, angle: Int, hint: String)

    /** Gửi một khung hình JPEG nhị phân; tự động bỏ khung cũ nếu mạng đang nghẽn. */
    fun sendFrame(jpeg: ByteArray)

    /** Gửi thông báo rời/hủy trận sớm để dừng trận ngay trên cả hai thiết bị. */
    fun sendForfeit(username: String)

    /** Gửi thông báo kết thúc trận đấu bình thường khi hết giờ (00:00) trước khi đóng kết nối. */
    fun sendEnd()

    /** Gửi gói tin báo hiệu WebRTC (`rtc_*`) dạng JSON text sang đối thủ. */
    fun sendSignal(json: String): Boolean

    /**
     * Điều chỉnh chu kỳ gửi giữ nhịp trạng thái của tầng truyền tải (ví dụ 10 giây khi WebRTC DataChannel đang mở).
     * Truyền `<= 0` để khôi phục chu kỳ mặc định của từng transport.
     */
    fun setStateKeepAliveIntervalMs(intervalMs: Long) {}
}
