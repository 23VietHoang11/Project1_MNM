package com.example.vigil.feature.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import com.example.vigil.ui.BigButton
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.SectionLabel
import com.example.vigil.ui.VCard

/**
 * Màn hình Phiêu Lưu (Bản Đồ Thế Giới) hiển thị các chương và ải quái vật/Boss theo tiến độ.
 * Tầng: Screen (feature/workout).
 * Đọc chặng hiện tại từ PlayerSession thông qua WorkoutViewModel và điều hướng sang WorkoutScreen.
 */
@Composable
fun AdventureScreen(nav: NavController, vm: WorkoutViewModel = viewModel()) {
    val session = vm.session
    var selectedChapterId by remember { mutableIntStateOf(1) }
    val chapters = AdventureData.CHAPTERS
    val currentChapter = chapters.firstOrNull { it.id == selectedChapterId } ?: chapters[0]

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // Tiêu đề
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text("CHIẾN DỊCH THÁM HIỂM", color = C.Muted, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Text("Bản Đồ Thế Giới", color = C.Text, fontSize = 32.sp, fontWeight = FontWeight.Black)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip("Chặng ${session.stage}", C.Yellow)
            }
        }

        Spacer(Modifier.height(14.dp))

        // Thanh chọn Chương / Vùng đất (Chapter Tabs)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            chapters.forEach { ch ->
                val isSelected = ch.id == selectedChapterId
                val isUnlocked = session.stage >= (ch.id - 1) * 3 + 1
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) C.Orange else C.Card)
                        .border(1.dp, if (isSelected) C.Orange else C.Border, RoundedCornerShape(14.dp))
                        .clickable { selectedChapterId = ch.id }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(ch.icon, fontSize = 20.sp)
                        Text(
                            ch.name.split(" ").take(2).joinToString(" "),
                            color = if (isSelected) Color.White else C.Muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Banner thông tin Vùng Đất đang chọn
        VCard(border = Color(0xFF3F3B66)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(currentChapter.icon, fontSize = 36.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(currentChapter.name, color = C.Text, fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Text(currentChapter.description, color = C.Muted, fontSize = 12.sp)
                }
            }
        }

        SectionLabel("Các ải quái vật (${currentChapter.monsters.size} Ải)")

        // Danh sách các Ải Quái Vật / Boss trong Chương
        currentChapter.monsters.forEach { monster ->
            val isCompleted = monster.stageId < session.stage
            val isCurrent = monster.stageId == session.stage
            val isLocked = monster.stageId > session.stage

            val borderColor = when {
                isCompleted -> C.Green
                isCurrent -> if (monster.isBoss) C.Yellow else C.Pink
                else -> C.Border
            }

            VCard(
                modifier = Modifier.padding(bottom = 12.dp),
                border = borderColor
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Avatar quái
                    Box(
                        Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isLocked) Color(0xFF141224) else Color(0xFF0F0D22))
                            .border(1.5.dp, borderColor, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLocked) {
                            Text("🔒", fontSize = 24.sp)
                        } else {
                            Text(monster.avatar, fontSize = 34.sp)
                        }
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "ẢI ${monster.stageId}: ${monster.name}",
                                color = if (isLocked) C.Muted else C.Text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (monster.isBoss) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "BOSS",
                                    color = Color.Black,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 10.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(C.Yellow)
                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }

                        Text(monster.title, color = C.Muted, fontSize = 12.sp)

                        Spacer(Modifier.height(4.dp))

                        // Thông tin bài tập và máu quái
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Chip("${monster.maxHp} HP", if (isLocked) C.Muted else C.Pink)
                            Chip(monster.exercise.label, if (isLocked) C.Muted else C.Blue)
                            Chip("★ +${monster.expReward} XP", if (isLocked) C.Muted else C.Yellow)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(monster.lore, color = C.Muted, fontSize = 12.sp)

                Spacer(Modifier.height(12.dp))

                when {
                    isCompleted -> {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("✓ ĐÃ CHINH PHỤC", color = C.Green, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(
                                "Đấu lại (Cày đồ)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF263345))
                                    .clickable {
                                        nav.navigate("workout/${monster.exercise.name}/${monster.isBoss}/${monster.stageId}")
                                    }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                    isCurrent -> {
                        BigButton(
                            if (monster.isBoss) "👑 KHIÊU CHIẾN TRÙM" else "⚔️ XUẤT KÍCH CHIẾN ĐẤU",
                            if (monster.isBoss) C.Yellow else C.Orange,
                            if (monster.isBoss) Color.Black else Color.White
                        ) {
                            nav.navigate("workout/${monster.exercise.name}/${monster.isBoss}/${monster.stageId}")
                        }
                    }
                    else -> {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF141224))
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🔒 Vượt ải trước để mở khóa", color = C.Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(90.dp))
    }
}
