package cn.debubu.tingbili.feature.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.TingBiliType
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.launch

/** 倍速最小值 */
internal const val SPEED_MIN = 0.5f
/** 倍速最大值 */
internal const val SPEED_MAX = 3.0f
/** 倍速步进（0.05x） */
internal const val SPEED_STEP = 0.05f
/** 常用倍速预设（与设计稿一致：1.0 / 1.25 / 1.5 / 2.0） */
internal val SPEED_PRESETS = listOf(1.0f, 1.25f, 1.5f, 2.0f)

/**
 * 把任意倍速收敛到 [SPEED_MIN]~[SPEED_MAX] 内、按 0.05 对齐的合法档位。
 * 用「百分之一」整数中间量量化，避免 1.0f + 0.05f 这类浮点漂移累积成 1.1000001。
 */
internal fun normalizeSpeed(value: Float): Float {
    // 上游（DataStore 异常值 / 算术）可能给出 NaN/Inf，先收敛到默认档，别让 0.0 进播放器
    if (!value.isFinite()) return 1f
    val clamped = value.coerceIn(SPEED_MIN, SPEED_MAX)
    val fiftieths = (clamped / SPEED_STEP).roundToInt()
    return fiftieths * 5 / 100f
}

/** 入口胶囊简洁格式：一位小数够用时给一位，否则两位（1.0x / 1.1x / 1.25x）。 */
internal fun formatSpeedCompact(speed: Float): String {
    val hundredths = (speed * 100f).roundToInt()
    return if (hundredths % 10 == 0) {
        String.format(Locale.ROOT, "%.1fx", speed)
    } else {
        String.format(Locale.ROOT, "%.2fx", speed)
    }
}

/** 面板大号读数：固定两位小数（1.00 / 1.25 / 1.05）。 */
internal fun formatSpeedDetailed(speed: Float): String =
    String.format(Locale.ROOT, "%.2f", speed)

/** 倍速语速标签（面板标题旁）。 */
internal fun speedDescription(speed: Float): String = when {
    speed < 1.0f -> "慢速精听"
    abs(speed - 1.0f) < 0.001f -> "正常语速"
    speed <= 1.35f -> "轻快省时"
    speed <= 1.85f -> "高效信息流"
    else -> "极速刷播客"
}

/**
 * 播放倍速底部弹窗：预设胶囊 + 0.05x 步进滑杆 + 左右微调。
 *
 * 提交语义：滑杆拖动只改本地草稿，**松手才提交**（避免拖动期间反复写 DataStore
 * 与触发 DSP 变速探测）；预设与 ± 按钮立即提交。提交失败（本机 DSP 不吃变速）
 * 时草稿回落到实际速度，界面与声音保持一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpeedSheet(
    currentSpeed: Float,
    onCommit: (Float) -> Deferred<Boolean>,
    onDismiss: () -> Unit,
    /** 内嵌信息页时隐藏底部「完成」键（无弹层可关） */
    showDoneButton: Boolean = true,
    /** 内嵌进已有滚动容器时去掉自带纵向滚动，避免嵌套滚动冲突 */
    inline: Boolean = false,
) {
    // 草稿：拖动时只改显示，松手/点预设才提交
    var draft by remember(currentSpeed) { mutableStateOf(normalizeSpeed(currentSpeed)) }
    val actualSpeed by rememberUpdatedState(currentSpeed)
    val scope = rememberCoroutineScope()

    fun commit(target: Float) {
        val normalized = normalizeSpeed(target)
        draft = normalized
        scope.launch {
            val applied = onCommit(normalized).await()
            // 被 DSP 丢弃时实际速度没变，把草稿拉回去，别让读数骗人
            if (!applied) draft = normalizeSpeed(actualSpeed)
        }
    }

    // 页内浮层正文：外壳（遮罩/手柄/关闭）由 SheetOverlayHost 提供，本函数只负责内容
    // 矮窗（横屏）同组件收紧间距腾高：正常高度不变，矮窗下尽量免滚；滚动只作超限兜底
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val compact = maxHeight < 520.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (inline) Modifier else Modifier.verticalScroll(rememberScrollState()))
                .padding(horizontal = 20.dp)
                .padding(bottom = if (compact) 16.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
        ) {
            SpeedSheetHeader(draft = draft, onReset = { commit(1.0f) }, compact = compact)
            SpeedPresetGrid(draft = draft, onSelect = { commit(it) }, compact = compact)
            SpeedFineTuneCard(
                draft = draft,
                onDraftChange = { draft = it },
                onCommit = { commit(it) },
                compact = compact,
            )
            if (showDoneButton) {
                Surface(
                    onClick = onDismiss,
                    shape = TingBiliShapes.xLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "完成",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (compact) 11.dp else 14.dp),
                    )
                }
            }
        }
    }
}

/** 头部：标题 + 语速标签 + 右侧大号读数（非 1.0x 时给出恢复按钮）。 */
@Composable
private fun SpeedSheetHeader(draft: Float, onReset: () -> Unit, compact: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "播放倍速",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = TingBiliShapes.small,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                ) {
                    Text(
                        text = speedDescription(draft),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            if (!compact) {
                Text(
                    text = "支持快捷点选或 0.05x 精细微调",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (abs(draft - 1.0f) > 0.001f) {
                TextButton(onClick = onReset) { Text("恢复 1.0x") }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatSpeedDetailed(draft),
                    style = TingBiliType.numericOf(MaterialTheme.typography.headlineMedium),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "x",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

/** 常用倍速四宫格；命中当前值的胶囊用主色描边高亮。 */
@Composable
private fun SpeedPresetGrid(draft: Float, onSelect: (Float) -> Unit, compact: Boolean = false) {
    Column {
        Text(
            text = "常用倍速",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SPEED_PRESETS.forEach { preset ->
                val selected = abs(preset - draft) < 0.001f
                Surface(
                    onClick = { onSelect(preset) },
                    shape = TingBiliShapes.large,
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = formatSpeedCompact(preset),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (compact) 9.dp else 12.dp),
                    )
                }
            }
        }
    }
}

/** 精细调节卡片：步进说明 + −0.05 / 滑杆 / +0.05 + 底部刻度文字。 */
@Composable
private fun SpeedFineTuneCard(
    draft: Float,
    onDraftChange: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    compact: Boolean = false,
) {
    val canDecrease = draft > SPEED_MIN + 0.001f
    val canIncrease = draft < SPEED_MAX - 0.001f
    Surface(
        shape = TingBiliShapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(if (compact) 10.dp else 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "精细调节 (步进 0.05x)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "范围 0.50x ~ 3.00x",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpeedStepButton(
                    increase = false,
                    enabled = canDecrease,
                    onClick = { onCommit(draft - SPEED_STEP) },
                )
                SpeedSlider(
                    value = draft,
                    onValueChange = onDraftChange,
                    onValueChangeFinished = { onCommit(draft) },
                    modifier = Modifier.weight(1f),
                )
                SpeedStepButton(
                    increase = true,
                    enabled = canIncrease,
                    onClick = { onCommit(draft + SPEED_STEP) },
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("0.5x", "1.0x", "1.5x", "2.0x", "2.5x", "3.0x").forEach { label ->
                    val major = label == "1.0x"
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (major) FontWeight.Medium else FontWeight.Normal,
                        color = if (major) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        },
                    )
                }
            }
        }
    }
}

/** ±0.05 微调按钮：到边界时压暗并吞掉点击。 */
@Composable
private fun SpeedStepButton(increase: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = { if (enabled) onClick() },
        shape = TingBiliShapes.large,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier
            .size(48.dp)
            .alpha(if (enabled) 1f else 0.35f),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = if (increase) Icons.Filled.Add else Icons.Filled.Remove,
                contentDescription = if (increase) "加速0.05倍" else "减速0.05倍",
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "0.05",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/**
 * 倍速滑杆：4dp→6dp 细轨 + 粉色填充 + 6 个关键刻度 + 圆点手柄，逐档触感。
 * 取值恒为 [SPEED_MIN]~[SPEED_MAX] 内按 0.05 对齐的合法档位。
 */
@Composable
private fun SpeedSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val tickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val haptic = LocalHapticFeedback.current
    val onChange by rememberUpdatedState(onValueChange)
    val onFinish by rememberUpdatedState(onValueChangeFinished)
    val current by rememberUpdatedState(value)
    var dragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(
        targetValue = if (dragging) 1.5f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "speedSliderThumb",
    )
    val fraction = ((value - SPEED_MIN) / (SPEED_MAX - SPEED_MIN)).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                setProgress { target ->
                    val raw = SPEED_MIN + target.coerceIn(0f, 1f) * (SPEED_MAX - SPEED_MIN)
                    onChange(normalizeSpeed(raw))
                    true
                }
            }
            .pointerInput(Unit) {
                val inset = 12.dp.toPx()
                val trackWidth = (size.width - inset * 2f).coerceAtLeast(1f)

                fun emit(x: Float) {
                    val ratio = ((x - inset) / trackWidth).coerceIn(0f, 1f)
                    val raw = SPEED_MIN + ratio * (SPEED_MAX - SPEED_MIN)
                    val next = normalizeSpeed(raw)
                    if (next != current) {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onChange(next)
                    }
                }

                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    dragging = true
                    val startValue = current
                    emit(down.position.x)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) break
                        if (change.changedToUpIgnoreConsumed()) {
                            change.consume()
                            emit(change.position.x)
                            break
                        }
                        if (change.positionChanged()) {
                            emit(change.position.x)
                            change.consume()
                        }
                    }
                    dragging = false
                    // 只有真的改了值才提交，点在原位不落盘
                    if (current != startValue) onFinish()
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val inset = 12.dp.toPx()
            val trackWidth = (size.width - inset * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val trackHeight = 6.dp.toPx()
            val trackRadius = CornerRadius(trackHeight / 2f)
            val activeWidth = trackWidth * fraction
            val thumbX = inset + activeWidth

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(inset, centerY - trackHeight / 2f),
                size = Size(trackWidth, trackHeight),
                cornerRadius = trackRadius,
            )
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(inset, centerY - trackHeight / 2f),
                    size = Size(activeWidth, trackHeight),
                    cornerRadius = trackRadius,
                )
            }

            // 关键刻度：0.5 / 1.0 / 1.5 / 2.0 / 2.5 / 3.0（1.0x 用主色点出参考位）
            for (index in 0..5) {
                val x = inset + trackWidth * index / 5f
                val major = index == 1
                drawCircle(
                    color = if (major) activeColor.copy(alpha = 0.9f) else tickColor,
                    radius = if (major) 3.dp.toPx() else 2.dp.toPx(),
                    center = Offset(x, centerY),
                )
            }

            drawCircle(
                color = activeColor,
                radius = 7.dp.toPx() * thumbScale,
                center = Offset(thumbX, centerY),
            )
        }
    }
}
