package cn.debubu.tingbili.core.ui.component

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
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

/**
 * 页内底部浮层外壳：与宿主页面同窗口（不新开窗口），故宿主的沉浸状态栏策略
 * 全程有效、不会闪。横竖屏共用同一容器：底部锚定、宽最大 640dp（M3 底部弹窗规范）、
 * 高不超过窗口减 56dp（规范 top margin）、拖拽手柄下拉关闭、点遮罩/返回关闭。
 * [centered]=true 时改为居中面板（阻塞提示类），四角圆角、宽最大 560dp
 * （实际宽 = min(560dp, 可用宽 - 左右共 48dp)）、高不超过窗口减 32dp。
 * 内容超高时由内容自身的高上限+滚动兜底，正常尺寸下靠排布装得下、不滚。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetOverlayHost(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    showHandle: Boolean = true,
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
    // 根部统一消费键盘 inset：键盘弹起时整个浮层布局缩到键盘上方（面板不被盖住）；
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
        val panelMaxHeight = (maxHeight - if (centered) 32.dp else 56.dp).coerceAtLeast(160.dp)
        // 居中弹层统一上限 560dp（实际宽 = min(560dp, 可用宽-48dp)）；底部表维持 640dp
        val panelMaxWidth = if (centered) 560.dp else 640.dp
        val hostMaxWidth = maxWidth
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout))
                .padding(horizontal = if (centered) 24.dp else 0.dp),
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
