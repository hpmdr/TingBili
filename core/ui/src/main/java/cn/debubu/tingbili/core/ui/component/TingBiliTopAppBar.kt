package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/**
 * 壳层单点下发的矮窗策略（ADAPTIVE_PLAN 二期 C）：
 * - [LocalCompactHeight]：窗口高 <480dp（手机横屏/分屏矮窗）为 true；
 * - [LocalTopBarScrollBehavior]：壳层在 Compact 时创建的 enterAlways 行为，
 *   非 Compact 时为 null（顶栏常驻，行为与改前一致）。
 * 页面只消费、不自行读取尺寸类；滚动连接由壳层根 Box 统一挂接。
 */
val LocalCompactHeight = compositionLocalOf { false }
val LocalTopBarScrollBehavior = compositionLocalOf<TopAppBarScrollBehavior?> { null }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TingBiliTopAppBar(
    title: String,
    subtitle: String? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val compactHeight = LocalCompactHeight.current
    val scrollBehavior = LocalTopBarScrollBehavior.current.takeIf { compactHeight }
    // 矮窗顶栏单行化：subtitle 在 Compact 时不进顶栏（计数类由列表头部行承接；
    // 视频标题类页面内容本身已有标题），避免两行标题再吃掉 18dp 级别的高度。
    val effectiveSubtitle = subtitle.takeUnless { compactHeight }
    TopAppBar(
        scrollBehavior = scrollBehavior,
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!effectiveSubtitle.isNullOrBlank()) {
                    Text(
                        text = effectiveSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = { navigationIcon?.invoke() },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background
        )
    )
}
