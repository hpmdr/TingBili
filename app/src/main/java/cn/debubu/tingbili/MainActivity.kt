package cn.debubu.tingbili

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.rememberAppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import cn.debubu.tingbili.navigation.navigationSuiteType
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.LocalTopBarScrollBehavior
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import cn.debubu.tingbili.core.media.PlaybackConnection
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import cn.debubu.tingbili.navigation.MainTabsScaffold
import cn.debubu.tingbili.navigation.MainViewModel
import cn.debubu.tingbili.navigation.PlayerRoute
import kotlinx.coroutines.launch
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Main entry with TingBiliTheme + Navigation Compose 2.8 type-safe.
 * Phone: Scaffold + NavigationBar (4 tabs) + 悬浮 mini 条盖在内容上（列表从后面滚过）。
 * Tablet/wide: explicit mapping to NavigationRail (Compact -> NavigationBar).
 *         mini player remains centered floating at bottom.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playbackConnection: PlaybackConnection
    @Inject lateinit var playerManager: PlayerManager

    // Activity 作用域：setContent 里的 hiltViewModel() 拿到的是同一个实例
    private val mainViewModel: MainViewModel by viewModels()

    // 系统通知被手动关闭时必须给一次性提示（REVIEW_REPORT A-03）：
    // 否则媒体通知、锁屏卡片、耳机线控会静默消失，用户只会觉得「播放坏了」。
    // 媒体会话通知豁免 POST_NOTIFICATIONS，因此不请求权限，只处理「系统通知总开关被关」。
    private var notificationDisabled by mutableStateOf(false)

    /** 每进程只提示一次：播放开始时若通知被关，弹一次说明就够，反复弹会烦人 */
    private var notificationHintShown = false

    /**
     * 锁屏/深度睡眠回来后唯一的可靠恢复点：先按播放器位置对表，再决定是否重建音频路径。
     * 必须在 UI 开始收数据之前做，否则第一帧会用冻结前的旧位置渲染字幕。
     */
    override fun onStart() {
        super.onStart()
        playerManager.onUiVisible()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeOpenPlayerExtra(intent)
    }

    private fun consumeOpenPlayerExtra(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(cn.debubu.tingbili.core.media.TingBiliPlaybackService.EXTRA_OPEN_PLAYER, false) == true) {
            mainViewModel.requestOpenPlayer()
        }
    }

    @Suppress("DEPRECATION")
    private fun configureTransparentSystemBars() {
        window.decorView.systemUiVisibility = (
            android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            )
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 先装启动屏（super 之前），决策完成前不撤：第一帧直接落在正确 Tab，无跳变、无白屏
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { mainViewModel.startTab.value == null }
        playbackConnection.connect()
        consumeOpenPlayerExtra(intent)
        // 用户手动关掉系统通知时播放控制也会消失；起播时补一次检查（A-03 最佳实践）。
        // 媒体会话通知豁免 POST_NOTIFICATIONS：13+ 未授权但通知开关未被人为关闭时仍能显示，
        // 这种情况不提示，避免把「从未授权」误判成「用户关了通知」。
        lifecycleScope.launch {
            repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                playerManager.state
                    .map { it.isPlaying }
                    .distinctUntilChanged()
                    .filter { it }
                    .collect {
                        if (notificationHintShown) return@collect
                        val enabled = androidx.core.app.NotificationManagerCompat.from(this@MainActivity)
                            .areNotificationsEnabled()
                        val mediaExempt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(
                                this@MainActivity, Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        if (!enabled && !mediaExempt) {
                            notificationHintShown = true
                            notificationDisabled = true
                        }
                    }
            }
        }
        enableEdgeToEdge()
        // HyperOS 上仅靠 enforcement 会被画黑条：像哔哩哔哩一样走经典全屏标记，
        // 让窗口自己绘制系统栏背景（透明），内容透到状态栏下。
        // MiUI/HyperOS 必须保留这套旧标记，故整段抑制 deprecation。
        configureTransparentSystemBars()
        setContent {
            val themeMode by mainViewModel.themeMode.collectAsStateWithLifecycle()
            val customThemeColor by mainViewModel.customThemeColor.collectAsStateWithLifecycle()
            val darkMode by mainViewModel.darkMode.collectAsStateWithLifecycle()
            val darkThemeStyle by mainViewModel.darkThemeStyle.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (darkMode) {
                cn.debubu.tingbili.core.data.model.DarkMode.DARK -> true
                cn.debubu.tingbili.core.data.model.DarkMode.LIGHT -> false
                else -> systemDark
            }
            TingBiliTheme(
                darkTheme = darkTheme,
                themeMode = themeMode,
                customThemeColorArgb = customThemeColor,
                darkAmoled = darkThemeStyle == cn.debubu.tingbili.core.data.model.DarkThemeStyle.PURE_BLACK
            ) {
                // 状态栏/导航栏图标跟随 App 深浅色（官方 WindowInsetsControllerCompat 方案）：
                // enableEdgeToEdge 的 auto 只看系统模式、且只在 onCreate 判定一次；
                // Android 10 上 compat 借 systemUiVisibility 位标志设浅色图标，会被
                // configureTransparentSystemBars 的整段赋值盖掉 —— 故在主题确定后重新设一遍，
                // 且手动覆盖系统深浅时也能立即反色。旧标记保留不动（HyperOS 防黑条）。
                SideEffect(darkTheme) {
                    val controller = WindowCompat.getInsetsController(
                        this@MainActivity.window, this@MainActivity.window.decorView
                    )
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AdaptiveMainScaffold(mainViewModel)
                }
                if (notificationDisabled) {
                    NotificationDisabledDialog(onDismiss = { notificationDisabled = false })
                }
            }
        }
    }
}

@Composable
private fun AdaptiveMainScaffold(mainViewModel: MainViewModel) {
    // null = 首 Tab 还没定：先不画内容，系统启动屏继续盖着。
    // 但 pagerState 必须先创建：否则 Activity 因 IME/弹窗重建时，页面会回到首 Tab。
    val startTab = mainViewModel.startTab.collectAsStateWithLifecycle().value
    val navController = rememberNavController()
    // 4 Tab 的横向分页：与底栏共享同一个 state，点击/左右滑都落到这里
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(
        initialPage = cn.debubu.tingbili.navigation.mainTabPageOf(
            startTab ?: cn.debubu.tingbili.navigation.HomeRoute
        )
    ) { 4 }
    var startTabApplied by rememberSaveable { mutableStateOf(false) }
    // 壳层内容区实测像素尺寸（MainTabsScaffold 内容 Box 上报）；首帧/旋转重建未测量时为 Zero，回落窗口尺寸。
    var contentSizePx by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(startTab) {
        val tab = startTab ?: return@LaunchedEffect
        if (!startTabApplied) {
            startTabApplied = true
            val page = cn.debubu.tingbili.navigation.mainTabPageOf(tab)
            if (pagerState.currentPage != page) pagerState.scrollToPage(page)
        }
    }
    if (startTab == null) return
    // 全局离线横幅数据源：低频状态（只在连接翻转时变），放壳顶层订阅没问题。
    val isOnline by mainViewModel.isOnline.collectAsStateWithLifecycle()
    // 回前台校准一次在线状态：NetworkCallback 可能被省电 ROM 丢弃，亮屏回来主动查一次兜底
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) mainViewModel.refreshNetworkState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 窗口档单点：导航形态（底栏/轨）与紧凑高度行为仍按 WindowSizeClass（窗口档）判定，不被内容区变小改写。
    val windowLayout = rememberAppWindowLayout()
    val layoutType = windowLayout.navigationSuiteType()
    // 二期 C 高度档：Compact 高（<480dp）时启用顶栏滚动收起；行为实例全壳共用，
    // 切目的地/切 Tab 时重置偏移（新页顶栏从展开开始）。滚动连接挂根 Box（见下），
    // 与手机壳既有的 mini 收起连接同链共存（两者 onPreScroll 都不消费事件）。
    val isCompactHeight = windowLayout.heightCompact
    // 页面级分栏口径：只用壳层实测内容宽（扣掉 80dp Rail/安全区后）重算 widthDp/panePolicy；
    // heightDp 仍沿用窗口高度，与 heightCompact/顶栏行为保持同一口径，避免 480dp 边界分裂。
    val density = LocalDensity.current
    val contentLayout = remember(windowLayout, contentSizePx, density) {
        if (contentSizePx.width <= 0) {
            // 首帧未测量：先保守不发分栏，避免窗宽足够但扣 Rail 后不足的窗口闪一帧错误双栏。
            windowLayout.copy(panePolicy = PanePolicy.Single, isMeasuredContent = false)
        } else {
            val contentWidth = with(density) { contentSizePx.width.toDp() }
            windowLayout.copy(
                widthDp = contentWidth,
                isMeasuredContent = true,
                panePolicy = resolvePanePolicy(
                    widthDp = contentWidth,
                    heightDp = windowLayout.heightDp,
                    fontScale = windowLayout.fontScale,
                ),
            )
        }
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val destination = navBackStackEntry?.destination
    // 播放页不渲染 TingBiliTopAppBar，矮窗下若仍挂壳层的 enterAlways 连接，会因无人设定
    // heightOffsetLimit（仍为 -Float.MAX_VALUE）把页内 verticalScroll 的滚动全部吃掉，
    // 导致窄矮窗播放页（COMPACT_NARROW）滚不动。故播放目的地不创建/不挂该行为。
    val onPlayerRoute = destination?.hierarchy?.any { it.hasRoute<PlayerRoute>() } == true
    val topBarState = rememberTopAppBarState()
    val topBarScrollBehavior = if (isCompactHeight && !onPlayerRoute) {
        TopAppBarDefaults.enterAlwaysScrollBehavior(topBarState)
    } else null

    // 切页重置顶栏展开态：目的地变化（进/出子页，含回退到 Tab 页）或 pager 翻 Tab 时，
    // 两个偏移一起归零。用导航官方回调而非快照流：栈条目实例/框架 StateFlow 都不走快照系统。
    // 注：回退到「已滚动」的列表时，展开会压缩可视区、恢复滚动的嵌套滚动再把它推回收起，
    // 最终态与滚动位置一致（上滚即恢复）——实测即此，已接受，不做延迟重置（无效）。
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, _, _ ->
            topBarState.heightOffset = 0f
            topBarState.contentOffset = 0f
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
    LaunchedEffect(pagerState) {
        androidx.compose.runtime.snapshotFlow { pagerState.currentPage }
            .collect {
                topBarState.heightOffset = 0f
                topBarState.contentOffset = 0f
            }
    }

    Box(
        modifier = Modifier.fillMaxSize().then(
            topBarScrollBehavior?.let { Modifier.nestedScroll(it.nestedScrollConnection) } ?: Modifier
        )
    ) {
        CompositionLocalProvider(
            LocalCompactHeight provides isCompactHeight,
            LocalTopBarScrollBehavior provides topBarScrollBehavior,
            LocalWindowLayout provides contentLayout,
        ) {
            // 所有布局共用同一壳层（MainTabsScaffold）：导航形态随 layoutType 切换，
            // AppRootNavHost 调用点唯一，避免跨 600dp 时重建导航树丢页面状态。
            MainTabsScaffold(
                navController = navController,
                pagerState = pagerState,
                layoutType = layoutType,
                viewModel = mainViewModel,
                onContentSizeChanged = { contentSizePx = it },
            )
            // 悬浮离线横幅：微信式顶部常驻提示，盖在内容上不占布局；statusBarsPadding 避开状态栏图标
            AnimatedVisibility(
                visible = !isOnline,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            ) {
                OfflineBanner(modifier = Modifier.statusBarsPadding())
            }
            // 全局 Snackbar：整个 App 只此一处，位置在顶栏下方（见 GlobalSnackbarTopOffset）。
            // 底部都是操作栏/列表，盖住会挡操作；发消息走 TingBiliMessageBus，各页面无需自己挂。
            cn.debubu.tingbili.core.ui.component.GlobalSnackbarHost(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = cn.debubu.tingbili.core.ui.component.GlobalSnackbarTopOffset)
                    .padding(horizontal = 16.dp),
            )
            // 启动自动检查的「发现新版本」弹窗：与离线横幅同层，手机/平板共用同一壳。
            // 订阅下沉到独立 composable（pendingUpdate 平时为 null，不重组整壳）。
            cn.debubu.tingbili.navigation.UpdatePromptSlot(mainViewModel)
        }
    }
}

/**
 * 全局离线横幅：非阻塞常驻提示（M3 里持久性应用级警告归 Banner，不归 Dialog）。
 * 只在断网时出现，恢复自动消失；不抢焦点、不挡操作，半夜场景零打扰。
 */
@Composable
private fun OfflineBanner(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "网络已断开，仅可播放已缓存",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
        }
    }
}

/**
 * 系统通知被手动关闭的说明与二次引导（REVIEW_REPORT A-03）：
 * 不弹「再开一次」系统框，只解释后果并给「去设置」。
 */
@Composable
private fun NotificationDisabledDialog(onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    TingBiliConfirmDialog(
        title = "系统通知已关闭",
        text = "通知栏和锁屏不会显示播放控制，耳机线控也可能无响应。" +
            "播放本身不受影响，可在系统设置的「通知」里重新打开。",
        confirmLabel = "去设置",
        dismissLabel = "知道了",
        onConfirm = {
            val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            runCatching { context.startActivity(intent) }
            onDismiss()
        },
        onDismiss = onDismiss,
    )
}
