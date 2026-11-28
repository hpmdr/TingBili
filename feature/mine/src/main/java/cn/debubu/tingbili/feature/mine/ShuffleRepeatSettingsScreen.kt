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
import cn.debubu.tingbili.core.media.PlaybackState
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRadioRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar

/**
 * 二级页：随机与循环（播放设置 → 随机与循环进入，唯一入口）。
 *
 * 这里是 **App 级偏好**：随机方式与循环方式各是一条全局设置，对所有列表生效。
 * 因此本页只放这两项，不放「当前列表是否随机」——那是队列自己的开关，
 * 入口在播放列表弹层和学习进度一起，放这里会让人误以为它也是全局的。
 *
 * 两者合到一页是因为它们会互相影响（见下方说明段），而不是因为它们同一层级。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShuffleRepeatSettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val randomPlayMode by vm.randomPlayMode.collectAsStateWithLifecycle()
    val repeatMode by vm.repeatMode.collectAsStateWithLifecycle()

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "随机与循环",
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
                    "决定在播放列表里打开「随机」后，下一首怎么挑。" +
                        "开关本身属于每条列表，在播放页的播放列表里切换。",
                )
            }

            Column {
                SettingSectionLabel("循环方式")
                SettingsGroup(modifier = Modifier.selectableGroup()) {
                    SettingRadioRow(
                        title = "不循环",
                        subtitle = "播完最后一集就停下来，队列保持不动",
                        selected = repeatMode == PlaybackState.REPEAT_MODE_OFF,
                        onClick = { vm.setRepeatMode(PlaybackState.REPEAT_MODE_OFF) },
                    )
                    SettingDivider()
                    SettingRadioRow(
                        title = "单曲循环",
                        subtitle = "一直重复播当前这一集，手动切下一集才离开",
                        selected = repeatMode == PlaybackState.REPEAT_MODE_ONE,
                        onClick = { vm.setRepeatMode(PlaybackState.REPEAT_MODE_ONE) },
                    )
                    SettingDivider()
                    SettingRadioRow(
                        title = "列表循环",
                        subtitle = "播完最后一集回到第一集，整个队列不断循环",
                        selected = repeatMode == PlaybackState.REPEAT_MODE_ALL,
                        onClick = { vm.setRepeatMode(PlaybackState.REPEAT_MODE_ALL) },
                    )
                }
                Footnote(
                    "决定播完最后一集之后怎么办。注意：列表开着随机且方式为「纯随机」时，" +
                        "为保证下一首永远存在，实际会按列表循环走，此时这里的「不循环／单曲循环」不生效；" +
                        "改成「洗牌播放」或关掉那条列表的随机即可恢复。",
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
