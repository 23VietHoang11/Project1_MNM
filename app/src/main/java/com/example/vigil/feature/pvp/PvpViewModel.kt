package com.example.vigil.feature.pvp

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vigil.core.AppContainer
import com.example.vigil.model.PvpMatchRecord
import com.example.vigil.model.PvpOpponent
import com.example.vigil.model.PvpRoomSyncState
import com.example.vigil.pose.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel quản lý trạng thái Đấu Trường Solo PvP 1v1, lịch sử đấu và điều phối
 * đồng bộ điểm và ảnh JPEG qua HTTP ~85 ms với server, hoặc qua ntfy.sh khi không có server.
 * Tầng: ViewModel (feature/pvp).
 * Chỉ gọi PvpRepository và cập nhật PlayerSession, không gọi trực tiếp ApiClient hay VigilSqlDb.
 */
class PvpViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.pvpRepository

    var pvpOpponents by mutableStateOf<List<PvpOpponent>>(emptyList())
    var pvpHistory by mutableStateOf<List<PvpMatchRecord>>(emptyList())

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

    /** Lưu kết quả trận Solo PvP vào SQLite, làm mới phiên người chơi và đồng bộ nền lên server. */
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

    /**
     * Đồng bộ điểm số, rep, góc khớp, gợi ý tư thế và ảnh JPEG Base64 của phòng đấu PvP trên luồng IO.
     */
    suspend fun syncPvpRoom(
        roomId: String,
        reps: Int,
        score: Int,
        angle: Int,
        hint: String,
        frameBase64: String?
    ): PvpRoomSyncState = withContext(Dispatchers.IO) {
        repo.syncRoomRemote(
            roomId = roomId,
            username = session.name,
            reps = reps,
            score = score,
            angle = angle,
            hint = hint,
            frameBase64 = frameBase64
        )
    }

    /** Gửi tín hiệu rời/hủy trận sớm tới server và kênh ntfy.sh trên luồng nền IO. */
    fun forfeitPvpRoom(roomId: String, reps: Int, score: Int) {
        ioLaunch {
            repo.forfeitRoomRemote(roomId, session.name, reps, score)
        }
    }
}
