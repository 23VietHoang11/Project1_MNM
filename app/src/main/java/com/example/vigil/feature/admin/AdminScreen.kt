package com.example.vigil.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.vigil.model.AdminUserEntry
import com.example.vigil.model.ExerciseConfigItem
import com.example.vigil.model.Item
import com.example.vigil.model.ItemSlot
import com.example.vigil.model.Monster
import com.example.vigil.model.Rarity
import com.example.vigil.ui.C

/**
 * Màn hình Bảng Quản Trị Hệ Thống (AdminScreen) và màn hình từ chối truy cập (AdminAccessDeniedScreen).
 * Tầng: Screen (feature/admin).
 * Toàn bộ nghiệp vụ dữ liệu đi qua AdminViewModel và AdminRepository.
 */
@Composable
fun AdminScreen(vm: AdminViewModel = viewModel(), onBack: () -> Unit) {
    var selectedTab by remember { mutableStateOf("USERS") } // USERS, ITEMS, MONSTERS, EXERCISES, CHEATS

    // Lấy danh sách người chơi thực tế được tạo trong CSDL (Chỉ Hachimi là Admin ban đầu, các acc khác là User)
    var usersList by remember { mutableStateOf(vm.getAdminUsers()) }
    var itemsList by remember { mutableStateOf(vm.getAdminItems()) }
    var selectedItemSlotFilter by remember { mutableStateOf<ItemSlot?>(null) }
    var itemSearchQuery by remember { mutableStateOf("") }

    LaunchedEffect(selectedTab) {
        usersList = vm.getAdminUsers()
        itemsList = vm.getAdminItems()
    }

    var monstersList by remember { mutableStateOf(vm.getAdminMonsters()) }
    var exerciseConfigs by remember { mutableStateOf(vm.getAdminExerciseConfigs()) }
    var cheatAlerts by remember { mutableStateOf(vm.getAdminCheatAlerts()) }

    var showToastMessage by remember { mutableStateOf<String?>(null) }
    var editingMonster by remember { mutableStateOf<Monster?>(null) }
    var editingExercise by remember { mutableStateOf<ExerciseConfigItem?>(null) }
    var editingShopItem by remember { mutableStateOf<Item?>(null) }
    var isCreatingNewShopItem by remember { mutableStateOf(false) }

    // State cho việc Đổi Role & Cấp Admin
    var showingGrantAdminDialog by remember { mutableStateOf(false) }
    var editingRoleUser by remember { mutableStateOf<AdminUserEntry?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(C.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // --- 1. TOPBAR ---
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
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(C.Card)
                        .border(1.dp, C.Border, RoundedCornerShape(12.dp))
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("←", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("🛡️ BẢNG QUẢN TRỊ", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    Text("Trung tâm kiểm soát & Cân bằng game", color = C.Muted, fontSize = 12.sp)
                }
            }

            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFFFC94D).copy(alpha = 0.15f))
                    .border(1.dp, Color(0xFFFFC94D).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text("👑 ROLE_ADMIN", color = Color(0xFFFFC94D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(14.dp))

        // --- 2. LIVE KPI METRICS CÂN ĐỐI ---
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminKpiCard(Modifier.weight(1f), "Tài Khoản", "${usersList.size}", Color(0xFF60A5FA))
            AdminKpiCard(Modifier.weight(1f), "Vật Phẩm", "${itemsList.size}", Color(0xFFFFC94D))
            AdminKpiCard(Modifier.weight(1f), "Tổng Reps", "${usersList.sumOf { it.totalReps }}", Color(0xFFF472B6))
            val unresolvedCheats = cheatAlerts.count { !it.isResolved }
            AdminKpiCard(
                Modifier.weight(1f),
                "Cảnh Báo",
                "$unresolvedCheats",
                if (unresolvedCheats > 0) Color(0xFFEF4444) else Color(0xFF34D399)
            )
        }

        Spacer(Modifier.height(14.dp))

        // --- 3. TAB SELECTION BAR (5 TABS: NGƯỜI CHƠI, VẬT PHẨM, QUÁI VẬT, GÓC AI, GIAN LẬN) ---
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF13102B))
                .border(1.dp, Color(0xFF251F4A), RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val tabs = listOf(
                "USERS" to "👥 Người Chơi",
                "ITEMS" to "🛒 Vật Phẩm",
                "MONSTERS" to "🐉 Quái Vật",
                "EXERCISES" to "📐 Góc AI",
                "CHEATS" to "🚨 Gian Lận"
            )
            tabs.forEach { (key, label) ->
                val isSelected = selectedTab == key
                val hasAlert = key == "CHEATS" && cheatAlerts.any { !it.isResolved }

                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) C.Orange else Color.Transparent)
                        .clickable { selectedTab = key }
                        .padding(vertical = 9.dp, horizontal = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            label,
                            color = if (isSelected) Color.White else C.Muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                        if (hasAlert && !isSelected) {
                            Spacer(Modifier.width(3.dp))
                            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // --- 4. NỘI DUNG TỪNG TAB ---
        LazyColumn(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (selectedTab) {
                "USERS" -> adminUsersTab(
                    usersList = usersList,
                    onShowGrantAdmin = { showingGrantAdminDialog = true },
                    onRefreshUsers = {
                        usersList = vm.getAdminUsers()
                        showToastMessage = "Đã làm mới danh sách tài khoản từ CSDL!"
                    },
                    onToggleAdminRole = { user, isRoleAdmin ->
                        val newRole = if (isRoleAdmin) "User" else "Admin"
                        vm.setAdminUserRole(user.id, user.username, newRole)
                        usersList = vm.getAdminUsers()
                        showToastMessage = if (isRoleAdmin) "Đã hạ quyền ${user.username} về User!" else "Đã cấp quyền ADMIN thành công cho ${user.username}!"
                    },
                    onEditRole = { editingRoleUser = it },
                    onToggleLock = { user ->
                        val willLock = !user.isLocked
                        val reason = if (willLock) "Khóa bởi Quản trị viên" else null
                        vm.setAdminUserLock(user.id, user.username, willLock, reason)
                        usersList = vm.getAdminUsers()
                        showToastMessage = if (willLock) "Đã khóa tài khoản ${user.username}!" else "Đã mở khóa tài khoản ${user.username}!"
                    }
                )
                "ITEMS" -> adminItemsTab(
                    itemsList = itemsList,
                    selectedSlotFilter = selectedItemSlotFilter,
                    searchQuery = itemSearchQuery,
                    onSlotFilterChange = { selectedItemSlotFilter = it },
                    onSearchQueryChange = { itemSearchQuery = it },
                    onAddNewItem = {
                        isCreatingNewShopItem = true
                        editingShopItem = Item(
                            "item_custom_${System.currentTimeMillis() % 10000}",
                            "Trang Bị Mới",
                            ItemSlot.WEAPON,
                            Rarity.EPIC,
                            500,
                            10,
                            25,
                            15,
                            15,
                            10,
                            "Vật phẩm đặc biệt do Quản trị viên chế tác.",
                            "⚔️"
                        )
                    },
                    onResetDefaults = {
                        vm.resetAdminDefaultItems()
                        itemsList = vm.getAdminItems()
                        showToastMessage = "Đã khôi phục kho vật phẩm mặc định của Cửa hàng!"
                    },
                    onQuickPriceChange = { shopItem, newGold, msg ->
                        val updated = Item(
                            shopItem.id, shopItem.name, shopItem.slot, shopItem.rarity,
                            newGold, shopItem.priceGems, shopItem.bonusStr, shopItem.bonusEnd,
                            shopItem.bonusPre, shopItem.bonusLuck, shopItem.description, shopItem.icon
                        )
                        vm.saveAdminItem(updated)
                        itemsList = vm.getAdminItems()
                        showToastMessage = msg
                    },
                    onEditItem = {
                        isCreatingNewShopItem = false
                        editingShopItem = it
                    },
                    onDeleteItem = { shopItem ->
                        val deleted = vm.deleteAdminItem(shopItem.id)
                        if (deleted) {
                            itemsList = vm.getAdminItems()
                            showToastMessage = "Đã xóa vật phẩm '${shopItem.name}' khỏi Cửa hàng!"
                        }
                    }
                )
                "MONSTERS" -> adminMonstersTab(
                    monstersList = monstersList,
                    onQuickHpChange = { monster, newHp, msg ->
                        val updated = Monster(monster.stageId, monster.name, monster.title, monster.avatar, newHp, monster.exercise, monster.isBoss, monster.expReward, monster.goldReward, monster.lore, monster.dropRarity, monster.colorHex)
                        monstersList = monstersList.map { if (it.name == monster.name) updated else it }
                        vm.saveAdminMonster(updated)
                        showToastMessage = msg
                    },
                    onEditMonster = { editingMonster = it }
                )
                "EXERCISES" -> adminExercisesTab(
                    exerciseConfigs = exerciseConfigs,
                    onEditExercise = { editingExercise = it }
                )
                "CHEATS" -> adminCheatsTab(
                    cheatAlerts = cheatAlerts,
                    onIgnoreAlert = { alert ->
                        cheatAlerts = cheatAlerts.map { if (it.id == alert.id) it.copy(isResolved = true) else it }
                        showToastMessage = "Đã bỏ qua cảnh báo cho ${alert.username}."
                    },
                    onBanAlertUser = { alert ->
                        val targetUser = usersList.firstOrNull { it.username.equals(alert.username, ignoreCase = true) }
                        if (targetUser != null) {
                            vm.setAdminUserLock(targetUser.id, targetUser.username, true, alert.reason)
                        } else {
                            vm.resolveAdminCheat(alert.username, alert.reason)
                        }
                        cheatAlerts = cheatAlerts.map { if (it.id == alert.id) it.copy(isResolved = true) else it }
                        usersList = vm.getAdminUsers()
                        showToastMessage = "Đã khóa vĩnh viễn tài khoản ${alert.username} do gian lận!"
                    }
                )
            }
        }

        // --- 5. TOAST FEEDBACK NỔI BẬT ---
        showToastMessage?.let { msg ->
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(2500)
                showToastMessage = null
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E1740))
                    .border(1.dp, C.Orange.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⚡", fontSize = 14.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(msg, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // --- 6..10. CÁC DIALOG QUẢN TRỊ ---
        if (showingGrantAdminDialog) {
            GrantAdminDialog(
                usersList = usersList,
                onDismiss = { showingGrantAdminDialog = false },
                onConfirm = { trimmed, chosenRole ->
                    if (trimmed.length < 3) {
                        showToastMessage = "Tên tài khoản phải có ít nhất 3 ký tự!"
                    } else {
                        val success = vm.setAdminUserRoleByUsername(trimmed, chosenRole)
                        if (success) {
                            usersList = vm.getAdminUsers()
                            showToastMessage = "Đã cập nhật vai trò của '$trimmed' thành $chosenRole!"
                            showingGrantAdminDialog = false
                        } else {
                            showToastMessage = "Không thể cập nhật vai trò cho '$trimmed'!"
                        }
                    }
                }
            )
        }

        editingRoleUser?.let { targetUser ->
            EditUserRoleDialog(
                targetUser = targetUser,
                onDismiss = { editingRoleUser = null },
                onConfirm = { chosenRole ->
                    vm.setAdminUserRole(targetUser.id, targetUser.username, chosenRole)
                    usersList = vm.getAdminUsers()
                    showToastMessage = "Đã cập nhật role của ${targetUser.username} thành $chosenRole!"
                    editingRoleUser = null
                }
            )
        }

        editingMonster?.let { monster ->
            EditMonsterDialog(
                monster = monster,
                onDismiss = { editingMonster = null },
                onConfirm = { updated ->
                    monstersList = monstersList.map { if (it.name == monster.name) updated else it }
                    vm.saveAdminMonster(updated)
                    showToastMessage = "Đã lưu cấu hình mới cho ${monster.name}!"
                    editingMonster = null
                }
            )
        }

        editingExercise?.let { ex ->
            EditExerciseDialog(
                ex = ex,
                onDismiss = { editingExercise = null },
                onConfirm = { updated ->
                    exerciseConfigs = exerciseConfigs.map { if (it.code == ex.code) updated else it }
                    vm.saveAdminExercise(updated)
                    showToastMessage = "Đã lưu ngưỡng góc AI cho bài tập ${ex.name}!"
                    editingExercise = null
                }
            )
        }

        editingShopItem?.let { currentItem ->
            EditShopItemDialog(
                currentItem = currentItem,
                isCreatingNew = isCreatingNewShopItem,
                onDismiss = { editingShopItem = null },
                onConfirm = { savedItem ->
                    vm.saveAdminItem(savedItem)
                    itemsList = vm.getAdminItems()
                    showToastMessage = if (isCreatingNewShopItem) {
                        "Đã thêm vật phẩm '${savedItem.name}' vào Cửa hàng!"
                    } else {
                        "Đã cập nhật vật phẩm '${savedItem.name}' trong Cửa hàng!"
                    }
                    editingShopItem = null
                }
            )
        }
    }
}

@Composable
internal fun AdminKpiCard(modifier: Modifier = Modifier, title: String, value: String, valueColor: Color) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF16122E))
            .border(1.dp, Color(0xFF26204E), RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = C.Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Text(value, color = valueColor, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
internal fun AdminMetricChip(modifier: Modifier = Modifier, label: String, value: String, color: Color) {
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF141029))
            .border(1.dp, Color(0xFF26204E), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column {
            Text(label, color = C.Muted, fontSize = 9.sp)
            Spacer(Modifier.height(2.dp))
            Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun AdminAccessDeniedScreen(username: String, onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(C.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(C.Card)
                .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(20.dp))
                .padding(24.dp)
        ) {
            Text("⛔", fontSize = 48.sp)
            Spacer(Modifier.height(14.dp))
            Text(
                "TỪ CHỐI TRUY CẬP",
                color = Color(0xFFEF4444),
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "Tài khoản [$username] có vai trò Người Chơi (User) và không có quyền truy cập Bảng Quản Trị Hệ Thống.\n\nChỉ nick Hachimi (Quản trị viên tối cao) hoặc tài khoản được Hachimi cấp quyền mới được phép vào đây.",
                color = C.Muted,
                fontSize = 13.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(C.Orange)
                    .clickable { onBack() }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("← Quay Lại Màn Hình Chính", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}
