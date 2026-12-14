package com.example.vigil.feature.home

import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.DailyCheckInReward
import com.example.vigil.model.QuestItem
import java.time.LocalDate

/**
 * Repository quản lý dữ liệu Điểm danh hàng tuần và Hệ thống Nhiệm vụ (Ngày / Tuần / Tháng).
 * Tầng: Repository (feature/home).
 * Bảng SQLite: weekly_checkins, quest_claims, users, workouts.
 * API Server: Không (toàn bộ dữ liệu điểm danh và nhiệm vụ lưu trực tiếp trên SQLite cục bộ).
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) chỉ đồng bộ nền, không chặn giao diện.
 */
class QuestRepository(private val db: VigilSqlDb) {

    /** Lấy danh sách phần thưởng điểm danh 7 ngày và trạng thái có thể điểm danh hôm nay. */
    fun getWeeklyCheckInRewards(userId: Int): Pair<List<DailyCheckInReward>, Boolean> =
        db.getWeeklyCheckInRewards(userId)

    /** Nhận phần thưởng điểm danh hôm nay và cộng Vàng/Ngọc vào SQLite. */
    fun claimWeeklyReward(userId: Int): Pair<Boolean, String> =
        db.claimWeeklyReward(userId)

    /** Lấy danh sách nhiệm vụ Ngày, Tuần, Tháng kèm tiến độ hiện tại từ SQLite. */
    fun getQuests(
        userId: Int,
        todayReps: Int,
        weekReps: Int,
        totalReps: Int,
        streak: Int,
        stage: Int,
        level: Int
    ): List<QuestItem> = db.getQuests(userId, todayReps, weekReps, totalReps, streak, stage, level)

    /** Nhận thưởng hoàn thành một nhiệm vụ và lưu trạng thái đã nhận vào SQLite. */
    fun claimQuestReward(userId: Int, quest: QuestItem): Pair<Boolean, String> =
        db.claimQuestReward(userId, quest)

    /** Tính tổng số rep người chơi đã tập trong 7 ngày gần nhất từ bảng workouts. */
    fun getWeekReps(userId: Int): Int {
        var total = 0
        val readable = db.readableDatabase
        for (i in 6 downTo 0) {
            val d = LocalDate.now().minusDays(i.toLong())
            val c = readable.rawQuery(
                "SELECT SUM(reps) FROM workouts WHERE user_id = ? AND created_at = ?",
                arrayOf(userId.toString(), d.toString())
            )
            if (c.moveToFirst()) total += c.getInt(0)
            c.close()
        }
        return total
    }
}
