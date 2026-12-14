package com.example.vigil.feature.admin

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.vigil.core.AppContainer
import com.example.vigil.model.AdminUserEntry
import com.example.vigil.model.CheatAlertItem
import com.example.vigil.model.ExerciseConfigItem
import com.example.vigil.model.Item
import com.example.vigil.model.Monster

/**
 * ViewModel cho Bảng Quản Trị Hệ Thống (Admin Panel).
 * Tầng: ViewModel (feature/admin).
 * Gọi AdminRepository cho toàn bộ nghiệp vụ quản trị và đồng bộ thay đổi vào PlayerSession.
 */
class AdminViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.adminRepository

    /** Lấy danh sách người chơi hiện có trong CSDL SQLite. */
    fun getAdminUsers(): List<AdminUserEntry> = repo.getUsersFromDb()

    /** Cập nhật vai trò người chơi theo ID và cập nhật PlayerSession nếu là tài khoản hiện tại. */
    fun setAdminUserRole(userId: Int, username: String, newRole: String) {
        repo.updateUserRole(userId, username, newRole)
        if (userId == session.currentUserId) {
            session.role = newRole
        }
    }

    /** Cấp hoặc đổi vai trò người chơi theo tên tài khoản. */
    fun setAdminUserRoleByUsername(username: String, newRole: String): Boolean {
        return repo.updateUserRoleByUsername(username, newRole)
    }

    /** Khóa hoặc mở khóa tài khoản người chơi và đăng xuất ngay nếu là tài khoản hiện tại. */
    fun setAdminUserLock(userId: Int, username: String, lock: Boolean, reason: String? = null) {
        repo.setUserLock(userId, username, lock, reason)
        if (userId == session.currentUserId) {
            session.userStatus = if (lock) 0 else 1
            session.lockReason = reason
            if (lock) {
                session.isLoggedIn = false
                session.banDialogMessage = "⛔ TÀI KHOẢN ĐÃ BỊ KHÓA!\nLý do: ${reason ?: "Khóa bởi Admin"}\nVui lòng liên hệ Quản trị viên để khiếu nại."
            }
        }
    }

    /** Lấy danh sách quái vật và Boss để quản trị viên chỉnh sửa thông số. */
    fun getAdminMonsters(): List<Monster> = repo.getMonsters()

    /** Lưu thông số quái vật đã chỉnh sửa. */
    fun saveAdminMonster(monster: Monster) = repo.saveMonster(monster)

    /** Lấy danh sách cấu hình góc khớp AI MediaPipe cho các bài tập. */
    fun getAdminExerciseConfigs(): List<ExerciseConfigItem> = repo.getExerciseConfigs()

    /** Lưu cấu hình ngưỡng góc khớp và calo của một bài tập. */
    fun saveAdminExercise(ex: ExerciseConfigItem) = repo.saveExerciseConfig(ex)

    /** Lấy danh sách cảnh báo gian lận cần kiểm duyệt. */
    fun getAdminCheatAlerts(): List<CheatAlertItem> = repo.getCheatAlerts()

    /** Xử lý cảnh báo gian lận và khóa tài khoản vi phạm. */
    fun resolveAdminCheat(username: String, reason: String) = repo.resolveCheatAlert(username, reason)

    /** Lấy toàn bộ vật phẩm đang bán trong Cửa Hàng. */
    fun getAdminItems(): List<Item> = repo.getShopItems()

    /** Thêm mới hoặc cập nhật vật phẩm Cửa Hàng và làm mới túi đồ người chơi. */
    fun saveAdminItem(item: Item): Boolean {
        val ok = repo.saveShopItem(item)
        if (ok) {
            session.refreshInventory()
        }
        return ok
    }

    /** Xóa một vật phẩm khỏi Cửa Hàng và làm mới túi đồ người chơi. */
    fun deleteAdminItem(itemId: String): Boolean {
        val ok = repo.deleteShopItem(itemId)
        if (ok) {
            session.refreshInventory()
        }
        return ok
    }

    /** Khôi phục danh sách vật phẩm gốc của Cửa Hàng và làm mới túi đồ người chơi. */
    fun resetAdminDefaultItems() {
        repo.resetDefaultShopItems()
        session.refreshInventory()
    }
}
