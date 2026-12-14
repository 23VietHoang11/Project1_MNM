package com.example.vigil.feature.guild

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.vigil.core.AppContainer
import com.example.vigil.model.Guild
import com.example.vigil.model.GuildBossInfo
import com.example.vigil.model.GuildInvitationEntry
import com.example.vigil.model.GuildJoinApplication
import com.example.vigil.model.GuildMember
import com.example.vigil.model.OutgoingGuildInvitation
import com.example.vigil.pose.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ViewModel quản lý toàn bộ trạng thái Bang Hội, lời mời, đơn xin gia nhập và Boss Thế Giới Bang Hội.
 * Tầng: ViewModel (feature/guild).
 * Gọi GuildRepository và cập nhật PlayerSession khi các hành động bang hội làm thay đổi tài sản/trạng thái.
 */
class GuildViewModel(app: Application) : AndroidViewModel(app) {
    private val container = AppContainer.from(app)
    val session = container.playerSession
    private val repo = container.guildRepository

    var userGuild by mutableStateOf<Guild?>(null)
    var allGuilds by mutableStateOf<List<Guild>>(emptyList())
    var guildMembers by mutableStateOf<List<GuildMember>>(emptyList())
    var incomingGuildInvitations by mutableStateOf<List<GuildInvitationEntry>>(emptyList())
    var outgoingGuildInvitations by mutableStateOf<List<OutgoingGuildInvitation>>(emptyList())
    var showCreateGuildDialog by mutableStateOf(false)
    var showInviteMemberDialog by mutableStateOf(false)
    var pendingGuildApplications by mutableStateOf<List<GuildJoinApplication>>(emptyList())
    var myPendingGuildApplications by mutableStateOf<List<GuildJoinApplication>>(emptyList())
    var guildBossInfo by mutableStateOf<GuildBossInfo?>(null)
    var showGuildBossExerciseDialog by mutableStateOf(false)

    private fun ioLaunch(block: suspend kotlinx.coroutines.CoroutineScope.() -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                block()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /** Nạp lại thông tin bang hội, danh sách bang, thành viên, lời mời, đơn xin gia nhập và Boss Bang Hội. */
    fun load() {
        val userId = session.currentUserId
        userGuild = repo.getUserGuild(userId)
        allGuilds = repo.getAllGuilds(userId)
        guildMembers = if (userGuild != null) repo.getGuildMembers(userGuild!!.id) else emptyList()
        incomingGuildInvitations = repo.getIncomingGuildInvitations(userId)
        outgoingGuildInvitations = if (userGuild != null) repo.getOutgoingGuildInvitations(userGuild!!.id) else emptyList()
        pendingGuildApplications = if (userGuild != null && userGuild!!.isUserLeader) {
            repo.getPendingGuildApplicationsLocal(userGuild!!.id)
        } else {
            emptyList()
        }
        myPendingGuildApplications = repo.getMyPendingGuildApplications(userId)

        if (userGuild != null && userGuild!!.isUserLeader) {
            val leaderGuildId = userGuild!!.id
            ioLaunch {
                val remoteApps = repo.fetchPendingGuildApplicationsRemote(leaderGuildId)
                if (remoteApps.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        pendingGuildApplications = remoteApps
                    }
                }
            }
        }

        loadGuildBoss()
    }

    /** Thành lập bang hội mới với tên, biểu tượng và khẩu hiệu. */
    fun createGuild(guildName: String, badge: String, slogan: String): Boolean {
        val (success, msg) = repo.createGuildLocal(session.currentUserId, guildName, badge, slogan)
        session.toastMessage = msg
        if (success) {
            userGuild = repo.getUserGuild(session.currentUserId)
            allGuilds = repo.getAllGuilds(session.currentUserId)
            if (userGuild != null) {
                guildMembers = repo.getGuildMembers(userGuild!!.id)
                outgoingGuildInvitations = repo.getOutgoingGuildInvitations(userGuild!!.id)
            }
            showCreateGuildDialog = false
            return true
        }
        return false
    }

    /** Gia nhập một bang hội theo mã bang. */
    fun joinGuild(guildId: Int): Boolean {
        val (success, msg) = repo.joinGuildLocal(session.currentUserId, guildId)
        session.toastMessage = msg
        if (success) {
            userGuild = repo.getUserGuild(session.currentUserId)
            allGuilds = repo.getAllGuilds(session.currentUserId)
            if (userGuild != null) {
                guildMembers = repo.getGuildMembers(userGuild!!.id)
                outgoingGuildInvitations = repo.getOutgoingGuildInvitations(userGuild!!.id)
            }
            incomingGuildInvitations = repo.getIncomingGuildInvitations(session.currentUserId)
            return true
        }
        return false
    }

    /** Rời khỏi bang hội hiện tại của người chơi. */
    fun leaveGuild(): Boolean {
        val (success, msg) = repo.leaveGuildLocal(session.currentUserId)
        session.toastMessage = msg
        if (success) {
            userGuild = null
            guildMembers = emptyList()
            outgoingGuildInvitations = emptyList()
            allGuilds = repo.getAllGuilds(session.currentUserId)
            incomingGuildInvitations = repo.getIncomingGuildInvitations(session.currentUserId)
            return true
        }
        return false
    }

    /** Cập nhật chức vụ cho thành viên trong bang hội và đồng bộ nền lên server. */
    fun updateGuildMemberRole(targetUserId: Int, newRole: String): Boolean {
        val (success, msg) = repo.updateGuildMemberRoleLocal(session.currentUserId, targetUserId, newRole)
        session.toastMessage = msg
        if (success) {
            userGuild = repo.getUserGuild(session.currentUserId)
            allGuilds = repo.getAllGuilds(session.currentUserId)
            if (userGuild != null) {
                guildMembers = repo.getGuildMembers(userGuild!!.id)
                pendingGuildApplications = repo.getPendingGuildApplicationsLocal(userGuild!!.id)
            }
            ioLaunch {
                repo.syncUpdateGuildMemberRoleRemote(session.name, targetUserId, newRole)
            }
            return true
        }
        return false
    }

    /** Đuổi một thành viên ra khỏi bang hội và đồng bộ nền lên server. */
    fun kickGuildMember(targetUserId: Int): Boolean {
        val (success, msg) = repo.kickGuildMemberLocal(session.currentUserId, targetUserId)
        session.toastMessage = msg
        if (success) {
            userGuild = repo.getUserGuild(session.currentUserId)
            allGuilds = repo.getAllGuilds(session.currentUserId)
            if (userGuild != null) {
                guildMembers = repo.getGuildMembers(userGuild!!.id)
            }
            ioLaunch {
                repo.syncKickGuildMemberRemote(session.name, targetUserId)
            }
            return true
        }
        return false
    }

    /** Gửi lời mời gia nhập bang hội tới một người chơi theo tên tài khoản. */
    fun inviteToGuild(inviteeUsername: String): Boolean {
        val (success, msg) = repo.inviteToGuildLocal(session.currentUserId, inviteeUsername)
        session.toastMessage = msg
        if (success) {
            if (userGuild != null) {
                outgoingGuildInvitations = repo.getOutgoingGuildInvitations(userGuild!!.id)
                val guildId = userGuild!!.id
                ioLaunch {
                    repo.syncInviteToGuildRemote(session.name, inviteeUsername.trim(), guildId)
                }
            }
            showInviteMemberDialog = false
            return true
        }
        return false
    }

    /** Chấp nhận lời mời gia nhập bang hội. */
    fun acceptGuildInvitation(invitationId: Int): Boolean {
        val (success, msg) = repo.acceptGuildInvitationLocal(invitationId, session.currentUserId)
        session.toastMessage = msg
        if (success) {
            userGuild = repo.getUserGuild(session.currentUserId)
            allGuilds = repo.getAllGuilds(session.currentUserId)
            if (userGuild != null) {
                guildMembers = repo.getGuildMembers(userGuild!!.id)
                outgoingGuildInvitations = repo.getOutgoingGuildInvitations(userGuild!!.id)
            }
            incomingGuildInvitations = repo.getIncomingGuildInvitations(session.currentUserId)
            return true
        }
        return false
    }

    /** Từ chối lời mời gia nhập bang hội. */
    fun declineGuildInvitation(invitationId: Int): Boolean {
        val (success, msg) = repo.declineGuildInvitationLocal(invitationId, session.currentUserId)
        session.toastMessage = msg
        if (success) {
            incomingGuildInvitations = repo.getIncomingGuildInvitations(session.currentUserId)
            return true
        }
        return false
    }

    /** Thu hồi lời mời gia nhập bang hội đã gửi đi. */
    fun cancelGuildInvitation(invitationId: Int): Boolean {
        val success = repo.cancelGuildInvitationLocal(invitationId, session.currentUserId)
        if (success) {
            session.toastMessage = "Đã thu hồi lời mời gia nhập bang."
            if (userGuild != null) {
                outgoingGuildInvitations = repo.getOutgoingGuildInvitations(userGuild!!.id)
            }
            return true
        }
        return false
    }

    /** Gửi đơn xin gia nhập một bang hội và đồng bộ nền lên server. */
    fun applyToGuild(guildId: Int): Boolean {
        val (success, msg) = repo.applyToGuildLocal(session.currentUserId, guildId)
        session.toastMessage = msg
        if (success) {
            allGuilds = repo.getAllGuilds(session.currentUserId)
            myPendingGuildApplications = repo.getMyPendingGuildApplications(session.currentUserId)
            ioLaunch {
                repo.syncApplyToGuildRemote(session.name, guildId)
            }
            return true
        }
        return false
    }

    /** Hủy đơn xin gia nhập bang hội theo mã bang và đồng bộ nền lên server. */
    fun cancelGuildApplication(guildId: Int): Boolean {
        val (success, msg) = repo.cancelGuildApplicationLocal(session.currentUserId, guildId)
        session.toastMessage = msg
        if (success) {
            allGuilds = repo.getAllGuilds(session.currentUserId)
            myPendingGuildApplications = repo.getMyPendingGuildApplications(session.currentUserId)
            ioLaunch {
                repo.syncCancelGuildApplicationRemote(session.name, guildId, null)
            }
            return true
        }
        return false
    }

    /** Hủy đơn xin gia nhập bang hội theo mã đơn và đồng bộ nền lên server. */
    fun cancelGuildApplicationById(applicationId: Int): Boolean {
        val (success, msg) = repo.cancelGuildApplicationByIdLocal(session.currentUserId, applicationId)
        session.toastMessage = msg
        if (success) {
            allGuilds = repo.getAllGuilds(session.currentUserId)
            myPendingGuildApplications = repo.getMyPendingGuildApplications(session.currentUserId)
            ioLaunch {
                repo.syncCancelGuildApplicationRemote(session.name, null, applicationId)
            }
            return true
        }
        return false
    }

    /** Chủ bang phê duyệt đơn xin gia nhập bang hội và làm mới dữ liệu. */
    fun approveGuildApplication(applicationId: Int): Boolean {
        val (success, msg) = repo.approveGuildApplicationLocal(session.currentUserId, applicationId)
        session.toastMessage = msg
        if (success) {
            session.refresh()
            load()
            ioLaunch {
                repo.syncApproveGuildApplicationRemote(session.name, applicationId)
            }
            return true
        }
        return false
    }

    /** Chủ bang từ chối đơn xin gia nhập bang hội và đồng bộ nền lên server. */
    fun rejectGuildApplication(applicationId: Int): Boolean {
        val (success, msg) = repo.rejectGuildApplicationLocal(session.currentUserId, applicationId)
        session.toastMessage = msg
        if (success) {
            if (userGuild != null) {
                pendingGuildApplications = repo.getPendingGuildApplicationsLocal(userGuild!!.id)
            }
            ioLaunch {
                repo.syncRejectGuildApplicationRemote(session.name, applicationId)
            }
            return true
        }
        return false
    }

    /** Nạp thông tin Boss Thế Giới Bang Hội từ SQLite và cập nhật nền từ server. */
    fun loadGuildBoss() {
        val bossGuildId = userGuild?.id ?: 1
        guildBossInfo = repo.getGuildBossInfoLocal(bossGuildId, session.currentUserId)
        ioLaunch {
            val remoteBoss = repo.fetchGuildBossRemote(bossGuildId, session.name)
            if (remoteBoss != null) {
                withContext(Dispatchers.Main) {
                    guildBossInfo = remoteBoss
                }
            }
        }
    }

    /** Đóng góp sát thương lên Boss Thế Giới Bang Hội sau buổi tập AI. */
    fun attackGuildBoss(score: Int, exercise: Exercise, damageDealt: Int) {
        val bossGuildId = userGuild?.id ?: 1
        val (success, msg) = repo.attackGuildBossLocal(bossGuildId, session.currentUserId, damageDealt, score, exercise.name)
        session.toastMessage = msg
        session.refresh()
        load()
        ioLaunch {
            repo.syncAttackGuildBossRemote(bossGuildId, session.name, damageDealt, score, exercise.name)
            loadGuildBoss()
        }
    }

    /** Nhận phần thưởng chiến dịch khi Boss Bang Hội đã bị hạ gục. */
    fun claimGuildBossReward(): Boolean {
        val bossGuildId = userGuild?.id ?: 1
        val (success, msg) = repo.claimGuildBossRewardLocal(bossGuildId, session.currentUserId)
        session.toastMessage = msg
        if (success) {
            session.refresh()
            load()
            ioLaunch {
                repo.syncClaimGuildBossRewardRemote(bossGuildId, session.name)
                loadGuildBoss()
            }
            return true
        }
        return false
    }

    /** Chủ bang triệu hồi Boss Thế Giới mới sau khi Boss cũ đã bị tiêu diệt. */
    fun summonNewGuildBoss(): Boolean {
        val bossGuildId = userGuild?.id ?: 1
        val (success, msg) = repo.summonGuildBossLocal(bossGuildId)
        session.toastMessage = msg
        if (success) {
            loadGuildBoss()
            ioLaunch {
                repo.syncSummonGuildBossRemote(bossGuildId, session.name)
                loadGuildBoss()
            }
            return true
        }
        return false
    }
}
