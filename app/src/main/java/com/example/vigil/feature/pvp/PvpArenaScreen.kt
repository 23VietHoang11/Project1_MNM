package com.example.vigil.feature.pvp

import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.vigil.model.PvpMatchRecord
import com.example.vigil.model.PvpOpponent
import com.example.vigil.pose.Exercise

internal enum class PvpStage {
    LOBBY,
    MATCHMAKING,
    VIDEO_CALL_BATTLE,
    RESULT
}

/**
 * Màn hình điều phối Đấu Trường Solo PvP 1v1 qua 4 giai đoạn: Sảnh chờ, Ghép trận, Video Call và Kết quả.
 * Tầng: Screen (feature/pvp).
 * Chỉ tương tác với PvpViewModel và PlayerSession, không gọi trực tiếp DB hay mạng.
 */
@Composable
fun PvpArenaScreen(
    vm: PvpViewModel = viewModel(),
    onClose: () -> Unit
) {
    val session = vm.session

    LaunchedEffect(Unit) {
        vm.refreshPvpData()
    }

    var selectedExercise by remember { mutableStateOf(Exercise.PUSHUP) }
    var selectedDurationSec by remember { mutableIntStateOf(30) }
    var stage by remember { mutableStateOf(PvpStage.LOBBY) }

    // Thông tin phòng đấu & đối thủ trực tuyến được ghép
    var activeRoomId by remember { mutableStateOf("") }
    var matchedOpponent by remember { mutableStateOf<PvpOpponent?>(null) }

    // Điểm số & số Rep của 2 người chơi trong trận (Chỉ tính từ AI Pose Camera & đồng bộ thực tế)
    var p1Reps by remember { mutableIntStateOf(0) }
    var p1Score by remember { mutableIntStateOf(0) }
    var p2Reps by remember { mutableIntStateOf(0) }
    var p2Score by remember { mutableIntStateOf(0) }
    var p2Angle by remember { mutableIntStateOf(165) }
    var p2Hint by remember { mutableStateOf("Đang vào tư thế") }
    var forfeitedByPlayer by remember { mutableStateOf("") }

    var matchRecord by remember { mutableStateOf<PvpMatchRecord?>(null) }

    fun calcPointsForRep(currentReps: Int): Int {
        val base = 100
        val comboBonus = (currentReps / 3) * 15
        val statBonus = session.totalPre * 2
        return base + comboBonus + statBonus
    }

    fun startMatchedBattle(
        opponent: PvpOpponent,
        roomId: String,
        roomExerciseName: String,
        roomDuration: Int
    ) {
        if (roomExerciseName.isNotBlank()) {
            runCatching { Exercise.valueOf(roomExerciseName) }.getOrNull()?.let {
                selectedExercise = it
            }
        }
        if (roomDuration > 0) {
            selectedDurationSec = roomDuration
        }
        matchedOpponent = opponent
        activeRoomId = roomId
        p1Reps = 0
        p1Score = 0
        p2Reps = 0
        p2Score = 0
        p2Angle = 165
        p2Hint = "Đang tập ${selectedExercise.label}"
        forfeitedByPlayer = ""
        matchRecord = null
        stage = PvpStage.VIDEO_CALL_BATTLE
    }

    when (stage) {
        PvpStage.LOBBY -> {
            PvpModernLobbyView(
                vm = vm,
                selectedExercise = selectedExercise,
                onSelectExercise = { selectedExercise = it },
                selectedDurationSec = selectedDurationSec,
                onSelectDuration = { selectedDurationSec = it },
                onStartMatchmaking = {
                    activeRoomId = ""
                    matchedOpponent = null
                    forfeitedByPlayer = ""
                    stage = PvpStage.MATCHMAKING
                },
                onClose = onClose
            )
        }

        PvpStage.MATCHMAKING -> {
            PvpMatchmakingWaitingView(
                vm = vm,
                selectedExercise = selectedExercise,
                selectedDurationSec = selectedDurationSec,
                onSwitchModeToMatch = { newEx, newDur ->
                    selectedExercise = newEx
                    selectedDurationSec = newDur
                },
                onMatched = { opp, roomId, roomEx, roomDur ->
                    startMatchedBattle(opp, roomId, roomEx, roomDur)
                },
                onCancelQueue = {
                    vm.cancelPvpQueue()
                    stage = PvpStage.LOBBY
                }
            )
        }

        PvpStage.VIDEO_CALL_BATTLE -> {
            val opp = matchedOpponent ?: PvpOpponent(0, "Đối Thủ Online", "🧑‍🎤", 1, 50, true)
            PvpMessengerVideoBattleView(
                vm = vm,
                roomId = activeRoomId,
                exercise = selectedExercise,
                durationSec = selectedDurationSec,
                p1Name = session.name,
                p1Avatar = session.avatar,
                p2Name = opp.username,
                p2Avatar = opp.avatar,
                p2Level = opp.level,
                p1Reps = p1Reps,
                p1Score = p1Score,
                p2Reps = p2Reps,
                p2Score = p2Score,
                p2Angle = p2Angle,
                p2Hint = p2Hint,
                onP1RepFromAiCamera = {
                    p1Reps += 1
                    p1Score += calcPointsForRep(p1Reps)
                },
                onRemoteOpponentSync = { rReps, rScore, rAngle, rHint ->
                    if (rReps > p2Reps) p2Reps = rReps
                    if (rScore > p2Score) p2Score = rScore
                    p2Angle = rAngle
                    if (rHint.isNotBlank()) p2Hint = rHint
                },
                onFinishCall = {
                    forfeitedByPlayer = ""
                    val rec = vm.finishPvpMatch(
                        player2Name = opp.username,
                        exercise = selectedExercise,
                        durationSec = selectedDurationSec,
                        p1Reps = p1Reps,
                        p1Score = p1Score,
                        p2Reps = p2Reps,
                        p2Score = p2Score,
                        forfeitedBy = ""
                    )
                    matchRecord = rec
                    stage = PvpStage.RESULT
                },
                onForfeitMatch = { whoForfeited ->
                    val actualForfeiter = whoForfeited.ifBlank { session.name }
                    forfeitedByPlayer = actualForfeiter
                    val rec = vm.finishPvpMatch(
                        player2Name = opp.username,
                        exercise = selectedExercise,
                        durationSec = selectedDurationSec,
                        p1Reps = p1Reps,
                        p1Score = p1Score,
                        p2Reps = p2Reps,
                        p2Score = p2Score,
                        forfeitedBy = actualForfeiter
                    )
                    matchRecord = rec
                    stage = PvpStage.RESULT
                }
            )
        }

        PvpStage.RESULT -> {
            val opp = matchedOpponent ?: PvpOpponent(0, "Đối Thủ Online", "🧑‍🎤", 1, 50, true)
            PvpModernResultView(
                p1Name = session.name,
                p1Avatar = session.avatar,
                p2Name = opp.username,
                p2Avatar = opp.avatar,
                exercise = selectedExercise,
                durationSec = selectedDurationSec,
                p1Reps = p1Reps,
                p1Score = p1Score,
                p2Reps = p2Reps,
                p2Score = p2Score,
                forfeitedBy = forfeitedByPlayer,
                record = matchRecord,
                onRematchQueue = {
                    activeRoomId = ""
                    matchedOpponent = null
                    forfeitedByPlayer = ""
                    stage = PvpStage.MATCHMAKING
                },
                onBackToLobby = {
                    stage = PvpStage.LOBBY
                },
                onExit = onClose
            )
        }
    }
}
