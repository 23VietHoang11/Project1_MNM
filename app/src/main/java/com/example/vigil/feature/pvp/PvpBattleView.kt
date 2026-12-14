package com.example.vigil.feature.pvp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.vigil.pose.Exercise
import com.example.vigil.pose.RepCounter
import com.example.vigil.ui.C
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/**
 * Màn hình thi đấu Video Call 1v1 kiểu Messenger (khung hình đối phương + PiP bản thân + thanh tỉ số).
 * Tầng: Screen / UI Component (feature/pvp).
 * Gọi PvpViewModel để đồng bộ điểm và ảnh JPEG qua HTTP ~85 ms với server, hoặc qua ntfy.sh khi không có server; không gọi trực tiếp ApiClient.
 */
@Composable
internal fun PvpMessengerVideoBattleView(
    vm: PvpViewModel,
    roomId: String,
    exercise: Exercise,
    durationSec: Int,
    p1Name: String,
    p1Avatar: String,
    p2Name: String,
    p2Avatar: String,
    p2Level: Int,
    p1Reps: Int,
    p1Score: Int,
    p2Reps: Int,
    p2Score: Int,
    p2Angle: Int,
    p2Hint: String,
    onP1RepFromAiCamera: () -> Unit,
    onRemoteOpponentSync: (Int, Int, Int, String) -> Unit,
    onFinishCall: () -> Unit,
    onForfeitMatch: (String) -> Unit
) {
    val ctx = LocalContext.current
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        cameraGranted = it
    }
    LaunchedEffect(Unit) {
        if (!cameraGranted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var remainingSec by remember(durationSec) { mutableIntStateOf(durationSec) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var actuallyMirrored by remember { mutableStateOf(true) }
    var autoFlippedOnce by remember { mutableStateOf(false) }
    var swapPipView by remember { mutableStateOf(false) }
    var matchEnded by remember { mutableStateOf(false) }

    val counter = remember(exercise) { RepCounter(exercise) }
    var myPoseFrame by remember { mutableStateOf<PvpPoseFrame?>(null) }
    var mySelfBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var myLatestFrameBase64 by remember { mutableStateOf<String?>(null) }
    var myFrameSeq by remember { mutableIntStateOf(0) }
    var p2FrameBase64 by remember(roomId) { mutableStateOf<String?>(null) }
    var scorePopup by remember { mutableStateOf<String?>(null) }

    // Luôn lấy giá trị Điểm & Rep mới nhất trong các vòng lặp Coroutine
    val latestP1Reps by rememberUpdatedState(p1Reps)
    val latestP1Score by rememberUpdatedState(p1Score)
    val latestOnP1Rep by rememberUpdatedState(onP1RepFromAiCamera)
    val latestOnRemoteSync by rememberUpdatedState(onRemoteOpponentSync)
    val latestOnFinishCall by rememberUpdatedState(onFinishCall)
    val latestOnForfeitMatch by rememberUpdatedState(onForfeitMatch)

    fun triggerSelfForfeit() {
        matchEnded = true
        if (remainingSec <= 0) {
            latestOnFinishCall()
            return
        }
        val finalReps = latestP1Reps
        val finalScore = latestP1Score
        vm.forfeitPvpRoom(roomId, finalReps, finalScore)
        latestOnForfeitMatch(p1Name)
    }

    // Nhận diện rep hoàn toàn tự động từ Camera AI Pose của bản thân
    LaunchedEffect(counter) {
        counter.onRepCompleted = {
            if (!matchEnded) {
                latestOnP1Rep()
                scorePopup = "⚡ $p1Name +1 REP!"
            }
        }
    }

    LaunchedEffect(counter.holdSeconds) {
        if (!matchEnded && exercise == Exercise.PLANK && counter.holdSeconds > 0 && counter.holdSeconds % 2 == 0) {
            latestOnP1Rep()
            scorePopup = "⚡ $p1Name +2s PLANK!"
        }
    }

    LaunchedEffect(scorePopup) {
        if (scorePopup != null) {
            delay(700)
            scorePopup = null
        }
    }

    // Đồng hồ đếm ngược thời gian trận đấu (Tuyệt đối KHÔNG đưa matchEnded vào key của LaunchedEffect để tránh tự hủy Coroutine khi về 00:00!)
    LaunchedEffect(remainingSec) {
        if (remainingSec <= 0) {
            if (!matchEnded) {
                matchEnded = true
                var forfeitedByRemote = ""
                if (roomId.isNotBlank()) {
                    runCatching {
                        withTimeoutOrNull(750L) {
                            val finalSync = vm.syncPvpRoom(
                                roomId = roomId,
                                reps = latestP1Reps,
                                score = latestP1Score,
                                angle = counter.angleNow,
                                hint = counter.hint,
                                frameBase64 = null
                            )
                            if (finalSync.matched) {
                                latestOnRemoteSync(
                                    finalSync.opponentReps,
                                    finalSync.opponentScore,
                                    finalSync.opponentAngle,
                                    finalSync.opponentHint
                                )
                                if (!finalSync.opponentFrameBase64.isNullOrBlank()) {
                                    p2FrameBase64 = finalSync.opponentFrameBase64
                                }
                                if (finalSync.forfeitedBy.isNotBlank()) {
                                    forfeitedByRemote = finalSync.forfeitedBy
                                }
                            }
                        }
                    }
                }
                if (forfeitedByRemote.isNotBlank()) {
                    latestOnForfeitMatch(forfeitedByRemote)
                } else {
                    latestOnFinishCall()
                }
            }
            return@LaunchedEffect
        }
        delay(1000L)
        if (!matchEnded) {
            remainingSec -= 1
        }
    }

    // Đồng bộ khung hình Video Call tốc độ cao (~9-10 FPS) + Điểm số + Kiểm tra Hủy trận tức thì
    LaunchedEffect(roomId) {
        if (roomId.isBlank()) return@LaunchedEffect
        var lastUploadedSeq = -1
        while (!matchEnded && remainingSec > 0) {
            val currentSeq = myFrameSeq
            val frameToUpload = if (currentSeq != lastUploadedSeq) {
                lastUploadedSeq = currentSeq
                myLatestFrameBase64
            } else {
                null
            }

            val syncState = vm.syncPvpRoom(
                roomId = roomId,
                reps = latestP1Reps,
                score = latestP1Score,
                angle = counter.angleNow,
                hint = counter.hint,
                frameBase64 = frameToUpload
            )
            if (syncState.matched) {
                latestOnRemoteSync(
                    syncState.opponentReps,
                    syncState.opponentScore,
                    syncState.opponentAngle,
                    syncState.opponentHint
                )
                if (!syncState.opponentFrameBase64.isNullOrBlank()) {
                    p2FrameBase64 = syncState.opponentFrameBase64
                }
                if (syncState.forfeitedBy.isNotBlank() && !matchEnded) {
                    matchEnded = true
                    latestOnForfeitMatch(syncState.forfeitedBy)
                    break
                }
            }
            delay(85L)
        }
    }

    val totalScore = p1Score + p2Score
    val p1Ratio = if (totalScore == 0) 0.5f else (p1Score.toFloat() / totalScore.toFloat()).coerceIn(0.12f, 0.88f)

    Box(Modifier.fillMaxSize().background(Color(0xFF080711))) {
        // =========================================================================
        // A. KHUNG HÌNH VIDEO CHÍNH TOÀN MÀN HÌNH (MẶC ĐỊNH: HÌNH ẢNH CỦA ĐỐI PHƯƠNG)
        // =========================================================================
        if (!swapPipView) {
            OpponentLiveVideoFeed(
                opponentName = p2Name,
                opponentAvatar = p2Avatar,
                opponentLevel = p2Level,
                exercise = exercise,
                opponentAngle = p2Angle,
                opponentHint = p2Hint,
                frameBase64 = p2FrameBase64,
                isFullScreen = true,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            SelfLiveCameraFeed(
                cameraGranted = cameraGranted,
                useFrontCamera = useFrontCamera,
                isMirrored = actuallyMirrored,
                playerAvatar = p1Avatar,
                selfBitmap = mySelfBitmap,
                poseFrame = myPoseFrame,
                onCameraFacingBound = { isFront -> actuallyMirrored = isFront },
                onAutoFlipCamera = {
                    if (!autoFlippedOnce) {
                        autoFlippedOnce = true
                        useFrontCamera = !useFrontCamera
                    }
                },
                onPoseDetected = { pose, w, h ->
                    counter.update(pose)
                    myPoseFrame = PvpPoseFrame(pose, w, h)
                },
                onSelfFrameReady = { bmp, b64 ->
                    if (bmp != null) mySelfBitmap = bmp
                    myLatestFrameBase64 = b64
                    myFrameSeq += 1
                },
                isFullScreen = true,
                modifier = Modifier.fillMaxSize()
            )
        }

        // =========================================================================
        // B. THANH TRẠNG THÁI CUỘC GỌI & TỈ SỐ PHÍA TRÊN (FLOATING TOP HUD)
        // =========================================================================
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Hàng 1: Rời phòng (Hủy trận & báo kết quả ngay) - Đồng hồ đếm ngược - Live Call
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xB3141129))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                        .clickable { triggerSelfForfeit() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("← Rời phòng", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                val isUrgent = remainingSec <= 5
                Row(
                    Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(if (isUrgent) Color(0xFFDC2626) else Color(0xCC141129))
                        .border(1.5.dp, if (isUrgent) Color.White else C.Yellow, RoundedCornerShape(22.dp))
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (isUrgent) Color.White else C.Green))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = String.format(Locale.US, "00:%02d", remainingSec),
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 19.sp
                    )
                }

                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xB3141129))
                        .border(1.dp, C.Green.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("🟢 LIVE 1v1", color = C.Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Hàng 2: Thanh Tỉ Số Kéo Co Gọn Gàng (Sleek Glassmorphism Score Pill)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xCC110E24))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Bạn (Người chơi 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1E293B))
                                .border(1.5.dp, C.Blue, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(p1Avatar, fontSize = 18.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "$p1Name (Bạn)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                "$p1Score đ · $p1Reps rep",
                                color = C.Blue,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp
                            )
                        }
                    }

                    Text("⚡ VS ⚡", color = C.Yellow, fontWeight = FontWeight.Black, fontSize = 13.sp)

                    // Đối phương (Người chơi 2)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                p2Name,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                "$p2Score đ · $p2Reps rep",
                                color = C.Pink,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF3B1E2E))
                                .border(1.5.dp, C.Pink, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(p2Avatar, fontSize = 18.sp)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Thanh tiến trình kéo co (Tug of War)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF3B1E2E))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(p1Ratio)
                            .fillMaxHeight()
                            .background(Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFF38BDF8))))
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Brush.horizontalGradient(listOf(Color(0xFFFF4D6D), Color(0xFFE11D48))))
                    )
                }
            }
        }

        // =========================================================================
        // C. KHUNG HÌNH NHỎ CỦA BẢN THÂN ĐANG QUAY (FLOATING PIP WINDOW NHƯ MESSENGER)
        // =========================================================================
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 136.dp, end = 14.dp)
                .size(width = 124.dp, height = 178.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF141129))
                .border(2.dp, C.Blue, RoundedCornerShape(20.dp))
                .clickable { swapPipView = !swapPipView }
        ) {
            if (!swapPipView) {
                SelfLiveCameraFeed(
                    cameraGranted = cameraGranted,
                    useFrontCamera = useFrontCamera,
                    isMirrored = actuallyMirrored,
                    playerAvatar = p1Avatar,
                    selfBitmap = mySelfBitmap,
                    poseFrame = myPoseFrame,
                    onCameraFacingBound = { isFront -> actuallyMirrored = isFront },
                    onAutoFlipCamera = {
                        if (!autoFlippedOnce) {
                            autoFlippedOnce = true
                            useFrontCamera = !useFrontCamera
                        }
                    },
                    onPoseDetected = { pose, w, h ->
                        counter.update(pose)
                        myPoseFrame = PvpPoseFrame(pose, w, h)
                    },
                    onSelfFrameReady = { bmp, b64 ->
                        if (bmp != null) mySelfBitmap = bmp
                        myLatestFrameBase64 = b64
                        myFrameSeq += 1
                    },
                    isFullScreen = false,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                OpponentLiveVideoFeed(
                    opponentName = p2Name,
                    opponentAvatar = p2Avatar,
                    opponentLevel = p2Level,
                    exercise = exercise,
                    opponentAngle = p2Angle,
                    opponentHint = p2Hint,
                    frameBase64 = p2FrameBase64,
                    isFullScreen = false,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Nhãn tên ở góc dưới khung PiP + Nút thu phóng
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xB3000000))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (!swapPipView) "📹 Bạn ($p1Name)" else "📹 $p2Name",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text("⤢", color = C.Yellow, fontSize = 12.sp, fontWeight = FontWeight.Black)
            }
        }

        // Hiệu ứng thông báo khi AI Camera nhận diện hoàn thành Rep
        if (scorePopup != null) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xE6EA580C))
                    .border(1.5.dp, C.Yellow, RoundedCornerShape(16.dp))
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text(
                    scorePopup!!,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
            }
        }

        // =========================================================================
        // D. THANH ĐIỀU KHIỂN CUỘC GỌI PHÍA DƯỚI (MESSENGER CALL BOTTOM DOCK)
        // =========================================================================
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(Color(0xE6110E24))
                    .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(26.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Thông tin góc khớp & hướng dẫn AI của bản thân (Tự động nhận diện qua Camera)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "🤖 AI CAMERA TỰ ĐỘNG ĐẾM REP · ${exercise.label.uppercase()} (${durationSec}S)",
                            color = C.Blue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${counter.hint} · Góc khớp: ${counter.angleNow}°",
                            color = C.Text,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        "$p1Reps REP",
                        color = C.Yellow,
                        fontWeight = FontWeight.Black,
                        fontSize = 22.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Hàng nút điều khiển Video Call chuẩn Messenger (Đổi Cam, Đổi Khung, Kết Thúc)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Nút Đổi Camera Trước/Sau
                    CallControlButton(
                        icon = "🔄",
                        label = "Đổi Cam",
                        bgColor = Color(0xFF262147),
                        onClick = {
                            if (cameraGranted) {
                                useFrontCamera = !useFrontCamera
                            } else {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        }
                    )

                    // Nút Đổi Khung Hình (Hoán đổi màn hình chính <-> PiP)
                    CallControlButton(
                        icon = "🖼️",
                        label = "Đổi Khung",
                        bgColor = Color(0xFF262147),
                        onClick = { swapPipView = !swapPipView }
                    )

                    // Nút Hủy / Kết thúc trận đấu sớm -> Dừng trận trên cả 2 máy và thông báo kết quả
                    CallControlButton(
                        icon = "📞",
                        label = "Kết Thúc",
                        bgColor = Color(0xFFEF4444),
                        onClick = { triggerSelfForfeit() }
                    )
                }
            }
        }
    }
}

@Composable
private fun CallControlButton(
    icon: String,
    label: String,
    bgColor: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(bgColor)
                .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(icon, fontSize = 20.sp)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = C.Text, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
