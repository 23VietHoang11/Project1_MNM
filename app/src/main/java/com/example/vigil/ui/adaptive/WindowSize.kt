/**
 * Tiện ích bố cục thích ứng (responsive layout) cho ứng dụng Vigil trên nhiều kích thước màn hình.
 *
 * Cung cấp cơ chế phân loại màn hình điện thoại / màn gập / máy tính bảng dựa theo bề rộng khả dụng
 * (`screenWidthDp`), khung giới hạn độ rộng nội dung dễ đọc ([AdaptiveContent]) và lưới tự tính số cột
 * ([AdaptiveGrid]) mà không thêm thư viện ngoài.
 *
 * Ngưỡng phân loại (chuẩn Material 3 Window Size Class):
 * - [WindowWidthClass.Compact]: < 600dp (điện thoại thông thường)
 * - [WindowWidthClass.Medium]: 600dp – 839dp (màn hình gập mở ra / máy tính bảng nhỏ)
 * - [WindowWidthClass.Expanded]: >= 840dp (máy tính bảng lớn / màn hình ngang rộng)
 */
package com.example.vigil.ui.adaptive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.max

/**
 * Phân loại màn hình điện thoại / màn gập / máy tính bảng theo bề rộng hiện tại (`screenWidthDp`).
 *
 * Ngưỡng kích thước:
 * - [Compact]: bề rộng < 600dp — điện thoại dọc tiêu chuẩn, giữ nguyên thanh điều hướng dưới.
 * - [Medium]: bề rộng từ 600dp đến 839dp — điện thoại gập khi mở rộng hoặc máy tính bảng cỡ nhỏ.
 * - [Expanded]: bề rộng >= 840dp — máy tính bảng lớn hoặc màn hình rộng.
 */
enum class WindowWidthClass {
    Compact,
    Medium,
    Expanded
}

/**
 * Tính toán và trả về [WindowWidthClass] hiện tại từ [LocalConfiguration.current.screenWidthDp].
 *
 * Dùng để phân loại màn hình điện thoại / màn gập / máy tính bảng nhằm điều chỉnh thanh điều hướng
 * và bố cục thích ứng mà không cần bổ sung thư viện ngoài.
 *
 * Ngưỡng phân loại: `< 600dp` → [WindowWidthClass.Compact], `600–839dp` → [WindowWidthClass.Medium],
 * `>= 840dp` → [WindowWidthClass.Expanded].
 */
@Composable
fun rememberWindowWidthClass(): WindowWidthClass {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp < 600 -> WindowWidthClass.Compact
        widthDp < 840 -> WindowWidthClass.Medium
        else -> WindowWidthClass.Expanded
    }
}

/**
 * [androidx.compose.runtime.CompositionLocal] lưu trữ [WindowWidthClass] hiện tại cho toàn bộ cây giao diện.
 *
 * Được cung cấp một lần duy nhất tại `AppRoot` (`MainActivity.kt`) để mọi màn hình con có thể đọc
 * trạng thái phân loại màn hình điện thoại / màn gập / máy tính bảng (mặc định là [WindowWidthClass.Compact]).
 */
val LocalWindowWidthClass = staticCompositionLocalOf { WindowWidthClass.Compact }

/**
 * Khung căn giữa nội dung theo chiều ngang và giới hạn bề rộng tối đa [maxWidth] (mặc định `840.dp`).
 *
 * Giúp văn bản và thẻ thông tin không bị kéo giãn quá rộng trên màn gập ([WindowWidthClass.Medium])
 * và máy tính bảng ([WindowWidthClass.Expanded]), đồng thời giữ nguyên giao diện trên điện thoại
 * ([WindowWidthClass.Compact] < 600dp) vì màn hình điện thoại luôn hẹp hơn [maxWidth].
 *
 * @param maxWidth Bề rộng tối đa cho vùng nội dung bên trong (mặc định `840.dp`).
 * @param content Nội dung Composable cần hiển thị.
 */
@Composable
fun AdaptiveContent(
    maxWidth: Dp = 840.dp,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = maxWidth)
                .fillMaxWidth()
        ) {
            content()
        }
    }
}

/**
 * Lưới hiển thị dạng không lười (non-lazy) tự động điều chỉnh số cột theo bề rộng khả dụng,
 * dùng an toàn bên trong các màn hình đã có `verticalScroll`.
 *
 * Số cột được tính theo công thức:
 * `columns = max(minColumns, floor((maxWidth + spacing) / (minCellWidth + spacing)))`.
 * Nhờ đó giữ nguyên số cột cố định ([minColumns]) trên điện thoại (< 600dp) và tự mở rộng thêm cột
 * trên màn gập (600–839dp) hoặc máy tính bảng (>= 840dp). Hàng cuối thiếu ô sẽ được bù bằng `Spacer`
 * để giữ thẳng cột.
 *
 * @param items Danh sách phần tử cần hiển thị.
 * @param minColumns Số cột tối thiểu (giữ nguyên bố cục gốc trên điện thoại).
 * @param minCellWidth Bề rộng tối thiểu mong muốn cho mỗi ô trước khi tăng thêm cột.
 * @param spacing Khoảng cách ngang giữa các ô và khoảng cách dọc giữa các hàng.
 * @param modifier [Modifier] tùy chỉnh áp dụng cho khung lưới.
 * @param cell Composable vẽ từng phần tử trong một ô lưới.
 */
@Composable
fun <T> AdaptiveGrid(
    items: List<T>,
    minColumns: Int,
    minCellWidth: Dp,
    spacing: Dp,
    modifier: Modifier = Modifier,
    cell: @Composable (T) -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val denominator = (minCellWidth + spacing).value
        val calculatedColumns = if (denominator > 0f) {
            floor((maxWidth + spacing).value / denominator).toInt()
        } else {
            minColumns
        }
        val columns = max(minColumns, calculatedColumns).coerceAtLeast(1)

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing)
        ) {
            items.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    rowItems.forEach { item ->
                        Box(modifier = Modifier.weight(1f)) {
                            cell(item)
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
