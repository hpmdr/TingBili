package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 登录页版式纯策略回归（ADAPTIVE_REFLOW_PLAN §3 页 27 / §10.27）：
 * 覆盖容器宽 / 矮窗 / 字体缩放的模式矩阵、H IME 隐藏左品牌栏，以及双栏左品牌栏宽夹取。
 */
class LoginLayoutPolicyTest {

    @Test
    fun `layout mode matrix covers width compact height and text split gate`() {
        val widths = listOf(412.dp, 600.dp, 719.dp, 720.dp, 840.dp, 904.dp, 1280.dp, 1600.dp)
        listOf(false, true).forEach { compactHeight ->
            widths.forEach { width ->
                val expected = when {
                    compactHeight -> {
                        if (width < 720.dp) LoginLayoutMode.Single else LoginLayoutMode.CompactWide
                    }
                    width >= 840.dp -> LoginLayoutMode.Wide
                    else -> LoginLayoutMode.Single
                }
                assertEquals(
                    "width=$width compact=$compactHeight allows=true",
                    expected,
                    resolveLoginLayout(
                        containerWidth = width,
                        compactHeight = compactHeight,
                        allowsTextSplit = true,
                    ),
                )
                // 字号门控未通过（>1.3，L1 allowsTextSplit=false）恒单列
                assertEquals(
                    "width=$width compact=$compactHeight allows=false",
                    LoginLayoutMode.Single,
                    resolveLoginLayout(
                        containerWidth = width,
                        compactHeight = compactHeight,
                        allowsTextSplit = false,
                    ),
                )
            }
        }
    }

    @Test
    fun `ime only hides brand pane in compact wide and keeps login card in place`() {
        // H 紧凑双栏：IME 弹出只收左品牌，不切 Single 重建登录卡
        assertTrue(
            shouldHideLoginBrandPane(LoginLayoutMode.CompactWide, imeVisible = true),
        )
        assertFalse(
            shouldHideLoginBrandPane(LoginLayoutMode.CompactWide, imeVisible = false),
        )
        // L Wide 保持双栏；Single 本就没有品牌栏
        assertFalse(shouldHideLoginBrandPane(LoginLayoutMode.Wide, imeVisible = true))
        assertFalse(shouldHideLoginBrandPane(LoginLayoutMode.Single, imeVisible = true))
    }

    @Test
    fun `left brand pane width follows wide and compact clamps`() {
        assertEquals(0f, resolveLoginLeftPaneWidth(904.dp, LoginLayoutMode.Single).value, 0.01f)

        // Wide：内容封顶 1280 后 42%，最多 420
        assertEquals(
            352.8f,
            resolveLoginLeftPaneWidth(840.dp, LoginLayoutMode.Wide).value,
            0.01f,
        )
        assertEquals(
            379.68f,
            resolveLoginLeftPaneWidth(904.dp, LoginLayoutMode.Wide).value,
            0.01f,
        )
        assertEquals(420f, resolveLoginLeftPaneWidth(1280.dp, LoginLayoutMode.Wide).value, 0.01f)
        assertEquals(420f, resolveLoginLeftPaneWidth(1600.dp, LoginLayoutMode.Wide).value, 0.01f)

        // CompactWide：31% 夹在 260–300（H 904 ≈ 280）
        assertEquals(
            260f,
            resolveLoginLeftPaneWidth(720.dp, LoginLayoutMode.CompactWide).value,
            0.01f,
        )
        assertEquals(
            260.4f,
            resolveLoginLeftPaneWidth(840.dp, LoginLayoutMode.CompactWide).value,
            0.01f,
        )
        assertEquals(
            280.24f,
            resolveLoginLeftPaneWidth(904.dp, LoginLayoutMode.CompactWide).value,
            0.01f,
        )
        assertEquals(
            300f,
            resolveLoginLeftPaneWidth(1280.dp, LoginLayoutMode.CompactWide).value,
            0.01f,
        )
        assertEquals(
            300f,
            resolveLoginLeftPaneWidth(1600.dp, LoginLayoutMode.CompactWide).value,
            0.01f,
        )
    }

    @Test
    fun `policy constants match blueprint`() {
        assertEquals(840f, LOGIN_WIDE_MIN_WIDTH.value, 0.01f)
        assertEquals(720f, LOGIN_COMPACT_WIDE_MIN_WIDTH.value, 0.01f)
        assertEquals(520f, LOGIN_SINGLE_MAX_WIDTH.value, 0.01f)
        assertEquals(480f, LOGIN_CARD_MAX_WIDTH.value, 0.01f)
        assertEquals(1280f, LOGIN_WIDE_MAX_WIDTH.value, 0.01f)
        assertEquals(420f, LOGIN_WIDE_LEFT_MAX.value, 0.01f)
        assertEquals(260f, LOGIN_COMPACT_LEFT_MIN.value, 0.01f)
        assertEquals(300f, LOGIN_COMPACT_LEFT_MAX.value, 0.01f)
        assertEquals(0.42f, LOGIN_WIDE_LEFT_FRACTION, 0.001f)
        // 字号单点在 core/ui（TEXT_SPLIT_MAX_FONT_SCALE=1.3），Login 不再自带常量
    }
}
