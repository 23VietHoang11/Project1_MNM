package com.example.vigil.feature.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.feature.hero.HeroViewModel
import com.example.vigil.model.WorkoutReward
import com.example.vigil.ui.BigButton
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.StatBadge
import com.example.vigil.ui.color

/**
 * Hộp thoại chúc mừng và hiển thị chiến lợi phẩm rơi ra sau khi hoàn thành bài tập.
 * Tầng: Screen / Dialog (feature/workout).
 * Hỗ trợ trang bị ngay vật phẩm vừa nhặt thông qua HeroViewModel.
 */
@Composable
fun LootDropDialog(reward: WorkoutReward, heroVm: HeroViewModel, onDismiss: () -> Unit) {
    val dropped = reward.droppedItem

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(C.Card)
                .border(2.dp, if (dropped != null) dropped.rarity.color else C.Yellow, RoundedCornerShape(24.dp))
                .clickable(enabled = false) {}
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(if (dropped != null) "🎉 CHIẾN THẮNG & RỚT ĐỒ!" else "🎉 HOÀN THÀNH BÀI TẬP!", color = C.Yellow, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            Text("Bạn đã hoàn thành ${reward.score} rep kiên cường", color = C.Muted, fontSize = 13.sp)

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("★ +${reward.xpEarned} XP", C.Yellow)
                Chip("🪙 +${reward.goldEarned} Vàng", C.Orange)
                if (reward.gemsEarned > 0) {
                    Chip("💎 +${reward.gemsEarned} Gem", C.Blue)
                }
                Chip("🔥 Chuỗi: ${reward.newStreak} ngày", C.Pink)
            }

            if (reward.isBossFirstClear) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1B2A4A))
                        .border(1.dp, C.Blue, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("👑", fontSize = 16.sp)
                        Text(
                            "LẦN ĐẦU HẠ BOSS: Thưởng thêm +${reward.gemsEarned} Gem quý!",
                            color = Color(0xFF93C5FD),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            if (dropped != null) {
                Text("✨ CHIẾN LỢI PHẨM RỚT RA ✨", color = dropped.rarity.color, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.sp)
                Spacer(Modifier.height(8.dp))

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0F0D22))
                        .border(1.5.dp, dropped.rarity.color, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(dropped.icon, fontSize = 48.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(dropped.name, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(dropped.rarity.label, color = dropped.rarity.color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(dropped.description, color = C.Muted, fontSize = 12.sp)

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (dropped.bonusStr > 0) StatBadge("+${dropped.bonusStr} STR", C.Orange)
                        if (dropped.bonusEnd > 0) StatBadge("+${dropped.bonusEnd} END", C.Green)
                        if (dropped.bonusPre > 0) StatBadge("+${dropped.bonusPre} PRE", C.Blue)
                        if (dropped.bonusLuck > 0) StatBadge("+${dropped.bonusLuck} LUCK", C.Yellow)
                    }
                }

                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f)) {
                        BigButton("Vào kho", C.Border, C.Text) { onDismiss() }
                    }
                    Box(Modifier.weight(1.2f)) {
                        BigButton("Trang bị ngay", C.Orange, Color.White) {
                            val inv = heroVm.session.inventory.firstOrNull { it.item.id == dropped.id }
                            if (inv != null) heroVm.equipItem(inv)
                            onDismiss()
                        }
                    }
                }
            } else {
                Text(
                    "Lần này chưa rớt vật phẩm. Hãy tăng chỉ số Vận May hoặc đánh Boss ở chế độ Phiêu lưu để có tỷ lệ rớt lên đến 95%!",
                    color = C.Muted,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(18.dp))
                BigButton("Tuyệt vời", C.Orange) { onDismiss() }
            }
        }
    }
}
