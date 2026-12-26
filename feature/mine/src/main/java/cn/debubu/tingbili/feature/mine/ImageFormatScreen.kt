package cn.debubu.tingbili.feature.mine

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar

/** 三级页：B 站图片格式（其他设置 → 图片格式进入，唯一入口）。点选即生效。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageFormatScreen(
    onBack: () -> Unit,
    vm: GeneralSettingsViewModel = hiltViewModel(),
) {
    val current by vm.imageFormat.collectAsStateWithLifecycle()
    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "B 站图片格式",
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
            ImageFormatChooser(
                current = current,
                onSelect = { vm.setImageFormat(it) },
            )
            ImageFormatDetail(format = current)
            Text(
                "遇到图片无法显示时切换，切换后对后续请求生效，已缓存的不重下。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun ImageFormatChooser(
    current: ImageFormat,
    onSelect: (ImageFormat) -> Unit,
) {
    val s = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val specs = listOf(
        ImageFormatSpec(
            format = ImageFormat.AVIF,
            title = "AVIF",
            suffix = if (s) ".avif · 默认" else ".avif",
            tag = "体积最小",
            sizeLabel = "~80KB",
            skyTop = Color(0xFF14141E),
            skyBottom = Color(0xFF4A4A6E),
            ground = Color(0xFF0B0B13),
            sun = Color(0xFFFB7299),
        ),
        ImageFormatSpec(
            format = ImageFormat.WEBP,
            title = "WebP",
            suffix = if (s) ".webp · 均衡" else ".webp · 默认",
            tag = "均衡省流",
            sizeLabel = "~120KB",
            skyTop = Color(0xFF1E3A5F),
            skyBottom = Color(0xFF7FB2E5),
            ground = Color(0xFF1C2F4A),
            sun = Color(0xFFFFE08A),
        ),
        ImageFormatSpec(
            format = ImageFormat.JPEG,
            title = "JPEG",
            suffix = ".jpg · 兜底",
            tag = "兼容最广",
            sizeLabel = "~210KB",
            skyTop = Color(0xFF55555E),
            skyBottom = Color(0xFFCFCFD6),
            ground = Color(0xFF62626B),
            sun = Color(0xFFFFF3C4),
        ),
    )
    // 大字体（≥1.5x）三列会把标题/后缀/标签挤爆：自适应改两列换行，高度随内容自然撑开
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    if (largeFont) {
        Column(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageFormatCardFor(specs[0], current, onSelect, Modifier.weight(1f))
                ImageFormatCardFor(specs[1], current, onSelect, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageFormatCardFor(specs[2], current, onSelect, Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            specs.forEach { spec ->
                ImageFormatCardFor(spec, current, onSelect, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ImageFormatCardFor(
    spec: ImageFormatSpec,
    current: ImageFormat,
    onSelect: (ImageFormat) -> Unit,
    modifier: Modifier,
) {
    ImageFormatCard(
        title = spec.title,
        suffix = spec.suffix,
        tag = spec.tag,
        sizeLabel = spec.sizeLabel,
        skyTop = spec.skyTop,
        skyBottom = spec.skyBottom,
        ground = spec.ground,
        sun = spec.sun,
        isSelected = current == spec.format,
        onClick = { onSelect(spec.format) },
        modifier = modifier,
    )
}

private data class ImageFormatSpec(
    val format: ImageFormat,
    val title: String,
    val suffix: String,
    val tag: String,
    val sizeLabel: String,
    val skyTop: Color,
    val skyBottom: Color,
    val ground: Color,
    val sun: Color,
)

@Composable
private fun ImageFormatCard(
    title: String,
    suffix: String,
    tag: String,
    sizeLabel: String,
    skyTop: Color,
    skyBottom: Color,
    ground: Color,
    sun: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.5.dp, borderColor, RoundedCornerShape(20.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else Color.Transparent,
            )
            .selectable(
                selected = isSelected,
                role = androidx.compose.ui.semantics.Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .clip(RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Canvas(Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                drawRect(Brush.verticalGradient(listOf(skyTop, skyBottom)))
                drawCircle(sun, radius = h * 0.20f, center = Offset(w * 0.74f, h * 0.30f))
                drawPath(
                    Path().apply {
                        moveTo(0f, h)
                        lineTo(w * 0.30f, h * 0.42f)
                        lineTo(w * 0.60f, h)
                        close()
                    },
                    ground.copy(alpha = 0.72f),
                )
                drawPath(
                    Path().apply {
                        moveTo(w * 0.42f, h)
                        lineTo(w * 0.74f, h * 0.52f)
                        lineTo(w, h)
                        close()
                    },
                    ground,
                )
            }
            Text(
                sizeLabel,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.Black.copy(alpha = 0.38f))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            suffix,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            tag,
            style = MaterialTheme.typography.bodySmall,
            color = if (isSelected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun ImageFormatDetail(format: ImageFormat) {
    val text = when (format) {
        ImageFormat.AVIF -> "AOM 于 2019 年定稿，编码基于 AV1 视频的帧内编码。体积为三者最小，同样一张 B 站封面约为 JPEG 的三分之一。解码需要 AV1 解码能力：Android 12 起系统支持 AVIF；骁龙 8 Gen1/Gen2 起、天玑 1000/8000/9000 系、Exynos 2100 起、Tensor G2 起等 SoC 提供硬件解码，其余机型由 CPU 软解。"
        ImageFormat.WEBP -> "Google 于 2010 年发布，编码沿用 VP8/VP9 路线。体积居中，同样封面约为 JPEG 的一半。解码要求低，Android 4.2 起完整支持透明与无损，覆盖机型极广，在本 App 支持的 Android 10+ 上均可显示。压缩率介于 AVIF 与 JPEG 之间。"
        ImageFormat.JPEG -> "1992 年定稿的标准，采用 DCT 分块有损压缩，是 B 站最早使用的封面格式。体积为三者最大，同样封面约为 AVIF 的 2-3 倍。解码门槛为三者最低、兼容性最强，所有 Android 机型均可显示。"
    }
    val sizeFraction = when (format) {
        ImageFormat.AVIF -> 0.38f
        ImageFormat.WEBP -> 0.57f
        ImageFormat.JPEG -> 1f
    }
    val sizeLabel = when (format) {
        ImageFormat.AVIF -> "约 80KB（JPEG 的约 38%）"
        ImageFormat.WEBP -> "约 120KB（JPEG 的约 57%）"
        ImageFormat.JPEG -> "约 210KB（基准 100%）"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.5,
        )
        Text(
            sizeLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(sizeFraction)
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}
