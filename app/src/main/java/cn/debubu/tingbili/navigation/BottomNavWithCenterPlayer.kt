package cn.debubu.tingbili.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import cn.debubu.tingbili.core.media.PlayerManager

/**
 * 悬浮 mini 条：盖在内容上，不占布局，列表从它后面滚过。
 * 显隐只做位移+淡出，内容内边距全程不动。
 * 进度 tick（500ms）只重组这个槽位，壳层与 NavHost 不再跟着抖；
 * 图片格式只包 mini 条：切格式不连带壳层重组。
 */
@Composable
fun MiniPlayerOverlay(
    navController: NavHostController,
    visibility: MiniPlayerVisibility,
    modifier: Modifier = Modifier,
    viewModel: MainViewModel = hiltViewModel(),
    onBarHeightPxChanged: (Int) -> Unit = {},
) {
    ImageFormatScope(viewModel) {
        MiniPlayerSlot(
            playerManager = viewModel.playerManager,
            navController = navController,
            visibility = visibility,
            modifier = modifier,
            floating = true,
            onBarHeightPxChanged = onBarHeightPxChanged,
        )
    }
}

/**
 * mini 条独立槽位：整 [PlaybackState] 订阅下沉到这里。
 * position 每 500ms 推一次，之前订阅在底栏顶层，4 个 Tab 图标每秒重测；
 * 现在 tick 只重组这一个槽位。
 */
@Composable
private fun MiniPlayerSlot(
    playerManager: PlayerManager,
    navController: NavHostController,
    visibility: MiniPlayerVisibility,
    modifier: Modifier = Modifier,
    floating: Boolean = false,
    onBarHeightPxChanged: (Int) -> Unit = {},
) {
    val state by playerManager.state.collectAsStateWithLifecycle()
    val track = state.currentTrack
    val trackKey = track?.let { "${it.bvid}:${it.cid}" }
    LaunchedEffect(trackKey) { visibility.onTrackChanged() }
    if (track == null || trackKey == null) return
    MiniPlayerBar(
        track = track,
        queueIndex = state.currentIndex,
        isPlaying = state.isPlaying,
        isLoading = state.isLoading,
        onToggle = { playerManager.toggle() },
        onOpen = {
            visibility.reveal()
            navController.navigateToPlayer()
        },
        positionMs = state.positionMs,
        durationMs = state.durationMs,
        // 悬浮覆盖：有无只看曲目（无关闭入口），滚动显隐只走位移，内容内边距全程不动
        scrollVisible = visibility.scrollVisible,
        floating = floating,
        // 手机悬浮：底部直角贴紧底栏连成一体
        bottomFlush = true,
        modifier = modifier,
        onBarHeightPxChanged = onBarHeightPxChanged,
    )
}
