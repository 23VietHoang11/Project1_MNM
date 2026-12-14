package com.example.vigil.feature.guild

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.example.vigil.feature.friend.FriendViewModel
import com.example.vigil.feature.friend.FriendsTab
import com.example.vigil.feature.friend.WorldLeaderboardTab
import com.example.vigil.ui.BigButton
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.Quote
import com.example.vigil.ui.SectionLabel
import com.example.vigil.ui.VCard

/**
 * Màn hình Sảnh & Bang Hội gồm 4 tab: Bang hội, Boss Bang, Thế giới (BXH) và Bạn bè.
 * Tầng: Screen (feature/guild).
 * Phối hợp GuildViewModel và FriendViewModel, uỷ quyền tab BXH/Bạn bè sang feature/friend.
 */
@Composable
fun GuildScreen(
    nav: NavController? = null,
    vm: GuildViewModel = viewModel(),
    friendVm: FriendViewModel = viewModel()
) {
    val session = vm.session
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        vm.load()
        friendVm.load()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 16.dp)) {
        Text("Sảnh & Bang Hội", color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("Bang hội", "Boss Bang", "Thế giới", "Bạn bè").forEachIndexed { i, t ->
                Text(
                    t,
                    color = if (tab == i) C.Text else C.Muted,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (tab == i) C.Card else Color.Transparent)
                        .clickable { tab = i }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        when (tab) {
            0 -> {
                // BANG HỘI (Guilds)
                Spacer(Modifier.height(12.dp))

                val myGuild = vm.userGuild
                if (myGuild != null) {
                    val myRoleColor = when (myGuild.userRole) {
                        "LEADER" -> Color(0xFFFF4D4D)
                        "VICE_LEADER" -> Color(0xFF22C55E)
                        else -> Color(0xFF9CA3AF)
                    }
                    val myRoleLabel = when (myGuild.userRole) {
                        "LEADER" -> "👑 CHỦ BANG"
                        "VICE_LEADER" -> "🛡️ PHÓ BANG"
                        else -> "⚔️ THÀNH VIÊN"
                    }
                    // Hiển thị bang hội hiện tại của người chơi
                    VCard(border = C.Yellow) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(56.dp).clip(CircleShape).background(Color(0xFF2C2450)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(myGuild.badge, fontSize = 32.sp)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        myGuild.name,
                                        color = C.Text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        myRoleLabel,
                                        color = myRoleColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(myRoleColor.copy(alpha = 0.18f))
                                            .border(1.dp, myRoleColor.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Cấp ${myGuild.level} • Chủ bang: ", color = C.Muted, fontSize = 12.sp)
                                    Text(myGuild.leaderName, color = Color(0xFFFF4D4D), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                                if (myGuild.slogan.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Quote(myGuild.slogan)
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Chip("👥 ${myGuild.memberCount}/30 Thành viên", C.Purple)
                            Chip("🏋️ ${myGuild.totalReps} Tổng Reps", C.Green)
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(C.Orange)
                                    .clickable { vm.showInviteMemberDialog = true }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✉️ Mời hảo hữu", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            if (myGuild.isUserLeader) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF2A2438))
                                        .border(1.dp, Color(0xFF6B7280).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                        .clickable { vm.leaveGuild() }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Text("🔒 Không thể rời bang", color = Color(0xFF9CA3AF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF331C26))
                                        .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                        .clickable { vm.leaveGuild() }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text("🚪 Rời bang", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Danh sách đơn xin gia nhập bang hội cần phê duyệt (Dành cho Chủ Bang)
                    if (myGuild.isUserLeader && vm.pendingGuildApplications.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        SectionLabel("📋 Đơn xin gia nhập bang (${vm.pendingGuildApplications.size})")
                        vm.pendingGuildApplications.forEach { app ->
                            VCard(border = C.Yellow, modifier = Modifier.padding(bottom = 8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xFF2C2450)), contentAlignment = Alignment.Center) {
                                        Text(app.avatar, fontSize = 22.sp)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(app.username, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Text("Cấp ${app.level} • ${app.totalReps} Reps", color = C.Muted, fontSize = 12.sp)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(C.Green)
                                                .clickable { vm.approveGuildApplication(app.id) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text("✓ Duyệt", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF301C24))
                                                .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                                .clickable { vm.rejectGuildApplication(app.id) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text("✕ Từ chối", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    SectionLabel("Thành viên bang hội (${vm.guildMembers.size})")

                    vm.guildMembers.forEach { member ->
                        val memberRoleColor = when (member.role) {
                            "LEADER" -> Color(0xFFFF4D4D)      // Chủ bang: màu đỏ
                            "VICE_LEADER" -> Color(0xFF22C55E) // Phó bang: màu xanh lá
                            else -> Color(0xFF9CA3AF)          // Thành viên: màu xám
                        }
                        val memberRoleLabel = when (member.role) {
                            "LEADER" -> "👑 Chủ bang"
                            "VICE_LEADER" -> "🛡️ Phó bang"
                            else -> "⚔️ Thành viên"
                        }
                        val canLeaderManage = myGuild.isUserLeader && member.userId != session.currentUserId
                        val canViceKick = myGuild.isUserViceLeader && member.role == "MEMBER" && member.userId != session.currentUserId

                        VCard(
                            border = if (member.role == "LEADER") Color(0xFFFF4D4D).copy(alpha = 0.45f)
                            else if (member.role == "VICE_LEADER") Color(0xFF22C55E).copy(alpha = 0.45f)
                            else C.Border,
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF26214B))
                                            .border(1.5.dp, memberRoleColor.copy(alpha = 0.7f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(member.avatar, fontSize = 20.sp)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                member.username,
                                                color = memberRoleColor,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                memberRoleLabel,
                                                color = memberRoleColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(memberRoleColor.copy(alpha = 0.15f))
                                                    .border(1.dp, memberRoleColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text("Cấp ${member.level} • ${member.totalReps} reps", color = C.Muted, fontSize = 12.sp)
                                    }
                                    if (canViceKick) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF3B1822))
                                                .border(1.dp, Color(0xFFFF4D4D).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                                .clickable { vm.kickGuildMember(member.userId) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text("🚫 Kick", color = Color(0xFFFF6B6B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (canLeaderManage) {
                                    Spacer(Modifier.height(10.dp))
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (member.role == "VICE_LEADER") {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF262936))
                                                    .border(1.dp, Color(0xFF9CA3AF).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                                    .clickable { vm.updateGuildMemberRole(member.userId, "MEMBER") }
                                                    .padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("⬇️ Hạ Thành Viên", color = Color(0xFFD1D5DB), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF143325))
                                                    .border(1.dp, Color(0xFF22C55E).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                                    .clickable { vm.updateGuildMemberRole(member.userId, "VICE_LEADER") }
                                                    .padding(vertical = 7.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("🛡️ Phong Phó Bang", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF3A1820))
                                                .border(1.dp, Color(0xFFFF4D4D).copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                                                .clickable { vm.updateGuildMemberRole(member.userId, "LEADER") }
                                                .padding(vertical = 7.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("👑 Phong Chủ Bang", color = Color(0xFFFF6B6B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }

                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF2D161E))
                                                .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                                .clickable { vm.kickGuildMember(member.userId) }
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("🚫 Kick", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (vm.outgoingGuildInvitations.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        SectionLabel("Lời mời đã gửi (${vm.outgoingGuildInvitations.size})")
                        vm.outgoingGuildInvitations.forEach { inv ->
                            VCard(Modifier.padding(bottom = 8.dp)) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(38.dp).clip(CircleShape).background(Color(0xFF26214B)), contentAlignment = Alignment.Center) {
                                        Text(inv.inviteeAvatar, fontSize = 18.sp)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(inv.inviteeName, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Cấp ${inv.inviteeLevel} • Đang chờ chấp nhận...", color = C.Yellow, fontSize = 11.sp)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF301C24))
                                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                            .clickable { vm.cancelGuildInvitation(inv.id) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("Thu hồi", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Lời mời gia nhập bang hội gửi tới người chơi (Pending)
                    if (vm.incomingGuildInvitations.isNotEmpty()) {
                        SectionLabel("Lời mời gia nhập bang hội (${vm.incomingGuildInvitations.size})")
                        vm.incomingGuildInvitations.forEach { inv ->
                            VCard(border = C.Yellow, modifier = Modifier.padding(bottom = 10.dp)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0xFF2C2450)), contentAlignment = Alignment.Center) {
                                        Text(inv.guildBadge, fontSize = 28.sp)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(inv.guildName, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                        Text("Cấp ${inv.guildLevel} • ${inv.guildMemberCount}/30 thành viên", color = C.Muted, fontSize = 12.sp)
                                        Text("Người mời: ${inv.inviterName} ${inv.inviterAvatar}", color = C.Purple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        if (inv.guildSlogan.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Quote(inv.guildSlogan)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(C.Green)
                                            .clickable { vm.acceptGuildInvitation(inv.id) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("✓ Gia nhập", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF301C24))
                                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                            .clickable { vm.declineGuildInvitation(inv.id) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("✕ Từ chối", color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    // Chưa có bang hội: Nút tạo bang + Danh sách bang để gia nhập
                    VCard {
                        Text("BẠN CHƯA CÓ BANG HỘI", color = C.Yellow, fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                        Text("Tạo bang hội của riêng bạn để tập hợp hảo hữu, hoặc gia nhập các bang hội bên dưới!", color = C.Muted)
                        Spacer(Modifier.height(12.dp))
                        BigButton("👑 Thành lập bang hội của riêng bạn", C.Yellow, Color.Black) {
                            vm.showCreateGuildDialog = true
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    SectionLabel("Danh sách bang hội (${vm.allGuilds.size})")

                    vm.allGuilds.forEach { g ->
                        VCard(Modifier.padding(bottom = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(g.badge, fontSize = 32.sp, modifier = Modifier.padding(end = 12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(g.name, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                    Text("Cấp ${g.level} · ${g.memberCount}/30 thành viên · Chủ: ${g.leaderName}", color = C.Muted, fontSize = 12.sp)
                                    if (g.slogan.isNotBlank()) Quote(g.slogan)
                                }
                                if (g.isHasPendingApplication) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("⏳ Chờ duyệt", color = C.Yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFF331C26))
                                                .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                                .clickable { vm.cancelGuildApplication(g.id) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Hủy đơn", color = Color(0xFFFCA5A5), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(C.Purple)
                                            .clickable { vm.applyToGuild(g.id) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        Text("Xin vào", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                // BOSS THẾ GIỚI BANG HỘI (Guild World Boss Raid)
                GuildWorldBossTab(vm = vm, nav = nav, onGoToGuildTab = { tab = 0 })
            }
            2 -> {
                // THẾ GIỚI - BẢNG XẾP HẠNG (World Leaderboard)
                WorldLeaderboardTab(vm = friendVm)
            }
            else -> {
                // BẠN BÈ (Friends system)
                FriendsTab(
                    vm = friendVm,
                    hasGuild = vm.userGuild != null,
                    onInviteToGuild = { username -> vm.inviteToGuild(username) }
                )
            }
        }
        Spacer(Modifier.height(90.dp))
    }

    if (vm.showCreateGuildDialog) {
        CreateGuildDialog(vm = vm) {
            vm.showCreateGuildDialog = false
        }
    }

    if (vm.showInviteMemberDialog) {
        InviteGuildMemberDialog(vm = vm, friendsList = friendVm.friendsList) {
            vm.showInviteMemberDialog = false
        }
    }

    if (vm.showGuildBossExerciseDialog) {
        GuildBossExerciseDialog(
            onDismiss = { vm.showGuildBossExerciseDialog = false },
            onSelectExercise = { ex ->
                vm.showGuildBossExerciseDialog = false
                nav?.navigate("workout/guild_boss/${ex.name}")
            }
        )
    }
}
