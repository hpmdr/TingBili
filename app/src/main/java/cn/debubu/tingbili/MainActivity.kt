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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import cn.debubu.tingbili.navigation.rememberIsCompactHeight
import cn.debubu.tingbili.navigation.rememberMainNavigationSuiteType
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.LocalTopBarScrollBehavior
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
import androidx.compose.ui.platform.LocalLayoutDirection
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
import cn.debubu.tingbili.navigation.AppRootNavHost
import cn.debubu.tingbili.navigation.MainBottomNav
import cn.debubu.tingbili.navigation.MiniPlayerOverlay
import cn.debubu.tingbili.navigation.MainTabsRoute
import cn.debubu.tingbili.navigation.MainViewModel
import cn.debubu.tingbili.navigation.LoginRoute
import cn.debubu.tingbili.navigation.PlayerRoute
import cn.debubu.tingbili.navigation.hasPlayerInBackStack
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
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
    // 尺寸类单点决策（WindowLayout.kt）：Compact→底栏，Medium+→收起导航轨。
    // 不用官方默认映射：实测本机横屏（约 904dp）默认仍返回 NavigationBar——横屏要的是左侧轨。
    val layoutType = rememberMainNavigationSuiteType()
    // 二期 C 高度档单点决策：Compact 高（<480dp）时启用顶栏滚动收起；行为实例全壳共用，
    // 切目的地/切 Tab 时重置偏移（新页顶栏从展开开始）。滚动连接挂根 Box（见下），
    // 与手机壳既有的 mini 收起连接同链共存（两者 onPreScroll 都不消费事件）。
    val isCompactHeight = rememberIsCompactHeight()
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
    // hierarchy 遍历 + hasRoute 每次重组都要分配；只在导航目标变化时重算（REVIEW_REPORT C-04）
    val (inMainTabs, showMiniPlayer) = remember(destination) {
        // 全局 mini：除全屏播放页/登录页外，二级页（详情、UP、设置…）也常驻，
        // 不随页面切换重建，转场时保持连续
        val inTabs = cn.debubu.tingbili.navigation.isMainTabDestination(destination)
        val onPlayerOrLogin = destination?.hierarchy?.any {
            it.hasRoute<PlayerRoute>() || it.hasRoute<LoginRoute>()
        } == true
        // 有播放页垫底的二级页不显示迷你条：掐掉“播放页→二级页→迷你条→播放页”的成环入口。
        val playerBelowTop = !onPlayerOrLogin && navController.hasPlayerInBackStack()
        val showMini = !onPlayerOrLogin && !playerBelowTop
        inTabs to showMini
    }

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

    // 离线横幅盖两分支（手机 Scaffold / 平板 MainTabsScaffold），悬浮在顶部、零占位，
    // 内容不被挤压下移；放 NavHost 之外：进出二级页不重建，转场动画不受影响。
    Box(
        modifier = Modifier.fillMaxSize().then(
            topBarScrollBehavior?.let { Modifier.nestedScroll(it.nestedScrollConnection) } ?: Modifier
        )
    ) {
    CompositionLocalProvider(
        LocalCompactHeight provides isCompactHeight,
        LocalTopBarScrollBehavior provides topBarScrollBehavior,
    ) {
    if (layoutType == NavigationSuiteType.NavigationBar) {        // 手机：Scaffold 与 NavHost 常驻，底栏只在主页 Tab 显示。
        // 注意：NavHost 绝不能放在 inMainTabs 的 if/else 两分支里各调一次——
        // 那样每次进出二级页都会重建 NavHost，内部 AnimatedContent 丢掉旧状态，
        // 转场动画会被直接跳过（之前“看不到动画”就是这个原因）。
        val miniPlayerVisibility = cn.debubu.tingbili.navigation.rememberMiniPlayerVisibility()
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(miniPlayerVisibility.connection),
            bottomBar = {
                if (inMainTabs) {
                    MainBottomNav(pagerState)
                }
            }
        ) { innerPadding ->
            // 沉浸式状态栏：顶部不预留安全区，由各页内容顶到状态栏下、顶栏自行 statusBarsPadding 避让图标
            val layoutDirection = LocalLayoutDirection.current
            // mini 条在整屏坐标里定位：主页 Tab 时停在底栏上沿，二级页时贴屏幕底。
            // 位置变化走动画，避免进出详情页时上下硬跳（内容 padding 仍立即生效）。
            // 动画状态下沉到独立槽位：父级只算目标值，逐帧重组只发生在 overlay 内部，
            // Box + NavHost 不再跟动画帧重组。
            val targetMiniBottom = if (inMainTabs) innerPadding.calculateBottomPadding() else 0.dp
            Box(modifier = Modifier.fillMaxSize()) {
                AppRootNavHost(
                    navController = navController,
                    pagerState = pagerState,
                    mainViewModel = mainViewModel,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = innerPadding.calculateStartPadding(layoutDirection),
                            end = innerPadding.calculateEndPadding(layoutDirection),
                            bottom = innerPadding.calculateBottomPadding()
                        ),
                )
                // 悬浮 mini：盖在列表上、不占位，列表从它后面滚过；
                // 显隐只做位移+淡出，内边距全程不动，滑到底不弹
                if (showMiniPlayer) {
                    AnimatedMiniPlayerOverlay(
                        navController = navController,
                        visibility = miniPlayerVisibility,
                        targetBottom = targetMiniBottom,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    } else {
        // 平板：壳常驻（Rail/悬浮 mini 只在主页 Tab 显示，壳内部按目的地切换），
        // NavHost 调用点唯一，进出二级页不重建，转场才跑得起来
        cn.debubu.tingbili.navigation.MainTabsScaffold(
            navController = navController,
            pagerState = pagerState,
            layoutType = layoutType,
        )
    }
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
        // 启动自动检查的「发现新版本」弹窗：与离线横幅同层，手机/平板两条壳共用。
        // 订阅下沉到独立 composable（pendingUpdate 平时为 null，不重组整壳）。
        cn.debubu.tingbili.navigation.UpdatePromptSlot(mainViewModel)
    } // CompositionLocalProvider
    }
}

/**
 * mini 悬浮条动画槽位：动画状态只在这里订阅，父级 Box + NavHost 不跟帧重组。
 */
@Composable
private fun AnimatedMiniPlayerOverlay(
    navController: androidx.navigation.NavHostController,
    visibility: cn.debubu.tingbili.navigation.MiniPlayerVisibility,
    targetBottom: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val animatedBottom by animateDpAsState(
        targetValue = targetBottom,
        animationSpec = tween(durationMillis = 220),
        label = "miniPlayerBottom",
    )
    cn.debubu.tingbili.navigation.MiniPlayerOverlay(
        navController = navController,
        visibility = visibility,
        modifier = modifier.padding(bottom = animatedBottom),
    )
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
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("系统通知已关闭") },
        text = {
            Text(
                "通知栏和锁屏不会显示播放控制，耳机线控也可能无响应。" +
                    "播放本身不受影响，可在系统设置的「通知」里重新打开。",
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    runCatching { context.startActivity(intent) }
                    onDismiss()
                },
            ) { Text("去设置") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("知道了") }
        },
    )
}
