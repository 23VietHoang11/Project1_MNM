package com.example.vigil.feature.friend

import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.FriendProfile
import com.example.vigil.model.FriendRequestEntry
import com.example.vigil.model.LeaderboardEntry
import com.example.vigil.network.ApiClient

/**
 * Repository quản lý dữ liệu Bạn Bè, Lời Mời Kết Bạn và Bảng Xếp Hạng Thế Giới.
 * Tầng: Repository (feature/friend).
 * Bảng SQLite: friends, friend_requests, users, user_inventory, items.
 * API Server: POST /api/friends/request, POST /api/friends/respond, DELETE /api/friends/remove.
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) chỉ đồng bộ nền, không chặn giao diện.
 */
class FriendRepository(private val db: VigilSqlDb) {

    /** Lấy danh sách bạn bè hiện tại của người chơi từ SQLite. */
    fun getFriends(userId: Int): List<FriendProfile> = db.getFriends(userId)

    /** Lấy danh sách lời mời kết bạn gửi đến người chơi từ SQLite. */
    fun getIncomingFriendRequests(userId: Int): List<FriendRequestEntry> =
        db.getIncomingFriendRequests(userId)

    /** Lấy danh sách lời mời kết bạn người chơi đã gửi đi từ SQLite. */
    fun getOutgoingFriendRequests(userId: Int): List<FriendRequestEntry> =
        db.getOutgoingFriendRequests(userId)

    /** Lấy bảng xếp hạng thế giới sắp xếp theo tiêu chí (CP, LEVEL, REPS, STREAK). */
    fun getLeaderboard(userId: Int, sortBy: String): List<LeaderboardEntry> =
        db.getLeaderboard(userId, sortBy)

    /** Gửi lời mời kết bạn theo tên người chơi trên SQLite cục bộ. */
    fun sendFriendRequestLocal(userId: Int, targetUsername: String): Pair<Boolean, String> =
        db.sendFriendRequest(userId, targetUsername)

    /** Đồng bộ lời mời kết bạn lên máy chủ ở luồng nền. */
    fun syncSendFriendRequestRemote(username: String, targetUsername: String): Pair<Boolean, String?> =
        ApiClient.sendFriendRequest(username, targetUsername)

    /** Chấp nhận lời mời kết bạn trên SQLite cục bộ. */
    fun acceptFriendRequestLocal(requestId: Int, userId: Int): Pair<Boolean, String> =
        db.acceptFriendRequest(requestId, userId)

    /** Từ chối lời mời kết bạn trên SQLite cục bộ. */
    fun declineFriendRequestLocal(requestId: Int, userId: Int): Pair<Boolean, String> =
        db.declineFriendRequest(requestId, userId)

    /** Đồng bộ phản hồi lời mời kết bạn (accept/decline) lên máy chủ ở luồng nền. */
    fun syncRespondFriendRequestRemote(username: String, requestId: Int, action: String): Boolean =
        ApiClient.respondFriendRequest(username, requestId, action)

    /** Thu hồi lời mời kết bạn đã gửi trên SQLite cục bộ. */
    fun cancelFriendRequestLocal(requestId: Int, userId: Int): Boolean =
        db.cancelFriendRequest(requestId, userId)

    /** Hủy kết bạn hai chiều trên SQLite cục bộ. */
    fun removeFriendLocal(userId: Int, friendId: Int): Boolean =
        db.removeFriend(userId, friendId)

    /** Đồng bộ thao tác hủy kết bạn lên máy chủ ở luồng nền. */
    fun syncRemoveFriendRemote(username: String, friendUsername: String): Boolean =
        ApiClient.removeFriend(username, friendUsername)
}
