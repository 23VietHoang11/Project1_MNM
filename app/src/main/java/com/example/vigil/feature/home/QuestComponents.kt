package com.example.vigil.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.model.DailyCheckInReward
import com.example.vigil.model.QuestItem
import com.example.vigil.ui.BigButton
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.ProgressBar

/**
 * Các thành phần giao diện Kinh Thư Điểm Danh & Nhiệm Vụ (WeeklyRewardItemCard, QuestItemCard, ScrollQuestDialog).
 * Tầng: Screen / UI Components (feature/home).
 * Chỉ nhận trạng thái và gọi hành động nhận thưởng thông qua HomeViewModel.
 */
@Composable
fun WeeklyRewardItemCard(
    reward: DailyCheckInReward,
    onClaim: () -> Unit
) {
    val isSpecial = reward.day == 7
    val borderColor = when {
        reward.isClaimed -> C.Green
        reward.isAvailableToday -> if (isSpecial) C.Yellow else C.Orange
        else -> C.Border
    }
    val bgColor = when {
        reward.isClaimed -> Color(0xFF14241B)
        reward.isAvailableToday -> if (isSpecial) Color(0xFF2E2412) else Color(0xFF261D15)
        else -> Color(0xFF121024)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(if (reward.isAvailableToday) 2.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when {
                                reward.isClaimed -> C.Green.copy(alpha = 0.2f)
                                reward.isAvailableToday -> C.Yellow.copy(alpha = 0.2f)
                                else -> Color(0xFF1E1A38)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when {
                            reward.isClaimed -> "✓"
                            isSpecial -> "👑"
                            reward.gems > 0 -> "💎"
                            else -> "🪙"
                        },
                        fontSize = 20.sp,
                        color = if (reward.isClaimed) C.Green else Color.Unspecified
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Ngày ${reward.day}",
                            color = C.Text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        if (isSpecial) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "ĐẶC BIỆT",
                                color = C.Yellow,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(C.Yellow.copy(alpha = 0.2f))
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (reward.gold > 0) {
                            Chip("🪙 +${reward.gold}", C.Orange)
                        }
                        if (reward.gems > 0) {
                            Chip("💎 +${reward.gems}", C.Blue)
                        }
                    }
                }
            }

            // Trạng thái / Nút nhận
            when {
                reward.isClaimed -> {
                    Text(
                        "Đã nhận",
                        color = C.Green,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(C.Green.copy(alpha = 0.15f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                reward.isAvailableToday -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSpecial) C.Yellow else C.Orange)
                            .clickable { onClaim() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Nhận ngay 🎁",
                            color = if (isSpecial) Color.Black else Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                else -> {
                    Text(
                        "Chưa mở 🔒",
                        color = C.Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1B1730))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun QuestItemCard(
    quest: QuestItem,
    onClaim: () -> Unit
) {
    val canClaim = quest.current >= quest.goal && !quest.isClaimed
    val borderColor = when {
        quest.isClaimed -> C.Green.copy(alpha = 0.5f)
        canClaim -> C.Yellow
        else -> C.Border
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF121026))
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    quest.name,
                    color = C.Text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f, fill = false)
                )

                if (quest.isClaimed) {
                    Text("✓ Đã nhận", color = C.Green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                } else if (canClaim) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(C.Yellow)
                            .clickable { onClaim() }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Nhận thưởng 🎁", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        "${quest.current}/${quest.goal}",
                        color = C.Muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (quest.quote.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    quest.quote,
                    color = C.Muted,
                    fontSize = 11.sp,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
            }

            Spacer(Modifier.height(8.dp))

            // Progress bar
            val progress = (quest.current.toFloat() / quest.goal.toFloat()).coerceIn(0f, 1f)
            ProgressBar(progress, if (canClaim) C.Yellow else C.Orange)

            Spacer(Modifier.height(10.dp))

            // Rewards
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Chip("★ +${quest.xp} XP", C.Yellow)
                Chip("🪙 +${quest.gold}", C.Orange)
                if (quest.gems > 0) {
                    Chip("💎 +${quest.gems}", C.Blue)
                }
            }
        }
    }
}

@Composable
fun ScrollQuestDialog(
    vm: HomeViewModel,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Đăng nhập tuần, 1: Ngày, 2: Tuần, 3: Tháng

    LaunchedEffect(Unit) {
        vm.load()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(24.dp))
                .background(C.Card)
                .border(2.dp, C.Yellow, RoundedCornerShape(24.dp))
                .clickable(enabled = false) {}
                .padding(18.dp)
        ) {
            // Header with scroll icon and close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    Modifier.weight(1f).padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("📜", fontSize = 28.sp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "Kinh Thư Điểm Danh & Nhiệm Vụ",
                            color = C.Text,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp
                        )
                        Text(
                            "Tích lũy rep, thu thập Vàng & Gem quý",
                            color = C.Muted,
                            fontSize = 11.sp
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF242040))
                        .clickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✕", color = C.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(14.dp))

            // Tab bar: 4 Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF100E26))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf(
                    0 to "🎁 Đăng Nhập",
                    1 to "📅 Ngày",
                    2 to "📆 Tuần",
                    3 to "🏆 Tháng"
                ).forEach { (idx, label) ->
                    val isSelected = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) C.Yellow else Color.Transparent)
                            .clickable { selectedTab = idx }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            color = if (isSelected) Color.Black else C.Muted,
                            fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Body
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        vm.weeklyCheckInRewards.forEach { rew ->
                            WeeklyRewardItemCard(
                                reward = rew,
                                onClaim = { vm.claimWeeklyCheckIn() }
                            )
                        }
                    }
                    1 -> {
                        // TAB NHIỆM VỤ NGÀY
                        val dailyQuests = vm.questsList.filter { it.category == "DAILY" }
                        if (dailyQuests.isEmpty()) {
                            Text("Chưa có nhiệm vụ ngày nào.", color = C.Muted, fontSize = 13.sp)
                        } else {
                            dailyQuests.forEach { q ->
                                QuestItemCard(quest = q, onClaim = { vm.claimQuest(q) })
                            }
                        }
                    }
                    2 -> {
                        // TAB NHIỆM VỤ TUẦN
                        val weeklyQuests = vm.questsList.filter { it.category == "WEEKLY" }
                        if (weeklyQuests.isEmpty()) {
                            Text("Chưa có nhiệm vụ tuần nào.", color = C.Muted, fontSize = 13.sp)
                        } else {
                            weeklyQuests.forEach { q ->
                                QuestItemCard(quest = q, onClaim = { vm.claimQuest(q) })
                            }
                        }
                    }
                    3 -> {
                        // TAB NHIỆM VỤ THÁNG
                        val monthlyQuests = vm.questsList.filter { it.category == "MONTHLY" }
                        if (monthlyQuests.isEmpty()) {
                            Text("Chưa có nhiệm vụ tháng nào.", color = C.Muted, fontSize = 13.sp)
                        } else {
                            monthlyQuests.forEach { q ->
                                QuestItemCard(quest = q, onClaim = { vm.claimQuest(q) })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Nút đóng hoặc nhận nhanh
            if (selectedTab == 0 && vm.canClaimCheckInToday) {
                BigButton("🎁 Nhận Thưởng Hôm Nay Ngay!", C.Yellow, Color.Black) {
                    vm.claimWeeklyCheckIn()
                }
                Spacer(Modifier.height(8.dp))
            }

            BigButton("Đóng Kinh Thư", C.Border, C.Text) {
                onDismiss()
            }
        }
    }
}
