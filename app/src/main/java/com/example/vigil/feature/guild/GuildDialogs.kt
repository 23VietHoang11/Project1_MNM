package com.example.vigil.feature.guild

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.model.FriendProfile
import com.example.vigil.pose.Exercise
import com.example.vigil.ui.BigButton
import com.example.vigil.ui.C

/**
 * Các hộp thoại thuộc tính năng Bang Hội: CreateGuildDialog, InviteGuildMemberDialog, GuildBossExerciseDialog.
 * Tầng: Screen / Dialogs (feature/guild).
 * Nhận sự kiện từ người dùng và gọi GuildViewModel.
 */
@Composable
fun CreateGuildDialog(
    vm: GuildViewModel,
    onDismiss: () -> Unit
) {
    var nameInput by remember { mutableStateOf("") }
    var sloganInput by remember { mutableStateOf("") }
    var selectedBadge by remember { mutableStateOf("🛡️") }
    val badges = listOf("🛡️", "⚔️", "🐉", "🦅", "🐺", "🦁", "🔥", "⚡", "👑", "🏰", "💎", "🌟")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .background(C.Card)
                .border(1.5.dp, C.Yellow, RoundedCornerShape(24.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("👑", fontSize = 24.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("Thành Lập Bang Hội", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "✕",
                    color = C.Muted,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(4.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            // Chọn Huy Hiệu
            Text("Chọn biểu tượng bang:", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                badges.forEach { b ->
                    val isSelected = selectedBadge == b
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) C.Yellow.copy(alpha = 0.2f) else Color(0xFF13102A))
                            .border(if (isSelected) 2.dp else 1.dp, if (isSelected) C.Yellow else C.Border, RoundedCornerShape(12.dp))
                            .clickable { selectedBadge = b },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(b, fontSize = 22.sp)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Tên Bang Hội
            Text("Tên bang hội:", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                placeholder = { Text("VD: Long Thần Hội, Hắc Báo...", color = C.Muted, fontSize = 14.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = C.Text,
                    unfocusedTextColor = C.Text,
                    focusedBorderColor = C.Yellow,
                    unfocusedBorderColor = C.Border,
                    focusedContainerColor = Color(0xFF100E26),
                    unfocusedContainerColor = Color(0xFF100E26)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))

            // Khẩu hiệu / Tuyên ngôn
            Text("Khẩu hiệu bang hội:", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = sloganInput,
                onValueChange = { sloganInput = it },
                placeholder = { Text("VD: Cùng nhau rèn luyện, chinh phục đỉnh cao!", color = C.Muted, fontSize = 14.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = C.Text,
                    unfocusedTextColor = C.Text,
                    focusedBorderColor = C.Yellow,
                    unfocusedBorderColor = C.Border,
                    focusedContainerColor = Color(0xFF100E26),
                    unfocusedContainerColor = Color(0xFF100E26)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(18.dp))

            BigButton("✨ Xác Nhận Thành Lập", C.Yellow, Color.Black) {
                if (nameInput.isNotBlank()) {
                    val success = vm.createGuild(nameInput.trim(), selectedBadge, sloganInput.trim())
                    if (success) {
                        onDismiss()
                    }
                } else {
                    vm.session.toastMessage = "Vui lòng nhập tên bang hội!"
                }
            }

            Spacer(Modifier.height(8.dp))
            BigButton("Hủy", C.Border, C.Text) { onDismiss() }
        }
    }
}

@Composable
fun InviteGuildMemberDialog(
    vm: GuildViewModel,
    friendsList: List<FriendProfile>,
    onDismiss: () -> Unit
) {
    var usernameInput by remember { mutableStateOf("") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .background(C.Card)
                .border(1.5.dp, C.Orange, RoundedCornerShape(24.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✉️", fontSize = 24.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("Mời Vào Bang Hội", color = C.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    "✕",
                    color = C.Muted,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(4.dp)
                )
            }

            Spacer(Modifier.height(14.dp))
            Text("Nhập tên hiệp sĩ bạn muốn mời gia nhập bang:", color = C.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = usernameInput,
                onValueChange = { usernameInput = it },
                placeholder = { Text("Tên người chơi (VD: DragonFit...)", color = C.Muted, fontSize = 13.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = C.Text,
                    unfocusedTextColor = C.Text,
                    focusedBorderColor = C.Orange,
                    unfocusedBorderColor = C.Border,
                    focusedContainerColor = Color(0xFF100E26),
                    unfocusedContainerColor = Color(0xFF100E26)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(14.dp))

            // Danh sách gợi ý từ hảo hữu
            if (friendsList.isNotEmpty()) {
                Text("Gợi ý từ bạn bè:", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 140.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    friendsList.forEach { f ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF221F45))
                                .clickable { usernameInput = f.username }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(f.avatar, fontSize = 18.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(f.username, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Text("Cấp ${f.level} • Chọn", color = C.Orange, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            BigButton("🚀 Gửi lời mời", C.Orange, Color.White) {
                if (usernameInput.isNotBlank()) {
                    vm.inviteToGuild(usernameInput.trim())
                }
            }

            Spacer(Modifier.height(8.dp))
            BigButton("Hủy", C.Border, C.Text) { onDismiss() }
        }
    }
}

@Composable
fun GuildBossExerciseDialog(
    onDismiss: () -> Unit,
    onSelectExercise: (Exercise) -> Unit
) {
    val exercises = listOf(
        Triple(Exercise.SQUAT, "Ngồi Xổm (Squat)", "Sát thương x1.0 · Đòn cận chiến vũ bão"),
        Triple(Exercise.PUSHUP, "Hít Đất (Push-up)", "Sát thương x1.2 · Uy lực công phá cao"),
        Triple(Exercise.SITUP, "Gập Bụng (Sit-up)", "Sát thương x1.0 · Tấn công cốt lõi"),
        Triple(Exercise.PLANK, "Plank Thể Lực", "Sát thương theo giây · Chống đỡ tuyệt đối")
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(24.dp))
                .background(C.Card)
                .border(1.5.dp, Color(0xFFDC2626), RoundedCornerShape(24.dp))
                .clickable(enabled = false) {}
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🐉", fontSize = 24.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("CHỌN BÀI TẬP SĂN BOSS", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                Text(
                    "✕",
                    color = C.Muted,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onDismiss() }.padding(4.dp)
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "Mỗi rep chuẩn qua AI Pose Detection sẽ chuyển hóa thành đòn tấn công thực tế lên HP của Boss Bang!",
                color = C.Muted,
                fontSize = 12.sp
            )

            Spacer(Modifier.height(16.dp))

            exercises.forEach { (ex, title, desc) ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF261D36))
                        .border(1.dp, Color(0xFF4C3668), RoundedCornerShape(16.dp))
                        .clickable { onSelectExercise(ex) }
                        .padding(14.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            when (ex) {
                                Exercise.SQUAT -> "🦵"
                                Exercise.PUSHUP -> "💪"
                                Exercise.SITUP -> "🔥"
                                Exercise.PLANK -> "🛡️"
                                else -> "⚡"
                            },
                            fontSize = 28.sp
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(desc, color = C.Yellow, fontSize = 11.sp)
                        }
                        Text("⚔️ Đấu", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
