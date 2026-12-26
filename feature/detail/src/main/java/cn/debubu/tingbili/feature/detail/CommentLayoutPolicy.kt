package cn.debubu.tingbili.feature.detail

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

/**
 * 评论 / 楼中楼 List-Detail 布局策略（纯函数，可单测；ADAPTIVE_REFLOW_PLAN §3 页 22/23、§7-3）。
 *
 * - 只消费壳层 [LocalWindowLayout] 下发的 `panePolicy` / `fontScale`，不看方向/设备类型；
 * - L（宽 ≥840 且高 ≥480）1.0/1.3x 双栏：左 40%（340–440dp）+ 1dp 分隔 + 右 60%，XL 整体 ≤1200dp 居中；
 * - H（高 <480、宽 ≥600 且 pane 够宽）1.0/1.3x 双栏（左 ≥340dp），1.5x/2x 由壳层 `panePolicy=Single` 回退单列；
 * - S/M 与 2x 回退单列（S 阅读列 720dp 居中，M 不变）。
 */
private const val COMMENT_SPLIT_MAX_FONT_SCALE = 1.3f
private const val COMMENT_SPLIT_LEFT_FRACTION = 0.4f
private val COMMENT_SPLIT_LEFT_MIN = 340.dp
private val COMMENT_SPLIT_LEFT_MAX = 440.dp

/** 双栏列表-详情整体最大宽度（XL 左 440 + 右 ~760 居中，对应 §3 页 22）。 */
internal val COMMENT_SPLIT_MAX_WIDTH = 1200.dp

internal data class CommentSplitWidths(
    val total: Dp,
    val left: Dp,
    val right: Dp,
)

/** 宽窗评论列表-详情启用条件：壳层双栏（含 H 紧凑双栏）且字号 ≤1.3x。 */
internal fun commentListDetailEnabled(window: AppWindowLayout): Boolean =
    window.panePolicy != PanePolicy.Single && window.fontScale <= COMMENT_SPLIT_MAX_FONT_SCALE

/**
 * 双栏左右宽度：可用宽先封顶 1200dp 并扣 1dp 分隔线；左栏取 40% 并夹在 [COMMENT_SPLIT_LEFT_MIN, COMMENT_SPLIT_LEFT_MAX]，
 * 右栏吃剩余。可用宽不足时优先保证左栏最小 340dp（右栏允许被压窄，极端情况由调用方保持单列）。
 */
internal fun resolveCommentSplitWidths(
    availableWidth: Dp,
    dividerWidth: Dp = TingBiliDimens.paneDividerThickness,
): CommentSplitWidths {
    val total = availableWidth.coerceIn(0.dp, COMMENT_SPLIT_MAX_WIDTH)
    val content = (total - dividerWidth).coerceAtLeast(0.dp)
    if (content <= 0.dp) return CommentSplitWidths(total = total, left = 0.dp, right = 0.dp)
    val minLeft = COMMENT_SPLIT_LEFT_MIN.coerceAtMost(content)
    val left = (content * COMMENT_SPLIT_LEFT_FRACTION).coerceIn(minLeft, COMMENT_SPLIT_LEFT_MAX)
    return CommentSplitWidths(
        total = total,
        left = left,
        right = (content - left).coerceAtLeast(0.dp),
    )
}
