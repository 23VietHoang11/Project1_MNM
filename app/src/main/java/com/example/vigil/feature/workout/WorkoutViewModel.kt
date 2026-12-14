package com.example.vigil.feature.workout

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vigil.core.AppContainer
import com.example.vigil.model.WorkoutHistoryEntry
import com.example.vigil.model.WorkoutReward
import com.example.vigil.model.WorkoutSummaryStats
import com.example.vigil.pose.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * ViewModel quản lý lịch sử tập luyện, thống kê 7 ngày và ghi nhận hoàn thành buổi tập.
 * Tầng: ViewModel (feature/workout).
 * Gọi WorkoutRepository và cập nhật PlayerSession sau khi hoàn thành bài tập.
 */
class WorkoutViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.workoutRepository

    var workoutHistory by mutableStateOf<List<WorkoutHistoryEntry>>(emptyList())
    var workoutStats by mutableStateOf(WorkoutSummaryStats())
    var last7DaysData by mutableStateOf<List<Pair<LocalDate, Int>>>(emptyList())
    var weekRepsCount by mutableIntStateOf(0)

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

    /** Nạp lại lịch sử tập luyện, thống kê tổng hợp và dữ liệu biểu đồ 7 ngày từ SQLite. */
    fun load() {
        val userId = session.currentUserId
        workoutHistory = repo.getWorkoutHistory(userId)
        workoutStats = repo.getWorkoutStats(userId)
        val days = repo.getLast7Days(userId)
        last7DaysData = days
        weekRepsCount = days.sumOf { it.second }
    }

    /** Hoàn thành bài tập, lưu thưởng/rớt đồ cục bộ và đồng bộ nền lên máy chủ. */
    fun finishWorkout(
        exercise: Exercise,
        score: Int,
        isBoss: Boolean = false,
        isFreeTraining: Boolean = false,
        monsterStageId: Int? = null
    ): WorkoutReward? {
        if (score <= 0) return null

        val reward = repo.finishWorkoutLocal(
            session.currentUserId,
            exercise.name,
            score,
            if (exercise == Exercise.PLANK) score * 2 else 0,
            score,
            isBoss,
            isFreeTraining,
            monsterStageId
        )

        if (isFreeTraining) {
            session.lastReward = null
            session.toastMessage = "Đã hoàn thành buổi tập tự do: +$score rep! (Không có phần thưởng)"
        } else {
            session.lastReward = reward
        }
        session.refresh()
        load()

        ioLaunch {
            val remoteReward = repo.syncFinishWorkoutRemote(
                session.name,
                exercise.name,
                score,
                if (exercise == Exercise.PLANK) score * 2 else 0,
                score,
                isBoss,
                isFreeTraining
            )
            if (!isFreeTraining && remoteReward != null && remoteReward.droppedItem != null) {
                withContext(Dispatchers.Main) {
                    session.refresh()
                    load()
                }
            }
        }

        return if (isFreeTraining) null else reward
    }
}
