package com.example.vigil.network

import com.example.vigil.model.PvpLiveState
import kotlinx.coroutines.flow.StateFlow

/**
 * Giao diện chung cho tầng truyền tải PvP 1v1 thời gian thực.
 * Cho phép PvpRepository chuyển đổi linh hoạt giữa PvpSocket (WebSocket trực tiếp tới server)
 * và PvpCloudRelay (kênh dự phòng qua ntfy.sh WebSocket) mà không thay đổi ViewModel hay giao diện.
 */
interface PvpTransport {
    /** Luồng trạng thái thời gian thực của trận đấu (điểm đối thủ, khung hình JPEG, độ trễ RTT). */
    val state: StateFlow<PvpLiveState>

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
}
