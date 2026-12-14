package com.example.vigil.feature.hero

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.vigil.feature.auth.AuthViewModel
import com.example.vigil.feature.shop.ShopViewModel
import com.example.vigil.feature.workout.WorkoutViewModel
import com.example.vigil.model.InventoryItem
import com.example.vigil.model.ItemSlot
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.ProgressBar
import com.example.vigil.ui.SectionLabel
import com.example.vigil.ui.VCard
import com.example.vigil.ui.adaptive.AdaptiveGrid
import com.example.vigil.ui.color
import java.time.DayOfWeek
import java.util.Locale

/**
 * Màn hình Anh Hùng (Đồ Giám): hồ sơ nhân vật, lịch sử tập luyện, chỉ số chiến đấu, trang bị và túi đồ.
 * Tầng: Screen (feature/hero).
 * Phối hợp HeroViewModel, WorkoutViewModel, ShopViewModel và AuthViewModel để hiển thị và thao tác.
 */
@Composable
fun HeroScreen(
    nav: NavController,
    vm: HeroViewModel = viewModel(),
    workoutVm: WorkoutViewModel = viewModel(),
    shopVm: ShopViewModel = viewModel(),
    authVm: AuthViewModel = viewModel()
) {
    val session = vm.session
    var selectedSlotToEquip by remember { mutableStateOf<ItemSlot?>(null) }
    var inspectingItem by remember { mutableStateOf<InventoryItem?>(null) }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var sortBy by remember { mutableStateOf("RARITY") }
    var selectedExerciseFilter by remember { mutableStateOf("ALL") }
    var isHistoryExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.load()
        workoutVm.load()
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp)) {
            Text("Đồ Giám của bạn", color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 12.dp))
            VCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(80.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF2B2A66)), contentAlignment = Alignment.Center) {
                        if (session.avatar == "🦊" || session.name.equals("Hachimi", ignoreCase = true)) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(id = com.example.vigil.R.drawable.app_avatar),
                                contentDescription = "Avatar",
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(session.avatar.ifEmpty { "🧑‍🎤" }, fontSize = 44.sp)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            session.name,
                            color = C.Text,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text("${session.totalReps} rep tích lũy", color = C.Muted)
                        Chip("◎ ${session.title}", C.Purple)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF2E1C28))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable { authVm.logout() }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text("Đăng xuất", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("CẤP ${session.level} → ${session.level + 1}", color = C.Muted, fontSize = 13.sp)
                    Text("${session.xp} / ${session.xpNeeded} XP", color = C.Muted, fontSize = 13.sp)
                }
                Spacer(Modifier.height(6.dp)); ProgressBar(session.xp / session.xpNeeded.toFloat(), C.Yellow)
            }

            // Bảng Quản Trị Hệ Thống (Hiển thị cho Hachimi hoặc tài khoản được cấp quyền Admin)
            if (session.isAdmin) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF8B5CF6).copy(alpha = 0.25f), Color(0xFFFF5A7A).copy(alpha = 0.25f))))
                        .border(1.dp, C.Orange, RoundedCornerShape(16.dp))
                        .clickable { nav.navigate("admin") }
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("👑", fontSize = 28.sp)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("Bảng Quản Trị Hệ Thống (Admin)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("Quản trị viên [${session.name}] • Quản lý người chơi & AI", color = C.Muted, fontSize = 11.sp)
                            }
                        }
                        Text("Vào →", color = C.Orange, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }

            // ====================== LỊCH SỬ RÈN LUYỆN & THỐNG KÊ CHI TIẾT ======================
            SectionLabel("Lịch sử rèn luyện chi tiết")

            // 1. Lưới thống kê tổng hợp (KPI Summary Grid)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Tổng buổi tập
                VCard(Modifier.weight(1f).padding(0.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("🏋️", fontSize = 20.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("${workoutVm.workoutStats.totalWorkouts}", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Buổi tập", color = C.Muted, fontSize = 11.sp)
                    }
                }
                // Calo tiêu hao
                VCard(Modifier.weight(1f).padding(0.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("🔥", fontSize = 20.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("~${workoutVm.workoutStats.totalCalories}", color = C.Orange, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Kcal", color = C.Muted, fontSize = 11.sp)
                    }
                }
                // Tổng XP
                VCard(Modifier.weight(1f).padding(0.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("🌟", fontSize = 20.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("+${workoutVm.workoutStats.totalXp}", color = C.Yellow, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("XP nhận", color = C.Muted, fontSize = 11.sp)
                    }
                }
                // Đồ rớt
                VCard(Modifier.weight(1f).padding(0.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Text("🎁", fontSize = 20.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("${workoutVm.workoutStats.itemsDroppedCount}", color = C.Purple, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Đồ nhặt", color = C.Muted, fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 2. Biểu đồ tuần
            VCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("TỔNG REP TUẦN NÀY", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text(
                            "${workoutVm.weekRepsCount} rep",
                            color = C.Text,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Chip("🔥 Streak ${session.streak} ngày", C.Orange)
                }
                Spacer(Modifier.height(12.dp))
                val days = workoutVm.last7DaysData
                val max = (days.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                    days.forEach { (d, r) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (r > 0) "$r" else "", color = C.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(2.dp))
                            Box(Modifier.width(26.dp).height((4 + 50 * r / max.toFloat()).dp).clip(RoundedCornerShape(4.dp)).background(if (r > 0) C.Orange else C.Border))
                            Spacer(Modifier.height(4.dp))
                            Text(
                                when (d.dayOfWeek) {
                                    DayOfWeek.MONDAY -> "T2"; DayOfWeek.TUESDAY -> "T3"; DayOfWeek.WEDNESDAY -> "T4"
                                    DayOfWeek.THURSDAY -> "T5"; DayOfWeek.FRIDAY -> "T6"; DayOfWeek.SATURDAY -> "T7"; else -> "CN"
                                },
                                color = C.Muted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 3. Nhật ký chi tiết các buổi tập (Detailed Training Logs)
            VCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("NHẬT KÝ CHI TIẾT TỪNG BUỔI", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("${workoutVm.workoutHistory.size} buổi", color = C.Yellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(Modifier.height(10.dp))

                // Bộ lọc loại bài tập
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "Tất cả",
                        "SQUAT" to "🏋️ Squat",
                        "PUSHUP" to "💪 Push-up",
                        "PLANK" to "🧘 Plank",
                        "JUMPING_JACKS" to "🤸 Bật nhảy"
                    ).forEach { (k, label) ->
                        val isSel = selectedExerciseFilter == k
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) C.Orange else Color(0xFF16142B))
                                .border(1.dp, if (isSel) C.Orange else C.Border, RoundedCornerShape(8.dp))
                                .clickable { selectedExerciseFilter = k }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(label, color = if (isSel) Color.White else C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                val filteredHistory = if (selectedExerciseFilter == "ALL") {
                    workoutVm.workoutHistory
                } else {
                    workoutVm.workoutHistory.filter { it.exercise.equals(selectedExerciseFilter, ignoreCase = true) }
                }

                if (filteredHistory.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🧘", fontSize = 32.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("Chưa có buổi tập nào phù hợp", color = C.Muted, fontSize = 13.sp)
                    }
                } else {
                    val displayList = if (isHistoryExpanded) filteredHistory else filteredHistory.take(4)

                    displayList.forEach { log ->
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF131126))
                                .border(1.dp, Color(0xFF262348), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Column {
                                // Dòng tiêu đề buổi tập
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(Modifier.weight(1f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        val (icon, name) = when (log.exercise.uppercase()) {
                                            "SQUAT" -> "🏋️" to "Squat (Gánh đùi)"
                                            "PUSHUP" -> "💪" to "Push-up (Chống đẩy)"
                                            "PLANK" -> "🧘" to "Plank (Siết cơ lõi)"
                                            "JUMPING_JACKS" -> "🤸" to "Jumping Jacks"
                                            else -> "⚡" to log.exercise
                                        }
                                        Text(icon, fontSize = 20.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            name,
                                            color = C.Text,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text("📅 ${log.createdAt}", color = C.Muted, fontSize = 11.sp)
                                }

                                Spacer(Modifier.height(8.dp))

                                // Chỉ số rep, điểm chuẩn tư thế, calo
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val repText = if (log.exercise.equals("PLANK", ignoreCase = true)) {
                                        "${log.holdSeconds}s giữ"
                                    } else {
                                        "${log.reps} rep"
                                    }
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(C.Orange.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(repText, color = C.Orange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    val scoreGrade = when {
                                        log.score >= 90 -> "Xuất sắc 🌟"
                                        log.score >= 75 -> "Rất tốt ✨"
                                        else -> "Đạt chuẩn 👍"
                                    }
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(C.Green.copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("${log.score}/100 • $scoreGrade", color = C.Green, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF281C38))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("🔥 ~${log.caloriesBurned} kcal", color = Color(0xFFF472B6), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Spacer(Modifier.height(8.dp))

                                // Phần thưởng nhận được
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("+${log.xpEarned} XP", color = C.Yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Text("+${log.goldEarned} 🪙 Vàng", color = C.Orange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    if (log.droppedItem != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(log.droppedItem.rarity.color.copy(alpha = 0.15f))
                                                .border(1.dp, log.droppedItem.rarity.color, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(log.droppedItem.icon, fontSize = 12.sp)
                                            Spacer(Modifier.width(4.dp))
                                            Text(log.droppedItem.name, color = log.droppedItem.rarity.color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredHistory.size > 4) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E1A38))
                                .clickable { isHistoryExpanded = !isHistoryExpanded }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (isHistoryExpanded) "▲ Thu gọn lịch sử" else "▼ Xem thêm ${filteredHistory.size - 4} buổi tập",
                                color = C.Orange,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            SectionLabel("Chỉ số chiến đấu")
            VCard {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text("⚔️ Sát Thương Mỗi Rep", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Tỉ lệ bạo kích: ${(session.critRate * 100).toInt()}% (x${String.format(Locale.US, "%.1f", session.critMultiplier)})", color = C.Muted, fontSize = 12.sp)
                    }
                    Text("${session.attackDamage} DMG", color = C.Orange, fontWeight = FontWeight.Black, fontSize = 20.sp)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(C.Border))
                Spacer(Modifier.height(12.dp))

                listOf(
                    Triple("Sức Mạnh", Pair(session.totalStr, session.bonusStr), C.Orange),
                    Triple("Sức Bền", Pair(session.totalEnd, session.bonusEnd), C.Green),
                    Triple("Chính Xác", Pair(session.totalPre, session.bonusPre), C.Blue),
                    Triple("Vận May (Tăng Rớt Đồ)", Pair(session.totalLuck, session.bonusLuck), C.Yellow)
                ).forEach { (n, v, c) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(n, color = C.Text, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${v.first}", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            if (v.second > 0) {
                                Text(" (+${v.second} đồ)", color = c, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    ProgressBar(v.first / 100f, c)
                    Spacer(Modifier.height(14.dp))
                }
            }

            // ====================== HỆ THỐNG TRANG BỊ RPG ======================
            SectionLabel("Trang bị nhân vật")
            VCard {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Cột trái: 🪖 Mũ giáp, 🥋 Giáp ngực, 🥊 Găng tay
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(ItemSlot.HELMET, ItemSlot.ARMOR, ItemSlot.GLOVES).forEach { slot ->
                            EquipmentSlotBox(
                                slot = slot,
                                equipped = session.equippedMap[slot],
                                onClick = {
                                    val eq = session.equippedMap[slot]
                                    if (eq != null) inspectingItem = eq
                                    else selectedSlotToEquip = slot
                                }
                            )
                        }
                    }

                    // Cột giữa: Bệ Tướng + Lực Chiến + Nút Thao Tác Nhanh
                    Column(
                        Modifier.weight(1f).padding(horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        listOf(Color(0xFF4A2574), Color(0xFF1E1742), Color(0xFF0F0D22))
                                    )
                                )
                                .border(2.5.dp, Brush.linearGradient(listOf(C.Orange, C.Purple, C.Yellow)), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🧑‍🎤", fontSize = 48.sp)
                        }

                        Spacer(Modifier.height(8.dp))

                        // Lực chiến (Combat Power) Badge
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.horizontalGradient(listOf(Color(0xFF3B154D), Color(0xFF6B1D8C), Color(0xFF3B154D))))
                                .border(1.dp, C.Yellow.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("⚡ LỰC CHIẾN", color = C.Yellow, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                                Text("${session.combatPower}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black)
                                Text("+${session.equipmentCombatPower} từ Đồ", color = C.Muted, fontSize = 9.sp)
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        // Thao tác nhanh: Mặc nhanh / Tháo hết
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(C.Orange)
                                    .clickable { vm.quickEquip() }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("⚡ Mặc nhanh", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF2B1425))
                                    .border(1.dp, C.Pink.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                                    .clickable { vm.unequipAll() }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("Tháo hết", color = C.Pink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Cột phải: ⚔️ Vũ khí, 🪬 Bùa chú, 👟 Giày
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(ItemSlot.WEAPON, ItemSlot.AMULET, ItemSlot.BOOTS).forEach { slot ->
                            EquipmentSlotBox(
                                slot = slot,
                                equipped = session.equippedMap[slot],
                                onClick = {
                                    val eq = session.equippedMap[slot]
                                    if (eq != null) inspectingItem = eq
                                    else selectedSlotToEquip = slot
                                }
                            )
                        }
                    }
                }
            }

            // ====================== TÚI ĐỒ RPG DẠNG LƯỚI ======================
            SectionLabel("Túi đồ của bạn (${session.inventory.size})")

            // Bộ lọc phân loại vật phẩm (Category Filter Chips)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ALL" to "Tất cả",
                    "WEAPON" to "⚔️ Vũ khí",
                    "ARMOR" to "🥋 Giáp",
                    "HELMET" to "🪖 Mũ",
                    "GLOVES" to "🥊 Găng",
                    "BOOTS" to "👟 Giày",
                    "AMULET" to "🪬 Bùa"
                ).forEach { (key, label) ->
                    val isSelected = selectedCategory == key
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) C.Orange else Color(0xFF141228))
                            .border(1.dp, if (isSelected) C.Orange else C.Border, RoundedCornerShape(10.dp))
                            .clickable { selectedCategory = key }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            label,
                            color = if (isSelected) Color.White else C.Muted,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }

            // Lọc và Sắp xếp danh sách
            val filteredInventory = remember(session.inventory, selectedCategory, sortBy) {
                val list = when (selectedCategory) {
                    "WEAPON" -> session.inventory.filter { it.item.slot == ItemSlot.WEAPON }
                    "ARMOR" -> session.inventory.filter { it.item.slot == ItemSlot.ARMOR }
                    "HELMET" -> session.inventory.filter { it.item.slot == ItemSlot.HELMET }
                    "GLOVES" -> session.inventory.filter { it.item.slot == ItemSlot.GLOVES }
                    "BOOTS" -> session.inventory.filter { it.item.slot == ItemSlot.BOOTS }
                    "AMULET" -> session.inventory.filter { it.item.slot == ItemSlot.AMULET }
                    else -> session.inventory
                }
                when (sortBy) {
                    "CP" -> list.sortedByDescending { it.item.combatPower }
                    "EQUIPPED" -> list.sortedWith(compareByDescending<InventoryItem> { it.isEquipped }.thenByDescending { it.item.combatPower })
                    else -> list.sortedWith(compareByDescending<InventoryItem> { it.item.rarity.ordinal }.thenByDescending { it.item.combatPower })
                }
            }

            // Thanh tùy chọn sắp xếp & đếm số lượng
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${filteredInventory.size} món đồ", color = C.Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "RARITY" to "⭐ Phẩm cấp",
                        "CP" to "⚡ Lực chiến",
                        "EQUIPPED" to "👑 Đang mặc"
                    ).forEach { (sortKey, sortLabel) ->
                        val isCurrent = sortBy == sortKey
                        Text(
                            sortLabel,
                            color = if (isCurrent) C.Yellow else C.Muted,
                            fontSize = 11.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isCurrent) Color(0xFF262014) else Color.Transparent)
                                .clickable { sortBy = sortKey }
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Lưới đồ (4 cột)
            if (filteredInventory.isEmpty()) {
                VCard {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("🎒", fontSize = 38.sp)
                        Spacer(Modifier.height(8.dp))
                        Text("Không có trang bị nào trong mục này", color = C.Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        Chip("🛒 Ghé Cửa Hàng Mua Đồ", C.Yellow) { nav.navigate("shop") }
                    }
                }
            } else {
                AdaptiveGrid(
                    items = filteredInventory,
                    minColumns = 4,
                    minCellWidth = 84.dp,
                    spacing = 8.dp
                ) { invItem ->
                    InventoryGridSlot(
                        invItem = invItem,
                        onClick = { inspectingItem = invItem }
                    )
                }
            }

            Spacer(Modifier.height(100.dp))
        } // End Column

        // ====================== DIALOG SO SÁNH & THAO TÁC CHI TIẾT ======================
        if (inspectingItem != null) {
            val currentInv = inspectingItem!!
            ItemInspectDialog(
                currentInv = currentInv,
                equippedSameSlot = session.equippedMap[currentInv.item.slot],
                onDismiss = { inspectingItem = null },
                onEquip = {
                    vm.equipItem(currentInv)
                    inspectingItem = null
                },
                onUnequip = {
                    vm.unequipItem(currentInv.item.slot)
                    inspectingItem = null
                },
                onSell = {
                    shopVm.sellItem(currentInv)
                    inspectingItem = null
                }
            )
        }

        // ====================== DIALOG CHỌN TRANG BỊ CHO SLOT TRỐNG ======================
        if (selectedSlotToEquip != null) {
            val targetSlot = selectedSlotToEquip!!
            val candidates = session.inventory
                .filter { it.item.slot == targetSlot }
                .sortedByDescending { it.item.combatPower }

            EquipSlotPickerDialog(
                targetSlot = targetSlot,
                candidates = candidates,
                onDismiss = { selectedSlotToEquip = null },
                onEquip = { cand ->
                    vm.equipItem(cand)
                    selectedSlotToEquip = null
                },
                onGoToShop = {
                    selectedSlotToEquip = null
                    nav.navigate("shop")
                }
            )
        }
    } // End Box
}
