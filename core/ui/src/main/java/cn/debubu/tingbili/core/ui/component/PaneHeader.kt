package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.settingsRightPaneColor

/**
 * 当前页面是否嵌在宽屏「我的」常驻三区壳（导航轨 + 左面板 + 右面板）的右面板内。
 * 仅壳在组合期提供；页面只读：为真时只渲染 PaneHeader + 内容（安全区/底部避让交壳承接），
 * 为假走单栏全幅页。定义下沉 core/ui（PaneHeader 所在包）：mine/favorites 均只依赖 core/ui，
 * feature 之间不得互依（MINE_LANDSCAPE_SWITCH_REDESIGN §8 唯一跨模块结构动作）。
 */
val LocalSettingsEmbedded = compositionLocalOf { false }

/**
 * 双栏/窗格内页头（UI_DESIGN_SYSTEM §5.2）：
 * 标题 titleMedium，常规 48dp、紧凑 40dp；关闭按钮带 "关闭" 描述且保留 48dp 热区。
 * [onBack] 非空时标题前带返回箭头（48dp 命中）——仅窗格内二级深度（D2）使用，主级（D1）不传。
 * 页级顶栏跨栏时使用；pane 内不再放第二个全高顶栏。
 */
@Composable
fun PaneHeader(
    title: String,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
    compact: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
    /** 非空时替代标题文本（如设置二级页面包屑），标题样式由调用方自理。 */
    titleContent: (@Composable () -> Unit)? = null,
    /** 非空时在标题前渲染返回箭头（48dp 热区，contentDescription="返回"），只退窗格内一层。 */
    onBack: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 40.dp else 48.dp)
            .padding(start = if (onBack != null) 4.dp else 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .requiredHeight(48.dp)
                    .requiredWidth(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    modifier = Modifier.size(24.dp),
                )
            }
        }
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
                modifier = Modifier.weight(1f),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            trailing()
        }
        if (onClose != null) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .requiredHeight(48.dp)
                    .requiredWidth(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "关闭",
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * 宽屏「我的」三区壳右面板嵌入外壳（D1 主级 / D2 子级共用单点）：
 * PaneHeader（[onBack] 非空时带返回箭头）+ 1dp 分隔 + 内容，不渲染整份 Scaffold/全级顶栏；
 * 横向安全区由外层壳一次消费、顶部状态栏由壳根消费、底部 MiniPlayer 避让由壳右面板容器承接
 * （嵌入时各页自带 MiniPlayerClearance 经 LocalMiniPlayerClearance 置 0 去重）。
 * [content] 收到的 PaddingValues.top 为 0（页头已占高），与设置页嵌入分支同口径。
 */
@Composable
fun EmbeddedPaneScaffold(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    compact: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(settingsRightPaneColor()),
    ) {
        PaneHeader(
            title = title,
            compact = compact,
            onBack = onBack,
            trailing = trailing,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(TingBiliDimens.paneDividerThickness)
                .background(
                    MaterialTheme.colorScheme.outlineVariant.copy(
                        alpha = TingBiliDimens.paneDividerAlpha,
                    ),
                ),
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content(PaddingValues(top = 0.dp))
        }
    }
}
