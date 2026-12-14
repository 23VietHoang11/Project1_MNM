package com.example.vigil.feature.workout

import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.WorkoutHistoryEntry
import com.example.vigil.model.WorkoutReward
import com.example.vigil.model.WorkoutSummaryStats
import com.example.vigil.network.ApiClient
import java.time.LocalDate

/**
 * Repository quản lý dữ liệu buổi tập, phần thưởng rớt đồ, lịch sử và thống kê luyện tập.
 * Tầng: Repository (feature/workout).
 * Bảng SQLite: workouts, users, user_inventory, items, boss_clears.
 * API Server: POST /api/workout/finish.
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) chỉ đồng bộ nền, không chặn giao diện.
 */
class WorkoutRepository(private val db: VigilSqlDb) {

    /** Lưu buổi tập, cập nhật chỉ số và quay phần thưởng rớt đồ trên SQLite cục bộ. */
    fun finishWorkoutLocal(
        userId: Int,
        exercise: String,
        reps: Int,
        holdSeconds: Int,
        score: Int,
        isBoss: Boolean,
        isFreeTraining: Boolean,
        monsterStageId: Int?
    ): WorkoutReward = db.finishWorkoutAndRollDrop(
        userId,
        exercise,
        reps,
        holdSeconds,
        score,
        isBoss,
        isFreeTraining,
        monsterStageId
    )

    /** Đồng bộ kết quả buổi tập lên máy chủ ở luồng nền. */
    fun syncFinishWorkoutRemote(
        username: String,
        exercise: String,
        reps: Int,
        holdSeconds: Int,
        score: Int,
        isBoss: Boolean,
        isFreeTraining: Boolean
    ): WorkoutReward? = ApiClient.finishWorkout(
        username,
        exercise,
        reps,
        holdSeconds,
        score,
        isBoss,
        isFreeTraining
    )

    /** Lấy danh sách lịch sử các buổi tập gần nhất của người chơi từ SQLite. */
    fun getWorkoutHistory(userId: Int): List<WorkoutHistoryEntry> = db.getWorkoutHistory(userId)

    /** Lấy thống kê tổng hợp (số buổi, calo, XP, vật phẩm rớt) từ SQLite. */
    fun getWorkoutStats(userId: Int): WorkoutSummaryStats = db.getWorkoutStats(userId)

    /** Truy vấn tổng số rep từng ngày trong 7 ngày gần nhất từ bảng workouts. */
    fun getLast7Days(userId: Int): List<Pair<LocalDate, Int>> {
        val list = mutableListOf<Pair<LocalDate, Int>>()
        val readable = db.readableDatabase
        for (i in 6 downTo 0) {
            val d = LocalDate.now().minusDays(i.toLong())
            val c = readable.rawQuery(
                "SELECT SUM(reps) FROM workouts WHERE user_id = ? AND created_at = ?",
                arrayOf(userId.toString(), d.toString())
            )
            val reps = if (c.moveToFirst()) c.getInt(0) else 0
            c.close()
            list.add(d to reps)
        }
        return list
    }

    /** Tính tổng số rep trong 7 ngày gần nhất của người chơi. */
    fun getWeekReps(userId: Int): Int = getLast7Days(userId).sumOf { it.second }
}
