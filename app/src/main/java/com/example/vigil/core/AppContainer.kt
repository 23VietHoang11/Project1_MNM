package com.example.vigil.core

import android.app.Application
import android.content.Context
import com.example.vigil.data.VigilSqlDb
import com.example.vigil.feature.admin.AdminRepository
import com.example.vigil.feature.auth.AuthRepository
import com.example.vigil.feature.friend.FriendRepository
import com.example.vigil.feature.guild.GuildRepository
import com.example.vigil.feature.hero.InventoryRepository
import com.example.vigil.feature.home.QuestRepository
import com.example.vigil.feature.pvp.PvpRepository
import com.example.vigil.feature.shop.ShopRepository
import com.example.vigil.feature.workout.WorkoutRepository

/**
 * Bộ chứa phụ thuộc thủ công (Manual Dependency Container) dạng Singleton cho toàn ứng dụng.
 * Tầng: Core DI Container.
 * Khởi tạo một lần duy nhất VigilSqlDb, PlayerSession và toàn bộ các Repository tính năng.
 */
class AppContainer private constructor(app: Application) {

    val db: VigilSqlDb = VigilSqlDb.get(app)
    val playerRepository: PlayerRepository = PlayerRepository(db)
    val playerSession: PlayerSession = PlayerSession(playerRepository)

    val authRepository: AuthRepository = AuthRepository(
        db = db,
        prefs = app.getSharedPreferences("vigil_auth", Context.MODE_PRIVATE)
    )
    val questRepository: QuestRepository = QuestRepository(db)
    val workoutRepository: WorkoutRepository = WorkoutRepository(db)
    val shopRepository: ShopRepository = ShopRepository(db)
    val inventoryRepository: InventoryRepository = InventoryRepository(db)
    val friendRepository: FriendRepository = FriendRepository(db)
    val guildRepository: GuildRepository = GuildRepository(db)
    val pvpRepository: PvpRepository = PvpRepository(db, app.applicationContext)
    val adminRepository: AdminRepository = AdminRepository(db)

    private var sessionRestored = false

    /**
     * Khôi phục phiên đăng nhập khi mở màn hình chính (gọi từ MainActivity.onCreate).
     * newActivity = true khi Activity mới được tạo (không phải xoay màn hình), giống GameViewModel cũ được tạo mới.
     */
    fun restoreSession(newActivity: Boolean) {
        if (!newActivity && sessionRestored) return
        sessionRestored = true
        playerSession.isLoggedIn = false
        playerSession.toastMessage = null
        playerSession.lastReward = null
        playerSession.banDialogMessage = null
        playerSession.showQuestScrollDialog = false
        // Kiểm tra phiên đăng nhập đã lưu trong SharedPreferences
        val savedUserId = authRepository.getSavedUserId()
        if (savedUserId != -1) {
            val user = authRepository.getUserProfile(savedUserId)
            if (user != null) {
                if (user.isBanned) {
                    playerSession.isLoggedIn = false
                    playerSession.banDialogMessage = "⛔ TÀI KHOẢN ĐÃ BỊ KHÓA!\nLý do: " + (user.lockReason ?: "Vi phạm quy định hệ thống.") + "\nVui lòng liên hệ Quản trị viên để khiếu nại."
                } else {
                    playerSession.currentUserId = user.id
                    playerSession.name = user.username
                    playerSession.avatar = user.avatar
                    playerSession.role = user.role
                    playerSession.userStatus = user.status
                    playerSession.lockReason = user.lockReason
                    playerSession.isLoggedIn = true
                    playerSession.refresh()
                    val (_, canClaim) = questRepository.getWeeklyCheckInRewards(playerSession.currentUserId)
                    if (canClaim) {
                        playerSession.showQuestScrollDialog = true
                    }
                }
            } else {
                playerSession.isLoggedIn = false
            }
        } else {
            // Mặc định nạp tài khoản mẫu Hachimi nếu chưa đăng ký tài khoản riêng
            val defaultUser = authRepository.getUserProfile(1)
            if (defaultUser != null && !defaultUser.isBanned) {
                playerSession.currentUserId = 1
                playerSession.name = defaultUser.username
                playerSession.avatar = defaultUser.avatar
                playerSession.role = defaultUser.role
                playerSession.userStatus = defaultUser.status
                playerSession.lockReason = defaultUser.lockReason
                playerSession.isLoggedIn = true
                playerSession.refresh()
                val (_, canClaim) = questRepository.getWeeklyCheckInRewards(playerSession.currentUserId)
                if (canClaim) {
                    playerSession.showQuestScrollDialog = true
                }
            }
        }
    }

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        /** Lấy thực thể AppContainer duy nhất gắn với vòng đời Application. */
        fun from(app: Application): AppContainer {
            return instance ?: synchronized(this) {
                instance ?: AppContainer(app).also { instance = it }
            }
        }
    }
}
