package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRadioRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

private const val SHUFFLE_FOOTNOTE =
    "决定在播放列表里选择「随机」后，下一首怎么挑。" +
        "模式本身属于每条列表，在播放页的播放列表里切换。"

private const val LOOP_FOOTNOTE =
    "只决定「播完一轮后是否继续」。单曲循环、顺序、随机三种模式在播放页的播放列表里互斥选择；" +
        "纯随机下一次总有下一首，本身就是无限循环，不受本开关影响。"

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
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: SettingsViewModel = hiltViewModel(),
) {
    val randomPlayMode by vm.randomPlayMode.collectAsStateWithLifecycle()
    val loopAfterListEnd by vm.loopAfterListEnd.collectAsStateWithLifecycle()

    SettingsSubpageScaffold(
        currentSection = SettingsSection.SETTINGS,
        title = "随机循环方式",
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val fontScale = LocalWindowLayout.current.fontScale
            if (isWideSettingsContent(maxWidth, fontScale)) {
                // 宽内容（≥720dp，L 右栏 960dp）：两张等宽概念卡并排；H 右栏 672dp 保持单列防挤。
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(SettingsWideContentMaxWidth)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = MiniPlayerClearance)
                        .padding(
                            horizontal = SettingsContentHorizontalPadding,
                            vertical = 16.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(SettingsTwoColumnGap),
                    verticalAlignment = Alignment.Top,
                ) {
                    ShuffleConceptCard(
                        randomPlayMode = randomPlayMode,
                        onRandomChange = { vm.setRandomPlayMode(it) },
                        modifier = Modifier.weight(1f),
                    )
                    RepeatConceptCard(
                        loopAfterListEnd = loopAfterListEnd,
                        onLoopChange = { vm.setLoopAfterListEnd(it) },
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                // 窄内容：保持原单列两组 + 脚注（文案/默认值/语义不变），只收敛行宽。
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(TingBiliDimens.readingMaxWidth)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = MiniPlayerClearance)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column {
                        SettingSectionLabel("随机方式")
                        SettingsGroup(modifier = Modifier.selectableGroup()) {
                            ShuffleRadioRows(
                                randomPlayMode = randomPlayMode,
                                onRandomChange = { vm.setRandomPlayMode(it) },
                            )
                        }
                        Footnote(
                            SHUFFLE_FOOTNOTE,
                            modifier = Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp),
                        )
                    }

                    Column {
                        SettingSectionLabel("播完怎么办")
                        SettingsGroup {
                            LoopSwitchRow(
                                loopAfterListEnd = loopAfterListEnd,
                                onLoopChange = { vm.setLoopAfterListEnd(it) },
                            )
                        }
                        Footnote(
                            LOOP_FOOTNOTE,
                            modifier = Modifier.padding(top = 8.dp, start = 8.dp, end = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 左概念卡「随机方式」：surfaceContainerLow / xLarge(20dp) + 标题 titleMedium + 图标 + 既有 radio。 */
@Composable
private fun ShuffleConceptCard(
    randomPlayMode: RandomPlayMode,
    onRandomChange: (RandomPlayMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsGroup(modifier = modifier.selectableGroup()) {
        ConceptHeader(
            icon = Icons.Filled.Shuffle,
            accent = SettingAccent.PURPLE,
            title = "随机方式",
        )
        ShuffleRadioRows(
            randomPlayMode = randomPlayMode,
            onRandomChange = onRandomChange,
        )
        Footnote(
            SHUFFLE_FOOTNOTE,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
        )
    }
}

/** 右概念卡「播完怎么办」：与左卡等宽等高自适应，开关行沿用既有 SettingSwitchRow。 */
@Composable
private fun RepeatConceptCard(
    loopAfterListEnd: Boolean,
    onLoopChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsGroup(modifier = modifier) {
        ConceptHeader(
            icon = Icons.Filled.Refresh,
            accent = SettingAccent.BLUE,
            title = "播完怎么办",
        )
        LoopSwitchRow(
            loopAfterListEnd = loopAfterListEnd,
            onLoopChange = onLoopChange,
        )
        Footnote(
            LOOP_FOOTNOTE,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
        )
    }
}

@Composable
private fun ConceptHeader(
    icon: ImageVector,
    accent: SettingAccent,
    title: String,
) {
    val accentColors = accent.colors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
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
        Spacer(Modifier.width(TingBiliDimens.space3))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ShuffleRadioRows(
    randomPlayMode: RandomPlayMode,
    onRandomChange: (RandomPlayMode) -> Unit,
) {
    SettingRadioRow(
        title = "洗牌播放",
        subtitle = "把列表按随机顺序打散，每轮每集最多播一次",
        selected = randomPlayMode == RandomPlayMode.SHUFFLE,
        onClick = { onRandomChange(RandomPlayMode.SHUFFLE) },
    )
    SettingDivider()
    SettingRadioRow(
        title = "纯随机",
        subtitle = "每次下一首都随机挑，可能重复播同一集",
        selected = randomPlayMode == RandomPlayMode.PURE_RANDOM,
        onClick = { onRandomChange(RandomPlayMode.PURE_RANDOM) },
    )
}

@Composable
private fun LoopSwitchRow(
    loopAfterListEnd: Boolean,
    onLoopChange: (Boolean) -> Unit,
) {
    SettingSwitchRow(
        icon = Icons.Filled.Refresh,
        accent = SettingAccent.BLUE,
        title = "列表播放完后循环",
        subtitle = "顺序播放到最后一集后回到第一集；随机模式下播完一轮重洗续播",
        checked = loopAfterListEnd,
        onCheckedChange = onLoopChange,
    )
}

@Composable
private fun Footnote(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
