package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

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
    /** 可选标题槽位（如设置双栏面包屑）；非空时替代纯文本 title（title 仍保留作无障碍/回退口径）。 */
    titleContent: (@Composable () -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    /**
     * 矮窗下是否沿用壳层共享的 enterAlways 滚动收起。
     * false = 矮窗下改为 40dp 紧凑常驻单行顶栏（首页一级 Tab 的收藏/历史使用），
     * 其余二级页保持原有上滑收起行为。
     */
    compactScrollAway: Boolean = true,
    /**
     * 紧凑常驻顶栏里跟在标题右侧的次要信息（如计数），只占同一行，不额外占一行。
     * 非紧凑/非常驻形态忽略该参数（走 subtitle）。
     */
    compactMeta: String? = null,
) {
    val compactHeight = LocalCompactHeight.current
    val sharedScrollBehavior = LocalTopBarScrollBehavior.current
    if (compactHeight && !compactScrollAway) {
        // 壳层根 Box 仍挂着 enterAlways 的 nestedScroll 连接；无人设置 heightOffsetLimit 时
        // 它默认 -Float.MAX_VALUE 会吃掉页面滚动。紧凑常驻形态把共享状态限位归零（不消费滚动）。
        SideEffect {
            sharedScrollBehavior?.state?.let { state ->
                state.heightOffsetLimit = 0f
                state.heightOffset = 0f
                state.contentOffset = 0f
            }
        }
        CompactPinnedTopAppBar(title, navigationIcon, actions, compactMeta, titleContent)
        return
    }
    val scrollBehavior = sharedScrollBehavior.takeIf { compactHeight }
    // 矮窗顶栏单行化：subtitle 在 Compact 时不进顶栏（计数类由列表头部行承接；
    // 视频标题类页面内容本身已有标题），避免两行标题再吃掉 18dp 级别的高度。
    val effectiveSubtitle = subtitle.takeUnless { compactHeight }
    // 大字体时按实际行高撑高顶栏，避免 2x 字体下 title/subtitle 被 64dp 固定高度裁切
    val fontScale = LocalDensity.current.fontScale
    val expandedHeight = if (fontScale > 1.05f) {
        val linesHeightSp = 28f + if (!effectiveSubtitle.isNullOrBlank()) 16f else 0f
        (linesHeightSp * fontScale + 20f).coerceAtLeast(64f).dp
    } else {
        TopAppBarDefaults.TopAppBarExpandedHeight
    }
    TopAppBar(
        scrollBehavior = scrollBehavior,
        expandedHeight = expandedHeight,
        windowInsets = TopAppBarDefaults.windowInsets.union(
            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
        ),
        title = {
            Column {
                if (titleContent != null) {
                    titleContent()
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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
            containerColor = MaterialTheme.colorScheme.background,
            // 收起态默认取 surfaceContainer（纯黑主题下是 #121212，深灰/动态取色还会带色相），
            // 会与背景形成一条色带；顶栏 chrome 始终跟页面背景保持一致。
            scrolledContainerColor = MaterialTheme.colorScheme.background,
        )
    )
}

/**
 * 矮窗紧凑常驻顶栏：40dp 单行 + statusBarsPadding（与搜索页折叠后的 40dp 顶区一致），
 * 背景始终跟随 colorScheme.background。次要计数信息 inline 在同一行。
 * 动作节点用 requiredHeight(48dp) 保持 48dp 触摸高度（视觉行仍为 40dp，上下各溢出 4dp）。
 */
@Composable
private fun CompactPinnedTopAppBar(
    title: String,
    navigationIcon: (@Composable () -> Unit)?,
    actions: @Composable RowScope.() -> Unit,
    compactMeta: String?,
    titleContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .heightIn(min = 40.dp)
            .padding(start = if (navigationIcon == null) 16.dp else 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        navigationIcon?.invoke()
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (titleContent != null) {
                Box(modifier = Modifier.weight(1f)) { titleContent() }
            } else {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!compactMeta.isNullOrBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = compactMeta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Box(
            modifier = Modifier.requiredHeight(48.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}
