package com.example.vigil.feature.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.vigil.model.AdminUserEntry
import com.example.vigil.model.Item
import com.example.vigil.model.ItemSlot
import com.example.vigil.ui.C
import com.example.vigil.ui.StatBadge
import com.example.vigil.ui.VCard

/**
 * Nội dung Tab Quản lý Người Chơi và Tab Quản lý Vật Phẩm Cửa Hàng của Bảng Quản Trị.
 * Tầng: Screen / Tabs (feature/admin).
 * Thuần hiển thị danh sách và gửi callback về AdminScreen.
 */
internal fun LazyListScope.adminUsersTab(
    usersList: List<AdminUserEntry>,
    onShowGrantAdmin: () -> Unit,
    onRefreshUsers: () -> Unit,
    onToggleAdminRole: (AdminUserEntry, Boolean) -> Unit,
    onEditRole: (AdminUserEntry) -> Unit,
    onToggleLock: (AdminUserEntry) -> Unit
) {
    item {
        Column(Modifier.fillMaxWidth()) {
            // Nút hành động: Cấp Admin theo tên tài khoản & Làm mới
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1.3f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(C.Orange)
                        .clickable { onShowGrantAdmin() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("👑", fontSize = 13.sp)
                        Spacer(Modifier.width(6.dp))
                        Text("Cấp Quyền Admin Theo Tên", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    Modifier
                        .weight(0.7f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF221A3E))
                        .border(1.dp, Color(0xFF3B2F63), RoundedCornerShape(10.dp))
                        .clickable { onRefreshUsers() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("🔄 Làm Mới", color = Color(0xFFC4B5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // Nếu chỉ mới có duy nhất Hachimi (chưa tạo thêm acc nào khác)
    if (usersList.size <= 1) {
        item {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF16122E))
                    .border(1.dp, Color(0xFF2E2657), RoundedCornerShape(14.dp))
                    .padding(16.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text("🛡️", fontSize = 24.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Quy tắc quản trị vai trò:", color = Color(0xFFFFC94D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Hiện tại duy nhất Hachimi là Admin. Mọi người chơi bạn đăng ký trong ứng dụng sẽ tự động xuất hiện tại đây với vai trò User. Bạn có thể bấm Thăng Cấp ADMIN cho bất kỳ ai!",
                        color = C.Muted,
                        fontSize = 11.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }

    // Danh sách người chơi thực tế lấy từ CSDL
    items(usersList) { user ->
        VCard {
            Column(Modifier.fillMaxWidth()) {
                // Dòng 1: Thông tin người chơi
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
                        Text(user.avatar, fontSize = 24.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val isHachimi = user.username.equals("Hachimi", ignoreCase = true)
                            val isRoleAdmin = user.role.equals("Admin", ignoreCase = true)
                            val isRoleMod = user.role.equals("Moderator", ignoreCase = true)

                            Text(
                                user.username,
                                color = C.Text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(6.dp))
                            StatBadge(
                                when {
                                    isHachimi -> "👑 ROOT ADMIN"
                                    isRoleAdmin -> "👑 ADMIN"
                                    isRoleMod -> "⚔️ MODERATOR"
                                    else -> "🛡️ USER"
                                },
                                when {
                                    isHachimi || isRoleAdmin -> C.Yellow
                                    isRoleMod -> Color(0xFFA78BFA)
                                    else -> C.Blue
                                }
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "Lv.${user.level}  •  🪙 ${user.gold}  •  🔥 ${user.streak}d  •  💪 ${user.totalReps} reps",
                            color = C.Muted,
                            fontSize = 11.sp
                        )
                        if (user.isLocked) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "🔒 Đang bị khóa: ${user.lockReason ?: "Vi phạm chính sách"}",
                                color = Color(0xFFFF6B6B),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF252047)))
                Spacer(Modifier.height(10.dp))

                // Dòng 2: Hàng nút bấm phân quyền (Admin / User / Mod) & Khóa nick
                val isHachimi = user.username.equals("Hachimi", ignoreCase = true)
                if (isHachimi) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFFFC94D).copy(alpha = 0.12f))
                            .border(1.dp, Color(0xFFFFC94D).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🛡️ TÀI KHOẢN ROOT ADMIN - BẤT KHẢ XÂM PHẠM", color = Color(0xFFFFC94D), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isRoleAdmin = user.role.equals("Admin", ignoreCase = true)

                        // Nút chuyển đổi: Thăng cấp ADMIN hoặc Hạ về USER
                        Box(
                            Modifier
                                .weight(1.3f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isRoleAdmin) Color(0xFF6D28D9).copy(alpha = 0.35f) else Color(0xFFFF9800))
                                .border(1.dp, if (isRoleAdmin) Color(0xFF8B5CF6) else Color(0xFFFFB74D), RoundedCornerShape(10.dp))
                                .clickable { onToggleAdminRole(user, isRoleAdmin) },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (isRoleAdmin) "🛡️" else "👑", fontSize = 12.sp)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (isRoleAdmin) "Hạ Về User" else "Thăng ADMIN",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Nút đổi vai trò chi tiết (Mở hộp thoại chọn User / Admin / Moderator)
                        Box(
                            Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF1E193C))
                                .border(1.dp, Color(0xFF382F63), RoundedCornerShape(10.dp))
                                .clickable { onEditRole(user) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("⚙️ Đổi Role", color = Color(0xFFDDD6FE), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        // Nút Khóa / Mở Khóa Acc
                        Box(
                            Modifier
                                .weight(0.9f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (user.isLocked) Color(0xFF10B981).copy(alpha = 0.2f) else Color(0xFFEF4444).copy(alpha = 0.2f))
                                .border(1.dp, if (user.isLocked) Color(0xFF10B981) else Color(0xFFEF4444), RoundedCornerShape(10.dp))
                                .clickable { onToggleLock(user) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (user.isLocked) "🔓 Mở" else "🔒 Khóa",
                                color = if (user.isLocked) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.adminItemsTab(
    itemsList: List<Item>,
    selectedSlotFilter: ItemSlot?,
    searchQuery: String,
    onSlotFilterChange: (ItemSlot?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onAddNewItem: () -> Unit,
    onResetDefaults: () -> Unit,
    onQuickPriceChange: (Item, Int, String) -> Unit,
    onEditItem: (Item) -> Unit,
    onDeleteItem: (Item) -> Unit
) {
    val filteredItems = itemsList.filter { item ->
        val matchSlot = selectedSlotFilter == null || item.slot == selectedSlotFilter
        val matchQuery = searchQuery.isBlank() ||
            item.name.contains(searchQuery, ignoreCase = true) ||
            item.id.contains(searchQuery, ignoreCase = true)
        matchSlot && matchQuery
    }

    item {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "VẬT PHẨM BÁN TRONG CỬA HÀNG (${filteredItems.size}/${itemsList.size})",
                    color = C.Muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }

            Spacer(Modifier.height(8.dp))

            // Nút Thêm Vật Phẩm Mới & Khôi Phục Mặc Định
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier
                        .weight(1.3f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(C.Orange)
                        .clickable { onAddNewItem() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("➕", fontSize = 12.sp)
                        Spacer(Modifier.width(6.dp))
                        Text("Thêm Vật Phẩm Mới", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Box(
                    Modifier
                        .weight(0.7f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF221A3E))
                        .border(1.dp, Color(0xFF3B2F63), RoundedCornerShape(10.dp))
                        .clickable { onResetDefaults() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("🔄 Khôi Phục Gốc", color = Color(0xFFC4B5FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(8.dp))

            // Thanh lọc theo Loại Trang Bị (ItemSlot)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    val isAll = selectedSlotFilter == null
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isAll) C.Orange else Color(0xFF1A1533))
                            .border(1.dp, if (isAll) C.Orange else C.Border, RoundedCornerShape(8.dp))
                            .clickable { onSlotFilterChange(null) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("Tất cả (${itemsList.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                items(ItemSlot.entries.toList()) { slot ->
                    val isSel = selectedSlotFilter == slot
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) C.Orange else Color(0xFF1A1533))
                            .border(1.dp, if (isSel) C.Orange else C.Border, RoundedCornerShape(8.dp))
                            .clickable { onSlotFilterChange(slot) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("${slot.icon} ${slot.label}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Ô tìm kiếm tên vật phẩm
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("🔍 Tìm kiếm tên hoặc mã vật phẩm...", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = C.Orange,
                    unfocusedBorderColor = C.Border,
                    focusedContainerColor = Color(0xFF141029),
                    unfocusedContainerColor = Color(0xFF141029)
                )
            )
        }
    }

    items(filteredItems, key = { it.id }) { shopItem ->
        val rarityColor = Color(shopItem.rarity.colorHex)
        VCard(border = rarityColor.copy(alpha = 0.45f)) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(rarityColor.copy(alpha = 0.15f))
                            .border(1.5.dp, rarityColor, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(shopItem.icon, fontSize = 26.sp)
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                shopItem.name,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(Modifier.width(6.dp))
                            StatBadge(shopItem.rarity.label, rarityColor)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "${shopItem.slot.icon} ${shopItem.slot.label}  •  ⚡ ${shopItem.combatPower} CP  •  Mã: ${shopItem.id}",
                            color = C.Muted,
                            fontSize = 11.sp
                        )
                        if (shopItem.description.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                shopItem.description,
                                color = C.Muted.copy(alpha = 0.85f),
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(Modifier.width(8.dp))

                    // Giá bán trong Cửa hàng
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF141029))
                            .border(1.dp, Color(0xFF2E2657), RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "🪙 ${shopItem.priceGold}",
                            color = C.Yellow,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (shopItem.priceGems > 0) {
                            Text(
                                "💎 ${shopItem.priceGems}",
                                color = C.Blue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Hàng chỉ số cộng thêm của vật phẩm
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AdminMetricChip(Modifier.weight(1f), "💪 Sức mạnh", "+${shopItem.bonusStr}", C.Orange)
                    AdminMetricChip(Modifier.weight(1f), "🛡️ Bền bỉ", "+${shopItem.bonusEnd}", C.Green)
                    AdminMetricChip(Modifier.weight(1f), "🎯 Chuẩn xác", "+${shopItem.bonusPre}", C.Blue)
                    AdminMetricChip(Modifier.weight(1f), "🍀 May mắn", "+${shopItem.bonusLuck}", C.Yellow)
                }

                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF252047)))
                Spacer(Modifier.height(10.dp))

                // Hàng nút thao tác nhanh: Giảm giá, Tăng giá, Sửa chi tiết, Xóa khỏi Cửa hàng
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .weight(0.85f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E193C))
                            .border(1.dp, Color(0xFF382F63), RoundedCornerShape(10.dp))
                            .clickable {
                                val newGold = maxOf(10, shopItem.priceGold - 50)
                                onQuickPriceChange(shopItem, newGold, "Đã giảm giá ${shopItem.name} xuống $newGold Vàng!")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-50 🪙", color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        Modifier
                            .weight(0.85f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1E193C))
                            .border(1.dp, Color(0xFF382F63), RoundedCornerShape(10.dp))
                            .clickable {
                                val newGold = shopItem.priceGold + 50
                                onQuickPriceChange(shopItem, newGold, "Đã tăng giá ${shopItem.name} lên $newGold Vàng!")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+50 🪙", color = C.Yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        Modifier
                            .weight(1.1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(C.Orange)
                            .clickable { onEditItem(shopItem) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("✏️ Sửa", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        Modifier
                            .weight(0.8f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFEF4444).copy(alpha = 0.2f))
                            .border(1.dp, Color(0xFFEF4444), RoundedCornerShape(10.dp))
                            .clickable { onDeleteItem(shopItem) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🗑️ Xóa", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
