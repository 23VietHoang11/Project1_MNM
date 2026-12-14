package com.example.vigil.model

/**
 * Trạng thái đồng bộ thời gian thực của trận đấu Solo PvP 1v1 nhận từ đối thủ
 * (điểm số, số rep, góc khớp, khung hình JPEG nhị phân mới nhất, độ trễ RTT và trạng thái kết nối).
 */
data class PvpLiveState(
    val connected: Boolean = false,
    val oppReps: Int = 0,
    val oppScore: Int = 0,
    val oppAngle: Int = 165,
    val oppHint: String = "Đang vào tư thế",
    val oppFrame: ByteArray? = null,
    val oppFrameSeq: Int = 0,
    val forfeitedBy: String = "",
    val peerLeft: Boolean = false,
    val peerFinished: Boolean = false,
    val rttMs: Int = -1
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PvpLiveState) return false
        return connected == other.connected &&
            oppReps == other.oppReps &&
            oppScore == other.oppScore &&
            oppAngle == other.oppAngle &&
            oppHint == other.oppHint &&
            oppFrameSeq == other.oppFrameSeq &&
            forfeitedBy == other.forfeitedBy &&
            peerLeft == other.peerLeft &&
            peerFinished == other.peerFinished &&
            rttMs == other.rttMs &&
            ((oppFrame == null) == (other.oppFrame == null))
    }

    override fun hashCode(): Int {
        var result = connected.hashCode()
        result = 31 * result + oppReps
        result = 31 * result + oppScore
        result = 31 * result + oppAngle
        result = 31 * result + oppHint.hashCode()
        result = 31 * result + oppFrameSeq
        result = 31 * result + forfeitedBy.hashCode()
        result = 31 * result + peerLeft.hashCode()
        result = 31 * result + peerFinished.hashCode()
        result = 31 * result + rttMs
        result = 31 * result + (oppFrame != null).hashCode()
        return result
    }
}

/**
 * Trạng thái kết nối cuộc gọi video WebRTC giữa 2 thiết bị trong trận PvP 1v1.
 */
enum class PvpVideoStatus {
    IDLE,
    CONNECTING,
    CONNECTED_P2P,
    CONNECTED_RELAY,
    FAILED;

    /** True khi luồng video WebRTC (P2P hoặc TURN) đã thông và sẵn sàng hiển thị. */
    val isConnected: Boolean
        get() = this == CONNECTED_P2P || this == CONNECTED_RELAY
}

/**
 * Chỉ số đo thời gian thực của luồng video WebRTC nhận từ đối thủ (tốc độ khung hình, băng thông, kích thước).
 */
data class PvpVideoState(
    val status: PvpVideoStatus = PvpVideoStatus.IDLE,
    val mediaFlowing: Boolean = false,
    val peerMediaFlowing: Boolean = false,
    val dataChannelOpen: Boolean = false,
    val inboundFps: Int = 0,
    val inboundKbps: Int = 0,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0
) {
    /** True khi cả hai chiều WebRTC đều đang nhận khung hình nên có thể tắt luồng dự phòng JPEG. */
    val canStopJpegFallback: Boolean
        get() = mediaFlowing && peerMediaFlowing
}
