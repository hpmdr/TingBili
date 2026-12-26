package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置子页内容级重排策略纯函数回归（R2b1：播放设置 / 外观 / 存储 / 字幕；
 * R2b2：其他设置入口卡 / 默认音质卡 / 图片格式、播放封面、关于比例分栏 / 解码器摘要宽）。
 * 覆盖宽内容阈值、L 右栏 960dp、H 右栏 672dp、2x 字体回退与卡片/分栏宽度计算。
 */
class SettingsPageLayoutPolicyTest {

    @Test
    fun `wide content threshold is 720dp container width`() {
        // 1280 窗口设置工作区右栏约 960dp → 宽内容双栏
        assertTrue(isWideSettingsContent(960.dp, 1f))
        // H 904 窗口设置工作区右栏约 672dp → 单列
        assertFalse(isWideSettingsContent(672.dp, 1f))
        // 阈值边界：720 启用、719 不启用
        assertTrue(isWideSettingsContent(720.dp, 1f))
        assertFalse(isWideSettingsContent(719.dp, 1f))
        // S/M 单列窗口（容器宽不足 720）
        assertFalse(isWideSettingsContent(407.dp, 1f))
        assertFalse(isWideSettingsContent(600.dp, 1f))
        assertFalse(isWideSettingsContent(700.dp, 1f))
    }

    @Test
    fun `large font falls back to single column even when container is wide`() {
        // 1.3x 仍在门控内（与 SettingsWorkspace / §7-3 一致）
        assertTrue(isWideSettingsContent(960.dp, 1.3f))
        // 1.5x / 2x 回退单列（避免 2x 下两列/预览挤压裁切）
        assertFalse(isWideSettingsContent(960.dp, 1.5f))
        assertFalse(isWideSettingsContent(960.dp, 2f))
        assertFalse(isWideSettingsContent(1200.dp, 2f))
    }

    @Test
    fun `playback settings two columns split inner width evenly with 16dp gap`() {
        // 960 - 32 内边距 - 16 列距 = 912，两列各 456
        assertEquals(456f, resolveSettingsTwoColumnWidth(960.dp).value, 0.01f)
        // 720 - 32 - 16 = 672，两列各 336
        assertEquals(336f, resolveSettingsTwoColumnWidth(720.dp).value, 0.01f)
    }

    @Test
    fun `preview and controls widths keep preview in 320 to 360 and controls take remainder`() {
        // 外观/存储 38% @960：内宽 928 → 352.64（在 320–360 内）
        val appearance = resolvePreviewControlWidths(960.dp, 0.38f)
        assertEquals(928f * 0.38f, appearance.previewWidth.value, 0.01f)
        assertTrue(appearance.previewWidth in 320.dp..360.dp)
        assertEquals(928f - appearance.previewWidth.value - 16f, appearance.controlsWidth.value, 0.01f)
        assertTrue(appearance.controlsWidth >= 320.dp)

        // 720 阈值处：38% 只有 261 → 夹到 320，右列 352
        val threshold = resolvePreviewControlWidths(720.dp, 0.38f)
        assertEquals(320f, threshold.previewWidth.value, 0.01f)
        assertEquals(352f, threshold.controlsWidth.value, 0.01f)

        // 字幕 40% @960：371.2 → 夹到 360，右列 552
        val subtitle = resolvePreviewControlWidths(960.dp, 0.40f)
        assertEquals(360f, subtitle.previewWidth.value, 0.01f)
        assertEquals(552f, subtitle.controlsWidth.value, 0.01f)

        // 超宽容器的 38% 同样封顶 360，右列吃剩余
        val ultra = resolvePreviewControlWidths(1600.dp, 0.38f)
        assertEquals(360f, ultra.previewWidth.value, 0.01f)
        assertTrue(ultra.controlsWidth > 0.dp)
    }

    @Test
    fun `general settings switches to entry cards from 560dp container`() {
        assertTrue(isWideGeneralSettingsContent(560.dp, 1f))
        assertTrue(isWideGeneralSettingsContent(672.dp, 1f))
        assertTrue(isWideGeneralSettingsContent(960.dp, 1.3f))
        assertFalse(isWideGeneralSettingsContent(559.dp, 1f))
        assertFalse(isWideGeneralSettingsContent(407.dp, 1f))
        assertTrue(isWideGeneralSettingsContent(600.dp, 1f))
        // 2x 字体回退列表行（§3 页 9 / §7-3）
        assertFalse(isWideGeneralSettingsContent(960.dp, 2f))
    }

    @Test
    fun `general settings card grid wraps to two plus one on H 672 and three columns on L 960`() {
        // H 右栏 672 - 左右各 16 内边距 = 640 → 2 列（3×220+2×12=684 > 640），末行 1 张同宽
        assertEquals(2, resolveSettingsCardColumns(640.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(314f, resolveSettingsCardWidth(640.dp, columns = 2).value, 0.01f)
        // L 右栏 960 - 32 = 928 → 3 列（封顶 3），单格 (928-24)/3
        assertEquals(3, resolveSettingsCardColumns(928.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(904f / 3f, resolveSettingsCardWidth(928.dp, columns = 3).value, 0.01f)
        // 560 阈值：内宽 528 → 2 列，单格 258
        assertEquals(2, resolveSettingsCardColumns(528.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(258f, resolveSettingsCardWidth(528.dp, columns = 2).value, 0.01f)
        // 极窄兜底至少 1 列；maxColumns 封顶生效
        assertEquals(1, resolveSettingsCardColumns(200.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(3, resolveSettingsCardColumns(2000.dp, minCellWidth = SettingsCardMinCellWidth, maxColumns = 3))
    }

    @Test
    fun `quality cards use 720dp container threshold and 3 equal columns of at least 220dp at boundary`() {
        // H 右栏 672 保持 radio 单列；L 960 / 720 阈值三列可选卡
        assertFalse(isWideQualityContent(672.dp, 1f))
        assertFalse(isWideQualityContent(719.dp, 1f))
        assertTrue(isWideQualityContent(720.dp, 1f))
        assertTrue(isWideQualityContent(960.dp, 1.3f))
        assertFalse(isWideQualityContent(960.dp, 2f))
        // 720 - 32 = 688 内宽 → 3 列，每格 (688-24)/3 = 221.33 >= 220
        assertEquals(3, resolveSettingsCardColumns(688.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(664f / 3f, resolveSettingsCardWidth(688.dp, columns = 3).value, 0.01f)
        // 960 - 32 = 928 → 仍封顶 3 列（不出现第 4 列过密）
        assertEquals(3, resolveSettingsCardColumns(928.dp, minCellWidth = SettingsCardMinCellWidth))
    }

    @Test
    fun `proportional split widths match image format 52, cover 44 and about 36 fractions`() {
        // 960：内宽 928，扣 16 列距 = 912 可用
        val imageFormat = resolveProportionalSplitWidths(960.dp, IMAGE_FORMAT_PREVIEW_FRACTION)
        assertEquals(912f * 0.52f, imageFormat.startWidth.value, 0.01f)
        assertEquals(912f - 912f * 0.52f, imageFormat.endWidth.value, 0.01f)

        val cover = resolveProportionalSplitWidths(960.dp, COVER_PREVIEW_FRACTION)
        assertEquals(912f * 0.44f, cover.startWidth.value, 0.01f)
        assertEquals(912f - 912f * 0.44f, cover.endWidth.value, 0.01f)

        val about = resolveProportionalSplitWidths(960.dp, ABOUT_BRAND_FRACTION)
        assertEquals(912f * 0.36f, about.startWidth.value, 0.01f)
        assertEquals(912f - 912f * 0.36f, about.endWidth.value, 0.01f)

        // 720 阈值：内宽 688，扣 16 列距 = 672 可用
        val threshold = resolveProportionalSplitWidths(720.dp, IMAGE_FORMAT_PREVIEW_FRACTION)
        assertEquals(672f * 0.52f, threshold.startWidth.value, 0.01f)
        assertEquals(672f * 0.48f, threshold.endWidth.value, 0.01f)

        // XL 1600：整体宽封顶 1200（内宽 1168，可用 1152）
        val xl = resolveProportionalSplitWidths(1600.dp, ABOUT_BRAND_FRACTION)
        assertEquals(1152f * 0.36f, xl.startWidth.value, 0.01f)
        assertEquals(1152f - 1152f * 0.36f, xl.endWidth.value, 0.01f)
    }

    @Test
    fun `decoder summary panel stays between 280 and 320dp and list takes remainder`() {
        val l = resolvePreviewControlWidths(
            containerWidth = 960.dp,
            previewFraction = DECODER_SUMMARY_FRACTION,
            minPreviewWidth = DecoderSummaryMinWidth,
            maxPreviewWidth = DecoderSummaryMaxWidth,
        )
        // 928 * 0.33 = 306.24，落在 280–320；右列 928 - 306.24 - 16
        assertEquals(928f * 0.33f, l.previewWidth.value, 0.01f)
        assertEquals(928f - 928f * 0.33f - 16f, l.controlsWidth.value, 0.01f)
        assertTrue(l.previewWidth in 280.dp..320.dp)

        // 720 阈值：688 * 0.33 = 227 → 夹到 280，右列 392
        val threshold = resolvePreviewControlWidths(
            containerWidth = 720.dp,
            previewFraction = DECODER_SUMMARY_FRACTION,
            minPreviewWidth = DecoderSummaryMinWidth,
            maxPreviewWidth = DecoderSummaryMaxWidth,
        )
        assertEquals(280f, threshold.previewWidth.value, 0.01f)
        assertEquals(392f, threshold.controlsWidth.value, 0.01f)

        // XL：调用方先把容器宽夹到 1200，再由 320 封顶，右列吃剩余（1200 - 32 - 16 - 320 = 832）
        val xl = resolvePreviewControlWidths(
            containerWidth = 1200.dp,
            previewFraction = DECODER_SUMMARY_FRACTION,
            minPreviewWidth = DecoderSummaryMinWidth,
            maxPreviewWidth = DecoderSummaryMaxWidth,
        )
        assertEquals(320f, xl.previewWidth.value, 0.01f)
        assertEquals(832f, xl.controlsWidth.value, 0.01f)
    }

    @Test
    fun `about reading width and split thresholds are aligned with design blueprint`() {
        assertEquals(600f, AboutReadingMaxWidth.value, 0.01f)
        // 宽内容分栏（图片格式/播放封面/关于/解码器/随机循环）沿用 R2b1 720dp + fontScale<=1.3 门控
        assertTrue(isWideSettingsContent(720.dp, 1.3f))
        assertFalse(isWideSettingsContent(672.dp, 1f))
        assertFalse(isWideSettingsContent(960.dp, 1.5f))
    }
}
