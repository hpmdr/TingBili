package cn.debubu.tingbili.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 迷你条基准避让高度（1x 字体、旧行为）；壳层会按实际条高与 fontScale 动态放大。
 */
val BaseMiniPlayerClearance = 76.dp

/**
 * 壳层下发的悬浮 mini 播放条避让高度（由实际条高 / 字体比例动态计算）。
 * 没有壳层包裹（预览、单测）时回退到 [BaseMiniPlayerClearance]，与旧行为一致。
 */
val LocalMiniPlayerClearance = compositionLocalOf { BaseMiniPlayerClearance }

/**
 * 悬浮 mini 播放条占用的内容高度。
 * 二级页/列表页在底部内边距上叠这个值，避免最后一项被 mini 盖住；
 * 2x 字体下 mini 条会变高，具体数值由壳层按真实测量高度下发。
 *
 * 横屏宽屏（轨形态）贴边坨无布局预留：壳层在轨形态下发 0（见 MainTabsScaffold），
 * 设置三区壳容器 padding 因此自动归零；竖屏底栏形态口径不变。
 */
val MiniPlayerClearance: Dp
    @Composable
    @ReadOnlyComposable
    get() = LocalMiniPlayerClearance.current
