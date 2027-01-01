package cn.debubu.tingbili.feature.player

import androidx.compose.runtime.derivedStateOf
import androidx.compose.material.icons.filled.History
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Surface
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButton
import cn.debubu.tingbili.core.ui.component.TingBiliTrackRow
import cn.debubu.tingbili.core.ui.component.SettingRadioRow
import cn.debubu.tingbili.core.ui.component.TingBiliSheetContent
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.TingBiliType
import cn.debubu.tingbili.core.ui.trackMetaLabel

/** 右上 ⋮ 动作表（A4 极简）：无图标细分割线，内容 / 播放两组；与底部 AuxBar 零重复。
 *  窗宽足够时两组左右并排（同一批行组件按宽排布，横屏矮窗下不滚页全见）；窄窗单列。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerMoreSheetContent(
    bv: String?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onDetail: () -> Unit,
    onCopyBv: () -> Unit,
    onOpenInBili: () -> Unit,
    onSubtitleSettings: () -> Unit,
    onCoverSettings: () -> Unit,
    onShuffleRepeat: () -> Unit,
    onSettings: () -> Unit,
) {
    // 页内浮层正文：外壳（遮罩/手柄/关闭）由 SheetOverlayHost 提供，本函数只负责内容排布
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // 宽窗（横屏矮窗弹窗宽 640dp）两组并排：内容组左、播放组右，用宽换高不滚页
            val wide = maxWidth >= 560.dp
            // 并排行距收紧一档：单列高度约 520dp，双列后播放组 4 行决定高度，8dp 时约 345dp
            val rowPadding = if (wide) 5 else 12
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = if (wide) 8.dp else 32.dp),
            ) {
                Text(
                    text = "更多操作",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (wide) 4.dp else 8.dp),
                )
                @Composable
                fun contentGroup() {
                    MoreGroupTitle("内容", topPadding = if (wide) 4 else 12)
                    MoreBareRow(
                        title = if (refreshing) "正在刷新…" else "刷新当前内容",
                        subtitle = "重新拉取分P与播放地址",
                        busy = refreshing,
                        enabled = !refreshing,
                        onClick = onRefresh,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "查看 BV 详情",
                        subtitle = "跳转视频详情页",
                        onClick = onDetail,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "在 Bilibili 打开",
                        subtitle = if (bv != null) "长按可复制 BV" else "当前没有 BV",
                        onClick = onOpenInBili,
                        onLongClick = onCopyBv,
                        enabled = bv != null,
                        verticalPadding = rowPadding,
                    )
                }
                @Composable
                fun playGroup() {
                    MoreGroupTitle("播放", topPadding = if (wide) 4 else 12)
                    MoreBareRow(
                        title = "字幕设置",
                        subtitle = "播放模式 · 字号扫光 · 全屏效果",
                        onClick = onSubtitleSettings,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "播放封面",
                        subtitle = "播放页、迷你播放器与系统媒体封面",
                        onClick = onCoverSettings,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "随机循环方式",
                        subtitle = "随机决定下一首怎么挑，播完是否回头单独设置",
                        onClick = onShuffleRepeat,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "全部播放设置",
                        subtitle = "可改：步进秒数 · 定时默认 · 睡眠偏好 · 默认音质",
                        onClick = onSettings,
                        verticalPadding = rowPadding,
                    )
                }
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) { contentGroup() }
                        Column(modifier = Modifier.weight(1f)) { playGroup() }
                    }
                } else {
                    contentGroup()
                    playGroup()
                }
            }
        }
}

@Composable
private fun MoreGroupTitle(text: String, topPadding: Int = 12) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = topPadding.dp, bottom = 2.dp),
    )
}

/** A4 极简行：无图标，左标题 + 副标题，右 › / 转圈，行间细分割线。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MoreBareRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    busy: Boolean = false,
    enabled: Boolean = true,
    verticalPadding: Int = 12,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TingBiliShapes.small)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 8.dp, vertical = verticalPadding.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Text(
                text = "›",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
/**
 * 播放信息二级页（A4 极简，随更多菜单同语言）：‹ 返回上一级，当前状态 + 音频 / 播放分组 K-V + DSP 状态提示。
 * 只读。只有「没有在播曲目」时才隐藏技术行；**暂停、播完仍完整展示**——
 * 参数是起播时系统回调进来的真实值，暂停不会让它失效，隐藏等于看不到当前这一曲的格式。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaybackInfoSheetContent(
    info: cn.debubu.tingbili.core.media.PipelineInfo,
    hasTrack: Boolean,
    statusText: String,
    /** 页内辅助面板复用时不重复显示居中标题（外层已有 Tab/页头）。 */
    showTitle: Boolean = true,
) {
    val stage = playbackInfoStage(hasTrack, info.hasParameters)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
    ) {
            if (showTitle) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "播放信息",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(),
                    )
                }
            }
            // 当前状态永远第一行：暂停/播完都是"当前这一曲"的状态，不是"没有信息"
            PlaybackInfoRow("当前状态", statusText)
            when (stage) {
                PlaybackInfoStage.NoTrack, PlaybackInfoStage.Preparing -> {
                    Text(
                        text = if (stage == PlaybackInfoStage.NoTrack) {
                            "还没有在播的音频。开始播放后，这里会显示解码器、格式、码率等真实管线参数；下面是当前开关与偏好，随时可改。"
                        } else {
                            "这一曲的管线参数还没读出来（起播或恢复播放后会显示）；下面是当前开关与偏好。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.height(4.dp))
                    PlaybackInfoPreferenceRows(info)
                }
                // 参数已就绪：暂停、播完都照常展示（值不会失效，只是不再变化）。
                // 窗格内恒单列（2026-12-27 用户反馈：横屏右栏约 446dp 内容宽走双列时，
                // 两组并排各半 + 长值不换行会互相挤压重叠）；仅居中浮层宽窗（≥760dp 内容宽）才双列。
                PlaybackInfoStage.Ready -> BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth >= 760.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                PlaybackInfoAudioRows(info, labelWidth = 84.dp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                PlaybackInfoPlayRows(info, labelWidth = 84.dp)
                            }
                        }
                    } else {
                        // 必须套 Column：BoxWithConstraints 内容是 BoxScope，两组直接发子项会叠放绘制
                        // （2026-12-27 横屏播放中实测：音频组与播放组叠印不可读）
                        Column(modifier = Modifier.fillMaxWidth()) {
                            PlaybackInfoTechnicalRows(info)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // 固定科普：三级解码的功耗顺序 + SoC 侧实测通说，不随本机探测结果变化。
            Text(
                text = "解码功耗：DSP 卸载最低，硬件解码次之，CPU 软件解码最高。" +
                    "DSP 卸载由低功耗芯片解码、主芯片可休眠，比硬解更省电；硬解又比 CPU 软解省电。" +
                    "真机实测：高通旗舰 SoC 一般支持 DSP 卸载和音频硬解；联发科 SoC 一般只支持软解。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
}

/** 音频组技术行：单列与双列共用同一批行，仅标签列宽按列宽收紧。 */
@Composable
private fun PlaybackInfoAudioRows(
    info: cn.debubu.tingbili.core.media.PipelineInfo,
    labelWidth: androidx.compose.ui.unit.Dp = 96.dp,
) {
    MoreGroupTitle("音频")
    PlaybackInfoRow("封装/编码", info.mimeType ?: "读取中…", labelWidth)
    info.codecs?.let { PlaybackInfoRow("编码参数", it, labelWidth) }
    // 码率：容器写了就用真实值（AAC/E-AC-3）；没写（Hi-Res FLAC 是 VBR 且容器头
    // 不含码率）先用接口档位标称值兜底；整集命中本地缓存连解析都不发生时，
    // 给终态「无损 VBR」，不能永远停在「读取中…」误导成还在加载
    // 码率只认容器/解码格式里的**实际**码率：没读到就显示「读取中…」，
    // 绝不拿接口的档位标称值（192K/132K/64K）充数——那是"这一档标多少"，
    // 不是"这段字节实际多少"。Hi-Res FLAC 是 VBR、容器头不写码率，给终态「无损 VBR」。
    PlaybackInfoRow(
        "码率",
        when {
            info.bitrateKbps != null -> "${info.bitrateKbps} kbps"
            info.mimeType?.startsWith("audio/flac") == true -> "无损 VBR（无固定码率）"
            else -> "读取中…"
        },
        labelWidth,
    )
    PlaybackInfoRow("采样率", if (info.sampleRateHz > 0) "${info.sampleRateHz} Hz" else "读取中…", labelWidth)
    PlaybackInfoRow("声道", if (info.channelCount > 0) info.channelCount.toString() else "读取中…", labelWidth)
}

/** 播放组技术行：与音频组同理。 */
@Composable
private fun PlaybackInfoPlayRows(
    info: cn.debubu.tingbili.core.media.PipelineInfo,
    labelWidth: androidx.compose.ui.unit.Dp = 96.dp,
) {
    MoreGroupTitle("播放")
    PlaybackInfoRow(
        "解码器",
        info.decoderName ?: if (info.offloadActive) "DSP 芯片直接解码（不经过 CPU）" else "读取中…",
        labelWidth,
    )
    PlaybackInfoRow(
        "解码方式",
        when {
            info.offloadActive -> "DSP 硬件直解（功耗最低）"
            // 格式已回调但解码器名还没到（起播瞬间）：不写"未知"吓人
            info.decoderName == null -> "读取中…"
            else -> info.decoderKind
        },
        labelWidth,
    )
    PlaybackInfoRow(
        "DSP 卸载",
        when {
            !info.offloadEnabled -> "已关闭（可在设置里打开，灭屏听歌更省电）"
            info.offloadActive && info.offloadSleeping -> "生效中：低功耗芯片解码，主芯片已休眠"
            info.offloadActive -> "生效中：低功耗芯片解码，主芯片可休眠"
            else -> "已开启，当前音频不支持，已自动回落"
        },
        labelWidth,
    )
    PlaybackInfoRow("倍速", "${info.speed}x", labelWidth)
}

/** 技术行（音频 / 播放两组）：只在管线参数已就绪时出现，暂停时同样有效。窄窗单列依次排。 */
@Composable
private fun PlaybackInfoTechnicalRows(info: cn.debubu.tingbili.core.media.PipelineInfo) {
    PlaybackInfoAudioRows(info)
    PlaybackInfoPlayRows(info)
}

/** 开关与偏好行：无在播曲目 / 参数未就绪时展示，参数就绪后由技术行接替。 */
@Composable
private fun PlaybackInfoPreferenceRows(info: cn.debubu.tingbili.core.media.PipelineInfo) {
    PlaybackInfoRow(
        "DSP 卸载",
        if (!info.offloadEnabled) "已关闭（可在设置里打开，灭屏听歌更省电）"
        else "已开启，播放时条件满足会自动接管",
    )
    PlaybackInfoRow("倍速", "${info.speed}x")
}

@Composable
private fun PlaybackInfoRow(
    label: String,
    value: String,
    labelWidth: androidx.compose.ui.unit.Dp = 96.dp,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 标签定宽不压缩；值占剩余宽并允许换行（长文案如解码方式不得横向溢出压到下一行/邻列）
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(labelWidth),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun AudioQualitySheet(
    options: PlayerViewModel.AudioOptionsUi,
    onRetry: () -> Unit,
    onSelect: (Int) -> Unit,
    showLoginHint: Boolean,
    onLoginClick: () -> Unit,
) {
    TingBiliSheetContent(
        title = "切换音质",
        subtitle = "只列出本视频实际提供的档位（从高到低）；换档不断播。",
    ) {
        AudioQualityOptionsContent(options, onRetry, onSelect, showLoginHint, onLoginClick)
    }
}

/** 音质选项列表本体（弹层外壳之外可复用：信息页内嵌区段与弹层共用同一份渲染）。 */
@Composable
internal fun AudioQualityOptionsContent(
    options: PlayerViewModel.AudioOptionsUi,
    onRetry: () -> Unit,
    onSelect: (Int) -> Unit,
    showLoginHint: Boolean,
    onLoginClick: () -> Unit,
) {
        when (options) {
            is PlayerViewModel.AudioOptionsUi.Hidden,
            is PlayerViewModel.AudioOptionsUi.Loading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
            is PlayerViewModel.AudioOptionsUi.Error -> {
                Text(
                    text = options.msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Button(onClick = onRetry) { Text("重试") }
            }
            is PlayerViewModel.AudioOptionsUi.Ready -> {
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    options.options.forEach { item ->
                        SettingRadioRow(
                            title = item.title,
                            subtitle = item.subTitle.takeIf { it.isNotBlank() },
                            selected = item.selected,
                            onClick = { onSelect(item.code) },
                        )
                    }
                    if (showLoginHint) {
                        Surface(
                            onClick = onLoginClick,
                            shape = TingBiliShapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("登录解锁更高音质", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "192K / 杜比 / Hi-Res 需登录（部分需大会员）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("去登录 ›", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun SleepTimerSheet(
    remainSec: Int?,
    totalMin: Int?,
    finishChapter: Boolean,
    finishDefault: Boolean,
    lastMin: Int,
    endOfChapter: Boolean,
    onSelectMinutes: (Int, Boolean) -> Unit,
    onToggleFinish: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    /** 内嵌右栏页时去掉自带纵向滚动与高度上限（外层页容器负责滚动） */
    inline: Boolean = false,
    /**
     * 内嵌右栏页时的悬浮 IME 兜底：自定义输入聚焦后内容底部预留的滚动余量
     * （见 [sleepTimerImeReserveHeight]）；弹层（S）传默认 0，不占位。
     */
    inlineImeReserve: Dp = 0.dp,
    /** 内嵌右栏页滚动视口高度（null = 不追踪；S 弹层不传）：用于检测 docked 键盘收起 */
    viewportHeight: Dp? = null,
    /** docked 键盘由视口回升判定为收起时的回调（用于把滚动位置滚回顶部） */
    onDockedKeyboardHide: () -> Unit = {},
) {
    val running = remainSec != null || endOfChapter
    // 自定义初值：运行中沿用本次设定，否则上次所选、无记忆则 60；钳制到 30~600，不再贴 30 分钟格（45 也能原样回来）
    // 带 key：冷启动时 flow 初值尚未落盘重组后要用最新值重算（无 key 会钉死初值 60/false）
    val initialMin = (totalMin ?: lastMin).coerceIn(SLEEP_MIN_MIN, SLEEP_MAX_MIN)
    var customText by remember(totalMin, lastMin) { mutableStateOf(initialMin.toString()) }
    var customOpen by remember(totalMin, lastMin) { mutableStateOf(initialMin !in SLEEP_PRESETS) }
    var customFocused by remember { mutableStateOf(false) }
    // 键盘已被用户按返回收起（焦点可能仍在输入框）：靠此标记把余量归零；
    // 再次点击输入框、重新聚焦或关闭/重开自定义后清标记。
    // 不读取 WindowInsets.ime / isImeVisible 来开关余量：搜狗悬浮键盘下这些信号不可靠。
    var dismissedByKeyboardHide by remember { mutableStateOf(false) }
    // 点「自定义」聚焦输入框：用计数触发 LaunchedEffect，保证输入框（FocusRequester）已组合后再请求焦点，
    // 避免旧写法 scope.launch 抢在重组前导致「FocusRequester is not initialized」而聚焦失败。
    var focusRequests by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    var finish by remember(remainSec != null, endOfChapter, finishDefault) {
        mutableStateOf(if (remainSec != null) finishChapter else finishDefault)
    }
    val customError = sleepCustomError(customText)
    val validMin = customText.toIntOrNull()?.takeIf { customError == null }
    LaunchedEffect(focusRequests) {
        if (focusRequests > 0) focusRequester.requestFocus()
    }
    LaunchedEffect(inline, customOpen) {
        if (!inline || !customOpen) dismissedByKeyboardHide = false
    }
    // docked 键盘收起兜底：手机 H 上 pre-IME Back 收不到，改看滚动视口高度轨迹——
    // 键盘弹起时 imePadding 压缩视口（显著变小），收起后显著回升 → 置收起标记并滚回顶部。
    // 悬浮键盘不报 IME inset、视口不变，不会触发；首次取值只记基线也不误触发。
    val viewportTracker = remember { TimerViewportHeightTracker() }
    LaunchedEffect(inline, customOpen, viewportHeight) {
        val height = viewportHeight
        if (!inline || !customOpen || height == null) {
            viewportTracker.reset()
            return@LaunchedEffect
        }
        if (viewportTracker.onViewportHeight(height)) {
            dismissedByKeyboardHide = true
            onDockedKeyboardHide()
        }
    }
    val reserveActive = shouldReserveSleepTimerIme(
        inline = inline,
        customOpen = customOpen,
        customFocused = customFocused,
        dismissedByKeyboardHide = dismissedByKeyboardHide,
    )
    // 页内浮层正文：外壳由 SheetOverlayHost 提供
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // 宽窗分两栏（同一批组件按宽换高）：左=数字读数+预设，右=自定义+开关+确认；窄窗单列到底
            val wide = maxWidth >= 560.dp
            @Composable
            fun heroBlock() {
                val endClock = validMin?.let { sleepEndClockLabel(it) }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = validMin?.toString() ?: "—",
                            style = TingBiliType.playerCountdown(large = wide),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "分钟",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                    Text(
                        text = endClock?.let { "约 $it 后自动停止" } ?: (customError ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (customError != null && validMin == null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            @Composable
            fun presetsBlock() {
                // 预设 3x2：5 档 + 自定义（240 不再孤儿一行）
                val customActive = validMin !in SLEEP_PRESETS
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(listOf(30, 60, 90), listOf(120, 240, null)).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { preset ->
                                if (preset == null) {
                                    FilterChip(
                                        selected = customActive,
                                        onClick = {
                                            customOpen = true
                                            dismissedByKeyboardHide = false
                                            focusRequests++
                                        },
                                        label = {
                                            Text(
                                                "自定义",
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = TextAlign.Center,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    FilterChip(
                                        selected = validMin == preset,
                                        onClick = {
                                            customText = preset.toString()
                                            customOpen = false
                                        },
                                        label = {
                                            Text(
                                                "$preset 分钟",
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = TextAlign.Center,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            @Composable
            fun customBlock() {
                if (customOpen) {
                    // 自定义行：仅自定义模式展开；圆形图标步进替代原来的 -10/+10 文字按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { customText = it.filter(Char::isDigit).take(4) },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .onFocusChanged {
                                    customFocused = it.isFocused
                                    if (it.isFocused) dismissedByKeyboardHide = false
                                }
                                // 悬浮键盘不上报 inset：BACK 在 IME 消费前经过 pre-IME 阶段，
                                // 只做观察不消费，让系统照常收键盘；命中即标记收起，余量立刻归零。
                                .onPreInterceptKeyBeforeSoftKeyboard { event ->
                                    if (inline && customOpen && customFocused &&
                                        event.type == KeyEventType.KeyDown && event.key == Key.Back
                                    ) {
                                        dismissedByKeyboardHide = true
                                    }
                                    false
                                }
                                // 键盘收起后焦点仍在输入框（back 收键盘不清焦点）：再点输入框时清收起标记，
                                // 让悬浮键盘再次弹出时能恢复兜底余量（只观察按下不消费，不影响文本交互）
                                .pointerInput(inline) {
                                    if (!inline) return@pointerInput
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            if (event.type == PointerEventType.Press) {
                                                dismissedByKeyboardHide = false
                                            }
                                        }
                                    }
                                },
                            singleLine = true,
                            isError = customError != null,
                            supportingText = {
                                Text(customError ?: "30~600 的任意整数")
                            },
                            suffix = { Text("分钟") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = {
                                validMin?.let { onSelectMinutes(it, finish); onDismiss() }
                            }),
                        )
                        FilledTonalIconButton(onClick = {
                            val base = customText.toIntOrNull() ?: SLEEP_MIN_MIN
                            customText = (base - 10).coerceIn(SLEEP_MIN_MIN, SLEEP_MAX_MIN).toString()
                        }) { Icon(Icons.Filled.Remove, contentDescription = "减 10 分钟") }
                        FilledTonalIconButton(onClick = {
                            val base = customText.toIntOrNull() ?: SLEEP_MIN_MIN
                            customText = (base + 10).coerceIn(SLEEP_MIN_MIN, SLEEP_MAX_MIN).toString()
                        }) { Icon(Icons.Filled.Add, contentDescription = "加 10 分钟") }
                    }
                }
            }
            @Composable
            fun finishBlock() {
                // 到点后播完本章再停：倒计时结束转入播完即停，不立即暂停
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(TingBiliShapes.medium)
                        .clickable {
                            finish = !finish
                            if (remainSec != null) onToggleFinish(finish)
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "到点后播完本章再停", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "定时结束时播完当前章节再暂停",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = finish, onCheckedChange = {
                        finish = it
                        if (remainSec != null) onToggleFinish(it)
                    })
                }
            }
            @Composable
            fun confirmBlock() {
                Button(
                    onClick = { validMin?.let { onSelectMinutes(it, finish); onDismiss() } },
                    enabled = validMin != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (running) "更新定时（${validMin ?: "—"} 分钟）" else "开始定时（${validMin ?: "—"} 分钟）")
                }
            }
            // 高上限+滚动只是键盘弹起（面板可用高骤减）时的兜底：正常高度下内容装得下不触发滚动；
            // 键盘 inset 由浮层根部统一消费，这里不再加 imePadding
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (inline) Modifier else Modifier.heightIn(max = maxHeight))
                    .then(if (inline) Modifier else Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))
                    .padding(horizontal = 20.dp)
                    .padding(bottom = if (wide) 24.dp else 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "睡眠定时", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (running) {
                    // 运行中提示只用字体颜色强调，不铺底色：图标 + 主色正文 + 文本按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (endOfChapter) "播完本章后自动停止"
                            else "将在 ${sleepLabel(remainSec, false)} 后自动停止",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onCancel(); onDismiss() }) { Text("取消定时") }
                    }
                }
                if (!endOfChapter) {
                    if (wide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                heroBlock()
                                presetsBlock()
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                customBlock()
                                finishBlock()
                                confirmBlock()
                            }
                        }
                    } else {
                        heroBlock()
                        presetsBlock()
                        customBlock()
                        finishBlock()
                        confirmBlock()
                    }
                }
                // 悬浮 IME（如平板搜狗悬浮键盘）不报 WindowInsets.ime，imePadding 拿不到键盘高度：
                // 键盘确实覆盖时在内容底部预留滚动余量，让输入框与「开始定时」能滚到覆盖式键盘上方；
                // 收起键盘（系统报不可见 / 按返回收起 / 失焦 / 关闭自定义）立刻归零，不留长期空白。
                if (reserveActive && inlineImeReserve > 0.dp) {
                    Spacer(Modifier.height(inlineImeReserve))
                }
            }
        }
}

/** 睡眠定时：30~600 分钟，预设 30/60/90/120/240 + 自定义任意整数 */
internal const val SLEEP_MIN_MIN = 30
internal const val SLEEP_MAX_MIN = 600
internal val SLEEP_PRESETS = listOf(30, 60, 90, 120, 240)

/** 自定义输入校验：null=合法，否则为错误文案（超限时禁用确认，不做静默钳制） */
internal fun sleepCustomError(text: String): String? {
    if (text.isBlank()) return "请输入分钟数"
    val v = text.toIntOrNull() ?: return "请输入数字"
    if (v !in SLEEP_MIN_MIN..SLEEP_MAX_MIN) return "请输入 ${SLEEP_MIN_MIN}~${SLEEP_MAX_MIN} 分钟"
    return null
}

/** 预计停止时刻 HH:mm（Hero 副标题用，now 可注入便于单测） */
internal fun sleepEndClockLabel(min: Int, now: LocalTime = LocalTime.now()): String {
    val t = now.plusMinutes(min.toLong())
    return "%02d:%02d".format(t.hour, t.minute)
}

/** 模式分段按钮文案；与 [cn.debubu.tingbili.core.media.PlaybackMode] 一一对应，错位会让显示和实际行为相反。 */
internal fun playbackModeLabel(mode: cn.debubu.tingbili.core.media.PlaybackMode): String = when (mode) {
    cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL -> "顺序播放"
    cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE -> "随机播放"
    cn.debubu.tingbili.core.media.PlaybackMode.REPEAT_ONE -> "单曲循环"
}

/** 播放页辅助栏短标签：顺序态仍显示章节入口，非顺序态直接显示当前模式。 */
internal fun playbackModeShortLabel(mode: cn.debubu.tingbili.core.media.PlaybackMode): String = when (mode) {
    cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL -> "章节"
    cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE -> "随机"
    cn.debubu.tingbili.core.media.PlaybackMode.REPEAT_ONE -> "单曲"
}

/** 模式图标：与章节按钮共用，非顺序模式在辅助栏用突出色强调。 */
internal fun playbackModeIcon(mode: cn.debubu.tingbili.core.media.PlaybackMode): androidx.compose.ui.graphics.vector.ImageVector = when (mode) {
    cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL -> Icons.AutoMirrored.Filled.List
    cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE -> Icons.Rounded.Shuffle
    cn.debubu.tingbili.core.media.PlaybackMode.REPEAT_ONE -> Icons.Filled.RepeatOne
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChapterSheetContent(
    queue: List<cn.debubu.tingbili.core.data.model.Track>,
    currentIndex: Int,
    isPlaying: Boolean,
    sourceTitle: String?,
    playOrder: cn.debubu.tingbili.core.media.PlayOrder,
    playbackMode: cn.debubu.tingbili.core.media.PlaybackMode,
    onPlayOrderChange: (cn.debubu.tingbili.core.media.PlayOrder) -> Unit,
    onPlaybackModeChange: (cn.debubu.tingbili.core.media.PlaybackMode) -> Unit,
    onSelect: (Int) -> Unit,
) {
    // 页内浮层正文：外壳由 SheetOverlayHost 提供
    // 列表高上限 = 弹窗可用高减头部约96dp（两行压紧后约88dp），ChapterQueueContent 内再按实测头高取min收口；再封顶420dp
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sheetListMaxHeight = (maxHeight - 96.dp).coerceIn(140.dp, 420.dp)
        ChapterQueueContent(
            queue = queue,
            currentIndex = currentIndex,
            isPlaying = isPlaying,
            sourceTitle = sourceTitle,
            playOrder = playOrder,
            playbackMode = playbackMode,
            onPlayOrderChange = onPlayOrderChange,
            onPlaybackModeChange = onPlaybackModeChange,
            onSelect = onSelect,
            fillHeight = false,
            listMaxHeight = sheetListMaxHeight,
        )
    }
}

/** 章节队列内容：底部弹层与宽屏/横屏辅助面板共用同一份（头部 + 正序/模式控制 + 列表 + 定位按钮）。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChapterQueueContent(
    queue: List<cn.debubu.tingbili.core.data.model.Track>,
    currentIndex: Int,
    isPlaying: Boolean,
    sourceTitle: String?,
    playOrder: cn.debubu.tingbili.core.media.PlayOrder,
    playbackMode: cn.debubu.tingbili.core.media.PlaybackMode,
    onPlayOrderChange: (cn.debubu.tingbili.core.media.PlayOrder) -> Unit,
    onPlaybackModeChange: (cn.debubu.tingbili.core.media.PlaybackMode) -> Unit,
    onSelect: (Int) -> Unit,
    fillHeight: Boolean,
    modifier: Modifier = Modifier,
    listMaxHeight: androidx.compose.ui.unit.Dp = 420.dp,
    /** 窄栏/横屏右栏紧凑模式（默认 false 保持底部弹层原样）：隐藏来源胶囊与「点击切换」，控制行可换行。 */
    compact: Boolean = false,
    /** 横屏紧凑行：隐藏每行合集副标题（横屏右栏宽、矮窗高紧，重复合集名占行高且截断）；竖屏/宽窗面板保持原样。 */
    hideRowMeta: Boolean = false,
) {
    val listState = rememberLazyListState()
    // 当前项完整可见时不显示「定位当前」；滚出可视区后才出现
    val currentItemVisible by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == currentIndex }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    val scope = rememberCoroutineScope()
    // 打开时、切顺序、跳到新集都定位到当前项：常规视图上方留两条上下文；
    // H 右栏（compact）视口较矮只留 1 条，2x 大字体视口更矮直接当前项置顶，避免当前行被底边裁切。
    val fontScale = LocalDensity.current.fontScale
    val initialContextRows = when {
        fontScale >= 1.5f -> 0
        compact -> 1
        else -> 2
    }
    LaunchedEffect(currentIndex, playOrder, initialContextRows) {
        if (currentIndex in queue.indices) {
            listState.scrollToItem((currentIndex - initialContextRows).coerceAtLeast(0))
        }
    }
    BoxWithConstraints(modifier = modifier) {
        // compact（H 右栏）/ 窄栏（<360dp，如 840 窗 L 右栏）/ 2x 字体：头部收紧并用 FlowRow 换行，
        // 避免 300dp 右栏 + 2x 时来源胶囊/「点击切换」把标题与控制条挤爆。
        val dense = compact || maxWidth < 360.dp || LocalDensity.current.fontScale >= 1.5f
        // 横屏单行头部（2026-12-27 设计定形）：compact 且够宽且非大字体时标题并入控制行单行48dp；
        // 窄栏（如 840 窗 L 右栏 <380dp）或 2x 回退两行 FlowRow，控件文字不截断
        val singleRowHeader = compact && maxWidth >= 380.dp && fontScale < 1.5f
        // 头部实测高（px）：竖屏弹层列表上限按此扣减，避免写死110dp在2x时留空/溢出
        var headerHeightPx by remember { mutableStateOf(0) }
        val headerHeightDp = with(LocalDensity.current) { headerHeightPx.toDp() }
        @Composable
        fun orderGroup(denseStyle: Boolean) {
            Row(
                modifier = Modifier
                    .selectableGroup()
                    .clip(TingBiliShapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    // 只留横向内边距：竖向由各段48dp热区撑满轨道（视觉段36/40居中），轨道不再额外长高
                    .padding(horizontal = if (denseStyle) 3.dp else 4.dp),
            ) {
                OrderChip(
                    label = "正序",
                    icon = Icons.Filled.ArrowUpward,
                    selected = playOrder == cn.debubu.tingbili.core.media.PlayOrder.FORWARD,
                    dense = denseStyle,
                    onClick = {
                        onPlayOrderChange(cn.debubu.tingbili.core.media.PlayOrder.FORWARD)
                        TingBiliMessageBus.show("列表已按正序排列")
                    },
                )
                Spacer(Modifier.width(if (denseStyle) 2.dp else 4.dp))
                OrderChip(
                    label = "倒序",
                    icon = Icons.Filled.ArrowDownward,
                    selected = playOrder == cn.debubu.tingbili.core.media.PlayOrder.REVERSE,
                    dense = denseStyle,
                    onClick = {
                        onPlayOrderChange(cn.debubu.tingbili.core.media.PlayOrder.REVERSE)
                        TingBiliMessageBus.show("列表已按倒序排列")
                    },
                )
            }
        }
        @Composable
        fun modeButton(modifier: Modifier, denseStyle: Boolean, centered: Boolean = false) {
            // 播放模式一键循环（顺序 → 随机 → 单曲循环）：横屏定宽hug靠右、竖屏占满剩余宽内容居中；语义合并朗读当前模式
            val modeLabel = playbackModeLabel(playbackMode)
            Row(
                modifier = modifier
                    .heightIn(min = 48.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "播放模式：$modeLabel，点击切换"
                        stateDescription = modeLabel
                    }
                    .clickable {
                        val next = when (playbackMode) {
                            cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL ->
                                cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE
                            cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE ->
                                cn.debubu.tingbili.core.media.PlaybackMode.REPEAT_ONE
                            else -> cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL
                        }
                        onPlaybackModeChange(next)
                        TingBiliMessageBus.show("已切换为：" + playbackModeLabel(next))
                    }
                    // 透明热区留白（点击区含此 padding）：视觉底色只包下方36/40dp，不撑满48dp（与顺序段同高）
                    .padding(vertical = if (denseStyle) 6.dp else 4.dp)
                    .clip(TingBiliShapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                        TingBiliShapes.medium,
                    )
                    .heightIn(min = if (denseStyle) 36.dp else 40.dp)
                    .padding(
                        horizontal = if (denseStyle) 8.dp else 12.dp,
                        vertical = if (denseStyle) 6.dp else 9.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
            ) {
                Icon(
                    imageVector = playbackModeIcon(playbackMode),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(if (denseStyle) 6.dp else 8.dp))
                Text(
                    text = playbackModeLabel(playbackMode),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // 标题簇：标题 + 纯数量文本（去胶囊）；语义合并朗读（含来源，横屏视觉隐藏来源时仍保留）
        @Composable
        fun titleCluster() {
            val src = sourceTitle?.takeIf { it.isNotBlank() }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription = buildString {
                        append("播放列表，共${queue.size}项")
                        if (src != null) append("，来自「$src」")
                    }
                },
            ) {
                Text(
                    text = "播放列表",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = queue.size.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        // 非fillHeight（竖屏弹层）：列表上限取调用方上限与按实测头高扣减的较小值（有界时，此处仍在约束作用域）
        val effectiveListMax = if (fillHeight || maxHeight == androidx.compose.ui.unit.Dp.Infinity) {
            listMaxHeight
        } else {
            minOf(listMaxHeight, (maxHeight - headerHeightDp - 8.dp).coerceIn(120.dp, 420.dp))
        }
        Column {
            Column(
                modifier = Modifier
                    .padding(horizontal = if (dense) 12.dp else 20.dp)
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                if (singleRowHeader) {
                    // 横屏单行头部（48dp）：标题+数量 — 弹性间隔 — 顺序分段 — 定宽模式按钮hug靠右
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        titleCluster()
                        Spacer(Modifier.weight(1f))
                        orderGroup(true)
                        Spacer(Modifier.width(8.dp))
                        modeButton(Modifier, true)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        titleCluster()
                        if (!dense) {
                            // 竖屏来源降级纯文本：占剩余宽单行省略，不挤压标题/数量
                            sourceTitle?.takeIf { it.isNotBlank() }?.let { src ->
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = "来自「$src」",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (dense) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            orderGroup(true)
                            modeButton(Modifier, true)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            orderGroup(false)
                            // 竖屏模式按钮占满剩余宽、内容居中（去「点击切换」尾字，无左侧空洞）
                            modeButton(Modifier.weight(1f), false, centered = true)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.lazy.LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().then(if (fillHeight) Modifier.weight(1f) else Modifier.heightIn(max = effectiveListMax)),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 64.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(items = queue, key = { _, track -> track.bvid + ":" + track.cid }) { idx, track ->
                    ChapterRow(
                        index = idx,
                        track = track,
                        selected = idx == currentIndex,
                        isPlaying = isPlaying,
                        hideMeta = hideRowMeta,
                        onClick = { onSelect(idx) },
                    )
                }
            }
        }
        // 悬浮定位按钮：当前项滚出屏幕时才显示，一键回到正在播放（空队列无当前项时不误显）
        if (!currentItemVisible && currentIndex in queue.indices) {
            TingBiliLocateCurrentButton(
                onClick = {
                    scope.launch {
                        if (currentIndex in queue.indices) {
                            listState.animateScrollToItem(currentIndex)
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 20.dp),
            )
        }
    }
}

/**
 * 正序/倒序小胶囊：选中态用分段容器色。
 * 视觉胶囊 36dp（dense 横屏）/40dp（竖屏，M3 分段规格），外层 48dp 热区居中——底色不再撑满热区（2026-12-27 瘦身）。
 */
@Composable
private fun OrderChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    dense: Boolean = false,
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(TingBiliShapes.small)
                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .heightIn(min = if (dense) 36.dp else 40.dp)
                .padding(
                    horizontal = if (dense) 8.dp else 10.dp,
                    vertical = if (dense) 4.dp else 6.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 播放列表行：骨架已下沉到统一行组件 [TingBiliTrackRow]，这里只组装章节队列的数据。
 */
@Composable
private fun ChapterRow(
    index: Int,
    track: cn.debubu.tingbili.core.data.model.Track,
    selected: Boolean,
    isPlaying: Boolean,
    /** 横屏紧凑行隐藏合集副标题（见 ChapterQueueContent 的 hideRowMeta） */
    hideMeta: Boolean = false,
    onClick: () -> Unit,
) {
    TingBiliTrackRow(
        slotText = (index + 1).toString(),
        title = track.title.ifBlank { track.bvid },
        selected = selected,
        isPlaying = isPlaying,
        metaLabel = if (hideMeta) null else trackMetaLabel(track.title, track.videoTitle, track.pageIndex),
        durationMs = track.durationMs,
        onClick = onClick,
    )
}

@Composable
internal fun SubtitleSheet(
    tracks: List<cn.debubu.tingbili.data.bilibili.dto.SubtitleTrack>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    TingBiliSheetContent(
        title = "切换字幕",
        subtitle = "点击字幕轨后立即切换。",
    ) {
        Column(modifier = Modifier.selectableGroup()) {
            tracks.forEachIndexed { index, track ->
                SettingRadioRow(
                    title = track.displayLabel,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

