package com.example.vigil.feature.pvp

import android.app.Application
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vigil.core.AppContainer
import com.example.vigil.model.PvpLiveState
import com.example.vigil.model.PvpMatchRecord
import com.example.vigil.model.PvpOpponent
import com.example.vigil.model.PvpRoomSyncState
import com.example.vigil.model.PvpVideoState
import com.example.vigil.pose.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.webrtc.SurfaceViewRenderer

/**
 * ViewModel quản lý trạng thái Đấu Trường Solo PvP 1v1, lịch sử đấu và điều phối đồng bộ phòng trực tuyến.
 * Tầng: ViewModel (feature/pvp).
 * Chỉ gọi PvpRepository và cập nhật PlayerSession, không gọi trực tiếp ApiClient hay PvpSocket.
 */
class PvpViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.pvpRepository

    var pvpOpponents by mutableStateOf<List<PvpOpponent>>(emptyList())
    var pvpHistory by mutableStateOf<List<PvpMatchRecord>>(emptyList())

    /** Luồng trạng thái đồng bộ thời gian thực của trận đấu PvP đang diễn ra. */
    val liveState: StateFlow<PvpLiveState> = repo.liveState

    /** Luồng trạng thái cuộc gọi video WebRTC (P2P/TURN, FPS, Kbps). */
    val videoState: StateFlow<PvpVideoState> = repo.videoState

    init {
        if (session.isLoggedIn) {
            load()
        }
    }

    private fun ioLaunch(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /** Nạp lại danh sách đối thủ PvP và lịch sử trận đấu từ SQLite. */
    fun load() {
        pvpOpponents = repo.getOpponents(session.currentUserId)
        pvpHistory = repo.getHistory(session.currentUserId)
    }

    /** Làm mới dữ liệu đối thủ và lịch sử Đấu Trường PvP. */
    fun refreshPvpData() {
        load()
    }

    /** Mở kết nối thời gian thực (WebSocket + WebRTC) cho phòng PvP sau khi ghép trận thành công. */
    fun connectPvpRoom(roomId: String, opponentUsername: String = "") {
        repo.connectRealtime(roomId, session.name, opponentUsername)
    }

    /** Đẩy khung hình YUV từ CameraX vào kênh video WebRTC. */
    fun pushPvpCameraFrame(image: ImageProxy) {
        repo.pushCameraFrame(image)
    }

    /** Gắn SurfaceViewRenderer hiển thị luồng video WebRTC của đối thủ. */
    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        repo.attachRemoteRenderer(renderer)
    }

    /** Gỡ SurfaceViewRenderer khỏi luồng video WebRTC của đối thủ. */
    fun detachRemoteRenderer(renderer: SurfaceViewRenderer) {
        repo.detachRemoteRenderer(renderer)
    }

    /** Gửi ngay trạng thái rep, điểm số, góc khớp và gợi ý tư thế sang đối thủ. */
    fun sendPvpState(reps: Int, score: Int, angle: Int, hint: String) {
        repo.sendState(reps, score, angle, hint)
    }

    /** Gửi khung hình JPEG nhị phân sang đối thủ (bỏ khung cũ nếu mạng chậm). */
    fun sendPvpFrame(jpeg: ByteArray) {
        repo.sendFrame(jpeg)
    }

    /** Đóng kết nối thời gian thực của phòng PvP hiện tại. */
    fun closePvpRoom() {
        repo.closeRealtime()
    }

    /** Lưu kết quả trận Solo PvP vào SQLite, báo kết thúc trận bình thường (nếu không phải bỏ cuộc), đóng kết nối phòng và đồng bộ nền lên server. */
    fun finishPvpMatch(
        player2Name: String,
        exercise: Exercise,
        durationSec: Int,
        p1Reps: Int,
        p1Score: Int,
        p2Reps: Int,
        p2Score: Int,
        forfeitedBy: String = ""
    ): PvpMatchRecord {
        if (forfeitedBy.isBlank()) {
            repo.sendEnd()
        }
        repo.closeRealtime()

        val cleanP2 = player2Name.trim().ifEmpty { "Người Chơi 2" }
        val record = repo.recordMatchLocal(
            session.currentUserId,
            session.name,
            cleanP2,
            exercise.name,
            durationSec,
            p1Reps,
            p1Score,
            p2Reps,
            p2Score,
            forfeitedBy
        )
        session.refresh()
        load()

        ioLaunch {
            repo.syncSaveMatchRemote(
                session.name,
                cleanP2,
                exercise.name,
                durationSec,
                p1Reps,
                p1Score,
                p2Reps,
                p2Score,
                record.winnerName
            )
        }
        return record
    }

    /** Phát tín hiệu ghép trận trực tuyến trên luồng IO thông qua PvpRepository. */
    suspend fun joinPvpQueue(
        exercise: String,
        durationSec: Int,
        resetQueue: Boolean
    ): PvpRoomSyncState = withContext(Dispatchers.IO) {
        repo.joinQueueRemote(
            session.name,
            session.avatar,
            session.level,
            session.attackDamage,
            exercise,
            durationSec,
            resetQueue
        )
    }

    /** Hủy chờ ghép trận PvP trên luồng nền IO. */
    fun cancelPvpQueue() {
        ioLaunch {
            repo.cancelQueueRemote(session.name)
        }
    }

    /** Gửi tín hiệu rời/hủy trận sớm qua cả kênh thời gian thực và endpoint HTTP dự phòng, sau đó đóng kết nối. */
    fun forfeitPvpRoom(roomId: String, reps: Int, score: Int) {
        repo.sendForfeit(session.name)
        repo.closeRealtime()
        ioLaunch {
            repo.forfeitRoomRemote(roomId, session.name, reps, score)
        }
    }

    override fun onCleared() {
        super.onCleared()
        repo.closeRealtime()
    }
}
