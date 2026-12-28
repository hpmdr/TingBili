package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置子页内容级重排策略纯函数回归：isWide(containerWidth, allowsTextSplit) 取
 * L1 字号门控与容器宽阈值（720/560）的与（单栏 2x 宽容器不触发，审查 P1-2）。
 */
class SettingsPageLayoutPolicyTest {

    @Test
    fun `wide content threshold is 720dp container width`() {
        assertTrue(isWideSettingsContent(960.dp, true))
        assertFalse(isWideSettingsContent(672.dp, true))
        assertTrue(isWideSettingsContent(720.dp, true))
        assertFalse(isWideSettingsContent(719.dp, true))
        assertFalse(isWideSettingsContent(407.dp, true))
        assertFalse(isWideSettingsContent(600.dp, true))
        assertFalse(isWideSettingsContent(700.dp, true))
    }

    @Test
    fun `single pane at 2x font never triggers wide content even on wide container`() {
        // 审查 P1-2：单栏 2.0（allowsTextSplit=false）时 1200dp 宽容器也不得触发宽内容
        assertFalse(isWideSettingsContent(1200.dp, false))
        assertFalse(isWideGeneralSettingsContent(1200.dp, false))
        assertFalse(isWideQualityContent(1200.dp, false))
        // 同容器字号门控通过时照常触发（对照）
        assertTrue(isWideSettingsContent(1200.dp, true))
    }

    @Test
    fun `playback settings two columns split inner width evenly with 16dp gap`() {
        assertEquals(456f, resolveSettingsTwoColumnWidth(960.dp).value, 0.01f)
        assertEquals(336f, resolveSettingsTwoColumnWidth(720.dp).value, 0.01f)
    }

    @Test
    fun `preview and controls widths keep preview in 320 to 360 and controls take remainder`() {
        val appearance = resolvePreviewControlWidths(960.dp, 0.38f)
        assertEquals(928f * 0.38f, appearance.previewWidth.value, 0.01f)
        assertTrue(appearance.previewWidth >= 320.dp && appearance.previewWidth <= 360.dp)
        assertEquals(928f - appearance.previewWidth.value - 16f, appearance.controlsWidth.value, 0.01f)
        assertTrue(appearance.controlsWidth >= 320.dp)

        val threshold = resolvePreviewControlWidths(720.dp, 0.38f)
        assertEquals(320f, threshold.previewWidth.value, 0.01f)
        assertEquals(352f, threshold.controlsWidth.value, 0.01f)

        val subtitle = resolvePreviewControlWidths(960.dp, 0.40f)
        assertEquals(360f, subtitle.previewWidth.value, 0.01f)
        assertEquals(552f, subtitle.controlsWidth.value, 0.01f)

        val ultra = resolvePreviewControlWidths(1600.dp, 0.38f)
        assertEquals(360f, ultra.previewWidth.value, 0.01f)
        assertTrue(ultra.controlsWidth > 0.dp)
    }

    @Test
    fun `general settings switches to entry cards from 560dp container`() {
        assertTrue(isWideGeneralSettingsContent(560.dp, true))
        assertTrue(isWideGeneralSettingsContent(672.dp, true))
        assertTrue(isWideGeneralSettingsContent(960.dp, true))
        assertFalse(isWideGeneralSettingsContent(559.dp, true))
        assertFalse(isWideGeneralSettingsContent(407.dp, true))
        assertTrue(isWideGeneralSettingsContent(600.dp, true))
    }

    @Test
    fun `general settings card grid wraps to two plus one on H 672 and three columns on L 960`() {
        assertEquals(2, resolveSettingsCardColumns(640.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(314f, resolveSettingsCardWidth(640.dp, columns = 2).value, 0.01f)
        assertEquals(3, resolveSettingsCardColumns(928.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(904f / 3f, resolveSettingsCardWidth(928.dp, columns = 3).value, 0.01f)
        assertEquals(2, resolveSettingsCardColumns(528.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(258f, resolveSettingsCardWidth(528.dp, columns = 2).value, 0.01f)
        assertEquals(1, resolveSettingsCardColumns(200.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(3, resolveSettingsCardColumns(2000.dp, minCellWidth = SettingsCardMinCellWidth, maxColumns = 3))
    }

    @Test
    fun `quality cards use 720dp container threshold`() {
        assertFalse(isWideQualityContent(672.dp, true))
        assertFalse(isWideQualityContent(719.dp, true))
        assertTrue(isWideQualityContent(720.dp, true))
        assertTrue(isWideQualityContent(960.dp, true))
        assertEquals(3, resolveSettingsCardColumns(688.dp, minCellWidth = SettingsCardMinCellWidth))
        assertEquals(664f / 3f, resolveSettingsCardWidth(688.dp, columns = 3).value, 0.01f)
        assertEquals(3, resolveSettingsCardColumns(928.dp, minCellWidth = SettingsCardMinCellWidth))
    }

    @Test
    fun `proportional split widths match image format 52, cover 44 and about 36 fractions`() {
        val imageFormat = resolveProportionalSplitWidths(960.dp, IMAGE_FORMAT_PREVIEW_FRACTION)
        assertEquals(912f * 0.52f, imageFormat.startWidth.value, 0.01f)
        assertEquals(912f - 912f * 0.52f, imageFormat.endWidth.value, 0.01f)

        val cover = resolveProportionalSplitWidths(960.dp, COVER_PREVIEW_FRACTION)
        assertEquals(912f * 0.44f, cover.startWidth.value, 0.01f)
        assertEquals(912f - 912f * 0.44f, cover.endWidth.value, 0.01f)

        val about = resolveProportionalSplitWidths(960.dp, ABOUT_BRAND_FRACTION)
        assertEquals(912f * 0.36f, about.startWidth.value, 0.01f)
        assertEquals(912f - 912f * 0.36f, about.endWidth.value, 0.01f)

        val threshold = resolveProportionalSplitWidths(720.dp, IMAGE_FORMAT_PREVIEW_FRACTION)
        assertEquals(672f * 0.52f, threshold.startWidth.value, 0.01f)
        assertEquals(672f * 0.48f, threshold.endWidth.value, 0.01f)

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
        assertEquals(928f * 0.33f, l.previewWidth.value, 0.01f)
        assertEquals(928f - 928f * 0.33f - 16f, l.controlsWidth.value, 0.01f)
        assertTrue(l.previewWidth >= 280.dp && l.previewWidth <= 320.dp)

        val threshold = resolvePreviewControlWidths(
            containerWidth = 720.dp,
            previewFraction = DECODER_SUMMARY_FRACTION,
            minPreviewWidth = DecoderSummaryMinWidth,
            maxPreviewWidth = DecoderSummaryMaxWidth,
        )
        assertEquals(280f, threshold.previewWidth.value, 0.01f)
        assertEquals(392f, threshold.controlsWidth.value, 0.01f)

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
        assertTrue(isWideSettingsContent(720.dp, true))
        assertFalse(isWideSettingsContent(672.dp, true))
    }

    @Test
    fun `five section titles are unique and defined only in enum`() {
        // 文案单点守卫：分类标题只在 SettingsSection 枚举定义，三处列表（单列行/左导航/概览卡）同源
        val titles = SettingsSection.entries.map { it.title }
        assertEquals(5, titles.size)
        assertEquals(titles.size, titles.toSet().size)
        assertEquals(
            listOf("外观设置", "播放设置", "存储与缓存", "其他设置", "关于"),
            titles,
        )
    }
}
