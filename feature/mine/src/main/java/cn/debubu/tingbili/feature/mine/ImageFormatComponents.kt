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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.ui.theme.FormatIllustrationColors
import cn.debubu.tingbili.core.ui.theme.FormatIllustrationPalette
import cn.debubu.tingbili.core.ui.theme.FormatIllustrationTokens
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

/** 格式展示规格（名称/后缀/标签/体积/插画色板）；插画色板来自白名单 Token，仅装饰。 */
internal data class ImageFormatSpec(
    val format: ImageFormat,
    val title: String,
    val suffix: String,
    val tag: String,
    val sizeLabel: String,
    val palette: FormatIllustrationPalette,
)

/** 三档规格与文案保持既有口径（仅随系统版本调整默认/均衡后缀）。 */
internal fun imageFormatSpecs(): List<ImageFormatSpec> {
    val s = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return listOf(
        ImageFormatSpec(
            format = ImageFormat.AVIF,
            title = "AVIF",
            suffix = if (s) ".avif · 默认" else ".avif",
            tag = "体积最小",
            sizeLabel = "~80KB",
            palette = FormatIllustrationTokens.avif,
        ),
        ImageFormatSpec(
            format = ImageFormat.WEBP,
            title = "WebP",
            suffix = if (s) ".webp · 均衡" else ".webp · 默认",
            tag = "均衡省流",
            sizeLabel = "~120KB",
            palette = FormatIllustrationTokens.webp,
        ),
        ImageFormatSpec(
            format = ImageFormat.JPEG,
            title = "JPEG",
            suffix = ".jpg · 兜底",
            tag = "兼容最广",
            sizeLabel = "~210KB",
            palette = FormatIllustrationTokens.jpeg,
        ),
    )
}

/**
 * 场景插画（Canvas + 体积角标）：配色固定取自 FormatIllustrationTokens 明暗两套，不随动态取色；
 * 角标遮罩/文字也集中在 Token 中，页面不再出现硬编码白/黑。
 */
@Composable
internal fun ImageFormatIllustration(
    colors: FormatIllustrationColors,
    sizeLabel: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.clip(TingBiliShapes.medium),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            drawRect(Brush.verticalGradient(listOf(colors.skyTop, colors.skyBottom)))
            drawCircle(colors.sun, radius = h * 0.20f, center = Offset(w * 0.74f, h * 0.30f))
            drawPath(
                Path().apply {
                    moveTo(0f, h)
                    lineTo(w * 0.30f, h * 0.42f)
                    lineTo(w * 0.60f, h)
                    close()
                },
                colors.ground.copy(alpha = 0.72f),
            )
            drawPath(
                Path().apply {
                    moveTo(w * 0.42f, h)
                    lineTo(w * 0.74f, h * 0.52f)
                    lineTo(w, h)
                    close()
                },
                colors.ground,
            )
        }
        Text(
            text = sizeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = FormatIllustrationTokens.badgeText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(bottom = TingBiliDimens.space2)
                .clip(TingBiliShapes.full)
                .background(FormatIllustrationTokens.badgeScrim)
                .padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

/** 标签胶囊：labelSmall，选中走主题 primary/primaryContainer，未选 surfaceContainerHigh。 */
@Composable
internal fun ImageFormatTag(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Medium,
        color = if (selected) scheme.primary else scheme.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = modifier
            .clip(TingBiliShapes.full)
            .background(
                if (selected) scheme.primaryContainer.copy(alpha = 0.5f)
                else scheme.surfaceContainerHigh,
            )
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** 窄内容卡片（1x 三列 / 2x 2+1）：16dp 圆角、选中 2dp primary 边，插画随明暗切两套 Token。 */
@Composable
internal fun ImageFormatCard(
    spec: ImageFormatSpec,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = TingBiliShapes.large
    val dark = LocalDarkTheme.current
    Column(
        modifier = modifier
            .clip(shape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant,
                shape = shape,
            )
            .background(
                if (selected) scheme.primaryContainer.copy(alpha = 0.35f)
                else Color.Transparent,
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ImageFormatIllustration(
            colors = spec.palette.colors(dark),
            sizeLabel = spec.sizeLabel,
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = spec.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Text(
            text = spec.suffix,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        ImageFormatTag(text = spec.tag, selected = selected)
    }
}

/** 宽内容左列大预览卡（§3 页 10 / §10.10）：放大插画 + 标题/后缀/体积/标签。 */
@Composable
internal fun ImageFormatPreviewCard(
    spec: ImageFormatSpec,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = TingBiliShapes.xLarge
    val dark = LocalDarkTheme.current
    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.55f), shape)
            .padding(TingBiliDimens.space4),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
    ) {
        ImageFormatIllustration(
            colors = spec.palette.colors(dark),
            sizeLabel = spec.sizeLabel,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = spec.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            ImageFormatTag(text = spec.tag, selected = true)
        }
        Text(
            text = spec.suffix,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = spec.sizeLabel,
            style = MaterialTheme.typography.titleMedium,
            color = scheme.primary,
        )
    }
}

/** 宽内容右列纵向单选卡（名称/后缀/标签/体积/单选指示），点选即写设置并联动左预览。 */
@Composable
internal fun ImageFormatOptionCard(
    spec: ImageFormatSpec,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = TingBiliShapes.large
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) scheme.primaryContainer.copy(alpha = 0.35f)
                else scheme.surfaceContainerLow,
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.55f),
                shape = shape,
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = 72.dp)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(TingBiliDimens.space1))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(TingBiliDimens.space2))
                ImageFormatTag(text = spec.tag, selected = selected)
            }
            Text(
                text = spec.suffix,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = spec.sizeLabel,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            )
        }
    }
}

/** 选中格式详情：说明长文（bodyMedium，行高走默认字阶）+ 相对体积条。 */
@Composable
internal fun ImageFormatDetail(
    format: ImageFormat,
    modifier: Modifier = Modifier,
) {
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
    val shape = TingBiliShapes.xLarge
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(TingBiliDimens.space4),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = sizeLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(TingBiliShapes.full)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(sizeFraction)
                    .height(6.dp)
                    .clip(TingBiliShapes.full)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/** 底部提示（窄内容与宽内容右列底部共用，文案保持原样）。 */
@Composable
internal fun ImageFormatHint(modifier: Modifier = Modifier) {
    Text(
        text = "遇到图片无法显示时切换，切换后对后续请求生效，已缓存的不重下。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 8.dp),
    )
}
