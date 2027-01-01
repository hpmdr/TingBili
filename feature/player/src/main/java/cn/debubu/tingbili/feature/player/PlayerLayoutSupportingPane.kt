package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import kotlinx.coroutines.flow.StateFlow

/** 辅助面板收起态占宽（48dp 竖条，保持可展开；UI_DESIGN_SYSTEM §6.2 Supporting 可收起右栏）。 */
private val SIDE_PANE_COLLAPSED_WIDTH = 48.dp

/**
 * L 宽屏 Supporting pane 2.0：
 * 左主舞台（封面/章节/进度/播控/辅助栏）+ 1dp 分隔线 + 右辅助面板（Tab 歌词/章节/信息，可收起）。
 * 展开 62% / 38%；收起时右栏收为 48dp 展开条、左栏吃满剩余宽。
 * 安全区只在最外层统一消费一次（左右栏都避开 systemBars + cutout）。
 */
@Composable
internal fun PlayerSupportingPaneLayout(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    lyrUi: PlayerViewModel.LyricUiState,
    headerTitle: String,
    coverModel: Any?,
    progressFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    qualityLabel: String,
    isFavorite: Boolean,
    undoJump: JumpUndo?,
    paneMaxWidth: Dp,
    paneMaxHeight: Dp,
    actions: PlayerLayoutActions,
) {
    val collapsed = vm.sidePaneCollapsed
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .playerSafeInsetsPadding(),
    ) {
        val totalWidth = maxWidth
        // 收起态右栏固定 48dp + 1dp 分隔线，左栏吃满剩余宽；Expanded 走 62% / 38%。
        val collapsedLeftWidth = (totalWidth - SIDE_PANE_COLLAPSED_WIDTH - 1.dp).coerceAtLeast(0.dp)
        AdaptiveSplitLayout(
            split = true,
            modifier = Modifier.fillMaxSize(),
            leftPaneWidth = if (collapsed) collapsedLeftWidth else null,
            leftPaneFraction = 0.62f,
            leftPane = {
                PlayerMainPane(
                    vm = vm,
                    trackUi = trackUi,
                    lyrUi = lyrUi,
                    headerTitle = headerTitle,
                    coverModel = coverModel,
                    progressFlow = progressFlow,
                    qualityLabel = qualityLabel,
                    isFavorite = isFavorite,
                    undoJump = undoJump,
                    lyricFullscreen = false,
                    twoPane = true,
                    paneMaxWidth = paneMaxWidth,
                    paneMaxHeight = paneMaxHeight,
                    modifier = Modifier.fillMaxSize(),
                    applySafeInsets = false,
                    actions = actions,
                )
            },
            rightPane = {
                if (collapsed) {
                    PlayerSidePaneCollapsedStrip(
                        onExpand = { vm.sidePaneCollapsed = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // 右栏自身消费 IME（PlayerSidePane 内 playerSidePaneImePadding）：定时自定义弹键盘时
                    // 右栏停在键盘上方，输入框与「开始定时」可滚可达；左主窗格（含底部辅助栏）不消费 IME、
                    // 保持原尺寸不缩放（见 playerSafeInsetsPadding）。
                    PlayerSidePane(
                        vm = vm,
                        trackUi = trackUi,
                        lyrUi = lyrUi,
                        progressFlow = progressFlow,
                        undoJump = undoJump,
                        actions = actions,
                        compact = false,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            },
            singlePane = {},
        )
    }
}
