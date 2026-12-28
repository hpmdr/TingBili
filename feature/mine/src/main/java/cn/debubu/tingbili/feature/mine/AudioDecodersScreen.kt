package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.media.AudioDecoderInfo
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.TingBiliType

private const val DECODER_INTRO =
    "MediaCodec 实测的 audio/ 解码器，按硬解优先排序，仅供问题定位（厂商前缀只看不判）。"

private const val DECODER_LOADING = "正在读取本机解码器..."
private const val DECODER_EMPTY = "暂无数据，点下方重读。"
private const val DECODER_TRUNCATED = "仅显示前 200 项。"
private const val DECODER_LIMIT = 200

/** 解码器硬解/软解计数（与 AudioDecoderInfo.kindLabel 同口径；未知不计入任一类）。 */
internal data class DecoderKindCounts(
    val hardware: Int,
    val software: Int,
)

internal fun countDecoderKinds(decoders: List<AudioDecoderInfo>): DecoderKindCounts =
    DecoderKindCounts(
        hardware = decoders.count { it.hardwareAccelerated && !it.softwareOnly },
        software = decoders.count { it.softwareOnly },
    )

/**
 * 宽/窄共用同一 [androidx.compose.foundation.lazy.LazyListState] 时的锚点偏移（审查 P2-6）：
 * 已加载态宽分支列表第 0 项即首条解码器；窄分支列表先有 intro(0)+计数(1) 两项，
 * 首条解码器在 index=2。跨断点切换时以解码器序号锚定（旧 index − 旧偏移 → 新 index = 序号 + 新偏移），
 * 避免共用状态时锚点行漂移 2 行。
 *
 * loading/空态例外：窄分支此时只有 intro+loading/empty+「重新读取」，无计数项，
 * 偏移 2 不成立（index=2 是「重新读取」行，宽→窄误锚到底行）。[hasDecoders] 为 false
 * （调用点以 `!loading && decoders.isNotEmpty()` 传入）时偏移恒 0、锚点恒首行。
 */
internal fun decoderListOffset(wide: Boolean, hasDecoders: Boolean = true): Int =
    if (!hasDecoders || wide) 0 else 2

/** 由旧分支首可见 index 换算解码器序号（不到 0 时夹取）；无解码器时恒 0（锚首行）。 */
internal fun decoderAnchorIndex(
    firstVisibleIndex: Int,
    fromWide: Boolean,
    hasDecoders: Boolean = true,
): Int {
    if (!hasDecoders) return 0
    return (firstVisibleIndex - decoderListOffset(fromWide)).coerceAtLeast(0)
}

/** 由解码器序号换算新分支目标 index（超过列表长度由 LazyListState.scrollToItem 夹取）；无解码器时恒 0。 */
internal fun decoderTargetIndex(
    decoderIndex: Int,
    toWide: Boolean,
    hasDecoders: Boolean = true,
): Int {
    if (!hasDecoders) return 0
    return decoderIndex.coerceAtLeast(0) + decoderListOffset(toWide)
}

/** 二级页：本机音频解码器（MediaCodecList 实测，只展示 audio/ 解码器，供问题定位）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioDecodersScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: AudioDecodersViewModel = hiltViewModel()
) {
    val decoders by vm.decoders.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()

    val previewScrollState = rememberScrollState()
    SettingsSubpageScaffold(
        currentSection = SettingsSection.SETTINGS,
        pageTitle = "本机音频解码器",
        onBack = onBack,
        onOpenSection = onOpenSection,
        actions = {
            // 「重新读取」提到顶栏 action：35+ 项时无需滚到底，48dp 命中区
            IconButton(onClick = { vm.refresh() }) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "重新读取",
                )
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val wide = isWideSettingsContent(maxWidth, allowsSettingsTextSplit())
            // 宽窄共用 VM listState：跨断点时按解码器序号换算偏移，锚点行不漂移（P2-6）
            var lastWide by rememberSaveable { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(wide) {
                val prev = lastWide
                if (prev != null && prev != wide) {
                    // loading/空态无解码器行可锚：跳过偏移换算与滚动（锚点保持首行），
                    // 避免偏移 2 把宽分支锚点误落到窄分支 index=2 的「重新读取」行。
                    val hasDecoders = !loading && decoders.isNotEmpty()
                    val anchor = decoderAnchorIndex(
                        vm.listState.firstVisibleItemIndex,
                        fromWide = prev,
                        hasDecoders = hasDecoders,
                    )
                    val target = decoderTargetIndex(anchor, toWide = wide, hasDecoders = hasDecoders)
                    if (hasDecoders) vm.listState.scrollToItem(target)
                }
                lastWide = wide
            }
            if (wide) {
                // 宽内容（≥720dp）：左 280–320dp 摘要/操作面板粘性，右弹性 LazyColumn 行。
                val widths = resolvePreviewControlWidths(
                    containerWidth = maxWidth.coerceAtMost(SettingsWideContentMaxWidth),
                    previewFraction = DECODER_SUMMARY_FRACTION,
                    minPreviewWidth = DecoderSummaryMinWidth,
                    maxPreviewWidth = DecoderSummaryMaxWidth,
                )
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
                            .width(widths.previewWidth)
                            .fillMaxHeight()
                            .verticalScroll(previewScrollState)
                            .padding(bottom = MiniPlayerClearance),
                    ) {
                        DecoderSummaryPanel(
                            decoders = decoders,
                            loading = loading,
                            onRefresh = { vm.refresh() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    // 35+ 项滚动顺滑：右栏独立 LazyColumn，稳定 key，底部避让 mini 条
                    LazyColumn(
                        state = vm.listState,
                        modifier = Modifier
                            .width(widths.controlsWidth)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 16.dp + MiniPlayerClearance),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (!loading && decoders.isNotEmpty()) {
                            itemsIndexed(
                                items = decoders.take(DECODER_LIMIT),
                                key = { index, d -> "$index|${d.name}|${d.mimeType}" },
                            ) { _, d ->
                                DecoderRow(
                                    name = d.name,
                                    tag = d.kindLabel + " · " + d.vendorLabel,
                                    mime = d.mimeType,
                                )
                            }
                        }
                    }
                }
            } else {
                // 窄内容：保持原单列 LazyColumn 顺序与文案；主入口在顶栏，列表底部保留次按钮。
                LazyColumn(
                    state = vm.listState,
                    modifier = Modifier
                        .fillMaxHeight()
                        .centeredContentWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        top = 16.dp,
                        end = 16.dp,
                        bottom = 16.dp + MiniPlayerClearance,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "intro") {
                        Text(
                            text = DECODER_INTRO,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (loading) {
                        item(key = "loading") {
                            Text(
                                text = DECODER_LOADING,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else if (decoders.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = DECODER_EMPTY,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        item(key = "count") {
                            Text(
                                text = "共 ${decoders.size} 项（硬解优先排序）。",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        itemsIndexed(
                            items = decoders.take(DECODER_LIMIT),
                            key = { index, d -> "$index|${d.name}|${d.mimeType}" },
                        ) { _, d ->
                            DecoderRow(
                                name = d.name,
                                tag = d.kindLabel + " · " + d.vendorLabel,
                                mime = d.mimeType,
                            )
                        }
                        if (decoders.size > DECODER_LIMIT) {
                            item(key = "truncated") {
                                Text(
                                    text = DECODER_TRUNCATED,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item(key = "refresh") {
                        TextButton(onClick = { vm.refresh() }) { Text("重新读取") }
                    }
                }
            }
        }
    }
}

/** 宽内容左侧摘要面板：说明、计数、硬解/软解统计、主按钮「重新读取」、截断提示。 */
@Composable
private fun DecoderSummaryPanel(
    decoders: List<AudioDecoderInfo>,
    loading: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = TingBiliShapes.xLarge
    val stats = countDecoderKinds(decoders)
    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.55f), shape)
            .padding(TingBiliDimens.space4),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
    ) {
        Text(
            text = DECODER_INTRO,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        when {
            loading -> Text(
                text = DECODER_LOADING,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            decoders.isEmpty() -> Text(
                text = DECODER_EMPTY,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            else -> {
                Text(
                    text = "共 ${decoders.size} 项（硬解优先排序）。",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
                ) {
                    DecoderStatBlock(
                        label = "硬解",
                        count = stats.hardware,
                        tint = scheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    DecoderStatBlock(
                        label = "软解",
                        count = stats.software,
                        tint = scheme.secondary,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (decoders.size > DECODER_LIMIT) {
                    Text(
                        text = DECODER_TRUNCATED,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
        Button(
            onClick = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = TingBiliDimens.minTouchTarget),
        ) {
            Icon(
                imageVector = Icons.Filled.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(TingBiliDimens.space2))
            Text("重新读取")
        }
    }
}

@Composable
private fun DecoderStatBlock(
    label: String,
    count: Int,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(TingBiliShapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = TingBiliDimens.space3, vertical = TingBiliDimens.space2),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = count.toString(),
            style = TingBiliType.numericOf(MaterialTheme.typography.titleLarge),
            color = tint,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DecoderRow(name: String, tag: String, mime: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TingBiliDimens.minTouchTarget)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = mime,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(TingBiliDimens.space2))
        Text(
            text = tag,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 160.dp),
        )
    }
}
