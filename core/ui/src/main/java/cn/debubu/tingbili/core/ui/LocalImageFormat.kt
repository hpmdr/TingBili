package cn.debubu.tingbili.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import cn.debubu.tingbili.core.data.model.ImageFormat

val LocalImageFormat = staticCompositionLocalOf { ImageFormat.default() }

/**
 * 图片格式按内容快照：同一内容展示期间切格式不重载（只对后续请求生效）。
 *
 * 背景：封面 URL 把格式拼进 key（...@480w_270h_1c.avif），切格式 = 全量换 key，
 * AsyncImage 会当新请求重下重绘。mini 条/播放页这种常驻展示用它把格式钉在
 * 内容 key（bvid:cid）上：切格式不动正在看的图切歌/切章/新条目才用新格式。
 * 列表页保持实时跟随（白图恢复 + 切完即见效就靠这次重载）。
 */
@Composable
fun rememberPinnedImageFormat(contentKey: Any?): ImageFormat {
    val current = LocalImageFormat.current
    return remember(contentKey) { current }
}
