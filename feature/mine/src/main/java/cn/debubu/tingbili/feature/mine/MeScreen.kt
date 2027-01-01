package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.DarkMode
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.core.data.model.ThemeMode
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.PreserveScrollOffset
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.DarkModeToggleButton
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage

/** 「我的」头部/资料卡共享值（S/M 头部与宽窗左栏紧凑资料卡）。 */
internal data class MeProfileState(
    val darkTheme: Boolean,
    val session: BiliSession?,
    val totalListenMs: Long,
)

/** 「我的」宽窗概览 / 设置摘要共享值（只读偏好快照，不含回调）。 */
internal data class MeOverviewState(
    val cacheBytes: Long,
    val cacheMaxMb: Int,
    val darkMode: DarkMode,
    val themeMode: ThemeMode,
    val stepSec: Int,
    val subtitlePlaybackMode: SubtitlePlaybackMode,
    val audioQuality: Int,
    val coverDisplayMode: CoverDisplayMode,
    val randomPlayMode: RandomPlayMode,
    val loopAfterListEnd: Boolean,
    val imageFormat: ImageFormat,
    val homeKeywords: List<String>,
)

/**
 * 「我的」Tab：S/M/2x 单列（渐变头 → 悬浮四宫格 → 设置分组 → 登录/退出卡）；
 * Expanded 且 [resolveSettingsWorkspaceSplit] 成立时**页 3 自身**渲染三区（左 `MeLandscapePanel` 无高亮
 * + 1dp 分隔 + 右 `MePlaceholderDetail` 占位），与我的域子路由常驻壳共用 [MineThreePaneSurface]。
 * 三区不再由 `MainTabsRoute` 套壳：四 Tab pager 全程全幅等宽，横滑不换父、不跳宽
 * （2026-12-30 结构修复裁决，见 `docs/design/MINE_LANDSCAPE_SWITCH_REDESIGN.md` §14）。
 */
@Composable
fun MeScreen(
    onOpenAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenBiliFav: () -> Unit,
    onOpenBiliHistory: () -> Unit,
    onOpenBiliToview: () -> Unit,
    onOpenLogin: () -> Unit = {},
    /** 左面板滚动状态（宿主上提）：页 3 三区与我的域子路由壳共用同一实例，切页签/进子路由均连续。 */
    leftScrollState: ScrollState = rememberScrollState(),
    /** 竖屏单列滚动状态（宿主上提，saveable）：进出我的域子路由返回后保持滚动位，不依赖 pager 页内恢复时点。 */
    singleColumnScrollState: ScrollState = rememberScrollState(),
    /** 竖屏单列用户滚动偏移（宿主上提，saveable）：对抗竖屏底栏隐藏时 ScrollState.maxValue clamp。 */
    singleColumnScrollOffset: MutableState<Int> = remember { mutableStateOf(0) },
    /** 页 3 左面板主级点击（与壳左面板同一泛化替换 openLeftDestinationEmbedded）。 */
    onOpenLeftDestination: (MineLeftDestination) -> Unit = {},
    vm: MeViewModel = hiltViewModel()
) {
    val showLogoutConfirm = vm.showLogoutConfirm

    // cacheBytes 是 VM 构造时的快照：存储页清理后 VM 不重建，返回本页需重读。
    // LaunchedEffect 覆盖 NavHost 重组本页，ON_RESUME 覆盖 pager 常驻页不重建的场景。
    LaunchedEffect(Unit) { vm.refreshCache() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshCache()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val split = resolveSettingsWorkspaceSplit(LocalWindowLayout.current)

    Box(modifier = Modifier.fillMaxSize()) {
        if (split) {
            // 三区由页 3 自身渲染（左面板各叶子低频订阅，页顶层不收集概览流）；右栏 D0 占位。
            MineThreePaneSurface(
                viewModel = vm,
                leftSelection = MineLeftSelection.None,
                onOpenLeftDestination = onOpenLeftDestination,
                leftScrollState = leftScrollState,
                showLeftPane = true,
                rightPane = { MePlaceholderDetail() },
            )
        } else {
            MeSingleColumnContent(
                vm = vm,
                scrollState = singleColumnScrollState,
                scrollOffset = singleColumnScrollOffset,
                onOpenLogin = onOpenLogin,
                onOpenBiliFav = onOpenBiliFav,
                onOpenBiliHistory = onOpenBiliHistory,
                onOpenBiliToview = onOpenBiliToview,
                onOpenAppearance = onOpenAppearance,
                onOpenSettings = onOpenSettings,
                onOpenStorage = onOpenStorage,
                onOpenGeneral = onOpenGeneral,
                onOpenAbout = onOpenAbout,
            )
        }

        // 页内浮层必须与页面内容同根 Box（Pager 页只认单个根节点），否则弹层不显示；
        // 页 3 与子路由壳互斥组合（MainTabs 恒不进壳），退出确认只在此弹一次。
        if (showLogoutConfirm) {
            TingBiliConfirmDialog(
                title = "退出登录",
                text = "将清除本机保存的登录凭证，需要重新登录。",
                confirmLabel = "退出",
                destructive = true,
                onConfirm = { vm.logout() },
                onDismiss = { vm.showLogoutConfirm = false },
            )
        }
    }
}

/** 单列整页宿主：只在非 split（S/M/2x）时组合，独立收集概览快照流（三区分支不订阅）。 */
@Composable
private fun MeSingleColumnContent(
    vm: MeViewModel,
    scrollState: ScrollState,
    scrollOffset: MutableState<Int>,
    onOpenLogin: () -> Unit,
    onOpenBiliFav: () -> Unit,
    onOpenBiliHistory: () -> Unit,
    onOpenBiliToview: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val darkTheme = LocalDarkTheme.current
    val cacheBytes by vm.cacheBytes.collectAsStateWithLifecycle()
    val totalListenMs by vm.totalListenMs.collectAsStateWithLifecycle()
    val darkMode by vm.darkMode.collectAsStateWithLifecycle()
    val stepSec by vm.stepSec.collectAsStateWithLifecycle()
    val subtitlePlaybackMode by vm.subtitlePlaybackMode.collectAsStateWithLifecycle()
    val audioQuality by vm.audioQuality.collectAsStateWithLifecycle()
    val imageFormat by vm.imageFormat.collectAsStateWithLifecycle()
    val homeKeywords by vm.homeKeywords.collectAsStateWithLifecycle()
    val cacheMaxMb by vm.cacheMaxMb.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val coverDisplayMode by vm.coverDisplayMode.collectAsStateWithLifecycle()
    val randomPlayMode by vm.randomPlayMode.collectAsStateWithLifecycle()
    val loopAfterListEnd by vm.loopAfterListEnd.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val checkingLoginValidity by vm.checkingLoginValidity.collectAsStateWithLifecycle()
    MeMessageEffect(vm)

    val profile = MeProfileState(darkTheme = darkTheme, session = session, totalListenMs = totalListenMs)
    val overview = MeOverviewState(
        cacheBytes = cacheBytes,
        cacheMaxMb = cacheMaxMb,
        darkMode = darkMode,
        themeMode = themeMode,
        stepSec = stepSec,
        subtitlePlaybackMode = subtitlePlaybackMode,
        audioQuality = audioQuality,
        coverDisplayMode = coverDisplayMode,
        randomPlayMode = randomPlayMode,
        loopAfterListEnd = loopAfterListEnd,
        imageFormat = imageFormat,
        homeKeywords = homeKeywords,
    )
    val onToggleDark: () -> Unit = { vm.toggleDarkMode(darkTheme) }
    // L-04/L-26：未登录直进登录；已登录点头先校验登录态（三态分发单点在 VM，与横屏紧凑头一致）
    val onUserClick: () -> Unit = { vm.onAccountHeaderClick(isLoggedIn = session != null, onOpenLogin = onOpenLogin) }
    val onOpenLogout: () -> Unit = { vm.showLogoutConfirm = true }
    MeSingleColumn(
        profile = profile,
        overview = overview,
        scrollState = scrollState,
        scrollOffset = scrollOffset,
        onToggleDark = onToggleDark,
        onUserClick = onUserClick,
        userClickEnabled = !checkingLoginValidity,
        checkingLoginValidity = checkingLoginValidity,
        onOpenLogin = onOpenLogin,
        onOpenLogout = onOpenLogout,
        onOpenBiliFav = onOpenBiliFav,
        onOpenBiliHistory = onOpenBiliHistory,
        onOpenBiliToview = onOpenBiliToview,
        onOpenAppearance = onOpenAppearance,
        onOpenSettings = onOpenSettings,
        onOpenStorage = onOpenStorage,
        onOpenGeneral = onOpenGeneral,
        onOpenAbout = onOpenAbout,
    )
}

/** 「我的」一次性提示出口（竖屏单列与宽屏左面板叶子共用）：VM `_message` → 全局总线唯一宿主，显示后即清。 */
@Composable
internal fun MeMessageEffect(vm: MeViewModel) {
    val message by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            vm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }
}

/**
 * 宽屏三区右面板 D0 初始占位（Q1-A，detailPlaceholder 语义）：居中图标 + 提示文案，
 * 不替用户选页、不自动导航；从任意 D1 按系统返回回此态（#11），左面板置无高亮。
 */
@Composable
private fun MePlaceholderDetail() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(TingBiliDimens.space3))
            Text(
                text = "从左侧选择查看",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(TingBiliDimens.space1))
            Text(
                text = "选择左侧的分类、收藏或登录，内容将在这里显示",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MeSingleColumn(
    profile: MeProfileState,
    overview: MeOverviewState,
    scrollState: ScrollState,
    scrollOffset: MutableState<Int>,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
    /** 账号头点击启用态（登录态校验在途时为 false 防连点）。 */
    userClickEnabled: Boolean = true,
    /** 登录态校验在途标记（账号头头像区在途小进度显隐）。 */
    checkingLoginValidity: Boolean = false,
    onOpenLogin: () -> Unit,
    onOpenLogout: () -> Unit,
    onOpenBiliFav: () -> Unit,
    onOpenBiliHistory: () -> Unit,
    onOpenBiliToview: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    // 竖屏离开 Tab 页时底栏隐藏、视口临时变高，ScrollState.maxValue 缩小会把 value clamp；
    // 用宿主上提的 scrollOffset 记住用户意图，返回后视口恢复再还原。
    PreserveScrollOffset(scrollState = scrollState, savedOffset = scrollOffset)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(TingBiliDimens.readingMaxWidth)
            .verticalScroll(scrollState)
            .background(MaterialTheme.colorScheme.background)
    ) {
        // ── 1. 头部：柔和渐变（primaryContainer → surface，跟随主题/AMOLED）──
        MeHeader(
            darkTheme = profile.darkTheme,
            totalListenMs = profile.totalListenMs,
            session = profile.session,
            onToggleDark = onToggleDark,
            onUserClick = onUserClick,
            userClickEnabled = userClickEnabled,
            checkingLoginValidity = checkingLoginValidity,
        )

        // 数据卡与设置列表：横向 displayCutout 避让（横屏挖孔在侧边）后统一滚动
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
            // ── 2. 悬浮四宫格数据卡：B站收藏/历史/稍后再看 + 本地缓存 ──
            Column(modifier = Modifier.padding(horizontal = TingBiliDimens.space4)) {
                MeQuickGrid(
                    isLogin = profile.session != null,
                    cacheBytes = overview.cacheBytes,
                    onBiliFav = onOpenBiliFav,
                    onBiliHistory = onOpenBiliHistory,
                    onBiliToview = onOpenBiliToview,
                    onCache = onOpenStorage,
                )
            }

            // ── 3. 分组设置列表 ──
            Column(
                modifier = Modifier
                    .padding(horizontal = TingBiliDimens.space4)
                    .padding(top = TingBiliDimens.space4)
            ) {
                SettingSectionLabel("个性化与播放")
                SettingsGroup {
                    MeSectionRows(
                        sections = listOf(SettingsSection.APPEARANCE, SettingsSection.SETTINGS),
                        subtitle = { meSectionSubtitle(it, overview) },
                        onOpen = { section ->
                            when (section) {
                                SettingsSection.APPEARANCE -> onOpenAppearance()
                                else -> onOpenSettings()
                            }
                        },
                    )
                }

                Spacer(Modifier.height(TingBiliDimens.space4))
                SettingSectionLabel("空间与其他")
                SettingsGroup {
                    MeSectionRows(
                        sections = listOf(SettingsSection.STORAGE, SettingsSection.GENERAL, SettingsSection.ABOUT),
                        subtitle = { meSectionSubtitle(it, overview) },
                        onOpen = { section ->
                            when (section) {
                                SettingsSection.STORAGE -> onOpenStorage()
                                SettingsSection.GENERAL -> onOpenGeneral()
                                else -> onOpenAbout()
                            }
                        },
                    )
                }

                // 登录入口 / 退出
                Spacer(Modifier.height(TingBiliDimens.space4))
                MeAccountCard(
                    session = profile.session,
                    onOpenLogin = onOpenLogin,
                    onOpenLogout = onOpenLogout,
                )
                // 底部让出悬浮迷你播放条高度，避免「退出登录」卡片被盖住
                Spacer(Modifier.height(TingBiliDimens.space6 + MiniPlayerClearance))
            }
        }
    }
}

/**
 * 「我的」分类行单点生成（§4.2/§5）：标题/图标/分类色只取 [SettingsSection] 枚举，
 * 副标题与点击由调用方按分类提供；单列分组行与（宽窗）概览/导航共用同一枚举源。
 */
@Composable
internal fun MeSectionRows(
    sections: List<SettingsSection>,
    subtitle: (SettingsSection) -> String,
    onOpen: (SettingsSection) -> Unit,
) {
    sections.forEachIndexed { index, section ->
        if (index > 0) SettingDivider()
        SettingRow(
            icon = section.icon,
            accent = section.accent,
            title = section.title,
            subtitle = subtitle(section),
            onClick = { onOpen(section) },
        )
    }
}

/** 单列分类行副标题（文案口径不变；标题本身只在 [SettingsSection] 定义）。 */
internal fun meSectionSubtitle(section: SettingsSection, overview: MeOverviewState): String = when (section) {
    SettingsSection.APPEARANCE -> "${darkModeLabel(overview.darkMode)} · ${themeModeLabel(overview.themeMode)}"
    SettingsSection.SETTINGS ->
        "步长 ${overview.stepSec}s · 字幕${subtitleModeLabel(overview.subtitlePlaybackMode)} · ${AudioQuality.fromCode(overview.audioQuality).shortDesc}"
    SettingsSection.STORAGE ->
        "已用 ${formatCacheGb(overview.cacheBytes)} · 上限 ${formatCacheLimit(overview.cacheMaxMb)}"
    SettingsSection.GENERAL -> "${overview.imageFormat.name} · ${overview.homeKeywords.size}个推荐词"
    SettingsSection.ABOUT -> "版本信息 · 更新与声明"
}

// ── 头部 ─────────────────────────────────────────────

/**
 * 「我的」头部（单列与宽屏左面板共用单点）：竖屏非紧凑档保持渐变头 +「我的」标题行 + 明暗钮原样零改动；
 * [compact] 为横屏左面板变体 C 卡片紧凑档（见 [MineCompactHeader]：删标题行/头内明暗钮——
 * 宽屏明暗钮已迁导航轨底，竖屏原位不动），由壳根承接状态栏/cutout，故不再自理 insets（防双倍）。
 */
@Composable
internal fun MeHeader(
    darkTheme: Boolean,
    totalListenMs: Long,
    session: BiliSession?,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
    /** 账号区点击启用态（登录态校验在途时为 false 防连点；两档共用同一门控，不再按登录态禁用已登录点击）。 */
    userClickEnabled: Boolean = true,
    /** 登录态校验在途标记（两档头像区在途小进度共用，见 [LoginCheckingIndicator]）。 */
    checkingLoginValidity: Boolean = false,
    compact: Boolean = false,
    // 仅紧凑档变体 C 消费：卡内统计行可用宽（左面板叶子以容器约束量得后传入）；竖屏非紧凑档不用，默认值仅防误传整窗宽
    compactStatsAvailableWidth: Dp = 192.dp,
) {
    if (compact) {
        MineCompactHeader(
            totalListenMs = totalListenMs,
            session = session,
            statsAvailableWidth = compactStatsAvailableWidth,
            onUserClick = onUserClick,
            userClickEnabled = userClickEnabled,
            checkingLoginValidity = checkingLoginValidity,
        )
        return
    }
    val colors = MaterialTheme.colorScheme
    // 柔和渐变：primaryContainer → surface，动态取色/自定义色/纯黑 AMOLED 自动跟随
    val gradient = Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface))
    val onHeaderColor = colors.onSurface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(gradient, TingBiliShapes.xxLarge)
            // 紧凑档已在上方 early-return 走变体 C，此处恒为竖屏非紧凑档（取值与原 else 分支一致）
            .statusBarsPadding()
            .windowInsetsPadding(
                WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)
            )
            .padding(
                start = TingBiliDimens.space5,
                end = TingBiliDimens.space3,
                top = TingBiliDimens.space1,
                bottom = TingBiliDimens.space6,
            )
    ) {
        // 顶栏：左侧页标题 + 右侧明暗切换
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "我的",
                color = onHeaderColor,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            // offset 把 48dp 点击区的多余内边距补回视觉 20dp
            Box(modifier = Modifier.offset(x = TingBiliDimens.space2)) {
                // 明暗快捷切换：亮色显示月亮（点击切深色），深色显示太阳（点击切浅色）
                MeDarkToggle(darkTheme = darkTheme, onClick = onToggleDark)
            }
        }

        Spacer(Modifier.height(TingBiliDimens.space3))

        // 用户信息：头像 + 三行左对齐文字（昵称 / UID / 收听时长）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(
                enabled = userClickEnabled,
                onClick = onUserClick,
            ),
        ) {
            Box {
                MeAvatar(session = session, size = 64.dp)
                if (checkingLoginValidity) {
                    LoginCheckingIndicator(modifier = Modifier.align(Alignment.BottomEnd))
                }
            }
            Spacer(Modifier.width(TingBiliDimens.space4))
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = session?.userName?.ifBlank { null } ?: "未登录",
                    color = onHeaderColor,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(TingBiliDimens.space1))
                Text(
                    text = if (session != null) "UID ${session.uid}" else "登录后同步你的收藏与历史",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(TingBiliDimens.space1))
                // 第三行：数字用 onPrimaryContainer（对 primaryContainer 派生的渐变两端都保持高对比）；
                // 紧凑档分行统计已随变体 C 独立实现（MineCompactHeader），此处恒为竖屏单行口径
                val numberColor = colors.onPrimaryContainer
                val listenText = remember(totalListenMs, onHeaderColor, numberColor) {
                    if (totalListenMs <= 0L) {
                        AnnotatedString("开始收听，积累你的收听时长")
                    } else {
                        val hours = totalListenMs / 3600000.0
                        val number = if (hours >= 1.0) "%.1f".format(java.util.Locale.ROOT, hours) else (totalListenMs / 60000).toString()
                        val unit = if (hours >= 1.0) "小时" else "分钟"
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = onHeaderColor)) { append("已累计听视频 ") }
                            withStyle(
                                SpanStyle(
                                    color = numberColor,
                                    fontWeight = FontWeight.Bold
                                )
                            ) { append(number) }
                            withStyle(SpanStyle(color = onHeaderColor)) { append(" $unit") }
                        }
                    }
                }
                Text(
                    text = listenText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 明暗切换钮（竖屏单列头块用）：配方单点已下沉 `core:ui` 的 `DarkModeToggleButton`
 * （宽屏导航轨底钮共用同一组件，用户决议：宽屏迁轨底、竖屏保原位）。
 */
@Composable
internal fun MeDarkToggle(darkTheme: Boolean, onClick: () -> Unit) {
    DarkModeToggleButton(darkTheme = darkTheme, onClick = onClick)
}

/** 头像单点（单列渐变头与宽窗紧凑资料卡共用）：有面图走统一 Avatar 档，否则默认人形占位。 */
@Composable
internal fun MeAvatar(session: BiliSession?, size: androidx.compose.ui.unit.Dp) {
    val colors = MaterialTheme.colorScheme
    if (session != null && session.face.isNotBlank()) {
        val imageFormat = LocalImageFormat.current
        val faceUrl = remember(session.face, imageFormat) {
            session.face.biliImage(BiliImageVariant.Avatar, imageFormat)
        }
        coil3.compose.AsyncImage(
            placeholder = rememberCoverPlaceholderPainter(),
            model = faceUrl,
            contentDescription = "用户头像",
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .border(2.dp, colors.outlineVariant, CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(colors.surface)
                .border(2.dp, colors.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Person,
                contentDescription = "未登录头像",
                tint = colors.primary,
                modifier = Modifier.size(size * 0.53f)
            )
        }
    }
}

// ── 四宫格数据卡 ────────────────────────────────────────

internal data class DashboardItem(
    val icon: ImageVector,
    val accent: SettingAccent,
    val title: String,
    val value: String?,
    val onClick: () -> Unit,
)

/** 四宫格条目统一配方：图标底走 SettingAccent 分类色（PINK/BLUE/PURPLE/AMBER），不写死 hex。 */
internal fun dashboardItems(
    isLogin: Boolean,
    cacheBytes: Long,
    onBiliFav: () -> Unit,
    onBiliHistory: () -> Unit,
    onBiliToview: () -> Unit,
    onCache: () -> Unit,
): List<DashboardItem> {
    // 已登录的 B站 三项没有可展示的数值，留白即可；未登录提示即可
    val biliValue = if (isLogin) null else "未登录"
    return listOf(
        DashboardItem(Icons.Filled.Star, SettingAccent.PINK, "B站收藏", biliValue, onBiliFav),
        DashboardItem(Icons.Filled.History, SettingAccent.BLUE, "B站历史", biliValue, onBiliHistory),
        DashboardItem(Icons.Filled.BookmarkBorder, SettingAccent.PURPLE, "稍后再看", biliValue, onBiliToview),
        DashboardItem(Icons.Filled.Download, SettingAccent.AMBER, "本地缓存", formatCacheGb(cacheBytes), onCache),
    )
}

/**
 * 四宫格单点（单列悬浮卡与宽窗左栏共用）：compact=左栏紧凑 2×2；
 * 非 compact 时 fontScale≥1.5 退 2×2（四宫格门控 1.5，与文本双栏 1.3 分工，见 §6.3）。
 */
@Composable
internal fun MeQuickGrid(
    isLogin: Boolean,
    cacheBytes: Long,
    onBiliFav: () -> Unit,
    onBiliHistory: () -> Unit,
    onBiliToview: () -> Unit,
    onCache: () -> Unit,
    compact: Boolean = false,
    /** 宽屏左面板当前选中格标题（B站收藏/历史/稍后再看）：选中格走选择底+边框高亮；单列传 null 不变。 */
    selectedTitle: String? = null,
) {
    val items = dashboardItems(isLogin, cacheBytes, onBiliFav, onBiliHistory, onBiliToview, onCache)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (compact) Modifier else Modifier.offset(y = (-16).dp)),
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (compact) TingBiliElevation.card else TingBiliElevation.raised
        )
    ) {
        val twoByTwo = compact || LocalDensity.current.fontScale >= 1.5f
        if (twoByTwo) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = if (compact) TingBiliDimens.space1 else 10.dp)
            ) {
                items.chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        rowItems.forEach { item ->
                            GridItem(item = item, compact = compact, selected = item.title == selectedTitle, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                items.forEach { item ->
                    GridItem(item = item, compact = false, selected = item.title == selectedTitle, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GridItem(
    item: DashboardItem,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    selected: Boolean = false,
) {
    val accent = item.accent.colors()
    val shape = TingBiliShapes.medium
    Column(
        modifier = modifier
            .clip(shape)
            .then(if (selected) Modifier.background(cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBrush()) else Modifier)
            .then(if (selected) Modifier.border(cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBorder(), shape) else Modifier)
            .clickable(onClick = item.onClick)
            .semantics {
                this.selected = selected
                role = Role.Tab
            }
            .padding(vertical = if (compact) 6.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 32.dp else 40.dp)
                .clip(CircleShape)
                .background(accent.background),
            contentAlignment = Alignment.Center
        ) {
            Icon(item.icon, contentDescription = null, tint = accent.tint, modifier = Modifier.size(if (compact) 17.dp else 20.dp))
        }
        Spacer(Modifier.height(TingBiliDimens.space1))
        Text(
            item.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (!item.value.isNullOrBlank()) {
            Spacer(Modifier.height(TingBiliDimens.space1))
            Text(
                item.value,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * 登录入口 / 退出卡（S 单列与宽窗左栏 footer 共用）：
 * - 未登录：primaryContainer + onPrimaryContainer（主行动对比度稳定）；
 * - 已登录：surfaceContainerLow + error（危险操作走错误色）。
 */
@Composable
internal fun MeAccountCard(
    session: BiliSession?,
    onOpenLogin: () -> Unit,
    onOpenLogout: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val isLoggedOut = session == null
    val containerColor = if (isLoggedOut) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isLoggedOut) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.error
    }
    val label = if (session != null) {
        "退出登录（${session.userName.ifBlank { "UID ${session.uid}" }}）"
    } else {
        "登录哔哩哔哩账号"
    }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(TingBiliShapes.large)
            .clickable { if (session != null) onOpenLogout() else onOpenLogin() },
        shape = TingBiliShapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.flat)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 48.dp else 52.dp)
                .padding(
                    horizontal = TingBiliDimens.space3,
                    vertical = if (compact) TingBiliDimens.space2 else 10.dp,
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun darkModeLabel(mode: DarkMode): String = when (mode) {
    DarkMode.LIGHT -> "浅色"
    DarkMode.DARK -> "深色"
    else -> "跟随系统"
}

internal fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.CUSTOM -> "自定义"
    else -> "默认粉"
}

/** 缓存上限短文案（与设置页口径一致：≥1024MB 显示 GB）。 */
internal fun formatCacheLimit(cacheMaxMb: Int): String =
    if (cacheMaxMb >= 1024) "${cacheMaxMb / 1024}GB" else "${cacheMaxMb}MB"

// 纯格式化函数，不该标 @Composable（会触发 lint NonObservableLocale，也让 read 出现在组合期）
internal fun formatCacheGb(bytes: Long): String = when {
    bytes <= 0L -> "0 MB"
    bytes >= 1024L * 1024L * 1024L -> String.format(
        java.util.Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0)
    )
    else -> String.format(java.util.Locale.ROOT, "%.0f MB", bytes / (1024.0 * 1024.0))
}
