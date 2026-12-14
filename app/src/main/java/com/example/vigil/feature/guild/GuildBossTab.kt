package com.example.vigil.feature.guild

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.vigil.ui.C
import com.example.vigil.ui.SectionLabel
import com.example.vigil.ui.VCard
import java.util.Locale

/**
 * Tab Boss Thế Giới Bang Hội (GuildWorldBossTab) hiển thị thanh máu Boss, phần thưởng và bảng vàng sát thương.
 * Tầng: Screen / Tab (feature/guild).
 * Lấy thông tin Boss Bang Hội và gọi hành động qua GuildViewModel.
 */
@Composable
fun GuildWorldBossTab(
    vm: GuildViewModel,
    nav: NavController?,
    onGoToGuildTab: () -> Unit
) {
    val myGuild = vm.userGuild
    if (myGuild == null) {
        Spacer(Modifier.height(20.dp))
        VCard(border = C.Purple) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("🐉", fontSize = 56.sp)
                Spacer(Modifier.height(10.dp))
                Text("SIÊU TRÙM THẾ GIỚI BANG HỘI", color = C.Yellow, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Boss Thế Giới là chiến dịch quy mô lớn dành riêng cho các Bang Hội. Toàn bộ anh em trong bang cùng hợp lực tập luyện (Squat, Hít đất, Gập bụng, Plank) qua camera AI để dồn sát thương hạ gục Boss và nhận trang bị Thần Thoại!",
                    color = C.Muted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(18.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(C.Purple)
                        .clickable { onGoToGuildTab() }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text("🛡️ Gia nhập Bang Hội ngay", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
        return
    }

    val bossInfo = vm.guildBossInfo
    val boss = bossInfo?.boss

    if (boss == null) {
        Spacer(Modifier.height(24.dp))
        VCard(border = C.Purple) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("⚔️", fontSize = 48.sp)
                Spacer(Modifier.height(8.dp))
                Text("Đang tải dữ liệu Boss Bang Hội...", color = C.Text, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(C.Purple)
                        .clickable { vm.loadGuildBoss() }
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                ) {
                    Text("Tải lại", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
        return
    }

    Spacer(Modifier.height(8.dp))

    // 1. Thẻ Boss chính (Boss Showcase Card)
    VCard(
        border = if (boss.isDefeated) C.Green else Color(0xFFEF4444)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(70.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.radialGradient(listOf(Color(0xFF5E1325), Color(0xFF1E101A)))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(boss.avatar, fontSize = 38.sp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(boss.name, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text(boss.title, color = C.Yellow, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (boss.isDefeated) {
                            Text(
                                "🏆 ĐÃ TIÊU DIỆT",
                                color = C.Green,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(C.Green.copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        } else {
                            Text(
                                "⚔️ ĐANG HOẠT ĐỘNG",
                                color = Color(0xFFEF4444),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFFEF4444).copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                            Text(
                                "MÁU KHỦNG: 500K",
                                color = C.Orange,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(C.Orange.copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Thanh Máu HP Boss (Gradient Health Bar)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Máu Siêu Trùm", color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${boss.currentHp} / ${boss.maxHp} HP (${String.format(Locale.US, "%.1f%%", boss.hpRatio * 100)})",
                    color = if (boss.isDefeated) C.Green else Color(0xFFFF5252),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF231826))
                    .border(1.dp, Color(0xFF3D2133), RoundedCornerShape(8.dp))
            ) {
                if (boss.hpRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(boss.hpRatio)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFBBF24))
                                )
                            )
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Thẻ phần thưởng chiến dịch
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF1D1830))
                    .border(1.dp, Color(0xFF382D60), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Text(
                    "🎁 PHẦN THƯỞNG CHIẾN THẮNG HẬU HĨNH",
                    color = C.Yellow,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF282142))
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("💰 +${boss.rewardGold} Vàng", color = C.Yellow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF282142))
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("💎 +${boss.rewardGems} Gem", color = Color(0xFF67E8F9), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF3A1C2C))
                        .border(1.dp, Color(0xFFEC4899).copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(vertical = 6.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "⚔️ ${boss.rewardItemName} (Trang Bị Thần Thoại)",
                        color = Color(0xFFF472B6),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Nút Thao Tác
            if (!boss.isDefeated) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFFDC2626), Color(0xFFEA580C))))
                        .clickable { vm.showGuildBossExerciseDialog = true }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "⚔️ KHIÊU CHIẾN ⚔️",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp
                    )
                }
            } else {
                if (!bossInfo.isHasClaimedDefeatReward) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF16A34A), Color(0xFF059669))))
                            .clickable { vm.claimGuildBossReward() }
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "🎁 NHẬN PHẦN THƯỞNG CHIẾN DỊCH NGAY 🎁",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1B382B))
                            .border(1.dp, C.Green, RoundedCornerShape(14.dp))
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "✅ BẠN ĐÃ NHẬN PHẦN THƯỞNG CHIẾN DỊCH",
                            color = C.Green,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                if (myGuild.isUserLeader) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF3B2456))
                            .border(1.dp, C.Purple, RoundedCornerShape(14.dp))
                            .clickable { vm.summonNewGuildBoss() }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "👑 TRIỆU HỒI BOSS MỚI (DÀNH CHO CHỦ BANG)",
                            color = Color(0xFFD8B4FE),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    // 2. Thẻ Đóng Góp Của Bản Thân
    VCard(border = C.Purple) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("🔥 CỐNG HIẾN CỦA BẠN", color = C.Yellow, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    if (bossInfo.myRank > 0) "Hạng #${bossInfo.myRank} trong Bang" else "Chưa xếp hạng",
                    color = C.Muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF281F38))
                        .padding(10.dp)
                ) {
                    Column {
                        Text("Sát Thương", color = C.Muted, fontSize = 11.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("${bossInfo.myDamage}", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF281F38))
                        .padding(10.dp)
                ) {
                    Column {
                        Text("Tổng Reps", color = C.Muted, fontSize = 11.sp)
                        Spacer(Modifier.height(2.dp))
                        Text("${bossInfo.myReps}", color = C.Green, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF281F38))
                        .padding(10.dp)
                ) {
                    Column {
                        Text("Tỉ Lệ Góp", color = C.Muted, fontSize = 11.sp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            String.format(Locale.US, "%.1f%%", bossInfo.myPercentage),
                            color = C.Yellow,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(16.dp))

    // 3. Bảng Vàng Sát Thương Bang Hội (Guild Raid Leaderboard)
    SectionLabel("Bảng vàng sát thương Bang Hội (${bossInfo.contributors.size})")

    if (bossInfo.contributors.isEmpty()) {
        VCard {
            Text(
                "Chưa có thành viên nào tấn công Boss trong đợt này. Hãy nhấn 'Khiêu chiến góp dame' để mở màn trận chiến!",
                color = C.Muted,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
            )
        }
    } else {
        bossInfo.contributors.forEach { c ->
            val isMe = c.userId == vm.session.currentUserId
            VCard(
                Modifier.padding(bottom = 8.dp),
                border = if (isMe) C.Purple else C.Border
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            when (c.rank) {
                                1 -> "🥇"
                                2 -> "🥈"
                                3 -> "🥉"
                                else -> "#${c.rank}"
                            },
                            fontSize = if (c.rank <= 3) 18.sp else 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (c.rank <= 3) Color.White else C.Muted
                        )
                    }
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF26214B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(c.avatar, fontSize = 20.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(c.username, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            if (isMe) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "BẠN",
                                    color = C.Yellow,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(C.Yellow.copy(alpha = 0.2f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text("Cấp ${c.level} • ${c.reps} reps • ${String.format(Locale.US, "%.1f%%", c.percentage)}", color = C.Muted, fontSize = 11.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${c.damage} DMG", color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        if (c.isHasClaimed) {
                            Text("✓ Đã nhận quà", color = C.Green, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
