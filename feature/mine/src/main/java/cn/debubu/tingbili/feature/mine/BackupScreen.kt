package cn.debubu.tingbili.feature.mine

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.backup.BackupPreview
import cn.debubu.tingbili.core.data.backup.ImportMode
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliCenteredDialog
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 二级页：备份与恢复（导出 JSON / 导入预览 / 合并或替换）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    vm: BackupViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    // 登录凭证默认不导出（明文 SESSDATA 风险高），需要迁移登录态时由用户显式打开。
    val includeAuth = vm.includeAuth

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { vm.export(it, includeAuth) }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { vm.parseImport(it) }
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
    }

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "备份与恢复",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .centeredContentWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = cn.debubu.tingbili.core.ui.MiniPlayerClearance)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                SettingSectionLabel("备份内容")
                SettingsGroup {
                    Text(
                        "收藏夹、BV 收藏、播放历史、搜索历史与用户设置会写入一个 JSON 文件；当前播放队列/进度、缓存和设备信息不会备份。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }

            Column {
                SettingSectionLabel("导出")
                SettingsGroup {
                    SettingSwitchRow(
                        icon = Icons.Filled.Key,
                        accent = SettingAccent.PURPLE,
                        title = "包含登录信息",
                        subtitle = "默认不包含；打开后明文保存 SESSDATA，文件泄露后他人可登录你的账号，请妥善保管",
                        checked = includeAuth,
                        onCheckedChange = { vm.includeAuth = it },
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Filled.Backup,
                        accent = SettingAccent.AMBER,
                        title = "导出备份",
                        subtitle = "选择保存位置，生成 JSON 文件",
                        onClick = { exportLauncher.launch(backupFileName()) },
                    )
                }
            }

            Column {
                SettingSectionLabel("恢复")
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Filled.Restore,
                        accent = SettingAccent.BLUE,
                        title = "导入备份",
                        subtitle = "先预览内容，再选择合并或替换",
                        onClick = { importLauncher.launch(arrayOf("*/*")) },
                    )
                }
            }

            if (state == BackupViewModel.UiState.Working) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "处理中…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    val preview = state as? BackupViewModel.UiState.Preview
    if (preview != null) {
        ImportPreviewDialog(
            preview = preview.preview,
            onMerge = { vm.confirmImport(ImportMode.MERGE) },
            onReplace = vm::requestReplaceConfirm,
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
                        onClick = vm::confirmReplaceImport,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) { Text("确认替换") }
                }
            },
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
