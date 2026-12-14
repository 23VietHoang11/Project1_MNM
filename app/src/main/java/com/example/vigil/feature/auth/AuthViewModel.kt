package com.example.vigil.feature.auth

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vigil.core.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel quản lý trạng thái đăng nhập, đăng ký và đăng xuất tài khoản.
 * Tầng: ViewModel (feature/auth).
 * Tương tác với AuthRepository và cập nhật phiên dùng chung PlayerSession.
 */
class AuthViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.authRepository
    private val questRepo = container.questRepository

    var authErrorMessage by mutableStateOf<String?>(null)

    var banDialogMessage: String?
        get() = session.banDialogMessage
        set(value) {
            session.banDialogMessage = value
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

    /** Đăng nhập bằng tên tài khoản và mật khẩu, sau đó nạp hồ sơ và đồng bộ nền lên server. */
    fun login(username: String, password: String): Boolean {
        authErrorMessage = null
        banDialogMessage = null
        val (userId, msg) = repo.loginLocal(username, password)
        if (userId != null) {
            session.currentUserId = userId
            session.isLoggedIn = true
            repo.saveSession(userId, username)
            session.refresh()
            val (_, canClaim) = questRepo.getWeeklyCheckInRewards(session.currentUserId)
            if (canClaim) {
                session.showQuestScrollDialog = true
            }
            session.toastMessage = "Đăng nhập thành công! Chào ${session.name}! ⚔️"

            ioLaunch {
                val res = repo.syncLoginRemote(username, password)
                val remoteMsg = res.second
                if (!res.first && remoteMsg != null && remoteMsg.contains("KHÓA", ignoreCase = true)) {
                    repo.markUserBannedLocal(userId, remoteMsg)
                    withContext(Dispatchers.Main) {
                        banDialogMessage = remoteMsg
                        authErrorMessage = remoteMsg
                        session.isLoggedIn = false
                    }
                }
            }
            return true
        } else {
            if (msg.contains("KHÓA", ignoreCase = true) || msg.contains("⛔")) {
                banDialogMessage = msg
            }
            authErrorMessage = msg
            session.toastMessage = msg
            return false
        }
    }

    /** Đăng ký tài khoản mới, tự động đăng nhập và đồng bộ nền lên server. */
    fun register(username: String, password: String, chosenAvatar: String = "🧑‍🎤"): Boolean {
        authErrorMessage = null
        banDialogMessage = null
        val (success, msg) = repo.registerLocal(username, password, chosenAvatar)
        if (success) {
            // Tự động đăng nhập luôn sau khi đăng ký
            login(username, password)
            session.toastMessage = "Đăng ký thành công! Chào mừng hiệp sĩ $username! 🎉"
            ioLaunch {
                repo.syncRegisterRemote(username, password, chosenAvatar)
            }
            return true
        } else {
            authErrorMessage = msg
            session.toastMessage = msg
            return false
        }
    }

    /** Đăng nhập nhanh bằng tài khoản mẫu Hachimi để trải nghiệm. */
    fun loginAsDemo(): Boolean {
        return login("Hachimi", "123456")
    }

    /** Đăng xuất tài khoản hiện tại và xóa phiên đã lưu. */
    fun logout() {
        repo.clearSession()
        session.isLoggedIn = false
        session.toastMessage = "Đã đăng xuất tài khoản!"
    }
}
