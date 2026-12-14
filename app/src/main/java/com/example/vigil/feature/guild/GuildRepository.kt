package com.example.vigil.feature.guild

import com.example.vigil.data.VigilSqlDb
import com.example.vigil.model.Guild
import com.example.vigil.model.GuildBossInfo
import com.example.vigil.model.GuildInvitationEntry
import com.example.vigil.model.GuildJoinApplication
import com.example.vigil.model.GuildMember
import com.example.vigil.model.OutgoingGuildInvitation
import com.example.vigil.network.ApiClient

/**
 * Repository quản lý dữ liệu Bang Hội, thành viên, lời mời, đơn xin gia nhập và Boss Thế Giới Bang Hội.
 * Tầng: Repository (feature/guild).
 * Bảng SQLite: guilds, guild_members, guild_invitations, guild_join_requests, guild_boss, guild_boss_damage, users, user_inventory, items.
 * API Server: /api/guilds/... và /api/guild/boss/....
 * Nguồn dữ liệu chính: SQLite cục bộ (VigilSqlDb). Server (ApiClient) chỉ đồng bộ nền, không chặn giao diện.
 */
class GuildRepository(private val db: VigilSqlDb) {

    /** Lấy thông tin bang hội hiện tại của người chơi từ SQLite. */
    fun getUserGuild(userId: Int): Guild? = db.getUserGuild(userId)

    /** Lấy danh sách tất cả các bang hội kèm trạng thái đơn xin gia nhập từ SQLite. */
    fun getAllGuilds(userId: Int): List<Guild> = db.getAllGuilds(userId)

    /** Lấy danh sách thành viên trong một bang hội từ SQLite. */
    fun getGuildMembers(guildId: Int): List<GuildMember> = db.getGuildMembers(guildId)

    /** Lấy danh sách lời mời gia nhập bang hội gửi đến người chơi từ SQLite. */
    fun getIncomingGuildInvitations(userId: Int): List<GuildInvitationEntry> =
        db.getIncomingGuildInvitations(userId)

    /** Lấy danh sách lời mời gia nhập bang hội mà bang đã gửi đi từ SQLite. */
    fun getOutgoingGuildInvitations(guildId: Int): List<OutgoingGuildInvitation> =
        db.getOutgoingGuildInvitations(guildId)

    /** Lấy danh sách đơn xin gia nhập đang chờ duyệt của bang hội từ SQLite. */
    fun getPendingGuildApplicationsLocal(guildId: Int): List<GuildJoinApplication> =
        db.getPendingGuildApplications(guildId)

    /** Tải danh sách đơn xin gia nhập đang chờ duyệt từ máy chủ ở luồng nền. */
    fun fetchPendingGuildApplicationsRemote(guildId: Int): List<GuildJoinApplication> =
        ApiClient.getPendingGuildApplications(guildId)

    /** Lấy danh sách đơn xin gia nhập bang hội do chính người chơi gửi từ SQLite. */
    fun getMyPendingGuildApplications(userId: Int): List<GuildJoinApplication> =
        db.getMyPendingGuildApplications(userId)

    /** Tạo một bang hội mới trên SQLite cục bộ. */
    fun createGuildLocal(userId: Int, guildName: String, badge: String, slogan: String): Pair<Boolean, String> =
        db.createGuild(userId, guildName, badge, slogan)

    /** Gia nhập trực tiếp một bang hội trên SQLite cục bộ. */
    fun joinGuildLocal(userId: Int, guildId: Int): Pair<Boolean, String> =
        db.joinGuild(userId, guildId)

    /** Rời khỏi bang hội hiện tại trên SQLite cục bộ. */
    fun leaveGuildLocal(userId: Int): Pair<Boolean, String> =
        db.leaveGuild(userId)

    /** Cập nhật chức vụ (LEADER/VICE_LEADER/MEMBER) của thành viên trên SQLite. */
    fun updateGuildMemberRoleLocal(actorUserId: Int, targetUserId: Int, newRole: String): Pair<Boolean, String> =
        db.updateGuildMemberRole(actorUserId, targetUserId, newRole)

    /** Đồng bộ cập nhật chức vụ thành viên bang hội lên máy chủ ở luồng nền. */
    fun syncUpdateGuildMemberRoleRemote(actorUsername: String, targetUserId: Int, newRole: String): Boolean =
        ApiClient.updateGuildMemberRole(actorUsername, targetUserId, newRole)

    /** Đuổi một thành viên ra khỏi bang hội trên SQLite cục bộ. */
    fun kickGuildMemberLocal(actorUserId: Int, targetUserId: Int): Pair<Boolean, String> =
        db.kickGuildMember(actorUserId, targetUserId)

    /** Đồng bộ thao tác kick thành viên bang hội lên máy chủ ở luồng nền. */
    fun syncKickGuildMemberRemote(actorUsername: String, targetUserId: Int): Boolean =
        ApiClient.kickGuildMember(actorUsername, targetUserId)

    /** Gửi lời mời gia nhập bang hội tới người chơi khác trên SQLite cục bộ. */
    fun inviteToGuildLocal(inviterUserId: Int, inviteeUsername: String): Pair<Boolean, String> =
        db.inviteToGuild(inviterUserId, inviteeUsername)

    /** Đồng bộ lời mời gia nhập bang hội lên máy chủ ở luồng nền. */
    fun syncInviteToGuildRemote(inviterUsername: String, targetUsername: String, guildId: Int): Pair<Boolean, String?> =
        ApiClient.inviteToGuild(inviterUsername, targetUsername, guildId)

    /** Chấp nhận lời mời gia nhập bang hội trên SQLite cục bộ. */
    fun acceptGuildInvitationLocal(invitationId: Int, userId: Int): Pair<Boolean, String> =
        db.acceptGuildInvitation(invitationId, userId)

    /** Từ chối lời mời gia nhập bang hội trên SQLite cục bộ. */
    fun declineGuildInvitationLocal(invitationId: Int, userId: Int): Pair<Boolean, String> =
        db.declineGuildInvitation(invitationId, userId)

    /** Thu hồi lời mời gia nhập bang hội đã gửi trên SQLite cục bộ. */
    fun cancelGuildInvitationLocal(invitationId: Int, userId: Int): Boolean =
        db.cancelGuildInvitation(invitationId, userId)

    /** Gửi đơn xin gia nhập bang hội trên SQLite cục bộ. */
    fun applyToGuildLocal(userId: Int, guildId: Int): Pair<Boolean, String> =
        db.applyToGuild(userId, guildId)

    /** Đồng bộ đơn xin gia nhập bang hội lên máy chủ ở luồng nền. */
    fun syncApplyToGuildRemote(username: String, guildId: Int): Pair<Boolean, String?> =
        ApiClient.applyToGuild(username, guildId)

    /** Hủy đơn xin gia nhập bang hội theo mã bang trên SQLite cục bộ. */
    fun cancelGuildApplicationLocal(userId: Int, guildId: Int): Pair<Boolean, String> =
        db.cancelGuildApplication(userId, guildId)

    /** Hủy đơn xin gia nhập bang hội theo mã đơn trên SQLite cục bộ. */
    fun cancelGuildApplicationByIdLocal(userId: Int, applicationId: Int): Pair<Boolean, String> =
        db.cancelGuildApplicationById(userId, applicationId)

    /** Đồng bộ hủy đơn xin gia nhập bang hội lên máy chủ ở luồng nền. */
    fun syncCancelGuildApplicationRemote(username: String, guildId: Int?, applicationId: Int?): Pair<Boolean, String?> =
        ApiClient.cancelGuildApplication(username, guildId, applicationId)

    /** Chủ bang phê duyệt đơn xin gia nhập bang hội trên SQLite cục bộ. */
    fun approveGuildApplicationLocal(leaderUserId: Int, applicationId: Int): Pair<Boolean, String> =
        db.approveGuildApplication(leaderUserId, applicationId)

    /** Đồng bộ phê duyệt đơn xin gia nhập bang hội lên máy chủ ở luồng nền. */
    fun syncApproveGuildApplicationRemote(leaderUsername: String, applicationId: Int): Pair<Boolean, String?> =
        ApiClient.approveGuildApplication(leaderUsername, applicationId)

    /** Chủ bang từ chối đơn xin gia nhập bang hội trên SQLite cục bộ. */
    fun rejectGuildApplicationLocal(leaderUserId: Int, applicationId: Int): Pair<Boolean, String> =
        db.rejectGuildApplication(leaderUserId, applicationId)

    /** Đồng bộ từ chối đơn xin gia nhập bang hội lên máy chủ ở luồng nền. */
    fun syncRejectGuildApplicationRemote(leaderUsername: String, applicationId: Int): Pair<Boolean, String?> =
        ApiClient.rejectGuildApplication(leaderUsername, applicationId)

    /** Lấy thông tin Boss Thế Giới Bang Hội và bảng đóng góp sát thương từ SQLite. */
    fun getGuildBossInfoLocal(guildId: Int, userId: Int): GuildBossInfo? =
        db.getGuildBossInfo(guildId, userId)

    /** Tải thông tin Boss Thế Giới Bang Hội mới nhất từ máy chủ ở luồng nền. */
    fun fetchGuildBossRemote(guildId: Int, username: String): GuildBossInfo? =
        ApiClient.getGuildBoss(guildId, username)

    /** Ghi nhận đòn tấn công đóng góp sát thương lên Boss Bang Hội trên SQLite cục bộ. */
    fun attackGuildBossLocal(guildId: Int, userId: Int, damage: Int, reps: Int, exercise: String): Pair<Boolean, String> =
        db.attackGuildBoss(guildId, userId, damage, reps, exercise)

    /** Đồng bộ đòn tấn công Boss Bang Hội lên máy chủ ở luồng nền. */
    fun syncAttackGuildBossRemote(guildId: Int, username: String, damage: Int, reps: Int, exercise: String): Pair<Boolean, String?> =
        ApiClient.attackGuildBoss(guildId, username, damage, reps, exercise)

    /** Nhận phần thưởng chiến dịch sau khi hạ gục Boss Bang Hội trên SQLite cục bộ. */
    fun claimGuildBossRewardLocal(guildId: Int, userId: Int): Pair<Boolean, String> =
        db.claimGuildBossReward(guildId, userId)

    /** Đồng bộ nhận thưởng Boss Bang Hội lên máy chủ ở luồng nền. */
    fun syncClaimGuildBossRewardRemote(guildId: Int, username: String): Pair<Boolean, String?> =
        ApiClient.claimGuildBossReward(guildId, username)

    /** Triệu hồi Boss Bang Hội mới sau khi Boss cũ bị tiêu diệt trên SQLite cục bộ. */
    fun summonGuildBossLocal(guildId: Int): Pair<Boolean, String> =
        db.summonGuildBoss(guildId)

    /** Đồng bộ triệu hồi Boss Bang Hội mới lên máy chủ ở luồng nền. */
    fun syncSummonGuildBossRemote(guildId: Int, username: String): Pair<Boolean, String?> =
        ApiClient.summonGuildBoss(guildId, username)
}
