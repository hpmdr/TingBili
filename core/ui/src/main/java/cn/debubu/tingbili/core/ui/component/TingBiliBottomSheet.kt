package cn.debubu.tingbili.core.ui.component

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 页内浮层（[SheetOverlayHost]）模态计数：>0 表示有同窗模态在场。
 * 由壳根提供共享实例（见 MainTabsScaffold），浮层组合时 +1、dispose 时 -1（DisposableEffect，
 * 防组合取消泄漏）；横屏贴边坨等壳层兄弟节点以此收起并禁交互。
 * 独立窗口 Dialog/ModalBottomSheet 不走此计数——它们自带窗口层级天然压在宿主之上，无需处理。
 */
val LocalSheetOverlayCount = compositionLocalOf { mutableIntStateOf(0) }

/** 底部表顶部圆角（Shape Scale 仅定义全圆角，底边保持直角）。 */
private val SHEET_TOP_SHAPE = RoundedCornerShape(
    topStart = TingBiliShapes.xxLarge.topStart,
    topEnd = TingBiliShapes.xxLarge.topEnd,
    bottomEnd = CornerSize(0),
    bottomStart = CornerSize(0),
)

/**
 * 让当前窗口（弹窗是独立 Dialog 窗口、与 Activity 窗口的状态栏设置互不相通）
 * 也隐藏状态栏。注意：实测 Dialog/Popup 窗口的 hide 请求会被系统忽略
 * （播放页横屏沉浸 + ModalBottomSheet 场景验证无效），故页内场景改用
 * [SheetOverlayHost] 页内容器；本函数保留给普通 Dialog 宿主自行尝试。
 */
@Composable
fun HideStatusBarsForDialogWindow(enabled: Boolean) {
    if (!enabled) return
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(view, context) {
        val window = findActivity(context)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose { }
    }
}

fun findActivity(context: Context): Activity? {
    var current: Context? = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}

/** 居中弹层纵向上下留白：面板最大高 ≤ 可用高 - 32dp。 */
internal val SHEET_CENTERED_VERTICAL_MARGIN = 32.dp

/** 底部表顶部留白：面板最大高 ≤ 可用高 - 56dp。 */
internal val SHEET_BOTTOM_VERTICAL_MARGIN = 56.dp

/** 面板旧的最小封顶高度：可用高充足时保留 160dp 下限，极矮视口按可用高收敛不溢出。 */
internal val SHEET_PANEL_MIN_MAX_HEIGHT = 160.dp

/** 系统上报 IME 高度达到该值才视为 docked 键盘已由根 `imePadding()` 有效避让；更低视为悬浮键盘未报。 */
internal val FLOATING_IME_REPORTED_MIN = 48.dp

/** 悬浮键盘兜底预留比例：可用高的一半（与 L-13 侧栏余量口径一致）。 */
internal const val FLOATING_IME_RESERVE_FRACTION = 0.5f

/** 输入聚焦后等待系统上报 docked IME 的时间（覆盖键盘弹起动画，避免误预留造成跳变）。 */
internal const val FLOATING_IME_SETTLE_MS = 200L

/** settle 后二次确认采样的短间隔：与首采样一起构成「两次都干净」门槛（见 [resolveFloatingImeSettled]）。 */
internal const val FLOATING_IME_CONFIRM_MS = 100L

/**
 * 「曾持续 docked」门控阈值：上报 ≥ [FLOATING_IME_REPORTED_MIN] 连续持续达到该时长才记为真 docked。
 * 取 300ms 与悬浮确认窗口（settle 200 + confirm 100）同长：能撑满整个确认窗口的 docked 视为真键盘，
 * 瞬时抖动（短于该时长回落）不锁存；真 docked 弹起后用户通常远在 300ms 后才收起，足够落入该门控。
 */
internal const val FLOATING_IME_SUSTAINED_DOCKED_MS = 300L

/**
 * 悬浮键盘兜底预留高度（纯函数，可单测）：
 * 部分悬浮键盘（如平板搜狗悬浮键盘）不报可靠 `WindowInsets.ime`，根 `imePadding()` 拿不到高度；
 * 输入聚焦且系统未上报有效 IME（< [FLOATING_IME_REPORTED_MIN]）时，底部预留可用高一半，
 * 让居中/底部面板整体让到覆盖式键盘上方；docked 键盘或非输入/未聚焦返回 0，不改变既有行为。
 */
internal fun resolveFloatingImeReserve(
    availableHeight: Dp,
    reportedImeBottom: Dp,
    inputFocused: Boolean,
): Dp {
    if (!inputFocused || availableHeight <= 0.dp) return 0.dp
    if (reportedImeBottom >= FLOATING_IME_REPORTED_MIN) return 0.dp
    return availableHeight * FLOATING_IME_RESERVE_FRACTION
}

/**
 * 「曾持续 docked」判定（纯函数，可单测）：带时间戳采样序列中存在一段「连续 ≥ [FLOATING_IME_REPORTED_MIN]」
 * 且首尾时间差 ≥ [FLOATING_IME_SUSTAINED_DOCKED_MS] 的运行段才为 true；采样掉到阈值下即重置该段计时。
 * 瞬时抖动只有孤立/短时采样（运行段时长 < 阈值），不触发；调用方在本轮聚焦结束时清空序列即重置门控。
 */
internal fun hasSustainedDocked(samples: List<Pair<Long, Dp>>): Boolean {
    var runStartMs: Long? = null
    for ((atMs, reportedImeBottom) in samples) {
        if (reportedImeBottom < FLOATING_IME_REPORTED_MIN) {
            runStartMs = null
        } else {
            val startMs = runStartMs ?: atMs
            runStartMs = startMs
            if (atMs - startMs >= FLOATING_IME_SUSTAINED_DOCKED_MS) return true
        }
    }
    return false
}

/**
 * 采样序列 → 悬浮键盘判定（纯函数，可单测）：至少两个采样，且最近两个采样都 < [FLOATING_IME_REPORTED_MIN]
 * 才判悬浮；最近任一采样 ≥ 阈值判 docked。调用方在 settle + 短间隔各采一次，并随上报跨阈值动态重采：
 * - 稳定悬浮：`[0, 0]` → true；
 * - 稳定 docked：`[300, 320]` → false；
 * - 悬浮瞬时抖动后回落：`[80, 0, 0]` → true（抖动后的两个干净采样重新确认，不再被单次采样锁存为 false）；
 * - docked 迟报：`[0, 0, 300]` → false（迟报出现即撤销悬浮预留）。
 * [sustainedDockedLatched] 为 true（本轮聚焦曾持续 docked，见 [hasSustainedDocked]）时恒 false：
 * 真 docked 被收起（上报回落）后不再回落判悬浮，避免面板无键盘时上浮留白；瞬时抖动未达持续阈值不置位。
 */
internal fun resolveFloatingImeSettled(
    samples: List<Dp>,
    sustainedDockedLatched: Boolean = false,
): Boolean {
    if (sustainedDockedLatched || samples.size < 2) return false
    return samples.takeLast(2).all { it < FLOATING_IME_REPORTED_MIN }
}

/** 浮层高度预算：底部键盘预留 + 面板最大高度（纯函数，可单测）。 */
internal data class SheetHeightBudget(
    val bottomReserve: Dp,
    val panelMaxHeight: Dp,
)

/**
 * 计算 [SheetOverlayHost] 高度预算：
 * - [availableHeight] 为根 `imePadding()` 之后的可用高（docked 键盘弹起时已被压缩）；
 * - 悬浮键盘未报 IME 且输入聚焦 settle 后按 [resolveFloatingImeReserve] 在底部预留；
 * - 面板最高不超过剩余可用高：剩余高足够时保留旧上下边距/160dp 下限，极矮视口直接收敛到可用高，
 *   避免旧 `coerceAtLeast(160.dp)` 反向撑出视口、把底部按钮压到键盘下。
 * - [floatingImeSettled] 默认 false 与 [SheetOverlayHost] 生产初值一致：漏传时不立刻半屏预留，
 *   须 settle 确认悬浮后才预留。
 */
internal fun resolveSheetHeightBudget(
    availableHeight: Dp,
    centered: Boolean,
    reportedImeBottom: Dp = 0.dp,
    inputFocused: Boolean = false,
    floatingImeSettled: Boolean = false,
): SheetHeightBudget {
    if (availableHeight <= 0.dp) return SheetHeightBudget(bottomReserve = 0.dp, panelMaxHeight = 0.dp)
    val reserve = resolveFloatingImeReserve(
        availableHeight = availableHeight,
        reportedImeBottom = reportedImeBottom,
        inputFocused = inputFocused && floatingImeSettled,
    )
    val usable = (availableHeight - reserve).coerceAtLeast(0.dp)
    if (usable <= 0.dp) return SheetHeightBudget(bottomReserve = reserve, panelMaxHeight = 0.dp)
    val verticalMargin = if (centered) SHEET_CENTERED_VERTICAL_MARGIN else SHEET_BOTTOM_VERTICAL_MARGIN
    val panelMaxHeight = (usable - verticalMargin)
        .coerceAtLeast(minOf(usable, SHEET_PANEL_MIN_MAX_HEIGHT))
        .coerceAtMost(usable)
    return SheetHeightBudget(bottomReserve = reserve, panelMaxHeight = panelMaxHeight)
}

/**
 * 页内底部浮层外壳：与宿主页面同窗口（不新开窗口），故宿主的沉浸状态栏策略
 * 全程有效、不会闪。横竖屏共用同一容器：底部锚定、宽最大 640dp（M3 底部弹窗规范）、
 * 高不超过可用高减 56dp（规范 top margin）、拖拽手柄下拉关闭、点遮罩/返回关闭。
 * [centered]=true 时改为居中面板（阻塞提示类），四角圆角、宽最大 560dp
 * （实际宽 = min(560dp, 可用宽 - 左右共 48dp)）、高不超过可用高减 32dp。
 * 根 `imePadding()` 统一消费 docked 键盘 inset；悬浮键盘不报 IME 时由含输入弹层传
 * [inputFocused] 触发半屏底部预留（[resolveSheetHeightBudget]），面板始终不超过可用高，
 * 内容超高由内容自身的高上限+滚动兜底，底部操作区保持可见。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetOverlayHost(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    showHandle: Boolean = true,
    /** 弹层内文本输入当前是否聚焦（默认 false；仅含输入框的弹层传入，非输入弹层布局不变）。 */
    inputFocused: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler { onDismiss() }
    // 模态计数 +1/-1 成对（DisposableEffect 防取消泄漏）：壳层兄弟节点（如横屏坨）据此禁交互
    val sheetOverlayCounter = LocalSheetOverlayCount.current
    DisposableEffect(sheetOverlayCounter) {
        sheetOverlayCounter.intValue++
        onDispose { sheetOverlayCounter.intValue-- }
    }
    val slideY = remember { Animatable(1200f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) {
        slideY.animateTo(0f, animationSpec = tween(durationMillis = 260))
    }
    val dismissThresholdPx = with(LocalDensity.current) { 110.dp.toPx() }
    // 只有含输入弹层且输入聚焦时才订阅 IME 原始高度，避免普通弹层随键盘动画无谓重组
    val density = LocalDensity.current
    val reportedImeBottom = if (inputFocused) {
        with(density) { WindowInsets.ime.getBottom(this).toDp() }
    } else {
        0.dp
    }
    val latestImeBottom by rememberUpdatedState(reportedImeBottom)
    // 聚焦后等键盘弹起动画跑一段再判：docked 键盘期间即上报有效 IME，不触发预留；
    // 悬浮键盘始终报不到有效高度，才把底部预留半屏（与 L-13 的悬浮键盘兜底同思路）。
    // 判定不单次锁存：上报跨阈值进 key 动态重判——迟报 docked 出现即撤销预留（effect 重启先清标记）；
    // 悬浮瞬时抖动回落后 effect 重新 settle 并以两个干净采样确认（见 resolveFloatingImeSettled），
    // 不再须失焦再聚焦。抖动落在采样窗口外时由跨阈值事件覆盖，窗口内由二次采样门槛兜底。
    // 例外门控：本轮聚焦见过「持续 docked」（hasSustainedDocked）后，上报回落（IME 自带按键收起键盘）
    // 不再回落判悬浮（imeSamples 保留至失焦才清），避免无键盘时面板上浮留白；瞬时抖动未达持续阈值不锁存。
    var floatingImeSettled by remember { mutableStateOf(false) }
    var imeSamples by remember { mutableStateOf<List<Pair<Long, Dp>>>(emptyList()) }
    val reportedImeDocked = reportedImeBottom >= FLOATING_IME_REPORTED_MIN
    LaunchedEffect(inputFocused, reportedImeDocked) {
        floatingImeSettled = false
        if (!inputFocused) {
            // 聚焦结束重置本轮样本（含持续 docked 门控），新聚焦重新判定
            imeSamples = emptyList()
        } else {
            imeSamples = imeSamples + (SystemClock.uptimeMillis() to latestImeBottom)
            if (reportedImeDocked) {
                // 持续到门控阈值再记一采样：此间跨阈值回落会取消本 effect，瞬时抖动不留持续段
                delay(FLOATING_IME_SUSTAINED_DOCKED_MS)
                imeSamples = imeSamples + (SystemClock.uptimeMillis() to latestImeBottom)
            } else if (!hasSustainedDocked(imeSamples)) {
                delay(FLOATING_IME_SETTLE_MS)
                val firstSample = latestImeBottom
                imeSamples = imeSamples + (SystemClock.uptimeMillis() to firstSample)
                delay(FLOATING_IME_CONFIRM_MS)
                val secondSample = latestImeBottom
                imeSamples = imeSamples + (SystemClock.uptimeMillis() to secondSample)
                floatingImeSettled = resolveFloatingImeSettled(
                    samples = listOf(firstSample, secondSample),
                    sustainedDockedLatched = hasSustainedDocked(imeSamples),
                )
            }
            // 已持续 docked 且上报回落：floatingImeSettled 保持 false，本轮不再判悬浮
        }
    }
    // 根部统一消费键盘 inset：docked 键盘弹起时整个浮层布局缩到键盘上方（面板不被盖住）；
    // 内容自身朝键盘的 imePadding 因此自动为 0，不会重复叠加
    BoxWithConstraints(modifier = modifier.fillMaxSize().imePadding()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() },
        )
        val heightBudget = resolveSheetHeightBudget(
            availableHeight = maxHeight,
            centered = centered,
            reportedImeBottom = reportedImeBottom,
            inputFocused = inputFocused,
            floatingImeSettled = floatingImeSettled,
        )
        val panelMaxHeight = heightBudget.panelMaxHeight
        // 居中弹层统一上限 560dp（实际宽 = min(560dp, 可用宽-48dp)）；底部表维持 640dp
        val panelMaxWidth = if (centered) 560.dp else 640.dp
        val hostMaxWidth = maxWidth
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                .padding(
                    start = if (centered) 24.dp else 0.dp,
                    end = if (centered) 24.dp else 0.dp,
                    bottom = heightBudget.bottomReserve,
                ),
            contentAlignment = if (centered) Alignment.Center else Alignment.BottomCenter,
        ) {
            val panelShape = if (centered) TingBiliShapes.xxLarge else SHEET_TOP_SHAPE
            // 居中：先限最大宽再 fillMaxWidth，父宽≥560 收在 560、父宽<560 收缩为可用宽；
            // 非居中底部表保持原 fraction + 640dp 夹取逻辑不变
            val panelWidthModifier = if (centered) {
                Modifier.widthIn(max = panelMaxWidth).fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth((panelMaxWidth / hostMaxWidth).coerceIn(0f, 1f))
                    .widthIn(max = panelMaxWidth)
            }
            Surface(
                shape = panelShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shadowElevation = 8.dp,
                modifier = panelWidthModifier
                    .heightIn(max = panelMaxHeight)
                    .graphicsLayer { translationY = slideY.value }
                    .clip(panelShape),
            ) {
                Column(modifier = Modifier.heightIn(max = panelMaxHeight)) {
                    if (showHandle) {
                        // 拖拽手柄：下拉超阈值关闭，回弹复位（手柄区以外滚动/点击互不干扰）
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragEnd = {
                                            if (slideY.value > dismissThresholdPx) {
                                                onDismiss()
                                            } else {
                                                scope.launch {
                                                    slideY.animateTo(
                                                        0f,
                                                        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                                                    )
                                                }
                                            }
                                        },
                                        onVerticalDrag = { change, dragAmount ->
                                            val next = (slideY.value + dragAmount).coerceAtLeast(0f)
                                            scope.launch { slideY.snapTo(next) }
                                            change.consume()
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(32.dp)
                                    .height(4.dp)
                                    .clip(TingBiliShapes.full)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                            )
                        }
                    }
                    content()
                }
            }
        }
    }
}

/**
 * 设置类弹窗正文（标题左对齐、统一边距、高上限+超限滚动兜底、actions 固定底栏）。
 * [TingBiliBottomSheet]（ModalBottomSheet 外壳）与页内浮层共用本正文，内容只写一份。
 */
@Composable
fun TingBiliSheetContent(
    title: String,
    subtitle: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    contentScrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // 高度预算动态算：标题/副标题/actions 作为非 weight 子项先测量，
        // 正文用 weight(1f, fill=false) 只吃剩余高度（不再写死 182/110dp 预留，
        // 2x 字体或长副标题/多行按钮也不会把底部操作挤出面板）。
        val boundedHeight = constraints.hasBoundedHeight
        Column(modifier = Modifier.fillMaxWidth().imePadding().heightIn(max = maxHeight)) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            val contentModifier = Modifier
                .fillMaxWidth()
                .then(if (boundedHeight) Modifier.weight(1f, fill = false) else Modifier)
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .then(
                    if (contentScrollable) Modifier.verticalScroll(rememberScrollState())
                    else Modifier,
                )
            Column(modifier = contentModifier, content = content)
            if (actions != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.End,
                    content = actions,
                )
            }
        }
    }
}

/**
 * 设置类 BottomSheet 的统一样式（ModalBottomSheet 外壳）：设置类页继续用本外壳；
 * 播放页横屏沉浸场景请用 [SheetOverlayHost] + [TingBiliSheetContent] 页内版。
 * 正文按弹窗可用高度封顶：内容超高时内部滚动（正常尺寸下排布已装得下，滚动只是兜底）；
 * 自带 LazyColumn 的内容传 [contentScrollable]=false，只封顶不外包滚动，避免双重嵌套滚动。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TingBiliBottomSheet(
    title: String,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    hideStatusBars: Boolean = false,
    contentScrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 只开放 Hidden/Expanded：等价于旧 API 的 skipPartiallyExpanded=true。
    // 若保留 PartiallyExpanded 锚点，show() 会停在半屏，且返回键先收半屏再关闭（要点两次）。
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        modifier = modifier,
    ) {
        HideStatusBarsForDialogWindow(enabled = hideStatusBars)
        TingBiliSheetContent(
            title = title,
            subtitle = subtitle,
            actions = actions,
            contentScrollable = contentScrollable,
            content = content,
        )
    }
}

data class TingBiliChoiceOption<T>(
    val value: T,
    val title: String,
    val supportingText: String? = null,
)

@Composable
fun <T> TingBiliChoiceSheet(
    title: String,
    options: List<TingBiliChoiceOption<T>>,
    selected: T,
    onApply: (T) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    confirmLabel: String = "应用",
    hideStatusBars: Boolean = false,
) {
    var draft by remember(selected) { mutableStateOf(selected) }
    TingBiliBottomSheet(
        title = title,
        subtitle = subtitle,
        onDismissRequest = onDismiss,
        hideStatusBars = hideStatusBars,
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
            Button(onClick = { onApply(draft) }) { Text(confirmLabel) }
        },
    ) {
        Column(modifier = Modifier.selectableGroup()) {
            options.forEachIndexed { index, option ->
                SettingRadioRow(
                    title = option.title,
                    subtitle = option.supportingText,
                    selected = draft == option.value,
                    onClick = { draft = option.value },
                )
                if (index != options.lastIndex) SettingDivider()
            }
        }
    }
}
