package com.example.vigil.feature.pvp

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.model.PvpOpponent
import com.example.vigil.pose.Exercise
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.VCard
import kotlinx.coroutines.delay

/**
 * Màn hình chờ ghép trận PvP trực tuyến với hiệu ứng radar và gợi ý đổi chế độ khớp đối thủ.
 * Tầng: Screen / UI Component (feature/pvp).
 * Gọi PvpViewModel.joinPvpQueue định kỳ để tìm đối thủ trực tuyến.
 */
@Composable
internal fun PvpMatchmakingWaitingView(
    vm: PvpViewModel,
    selectedExercise: Exercise,
    selectedDurationSec: Int,
    onSwitchModeToMatch: (Exercise, Int) -> Unit,
    onMatched: (PvpOpponent, String, String, Int) -> Unit,
    onCancelQueue: () -> Unit
) {
    val session = vm.session
    var elapsedSec by remember { mutableIntStateOf(0) }
    var serverConnected by remember { mutableStateOf(true) }
    var otherWaitingHint by remember { mutableStateOf("") }

    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )

    // Liên tục phát tín hiệu (Heartbeat) lên hàng đợi trực tuyến mỗi 900ms.
    // Chỉ ghép cặp khi có 1 tài khoản người chơi khác ĐANG ONLINE chọn CÙNG BÀI TẬP & CÙNG THỜI GIAN!
    LaunchedEffect(selectedExercise, selectedDurationSec) {
        var isFirstRequest = true
        while (true) {
            val res = vm.joinPvpQueue(
                exercise = selectedExercise.name,
                durationSec = selectedDurationSec,
                resetQueue = isFirstRequest
            )
            isFirstRequest = false
            serverConnected = res.serverOnline
            otherWaitingHint = res.waitingHint

            if (res.matched && res.opponentName.isNotBlank()) {
                onMatched(
                    PvpOpponent(
                        id = 999,
                        username = res.opponentName,
                        avatar = res.opponentAvatar,
                        level = res.opponentLevel,
                        attackDamage = res.opponentDamage,
                        isRealUser = true
                    ),
                    res.roomId,
                    res.roomExercise,
                    res.roomDurationSec
                )
                break
            }

            delay(900L)
            elapsedSec += 1
        }
    }

    val mm = elapsedSec / 60
    val ss = elapsedSec % 60
    val timeFormatted = String.format(java.util.Locale.US, "%02d:%02d", mm, ss)

    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D0B1E), Color(0xFF1A1438), Color(0xFF0D0B1E))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Header
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(8.dp))
            Chip("📹 PHÒNG CHỜ SOLO TRỰC TUYẾN", C.Blue)
            Spacer(Modifier.height(10.dp))
            Text(
                "ĐANG CHỜ ĐỐI THỦ...",
                color = Color.White,
                fontWeight = FontWeight.Black,
                fontSize = 24.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Bài tập: ${selectedExercise.label} · Thời gian: ${selectedDurationSec} giây",
                color = C.Yellow,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Radar Animation + Avatar người chơi đang tìm trận
        Box(
            Modifier
                .fillMaxWidth(0.62f)
                .widthIn(max = 230.dp)
                .aspectRatio(1f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = (size.minDimension / 2f) * pulseScale.coerceAtMost(1.22f)
                drawCircle(
                    color = Color(0xFF38BDF8).copy(alpha = (1.38f - pulseScale).coerceIn(0.05f, 0.45f)),
                    radius = radius,
                    style = Stroke(width = 4.dp.toPx())
                )
                drawCircle(
                    color = Color(0xFFF97316).copy(alpha = 0.25f),
                    radius = size.minDimension * 0.36f,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E293B))
                        .border(3.dp, C.Blue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(session.avatar, fontSize = 44.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "⏱️ $timeFormatted",
                    color = C.Yellow,
                    fontWeight = FontWeight.Black,
                    fontSize = 23.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (serverConnected) "🟢 Đang tìm đối thủ chọn cùng ${selectedExercise.label} · ${selectedDurationSec}s..."
                    else "🔄 Đang kết nối tới máy chủ Ghép Trận...",
                    color = if (serverConnected) C.Green else C.Orange,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Thông báo trạng thái ghép trận & gợi ý nếu có người chơi khác đang chờ ở bài tập/thời gian khác
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (otherWaitingHint.isNotBlank()) {
                val suggestedEx = Exercise.entries.firstOrNull {
                    otherWaitingHint.contains(it.name, ignoreCase = true)
                }
                val suggestedDur = listOf(15, 30, 60, 90).firstOrNull {
                    otherWaitingHint.contains("${it}s")
                }

                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF3B1D38))
                        .border(1.5.dp, C.Yellow, RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "⚠️ PHÁT HIỆN NGƯỜI CHƠI KHÁC ĐANG CHỜ LỆCH CHẾ ĐỘ!",
                            color = C.Yellow,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            otherWaitingHint,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (suggestedEx != null && suggestedDur != null) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(C.Orange)
                                    .clickable { onSwitchModeToMatch(suggestedEx, suggestedDur) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    "⚡ Đổi sang ${suggestedEx.label} · ${suggestedDur}s để ghép ngay",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            VCard {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1E293B))
                            .border(1.dp, C.Blue, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("📡", fontSize = 18.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "ĐỒNG BỘ CÙNG BÀI TẬP & CÙNG THỜI GIAN 100%",
                            color = C.Yellow,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Hệ thống chỉ ghép trận khi cả 2 tài khoản cùng chọn ${selectedExercise.label} và thời gian ${selectedDurationSec} giây.",
                            color = C.Muted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Nút Hủy Tìm Trận
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFEF4444).copy(alpha = 0.18f))
                    .border(1.5.dp, Color(0xFFEF4444), RoundedCornerShape(16.dp))
                    .clickable { onCancelQueue() }
                    .padding(vertical = 15.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "✕ HỦY CHỜ GHÉP TRẬN",
                    color = Color(0xFFFCA5A5),
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp
                )
            }
        }
    }
}
