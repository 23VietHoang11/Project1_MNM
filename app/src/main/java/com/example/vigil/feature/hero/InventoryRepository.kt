package com.example.vigil.feature.hero

import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.InventoryItem
import com.example.vigil.model.ItemSlot
import com.example.vigil.network.ApiClient

/**
 * Repository quản lý trang bị nhân vật: mặc đồ, tháo đồ, tháo toàn bộ và mặc nhanh tối ưu.
 * Tầng: Repository (feature/hero).
 * Bảng SQLite: user_inventory, items.
 * API Server: POST /api/inventory/equip, POST /api/inventory/unequip.
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) chỉ đồng bộ nền, không chặn giao diện.
 */
class InventoryRepository(private val db: VigilSqlDb) {

    /** Trang bị một vật phẩm vào đúng ô trang bị của người chơi trên SQLite. */
    fun equipItemLocal(userId: Int, invId: Int, slot: ItemSlot) {
        db.equipItem(userId, invId, slot)
    }

    /** Đồng bộ thao tác trang bị vật phẩm lên máy chủ ở luồng nền. */
    fun syncEquipItemRemote(username: String, invId: Int): Boolean =
        ApiClient.equipItem(username, invId)

    /** Tháo một vật phẩm đang trang bị trên SQLite. */
    fun unequipItemLocal(invId: Int) {
        db.unequipItem(invId)
    }

    /** Đồng bộ thao tác tháo trang bị lên máy chủ ở luồng nền. */
    fun syncUnequipItemRemote(username: String, invId: Int): Boolean =
        ApiClient.unequipItem(username, invId)

    /** Tháo toàn bộ trang bị đang mặc của người chơi trên SQLite. */
    fun unequipAllLocal(userId: Int) {
        db.unequipAll(userId)
    }

    /** Tự động chọn và trang bị vật phẩm lực chiến cao nhất cho từng slot trên SQLite. */
    fun quickEquipLocal(userId: Int, inventory: List<InventoryItem>): Int {
        var equippedCount = 0
        ItemSlot.values().forEach { slot ->
            val itemsForSlot = inventory.filter { it.item.slot == slot }
            if (itemsForSlot.isNotEmpty()) {
                val best = itemsForSlot.maxByOrNull { it.item.combatPower }
                if (best != null && !best.isEquipped) {
                    db.equipItem(userId, best.invId, slot)
                    equippedCount++
                }
            }
        }
        return equippedCount
    }
}
