package com.example.vigil.feature.hero

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vigil.core.AppContainer
import com.example.vigil.model.InventoryItem
import com.example.vigil.model.ItemSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ViewModel quản lý trang bị nhân vật Anh Hùng và các thao tác mặc/tháo đồ.
 * Tầng: ViewModel (feature/hero).
 * Gọi InventoryRepository và cập nhật PlayerSession sau mỗi thay đổi trang bị.
 */
class HeroViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.inventoryRepository

    private fun ioLaunch(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /** Làm mới thông tin nhân vật và túi đồ hiện tại từ SQLite. */
    fun load() {
        session.refresh()
    }

    /** Trang bị vật phẩm vào slot tương ứng của Anh Hùng và đồng bộ nền lên server. */
    fun equipItem(invItem: InventoryItem) {
        repo.equipItemLocal(session.currentUserId, invItem.invId, invItem.item.slot)
        session.toastMessage = "Đã trang bị ${invItem.item.name}!"
        session.refresh()

        ioLaunch {
            repo.syncEquipItemRemote(session.name, invItem.invId)
        }
    }

    /** Tháo vật phẩm đang mặc ở một slot cụ thể và đồng bộ nền lên server. */
    fun unequipItem(slot: ItemSlot) {
        val equipped = session.equippedMap[slot] ?: return
        repo.unequipItemLocal(equipped.invId)
        session.toastMessage = "Đã tháo ${equipped.item.name}!"
        session.refresh()

        ioLaunch {
            repo.syncUnequipItemRemote(session.name, equipped.invId)
        }
    }

    /** Tự động trang bị các món tốt nhất trong túi cho cả 6 ô trang bị. */
    fun quickEquip() {
        val equippedCount = repo.quickEquipLocal(session.currentUserId, session.inventory)
        if (equippedCount > 0) {
            session.toastMessage = "Đã tự động trang bị $equippedCount món tối ưu! ⚡"
        } else {
            session.toastMessage = "Bạn đã trang bị những món tốt nhất rồi! 🔥"
        }
        session.refresh()
    }

    /** Tháo toàn bộ trang bị đang mặc trên nhân vật. */
    fun unequipAll() {
        repo.unequipAllLocal(session.currentUserId)
        session.toastMessage = "Đã tháo toàn bộ trang bị!"
        session.refresh()
    }
}
