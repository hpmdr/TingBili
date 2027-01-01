package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.auth.BiliSession

/**
 * 横屏「我的」左面板头块变体 C（卡片紧凑版，用户决议选 C 覆盖蓝图推荐 B，
 * `MINE_LANDSCAPE_HEADER_REDESIGN.md` §4.3）：`surfaceContainerLow` 卡 + [TingBiliShapes.large] 圆角、
 * 无渐变、无「我的」标题行（靠轨「我的」高亮认域，§4.4 表）；紧凑档不自理状态栏/cutout（壳根一次消费）。
 *
 * 结构：行一 头像 40dp + 昵称/UID 两行；1dp 分隔线；行二 收听时长统计行（未登录行尾 › 20dp 已登录无尾标）。
 * 统计行宽窄分档见 [mineHeaderStatsSingleLine]（卡内可用宽 ≥240dp 单行、窄宽分行）：
 * 单行（标签 `onSurfaceVariant` + 数值 SemiBold）、分行（[compactListenDisplay] 标签/数值两行，
 * 数值不截断，高度升至约 117dp 仍 ≤156dp 上限）。[statsAvailableWidth] 由左面板头叶子
 * 以容器约束量得（左面板内宽减卡边距，H≈192dp 分行 / L≈272dp 单行），不读整窗宽、不看方向。
 * 整卡点按（L-04/L-26 定稿）：未登录点卡进登录（行尾 › 表意）；已登录同样可点（不加 › 尾标），
 * 点击由调用方分发去校验登录态（有效仅提示、失效才进登录页），校验在途时调用方以 [userClickEnabled] 禁用防连点，
 * 并以 [checkingLoginValidity] 在头像区显示小进度（见 [LoginCheckingIndicator]，不改点击语义）。
 */
@Composable
internal fun MineCompactHeader(
    totalListenMs: Long,
    session: BiliSession?,
    statsAvailableWidth: Dp,
    onUserClick: () -> Unit,
    /** 整卡点击是否启用（校验在途时由调用方置 false 防连点）；未登录/已登录本头不再按登录态门控。 */
    userClickEnabled: Boolean = true,
    /** 登录态校验在途标记：为 true 时头像区显示在途小进度（叠放不占布局）。 */
    checkingLoginValidity: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(TingBiliShapes.large)
            .background(colors.surfaceContainerLow)
            .clickable(enabled = userClickEnabled, onClick = onUserClick)
            .padding(TingBiliDimens.space3),
    ) {
        // 行一：头像 + 昵称/UID 双行（长昵称单行省略，TalkBack 读全名不变）
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                MeAvatar(session = session, size = 40.dp)
                if (checkingLoginValidity) {
                    LoginCheckingIndicator(modifier = Modifier.align(Alignment.BottomEnd))
                }
            }
            Spacer(Modifier.width(TingBiliDimens.space2))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session?.userName?.ifBlank { null } ?: "未登录",
                    color = colors.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(TingBiliDimens.space1))
                Text(
                    text = if (session != null) "UID ${session.uid}" else "登录后同步你的收藏与历史",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(TingBiliDimens.space2))
        HorizontalDivider(color = colors.outlineVariant, thickness = TingBiliDimens.paneDividerThickness)
        Spacer(Modifier.height(TingBiliDimens.space2))

        // 行二：统计行。单行/分行由叶子传入的卡内可用宽决定（普通 Dp 参数，见 mineHeaderStatsSingleLine）。
        Row(verticalAlignment = Alignment.CenterVertically) {
            val display = compactListenDisplay(totalListenMs)
            if (mineHeaderStatsSingleLine(statsAvailableWidth, isLoggedIn = session != null)) {
                // 可用宽充足（L/XL）：标签 + 数值同行（文案口径与现行一致，仅同行；全分支统一 AnnotatedString）
                val statsText = buildAnnotatedString {
                    withStyle(SpanStyle(color = colors.onSurfaceVariant)) {
                        append(if (display.value == null) display.label else "${display.label} ")
                    }
                    if (display.value != null) {
                        withStyle(SpanStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)) {
                            append(display.value)
                        }
                    }
                }
                Text(
                    text = statsText,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                // 窄宽（H 档）：标签/数值分行，数值完整可见（现行防截断口径）
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = display.label,
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (display.value != null) {
                        Text(
                            text = display.value,
                            color = colors.onSurface,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
            // 仅未登录行尾 › 表意进登录（已登录无尾标，点击反馈走校验提示）；属整卡可点区，不另加单独点击面
            if (session == null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * 登录态校验在途小进度（横屏紧凑头与竖屏渐变头共用，调用方叠放在头像右下角）：
 * 仅反馈在途状态，不新增点击面、不改账号头点击语义；16dp 叠放不改变头像布局尺寸。
 */
@Composable
internal fun LoginCheckingIndicator(modifier: Modifier = Modifier) {
    CircularProgressIndicator(
        modifier = modifier
            .size(16.dp)
            .semantics { contentDescription = "正在检查登录状态" },
        strokeWidth = 2.dp,
    )
}
