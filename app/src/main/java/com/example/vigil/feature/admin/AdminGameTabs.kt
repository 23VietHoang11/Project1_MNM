package com.example.vigil.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.model.CheatAlertItem
import com.example.vigil.model.ExerciseConfigItem
import com.example.vigil.model.Monster
import com.example.vigil.ui.C
import com.example.vigil.ui.StatBadge
import com.example.vigil.ui.VCard

/**
 * Nội dung 3 Tab quản trị game: Quái Vật & Boss, Cấu Hình Góc AI và Cảnh Báo Gian Lận.
 * Tầng: Screen / Tabs (feature/admin).
 * Thuần hiển thị danh sách và chuyển thao tác về AdminScreen.
 */
internal fun LazyListScope.adminMonstersTab(
    monstersList: List<Monster>,
    onQuickHpChange: (Monster, Int, String) -> Unit,
    onEditMonster: (Monster) -> Unit
) {
    item {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("QUẢN LÝ QUÁI VẬT & BOSS (${monstersList.size})", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Chỉnh HP & phần thưởng", color = C.Muted.copy(alpha = 0.7f), fontSize = 10.sp)
        }
    }

    items(monstersList) { monster ->
        VCard {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF221A3E))
                            .border(1.dp, Color(0xFF3B2F63), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(monster.avatar, fontSize = 24.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                monster.name,
                                color = C.Text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (monster.isBoss) {
                                Spacer(Modifier.width(6.dp))
                                StatBadge("BOSS", C.Pink)
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Chương ${monster.stageId} • ${monster.exercise.name}",
                            color = C.Muted,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "✨ +${monster.expReward} EXP  •  🪙 +${monster.goldReward} Vàng",
                            color = Color(0xFFFFC94D),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.15f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("❤️ MÁU (HP)", color = Color(0xFFFCA5A5), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Text("${monster.maxHp}", color = Color(0xFFFF6B6B), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF252047)))
                Spacer(Modifier.height(10.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E193C))
                            .border(1.dp, Color(0xFF382F63), RoundedCornerShape(10.dp))
                            .clickable {
                                val newHp = maxOf(100, monster.maxHp - 100)
                                onQuickHpChange(monster, newHp, "Đã giảm 100 HP cho ${monster.name} (còn $newHp HP)")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-100 HP", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E193C))
                            .border(1.dp, Color(0xFF382F63), RoundedCornerShape(10.dp))
                            .clickable {
                                val newHp = monster.maxHp + 200
                                onQuickHpChange(monster, newHp, "Đã tăng 200 HP cho ${monster.name} (lên $newHp HP)")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+200 HP", color = C.Yellow, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        Modifier
                            .weight(1.3f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(C.Orange)
                            .clickable { onEditMonster(monster) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✏️", fontSize = 12.sp)
                            Spacer(Modifier.width(4.dp))
                            Text("Sửa Chi Tiết", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.adminExercisesTab(
    exerciseConfigs: List<ExerciseConfigItem>,
    onEditExercise: (ExerciseConfigItem) -> Unit
) {
    item {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("NGƯỠNG GÓC KHỚP AI MEDIAPIPE (${exerciseConfigs.size})", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Độ chuẩn & Sát thương", color = C.Muted.copy(alpha = 0.7f), fontSize = 10.sp)
        }
    }

    items(exerciseConfigs) { ex ->
        VCard {
            Column(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(ex.name, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    StatBadge(ex.code, C.Blue)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminMetricChip(Modifier.weight(1f), "Góc duỗi chuẩn", "${ex.extendAngle}°", C.Blue)
                    AdminMetricChip(Modifier.weight(1f), "Góc gập chuẩn", "${ex.contractAngle}°", C.Pink)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdminMetricChip(Modifier.weight(1f), "Sát thương/Rep", "${ex.damageFactor}x", C.Yellow)
                    AdminMetricChip(Modifier.weight(1f), "Calo tiêu hao", "${ex.caloPerRep} kcal", C.Green)
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(C.Orange.copy(alpha = 0.15f))
                        .border(1.dp, C.Orange, RoundedCornerShape(10.dp))
                        .clickable { onEditExercise(ex) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("⚙️ Hiệu Chỉnh Góc Khớp & Calo", color = C.Orange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

internal fun LazyListScope.adminCheatsTab(
    cheatAlerts: List<CheatAlertItem>,
    onIgnoreAlert: (CheatAlertItem) -> Unit,
    onBanAlertUser: (CheatAlertItem) -> Unit
) {
    item {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("CẢNH BÁO BẤT THƯỜNG / GIAN LẬN", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text("Kiểm duyệt trực tiếp", color = C.Muted.copy(alpha = 0.7f), fontSize = 10.sp)
        }
    }

    items(cheatAlerts) { alert ->
        VCard(border = if (alert.isResolved) C.Border else Color(0xFFEF4444).copy(alpha = 0.6f)) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        Modifier.weight(1f).padding(end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (alert.isResolved) "✅ ${alert.username}" else "🚨 ${alert.username}",
                            color = if (alert.isResolved) Color(0xFF6EE7B7) else Color(0xFFFF6B6B),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(8.dp))
                        StatBadge(alert.exercise, C.Blue)
                    }
                    if (alert.isResolved) {
                        StatBadge("ĐÃ XỬ LÝ", C.Green)
                    } else {
                        StatBadge("NGUY CƠ CAO", Color(0xFFEF4444))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Hành vi: Tập ${alert.reps} reps trong vỏn vẹn ${alert.durationSeconds} giây",
                    color = C.Text,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Phân tích AI: ${alert.reason}",
                    color = C.Muted,
                    fontSize = 11.sp
                )

                if (!alert.isResolved) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF252047)))
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E193C))
                                .border(1.dp, Color(0xFF382F63), RoundedCornerShape(10.dp))
                                .clickable { onIgnoreAlert(alert) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Bỏ Qua", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Box(
                            Modifier
                                .weight(1.5f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFEF4444))
                                .clickable { onBanAlertUser(alert) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🚨 Khóa Nick Ngay", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
