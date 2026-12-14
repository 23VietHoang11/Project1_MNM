package com.example.vigil.feature.auth

import android.content.SharedPreferences
import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.UserProfile
import com.example.vigil.network.ApiClient

/**
 * Repository xử lý xác thực đăng nhập, đăng ký và lưu phiên đăng nhập người chơi.
 * Tầng: Repository (feature/auth).
 * Bảng SQLite: users, user_inventory (kết hợp SharedPreferences vigil_auth).
 * API Server: POST /api/auth/login, POST /api/auth/register.
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) chỉ đồng bộ nền, không chặn giao diện.
 */
class AuthRepository(
    private val db: VigilSqlDb,
    private val prefs: SharedPreferences
) {

    /** Lấy ID người chơi đã lưu trong SharedPreferences (-1 nếu chưa đăng nhập). */
    fun getSavedUserId(): Int = prefs.getInt("logged_in_user_id", -1)

    /** Lưu ID và tên tài khoản người chơi vào SharedPreferences sau khi đăng nhập. */
    fun saveSession(userId: Int, username: String) {
        prefs.edit().putInt("logged_in_user_id", userId).putString("username", username).apply()
    }

    /** Xóa phiên đăng nhập đã lưu trong SharedPreferences khi đăng xuất. */
    fun clearSession() {
        prefs.edit().remove("logged_in_user_id").remove("username").apply()
    }

    /** Lấy hồ sơ tài khoản người chơi theo ID từ SQLite. */
    fun getUserProfile(userId: Int): UserProfile? = db.getUserProfile(userId)

    /** Kiểm tra đăng nhập tài khoản trên SQLite cục bộ. */
    fun loginLocal(username: String, password: String): Pair<Int?, String> = db.loginUser(username, password)

    /** Đăng ký tài khoản mới vào SQLite cục bộ. */
    fun registerLocal(username: String, password: String, avatar: String): Pair<Boolean, String> =
        db.registerUser(username, password, avatar)

    /** Cập nhật trạng thái khóa tài khoản trong SQLite khi server báo bị khóa. */
    fun markUserBannedLocal(userId: Int, reason: String) {
        db.updateUserStatus(userId, 0, reason)
    }

    /** Đồng bộ đăng nhập nền lên máy chủ để kiểm tra trạng thái tài khoản. */
    fun syncLoginRemote(username: String, password: String): Pair<Boolean, String?> =
        ApiClient.login(username, password)

    /** Đồng bộ tài khoản đăng ký mới lên máy chủ ở luồng nền. */
    fun syncRegisterRemote(username: String, password: String, avatar: String): Pair<Boolean, String?> =
        ApiClient.register(username, password, avatar)
}
