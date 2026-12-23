package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar

/** 二级页：其他设置（B 站图片格式 / 首页推荐词 / 备份恢复）。子项均为三级页入口，不再用弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneralSettingsScreen(
    onBack: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenImageFormat: () -> Unit = {},
    onOpenHomeKeywords: () -> Unit = {},
    vm: GeneralSettingsViewModel = hiltViewModel(),
) {
    val imageFormat by vm.imageFormat.collectAsStateWithLifecycle()
    val homeKeywords by vm.homeKeywords.collectAsStateWithLifecycle()

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "其他设置",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .centeredContentWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = cn.debubu.tingbili.core.ui.MiniPlayerClearance)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column {
                    SettingSectionLabel("图片")
                    SettingsGroup {
                        SettingRow(
                            icon = Icons.Filled.Image,
                            accent = SettingAccent.CYAN,
                            title = "B 站图片格式",
                            subtitle = "遇到图片无法显示时可切换",
                            value = imageFormatLabel(imageFormat),
                            onClick = onOpenImageFormat,
                        )
                    }
                }

                Column {
                    SettingSectionLabel("发现")
                    SettingsGroup {
                        SettingRow(
                            icon = Icons.Filled.Tag,
                            accent = SettingAccent.PURPLE,
                            title = "首页推荐词",
                            subtitle = "首页发现流按这些词轮换搜索",
                            value = "${homeKeywords.size}个",
                            onClick = onOpenHomeKeywords,
                        )
                    }
                }

                Column {
                    SettingSectionLabel("数据")
                    SettingsGroup {
                        SettingRow(
                            icon = Icons.Filled.Backup,
                            accent = SettingAccent.AMBER,
                            title = "备份与恢复",
                            subtitle = "导出/导入收藏、历史与设置",
                            onClick = onOpenBackup,
                        )
                    }
                }
            }
        }
    }
}

private fun imageFormatLabel(format: ImageFormat): String = when (format) {
    ImageFormat.AVIF -> "AVIF"
    ImageFormat.WEBP -> "WebP"
    ImageFormat.JPEG -> "JPEG"
}
