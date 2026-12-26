package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 统一 Tab 栏（UI_DESIGN_SYSTEM §5.5）：基于 M3 SecondaryTabRow/Tab。
 * - 选中指示显式使用 primary，未选标签 onSurfaceVariant；
 * - 吸顶容器跟随 background，底部 outlineVariant 0.55 分隔；
 * - 触控高度 ≥48dp；compact（H 紧凑）收紧视觉高度但保留 48dp 触达；
 * - 标题单行省略，行高随字体自然增长，2x 不裁切。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TingBiliTabRow(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    if (tabs.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val safeSelectedIndex = selectedIndex.coerceIn(0, tabs.lastIndex)
    val labelStyle = if (compact) {
        MaterialTheme.typography.labelLarge
    } else {
        MaterialTheme.typography.titleSmall
    }
    SecondaryTabRow(
        selectedTabIndex = safeSelectedIndex,
        modifier = modifier.heightIn(min = if (compact) 40.dp else 48.dp),
        containerColor = colors.background,
        contentColor = colors.onSurfaceVariant,
        // 显式传 primary 指示器颜色：避免依赖默认 SecondaryIndicator 的 contentColor 推导，
        // 换主题/动态取色/自定义 seed 时选中指示始终等于 primary（UI_DESIGN_SYSTEM §5.5）。
        indicator = {
            TabRowDefaults.SecondaryIndicator(
                modifier = Modifier.tabIndicatorOffset(safeSelectedIndex),
                color = colors.primary,
            )
        },
        divider = {
            HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.55f))
        },
    ) {
        tabs.forEachIndexed { index, title ->
            Tab(
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                modifier = Modifier.heightIn(min = 48.dp),
                text = {
                    Text(
                        text = title,
                        style = labelStyle,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                selectedContentColor = colors.primary,
                unselectedContentColor = colors.onSurfaceVariant,
            )
        }
    }
}
