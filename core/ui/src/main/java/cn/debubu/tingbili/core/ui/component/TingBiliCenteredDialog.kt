package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp

/**
 * 居中无输入弹窗显示时是否先收底层页面 IME（纯函数，可单测）：弹窗自身无聚焦输入
 * （如统一确认框）才收，含输入弹窗（[inputFocused] 首帧已聚焦）不收——其键盘由
 * [SheetOverlayHost] 的 docked `imePadding()` / 悬浮半屏预留承接，收起会把它自己的操作区打掉。
 */
internal fun shouldHideUnderlyingImeOnCenteredDialogShow(initialInputFocused: Boolean): Boolean =
    !initialInputFocused

/**
 * 居中弹层底座：与页面同窗口，复用 [SheetOverlayHost] 的尺寸/安全区/键盘与返回键处理。
 * 标题与底部操作区固定，正文区按剩余高度自动滚动，避免矮窗/大字体/键盘把按钮挤出屏幕。
 * [inputFocused] 由含文本输入的弹层传入（透传 [SheetOverlayHost]）：docked 键盘由根
 * `imePadding()` 压缩可用高；悬浮键盘不报 IME 时触发底部半屏预留，避免输入框与操作区被盖。
 *
 * 无自带输入的居中弹窗（统一确认框等）另有一层：显示时主动隐藏底层页面 IME 并清焦点
 * （收起动画期间 docked inset 仍由根 `imePadding()` 兜底）。根因：这类弹窗打开时键盘可能
 * 正盖在底层页面输入框上（左栏/轨签离开带未保存输入的页面直接弹确认），而悬浮键盘不报
 * `WindowInsets.ime`、半屏预留又以「弹窗内输入聚焦」为门控，两条既有路径都看不见它，
 * 居中面板的按钮会被永久盖住，须先按 back 收键盘才能点。隐藏 IME 是对无键盘场景的空操作
 * （不引入上移/留白），悬浮与 docked 键盘同走系统 hideSoftInput 路径；清焦点防其在弹窗
 * 关闭后自动重弹，文本本身由页面/VM 状态持有、不因失焦丢失，再点输入框即可重弹键盘。
 * 判定取首帧 [inputFocused] 并冻结：含输入弹窗开场后用户点入自家输入框时不反复触发收起。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TingBiliCenteredDialog(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit,
    inputFocused: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 首帧门控冻结（见类注释）：无条件组合的 remember/LaunchedEffect 槽位不随聚焦翻转增删。
    val hideUnderlyingImeOnShow = remember { shouldHideUnderlyingImeOnCenteredDialogShow(inputFocused) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(Unit) {
        if (hideUnderlyingImeOnShow) {
            keyboardController?.hide()
            focusManager.clearFocus()
        }
    }
    SheetOverlayHost(onDismiss = onDismiss, centered = true, inputFocused = inputFocused) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
            Column(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                content = content,
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                actions()
            }
        }
    }
}
