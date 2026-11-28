package cn.debubu.tingbili.feature.mine

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import cn.debubu.tingbili.core.media.OffloadProbe
import cn.debubu.tingbili.core.media.PlaybackState
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliBottomSheet
import cn.debubu.tingbili.core.ui.component.TingBiliChoiceOption
import cn.debubu.tingbili.core.ui.component.TingBiliChoiceSheet
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliStepSlider
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.RandomPlayMode

/** 二级页：播放设置（播放分组：步长 / 字幕 / 封面入口 / 随机 / 默认音质 + 睡眠偏好 / 解码开关）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAudioDecoders: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenCoverSettings: () -> Unit = {},
    onOpenSubtitleSettings: () -> Unit = {},
    vm: SettingsViewModel = hiltViewModel(),
) {
    val step by vm.stepSec.collectAsStateWithLifecycle()
    val subtitleScale by vm.subtitleScale.collectAsStateWithLifecycle()
    val coverDisplayMode by vm.coverDisplayMode.collectAsStateWithLifecycle()
    val showQueueNumber by vm.showQueueNumber.collectAsStateWithLifecycle()
    val audioHwDecode by vm.audioHwDecode.collectAsStateWithLifecycle()
    val audioOffload by vm.audioOffload.collectAsStateWithLifecycle()
    val offloadActive by vm.offloadEverActive.collectAsStateWithLifecycle()
    val decoderName by vm.currentDecoderName.collectAsStateWithLifecycle()
    val audioQuality by vm.audioQuality.collectAsStateWithLifecycle()
    val randomPlayMode by vm.randomPlayMode.collectAsStateWithLifecycle()
    val repeatMode by vm.repeatMode.collectAsStateWithLifecycle()
    // 纯随机 + 随机开关同时开着时，循环方式由 PlayerManager 强制列表循环（applyShuffleToTransport）
    val shuffleEnabled by vm.shuffleEnabled.collectAsStateWithLifecycle()
    val repeatModeLocked = shuffleEnabled && randomPlayMode == RandomPlayMode.PURE_RANDOM
    val sleepFinishChapter by vm.sleepFinishChapter.collectAsStateWithLifecycle()
    // 本机 DSP 卸载能力（运行时实测，不预设机型）
    val offloadCaps by OffloadProbe.capability.collectAsStateWithLifecycle()
    var showStepSheet by remember { mutableStateOf(false) }
    var showRandomModeSheet by remember { mutableStateOf(false) }
    var showRepeatModeSheet by remember { mutableStateOf(false) }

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

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "播放设置",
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
                .padding(bottom = cn.debubu.tingbili.core.ui.MiniPlayerClearance)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                SettingSectionLabel("播放")
                SettingsGroup {
                    SettingRow(
                        icon = Icons.Filled.Timer,
                        accent = SettingAccent.GREEN,
                        title = "前进 / 后退步长",
                        subtitle = "播放页快进或快退一次跳过的秒数",
                        value = "${step}s",
                        onClick = { showStepSheet = true },
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Filled.ClosedCaption,
                        accent = SettingAccent.PURPLE,
                        title = "字幕字号",
                        subtitle = "全屏与迷你字幕同步缩放",
                        value = subtitleScaleLabel(subtitleScale),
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
                        title = "随机播放方式",
                        subtitle = "洗牌：每轮每集一次；纯随机：下一首可能重复",
                        value = when (randomPlayMode) {
                            RandomPlayMode.SHUFFLE -> "洗牌"
                            RandomPlayMode.PURE_RANDOM -> "纯随机"
                        },
                        onClick = { showRandomModeSheet = true },
                    )
                    SettingDivider()
                    SettingRow(
                        icon = Icons.Filled.Repeat,
                        accent = SettingAccent.BLUE,
                        title = "循环方式",
                        // 纯随机需要有「永远的下一首」，会强制列表循环；此时循环方式被动失效，
                        // 置灰并说明，免得用户设了「不循环」却还在循环
                        subtitle = if (repeatModeLocked) {
                            "已由「纯随机」接管（纯随机需要永远有下一首），关掉随机后恢复"
                        } else {
                            "列表播到最后一集之后怎么办"
                        },
                        value = if (repeatModeLocked) "不可设" else repeatModeLabel(repeatMode),
                        enabled = !repeatModeLocked,
                        onClick = { showRepeatModeSheet = true },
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
                        onCheckedChange = { vm.setShowQueueNumber(it) },
                    )
                    SettingDivider()
                    val notificationsUsable = notificationsEnabled || notificationExempt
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
                        onClick = {
                            val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                            runCatching { context.startActivity(intent) }
                        },
                    )
                }
            }

            Column {
                SettingSectionLabel("睡眠偏好")
                SettingsGroup {
                    SettingSwitchRow(
                        icon = Icons.Filled.Bedtime,
                        accent = SettingAccent.INDIGO,
                        title = "到点后播完本章再停",
                        subtitle = "下次睡眠定时的默认选项，进行中的定时不受影响",
                        checked = sleepFinishChapter,
                        onCheckedChange = { vm.setSleepFinishChapter(it) },
                    )
                }
            }

            Column {
                SettingSectionLabel("解码（切换后下一首生效）")
                SettingsGroup {
                    SettingSwitchRow(
                        icon = Icons.Filled.Bolt,
                        accent = SettingAccent.AMBER,
                        title = "优先硬件解码",
                        subtitle = "硬解更省电，失败自动回落软解",                        checked = audioHwDecode,
                        onCheckedChange = { vm.setAudioHwDecode(it) },
                    )
                    SettingDivider()
                    SettingSwitchRow(
                        icon = Icons.Filled.Memory,
                        accent = SettingAccent.CYAN,
                        title = "省电播放（DSP 卸载）",
                        subtitle = "把压缩音频直接交给 DSP 解码，更省电；是否生效取决于本机",
                        checked = audioOffload,
                        onCheckedChange = { vm.setAudioOffload(it) },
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
    }

    if (showStepSheet) {
        StepSheet(
            step = step,
            onApply = {
                vm.setStep(it)
                showStepSheet = false
            },
            onDismiss = { showStepSheet = false },
        )
    }
    if (showRandomModeSheet) {
        TingBiliChoiceSheet(
            title = "随机播放方式",
            subtitle = "只影响播放列表里打开「随机」后的选曲方式。",
            options = listOf(
                TingBiliChoiceOption(
                    RandomPlayMode.SHUFFLE,
                    "洗牌播放",
                    "把当前列表按随机顺序打散，每轮每集最多播一次",
                ),
                TingBiliChoiceOption(
                    RandomPlayMode.PURE_RANDOM,
                    "纯随机",
                    "每次下一首都从当前列表随机选，可能重复播同一集",
                ),
            ),
            selected = randomPlayMode,
            onApply = {
                vm.setRandomPlayMode(it)
                showRandomModeSheet = false
            },
            onDismiss = { showRandomModeSheet = false },
        )
    }
    if (showRepeatModeSheet) {
        TingBiliChoiceSheet(
            title = "循环方式",
            subtitle = "列表播到最后一集之后的行为；单曲循环只重复当前这一集。",
            options = listOf(
                TingBiliChoiceOption(
                    PlaybackState.REPEAT_MODE_OFF,
                    "不循环",
                    "播完最后一集就停下来，队列保持不动",
                ),
                TingBiliChoiceOption(
                    PlaybackState.REPEAT_MODE_ONE,
                    "单曲循环",
                    "一直重复播当前这一集，手动切下一集才离开",
                ),
                TingBiliChoiceOption(
                    PlaybackState.REPEAT_MODE_ALL,
                    "列表循环",
                    "播完最后一集回到第一集，整个队列不断循环",
                ),
            ),
            selected = repeatMode,
            onApply = {
                vm.setRepeatMode(it)
                showRepeatModeSheet = false
            },
            onDismiss = { showRepeatModeSheet = false },
        )
    }
}

private fun coverDisplayModeLabel(mode: CoverDisplayMode): String = when (mode) {
    CoverDisplayMode.BV_COVER -> "BV 封面"
    CoverDisplayMode.FIRST_FRAME -> "BV 首帧"
}

/** 循环方式三档（与 PlaybackState.REPEAT_MODE_* 一一对应；未知值按不循环兜底） */
internal fun repeatModeLabel(mode: Int): String = when (mode) {
    PlaybackState.REPEAT_MODE_ONE -> "单曲循环"
    PlaybackState.REPEAT_MODE_ALL -> "列表循环"
    else -> "不循环"
}

/**
 * 步长 BottomSheet：大号读数作锚点 + 细轨刻度滑轨，快捷档位兜底不滑动也能选。
 * 只改本地草稿，应用后才落盘；滑动关闭视为取消。
 */
@Composable
private fun StepSheet(
    step: Int,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(step) { mutableIntStateOf(step.coerceIn(STEP_MIN, STEP_MAX)) }
    TingBiliBottomSheet(
        title = "前进 / 后退步长",
        subtitle = "播放页快进或快退一次跳过的秒数。",
        onDismissRequest = onDismiss,
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
            Button(onClick = { onApply(draft) }) { Text("应用") }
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
            onValueChange = { draft = it },
            valueRange = STEP_MIN..STEP_MAX,
            step = STEP_INTERVAL,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            STEP_PRESETS.forEach { value ->
                FilterChip(
                    selected = draft == value,
                    onClick = { draft = value },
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
