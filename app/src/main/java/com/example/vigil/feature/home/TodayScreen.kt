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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.vigil.model.AdventureData
import com.example.vigil.pose.Exercise
import com.example.vigil.ui.BigButton
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.Quote
import com.example.vigil.ui.SectionLabel
import com.example.vigil.ui.VCard
import com.example.vigil.ui.adaptive.AdaptiveGrid

/**
 * Màn hình Trang Chủ (Hôm Nay): hiển thị tổng quan người chơi, ải hiện tại, Solo PvP và tập tự do.
 * Tầng: Screen (feature/home).
 * Chỉ tương tác với HomeViewModel và PlayerSession, điều hướng qua NavController.
 */
@Composable
fun TodayScreen(nav: NavController, vm: HomeViewModel = viewModel()) {
    val session = vm.session

    LaunchedEffect(Unit) {
        vm.load()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp)) {
        // Màn hình hẹp (< 360dp): đưa vàng / kim cương xuống dòng riêng để tên người chơi không bị cắt
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            val narrow = maxWidth < 360.dp
            val nameBlock: @Composable (Modifier) -> Unit = { mod ->
                Column(mod) {
                    Text("HELLO!", color = C.Muted, fontSize = 12.sp, letterSpacing = 2.sp)
                    Text(
                        session.name,
                        color = C.Text,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (narrow) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    nameBlock(Modifier.fillMaxWidth())
                    HeaderWallet(session.gold, session.gems, vm.canClaimCheckInToday) { session.showQuestScrollDialog = true }
                }
            } else {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    nameBlock(Modifier.weight(1f).padding(end = 8.dp))
                    HeaderWallet(session.gold, session.gems, vm.canClaimCheckInToday) { session.showQuestScrollDialog = true }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                "Cấp ${session.level} · ${session.title}",
                color = C.Muted,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text("${session.xp} / ${session.xpNeeded} XP", color = C.Muted, fontSize = 13.sp)
        }

        if (session.streak > 0 && session.todayReps == 0) {
            Spacer(Modifier.height(14.dp))
            VCard(border = Color(0xFF3A2430)) {
                Text("Chuỗi ${session.streak} ngày sắp đứt", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Tập hôm nay đi, không thì mất chuỗi.", color = C.Muted)
            }
        }

        // Trận tiếp theo (Liên kết thẳng tới quái vật ải hiện tại)
        val currentMonster = remember(session.stage) { AdventureData.getMonsterByStage(session.stage) }
        Spacer(Modifier.height(14.dp))
        VCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "ẢI HIỆN TẠI · CHẶNG ${session.stage}",
                    color = C.Pink,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Chip("⚡ Solo PvP 1v1", C.Orange) { nav.navigate("pvp") }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(currentMonster.avatar, fontSize = 38.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        currentMonster.name,
                        color = C.Text,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(currentMonster.title, color = C.Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Quote("“${currentMonster.lore}”")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("${currentMonster.maxHp} HP · ${currentMonster.exercise.label}", C.Text)
                Chip("🪙 +${currentMonster.goldReward}")
                Chip("★ +${currentMonster.expReward} XP")
            }
            Spacer(Modifier.height(12.dp))
            BigButton("⚔️ Khiêu chiến ngay") {
                nav.navigate("workout/${currentMonster.exercise.name}/${currentMonster.isBoss}/${currentMonster.stageId}")
            }
        }

        // ĐẤU TRƯỜNG SOLO PvP (2 NGƯỜI CHƠI ĐUA ĐIỂM TRONG KHOẢNG THỜI GIAN NHẤT ĐỊNH)
        Spacer(Modifier.height(14.dp))
        VCard(border = C.Orange, onClick = { nav.navigate("pvp") }) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "ĐẤU TRƯỜNG 1 VS 1 · ĐUA ĐIỂM THEO GIỜ",
                    color = C.Yellow,
                    fontSize = 12.sp,
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Chip("⏱️ 15s - 90s", C.Orange)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⚔️", fontSize = 36.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Solo PvP 2 Người Chơi",
                        color = C.Text,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        "2 người chơi solo tính điểm trong 1 khoảng thời gian nhất định",
                        color = C.Muted,
                        fontSize = 12.sp
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            BigButton("⚡ Vào Đấu Trường Solo Ngay", C.Orange, Color.White) {
                nav.navigate("pvp")
            }
        }

        SectionLabel("Luyện tập tự do")
        val list = listOf(
            Exercise.PUSHUP to "Tập tự do · Không thưởng", Exercise.SQUAT to "Tập tự do · Không thưởng",
            Exercise.PLANK to "Tập tự do · Không thưởng", Exercise.SITUP to "Tập tự do · Không thưởng",
        )
        AdaptiveGrid(
            items = list,
            minColumns = 2,
            minCellWidth = 170.dp,
            spacing = 10.dp,
            modifier = Modifier.padding(bottom = 10.dp)
        ) { (ex, sub) ->
            VCard(onClick = { nav.navigate("workout/${ex.name}") }) {
                Text("📷 ${ex.label}", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(sub, color = C.Muted, fontSize = 12.sp, maxLines = 2)
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}

/** Cụm vàng, kim cương và nút cuộn nhiệm vụ ở đầu màn hình Hôm nay. */
@Composable
private fun HeaderWallet(gold: Int, gems: Int, canClaimCheckIn: Boolean, onScrollClick: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip("🪙 $gold")
        Chip("◆ $gems", C.Blue)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(if (canClaimCheckIn) Color(0xFF382A10) else Color(0xFF221E36))
                .border(1.5.dp, if (canClaimCheckIn) C.Yellow else C.Border, RoundedCornerShape(12.dp))
                .clickable { onScrollClick() }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("📜", fontSize = 16.sp)
                if (canClaimCheckIn) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(C.Yellow)
                    )
                }
            }
        }
    }
}
