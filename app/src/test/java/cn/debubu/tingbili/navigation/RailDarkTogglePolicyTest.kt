package cn.debubu.tingbili.navigation

import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.model.DarkMode
import cn.debubu.tingbili.core.ui.component.darkModeAfterToggle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导航轨底明暗钮政策回归（用户决议 O2：宽屏轨底、竖屏头钮原位，同一偏好源）：
 * 矮窗门控边界（407dp 横屏显示、阈值下隐藏、fontScale 维度）+ 切换目标档位单点口径。
 * 阈值推导见 `shouldShowRailDarkToggle` KDoc：H ≥ 320 + 64×max(1, fontScale)（dp）。
 */
class RailDarkTogglePolicyTest {

    @Test
    fun `toggle targets explicit mode opposite effective dark`() {
        // 单点已下沉 core:ui（MainViewModel/MeViewModel 共用），此处改指新位置回归
        assertEquals(DarkMode.LIGHT, darkModeAfterToggle(currentEffectiveDark = true))
        assertEquals(DarkMode.DARK, darkModeAfterToggle(currentEffectiveDark = false))
    }

    @Test
    fun `rail toggle shows on 407dp landscape phone at default font scale`() {
        assertTrue(shouldShowRailDarkToggle(407.dp, fontScale = 1.0f))
        // 阈值 384dp：恰达显示、差 1dp 隐藏
        assertTrue(shouldShowRailDarkToggle(384.dp, fontScale = 1.0f))
        assertFalse(shouldShowRailDarkToggle(383.dp, fontScale = 1.0f))
    }

    @Test
    fun `rail toggle hides on short split windows below threshold`() {
        assertFalse(shouldShowRailDarkToggle(360.dp, fontScale = 1.0f))
        assertFalse(shouldShowRailDarkToggle(320.dp, fontScale = 1.0f))
        assertFalse(shouldShowRailDarkToggle(280.dp, fontScale = 1.0f))
    }

    @Test
    fun `rail toggle threshold grows with font scale`() {
        // fontScale 1.3 阈值 403.2dp：407dp 仍显示；1.5 阈值 416dp：407dp 隐藏（标签行高随字号增长）
        assertTrue(shouldShowRailDarkToggle(407.dp, fontScale = 1.3f))
        assertFalse(shouldShowRailDarkToggle(407.dp, fontScale = 1.5f))
        // 2x 字体下 407dp 横屏门控隐藏（轨仍恒显，仅明暗钮叶子不组合）
        assertFalse(shouldShowRailDarkToggle(407.dp, fontScale = 2.0f))
        assertTrue(shouldShowRailDarkToggle(416.dp, fontScale = 1.5f))
        // fontScale <1 按 1.0 计（图标与间距不随字号缩放、56dp 下限兜底）
        assertTrue(shouldShowRailDarkToggle(384.dp, fontScale = 0.85f))
        assertFalse(shouldShowRailDarkToggle(383.dp, fontScale = 0.85f))
    }

    @Test
    fun `rail width fits 48dp toggle hot zone centered`() {
        // 仅保留常量 sanity（不冒充行为覆盖，行为覆盖见上三条门控用例）
        assertEquals(80.dp, NAV_RAIL_WIDTH)
        assertTrue(NAV_RAIL_WIDTH > 48.dp)
    }
}
