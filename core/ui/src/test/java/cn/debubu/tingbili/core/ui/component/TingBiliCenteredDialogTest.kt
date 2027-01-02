package cn.debubu.tingbili.core.ui.component

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 居中弹窗显示时收底层 IME 的门控（L-06 复验 P1，纯函数）：
 * - 无自带输入（首帧 inputFocused=false，如统一确认框）：显示时先藏底层页面 IME 并清焦点，
 *   免悬浮键盘（不报 WindowInsets.ime）盖住取消/确认按钮；无键盘时 hide 为 no-op、无上移留白；
 * - 自带输入已聚焦（首帧 true，如新建收藏夹）：不收，面板由 SheetOverlayHost 的
 *   imePadding/悬浮半屏预留承接，收起会误伤弹窗内操作区。
 * 悬浮键盘窗口遮挡本身无法在 Robolectric 复现，该门控只保证「何时触发收键盘」的决策；
 * 按钮可达性与取消保文本由 feature 层聚焦输入框组件测试覆盖，真机悬浮键盘为最终验点。
 */
class TingBiliCenteredDialogTest {

    @Test
    fun `non input centered dialog hides underlying ime on show`() {
        assertTrue(shouldHideUnderlyingImeOnCenteredDialogShow(initialInputFocused = false))
    }

    @Test
    fun `input focused centered dialog does not hide its own ime on show`() {
        assertFalse(shouldHideUnderlyingImeOnCenteredDialogShow(initialInputFocused = true))
    }
}
