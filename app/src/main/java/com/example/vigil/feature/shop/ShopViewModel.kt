package com.example.vigil.feature.shop

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vigil.core.AppContainer
import com.example.vigil.model.InventoryItem
import com.example.vigil.model.Item
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ViewModel quản lý danh sách vật phẩm Cửa Hàng và thao tác mua, bán trang bị.
 * Tầng: ViewModel (feature/shop).
 * Làm việc với ShopRepository và cập nhật PlayerSession sau khi giao dịch.
 */
class ShopViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.shopRepository

    var shopItems by mutableStateOf<List<Item>>(emptyList())

    init {
        load()
    }

    private fun ioLaunch(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /** Nạp lại danh sách vật phẩm Cửa Hàng từ SQLite. */
    fun load() {
        shopItems = repo.getAllItems()
    }

    /** Mua vật phẩm từ Cửa Hàng, trừ tiền trên SQLite và đồng bộ nền lên server. */
    fun buyItem(item: Item): Boolean {
        if (session.gold < item.priceGold || session.gems < item.priceGems) {
            session.toastMessage = "Không đủ tiền để mua ${item.name}!"
            return false
        }

        val success = repo.buyItemLocal(session.currentUserId, item)
        if (success) {
            session.toastMessage = "Đã mua thành công ${item.name}!"
            session.refresh()
            load()

            ioLaunch {
                repo.syncBuyItemRemote(session.name, item.id)
            }
            return true
        } else {
            session.toastMessage = "Giao dịch thất bại!"
            return false
        }
    }

    /** Bán vật phẩm trong túi đồ lấy 50% giá trị vàng. */
    fun sellItem(invItem: InventoryItem): Boolean {
        val sellPrice = invItem.item.sellPriceGold
        val success = repo.sellItemLocal(session.currentUserId, invItem.invId, sellPrice)
        if (success) {
            session.toastMessage = "Đã bán ${invItem.item.name} nhận +$sellPrice 🪙 Vàng!"
            session.refresh()
            return true
        } else {
            session.toastMessage = "Bán thất bại!"
            return false
        }
    }
}
