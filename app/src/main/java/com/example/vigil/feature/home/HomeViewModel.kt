package com.example.vigil.feature.home

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.example.vigil.core.AppContainer
import com.example.vigil.model.DailyCheckInReward
import com.example.vigil.model.QuestItem

/**
 * ViewModel cho màn hình Hôm Nay, Thử Thách và Kinh Thư Điểm Danh & Nhiệm Vụ.
 * Tầng: ViewModel (feature/home).
 * Giữ trạng thái điểm danh tuần, danh sách nhiệm vụ và làm việc với QuestRepository.
 */
class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.questRepository

    var weeklyCheckInRewards by mutableStateOf<List<DailyCheckInReward>>(emptyList())
    var canClaimCheckInToday by mutableStateOf(false)
    var questsList by mutableStateOf<List<QuestItem>>(emptyList())
    var weekReps by mutableIntStateOf(0)

    init {
        if (session.isLoggedIn) {
            load()
        }
    }

    /** Nạp lại dữ liệu điểm danh tuần, số rep trong tuần và danh sách nhiệm vụ từ SQLite. */
    fun load() {
        val userId = session.currentUserId
        val (checkInList, canClaim) = repo.getWeeklyCheckInRewards(userId)
        weeklyCheckInRewards = checkInList
        canClaimCheckInToday = canClaim
        val wReps = repo.getWeekReps(userId)
        weekReps = wReps
        questsList = repo.getQuests(
            userId,
            session.todayReps,
            wReps,
            session.totalReps,
            session.streak,
            session.stage,
            session.level
        )
    }

    /** Thực hiện điểm danh hàng ngày để nhận Vàng/Gem và làm mới hồ sơ người chơi. */
    fun claimWeeklyCheckIn(): Boolean {
        val (success, msg) = repo.claimWeeklyReward(session.currentUserId)
        session.toastMessage = msg
        if (success) {
            session.refresh()
            load()
            return true
        }
        return false
    }

    /** Nhận thưởng hoàn thành một nhiệm vụ trong Kinh Thư và làm mới hồ sơ người chơi. */
    fun claimQuest(quest: QuestItem): Boolean {
        val (success, msg) = repo.claimQuestReward(session.currentUserId, quest)
        session.toastMessage = msg
        if (success) {
            session.refresh()
            load()
            return true
        }
        return false
    }
}
