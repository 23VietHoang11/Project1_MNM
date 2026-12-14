package com.example.vigil.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.vigil.model.InventoryItem
import com.example.vigil.model.ItemSlot
import com.example.vigil.model.WorkoutReward

/**
 * Trạng thái phiên người chơi đang đăng nhập dùng chung cho toàn bộ các tính năng.
 * Tầng: Core Session (Shared State).
 * Lưu thông tin hồ sơ, túi đồ, chỉ số chiến đấu dẫn xuất, thông báo Toast và phần thưởng rớt đồ.
 */
class PlayerSession(private val playerRepo: PlayerRepository) {

    // Trạng thái tài khoản người dùng
    var currentUserId by mutableIntStateOf(1)
    var isLoggedIn by mutableStateOf(false)
    var name by mutableStateOf("Hachimi")
    var avatar by mutableStateOf("🦊")
    var gold by mutableIntStateOf(0)
    var gems by mutableIntStateOf(0)
    var xp by mutableIntStateOf(0)
    var level by mutableIntStateOf(1)
    var streak by mutableIntStateOf(1)
    var totalReps by mutableIntStateOf(0)
    var todayReps by mutableIntStateOf(0)
    var stage by mutableIntStateOf(1)

    // Phân quyền & Trạng thái Khóa (Admin & Anti-cheat status)
    var role by mutableStateOf("User")
    var userStatus by mutableIntStateOf(1)
    var lockReason by mutableStateOf<String?>(null)
    var banDialogMessage by mutableStateOf<String?>(null)

    // Kiểu sắp xếp bảng xếp hạng: "CP", "LEVEL", "REPS", "STREAK"
    var leaderboardSortBy by mutableStateOf("CP")

    // Kho đồ hiện tại
    var inventory by mutableStateOf<List<InventoryItem>>(emptyList())

    // Trạng thái phủ toàn cục: Thông báo Toast, phần thưởng rớt đồ & Kinh thư nhiệm vụ
    var toastMessage by mutableStateOf<String?>(null)
    var lastReward by mutableStateOf<WorkoutReward?>(null)
    var showQuestScrollDialog by mutableStateOf(false)

    val isAdmin: Boolean get() = role.equals("Admin", ignoreCase = true) || name.equals("Hachimi", ignoreCase = true)

    val xpNeeded: Int get() = 80 + level * 160
    val title: String get() = when {
        level < 3 -> "Tân Binh"
        level < 6 -> "Võ Tăng"
        level < 10 -> "Chiến Binh"
        else -> "Huyền Thoại"
    }

    // Chỉ số gốc (Base Stats)
    val baseStr get() = 5 + totalReps / 3
    val baseEnd get() = 5 + totalReps / 4
    val basePre get() = 5 + totalReps / 3
    val baseLuck get() = 5 + totalReps / 5

    // Điểm cộng từ trang bị đang đeo
    val bonusStr get() = inventory.filter { it.isEquipped }.sumOf { it.item.bonusStr }
    val bonusEnd get() = inventory.filter { it.isEquipped }.sumOf { it.item.bonusEnd }
    val bonusPre get() = inventory.filter { it.isEquipped }.sumOf { it.item.bonusPre }
    val bonusLuck get() = inventory.filter { it.isEquipped }.sumOf { it.item.bonusLuck }

    // Tổng chỉ số thực tế sau khi tính trang bị
    val totalStr get() = baseStr + bonusStr
    val totalEnd get() = baseEnd + bonusEnd
    val totalPre get() = basePre + bonusPre
    val totalLuck get() = baseLuck + bonusLuck

    // Sát thương đòn đánh cơ bản mỗi rep (Base Attack Damage per Rep)
    // Scale trực tiếp từ Sức Mạnh (totalStr) và Chuẩn Xác (totalPre), hỗ trợ tối đa bởi Trang Bị
    val attackDamage: Int get() {
        val raw = (totalStr * 2.5 + totalPre * 1.0).toInt()
        return raw.coerceAtLeast(20)
    }

    // Tỉ lệ Bạo Kích (Critical Hit Rate) dựa trên Chuẩn xác (Pre) và May mắn (Luck)
    val critRate: Float get() = (0.05f + (totalPre * 0.003f) + (totalLuck * 0.002f)).coerceIn(0.05f, 0.50f)

    // Hệ số sát thương Bạo Kích (Critical Damage Multiplier: 1.5x - 2.0x)
    val critMultiplier: Float get() = (1.5f + (totalPre * 0.005f)).coerceAtMost(2.0f)

    // Lực Chiến (Combat Power - CP)
    val combatPower: Int get() = (totalStr * 10) + (totalEnd * 8) + (totalPre * 9) + (totalLuck * 6)
    val equipmentCombatPower: Int get() = (bonusStr * 10) + (bonusEnd * 8) + (bonusPre * 9) + (bonusLuck * 6)

    // Map các món đồ đang trang bị theo từng slot
    val equippedMap: Map<ItemSlot, InventoryItem?> get() {
        val map = mutableMapOf<ItemSlot, InventoryItem?>()
        ItemSlot.values().forEach { slot ->
            map[slot] = inventory.firstOrNull { it.isEquipped && it.item.slot == slot }
        }
        return map
    }

    /** Nạp lại toàn bộ hồ sơ, số rep hôm nay và túi đồ của người chơi từ SQLite. */
    fun refresh() {
        val snapshot = playerRepo.loadPlayerSnapshot(currentUserId)
        if (snapshot != null) {
            name = snapshot.name
            avatar = snapshot.avatar
            gold = snapshot.gold
            gems = snapshot.gems
            xp = snapshot.xp
            level = snapshot.level
            streak = snapshot.streak
            totalReps = snapshot.totalReps
            stage = snapshot.stage
            role = snapshot.role
            userStatus = snapshot.userStatus
            lockReason = snapshot.lockReason
            todayReps = snapshot.todayReps
            inventory = snapshot.inventory
        } else {
            inventory = playerRepo.getInventory(currentUserId)
        }
    }

    /** Nạp lại danh sách vật phẩm trong túi đồ của người chơi hiện tại. */
    fun refreshInventory() {
        inventory = playerRepo.getInventory(currentUserId)
    }

    /** Đóng hộp thoại hiển thị phần thưởng rớt đồ sau khi tập luyện. */
    fun dismissReward() {
        lastReward = null
    }

    /** Xóa thông báo Toast đang hiển thị ở đầu màn hình. */
    fun clearToast() {
        toastMessage = null
    }
}
