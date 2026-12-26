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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.theme.LocalDarkAmoled
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage

/**
 * 「我的」Tab（B 站风格）：
 * 沉浸式渐变头部 → 悬浮四宫格数据卡 → 设置入口（外观 / 播放 / 存储 / 其他）→ 登录按钮 + 关于。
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

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .centeredContentWidth()
                .verticalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.background)
        ) {
        // ── 1. 沉浸式渐变头部 ─────────────────────────────
        MeHeader(
            darkTheme = darkTheme,
            totalListenMs = totalListenMs,
            session = session,
            onToggleDark = { vm.toggleDarkMode(darkTheme) },
            onUserClick = { if (session == null) onOpenLogin() },
        )

        // 数据卡与设置列表：横向 displayCutout 避让（横屏挖孔在侧边）后统一滚动
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))) {
        // ── 2. 悬浮四宫格数据卡:B站收藏/历史/稍后再看 + 本地缓存 ──
        // 首页 Tab 的收藏/历史是本 app 本地数据,这里只进 B站账号体系。
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            DashboardGrid(
                isLogin = session != null,
                cacheBytes = cacheBytes,
                onBiliFav = onOpenBiliFav,
                onBiliHistory = onOpenBiliHistory,
                onBiliToview = onOpenBiliToview,
                onCache = onOpenStorage
            )
        }

        // ── 3. 分组设置列表 ──────────────────────────────
        Column(modifier = Modifier.padding(horizontal = 16.dp).padding(top = 16.dp)) {
            SettingSectionLabel("个性化与播放")
            SettingsGroup {
                SettingRow(
                    icon = Icons.Filled.Palette,
                    accent = SettingAccent.INDIGO,

                    title = "外观设置",
                    subtitle = "${darkModeLabel(darkMode)} · ${themeModeLabel(themeMode)}",
                    onClick = onOpenAppearance
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.Settings,
                    accent = SettingAccent.GREEN,
                    title = "播放设置",
                    subtitle = "步长 ${stepSec}s · 字幕${subtitleModeLabel(subtitlePlaybackMode)} · ${AudioQuality.fromCode(audioQuality).shortDesc}",
                    onClick = onOpenSettings
                )
            }

            Spacer(Modifier.height(16.dp))
            SettingSectionLabel("空间与其他")
            SettingsGroup {
                SettingRow(
                    icon = Icons.Filled.Download,
                    accent = SettingAccent.AMBER,

                    title = "存储与缓存",
                    subtitle = "已用 ${formatCacheGb(cacheBytes)} · 上限 ${if (cacheMaxMb >= 1024) "${cacheMaxMb / 1024}GB" else "${cacheMaxMb}MB"}",
                    onClick = onOpenStorage
                )
                SettingDivider()
                SettingRow(
                    icon = Icons.Filled.Tune,
                    accent = SettingAccent.PURPLE,
                    title = "其他设置",
                    subtitle = "${imageFormat.name} · ${homeKeywords.size}个推荐词",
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
            Spacer(Modifier.height(16.dp))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (session != null) vm.showLogoutConfirm = true else onOpenLogin()
                    },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (darkTheme) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Text(
                    text = if (session != null) "退出登录（${session?.userName?.ifBlank { "UID " + session?.uid }})" else "登录哔哩哔哩账号",
                    color = if (session != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            // 底部让出悬浮迷你播放条高度，避免「退出登录」卡片被盖住
            Spacer(Modifier.height(24.dp + MiniPlayerClearance))
        }
        }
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

// ── 头部 ─────────────────────────────────────────────

@Composable
private fun MeHeader(
    darkTheme: Boolean,
    totalListenMs: Long,
    session: cn.debubu.tingbili.data.bilibili.auth.BiliSession?,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    // 头部渐变同样由全局主题派生：浅色走主色容器→主色→次色，深色走表面层级
    val gradient = if (darkTheme) {
        Brush.verticalGradient(listOf(colors.surfaceContainerHigh, colors.surfaceContainer, colors.surface))
    } else {
        Brush.linearGradient(listOf(colors.primaryContainer, colors.primary, colors.secondary))
    }
    val onHeaderColor = colors.onSurface

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(gradient, RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 32.dp)
    ) {
        // 顶栏：左侧页标题 + 右侧明暗切换，两边都有东西就不“孤悬”了
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "我的",
                color = onHeaderColor,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.ExtraBold
            )
            // offset 把 48dp 点击区的多余内边距补回视觉 20dp
            Box(modifier = Modifier.offset(x = 8.dp)) {
                // 明暗快捷切换：亮色显示月亮（点击切深色），深色显示太阳（点击切浅色）
                HeaderIconButton(
                    icon = if (darkTheme) Icons.Filled.WbSunny else Icons.Filled.DarkMode,
                    darkTheme = darkTheme,
                    onClick = onToggleDark
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        // 用户信息：头像 + 三行左对齐文字（昵称 / UID / 收听时长）
        // 三行共用同一个 Column(Start)，pill 只包内容不撑满，左边缘天然对齐
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable(
                enabled = session == null,
                onClick = onUserClick,
            ),
        ) {
            if (session != null && session.face.isNotBlank()) {
                // 头像走统一 Avatar 档，别直接拉 B 站原图（68dp 用原图纯浪费流量/内存）
                val imageFormat = LocalImageFormat.current
                val faceUrl = remember(session.face, imageFormat) {
                    session.face.biliImage(BiliImageVariant.Avatar, imageFormat)
                }
                coil3.compose.AsyncImage(
                    placeholder = rememberCoverPlaceholderPainter(),
                    model = faceUrl,
                    contentDescription = "用户头像",
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                )
            } else {
                // 默认头像：白圈 + 人形
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(
                            if (darkTheme) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                            else Color.White.copy(alpha = 0.9f)
                        )
                        .border(2.dp, Color.White.copy(alpha = 0.9f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = "未登录头像",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = session?.userName?.ifBlank { null } ?: "未登录",
                    color = onHeaderColor,
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (session != null) "UID ${session.uid}" else "登录后同步你的收藏与历史",
                    color = onHeaderColor.copy(alpha = 0.75f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                // 第三行：数字同样从主题取色，但头部本身是 primary 派生的渐变，
                // 用 primary 会粉底粉字看不见；改用 onPrimaryContainer 保证深浅色都可读
                // 和昵称/UID 同一起点 x，不套 pill、不加图标，三行文字严格左对齐
                val numberColor = MaterialTheme.colorScheme.onPrimaryContainer
                val listenText = remember(totalListenMs, onHeaderColor, numberColor) {
                    if (totalListenMs <= 0L) {
                        AnnotatedString("开始收听，积累你的收听时长")
                    } else {
                        val hours = totalListenMs / 3600000.0
                        val number = if (hours >= 1.0) "%.1f".format(hours)
                        else (totalListenMs / 60000).toString()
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
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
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
    // 视觉仍是 34dp 圆形，点击区按 48dp 铺开（REVIEW_REPORT H-01/H-02）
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
                .background(if (darkTheme) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                // 读屏必须能说出这个按钮干什么（原来 contentDescription = null，TalkBack 读作无名按钮）
                contentDescription = if (darkTheme) "切换到浅色模式" else "切换到深色模式",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

// ── 四宫格数据卡 ────────────────────────────────────────

@Composable
private fun DashboardGrid(
    isLogin: Boolean,
    cacheBytes: Long,
    onBiliFav: () -> Unit,
    onBiliHistory: () -> Unit,
    onBiliToview: () -> Unit,
    onCache: () -> Unit
) {
    // 已登录的 B站 三项没有可展示的数值，留白即可（原来统一写「去查看」是纯噪声）
    val biliValue = if (isLogin) null else "未登录"
    val darkTheme = LocalDarkTheme.current
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    val items = listOf(
        DashboardItem(
            icon = Icons.Filled.Star, tint = MaterialTheme.colorScheme.primary,
            bg = MaterialTheme.colorScheme.primary.copy(alpha = if (darkTheme) 0.22f else 0.08f),
            title = "B站收藏", value = biliValue, onClick = onBiliFav,
        ),
        DashboardItem(
            icon = Icons.Filled.History, tint = MaterialTheme.colorScheme.secondary,
            bg = MaterialTheme.colorScheme.secondary.copy(alpha = if (darkTheme) 0.22f else 0.08f),
            title = "B站历史", value = biliValue, onClick = onBiliHistory,
        ),
        DashboardItem(
            icon = Icons.Filled.BookmarkBorder, tint = Color(0xFFA855F7),
            bg = if (darkTheme) Color(0xFF231038) else Color(0xFFF3E8FF),
            title = "稍后再看", value = biliValue, onClick = onBiliToview,
        ),
        DashboardItem(
            icon = Icons.Filled.Download, tint = Color(0xFFF59E0B),
            bg = if (darkTheme) Color(0xFF2E2306) else Color(0xFFFFF7E6),
            title = "本地缓存", value = formatCacheGb(cacheBytes), onClick = onCache,
        ),
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .offset(y = (-16).dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (darkTheme) {
                if (LocalDarkAmoled.current) Color(0xFF121212) else Color(0xFF1E1E1E)
            } else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        if (largeFont) {
            // 大字体 2x：四宫格改 2x2，避免每格文字被横向挤扁
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                items.chunked(2).forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        rowItems.forEach { item ->
                            GridItem(
                                icon = item.icon, tint = item.tint, bg = item.bg,
                                title = item.title, value = item.value, onClick = item.onClick, weight = 1f,
                            )
                        }
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                items.forEach { item ->
                    GridItem(
                        icon = item.icon, tint = item.tint, bg = item.bg,
                        title = item.title, value = item.value, onClick = item.onClick, weight = 1f,
                    )
                }
            }
        }
    }
}

private data class DashboardItem(
    val icon: ImageVector,
    val tint: Color,
    val bg: Color,
    val title: String,
    val value: String?,
    val onClick: () -> Unit,
)

@Composable
private fun androidx.compose.foundation.layout.RowScope.GridItem(
    icon: ImageVector,
    tint: Color,
    bg: Color,
    title: String,
    value: String?,
    onClick: () -> Unit,
    weight: Float
) {
    Column(
        modifier = Modifier
            .weight(weight)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.height(1.dp))
            Text(
                value,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}


private fun darkModeLabel(mode: cn.debubu.tingbili.core.data.model.DarkMode): String = when (mode) {
    cn.debubu.tingbili.core.data.model.DarkMode.LIGHT -> "浅色"
    cn.debubu.tingbili.core.data.model.DarkMode.DARK -> "深色"
    else -> "跟随系统"
}

private fun themeModeLabel(mode: cn.debubu.tingbili.core.data.model.ThemeMode): String = when (mode) {
    cn.debubu.tingbili.core.data.model.ThemeMode.SYSTEM -> "跟随系统"
    cn.debubu.tingbili.core.data.model.ThemeMode.CUSTOM -> "自定义"
    else -> "默认粉"
}

// 纯格式化函数，不该标 @Composable（会触发 lint NonObservableLocale，也让 read 出现在组合期）
private fun formatCacheGb(bytes: Long): String = when {
    bytes <= 0L -> "0 MB"
    bytes >= 1024L * 1024L * 1024L -> String.format(
        java.util.Locale.ROOT, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0)
    )
    else -> String.format(java.util.Locale.ROOT, "%.0f MB", bytes / (1024.0 * 1024.0))
}
