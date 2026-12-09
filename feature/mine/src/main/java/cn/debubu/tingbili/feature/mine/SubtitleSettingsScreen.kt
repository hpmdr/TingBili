package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliStepSlider
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.subtitle.KaraokeSweep
import cn.debubu.tingbili.core.ui.subtitle.LyricFocusMath
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant

/** 字幕设置：置顶实时预览 + 字号 chips + 全屏焦点/扫光/渐隐 + 小卡渐变。所有改动即时落盘。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val subtitleScale by vm.subtitleScale.collectAsStateWithLifecycle()
    val radius by vm.fullscreenFocusRadius.collectAsStateWithLifecycle()
    val scaleMax by vm.fullscreenScaleMax.collectAsStateWithLifecycle()
    val sweep by vm.karaokeSweep.collectAsStateWithLifecycle()
    val edgeFade by vm.edgeFade.collectAsStateWithLifecycle()
    val miniGradient by vm.miniGradient.collectAsStateWithLifecycle()

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "字幕",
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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SubtitlePreviewCard(
                subtitleScale = subtitleScale,
                radius = radius,
                scaleMax = scaleMax,
                sweep = sweep,
                edgeFade = edgeFade,
                miniGradient = miniGradient,
            )

            SectionLabel("字号")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SUBTITLE_SCALE_OPTIONS.forEach { (value, label) ->
                    FilterChip(
                        selected = subtitleScale == value,
                        onClick = { vm.setSubtitleScale(value) },
                        label = { Text(label) },
                    )
                }
            }

            SectionLabel("全屏效果")
            SettingCard {
                SettingSlider(
                    title = "焦点半径",
                    valueText = "$radius%",
                    value = radius,
                    valueRange = 20..90,
                    step = 5,
                    onValueChange = { vm.setFullscreenFocusRadius(it) },
                )
                SettingSlider(
                    title = "放大程度",
                    valueText = "$scaleMax%",
                    value = scaleMax,
                    valueRange = 100..130,
                    step = 2,
                    onValueChange = { vm.setFullscreenScaleMax(it) },
                )
                SettingSwitch("行内扫光", "当前行随播放进度亮起，可关闭", sweep) { vm.setKaraokeSweep(it) }
                SettingSwitch("边缘渐隐", "上下行淡入淡出，可关闭", edgeFade) { vm.setEdgeFade(it) }
            }

            SectionLabel("小卡字幕")
            SettingCard {
                SettingSwitch("渐变过渡", "邻行颜色与字号连续过渡，可关闭", miniGradient) { vm.setMiniGradient(it) }
            }

            Text(
                text = "字号对全屏与小卡同时生效，并叠加系统字体大小。所有调整即时保存。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

private val SUBTITLE_SCALE_OPTIONS = listOf(
    0.85f to "小",
    1f to "标准",
    1.15f to "大",
    1.3f to "特大",
)

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) { content() }
}

@Composable
private fun SettingSlider(
    title: String,
    valueText: String,
    value: Int,
    valueRange: IntRange,
    step: Int,
    onValueChange: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(text = title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(text = valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    TingBiliStepSlider(value = value, onValueChange = onValueChange, valueRange = valueRange, step = step)
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** 置顶预览：三行样例按当前焦点参数实时渲染；扫光开关决定中行是否显示软边亮层。 */
@Composable
private fun SubtitlePreviewCard(
    subtitleScale: Float,
    radius: Int,
    scaleMax: Int,
    sweep: Boolean,
    edgeFade: Boolean,
    miniGradient: Boolean,
) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val bright = MaterialTheme.colorScheme.primary
    // 40% 对应上下各 2 行，半径按行单位换算，预览与实际焦点公式同源
    val radiusRows = radius / 20f
    val highlightStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = MaterialTheme.typography.titleMedium.fontSize * 1.25f * subtitleScale,
        lineHeight = MaterialTheme.typography.titleMedium.lineHeight * 1.25f * subtitleScale,
    )
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = MaterialTheme.typography.bodyMedium.fontSize * 1.1f * subtitleScale,
        lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.1f * subtitleScale,
    )
    val fade = if (edgeFade) Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.14f to Color.Black,
                    0.86f to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        } else Modifier

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(20.dp),
            )
            .padding(horizontal = 20.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "全屏预览", style = MaterialTheme.typography.labelSmall, color = bright)
        Spacer(Modifier.height(8.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = fade,
        ) {
            listOf("和喜欢的人一起去看海吧", "今晚的月色真美", "风也温柔，你也一样").forEachIndexed { idx, sample ->
                val e = LyricFocusMath.weight(kotlin.math.abs(idx - 1).toFloat(), radiusRows)
                val s = LyricFocusMath.lerpFloat(0.88f, scaleMax / 100f, e)
                val a = LyricFocusMath.lerpFloat(0.3f, 1f, e)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.graphicsLayer { scaleX = s; scaleY = s; alpha = a },
                ) {
                    Text(
                        text = sample,
                        style = if (idx == 1) highlightStyle else bodyStyle,
                        color = lerp(dim, bright, e),
                        textAlign = TextAlign.Center,
                    )
                    if (idx == 1 && sweep) {
                        KaraokeSweep(text = sample, style = highlightStyle, progress = { 0.62f })
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(text = "小卡预览", style = MaterialTheme.typography.labelSmall, color = bright)
        Spacer(Modifier.height(6.dp))
        listOf("上一行 · 夜色穿过窗沿", "上一行 · 落在旧唱片的纹路", "当前行 · 把音量调到刚好").forEachIndexed { idx, sample ->
            val e = if (miniGradient) {
                LyricFocusMath.weight(kotlin.math.abs(idx - 2).toFloat(), 2f)
            } else if (idx == 2) 1f else 0.12f
            val s = LyricFocusMath.lerpFloat(0.96f, 1.04f, e)
            Text(
                text = sample,
                style = bodyStyle,
                color = lerp(dim, bright, e),
                modifier = Modifier.graphicsLayer { scaleX = s; scaleY = s; alpha = LyricFocusMath.lerpFloat(0.45f, 1f, e) },
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(text = "字幕 · 中文（自动生成）", style = MaterialTheme.typography.labelSmall, color = dim)
    }
}