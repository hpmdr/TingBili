package cn.debubu.tingbili.feature.mine

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.core.media.OffloadProbe
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliBottomSheet
import cn.debubu.tingbili.core.ui.component.TingBiliStepSlider
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality

/** 二级页：播放设置（播放分组：步长 / 字幕 / 封面 / 随机与循环 / 默认音质 + 睡眠偏好 / 解码开关）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAudioDecoders: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenCoverSettings: () -> Unit = {},
    onOpenSubtitleSettings: () -> Unit = {},
    onOpenShuffleRepeat: () -> Unit = {},
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: SettingsViewModel = hiltViewModel(),
) {
    val step by vm.stepSec.collectAsStateWithLifecycle()
    val subtitleMode by vm.playbackMode.collectAsStateWithLifecycle()
    val coverDisplayMode by vm.coverDisplayMode.collectAsStateWithLifecycle()
    val showQueueNumber by vm.showQueueNumber.collectAsStateWithLifecycle()
    val keepScreenOnInPlayer by vm.keepScreenOnInPlayer.collectAsStateWithLifecycle()
    val audioHwDecode by vm.audioHwDecode.collectAsStateWithLifecycle()
    val audioOffload by vm.audioOffload.collectAsStateWithLifecycle()
    val offloadActive by vm.offloadEverActive.collectAsStateWithLifecycle()
    val decoderName by vm.currentDecoderName.collectAsStateWithLifecycle()
    val audioQuality by vm.audioQuality.collectAsStateWithLifecycle()
    val randomPlayMode by vm.randomPlayMode.collectAsStateWithLifecycle()
    val loopAfterListEnd by vm.loopAfterListEnd.collectAsStateWithLifecycle()
    val sleepFinishChapter by vm.sleepFinishChapter.collectAsStateWithLifecycle()
    // 本机 DSP 卸载能力（运行时实测，不预设机型）
    val offloadCaps by OffloadProbe.capability.collectAsStateWithLifecycle()
    val showStepSheet = vm.showStepSheet

    // 通知栏播放控制：媒体通知豁免 POST_NOTIFICATIONS，只有用户手动关闭系统通知才会失效。
    val context = LocalContext.current
    var notificationsEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var notificationExempt by remember { mutableStateOf(isMediaNotificationExempt(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        notificationExempt = isMediaNotificationExempt(context)
    }
    val notificationsUsable = notificationsEnabled || notificationExempt
    val onOpenNotificationSettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        runCatching { context.startActivity(intent) }
    }

    SettingsSubpageScaffold(
        currentSection = SettingsSection.SETTINGS,
        title = "播放设置",
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val fontScale = LocalWindowLayout.current.fontScale
            val wide = isWideSettingsContent(maxWidth, fontScale)
            if (wide) {
                // 宽内容（L 右栏 ≥720dp）：左 = 播放行为组，右 = 播放页体验 + 睡眠偏好 + 解码。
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
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column {
                            SettingSectionLabel("播放")
                            SettingsGroup {
                                PlaybackBehaviorRows(
                                    step = step,
                                    subtitleMode = subtitleMode,
                                    coverDisplayMode = coverDisplayMode,
                                    randomPlayMode = randomPlayMode,
                                    loopAfterListEnd = loopAfterListEnd,
                                    audioQuality = audioQuality,
                                    showQueueNumber = showQueueNumber,
                                    onStepClick = { vm.openStepSheet(step) },
                                    onOpenSubtitleSettings = onOpenSubtitleSettings,
                                    onOpenCoverSettings = onOpenCoverSettings,
                                    onOpenShuffleRepeat = onOpenShuffleRepeat,
                                    onOpenQuality = onOpenQuality,
                                    onShowQueueNumberChange = { vm.setShowQueueNumber(it) },
                                )
                            }
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column {
                            SettingSectionLabel("播放页体验")
                            SettingsGroup {
                                PlayerPageRows(
                                    keepScreenOnInPlayer = keepScreenOnInPlayer,
                                    notificationsUsable = notificationsUsable,
                                    onKeepScreenOnChange = { vm.setKeepScreenOnInPlayer(it) },
                                    onOpenNotificationSettings = onOpenNotificationSettings,
                                )
                            }
                        }
                        SleepPreferenceGroup(
                            sleepFinishChapter = sleepFinishChapter,
                            onSleepFinishChapterChange = { vm.setSleepFinishChapter(it) },
                        )
                        DecoderGroup(
                            audioHwDecode = audioHwDecode,
                            audioOffload = audioOffload,
                            offloadActive = offloadActive,
                            decoderName = decoderName,
                            offloadCaps = offloadCaps,
                            onHwDecodeChange = { vm.setAudioHwDecode(it) },
                            onOffloadChange = { vm.setAudioOffload(it) },
                            onOpenAudioDecoders = onOpenAudioDecoders,
                        )
                    }
                }
            } else {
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
                        SettingSectionLabel("播放")
                        SettingsGroup {
                            PlaybackBehaviorRows(
                                step = step,
                                subtitleMode = subtitleMode,
                                coverDisplayMode = coverDisplayMode,
                                randomPlayMode = randomPlayMode,
                                loopAfterListEnd = loopAfterListEnd,
                                audioQuality = audioQuality,
                                showQueueNumber = showQueueNumber,
                                onStepClick = { vm.openStepSheet(step) },
                                onOpenSubtitleSettings = onOpenSubtitleSettings,
                                onOpenCoverSettings = onOpenCoverSettings,
                                onOpenShuffleRepeat = onOpenShuffleRepeat,
                                onOpenQuality = onOpenQuality,
                                onShowQueueNumberChange = { vm.setShowQueueNumber(it) },
                            )
                            SettingDivider()
                            PlayerPageRows(
                                keepScreenOnInPlayer = keepScreenOnInPlayer,
                                notificationsUsable = notificationsUsable,
                                onKeepScreenOnChange = { vm.setKeepScreenOnInPlayer(it) },
                                onOpenNotificationSettings = onOpenNotificationSettings,
                            )
                        }
                    }

                    SleepPreferenceGroup(
                        sleepFinishChapter = sleepFinishChapter,
                        onSleepFinishChapterChange = { vm.setSleepFinishChapter(it) },
                    )

                    DecoderGroup(
                        audioHwDecode = audioHwDecode,
                        audioOffload = audioOffload,
                        offloadActive = offloadActive,
                        decoderName = decoderName,
                        offloadCaps = offloadCaps,
                        onHwDecodeChange = { vm.setAudioHwDecode(it) },
                        onOffloadChange = { vm.setAudioOffload(it) },
                        onOpenAudioDecoders = onOpenAudioDecoders,
                    )
                }
            }
        }
    }

    if (showStepSheet) {
        StepSheet(
            draft = vm.stepDraft,
            onDraftChange = { vm.stepDraft = it },
            onApply = { vm.applyStepDraft() },
            onDismiss = { vm.closeStepSheet() },
        )
    }
}

@Composable
private fun PlaybackBehaviorRows(
    step: Int,
    subtitleMode: SubtitlePlaybackMode,
    coverDisplayMode: CoverDisplayMode,
    randomPlayMode: RandomPlayMode,
    loopAfterListEnd: Boolean,
    audioQuality: Int,
    showQueueNumber: Boolean,
    onStepClick: () -> Unit,
    onOpenSubtitleSettings: () -> Unit,
    onOpenCoverSettings: () -> Unit,
    onOpenShuffleRepeat: () -> Unit,
    onOpenQuality: () -> Unit,
    onShowQueueNumberChange: (Boolean) -> Unit,
) {
    SettingRow(
        icon = Icons.Filled.Timer,
        accent = SettingAccent.GREEN,
        title = "前进 / 后退步长",
        subtitle = "播放页快进或快退一次跳过的秒数",
        value = "${step}s",
        onClick = onStepClick,
    )
    SettingDivider()
    SettingRow(
        icon = Icons.Filled.ClosedCaption,
        accent = SettingAccent.PURPLE,
        title = "字幕",
        subtitle = "播放模式与全屏效果",
        value = subtitleModeLabel(subtitleMode),
        onClick = onOpenSubtitleSettings,
    )
    SettingDivider()
    SettingRow(
        icon = Icons.Filled.Image,
        accent = SettingAccent.PURPLE,
        title = "播放封面",
        subtitle = "播放页、迷你播放器与系统媒体封面",
        value = coverDisplayModeLabel(coverDisplayMode),
        onClick = onOpenCoverSettings,
    )
    SettingDivider()
    SettingRow(
        icon = Icons.Filled.Shuffle,
        accent = SettingAccent.BLUE,
        title = "随机与循环",
        subtitle = "随机决定下一首怎么挑，播完是否回头单独设置",
        value = if (randomPlayMode == RandomPlayMode.PURE_RANDOM) "纯随机 · 无限续播"
        else randomModeShort(randomPlayMode) + " · " + if (loopAfterListEnd) "播完循环" else "播完停止",
        onClick = onOpenShuffleRepeat,
    )
    SettingDivider()
    SettingRow(
        icon = Icons.Filled.HighQuality,
        accent = SettingAccent.PINK,
        title = "默认音质",
        subtitle = "高档需登录/会员，拿不到自动回落",
        value = AudioQuality.fromCode(audioQuality).shortDesc,
        onClick = onOpenQuality,
    )
    SettingDivider()
    SettingSwitchRow(
        icon = Icons.Filled.FormatListNumbered,
        accent = SettingAccent.BLUE,
        title = "显示序号",
        subtitle = "章节标题前加队列序号；关掉只显示 P 名（播放页/迷你条/通知栏同步）",
        checked = showQueueNumber,
        onCheckedChange = onShowQueueNumberChange,
    )
}

@Composable
private fun PlayerPageRows(
    keepScreenOnInPlayer: Boolean,
    notificationsUsable: Boolean,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    SettingSwitchRow(
        icon = Icons.Filled.LightMode,
        accent = SettingAccent.AMBER,
        title = "播放页常亮",
        subtitle = "仅正在播放且停留在播放页（含全屏歌词）时保持亮屏；暂停、离开页面或切后台自动恢复系统熄屏",
        checked = keepScreenOnInPlayer,
        onCheckedChange = onKeepScreenOnChange,
    )
    SettingDivider()
    SettingRow(
        icon = Icons.Filled.Notifications,
        accent = SettingAccent.AMBER,
        title = "通知栏播放控制",
        subtitle = if (notificationsUsable) {
            "通知栏和锁屏可暂停、切歌，耳机线控可用"
        } else {
            "通知栏和锁屏不会显示播放控制，点击去系统设置"
        },
        value = if (notificationsUsable) "已开启" else "已关闭",
        onClick = onOpenNotificationSettings,
    )
}

@Composable
private fun SleepPreferenceGroup(
    sleepFinishChapter: Boolean,
    onSleepFinishChapterChange: (Boolean) -> Unit,
) {
    Column {
        SettingSectionLabel("睡眠偏好")
        SettingsGroup {
            SettingSwitchRow(
                icon = Icons.Filled.Bedtime,
                accent = SettingAccent.INDIGO,
                title = "到点后播完本章再停",
                subtitle = "下次睡眠定时的默认选项，进行中的定时不受影响",
                checked = sleepFinishChapter,
                onCheckedChange = onSleepFinishChapterChange,
            )
        }
    }
}

@Composable
private fun DecoderGroup(
    audioHwDecode: Boolean,
    audioOffload: Boolean,
    offloadActive: Boolean,
    decoderName: String?,
    offloadCaps: Map<String, Boolean>?,
    onHwDecodeChange: (Boolean) -> Unit,
    onOffloadChange: (Boolean) -> Unit,
    onOpenAudioDecoders: () -> Unit,
) {
    Column {
        SettingSectionLabel("解码（切换后下一首生效）")
        SettingsGroup {
            SettingSwitchRow(
                icon = Icons.Filled.Bolt,
                accent = SettingAccent.AMBER,
                title = "优先硬件解码",
                subtitle = "硬解更省电，失败自动回落软解",
                checked = audioHwDecode,
                onCheckedChange = onHwDecodeChange,
            )
            SettingDivider()
            SettingSwitchRow(
                icon = Icons.Filled.Memory,
                accent = SettingAccent.CYAN,
                title = "省电播放（DSP 卸载）",
                subtitle = "把压缩音频直接交给 DSP 解码，更省电；是否生效取决于本机",
                checked = audioOffload,
                onCheckedChange = onOffloadChange,
            )
            // 开关打开但本机始终没接管时给出原因。能力判定一律用运行时实测
            // （OffloadProbe 真建 offload AudioTrack），不预设任何 SoC 型号。
            val offloadSupportedLocally = offloadCaps?.values?.any { it } == true
            val showOffloadHint = audioOffload && !offloadActive && decoderName != null
            if (showOffloadHint) {
                Text(
                    text = when {
                        offloadCaps == null ->
                            "正在检测本机 DSP 卸载能力…"
                        !offloadSupportedLocally ->
                            "本机硬件/系统不支持音频卸载（实测所有常见格式都建不出 DSP 直通通道），" +
                                "当前为软件解码（${decoderName}）。开关可保持开启，但它在本机不会生效。"
                        else ->
                            "本机支持 DSP 卸载，但当前音频没能走通（常见于系统音效链拦住压缩直通，" +
                                "可在系统「声音与振动 → 音效」里关闭音效后重试）。" +
                                "开关保持开启，条件满足时会自动接管。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                )
            }
            SettingDivider()
            SettingRow(
                icon = Icons.AutoMirrored.Filled.List,
                accent = SettingAccent.INDIGO,
                title = "本机音频解码器",
                subtitle = "MediaCodec 实测列表，仅问题定位用",
                onClick = onOpenAudioDecoders,
            )
        }
    }
}

internal fun coverDisplayModeLabel(mode: CoverDisplayMode): String = when (mode) {
    CoverDisplayMode.BV_COVER -> "BV 封面"
    CoverDisplayMode.FIRST_FRAME -> "BV 首帧"
}

/** 随机方式简称（播放设置行内值用；完整说明在「随机与循环」子页） */
internal fun randomModeShort(mode: RandomPlayMode): String = when (mode) {
    RandomPlayMode.SHUFFLE -> "洗牌"
    RandomPlayMode.PURE_RANDOM -> "纯随机"
}

/**
 * 步长 BottomSheet：大号读数作锚点 + 细轨刻度滑轨，快捷档位兜底不滑动也能选。
 * 只改本地草稿，应用后才落盘；滑动关闭视为取消。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepSheet(
    draft: Int,
    onDraftChange: (Int) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    TingBiliBottomSheet(
        title = "前进 / 后退步长",
        subtitle = "播放页快进或快退一次跳过的秒数。",
        onDismissRequest = onDismiss,
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
            Button(onClick = onApply) { Text("应用") }
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = draft.toString(),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "秒",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
            )
        }
        TingBiliStepSlider(
            value = draft,
            onValueChange = onDraftChange,
            valueRange = STEP_MIN..STEP_MAX,
            step = STEP_INTERVAL,
        )
        // 2x 字体下四枚快捷档位一行放不下：FlowRow 自动换行
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            STEP_PRESETS.forEach { value ->
                FilterChip(
                    selected = draft == value,
                    onClick = { onDraftChange(value) },
                    label = { Text("${value}s") },
                )
            }
        }
    }
}

private const val STEP_MIN = 5
private const val STEP_MAX = 60
private const val STEP_INTERVAL = 5
private val STEP_PRESETS = listOf(5, 15, 30, 60)

/**
 * 13+ 未授予 POST_NOTIFICATIONS 时，媒体会话通知仍可显示（平台豁免）。
 * 与「用户手动关闭系统通知」区分：只有后者才需要提示/引导。
 */
private fun isMediaNotificationExempt(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

/** 字幕播放模式简称（播放设置字幕行右侧值用） */
internal fun subtitleModeLabel(mode: SubtitlePlaybackMode): String = when (mode) {
    SubtitlePlaybackMode.FULL -> "完整"
    SubtitlePlaybackMode.BALANCED -> "均衡"
    SubtitlePlaybackMode.POWER_SAVER -> "省电"
}
