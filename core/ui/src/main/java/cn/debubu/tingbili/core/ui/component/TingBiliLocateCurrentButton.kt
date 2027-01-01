package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

/**
 * 悬浮「定位当前」胶囊：播放列表里当前项不在屏内时显示，一键回到正在播放。
 * 与播放页章节列表的定位按钮完全一致，各列表页共用。
 */
@Composable
fun TingBiliLocateCurrentButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // R5: 触达区扩到 48dp（视觉胶囊不变），避免 34dp 高不达标
    Box(
        modifier = modifier
            .heightIn(min = TingBiliDimens.minTouchTarget)
            .clip(TingBiliShapes.full)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(TingBiliShapes.full)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "定位当前",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * 定位钮默认底部留白 16dp（与右缘 `endMargin` / [TingBiliDimens.space4] 对称）。
 * 嵌入壳把 `MiniPlayerClearance` 归零或设备横屏底栏安全区为 0 时，仍至少留出与右缘一致的边距，
 * 避免按钮贴底/底边被视觉裁切（L-24）。
 */
internal val LOCATE_CURRENT_DEFAULT_BOTTOM_MARGIN = TingBiliDimens.space4

/**
 * 计算「定位当前」浮层最终底部留白：
 * 显式 [bottomPadding] 覆盖默认 `clearance + 16dp`（保留调用方显式语义），
 * 系统底部安全区 [systemBottomInset]（未被祖先消费的部分）始终叠加，避免按钮落入导航条/手势区。
 */
internal fun resolveLocateCurrentBottomPadding(
    bottomPadding: Dp?,
    miniPlayerClearance: Dp,
    systemBottomInset: Dp,
): Dp = (bottomPadding ?: (miniPlayerClearance + LOCATE_CURRENT_DEFAULT_BOTTOM_MARGIN)) +
    systemBottomInset.coerceAtLeast(0.dp)

/** 未被祖先消费的系统底部安全区：原始底部 inset 扣除祖先（windowInsetsPadding/consumeWindowInsets）已消费量。 */
internal fun effectiveLocateBottomInset(rawBottomInset: Dp, consumedBottomInset: Dp): Dp =
    (rawBottomInset - consumedBottomInset.coerceAtLeast(0.dp)).coerceAtLeast(0.dp)

/**
 * 全页列表里的「定位当前」浮层：贴 840dp 居中内容列右缘（而不是贴整屏右边），
 * 底部避开迷你播放条与系统导航条/手势区（`navigationBars ∪ displayCutout` 底部；已由外层壳
 * `windowInsetsPadding` 消费/避让的不再重复叠加，避免按钮悬空过高）。调用方只需在页面根 BoxScope 里放本组件，
 * 空余区域不拦截手势。
 */
@Composable
fun BoxScope.TingBiliLocateCurrentButtonOverlay(
    onClick: () -> Unit,
    contentMaxWidth: Dp = 840.dp,
    bottomPadding: Dp? = null,
    endMargin: Dp = TingBiliDimens.space4,
) {
    val density = LocalDensity.current
    val rawSystemBottomInset = with(density) {
        WindowInsets.navigationBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Bottom)
            .getBottom(this)
            .toDp()
    }
    var consumedBottomInset by remember { mutableStateOf(0.dp) }
    val resolvedBottomPadding = resolveLocateCurrentBottomPadding(
        bottomPadding = bottomPadding,
        miniPlayerClearance = MiniPlayerClearance,
        systemBottomInset = effectiveLocateBottomInset(
            rawBottomInset = rawSystemBottomInset,
            consumedBottomInset = consumedBottomInset,
        ),
    )
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onConsumedWindowInsetsChanged { consumed ->
                consumedBottomInset = with(density) { consumed.getBottom(this).toDp() }
            },
    ) {
        val sideInset = ((maxWidth - contentMaxWidth) / 2).coerceAtLeast(0.dp)
        TingBiliLocateCurrentButton(
            onClick = onClick,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = sideInset + endMargin, bottom = resolvedBottomPadding),
        )
    }
}
