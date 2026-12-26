package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import cn.debubu.tingbili.core.ui.component.TingBiliBottomSheet
import cn.debubu.tingbili.core.ui.theme.LocalDarkAmoled
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.core.ui.theme.PickerOverlayBlack
import cn.debubu.tingbili.core.ui.theme.PickerOverlayRing
import cn.debubu.tingbili.core.ui.theme.PickerOverlayWhite
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.brandedColorScheme

@Composable
private fun ColorSwatch(color: Color) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(TingBiliShapes.full)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, TingBiliShapes.full),
    )
}

@Composable
internal fun CustomColorSheet(
    vm: AppearanceViewModel,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val darkTheme = LocalDarkTheme.current
    val darkAmoled = LocalDarkAmoled.current
    // HSV 草稿在 VM：色相 0..360、饱和 0..1、明度钳在 0.15..1（过暗的 seed 整套 tonal 会崩，沿用旧下限）
    val hue = vm.draftHue
    val saturation = vm.draftSaturation
    val brightness = vm.draftBrightness
    val hexText = vm.draftHexText
    val hexError = vm.draftHexError
    val previewColor = remember(hue, saturation, brightness) {
        Color(hsvToArgb(hue, saturation, brightness))
    }
    fun syncDraft(h: Float, sat: Float, v: Float) = vm.syncDraft(h, sat, v)
    // 手势回调经 rememberUpdatedState 包一层：pointerInput(Unit) 常驻不重启，闭包永远读最新值
    val onSvPoint by rememberUpdatedState { p: Offset, size: Size ->
        syncDraft(
            hue,
            (p.x / size.width).coerceIn(0f, 1f),
            (0.15f + (1f - p.y / size.height) * 0.85f).coerceIn(0.15f, 1f),
        )
    }
    val onHuePoint by rememberUpdatedState { p: Offset, size: Size ->
        syncDraft((p.x / size.width * 360f).coerceIn(0f, 360f), saturation, brightness)
    }
    // 预览直接用落库同一套生成逻辑：所见即生效后的主题
    val scheme = remember(previewColor, darkTheme, darkAmoled) {
        brandedColorScheme(previewColor, darkTheme, darkAmoled)
    }
    // 取色板叠加层与 hue 无关：remember 常驻，拖动时 Draw 期只读不分配。
    // 覆盖层/选环是取色器白名单 Token（TingBiliTokens.PickerOverlay*），不随主题角色变化。
    val svWhiteOverlay = remember { Brush.horizontalGradient(listOf(PickerOverlayWhite, Color.Transparent)) }
    val svBlackOverlay = remember { Brush.verticalGradient(listOf(Color.Transparent, PickerOverlayBlack)) }
    // 色相彩虹条本身是色相数据（动态 HSV 生成），不是界面主题色。
    val hueRainbow = remember { Brush.horizontalGradient((0..6).map { Color(hsvToArgb(it * 60f, 1f, 1f)) }) }
    val svBaseColor = remember(hue) { Color(hsvToArgb(hue, 1f, 1f)) }

    TingBiliBottomSheet(
        title = "自定义主题色",
        subtitle = "拖动选色，下方实时预览整套主题；应用后更新整个界面。",
        onDismissRequest = onDismiss,
        contentScrollable = false,
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
            Button(onClick = { onApply(previewColor.toArgb()) }) { Text("应用") }
        },
    ) {
        // 单一滚动层（外层 TingBiliSheetContent 不再包 verticalScroll）：取色板高度按弹窗剩余高度自适应
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val paletteHeight = (maxHeight * 0.45f).coerceIn(100.dp, 200.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 整套 tonal 预览：主色 / 容器 / 点缀
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TonalPill(label = "主色", bg = scheme.primary, fg = scheme.onPrimary, hex = scheme.primary.toHex(), modifier = Modifier.weight(1f))
                    TonalPill(label = "容器", bg = scheme.secondaryContainer, fg = scheme.onSecondaryContainer, hex = scheme.secondaryContainer.toHex(), modifier = Modifier.weight(1f))
                    TonalPill(label = "点缀", bg = scheme.tertiary, fg = scheme.onTertiary, hex = scheme.tertiary.toHex(), modifier = Modifier.weight(1f))
                }
                // 二维板：横轴饱和、纵轴明度，底色随色相走
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(paletteHeight)
                        .clip(TingBiliShapes.medium)
                        .pickGesture(onPoint = onSvPoint)
                        .semantics { contentDescription = "饱和度和明度二维取色板" },
                ) {
                    val w = size.width
                    val h = size.height
                    drawRect(svBaseColor)
                    drawRect(svWhiteOverlay)
                    drawRect(svBlackOverlay)
                    val cx = saturation * w
                    val cy = (1f - (brightness - 0.15f) / 0.85f) * h
                    val center = Offset(cx, cy)
                    drawCircle(previewColor, radius = 10.dp.toPx(), center = center)
                    drawCircle(
                        PickerOverlayWhite,
                        radius = 12.dp.toPx(),
                        center = center,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawCircle(
                        PickerOverlayRing,
                        radius = 13.5.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
                // 色相彩虹条
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(TingBiliShapes.full)
                        .pickGesture(onPoint = onHuePoint)
                        .semantics { contentDescription = "色相取色条" },
                ) {
                    drawRect(hueRainbow)
                    val cx = hue / 360f * size.width
                    val center = Offset(cx, size.height / 2)
                    drawCircle(
                        PickerOverlayWhite,
                        radius = 13.dp.toPx(),
                        center = center,
                        style = Stroke(width = 3.dp.toPx()),
                    )
                    drawCircle(
                        PickerOverlayRing,
                        radius = 14.5.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
                // Hex 输入：输满 7 位才解析，避免输入过程中误报
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { vm.updateHexInput(it) },
                        label = { Text("Hex") },
                        placeholder = { Text("#E91E63") },
                        singleLine = true,
                        isError = hexError,
                        supportingText = if (hexError) {
                            { Text("格式应为 #RRGGBB") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "十六进制颜色值" },
                    )
                    Spacer(Modifier.size(10.dp))
                    ColorSwatch(previewColor)
                }
            }
        }
    }
}

/** 点按+拖拽通用手势：消费位移避免跟 BottomSheet 滚动打架。 */
@Composable
private fun Modifier.pickGesture(
    onPoint: (Offset, Size) -> Unit,
): Modifier {
    // key 必须用 Unit 常驻：回调每帧都变，若拿回调当 key，拖动中 detector 会反复重启，
    // 手势被取消、尾段丢失；用 rememberUpdatedState 在内部读最新值。
    val latestPoint = rememberUpdatedState(onPoint)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            latestPoint.value(down.position, size.toSize())
            do {
                val event = awaitPointerEvent()
                event.changes.forEach { it.consume() }
                event.changes.firstOrNull()?.position?.let { latestPoint.value(it, size.toSize()) }
            } while (event.changes.any { it.pressed })
        }
    }
}

@Composable
private fun TonalPill(
    label: String,
    bg: Color,
    fg: Color,
    hex: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(TingBiliShapes.medium)
            .background(bg)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = fg)
        Text(hex, style = MaterialTheme.typography.labelSmall, color = fg)
    }
}

internal fun hsvToArgb(h: Float, s: Float, v: Float): Int =
    android.graphics.Color.HSVToColor(floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0.15f, 1f)))

/** 解析 #RRGGBB（# 可省略），成功返回 HSV，失败返回 null。 */
internal fun parseHexToHsv(input: String): FloatArray? {
    val clean = input.trim().removePrefix("#")
    if (!clean.matches(Regex("[0-9a-fA-F]{6}"))) return null
    val argb = android.graphics.Color.parseColor("#$clean")
    return FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }
        .also { it[2] = it[2].coerceAtLeast(0.15f) }
}

internal fun Color.toHex(): String = String.format("#%06X", toArgb() and 0xFFFFFF)
