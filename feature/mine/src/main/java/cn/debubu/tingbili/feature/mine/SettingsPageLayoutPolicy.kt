package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 设置子页内容级重排策略（纯函数，可单测；不读方向/设备/窗口宽，只看页面内容容器宽与字体缩放）。
 *
 * 对齐 `ADAPTIVE_REFLOW_PLAN.md` §3 页 6/7/8/14、§10.6–10.14 与 `UI_DESIGN_SYSTEM.md` §6：
 * - 宽内容阈值 720dp：工作区右栏 L（约 960dp）启用双栏分组 / 预览 + 控件；
 *   H（约 672dp）与 S/M 容器不足阈值，保持单列滚动；
 * - 文本双栏字体门控与 SettingsWorkspace / §7-3 同口径：fontScale > 1.3 回退单列（2x 不挤压）。
 */
internal val SettingsWideContentMinWidth: Dp = 720.dp

/** 宽内容文本双栏字体缩放上限（与 SettingsWorkspace 的 1.3 门控一致）。 */
internal const val SETTINGS_CONTENT_MAX_FONT_SCALE = 1.3f

/** 宽内容左右内边距（8dp 网格）。 */
internal val SettingsContentHorizontalPadding: Dp = 16.dp

/** 两列/预览与控件之间的间距（8dp 网格，设计蓝图 16dp）。 */
internal val SettingsTwoColumnGap: Dp = 16.dp

/** 宽内容整体居中最大宽（L/XL 整体 1200–1280dp 居中）。 */
internal val SettingsWideContentMaxWidth: Dp = 1200.dp

/** 页面内容区是否启用宽内容重排。 */
internal fun isWideSettingsContent(containerWidth: Dp, fontScale: Float): Boolean =
    fontScale <= SETTINGS_CONTENT_MAX_FONT_SCALE && containerWidth >= SettingsWideContentMinWidth

/**
 * 播放设置两列分组：扣除左右 16dp 内边距与 16dp 列间距后的单列宽。
 * 两列等宽（外观/存储/字幕用 [resolvePreviewControlWidths] 按比例夹取）。
 */
internal fun resolveSettingsTwoColumnWidth(containerWidth: Dp): Dp {
    val inner = (containerWidth - SettingsContentHorizontalPadding * 2f).coerceAtLeast(0.dp)
    return ((inner - SettingsTwoColumnGap) / 2f).coerceAtLeast(0.dp)
}

/** 预览/总览 + 控件两栏宽：左固定夹取 320–360dp（粘性），右占剩余宽。 */
internal data class PreviewControlWidths(
    val previewWidth: Dp,
    val controlsWidth: Dp,
)

internal fun resolvePreviewControlWidths(
    containerWidth: Dp,
    previewFraction: Float,
    minPreviewWidth: Dp = 320.dp,
    maxPreviewWidth: Dp = 360.dp,
): PreviewControlWidths {
    val inner = (containerWidth - SettingsContentHorizontalPadding * 2f).coerceAtLeast(0.dp)
    val maxLeft = (inner - SettingsTwoColumnGap).coerceAtLeast(0.dp)
    val rawPreview = inner * previewFraction.coerceIn(0.2f, 0.5f)
    val preview = rawPreview
        .coerceIn(minPreviewWidth, maxPreviewWidth)
        .coerceAtMost(maxLeft)
    val controls = (inner - preview - SettingsTwoColumnGap).coerceAtLeast(0.dp)
    return PreviewControlWidths(previewWidth = preview, controlsWidth = controls)
}

// ---- R2b2：其余 7 个设置页（其他设置 / 图片格式 / 默认音质 / 播放封面 / 随机循环 / 关于 / 解码器）----

/** 其他设置入口卡宽内容阈值（§3 页 9 / §10.9：容器 ≥560dp 启用入口卡；H 右栏 672dp 自适应 2+1）。 */
internal val GeneralSettingsCardsMinWidth: Dp = 560.dp

/**
 * 默认音质宽内容阈值（任务口径 ≥720dp：L 右栏 960 三列卡、H 右栏 672 保持单列 radio）。
 * 文档 §10.12 写 620dp，与 H 672 单列冲突，统一取 720dp 与 R2b1 一致（见 §9 留痕）。
 */
internal val QualityCardsMinWidth: Dp = 720.dp

/** 卡片网格最小格宽（§3 页 9 / §10.12 蓝图 minCell 220dp）。 */
internal val SettingsCardMinCellWidth: Dp = 220.dp

/** 卡片网格列距（蓝图 12dp）。 */
internal val SettingsCardGridGap: Dp = 12.dp

/** 卡片网格单行最多列数（入口卡 3 张、音质档位最多 3 列，避免 L 右栏 4 列过密）。 */
internal const val SETTINGS_CARD_MAX_COLUMNS = 3

/** 宽内容按比例两栏比例：图片格式 52/48、播放封面 44/56、关于 36/64。 */
internal const val IMAGE_FORMAT_PREVIEW_FRACTION = 0.52f
internal const val COVER_PREVIEW_FRACTION = 0.44f
internal const val ABOUT_BRAND_FRACTION = 0.36f

/** 关于页右侧版权/免责声明长文最大阅读宽度（§3 页 11 / §10.11：≤600dp）。 */
internal val AboutReadingMaxWidth: Dp = 600.dp

/** 解码器摘要面板宽夹取（§3 页 16 / §10.16：左 280–320dp）。 */
internal const val DECODER_SUMMARY_FRACTION = 0.33f
internal val DecoderSummaryMinWidth: Dp = 280.dp
internal val DecoderSummaryMaxWidth: Dp = 320.dp

/** 其他设置：容器 ≥560dp 显示入口卡片网格（不读方向/设备；2x 回退列表行，与 §7-3 一致）。 */
internal fun isWideGeneralSettingsContent(containerWidth: Dp, fontScale: Float): Boolean =
    fontScale <= SETTINGS_CONTENT_MAX_FONT_SCALE && containerWidth >= GeneralSettingsCardsMinWidth

/** 默认音质：容器 ≥720dp 显示等宽可选卡（H 右栏 672 保持 radio 单列；2x 回退列表行）。 */
internal fun isWideQualityContent(containerWidth: Dp, fontScale: Float): Boolean =
    fontScale <= SETTINGS_CONTENT_MAX_FONT_SCALE && containerWidth >= QualityCardsMinWidth

/**
 * 卡片网格列数：按扣除页面内边距后的可用宽与最小格宽计算，结果夹在 1..maxColumns。
 * 例（页面左右各 16dp）：H 672 → 内宽 640 → 2 列；L 960 → 内宽 928 → 3 列（封顶）。
 */
internal fun resolveSettingsCardColumns(
    innerWidth: Dp,
    minCellWidth: Dp = SettingsCardMinCellWidth,
    maxColumns: Int = SETTINGS_CARD_MAX_COLUMNS,
    gap: Dp = SettingsCardGridGap,
): Int {
    require(maxColumns >= 1) { "maxColumns must be >= 1" }
    require(minCellWidth > 0.dp) { "minCellWidth must be > 0" }
    if (innerWidth <= 0.dp) return 1
    val slot = minCellWidth.value + gap.value
    return ((innerWidth.value + gap.value) / slot).toInt().coerceIn(1, maxColumns)
}

/** 卡片网格单格宽：扣除列距后均分，保证同排/换行卡片等宽且末行不拉满。 */
internal fun resolveSettingsCardWidth(
    innerWidth: Dp,
    columns: Int,
    gap: Dp = SettingsCardGridGap,
): Dp {
    val cols = columns.coerceAtLeast(1)
    return ((innerWidth - gap * (cols - 1)) / cols).coerceAtLeast(0.dp)
}

/** 宽内容按比例两栏宽（先扣左右 16dp 内边距与 16dp 列距，整体宽上限 1200dp 居中）。 */
internal data class SettingsSplitWidths(
    val startWidth: Dp,
    val endWidth: Dp,
)

internal fun resolveProportionalSplitWidths(
    containerWidth: Dp,
    startFraction: Float,
): SettingsSplitWidths {
    val contentWidth = containerWidth.coerceAtMost(SettingsWideContentMaxWidth)
    val inner = (contentWidth - SettingsContentHorizontalPadding * 2f).coerceAtLeast(0.dp)
    val available = (inner - SettingsTwoColumnGap).coerceAtLeast(0.dp)
    val fraction = startFraction.coerceIn(0.2f, 0.8f)
    val start = available * fraction
    return SettingsSplitWidths(
        startWidth = start,
        endWidth = (available - start).coerceAtLeast(0.dp),
    )
}
