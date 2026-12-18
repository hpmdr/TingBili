package cn.debubu.tingbili.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.ui.LocalCoverDisplayMode
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.LocalSinglePartUsesBvCover

/**
 * 图片格式的作用域：只包有封面的页（首页/搜索/详情/歌单/历史/播放/mini 条/我的/B站收藏与历史）。
 *
 * 之前包在 MainActivity 整棵 NavHost 外，切一次格式 15 个 destination 全重组 +
 * 所有 AsyncImage 换 key 重载；现在只重组当前页。新加带封面的页记得补上，否则恒走未设置时的默认格式。
 */
@Composable
fun ImageFormatScope(
    viewModel: MainViewModel,
    content: @Composable () -> Unit,
) {
    val imageFormat by viewModel.imageFormat.collectAsStateWithLifecycle()
    val coverDisplayMode by viewModel.coverDisplayMode.collectAsStateWithLifecycle()
    val singlePartUsesBvCover by viewModel.singlePartUsesBvCover.collectAsStateWithLifecycle()
    val showQueueNumber by viewModel.showQueueNumber.collectAsStateWithLifecycle()
    CompositionLocalProvider(
        LocalImageFormat provides imageFormat,
        LocalCoverDisplayMode provides coverDisplayMode,
        LocalSinglePartUsesBvCover provides singlePartUsesBvCover,
        LocalShowQueueNumber provides showQueueNumber,
        content = content,
    )
}
