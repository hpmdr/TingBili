package cn.debubu.tingbili.feature.mine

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
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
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
 * 「我的」Tab：S/M 单列（渐变头 → 悬浮四宫格 → 设置分组 → 登录/退出卡）；
 * 宽窗 L/H 走 SettingsWorkspace 双栏（左资料+四宫格+分类导航+账号卡，右概览仪表盘）。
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
    vm: MeViewModel = hiltViewModel()
) {
    val darkTheme = LocalDarkTheme.current
    val historyToday by vm.historyTodayCount.collectAsStateWithLifecycle()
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
    val onUserClick: () -> Unit = { if (session == null) onOpenLogin() }
    val onOpenLogout: () -> Unit = { vm.showLogoutConfirm = true }
    val split = resolveSettingsWorkspaceSplit(LocalWindowLayout.current)

    Box(modifier = Modifier.fillMaxSize()) {
        if (split) {
            MeWorkspace(
                profile = profile,
                overview = overview,
                onToggleDark = onToggleDark,
                onUserClick = onUserClick,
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
        } else {
            MeSingleColumn(
                profile = profile,
                overview = overview,
                onToggleDark = onToggleDark,
                onUserClick = onUserClick,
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

        // 页内浮层必须与页面内容同根 Box（Pager 页只认单个根节点），否则弹层不显示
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

@Composable
private fun MeSingleColumn(
    profile: MeProfileState,
    overview: MeOverviewState,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(TingBiliDimens.readingMaxWidth)
            .verticalScroll(rememberScrollState())
            .background(MaterialTheme.colorScheme.background)
    ) {
        // ── 1. 头部：柔和渐变（primaryContainer → surface，跟随主题/AMOLED）──
        MeHeader(
            darkTheme = profile.darkTheme,
            totalListenMs = profile.totalListenMs,
            session = profile.session,
            onToggleDark = onToggleDark,
            onUserClick = onUserClick,
        )

        // 数据卡与设置列表：横向 displayCutout 避让（横屏挖孔在侧边）后统一滚动
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
            // ── 2. 悬浮四宫格数据卡：B站收藏/历史/稍后再看 + 本地缓存 ──
            Column(modifier = Modifier.padding(horizontal = TingBiliDimens.space4)) {
                DashboardGrid(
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
                    SettingRow(
                        icon = Icons.Filled.Palette,
                        accent = SettingAccent.INDIGO,
                        title = "外观设置",
                        subtitle = "${darkModeLabel(overview.darkMode)} · ${themeModeLabel(overview.themeMode)}",
                        onClick = onOpenAppearance
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Filled.Settings,
                        accent = SettingAccent.GREEN,
                        title = "播放设置",
                        subtitle = "步长 ${overview.stepSec}s · 字幕${subtitleModeLabel(overview.subtitlePlaybackMode)} · ${AudioQuality.fromCode(overview.audioQuality).shortDesc}",
                        onClick = onOpenSettings
                    )
                }

                Spacer(Modifier.height(TingBiliDimens.space4))
                SettingSectionLabel("空间与其他")
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Filled.Download,
                        accent = SettingAccent.AMBER,
                        title = "存储与缓存",
                        subtitle = "已用 ${formatCacheGb(overview.cacheBytes)} · 上限 ${formatCacheLimit(overview.cacheMaxMb)}",
                        onClick = onOpenStorage
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Filled.Tune,
                        accent = SettingAccent.PURPLE,
                        title = "其他设置",
                        subtitle = "${overview.imageFormat.name} · ${overview.homeKeywords.size}个推荐词",
                        onClick = onOpenGeneral
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Filled.Info,
                        accent = SettingAccent.CYAN,
                        title = "关于",
                        subtitle = "版本信息 · 更新与声明",
                        onClick = onOpenAbout,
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

// ── 头部 ─────────────────────────────────────────────

@Composable
private fun MeHeader(
    darkTheme: Boolean,
    totalListenMs: Long,
    session: BiliSession?,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // 柔和渐变：primaryContainer → surface，动态取色/自定义色/纯黑 AMOLED 自动跟随
    val gradient = Brush.verticalGradient(listOf(colors.primaryContainer, colors.surface))
    val onHeaderColor = colors.onSurface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(gradient, TingBiliShapes.xxLarge)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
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
                HeaderIconButton(
                    icon = if (darkTheme) Icons.Filled.WbSunny else Icons.Filled.DarkMode,
                    darkTheme = darkTheme,
                    onClick = onToggleDark
                )
            }
        }

        Spacer(Modifier.height(TingBiliDimens.space3))

        // 用户信息：头像 + 三行左对齐文字（昵称 / UID / 收听时长）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(
                enabled = session == null,
                onClick = onUserClick,
            ),
        ) {
            if (session != null && session.face.isNotBlank()) {
                // 头像走统一 Avatar 档，别直接拉 B 站原图
                val imageFormat = LocalImageFormat.current
                val faceUrl = remember(session.face, imageFormat) {
                    session.face.biliImage(BiliImageVariant.Avatar, imageFormat)
                }
                coil3.compose.AsyncImage(
                    placeholder = rememberCoverPlaceholderPainter(),
                    model = faceUrl,
                    contentDescription = "用户头像",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .border(2.dp, colors.outlineVariant, CircleShape)
                )
            } else {
                // 默认头像：主题表面圆 + 人形
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(colors.surface)
                        .border(2.dp, colors.outlineVariant, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = "未登录头像",
                        tint = colors.primary,
                        modifier = Modifier.size(34.dp)
                    )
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
                // 第三行：数字用 onPrimaryContainer（对 primaryContainer 派生的渐变两端都保持高对比）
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

@Composable
private fun HeaderIconButton(icon: ImageVector, darkTheme: Boolean, onClick: () -> Unit) {
    // 视觉仍是 34dp 圆形，点击区按 48dp 铺开
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = if (darkTheme) "切换到浅色模式" else "切换到深色模式",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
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

@Composable
private fun DashboardGrid(
    isLogin: Boolean,
    cacheBytes: Long,
    onBiliFav: () -> Unit,
    onBiliHistory: () -> Unit,
    onBiliToview: () -> Unit,
    onCache: () -> Unit
) {
    val items = dashboardItems(isLogin, cacheBytes, onBiliFav, onBiliHistory, onBiliToview, onCache)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = (-16).dp),
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.raised)
    ) {
        if (LocalDensity.current.fontScale >= 1.5f) {
            // 大字体 2x：四宫格改 2x2，避免每格文字被横向挤扁
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                items.chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        rowItems.forEach { item ->
                            GridItem(item = item, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                items.forEach { item ->
                    GridItem(item = item, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GridItem(
    item: DashboardItem,
    modifier: Modifier = Modifier,
) {
    val accent = item.accent.colors()
    Column(
        modifier = modifier
            .clip(TingBiliShapes.medium)
            .clickable(onClick = item.onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accent.background),
            contentAlignment = Alignment.Center
        ) {
            Icon(item.icon, contentDescription = null, tint = accent.tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(TingBiliDimens.space1))
        Text(
            item.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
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
