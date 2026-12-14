package com.example.vigil.feature.shop

import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.Item
import com.example.vigil.network.ApiClient

/**
 * Repository quản lý dữ liệu Cửa Hàng: danh sách vật phẩm, mua vật phẩm và bán vật phẩm.
 * Tầng: Repository (feature/shop).
 * Bảng SQLite: items, users, user_inventory.
 * API Server: POST /api/shop/buy.
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) chỉ đồng bộ nền, không chặn giao diện.
 */
class ShopRepository(private val db: VigilSqlDb) {

    /** Lấy toàn bộ danh sách vật phẩm đang bán trong Cửa Hàng từ SQLite. */
    fun getAllItems(): List<Item> = db.allItems

    /** Thực hiện giao dịch mua vật phẩm trên SQLite cục bộ. */
    fun buyItemLocal(userId: Int, item: Item): Boolean = db.buyItem(userId, item)

    /** Đồng bộ giao dịch mua vật phẩm lên máy chủ ở luồng nền. */
    fun syncBuyItemRemote(username: String, itemId: String): Boolean = ApiClient.buyItem(username, itemId)

    /** Thực hiện bán vật phẩm trong túi đồ lấy vàng trên SQLite cục bộ. */
    fun sellItemLocal(userId: Int, invId: Int, sellPrice: Int): Boolean = db.sellItem(userId, invId, sellPrice)
}
