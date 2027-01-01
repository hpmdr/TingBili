package cn.debubu.tingbili.feature.player

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SleepTimerInputTest {

    @Test
    fun `presets start at 30 and cover common durations`() {
        assertEquals(listOf(30, 60, 90, 120, 240), SLEEP_PRESETS)
    }

    @Test
    fun `custom range is 30 to 600`() {
        assertEquals(30, SLEEP_MIN_MIN)
        assertEquals(600, SLEEP_MAX_MIN)
    }

    @Test
    fun `blank and non-numeric input are errors`() {
        assertEquals("请输入分钟数", sleepCustomError(""))
        assertEquals("请输入分钟数", sleepCustomError("   "))
        assertEquals("请输入数字", sleepCustomError("ab"))
    }

    @Test
    fun `out of range input is error`() {
        assertEquals("请输入 30~600 分钟", sleepCustomError("29"))
        assertEquals("请输入 30~600 分钟", sleepCustomError("601"))
    }

    @Test
    fun `arbitrary integers in range are valid`() {
        assertNull(sleepCustomError("30"))
        assertNull(sleepCustomError("45"))
        assertNull(sleepCustomError("600"))
    }
    @Test
    fun `end clock adds minutes to now`() {
        assertEquals("23:35", sleepEndClockLabel(60, LocalTime.of(22, 35)))
    }

    @Test
    fun `end clock wraps past midnight`() {
        assertEquals("00:20", sleepEndClockLabel(30, LocalTime.of(23, 50)))
    }

    @Test
    fun `floating ime reserve is half of the scroll viewport`() {
        // 悬浮键盘不报 WindowInsets.ime：按滚动视口高一半在内容底部留滚动余量
        assertEquals(276.dp, sleepTimerImeReserveHeight(552.dp))
        assertEquals(300.dp, sleepTimerImeReserveHeight(600.dp))
        // 无可用高（未测量/异常约束）不占位
        assertEquals(0.dp, sleepTimerImeReserveHeight(0.dp))
        assertEquals(0.dp, sleepTimerImeReserveHeight((-10).dp))
    }

    @Test
    fun `ime reserve policy only depends on focus and back dismiss flag`() {
        fun reserve(
            inline: Boolean = true,
            customOpen: Boolean = true,
            customFocused: Boolean = true,
            dismissedByKeyboardHide: Boolean = false,
        ) = shouldReserveSleepTimerIme(
            inline = inline,
            customOpen = customOpen,
            customFocused = customFocused,
            dismissedByKeyboardHide = dismissedByKeyboardHide,
        )

        // 悬浮 / docked 键盘聚焦（不读取系统 IME inset 信号）→ 追加余量
        assertTrue(reserve())
        // 按返回收起键盘（焦点可能仍在输入框）→ 归零
        assertFalse(reserve(dismissedByKeyboardHide = true))
        // 再次点击输入框 / 重新聚焦（收起标记清除）→ 恢复余量
        assertTrue(reserve(dismissedByKeyboardHide = false))
        // 竖屏 S 弹层（非内嵌侧栏）永不追加余量
        assertFalse(reserve(inline = false))
        // 未展开自定义输入 / 失焦 → 不追加
        assertFalse(reserve(customOpen = false))
        assertFalse(reserve(customFocused = false))
    }

    @Test
    fun `viewport tracker only reports docked hide after shrink and first frame is safe`() {
        // 首次取值只记基线，不误触发
        val first = TimerViewportHeightTracker()
        assertFalse(first.onViewportHeight(600.dp))
        // 悬浮键盘视口不变（反复同值）不触发
        assertFalse(first.onViewportHeight(600.dp))
        assertFalse(first.onViewportHeight(600.dp))
        // 未缩小过的窗口变大（旋转/分屏）只更新基线，不触发
        assertFalse(first.onViewportHeight(800.dp))
        assertFalse(first.onViewportHeight(800.dp))

        // docked 键盘弹起（视口显著变小，含多帧动画）不触发收起
        val docked = TimerViewportHeightTracker()
        assertFalse(docked.onViewportHeight(600.dp))
        assertFalse(docked.onViewportHeight(500.dp))
        assertFalse(docked.onViewportHeight(350.dp))
        assertFalse(docked.onViewportHeight(300.dp))
        // 回升不足阈值（仍在过渡/未达 48dp）不触发
        assertFalse(docked.onViewportHeight(330.dp))
        // 从最低点回升达到阈值 → 判为 docked 键盘收起，只触发一次
        assertTrue(docked.onViewportHeight(380.dp))
        assertFalse(docked.onViewportHeight(420.dp))
        assertFalse(docked.onViewportHeight(600.dp))
        assertFalse(docked.onViewportHeight(600.dp))
        // 再次弹起/收起可再次触发
        assertFalse(docked.onViewportHeight(350.dp))
        assertTrue(docked.onViewportHeight(600.dp))
        // reset 后重新开始计时，首次取值不触发
        docked.reset()
        assertFalse(docked.onViewportHeight(400.dp))
        assertFalse(docked.onViewportHeight(600.dp))
    }
}
