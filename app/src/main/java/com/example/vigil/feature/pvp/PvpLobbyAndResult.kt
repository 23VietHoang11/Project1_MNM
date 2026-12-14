package com.example.vigil.feature.pvp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.model.PvpMatchRecord
import com.example.vigil.pose.Exercise
import com.example.vigil.ui.BigButton
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.VCard

/**
 * Giao diện Sảnh chờ chọn chế độ Solo PvP 1v1 và Màn hình kết quả chung cuộc sau trận.
 * Tầng: Screen / UI Components (feature/pvp).
 * Đọc lịch sử đấu và hồ sơ người chơi từ PvpViewModel / PlayerSession.
 */
@Composable
internal fun PvpModernLobbyView(
    vm: PvpViewModel,
    selectedExercise: Exercise,
    onSelectExercise: (Exercise) -> Unit,
    selectedDurationSec: Int,
    onSelectDuration: (Int) -> Unit,
    onStartMatchmaking: () -> Unit,
    onClose: () -> Unit
) {
    val session = vm.session
    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Top Navigation Bar
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(C.Card)
                    .border(1.dp, C.Border, RoundedCornerShape(12.dp))
                    .clickable { onClose() }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("← Quay lại", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Column(
                Modifier.weight(1f).padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "📹 ĐẤU TRƯỜNG VIDEO 1v1",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    "Ghép trận 2 tài khoản Online · Call trực tiếp",
                    color = C.Muted,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
            }

            Chip("🏆 ${vm.pvpHistory.size}", C.Yellow)
        }

        Spacer(Modifier.height(16.dp))

        // ======================== HERO BANNER: HỒ SƠ CHIẾN BINH & TRẠNG THÁI TRỰC TUYẾN ========================
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF1E1B4B), Color(0xFF311042), Color(0xFF0F172A))
                    )
                )
                .border(1.5.dp, Color(0xFF6366F1).copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1E293B))
                                .border(2.dp, C.Blue, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(session.avatar, fontSize = 30.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(C.Green))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "TÀI KHOẢN ĐANG ONLINE",
                                    color = C.Green,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.sp
                                )
                            }
                            Text(
                                session.name,
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Cấp ${session.level} · ⚡ ${session.combatPower} Lực Chiến",
                                color = C.Muted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Badge chế độ Video Call AI
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0F172A).copy(alpha = 0.8f))
                            .border(1.dp, C.Blue.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("📹", fontSize = 20.sp)
                        Text(
                            "AI CALL",
                            color = C.Blue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    "Khi 2 tài khoản đang trực tuyến cùng bấm 'Tìm Đối Thủ Ghép Trận', hệ thống sẽ tự động kết nối vào phòng Video Call 1v1. Điểm số và số Rep được chấm hoàn toàn tự động bằng Camera AI Pose.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ======================== CHỌN BÀI TẬP & THỜI GIAN THI ĐẤU ========================
        VCard {
            Text(
                "1. CHỌN BÀI TẬP THI ĐẤU",
                color = C.Yellow,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(10.dp))

            val mainExercises = listOf(Exercise.PUSHUP, Exercise.SQUAT, Exercise.SITUP, Exercise.PLANK)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                mainExercises.forEach { ex ->
                    val sel = selectedExercise == ex
                    val icon = when (ex) {
                        Exercise.PUSHUP -> "💪"
                        Exercise.SQUAT -> "🦵"
                        Exercise.SITUP -> "🔥"
                        Exercise.PLANK -> "🧘"
                        else -> "🏋️"
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) Color(0xFF31255A) else Color(0xFF141129))
                            .border(
                                if (sel) 2.dp else 1.dp,
                                if (sel) C.Orange else C.Border,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelectExercise(ex) }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(icon, fontSize = 22.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            ex.label,
                            color = if (sel) C.Yellow else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                "2. THỜI GIAN SOLO TÍNH ĐIỂM",
                color = C.Yellow,
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))

            val durations = listOf(
                15 to "15 Giây",
                30 to "30 Giây",
                60 to "60 Giây",
                90 to "90 Giây"
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                durations.forEach { (sec, label) ->
                    val sel = selectedDurationSec == sec
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (sel) C.Orange else Color(0xFF141129))
                            .border(1.dp, if (sel) C.Yellow else C.Border, RoundedCornerShape(12.dp))
                            .clickable { onSelectDuration(sec) }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            color = if (sel) Color.White else C.Text,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // NÚT TÌM TRẬN (CHỈ GHÉP KHI 2 TÀI KHOẢN ĐANG ONLINE CÙNG BẤM GHÉP TRẬN)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFFEA580C), Color(0xFFDB2777), Color(0xFF7C3AED))
                    )
                )
                .border(1.5.dp, C.Yellow, RoundedCornerShape(18.dp))
                .clickable { onStartMatchmaking() }
                .padding(vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔍", fontSize = 22.sp)
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "TÌM ĐỐI THỦ GHÉP TRẬN (${selectedDurationSec}s)",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp
                    )
                    Text(
                        "Ghép 2 tài khoản đang Online cùng bấm Tìm Trận · AI tự đếm Rep",
                        color = C.Yellow,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // ======================== LỊCH SỬ ĐẤU PVP ========================
        if (vm.pvpHistory.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text(
                "📜 LỊCH SỬ TRẬN ĐẤU SOLO",
                color = C.Muted,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(8.dp))

            vm.pvpHistory.take(6).forEach { match ->
                val isWin = match.winnerName.equals(session.name, ignoreCase = true)
                val isDraw = match.winnerName.equals("HÒA", ignoreCase = true)
                val badgeColor = when {
                    isDraw -> C.Blue
                    isWin -> C.Green
                    else -> C.Pink
                }
                val badgeText = when {
                    isDraw -> "🤝 HÒA"
                    isWin -> "🏆 THẮNG"
                    else -> "💀 THUA"
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(C.Card)
                        .border(1.dp, C.Border, RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeColor.copy(alpha = 0.18f))
                            .border(1.dp, badgeColor, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(badgeText, color = badgeColor, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${match.player1Name} (${match.p1Score}đ) vs ${match.player2Name} (${match.p2Score}đ)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            "${match.exercise} · ${match.durationSec}s · Rep: ${match.p1Reps} - ${match.p2Reps}",
                            color = C.Muted,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        "+${match.goldReward}🪙",
                        color = C.Yellow,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(30.dp))
    }
}

@Composable
internal fun PvpModernResultView(
    p1Name: String,
    p1Avatar: String,
    p2Name: String,
    p2Avatar: String,
    exercise: Exercise,
    durationSec: Int,
    p1Reps: Int,
    p1Score: Int,
    p2Reps: Int,
    p2Score: Int,
    forfeitedBy: String,
    record: PvpMatchRecord?,
    onRematchQueue: () -> Unit,
    onBackToLobby: () -> Unit,
    onExit: () -> Unit
) {
    val hasForfeit = forfeitedBy.isNotBlank()
    val p1Forfeited = hasForfeit && forfeitedBy.equals(p1Name, ignoreCase = true)
    val p2Forfeited = hasForfeit && !p1Forfeited

    val isP1Win = when {
        p1Forfeited -> false
        p2Forfeited -> true
        else -> p1Score > p2Score
    }
    val isDraw = !hasForfeit && (p1Score == p2Score)
    val isP2Win = !isP1Win && !isDraw

    val bannerTitle = when {
        p2Forfeited -> "🏆 CHIẾN THẮNG! ($p2Name ĐÃ HỦY TRẬN)"
        p1Forfeited -> "🏳️ BẠN ĐÃ HỦY TRẬN · $p2Name THẮNG!"
        isDraw -> "🤝 KẾT QUẢ HÒA KỊCH TÍNH!"
        isP1Win -> "🏆 CHIẾN THẮNG ÁP ĐẢO!"
        else -> "💪 $p2Name CHIẾN THẮNG!"
    }
    val bannerColor = when {
        isDraw -> C.Blue
        isP1Win -> C.Yellow
        else -> C.Pink
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(10.dp))
        Chip("📹 KẾT THÚC CUỘC GỌI SOLO 1v1", C.Blue)
        Spacer(Modifier.height(10.dp))
        Text(
            bannerTitle,
            color = bannerColor,
            fontWeight = FontWeight.Black,
            fontSize = 22.sp,
            textAlign = TextAlign.Center
        )
        Text(
            "Bài tập: ${exercise.label} · Thời gian thi đấu: ${durationSec} giây",
            color = C.Muted,
            fontSize = 13.sp
        )

        if (hasForfeit) {
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF3B1A26))
                    .border(1.dp, C.Pink, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (p2Forfeited) "⚠️ Đối thủ $forfeitedBy đã rời/hủy trận đấu giữa chừng. Trận đấu dừng ngay lập tức và phần thắng thuộc về bạn!"
                    else "⚠️ Bạn đã rời/hủy trận đấu giữa chừng. Trận đấu đã dừng trên cả 2 thiết bị.",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Thẻ Người chơi 1
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isP1Win) Color(0xFF231F4F) else C.Card)
                    .border(
                        width = if (isP1Win) 2.5.dp else 1.dp,
                        color = if (isP1Win) C.Yellow else C.Border,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isP1Win) {
                    Text("👑 MVP", color = C.Yellow, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                } else if (p1Forfeited) {
                    Text("🏳️ ĐÃ HỦY", color = C.Pink, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                }
                Text(p1Avatar, fontSize = 42.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    p1Name,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "$p1Score",
                    color = C.Blue,
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text("ĐIỂM SỐ", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("$p1Reps Rep", color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }

            // Thẻ Người chơi 2
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isP2Win) Color(0xFF3A1A35) else C.Card)
                    .border(
                        width = if (isP2Win) 2.5.dp else 1.dp,
                        color = if (isP2Win) C.Yellow else C.Border,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isP2Win) {
                    Text("👑 MVP", color = C.Yellow, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                } else if (p2Forfeited) {
                    Text("🏳️ ĐÃ HỦY", color = C.Pink, fontWeight = FontWeight.Black, fontSize = 11.sp)
                    Spacer(Modifier.height(4.dp))
                }
                Text(p2Avatar, fontSize = 42.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    p2Name,
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "$p2Score",
                    color = C.Pink,
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Text("ĐIỂM SỐ", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("$p2Reps Rep", color = C.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(16.dp))

        val goldEarned = record?.goldReward ?: 0
        val xpEarned = record?.xpReward ?: 0
        VCard {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "🎁 PHẦN THƯỞNG TRẬN SOLO",
                    color = C.Yellow,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🪙 +$goldEarned Vàng", color = C.Yellow, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Text("✨ +$xpEarned XP", color = C.Green, fontWeight = FontWeight.Black, fontSize = 18.sp)
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        BigButton("🔍 TÌM TRẬN MỚI", C.Orange, Color.White, onRematchQueue)
        Spacer(Modifier.height(10.dp))
        BigButton("⚙️ VỀ SẢNH SOLO", C.Card, C.Text, onBackToLobby)
        Spacer(Modifier.height(10.dp))
        BigButton("🏠 QUAY LẠI MÀN HÌNH ẢI", C.Card, C.Muted, onExit)
    }
}
