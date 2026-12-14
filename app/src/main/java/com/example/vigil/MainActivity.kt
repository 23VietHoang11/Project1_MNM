package com.example.vigil

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.example.vigil.core.AppContainer
import com.example.vigil.feature.guild.GuildViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.vigil.feature.admin.AdminAccessDeniedScreen
import com.example.vigil.feature.admin.AdminScreen
import com.example.vigil.feature.auth.AuthScreen
import com.example.vigil.feature.auth.AuthViewModel
import com.example.vigil.feature.guild.GuildScreen
import com.example.vigil.feature.hero.HeroScreen
import com.example.vigil.feature.hero.HeroViewModel
import com.example.vigil.feature.home.ChallengesScreen
import com.example.vigil.feature.home.HomeViewModel
import com.example.vigil.feature.home.ScrollQuestDialog
import com.example.vigil.feature.home.TodayScreen
import com.example.vigil.feature.pvp.PvpArenaScreen
import com.example.vigil.feature.shop.ShopScreen
import com.example.vigil.feature.workout.AdventureScreen
import com.example.vigil.feature.workout.LootDropDialog
import com.example.vigil.feature.workout.WorkoutScreen
import com.example.vigil.pose.Exercise
import com.example.vigil.ui.C
import com.example.vigil.ui.VigilTheme
import com.example.vigil.ui.adaptive.AdaptiveContent
import com.example.vigil.ui.adaptive.LocalWindowWidthClass
import com.example.vigil.ui.adaptive.WindowWidthClass
import com.example.vigil.ui.adaptive.rememberWindowWidthClass
import kotlinx.coroutines.delay

/**
 * Activity chính và điểm vào giao diện của ứng dụng Vigil.
 * Tầng: Entry Point / Navigation Shell.
 * Chứa AppRoot với NavHost điều hướng các feature module, thanh BottomBar và các lớp phủ toàn cục (Toast, LootDropDialog, ScrollQuestDialog).
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppContainer.from(application).restoreSession(newActivity = savedInstanceState == null)
        enableEdgeToEdge()
        setContent { VigilTheme { AppRoot() } }
    }
}

@Composable
fun AppRoot(
    authVm: AuthViewModel = viewModel(),
    homeVm: HomeViewModel = viewModel(),
    heroVm: HeroViewModel = viewModel()
) {
    val widthClass = rememberWindowWidthClass()
    val isCompact = widthClass == WindowWidthClass.Compact

    CompositionLocalProvider(LocalWindowWidthClass provides widthClass) {
        val session = authVm.session
        val nav = rememberNavController()
        val route = nav.currentBackStackEntryAsState().value?.destination?.route
        val showBar = route in listOf("today", "adventure", "shop", "guild", "hero")
        val navigateTab: (String) -> Unit = { dest ->
            nav.navigate(dest) {
                popUpTo("today")
                launchSingleTop = true
            }
        }

        LaunchedEffect(session.currentUserId, session.isLoggedIn) {
            if (session.isLoggedIn) {
                homeVm.load()
            }
        }

        Box(Modifier.fillMaxSize()) {
            if (!session.isLoggedIn) {
                Box(Modifier.fillMaxSize().background(C.Bg)) {
                    AdaptiveContent(maxWidth = 520.dp) {
                        AuthScreen(authVm)
                    }
                }
            } else {
                Scaffold(
                    containerColor = C.Bg,
                    bottomBar = {
                        if (isCompact && showBar) BottomBar(route, navigateTab)
                    }
                ) { pad ->
                    Row(Modifier.fillMaxSize()) {
                        if (!isCompact && showBar) {
                            SideRail(route, navigateTab)
                        }
                        NavHost(
                            navController = nav,
                            startDestination = "today",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(bottom = pad.calculateBottomPadding())
                        ) {
                            composable("today") { AdaptiveContent { TodayScreen(nav = nav, vm = homeVm) } }
                            composable("adventure") { AdaptiveContent { AdventureScreen(nav = nav) } }
                            composable("shop") { AdaptiveContent { ShopScreen() } }
                            composable("guild") { AdaptiveContent { GuildScreen(nav = nav) } }
                            composable("hero") { AdaptiveContent { HeroScreen(nav = nav) } }
                            composable("challenges") { AdaptiveContent { ChallengesScreen { nav.popBackStack() } } }
                            composable("pvp") { PvpArenaScreen { nav.popBackStack() } }
                            composable("workout/{ex}") { backStack ->
                                val exName = backStack.arguments?.getString("ex") ?: Exercise.PUSHUP.name
                                val ex = try { Exercise.valueOf(exName) } catch (e: Exception) { Exercise.PUSHUP }
                                WorkoutScreen(exercise = ex, isBoss = false) { nav.popBackStack() }
                            }
                            composable("workout/{ex}/{isBoss}") { backStack ->
                                val exName = backStack.arguments?.getString("ex") ?: Exercise.PUSHUP.name
                                val isBoss = backStack.arguments?.getString("isBoss")?.toBooleanStrictOrNull() ?: false
                                val ex = try { Exercise.valueOf(exName) } catch (e: Exception) { Exercise.PUSHUP }
                                WorkoutScreen(exercise = ex, isBoss = isBoss) { nav.popBackStack() }
                            }
                            composable("workout/{ex}/{isBoss}/{stageId}") { backStack ->
                                val exName = backStack.arguments?.getString("ex") ?: Exercise.PUSHUP.name
                                val isBoss = backStack.arguments?.getString("isBoss")?.toBooleanStrictOrNull() ?: false
                                val stageId = backStack.arguments?.getString("stageId")?.toIntOrNull()
                                val ex = try { Exercise.valueOf(exName) } catch (e: Exception) { Exercise.PUSHUP }
                                WorkoutScreen(exercise = ex, stageId = stageId, isBoss = isBoss) { nav.popBackStack() }
                            }
                            composable("workout/guild_boss/{ex}") { backStack ->
                                val exName = backStack.arguments?.getString("ex") ?: Exercise.SQUAT.name
                                val ex = try { Exercise.valueOf(exName) } catch (e: Exception) { Exercise.SQUAT }
                                // Dùng chung GuildViewModel của tab Bang Hội để máu Boss không bị nạp lại giữa trận
                                val guildEntry = remember(backStack) { runCatching { nav.getBackStackEntry("guild") }.getOrNull() }
                                val guildVm: GuildViewModel = if (guildEntry != null) viewModel(guildEntry) else viewModel()
                                LaunchedEffect(Unit) { if (guildVm.guildBossInfo == null) guildVm.load() }
                                WorkoutScreen(exercise = ex, isGuildBoss = true, guildVm = guildVm) { nav.popBackStack() }
                            }
                            composable("admin") {
                                AdaptiveContent {
                                    if (session.isAdmin) {
                                        AdminScreen { nav.popBackStack() }
                                    } else {
                                        AdminAccessDeniedScreen(session.name) { nav.popBackStack() }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Modal ăn mừng và hiển thị vật phẩm rơi ra khi kết thúc bài tập
            val reward = session.lastReward
            if (reward != null) {
                LootDropDialog(reward = reward, heroVm = heroVm) {
                    session.dismissReward()
                }
            }

            // Kinh Thư Điểm Danh & Nhiệm Vụ (Scroll Quest Dialog)
            if (session.showQuestScrollDialog) {
                ScrollQuestDialog(vm = homeVm) {
                    session.showQuestScrollDialog = false
                }
            }

            // Thông báo Toast nhỏ ở đầu màn hình
            val toast = session.toastMessage
            if (toast != null) {
                LaunchedEffect(toast) {
                    delay(2500)
                    session.clearToast()
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(16.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Text(
                        text = toast,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xE62A2650))
                            .border(1.dp, C.Orange, RoundedCornerShape(14.dp))
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    )
                }
            }
        }
    }
}

private val NAV_ITEMS = listOf(
    Triple("today", "🏠", "Hôm nay"),
    Triple("adventure", "🧭", "Phiêu lưu"),
    Triple("shop", "🛒", "Cửa hàng"), // Ở CHÍNH GIỮA THEO YÊU CẦU
    Triple("guild", "👥", "Sảnh"),
    Triple("hero", "🛡", "Anh hùng")
)

@Composable
private fun BottomBar(current: String?, go: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(C.Card)
            .navigationBarsPadding()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        NAV_ITEMS.forEach { (r, icon, label) ->
            val sel = r == current
            Column(
                Modifier
                    .clickable { go(r) }
                    .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (r == "shop") {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (sel) C.Yellow else C.Orange),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(icon, fontSize = 26.sp)
                    }
                } else {
                    Text(icon, fontSize = 24.sp)
                }
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sel || r == "shop") C.Orange else C.Muted
                )
            }
        }
    }
}

@Composable
private fun SideRail(current: String?, go: (String) -> Unit) {
    Column(
        Modifier
            .width(96.dp)
            .fillMaxHeight()
            .background(C.Card)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 12.dp, horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NAV_ITEMS.forEach { (r, icon, label) ->
            val sel = r == current
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { go(r) }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (r == "shop") {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (sel) C.Yellow else C.Orange),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(icon, fontSize = 26.sp)
                    }
                } else {
                    Text(icon, fontSize = 24.sp)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sel || r == "shop") C.Orange else C.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
