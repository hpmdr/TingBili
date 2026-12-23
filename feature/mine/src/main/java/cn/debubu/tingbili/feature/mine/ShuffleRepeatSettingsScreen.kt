package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRadioRow
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar

/**
 * 二级页：随机与循环（播放设置 → 随机与循环进入，唯一入口）。
 *
 * 这里是 **App 级偏好**：随机方式与「列表播完后是否循环」各是一条全局设置，对所有列表生效。
 * 播放模式（顺序/随机/单曲循环）与正序/倒序都是队列自己的状态，入口在播放页播放列表弹层，
 * 放这里会让人误以为它也是全局的。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShuffleRepeatSettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val randomPlayMode by vm.randomPlayMode.collectAsStateWithLifecycle()
    val loopAfterListEnd by vm.loopAfterListEnd.collectAsStateWithLifecycle()

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "随机循环方式",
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
                .padding(bottom = MiniPlayerClearance)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                SettingSectionLabel("随机方式")
                SettingsGroup(modifier = Modifier.selectableGroup()) {
                    SettingRadioRow(
                        title = "洗牌播放",
                        subtitle = "把列表按随机顺序打散，每轮每集最多播一次",
                        selected = randomPlayMode == RandomPlayMode.SHUFFLE,
                        onClick = { vm.setRandomPlayMode(RandomPlayMode.SHUFFLE) },
                    )
                    SettingDivider()
                    SettingRadioRow(
                        title = "纯随机",
                        subtitle = "每次下一首都随机挑，可能重复播同一集",
                        selected = randomPlayMode == RandomPlayMode.PURE_RANDOM,
                        onClick = { vm.setRandomPlayMode(RandomPlayMode.PURE_RANDOM) },
                    )
                }
                Footnote(
                    "决定在播放列表里选择「随机」后，下一首怎么挑。" +
                        "模式本身属于每条列表，在播放页的播放列表里切换。",
                )
            }

            Column {
                SettingSectionLabel("播完怎么办")
                SettingsGroup {
                    SettingSwitchRow(
                        icon = Icons.Filled.Refresh,
                        accent = SettingAccent.BLUE,
                        title = "列表播放完后循环",
                        subtitle = "顺序播放到最后一集后回到第一集；随机模式下播完一轮重洗续播",
                        checked = loopAfterListEnd,
                        onCheckedChange = { vm.setLoopAfterListEnd(it) },
                    )
                }
                Footnote(
                    "只决定「播完一轮后是否继续」。单曲循环、顺序、随机三种模式在播放页的播放列表里互斥选择；" +
                        "纯随机下一次总有下一首，本身就是无限循环，不受本开关影响。",
                )
            }
        }
    }
}

@Composable
private fun Footnote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp),
    )
}
