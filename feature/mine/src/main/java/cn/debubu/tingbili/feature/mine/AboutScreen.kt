package cn.debubu.tingbili.feature.mine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.update.UpdateChecker
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.UpdateAvailableDialog
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.util.openUrlInBrowser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val GITHUB_URL = "https://github.com/hpmdr/TingBili"
private const val RELEASES_URL = "https://github.com/hpmdr/TingBili/releases/latest"

private const val DISCLAIMER =
    "本软件是第三方非官方客户端，与某站官方无任何隶属或授权关系；" +
        "软件内资源均来自互联网，与作者无关，内容版权归原作者及平台所有，" +
        "使用所产生的账号风险由使用者自行承担。\n\n" +
        "本程序仅供学习测试使用，请在 24 小时内删除，禁止商用。请支持正版。"

/** 二级页：关于（版本信息 / 更新检查 / 版权与免责声明 / 项目链接）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: AboutViewModel = hiltViewModel(),
) {
    val autoCheck by vm.autoCheckUpdate.collectAsStateWithLifecycle()
    val lastCheckMs by vm.lastCheckMs.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val updateMessage = when (updateState) {
        is AboutViewModel.UpdateUiState.UpToDate -> "已是最新版本"
        is AboutViewModel.UpdateUiState.Failed -> "检查更新失败，请检查网络"
        else -> null
    }
    // 提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(updateMessage) {
        updateMessage?.let {
            vm.consumeUpdateMessage()
            TingBiliMessageBus.show(it)
        }
    }

    SettingsSubpageScaffold(
        currentSection = SettingsSection.ABOUT,
        title = "关于",
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val fontScale = LocalWindowLayout.current.fontScale
            val versionLabel = vm.versionLabel
            if (isWideSettingsContent(maxWidth, fontScale)) {
                // 宽内容（≥720dp）：左 36% 粘性品牌卡 + 更新组 + 链接组，右 64% 版权 + 免责声明（行宽 ≤600dp）。
                val widths = resolveProportionalSplitWidths(maxWidth, ABOUT_BRAND_FRACTION)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(SettingsWideContentMaxWidth)
                        .padding(
                            horizontal = SettingsContentHorizontalPadding,
                            vertical = 16.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(SettingsTwoColumnGap),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier
                            .width(widths.startWidth)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = MiniPlayerClearance),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        AboutHeader(version = versionLabel)
                        AboutUpdateSection(
                            versionLabel = versionLabel,
                            updateState = updateState,
                            lastCheckMs = lastCheckMs,
                            autoCheck = autoCheck,
                            onCheckUpdate = { vm.checkUpdate() },
                            onAutoCheckChange = { vm.setAutoCheckUpdate(it) },
                        )
                        AboutLinksSection(
                            onOpenGithub = { openLink(context, GITHUB_URL) },
                            onOpenReleases = { openLink(context, RELEASES_URL) },
                        )
                    }
                    Column(
                        modifier = Modifier
                            .width(widths.endWidth)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = MiniPlayerClearance),
                    ) {
                        Column(modifier = Modifier.widthIn(max = AboutReadingMaxWidth)) {
                            AboutCopyrightSection()
                        }
                    }
                }
            } else {
                // 窄内容：保持单列顺序 品牌头 → 更新组 → 版权与声明 → 链接，品牌头改左对齐横向卡。
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(TingBiliDimens.readingMaxWidth)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = MiniPlayerClearance)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AboutHeader(version = versionLabel)
                    AboutUpdateSection(
                        versionLabel = versionLabel,
                        updateState = updateState,
                        lastCheckMs = lastCheckMs,
                        autoCheck = autoCheck,
                        onCheckUpdate = { vm.checkUpdate() },
                        onAutoCheckChange = { vm.setAutoCheckUpdate(it) },
                    )
                    AboutCopyrightSection()
                    AboutLinksSection(
                        onOpenGithub = { openLink(context, GITHUB_URL) },
                        onOpenReleases = { openLink(context, RELEASES_URL) },
                    )
                }
            }
        }
    }

    val available = updateState as? AboutViewModel.UpdateUiState.Available
    if (available != null) {
        UpdateAvailableDialog(
            tag = available.tag,
            body = available.body,
            onSkipRelease = { vm.skipRelease() },
            onDismiss = { vm.dismissUpdate() },
            onDownload = {
                vm.dismissUpdate()
                val url = available.apkUrl ?: UpdateChecker.RELEASES_PAGE
                if (!openUrlInBrowser(context, url)) {
                    TingBiliMessageBus.show("无法打开浏览器")
                }
            },
        )
    }
}

/**
 * 品牌头（§10.11 竖屏优化 + 宽内容左栏共用）：左对齐横向卡，
 * 图标 56dp 圆角 16dp + 名称 titleLarge / 版本 bodySmall onSurfaceVariant，落 surfaceContainerLow / xLarge(20dp)。
 */
@Composable
private fun AboutHeader(
    version: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appIcon = remember(context) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(context.packageName)
            val size = 192
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bitmap.asImageBitmap()
        }.getOrNull()
    }
    val shape = TingBiliShapes.xLarge
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), shape)
            .padding(TingBiliDimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        appIcon?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                modifier = Modifier
                    .size(56.dp)
                    .clip(TingBiliShapes.large),
            )
            Spacer(Modifier.width(TingBiliDimens.space4))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "听视频",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(TingBiliDimens.space1))
            Text(
                text = version,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AboutUpdateSection(
    versionLabel: String,
    updateState: AboutViewModel.UpdateUiState,
    lastCheckMs: Long,
    autoCheck: Boolean,
    onCheckUpdate: () -> Unit,
    onAutoCheckChange: (Boolean) -> Unit,
) {
    Column {
        SettingSectionLabel("更新")
        SettingsGroup {
            SettingRow(
                icon = Icons.Filled.SystemUpdateAlt,
                accent = SettingAccent.GREEN,
                title = "检查更新",
                subtitle = when {
                    updateState == AboutViewModel.UpdateUiState.Checking -> "正在检查…"
                    lastCheckMs > 0L -> "最近检查：${formatCheckTime(lastCheckMs)}"
                    else -> "尚未检查"
                },
                value = versionLabel,
                onClick = onCheckUpdate,
            )
            SettingDivider()
            SettingSwitchRow(
                icon = Icons.Filled.Refresh,
                accent = SettingAccent.CYAN,
                title = "启动时自动检查",
                subtitle = "每 12 小时最多一次",
                checked = autoCheck,
                onCheckedChange = onAutoCheckChange,
            )
        }
    }
}

@Composable
private fun AboutCopyrightSection() {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingSectionLabel("版权与声明")
        SettingsGroup {
            StatementBlock(
                title = "版权信息",
                body = "听视频 © 2026 hpmdr\n以 GNU AGPLv3 开源",
            )
            SettingDivider()
            StatementBlock(
                title = "免责声明",
                body = DISCLAIMER,
            )
        }
    }
}

@Composable
private fun AboutLinksSection(
    onOpenGithub: () -> Unit,
    onOpenReleases: () -> Unit,
) {
    Column {
        SettingSectionLabel("链接")
        SettingsGroup {
            SettingRow(
                icon = Icons.Filled.Code,
                accent = SettingAccent.PURPLE,
                title = "GitHub 仓库",
                subtitle = "查看源码与更新记录",
                onClick = onOpenGithub,
            )
            SettingDivider()
            SettingRow(
                icon = Icons.Filled.Download,
                accent = SettingAccent.BLUE,
                title = "下载最新版本",
                subtitle = "前往 Releases 页",
                onClick = onOpenReleases,
            )
        }
    }
}

@Composable
private fun StatementBlock(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun openLink(context: Context, url: String) {
    if (!openUrlInBrowser(context, url)) {
        TingBiliMessageBus.show("无法打开浏览器")
    }
}

/** 上次检查时间：今天/昨天显示时分，更早显示日期。 */
private fun formatCheckTime(ms: Long): String {
    if (ms <= 0L) return "尚未检查"
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(ms).atZone(zone)
    val today = LocalDate.now(zone)
    val hourMinute = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    return when (time.toLocalDate()) {
        today -> "今天 ${time.format(hourMinute)}"
        today.minusDays(1) -> "昨天 ${time.format(hourMinute)}"
        else -> time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT))
    }
}
