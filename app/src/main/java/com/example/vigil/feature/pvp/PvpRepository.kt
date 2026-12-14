package com.example.vigil.feature.pvp

import android.content.Context
import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.PvpMatchRecord
import com.example.vigil.model.PvpOpponent
import com.example.vigil.model.PvpRoomSyncState
import com.example.vigil.network.ApiClient

/**
 * Repository quản lý Đấu Trường Solo PvP 1v1: danh sách đối thủ, lịch sử đấu, lưu kết quả,
 * ghép trận và đồng bộ điểm và ảnh JPEG qua HTTP ~85 ms với server, hoặc qua ntfy.sh khi không có server.
 * Tầng: Repository (feature/pvp).
 * Bảng SQLite: pvp_matches, users, user_inventory, items.
 * API Server: /api/pvp/finish, /api/pvp/queue/join, /api/pvp/queue/cancel, /api/pvp/room/sync, /api/pvp/room/forfeit (kèm dự phòng ntfy.sh).
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) đồng bộ phòng đấu và lưu lịch sử nền, không chặn giao diện.
 */
class PvpRepository(private val db: VigilSqlDb) {

    constructor(db: VigilSqlDb, @Suppress("UNUSED_PARAMETER") appContext: Context) : this(db)

    /** Lấy danh sách đối thủ PvP từ SQLite cục bộ. */
    fun getOpponents(userId: Int): List<PvpOpponent> = db.getPvpOpponents(userId)

    /** Lấy lịch sử các trận đấu Solo PvP 1v1 của người chơi từ SQLite cục bộ. */
    fun getHistory(userId: Int): List<PvpMatchRecord> = db.getPvpHistory(userId)

    /** Ghi nhận kết quả trận đấu PvP và cộng thưởng vàng/XP vào SQLite cục bộ. */
    fun recordMatchLocal(
        userId: Int,
        p1Name: String,
        p2Name: String,
        exercise: String,
        durationSec: Int,
        p1Reps: Int,
        p1Score: Int,
        p2Reps: Int,
        p2Score: Int,
        forfeitedBy: String
    ): PvpMatchRecord = db.recordPvpMatch(
        userId,
        p1Name,
        p2Name,
        exercise,
        durationSec,
        p1Reps,
        p1Score,
        p2Reps,
        p2Score,
        forfeitedBy
    )

    /** Đồng bộ kết quả trận đấu Solo PvP lên máy chủ ở luồng nền. */
    fun syncSaveMatchRemote(
        p1Name: String,
        p2Name: String,
        exercise: String,
        durationSec: Int,
        p1Reps: Int,
        p1Score: Int,
        p2Reps: Int,
        p2Score: Int,
        winnerName: String
    ): Boolean = ApiClient.savePvpMatch(
        p1Name,
        p2Name,
        exercise,
        durationSec,
        p1Reps,
        p1Score,
        p2Reps,
        p2Score,
        winnerName
    )

    /** Gửi tín hiệu tham gia hàng đợi ghép trận trực tuyến PvP 1v1. */
    fun joinQueueRemote(
        username: String,
        avatar: String,
        level: Int,
        attackDamage: Int,
        exercise: String,
        durationSec: Int,
        resetQueue: Boolean
    ): PvpRoomSyncState = ApiClient.joinPvpQueue(
        username,
        avatar,
        level,
        attackDamage,
        exercise,
        durationSec,
        resetQueue
    )

    /** Hủy trạng thái chờ ghép trận trực tuyến của người chơi. */
    fun cancelQueueRemote(username: String) {
        ApiClient.cancelPvpQueue(username)
    }

    /**
     * Đồng bộ trạng thái phòng đấu PvP (số rep, điểm, góc khớp, gợi ý tư thế và ảnh JPEG Base64)
     * qua HTTP với server hoặc dự phòng ntfy.sh 6 kênh xoay vòng khi không có server.
     */
    fun syncRoomRemote(
        roomId: String,
        username: String,
        reps: Int,
        score: Int,
        angle: Int,
        hint: String,
        frameBase64: String?
    ): PvpRoomSyncState = ApiClient.syncPvpRoom(
        roomId,
        username,
        reps,
        score,
        angle,
        hint,
        frameBase64
    )

    /** Gửi tín hiệu rời/hủy trận sớm tới server và kênh ntfy.sh của phòng đấu PvP. */
    fun forfeitRoomRemote(roomId: String, username: String, reps: Int, score: Int) {
        ApiClient.forfeitPvpRoom(roomId, username, reps, score)
    }
}
