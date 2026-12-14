package com.example.vigil.feature.pvp

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.vigil.model.PvpVideoStatus
import com.example.vigil.pose.Exercise
import com.example.vigil.pose.RepCounter
import com.example.vigil.ui.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Màn hình thi đấu Video Call 1v1 kiểu Messenger (khung hình đối phương + PiP bản thân + thanh tỉ số).
 * Tầng: Screen / UI Component (feature/pvp).
 * Thu thập trạng thái thời gian thực từ PvpViewModel.liveState (WebSocket/Cloud Relay), không gọi trực tiếp mạng.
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

    val liveState by vm.liveState.collectAsState()
    val videoState by vm.videoState.collectAsState()
    val isWebRtcFlowing = videoState.mediaFlowing
    val jpegFallbackEnabled = !videoState.canStopJpegFallback

    var remainingSec by remember(durationSec) { mutableIntStateOf(durationSec) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var actuallyMirrored by remember { mutableStateOf(true) }
    var autoFlippedOnce by remember { mutableStateOf(false) }
    var swapPipView by remember { mutableStateOf(false) }
    var matchEnded by remember { mutableStateOf(false) }

    val counter = remember(exercise) { RepCounter(exercise) }
    var myPoseFrame by remember { mutableStateOf<PvpPoseFrame?>(null) }
    var mySelfBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var oppImageBitmap by remember(roomId) { mutableStateOf<ImageBitmap?>(null) }
    var scorePopup by remember { mutableStateOf<String?>(null) }
    var jpegInboundFps by remember(roomId) { mutableIntStateOf(0) }
    var jpegFramesInWindow by remember(roomId) { mutableIntStateOf(0) }

    // Luôn lấy giá trị Điểm & Rep mới nhất trong các vòng lặp Coroutine
    val latestP1Reps by rememberUpdatedState(p1Reps)
    val latestP1Score by rememberUpdatedState(p1Score)
    val latestOnP1Rep by rememberUpdatedState(onP1RepFromAiCamera)
    val latestOnRemoteSync by rememberUpdatedState(onRemoteOpponentSync)
    val latestOnFinishCall by rememberUpdatedState(onFinishCall)
    val latestOnForfeitMatch by rememberUpdatedState(onForfeitMatch)

    // Mở kết nối thời gian thực (WebSocket + WebRTC) khi vào trận và đóng sạch khi rời màn hình
    DisposableEffect(roomId) {
        if (roomId.isNotBlank()) {
            vm.connectPvpRoom(roomId, p2Name)
        }
        onDispose {
            vm.closePvpRoom()
        }
    }

    // Xóa lớp phủ Bitmap cũ khi tắt dự phòng JPEG để PreviewView hiển thị mượt 30 FPS
    LaunchedEffect(jpegFallbackEnabled) {
        if (!jpegFallbackEnabled) {
            mySelfBitmap = null
        }
    }

    // Đo FPS nhận được khi đang ở chế độ dự phòng JPEG
    LaunchedEffect(roomId) {
        while (true) {
            delay(1000L)
            jpegInboundFps = jpegFramesInWindow
            jpegFramesInWindow = 0
        }
    }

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

    // Gửi trạng thái rep/điểm ngay lập tức mỗi khi thay đổi (thay thế hoàn toàn vòng lặp polling 85ms)
    LaunchedEffect(roomId) {
        if (roomId.isBlank()) return@LaunchedEffect
        snapshotFlow { Triple(latestP1Reps, latestP1Score, counter.hint) }
            .distinctUntilChanged()
            .collect { (r, s, h) ->
                if (!matchEnded) {
                    vm.sendPvpState(r, s, counter.angleNow, h)
                }
            }
    }

    // Đồng bộ điểm, số rep, góc khớp và gợi ý của đối thủ lên trạng thái cha
    LaunchedEffect(liveState.oppReps, liveState.oppScore, liveState.oppAngle, liveState.oppHint) {
        latestOnRemoteSync(
            liveState.oppReps,
            liveState.oppScore,
            liveState.oppAngle,
            liveState.oppHint
        )
    }

    // Phát hiện đối thủ bấm hủy/rời trận ngay lập tức
    LaunchedEffect(liveState.forfeitedBy) {
        if (liveState.forfeitedBy.isNotBlank() && !matchEnded) {
            matchEnded = true
            latestOnForfeitMatch(liveState.forfeitedBy)
        }
    }

    // Nếu đối thủ mất kết nối liên tục > 5 giây (và chưa kết thúc trận bình thường) thì coi như rời/hủy trận
    LaunchedEffect(liveState.peerLeft, liveState.peerFinished) {
        if (liveState.peerLeft && !liveState.peerFinished && !matchEnded && roomId.isNotBlank()) {
            delay(5000L)
            val latest = vm.liveState.value
            if (latest.peerLeft && !latest.peerFinished && !matchEnded) {
                matchEnded = true
                latestOnForfeitMatch(p2Name)
            }
        }
    }

    // Giải mã khung hình JPEG nhị phân của đối thủ trên Dispatchers.Default theo oppFrameSeq (chỉ khi WebRTC chưa có khung hình chảy)
    LaunchedEffect(liveState.oppFrameSeq) {
        if (liveState.oppFrameSeq > 0) {
            jpegFramesInWindow += 1
        }
        if (isWebRtcFlowing) return@LaunchedEffect
        val bytes = liveState.oppFrame ?: return@LaunchedEffect
        if (bytes.isEmpty()) return@LaunchedEffect
        val decoded = withContext(Dispatchers.Default) {
            runCatching {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
        if (decoded != null) {
            oppImageBitmap = decoded
        }
    }

    // Đồng hồ đếm ngược thời gian trận đấu (KHÔNG đưa matchEnded vào key để tránh hủy Coroutine khi về 00:00)
    LaunchedEffect(remainingSec) {
        if (remainingSec <= 0) {
            if (!matchEnded) {
                matchEnded = true
                if (roomId.isNotBlank()) {
                    vm.sendPvpState(latestP1Reps, latestP1Score, counter.angleNow, counter.hint)
                    val beforeReps = vm.liveState.value.oppReps
                    val beforeScore = vm.liveState.value.oppScore
                    runCatching {
                        withTimeoutOrNull(750L) {
                            vm.liveState.first { s ->
                                s.forfeitedBy.isNotBlank() ||
                                    s.oppReps > beforeReps ||
                                    s.oppScore > beforeScore
                            }
                        }
                    }
                    val finalLive = vm.liveState.value
                    latestOnRemoteSync(
                        finalLive.oppReps,
                        finalLive.oppScore,
                        finalLive.oppAngle,
                        finalLive.oppHint
                    )
                    if (finalLive.forfeitedBy.isNotBlank()) {
                        latestOnForfeitMatch(finalLive.forfeitedBy)
                        return@LaunchedEffect
                    }
                }
                latestOnFinishCall()
            }
            return@LaunchedEffect
        }
        delay(1000L)
        if (!matchEnded) {
            remainingSec -= 1
        }
    }

    val shownP2Reps = maxOf(p2Reps, liveState.oppReps)
    val shownP2Score = maxOf(p2Score, liveState.oppScore)
    val shownP2Angle = liveState.oppAngle
    val shownP2Hint = liveState.oppHint.ifBlank { p2Hint }

    val totalScore = p1Score + shownP2Score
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
                opponentAngle = shownP2Angle,
                opponentHint = shownP2Hint,
                opponentImage = oppImageBitmap,
                useWebRtcVideo = isWebRtcFlowing,
                onAttachRemoteRenderer = { vm.attachRemoteRenderer(it) },
                onDetachRemoteRenderer = { vm.detachRemoteRenderer(it) },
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
                jpegFallbackEnabled = jpegFallbackEnabled,
                onCameraFacingBound = { isFront -> actuallyMirrored = isFront },
                onAutoFlipCamera = {
                    if (!autoFlippedOnce) {
                        autoFlippedOnce = true
                        useFrontCamera = !useFrontCamera
                    }
                },
                onVideoFrame = { proxy ->
                    if (!matchEnded && roomId.isNotBlank()) {
                        vm.pushPvpCameraFrame(proxy)
                    }
                },
                onPoseDetected = { pose, w, h ->
                    counter.update(pose)
                    myPoseFrame = PvpPoseFrame(pose, w, h)
                },
                onSelfFrameReady = { bmp, jpegBytes ->
                    if (bmp != null) mySelfBitmap = bmp
                    if (!matchEnded && roomId.isNotBlank() && jpegBytes.isNotEmpty()) {
                        vm.sendPvpFrame(jpegBytes)
                    }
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
            // Hàng 1: Rời phòng (Hủy trận & báo kết quả ngay) - Đồng hồ đếm ngược - Live Call & RTT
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
                        text = String.format(java.util.Locale.US, "00:%02d", remainingSec),
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 19.sp
                    )
                }

                val rtt = liveState.rttMs
                val rttPart = if (liveState.connected && rtt >= 0) "$rtt ms" else "—"
                val isCloudRoom = roomId.startsWith("vigil_room_")
                val isCloudNegotiating = isCloudRoom &&
                    !isWebRtcFlowing &&
                    videoState.status != PvpVideoStatus.FAILED
                val fpsPart = when {
                    isWebRtcFlowing -> "${videoState.inboundFps} fps"
                    isCloudNegotiating && jpegInboundFps == 0 -> "đang kết nối…"
                    else -> "$jpegInboundFps fps"
                }
                val metricsText = "📶 $rttPart · 🎥 $fpsPart"
                val rttColor = when {
                    !liveState.connected || rtt < 0 -> C.Muted
                    rtt < 120 -> C.Green
                    rtt < 300 -> C.Yellow
                    else -> Color(0xFFEF4444)
                }
                val modeTag = when {
                    isWebRtcFlowing && videoState.status == PvpVideoStatus.CONNECTED_P2P -> "P2P"
                    isWebRtcFlowing && videoState.status == PvpVideoStatus.CONNECTED_RELAY -> "TURN"
                    else -> "JPEG"
                }
                val modeTagColor = when {
                    isWebRtcFlowing && videoState.status == PvpVideoStatus.CONNECTED_P2P -> C.Green
                    isWebRtcFlowing && videoState.status == PvpVideoStatus.CONNECTED_RELAY -> C.Yellow
                    else -> Color(0xFF94A3B8)
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xB3141129))
                        .border(1.dp, C.Green.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🟢 LIVE 1v1", color = C.Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = modeTag,
                            color = modeTagColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(modeTagColor.copy(alpha = 0.18f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(metricsText, color = rttColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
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
                                "$shownP2Score đ · $shownP2Reps rep",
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
                    jpegFallbackEnabled = jpegFallbackEnabled,
                    onCameraFacingBound = { isFront -> actuallyMirrored = isFront },
                    onAutoFlipCamera = {
                        if (!autoFlippedOnce) {
                            autoFlippedOnce = true
                            useFrontCamera = !useFrontCamera
                        }
                    },
                    onVideoFrame = { proxy ->
                        if (!matchEnded && roomId.isNotBlank()) {
                            vm.pushPvpCameraFrame(proxy)
                        }
                    },
                    onPoseDetected = { pose, w, h ->
                        counter.update(pose)
                        myPoseFrame = PvpPoseFrame(pose, w, h)
                    },
                    onSelfFrameReady = { bmp, jpegBytes ->
                        if (bmp != null) mySelfBitmap = bmp
                        if (!matchEnded && roomId.isNotBlank() && jpegBytes.isNotEmpty()) {
                            vm.sendPvpFrame(jpegBytes)
                        }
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
                    opponentAngle = shownP2Angle,
                    opponentHint = shownP2Hint,
                    opponentImage = oppImageBitmap,
                    useWebRtcVideo = isWebRtcFlowing,
                    onAttachRemoteRenderer = { vm.attachRemoteRenderer(it) },
                    onDetachRemoteRenderer = { vm.detachRemoteRenderer(it) },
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
