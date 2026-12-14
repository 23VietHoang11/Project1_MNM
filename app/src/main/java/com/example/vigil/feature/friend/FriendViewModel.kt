package com.example.vigil.feature.friend

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vigil.core.AppContainer
import com.example.vigil.model.FriendProfile
import com.example.vigil.model.FriendRequestEntry
import com.example.vigil.model.LeaderboardEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * ViewModel quản lý trạng thái Bạn Bè, Lời Mời Kết Bạn và Bảng Xếp Hạng Thế Giới.
 * Tầng: ViewModel (feature/friend).
 * Gọi FriendRepository và thông báo kết quả qua PlayerSession.
 */
class FriendViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.friendRepository

    var friendsList by mutableStateOf<List<FriendProfile>>(emptyList())
    var incomingFriendRequests by mutableStateOf<List<FriendRequestEntry>>(emptyList())
    var outgoingFriendRequests by mutableStateOf<List<FriendRequestEntry>>(emptyList())
    var leaderboardList by mutableStateOf<List<LeaderboardEntry>>(emptyList())
    /** Kiểu sắp xếp bảng xếp hạng, lưu ở PlayerSession để không bị mất khi chuyển tab. */
    var leaderboardSortBy: String
        get() = session.leaderboardSortBy
        set(value) { session.leaderboardSortBy = value }

    init {
        if (session.isLoggedIn) {
            load()
        }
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

    /** Nạp lại danh sách bạn bè, lời mời kết bạn và bảng xếp hạng thế giới từ SQLite. */
    fun load() {
        val userId = session.currentUserId
        friendsList = repo.getFriends(userId)
        incomingFriendRequests = repo.getIncomingFriendRequests(userId)
        outgoingFriendRequests = repo.getOutgoingFriendRequests(userId)
        leaderboardList = repo.getLeaderboard(userId, leaderboardSortBy)
    }

    /** Gửi lời mời kết bạn tới một người chơi theo tên tài khoản. */
    fun sendFriendRequest(friendUsername: String): Boolean {
        if (friendUsername.isBlank()) {
            session.toastMessage = "Vui lòng nhập tên người chơi!"
            return false
        }
        val (success, msg) = repo.sendFriendRequestLocal(session.currentUserId, friendUsername.trim())
        session.toastMessage = msg
        if (success) {
            load()
            ioLaunch {
                repo.syncSendFriendRequestRemote(session.name, friendUsername.trim())
            }
            return true
        }
        return false
    }

    /** Hàm bí danh gọi gửi lời mời kết bạn theo tên người chơi. */
    fun addFriend(friendUsername: String): Boolean = sendFriendRequest(friendUsername)

    /** Chấp nhận một lời mời kết bạn đến và làm mới danh sách. */
    fun acceptFriendRequest(requestId: Int): Boolean {
        val (success, msg) = repo.acceptFriendRequestLocal(requestId, session.currentUserId)
        session.toastMessage = msg
        if (success) {
            load()
            ioLaunch {
                repo.syncRespondFriendRequestRemote(session.name, requestId, "accept")
            }
            return true
        }
        return false
    }

    /** Từ chối một lời mời kết bạn đến và đồng bộ nền lên máy chủ. */
    fun declineFriendRequest(requestId: Int): Boolean {
        val (success, msg) = repo.declineFriendRequestLocal(requestId, session.currentUserId)
        session.toastMessage = msg
        if (success) {
            incomingFriendRequests = repo.getIncomingFriendRequests(session.currentUserId)
            ioLaunch {
                repo.syncRespondFriendRequestRemote(session.name, requestId, "decline")
            }
            return true
        }
        return false
    }

    /** Thu hồi lời mời kết bạn đã gửi đi trước đó. */
    fun cancelFriendRequest(requestId: Int): Boolean {
        val success = repo.cancelFriendRequestLocal(requestId, session.currentUserId)
        if (success) {
            session.toastMessage = "Đã thu hồi lời mời kết bạn."
            outgoingFriendRequests = repo.getOutgoingFriendRequests(session.currentUserId)
            leaderboardList = repo.getLeaderboard(session.currentUserId, leaderboardSortBy)
            return true
        }
        return false
    }

    /** Hủy kết bạn với một người chơi và đồng bộ nền lên máy chủ. */
    fun removeFriend(friendId: Int, friendUsername: String): Boolean {
        val success = repo.removeFriendLocal(session.currentUserId, friendId)
        if (success) {
            session.toastMessage = "Đã hủy kết bạn với $friendUsername"
            friendsList = repo.getFriends(session.currentUserId)
            leaderboardList = repo.getLeaderboard(session.currentUserId, leaderboardSortBy)
            ioLaunch {
                repo.syncRemoveFriendRemote(session.name, friendUsername)
            }
            return true
        }
        return false
    }

    /** Đổi tiêu chí sắp xếp Bảng Xếp Hạng Thế Giới (CP, LEVEL, REPS, STREAK). */
    fun setLeaderboardFilter(sortBy: String) {
        leaderboardSortBy = sortBy
        leaderboardList = repo.getLeaderboard(session.currentUserId, sortBy)
    }

    /** Gửi thông báo cổ vũ tinh thần tới một người bạn. */
    fun cheerFriend(friendUsername: String) {
        session.toastMessage = "Đã gửi lời cổ vũ tới $friendUsername! 💪 Hăng hái lên nào!"
    }
}
