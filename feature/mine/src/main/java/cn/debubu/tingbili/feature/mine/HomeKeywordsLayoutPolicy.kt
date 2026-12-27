package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 首页推荐词页面布局（ADAPTIVE_REFLOW_PLAN §3 页 24 / §10.24）。 */
internal enum class HomeKeywordsLayout { Single, TwoColumn }

/** L 宽起启用「当前推荐词 / 添加推荐词」左右双卡的最小容器宽（Expanded 断点）。 */
internal val HOME_KEYWORDS_TWO_COLUMN_MIN_WIDTH = 840.dp

/** 单列（S/M/2x）居中最大宽度。 */
internal val HOME_KEYWORDS_SINGLE_MAX_WIDTH = 640.dp

/** 双卡整体居中最大宽度（XL 不无限拉长）。 */
internal val HOME_KEYWORDS_WIDE_MAX_WIDTH = 1200.dp

/** L 宽双卡左栏（当前推荐词）权重。 */
internal const val HOME_KEYWORDS_LEFT_FRACTION = 0.56f

/** H 矮窗双卡左栏权重（更紧凑的 55/45）。 */
internal const val HOME_KEYWORDS_COMPACT_LEFT_FRACTION = 0.55f

/** 2x 字体回退单列的最大字号缩放（UI_DESIGN_SYSTEM §6.3 / §7）。 */
private const val HOME_KEYWORDS_MAX_SINGLE_FONT_SCALE = 1.3f

/**
 * H 矮窗双卡最小容器宽：内容宽 824（904 窗扣 80dp 导航轨）可双卡；
 * 760dp 时右卡（45% 权重，扣 16dp 页边与 16dp 卡间距）约 320dp，满足文本 pane 最小宽。
 */
private val HOME_KEYWORDS_COMPACT_TWO_COLUMN_MIN_WIDTH = 760.dp

/**
 * 布局纯策略（只消费容器宽/字号/矮窗标记，不看方向/设备）：
 * - `fontScale > 1.3`（2x）直接回退 [HomeKeywordsLayout.Single]；
 * - 常规（L/XL）容器宽 ≥ [HOME_KEYWORDS_TWO_COLUMN_MIN_WIDTH]（840dp）→ [HomeKeywordsLayout.TwoColumn]；
 * - H 矮窗（compactHeight）容器宽 ≥ 760dp → [HomeKeywordsLayout.TwoColumn]（904×407 扣 Rail 后 824dp 仍双卡）；
 * - 其余（S/M、H 过窄）→ [HomeKeywordsLayout.Single]。
 */
internal fun resolveHomeKeywordsLayout(
    containerWidth: Dp,
    fontScale: Float,
    compactHeight: Boolean = false,
): HomeKeywordsLayout {
    if (fontScale > HOME_KEYWORDS_MAX_SINGLE_FONT_SCALE) return HomeKeywordsLayout.Single
    val minWidth = if (compactHeight) {
        HOME_KEYWORDS_COMPACT_TWO_COLUMN_MIN_WIDTH
    } else {
        HOME_KEYWORDS_TWO_COLUMN_MIN_WIDTH
    }
    return if (containerWidth >= minWidth) HomeKeywordsLayout.TwoColumn else HomeKeywordsLayout.Single
}

/** 双卡左栏权重：H 矮窗 0.55、L/XL 0.56。 */
internal fun resolveHomeKeywordsLeftFraction(compactHeight: Boolean): Float =
    if (compactHeight) HOME_KEYWORDS_COMPACT_LEFT_FRACTION else HOME_KEYWORDS_LEFT_FRACTION
