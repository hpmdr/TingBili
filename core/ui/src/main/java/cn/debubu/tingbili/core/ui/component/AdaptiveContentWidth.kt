package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 大屏居中限宽：窗口宽于 [maxWidth] 时内容居中并封顶，避免列表行/搜索框被平板横屏拉成超长条。
 *
 * 宽度比屏幕窄时等价于 fillMaxWidth（手机无变化）；上限取 Expanded 断点 840dp，
 * 与窗口尺寸类分档一致。父级无需是居中容器，wrapContentWidth 自带居中。
 */
fun Modifier.centeredContentWidth(maxWidth: Dp = 840.dp): Modifier =
    fillMaxWidth()
        .wrapContentWidth(Alignment.CenterHorizontally)
        .widthIn(max = maxWidth)
