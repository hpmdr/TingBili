package cn.debubu.tingbili.feature.mine

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.backup.BackupPreview
import cn.debubu.tingbili.core.data.backup.ImportMode
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.TingBiliCenteredDialog
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TARGET_NONE = 0
private const val TARGET_EXPORT = 1
private const val TARGET_IMPORT = 2
private const val BACKUP_RISK_ALPHA = 0.35f
private const val BACKUP_SCOPE_DESCRIPTION =
    "收藏夹、BV 收藏、播放历史、搜索历史与用户设置会写入一个 JSON 文件；当前播放队列/进度、缓存和设备信息不会备份。"

/**
 * 二级页：备份与恢复（导出 JSON / 导入预览 / 合并或替换）。
 *
 * 版式（ADAPTIVE_REFLOW_PLAN §3 页 26 / §10.26）：
 * - 窄内容：单列居中 max 720（说明卡 → 导出卡 → 恢复卡）；
 * - 宽内容（容器 ≥640dp 且 ≤1.3x 字体）：整体居中 max 1200 的左右双卡（导出 / 恢复，等高）；
 * - 2x 或容器 <640dp 回退单列。
 * 弹层仍走 TingBiliCenteredDialog（与页面同窗根节点），SAF / VM 状态与文案保持不变。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: BackupViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    // 登录凭证默认不导出（明文 SESSDATA 风险高），需要迁移登录态时由用户显式打开。
    val includeAuth = vm.includeAuth
    // 记录本次 Working 属于导出还是恢复（只用于卡片内进度提示）；跨旋转保留
    var workingTarget by rememberSaveable { mutableIntStateOf(TARGET_NONE) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            vm.export(uri, includeAuth)
        } else {
            // SAF 取消：未进入 Working，清掉本次目标避免残留
            workingTarget = TARGET_NONE
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.parseImport(uri)
        } else {
            workingTarget = TARGET_NONE
        }
    }

    LaunchedEffect(state) {
        when (val s = state) {
            is BackupViewModel.UiState.Exported -> {
                TingBiliMessageBus.show("已导出：${s.fileName}")
                vm.reset()
            }
            is BackupViewModel.UiState.Imported -> {
                val r = s.result
                val summary = buildList {
                    add("收藏夹 +${r.foldersAdded}")
                    add("收藏 +${r.tracksAdded}")
                    add("BV 收藏 ${r.bvFavorites}")
                    add("历史 +${r.historyAdded}")
                    if (r.settingsRestored) add("设置已恢复")
                    if (r.authRestored) add("登录已恢复")
                }.joinToString("，")
                TingBiliMessageBus.show("导入完成：$summary")
                vm.reset()
            }
            is BackupViewModel.UiState.Error -> {
                TingBiliMessageBus.show(s.message)
                vm.reset()
            }
            else -> Unit
        }
        if (state != BackupViewModel.UiState.Working) {
            workingTarget = TARGET_NONE
        }
    }

    val pageScrollState = rememberScrollState()
    val working = state == BackupViewModel.UiState.Working
    val exporting = working && workingTarget == TARGET_EXPORT
    val importing = working && workingTarget == TARGET_IMPORT
    val onExport: () -> Unit = {
        workingTarget = TARGET_EXPORT
        exportLauncher.launch(backupFileName())
    }
    val onImport: () -> Unit = {
        workingTarget = TARGET_IMPORT
        importLauncher.launch(arrayOf("*/*"))
    }

    // 根 Box 同时承载 Scaffold 与居中弹层：弹层与页面同窗口根节点，不闪状态栏
    Box(modifier = Modifier.fillMaxSize()) {
        SettingsSubpageScaffold(
            currentSection = SettingsSection.GENERAL,
            pageTitle = "备份与恢复",
            onBack = onBack,
            onOpenSection = onOpenSection,
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding(),
            ) {
                val allowsTextSplit = LocalWindowLayout.current.allowsTextSplit
                if (resolveBackupWideLayout(maxWidth, allowsTextSplit)) {
                    BackupWideContent(
                        includeAuth = includeAuth,
                        onIncludeAuthChange = { vm.includeAuth = it },
                        working = working,
                        exporting = exporting,
                        importing = importing,
                        onExport = onExport,
                        onImport = onImport,
                        pageScrollState = pageScrollState,
                    )
                } else {
                    BackupSingleContent(
                        includeAuth = includeAuth,
                        onIncludeAuthChange = { vm.includeAuth = it },
                        working = working,
                        exporting = exporting,
                        importing = importing,
                        onExport = onExport,
                        onImport = onImport,
                        pageScrollState = pageScrollState,
                    )
                }
            }
        }

        val preview = state as? BackupViewModel.UiState.Preview
        if (preview != null) {
            ImportPreviewDialog(
                preview = preview.preview,
                onMerge = {
                    workingTarget = TARGET_IMPORT
                    vm.confirmImport(ImportMode.MERGE)
                },
                onReplace = {
                    workingTarget = TARGET_IMPORT
                    vm.requestReplaceConfirm()
                },
                onDismiss = vm::dismissPreview,
            )
        }

        if (vm.showReplaceConfirm) {
            TingBiliCenteredDialog(
                title = "替换导入？",
                onDismiss = vm::dismissReplaceConfirm,
                content = {
                    Text(
                        text = "将先清空本地收藏夹、BV 收藏、播放历史和当前播放队列，再写入备份内容；设置与登录信息按备份覆盖。此操作不可撤销。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                actions = {
                    FlowRow(
                        horizontalArrangement = Arrangement.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TextButton(onClick = vm::dismissReplaceConfirm) { Text("取消") }
                        TextButton(
                            onClick = {
                                workingTarget = TARGET_IMPORT
                                vm.confirmReplaceImport()
                            },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) { Text("确认替换") }
                    }
                },
            )
        }
    }
}

@Composable
private fun BackupSingleContent(
    includeAuth: Boolean,
    onIncludeAuthChange: (Boolean) -> Unit,
    working: Boolean,
    exporting: Boolean,
    importing: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    pageScrollState: androidx.compose.foundation.ScrollState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(BACKUP_SINGLE_MAX_WIDTH)
            .verticalScroll(pageScrollState)
            .padding(bottom = MiniPlayerClearance)
            .padding(
                start = TingBiliDimens.space4,
                end = TingBiliDimens.space4,
                top = TingBiliDimens.space3,
                bottom = TingBiliDimens.space4,
            ),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
    ) {
        BackupInfoCard()
        BackupExportCard(
            includeAuth = includeAuth,
            onIncludeAuthChange = onIncludeAuthChange,
            working = working,
            exporting = exporting,
            onExport = onExport,
            showScopeInfo = false,
        )
        BackupRestoreCard(
            working = working,
            importing = importing,
            onImport = onImport,
        )
    }
}

@Composable
private fun BackupWideContent(
    includeAuth: Boolean,
    onIncludeAuthChange: (Boolean) -> Unit,
    working: Boolean,
    exporting: Boolean,
    importing: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    pageScrollState: androidx.compose.foundation.ScrollState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(BACKUP_WIDE_MAX_WIDTH)
            .verticalScroll(pageScrollState)
            .padding(bottom = MiniPlayerClearance)
            .padding(
                start = TingBiliDimens.space4,
                end = TingBiliDimens.space4,
                top = TingBiliDimens.space3,
                bottom = TingBiliDimens.space4,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(BACKUP_TWO_COLUMN_GAP),
        ) {
            BackupExportCard(
                includeAuth = includeAuth,
                onIncludeAuthChange = onIncludeAuthChange,
                working = working,
                exporting = exporting,
                onExport = onExport,
                showScopeInfo = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            BackupRestoreCard(
                working = working,
                importing = importing,
                onImport = onImport,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    }
}

/** 内容卡底座：surfaceContainerLow / xLarge 20dp / 1dp 低海拔 / 内边距 16dp。 */
@Composable
private fun BackupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TingBiliDimens.space4),
            verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
            content = content,
        )
    }
}

@Composable
private fun BackupCardTitle(
    title: String,
    icon: ImageVector,
    accent: SettingAccent,
) {
    val accentColors = accent.colors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(TingBiliShapes.medium)
                .background(accentColors.background),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColors.tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 单列顶部说明卡：保留原有备份范围说明原文。 */
@Composable
private fun BackupInfoCard(modifier: Modifier = Modifier) {
    BackupCard(modifier = modifier) {
        Text(
            text = "备份内容",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = BACKUP_SCOPE_DESCRIPTION,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BackupExportCard(
    includeAuth: Boolean,
    onIncludeAuthChange: (Boolean) -> Unit,
    working: Boolean,
    exporting: Boolean,
    onExport: () -> Unit,
    showScopeInfo: Boolean,
    modifier: Modifier = Modifier,
) {
    BackupCard(modifier = modifier) {
        BackupCardTitle(
            title = "导出备份",
            icon = Icons.Filled.Backup,
            accent = SettingAccent.AMBER,
        )
        if (showScopeInfo) {
            Text(
                text = BACKUP_SCOPE_DESCRIPTION,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IncludeAuthToggleRow(
            checked = includeAuth,
            onCheckedChange = onIncludeAuthChange,
            enabled = !working,
        )
        Button(
            onClick = onExport,
            enabled = !working,
            // 与卡标题「导出备份」同文字会让真机选择器无法区分按钮：语义直接挂按钮本体
            // modifier（同 SettingRow 写法，与 Button 内部 clickable 同节点合并），
            // 使 desc 唯一且与 onClick 同节点；文案/onClick/尺寸不变。
            modifier = Modifier
                .semantics(mergeDescendants = true) {
                    contentDescription = "导出备份按钮"
                    role = Role.Button
                }
                .fillMaxWidth()
                .heightIn(min = TingBiliDimens.minTouchTarget),
            shape = TingBiliShapes.large,
        ) {
            if (exporting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Backup,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(TingBiliDimens.space2))
            Text("导出备份", style = MaterialTheme.typography.labelLarge)
        }
        if (exporting) BackupWorkingRow()
    }
}

/** “包含登录信息”整行开关：单一焦点（toggleable + Role.Switch），Switch 不单独接管点击。 */
@Composable
private fun IncludeAuthToggleRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val accent = SettingAccent.PURPLE.colors()
    val contentAlpha = if (enabled) 1f else 0.38f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(TingBiliShapes.medium)
            .toggleable(
                value = checked,
                role = Role.Switch,
                enabled = enabled,
                onValueChange = onCheckedChange,
            )
            .heightIn(min = TingBiliDimens.settingsRowMinHeight)
            .padding(vertical = TingBiliDimens.space2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .alpha(contentAlpha)
                .clip(TingBiliShapes.medium)
                .background(accent.background),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Key,
                contentDescription = null,
                tint = accent.tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(contentAlpha),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = "包含登录信息",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "默认不包含；打开后明文保存 SESSDATA，文件泄露后他人可登录你的账号，请妥善保管",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun BackupRestoreCard(
    working: Boolean,
    importing: Boolean,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackupCard(modifier = modifier) {
        BackupCardTitle(
            title = "恢复备份",
            icon = Icons.Filled.Restore,
            accent = SettingAccent.BLUE,
        )
        FilledTonalButton(
            onClick = onImport,
            enabled = !working,
            // 同导出按钮口径：唯一 desc 挂按钮本体，与 clickable 同节点合并便于真机选择器区分
            modifier = Modifier
                .semantics(mergeDescendants = true) {
                    contentDescription = "导入备份按钮"
                    role = Role.Button
                }
                .fillMaxWidth()
                .heightIn(min = TingBiliDimens.minTouchTarget),
            shape = TingBiliShapes.large,
        ) {
            if (importing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current,
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(TingBiliDimens.space2))
            Text("导入备份", style = MaterialTheme.typography.labelLarge)
        }
        if (importing) BackupWorkingRow()
        Text(
            text = "先预览内容，再选择合并或替换",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = BACKUP_RISK_ALPHA),
            shape = TingBiliShapes.large,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "替换导入会先清空本地收藏夹、BV 收藏、播放历史与当前播放队列，再写入备份内容；此操作不可撤销。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(TingBiliDimens.space3),
            )
        }
    }
}

@Composable
private fun BackupWorkingRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
        )
        Text(
            text = "处理中…",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ImportPreviewDialog(
    preview: BackupPreview,
    onMerge: () -> Unit,
    onReplace: () -> Unit,
    onDismiss: () -> Unit,
) {
    TingBiliCenteredDialog(
        title = "确认导入",
        onDismiss = onDismiss,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "导出时间：${formatExportTime(preview.exportedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "App 版本：${preview.appVersion}",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (preview.includesAuth) {
                    Text(
                        "包含登录账号：导入后将覆盖当前登录",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (preview.settingsCount > 0) {
                    Text(
                        "包含设置：导入后将覆盖当前设置",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.size(4.dp))
                Text(
                    "收藏夹 ${preview.folderCount} 个 · 收藏 ${preview.trackCount} 首",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "BV 收藏 ${preview.bvFavoriteCount} 个 · 历史 ${preview.historyCount} 条",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "搜索历史 ${preview.searchHistoryCount} 条 · 设置 ${preview.settingsCount} 项",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    "合并导入：保留本地现有收藏与历史并合入备份；设置与登录按备份覆盖。\n替换导入：先清空本地收藏、历史与当前播放队列，再写入备份。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        actions = {
            FlowRow(
                horizontalArrangement = Arrangement.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextButton(onClick = onDismiss) { Text("取消") }
                TextButton(onClick = onMerge) { Text("合并导入") }
                TextButton(
                    onClick = onReplace,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("替换导入") }
            }
        },
    )
}

private fun backupFileName(): String {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
    return "tingbili-backup-$stamp.json"
}

private fun formatExportTime(ms: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date(ms))
