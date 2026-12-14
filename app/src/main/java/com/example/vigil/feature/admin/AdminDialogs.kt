package com.example.vigil.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.model.AdminUserEntry
import com.example.vigil.model.ExerciseConfigItem
import com.example.vigil.model.Item
import com.example.vigil.model.ItemSlot
import com.example.vigil.model.Monster
import com.example.vigil.model.Rarity
import com.example.vigil.ui.C

/**
 * Các hộp thoại chỉnh sửa trong Bảng Quản Trị: Cấp quyền Admin, Đổi Role, Sửa Quái vật, Sửa Góc AI và Thêm/Sửa Vật phẩm.
 * Tầng: Screen / Dialogs (feature/admin).
 * Thuần UI nhận dữ liệu đầu vào và trả kết quả qua callback về AdminScreen.
 */
@Composable
internal fun GrantAdminDialog(
    usersList: List<AdminUserEntry>,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit
) {
    var targetUsername by remember { mutableStateOf("") }
    var chosenRole by remember { mutableStateOf("Admin") }

    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color(0xFFE2E8F0),
        focusedBorderColor = C.Orange,
        unfocusedBorderColor = Color(0xFF475569),
        focusedLabelColor = C.Orange,
        unfocusedLabelColor = C.Muted,
        cursorColor = C.Orange
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color(0xFF1B1530),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("👑", fontSize = 20.sp)
                Spacer(Modifier.width(8.dp))
                Text("Cấp Quyền Admin / Phân Role", color = C.Orange, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Nhập chính xác tên tài khoản người chơi cần thăng cấp hoặc đổi vai trò:", color = C.Muted, fontSize = 12.sp)

                OutlinedTextField(
                    value = targetUsername,
                    onValueChange = { targetUsername = it },
                    label = { Text("Tên tài khoản (Username)") },
                    placeholder = { Text("Nhập nick người chơi...") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )

                // Gợi ý từ các tài khoản thực tế đang có trong CSDL (trừ Hachimi)
                val otherUsers = usersList.filter { !it.username.equals("Hachimi", ignoreCase = true) }
                if (otherUsers.isNotEmpty()) {
                    Text("Hoặc chạm chọn nhanh từ tài khoản CSDL:", color = C.Muted, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        otherUsers.take(3).forEach { u ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (targetUsername == u.username) C.Orange.copy(alpha = 0.25f) else Color(0xFF221A3E))
                                    .border(1.dp, if (targetUsername == u.username) C.Orange else Color(0xFF3B2F63), RoundedCornerShape(8.dp))
                                    .clickable { targetUsername = u.username }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(u.username, color = if (targetUsername == u.username) C.Orange else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                Text("Chọn vai trò mới:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)

                val roles = listOf(
                    Triple("Admin", "👑 ADMIN", "Quản trị viên toàn quyền hệ thống"),
                    Triple("User", "🛡️ USER", "Người chơi tập luyện bình thường"),
                    Triple("Moderator", "⚔️ MODERATOR", "Kiểm duyệt viên & Giám sát AI")
                )

                roles.forEach { (roleKey, roleLabel, roleDesc) ->
                    val isSelected = chosenRole == roleKey
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) C.Orange.copy(alpha = 0.15f) else Color(0xFF141029))
                            .border(1.dp, if (isSelected) C.Orange else Color(0xFF2E2657), RoundedCornerShape(10.dp))
                            .clickable { chosenRole = roleKey }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(roleLabel, color = if (isSelected) C.Orange else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(roleDesc, color = C.Muted, fontSize = 10.sp)
                            }
                            if (isSelected) {
                                Text("✓", color = C.Orange, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(targetUsername.trim(), chosenRole) },
                colors = ButtonDefaults.buttonColors(containerColor = C.Orange),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("XÁC NHẬN CẤP QUYỀN", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("HỦY", color = C.Muted)
            }
        }
    )
}

@Composable
internal fun EditUserRoleDialog(
    targetUser: AdminUserEntry,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var chosenRole by remember(targetUser) { mutableStateOf(targetUser.role) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color(0xFF1B1530),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(targetUser.avatar, fontSize = 22.sp)
                Spacer(Modifier.width(8.dp))
                Text("Đổi Vai Trò: ${targetUser.username}", color = C.Orange, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Chọn vai trò mới bạn muốn gán cho ${targetUser.username}:", color = C.Muted, fontSize = 12.sp)

                val roles = listOf(
                    Triple("Admin", "👑 ADMIN", "Quản trị viên toàn quyền hệ thống"),
                    Triple("User", "🛡️ USER", "Người chơi tập luyện bình thường"),
                    Triple("Moderator", "⚔️ MODERATOR", "Kiểm duyệt viên & Giám sát AI")
                )

                roles.forEach { (roleKey, roleLabel, roleDesc) ->
                    val isSelected = chosenRole.equals(roleKey, ignoreCase = true)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) C.Orange.copy(alpha = 0.15f) else Color(0xFF141029))
                            .border(1.dp, if (isSelected) C.Orange else Color(0xFF2E2657), RoundedCornerShape(10.dp))
                            .clickable { chosenRole = roleKey }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column {
                                Text(roleLabel, color = if (isSelected) C.Orange else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(roleDesc, color = C.Muted, fontSize = 10.sp)
                            }
                            if (isSelected) {
                                Text("✓", color = C.Orange, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(chosenRole) },
                colors = ButtonDefaults.buttonColors(containerColor = C.Orange),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("ÁP DỤNG VAI TRÒ", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("HỦY", color = C.Muted)
            }
        }
    )
}

@Composable
internal fun EditMonsterDialog(
    monster: Monster,
    onDismiss: () -> Unit,
    onConfirm: (Monster) -> Unit
) {
    var hpText by remember(monster) { mutableStateOf(monster.maxHp.toString()) }
    var expText by remember(monster) { mutableStateOf(monster.expReward.toString()) }
    var goldText by remember(monster) { mutableStateOf(monster.goldReward.toString()) }

    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color(0xFFE2E8F0),
        focusedBorderColor = C.Orange,
        unfocusedBorderColor = Color(0xFF475569),
        focusedLabelColor = C.Orange,
        unfocusedLabelColor = C.Muted,
        cursorColor = C.Orange
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color(0xFF1B1530),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(monster.avatar, fontSize = 20.sp)
                Spacer(Modifier.width(8.dp))
                Text("Hiệu Chỉnh: ${monster.name}", color = C.Orange, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = hpText,
                    onValueChange = { hpText = it },
                    label = { Text("Máu tối đa (HP)") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = expText,
                    onValueChange = { expText = it },
                    label = { Text("Thưởng EXP") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = goldText,
                    onValueChange = { goldText = it },
                    label = { Text("Thưởng Vàng (Gold)") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val newHp = hpText.toIntOrNull() ?: monster.maxHp
                    val newExp = expText.toIntOrNull() ?: monster.expReward
                    val newGold = goldText.toIntOrNull() ?: monster.goldReward
                    val updated = Monster(monster.stageId, monster.name, monster.title, monster.avatar, newHp, monster.exercise, monster.isBoss, newExp, newGold, monster.lore, monster.dropRarity, monster.colorHex)
                    onConfirm(updated)
                },
                colors = ButtonDefaults.buttonColors(containerColor = C.Orange),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("LƯU THÔNG SỐ", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("HỦY", color = C.Muted)
            }
        }
    )
}

@Composable
internal fun EditExerciseDialog(
    ex: ExerciseConfigItem,
    onDismiss: () -> Unit,
    onConfirm: (ExerciseConfigItem) -> Unit
) {
    var extendText by remember(ex) { mutableStateOf(ex.extendAngle.toString()) }
    var contractText by remember(ex) { mutableStateOf(ex.contractAngle.toString()) }
    var damageText by remember(ex) { mutableStateOf(ex.damageFactor.toString()) }
    var caloText by remember(ex) { mutableStateOf(ex.caloPerRep.toString()) }

    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color(0xFFE2E8F0),
        focusedBorderColor = C.Blue,
        unfocusedBorderColor = Color(0xFF475569),
        focusedLabelColor = C.Blue,
        unfocusedLabelColor = C.Muted,
        cursorColor = C.Blue
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color(0xFF1B1530),
        title = {
            Text("📐 Hiệu Chỉnh Ngưỡng: ${ex.name}", color = C.Blue, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = extendText,
                    onValueChange = { extendText = it },
                    label = { Text("Góc duỗi chuẩn (°)") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contractText,
                    onValueChange = { contractText = it },
                    label = { Text("Góc gập chuẩn (°)") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = damageText,
                    onValueChange = { damageText = it },
                    label = { Text("Hệ số sát thương/Rep") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = caloText,
                    onValueChange = { caloText = it },
                    label = { Text("Calo tiêu hao mỗi rep (kcal)") },
                    singleLine = true,
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val newExtend = extendText.toFloatOrNull() ?: ex.extendAngle
                    val newContract = contractText.toFloatOrNull() ?: ex.contractAngle
                    val newDamage = damageText.toFloatOrNull() ?: ex.damageFactor
                    val newCalo = caloText.toFloatOrNull() ?: ex.caloPerRep
                    val updated = ex.copy(extendAngle = newExtend, contractAngle = newContract, damageFactor = newDamage, caloPerRep = newCalo)
                    onConfirm(updated)
                },
                colors = ButtonDefaults.buttonColors(containerColor = C.Blue),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("LƯU CẤU HÌNH GÓC", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("HỦY", color = C.Muted)
            }
        }
    )
}

@Composable
internal fun EditShopItemDialog(
    currentItem: Item,
    isCreatingNew: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Item) -> Unit
) {
    var itemName by remember(currentItem) { mutableStateOf(currentItem.name) }
    var itemIcon by remember(currentItem) { mutableStateOf(currentItem.icon) }
    var itemSlot by remember(currentItem) { mutableStateOf(currentItem.slot) }
    var itemRarity by remember(currentItem) { mutableStateOf(currentItem.rarity) }
    var priceGoldText by remember(currentItem) { mutableStateOf(currentItem.priceGold.toString()) }
    var priceGemsText by remember(currentItem) { mutableStateOf(currentItem.priceGems.toString()) }
    var strText by remember(currentItem) { mutableStateOf(currentItem.bonusStr.toString()) }
    var endText by remember(currentItem) { mutableStateOf(currentItem.bonusEnd.toString()) }
    var preText by remember(currentItem) { mutableStateOf(currentItem.bonusPre.toString()) }
    var luckText by remember(currentItem) { mutableStateOf(currentItem.bonusLuck.toString()) }
    var descText by remember(currentItem) { mutableStateOf(currentItem.description) }

    val tfColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color(0xFFE2E8F0),
        focusedBorderColor = C.Orange,
        unfocusedBorderColor = Color(0xFF475569),
        focusedLabelColor = C.Orange,
        unfocusedLabelColor = C.Muted,
        cursorColor = C.Orange
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(18.dp),
        containerColor = Color(0xFF1B1530),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(itemIcon.ifBlank { "🛒" }, fontSize = 22.sp)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (isCreatingNew) "Thêm Vật Phẩm Cửa Hàng" else "Sửa Vật Phẩm: ${currentItem.name}",
                    color = C.Orange,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = itemName,
                        onValueChange = { itemName = it },
                        label = { Text("Tên vật phẩm") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.weight(1.6f)
                    )
                    OutlinedTextField(
                        value = itemIcon,
                        onValueChange = { itemIcon = it },
                        label = { Text("Icon") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                // Chọn nhanh loại trang bị (ItemSlot)
                Text("Loại trang bị (Slot):", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ItemSlot.entries.toList()) { slot ->
                        val sel = itemSlot == slot
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) C.Orange else Color(0xFF141029))
                                .border(1.dp, if (sel) C.Orange else Color(0xFF2E2657), RoundedCornerShape(8.dp))
                                .clickable {
                                    itemSlot = slot
                                    if (isCreatingNew) {
                                        itemIcon = slot.icon
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text("${slot.icon} ${slot.label}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Chọn nhanh Phẩm cấp (Rarity)
                Text("Phẩm cấp (Rarity):", color = C.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(Rarity.entries.toList()) { rar ->
                        val sel = itemRarity == rar
                        val rColor = Color(rar.colorHex)
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) rColor.copy(alpha = 0.28f) else Color(0xFF141029))
                                .border(1.5.dp, if (sel) rColor else Color(0xFF2E2657), RoundedCornerShape(8.dp))
                                .clickable { itemRarity = rar }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(rar.label, color = if (sel) rColor else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Giá Vàng & Giá Kim Cương
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceGoldText,
                        onValueChange = { priceGoldText = it },
                        label = { Text("Giá Vàng (🪙)") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priceGemsText,
                        onValueChange = { priceGemsText = it },
                        label = { Text("Giá Ngọc (💎)") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 4 Chỉ số cộng thêm (STR, END, PRE, LUCK)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = strText,
                        onValueChange = { strText = it },
                        label = { Text("💪 +STR") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { endText = it },
                        label = { Text("🛡️ +END") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = preText,
                        onValueChange = { preText = it },
                        label = { Text("🎯 +PRE") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = luckText,
                        onValueChange = { luckText = it },
                        label = { Text("🍀 +LUCK") },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = descText,
                    onValueChange = { descText = it },
                    label = { Text("Mô tả vật phẩm") },
                    colors = tfColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = itemName.trim().ifEmpty { "Vật Phẩm Mới" }
                    val cleanIcon = itemIcon.trim().ifEmpty { itemSlot.icon }
                    val newGold = (priceGoldText.toIntOrNull() ?: currentItem.priceGold).coerceAtLeast(0)
                    val newGems = (priceGemsText.toIntOrNull() ?: currentItem.priceGems).coerceAtLeast(0)
                    val newStr = (strText.toIntOrNull() ?: currentItem.bonusStr).coerceAtLeast(0)
                    val newEnd = (endText.toIntOrNull() ?: currentItem.bonusEnd).coerceAtLeast(0)
                    val newPre = (preText.toIntOrNull() ?: currentItem.bonusPre).coerceAtLeast(0)
                    val newLuck = (luckText.toIntOrNull() ?: currentItem.bonusLuck).coerceAtLeast(0)

                    val savedItem = Item(
                        currentItem.id,
                        cleanName,
                        itemSlot,
                        itemRarity,
                        newGold,
                        newGems,
                        newStr,
                        newEnd,
                        newPre,
                        newLuck,
                        descText.trim(),
                        cleanIcon
                    )
                    onConfirm(savedItem)
                },
                colors = ButtonDefaults.buttonColors(containerColor = C.Orange),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    if (isCreatingNew) "THÊM VÀO CỬA HÀNG" else "LƯU VẬT PHẨM",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("HỦY", color = C.Muted)
            }
        }
    )
}
