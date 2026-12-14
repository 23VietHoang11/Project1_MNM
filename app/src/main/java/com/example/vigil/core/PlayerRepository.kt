package com.example.vigil.core

import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.InventoryItem
import java.time.LocalDate

/**
 * Snapshot dữ liệu hồ sơ người chơi đọc từ SQLite cục bộ.
 */
data class PlayerSnapshot(
    val name: String,
    val avatar: String,
    val gold: Int,
    val gems: Int,
    val xp: Int,
    val level: Int,
    val streak: Int,
    val totalReps: Int,
    val stage: Int,
    val role: String,
    val userStatus: Int,
    val lockReason: String?,
    val todayReps: Int,
    val inventory: List<InventoryItem>
)

/**
 * Repository tải hồ sơ người chơi hiện tại và túi đồ cho PlayerSession.
 * Tầng: Repository (Core).
 * Bảng SQLite: users, workouts, user_inventory, items.
 * API Server: Không (đồng bộ nền do từng Repository tính năng đảm nhiệm).
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) chỉ đồng bộ nền, không chặn giao diện.
 */
class PlayerRepository(private val db: VigilSqlDb) {

    /** Tải toàn bộ thông tin hồ sơ, số rep hôm nay và túi đồ của người chơi từ SQLite. */
    fun loadPlayerSnapshot(userId: Int): PlayerSnapshot? {
        val inventory = db.getInventory(userId)

        val readable = db.readableDatabase
        val cursor = readable.rawQuery("SELECT * FROM users WHERE id = ?", arrayOf(userId.toString()))
        var snapshot: PlayerSnapshot? = null
        if (cursor.moveToFirst()) {
            val name = cursor.getString(cursor.getColumnIndexOrThrow("username"))
            val avatar = cursor.getString(cursor.getColumnIndexOrThrow("avatar")) ?: "🧑‍🎤"
            val gold = cursor.getInt(cursor.getColumnIndexOrThrow("gold"))
            val gems = cursor.getInt(cursor.getColumnIndexOrThrow("gems"))
            val xp = cursor.getInt(cursor.getColumnIndexOrThrow("xp"))
            val level = cursor.getInt(cursor.getColumnIndexOrThrow("level"))
            val streak = cursor.getInt(cursor.getColumnIndexOrThrow("streak"))
            val totalReps = cursor.getInt(cursor.getColumnIndexOrThrow("total_reps"))
            val stage = cursor.getInt(cursor.getColumnIndexOrThrow("stage"))
            val roleIdx = cursor.getColumnIndex("role")
            val role = if (roleIdx != -1 && !cursor.isNull(roleIdx)) cursor.getString(roleIdx) else if (name.equals("Hachimi", ignoreCase = true)) "Admin" else "User"
            val statusIdx = cursor.getColumnIndex("status")
            val userStatus = if (statusIdx != -1 && !cursor.isNull(statusIdx)) cursor.getInt(statusIdx) else 1
            val lockReasonIdx = cursor.getColumnIndex("lock_reason")
            val lockReason = if (lockReasonIdx != -1 && !cursor.isNull(lockReasonIdx)) cursor.getString(lockReasonIdx) else null

            val todayStr = LocalDate.now().toString()
            val wCursor = readable.rawQuery("SELECT SUM(reps) FROM workouts WHERE user_id = ? AND created_at = ?", arrayOf(userId.toString(), todayStr))
            val todayReps = if (wCursor.moveToFirst()) wCursor.getInt(0) else 0
            wCursor.close()

            snapshot = PlayerSnapshot(
                name = name,
                avatar = avatar,
                gold = gold,
                gems = gems,
                xp = xp,
                level = level,
                streak = streak,
                totalReps = totalReps,
                stage = stage,
                role = role,
                userStatus = userStatus,
                lockReason = lockReason,
                todayReps = todayReps,
                inventory = inventory
            )
        }
        cursor.close()
        return snapshot
    }

    /** Tải lại danh sách vật phẩm trong túi đồ của người chơi từ SQLite. */
    fun getInventory(userId: Int): List<InventoryItem> = db.getInventory(userId)
}
