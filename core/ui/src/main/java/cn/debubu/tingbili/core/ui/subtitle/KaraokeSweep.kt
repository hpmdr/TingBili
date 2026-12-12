package cn.debubu.tingbili.core.ui.subtitle

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow

/**
 * 当前行的行内扫光：底层是未唱的暗字，上层是已唱的亮字随播放进度自左向右揭示。
 *
 * 对齐主流播放器做法（QQ/酷狗逐字变色、Apple Music 逐词 wipe、Spotify Spicy Lyrics）：
 * - 未唱 / 已唱用两套颜色直接区分（默认次级色 -> 主题色），扫过前后落差减半、与邻行连贯；
 * - 没有游标条、没有跟随光斑：位置只由颜色分界线与亮字微光表达；
 * - 多行时逐行裁剪：已唱完的行整行显示、正在唱的行裁到当前字、未唱的行完全隐藏，
 *   不会出现“两行左边同时被点亮”。进度按字符数在整句内匀速推进；
 * - 双层共用同一 text/style/maxLines/overflow/align/autoSize，布局逐像素一致。
 *
 * B 站字幕只有行级时间戳，做不出真逐字：进度是整行时长内的匀速 wipe，
 * 相当于“逐行模拟逐字”，不伪造字边界。
 *
 * [progress] 在 draw lambda 里读取，只有当前行会创建这一层，不触发重组；
 * 关掉开关时调用方不显示本组件。
 */
@Composable
fun KaraokeSweep(
    text: String,
    style: TextStyle,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    unsungColor: Color,
    sungColor: Color,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = 2,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    autoSize: TextAutoSize? = null,
) {
    // 底层排版结果：行数、每行字符区间与坐标都从这里取，双层同版式可共用。
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // 擦除渐变刷缓存：同行内单例即可（多行分支一次只擦正在唱的一行）。
    val eraseCache = remember { EraseBrushCache() }
    Box(modifier = modifier.fillMaxWidth()) {
        // 未唱：暗字打底，决定行高与省略/自适应位置。
        Text(
            text = text,
            style = style,
            color = unsungColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            softWrap = true,
            autoSize = autoSize,
            onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth(),
        )
        // 已唱：同版式再画一份，只保留扫过的部分。
        Text(
            text = text,
            // 辉光只加在亮字层：不改变布局，扫过的字是整行最亮的存在。
            style = style.copy(
                shadow = Shadow(
                    color = sungColor.copy(alpha = 0.35f),
                    offset = Offset.Zero,
                    blurRadius = LyricFocusMath.SWEEP_GLOW_BLUR_PX,
                ),
            ),
            color = sungColor,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            softWrap = true,
            autoSize = autoSize,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@drawWithContent
                    val p = progress().coerceIn(0f, 1f)
                    if (p <= 0f) {
                        // 一字未唱：亮字层全擦，只留底层暗字。
                        drawRect(color = Color.Transparent, blendMode = BlendMode.DstIn)
                        return@drawWithContent
                    }
                    if (p >= 1f) {
                        // 整句唱完：亮字全留。
                        return@drawWithContent
                    }
                    val lr = layout
                    if (lr == null || lr.lineCount <= 1 || text.isEmpty()) {
                        // 单行（或排版结果还没回来）：整宽一刀切，cut = p * w。
                        eraseAfter(eraseCache, cutX = w, fraction = p, left = 0f, right = w, bottom = h)
                        return@drawWithContent
                    }
                    // 多行：进度按字符数匀速推进，逐行分别裁剪。
                    val sungFloat = p * text.length
                    val sungUpTo = sungFloat.toInt().coerceIn(0, text.length)
                    for (line in 0 until lr.lineCount) {
                        val start = lr.getLineStart(line)
                        val end = lr.getLineEnd(line)
                        val top = lr.getLineTop(line)
                        val bottom = lr.getLineBottom(line)
                        val left = lr.getLineLeft(line)
                        val right = lr.getLineRight(line)
                        if (right <= left || bottom <= top) continue
                        when {
                            end <= sungUpTo -> Unit // 整行已唱完：全留。
                            start >= sungUpTo -> {
                                // 整行未唱：全擦。
                                drawRect(
                                    color = Color.Transparent,
                                    topLeft = Offset(left, top),
                                    size = Size(right - left, bottom - top),
                                    blendMode = BlendMode.DstIn,
                                )
                            }
                            else -> {
                                // 唱行切线字内连续插值：随帧匀速走，不钉字边界（换行也跟单行一样滑）。
                                val g = sungUpTo.coerceIn(start, (end - 1).coerceAtLeast(start))
                                val boxG = lr.getBoundingBox(g)
                                val frac = (sungFloat - sungUpTo).coerceIn(0f, 1f)
                                val cutX = (boxG.left + boxG.width * frac).coerceIn(left, right)
                                eraseAfter(eraseCache, cutX = cutX, fraction = 1f, left = left, right = right, top = top, bottom = bottom)
                            }
                        }
                    }
                },
        )
    }
}

/**
 * 扫光擦除渐变刷的单入口缓存：cut/edge/width 按 4px 量化组 key（羽化本是 8% 行宽，
 * 4px 误差不可见），命中直接复用，避免逐帧 new shader。几何仍用精确值，只量化刷子 stops。
 */
private class EraseBrushCache {
    private var key = Long.MIN_VALUE
    private var brush: Brush? = null

    fun get(width: Float, cut: Float, edge: Float, left: Float): Brush {
        // 各分量 4px 量化后打包：w 12bit | cut 12bit | edge 8bit | left 12bit。
        val k = ((((width / 4f).toInt().toLong() and 0xFFF) shl 32) or
            ((((cut / 4f).toInt().toLong() and 0xFFF) shl 20)) or
            ((((edge / 4f).toInt().toLong() and 0xFF) shl 12)) or
            (((left / 4f).toInt().toLong() and 0xFFF)))
        brush?.let { if (k == key) return it }
        val qw = (width / 4f).toInt() * 4f
        val qc = (cut / 4f).toInt() * 4f
        val qe = (edge / 4f).toInt() * 4f
        val ql = (left / 4f).toInt() * 4f
        return Brush.horizontalGradient(
            0f to Color.Black,
            ((qc - qe - ql) / qw).coerceIn(0f, 1f) to Color.Black,
            ((qc - ql) / qw).coerceIn(0f, 1f) to Color.Transparent,
            1f to Color.Transparent,
        ).also { key = k; brush = it }
    }
}

/** 在同一行内擦掉 [cutX, right] 区间，[cutX - edge, cutX] 留一条窄羽化。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.eraseAfter(
    cache: EraseBrushCache,
    cutX: Float,
    fraction: Float,
    left: Float,
    right: Float,
    top: Float = 0f,
    bottom: Float = size.height,
) {
    val width = right - left
    if (width <= 0f) return
    // 羽化约 8% 行宽；至少 2px 保底。
    val edge = (0.08f * width).coerceAtLeast(2f)
    val cut = (left + (cutX - left) * fraction).coerceIn(left, right)
    drawRect(
        brush = cache.get(width, cut, edge, left),
        topLeft = Offset(left, top),
        size = Size(width, bottom - top),
        blendMode = BlendMode.DstIn,
    )
}

