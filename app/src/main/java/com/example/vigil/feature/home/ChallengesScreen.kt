package com.example.vigil.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.vigil.ui.C
import com.example.vigil.ui.Chip
import com.example.vigil.ui.ProgressBar
import com.example.vigil.ui.Quote
import com.example.vigil.ui.VCard

/**
 * Màn hình Thử Thách (Hằng ngày, Hằng tuần, Trùm).
 * Tầng: Screen (feature/home).
 * Lấy tiến độ luyện tập từ HomeViewModel và PlayerSession để hiển thị thanh tiến trình.
 */
@Composable
fun ChallengesScreen(vm: HomeViewModel = viewModel(), onBack: () -> Unit) {
    val session = vm.session
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        vm.load()
    }

    data class Q(val name: String, val quote: String, val cur: Int, val goal: Int, val xp: Int, val gold: Int, val gem: Int = 0)
    val daily = listOf(
        Q("Tay Vững", "“Bốn mươi rep, chiến binh — cứ từ từ.”", session.todayReps, 40, 100, 13),
        Q("Máu Đầu Tiên", "“Hạ một kẻ thù trong ngày.”", if (session.stage > 1) 1 else 0, 1, 50, 10),
        Q("Bất Hoại", "“Trăm rep trong một ngày — huyền thoại.”", session.todayReps, 100, 520, 55)
    )
    val weekly = listOf(
        Q("Vigil Trường Kỳ", "“200 rep trong cả tuần.”", vm.weekReps, 200, 300, 60),
        Q("Không Ngơi Nghỉ", "“Hạ mười hai kẻ thù trong tuần này.”", 0, 12, 480, 90, 1),
        Q("Ý Chí Bất Khuất", "“500 rep trong bảy ngày. Một huyền thoại.”", vm.weekReps, 500, 900, 150, 2)
    )
    Column(Modifier.fillMaxSize().background(C.Bg).statusBarsPadding().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 12.dp)) {
            Text(
                "‹",
                color = C.Text,
                fontSize = 32.sp,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(C.Card).clickable { onBack() }.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            Spacer(Modifier.width(14.dp))
            Text("Thử thách của bạn", color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Hằng ngày", "Hằng tuần", "Trùm").forEachIndexed { i, t ->
                Text(
                    t,
                    color = if (tab == i) C.Text else C.Muted,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (tab == i) C.Card else Color.Transparent)
                        .clickable { tab = i }.padding(horizontal = 24.dp, vertical = 10.dp)
                )
            }
        }
        val list = when (tab) { 0 -> daily; 1 -> weekly; else -> emptyList() }
        if (tab == 2) Quote("Thử thách trùm sẽ mở khi bạn đạt cấp cao hơn.")
        list.forEach { q ->
            VCard(Modifier.padding(bottom = 12.dp)) {
                Text(q.name, color = C.Text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Quote(q.quote)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { ProgressBar(q.cur / q.goal.toFloat(), C.Orange) }
                    Text("  ${q.cur.coerceAtMost(q.goal)}/${q.goal}", color = C.Muted)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("★ +${q.xp} XP"); Chip("🪙 +${q.gold}"); if (q.gem > 0) Chip("◆ +${q.gem}", C.Blue)
                }
            }
        }
    }
}
