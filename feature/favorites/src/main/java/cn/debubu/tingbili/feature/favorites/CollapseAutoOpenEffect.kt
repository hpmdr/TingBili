package cn.debubu.tingbili.feature.favorites

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.component.findActivity

/**
 * 跨断点 L/H→S 自动进入详情的一次性触发胶囊（收藏 Tab 与 B 站收藏页共用）：
 * - [split] 当前是否双栏，[active] 页面是否处于前台可见容器（pager 当前页/路由页面）；
 * - [onCollapsed] 只在“曾在活跃+RESUMED 见过双栏”后首次于活跃+RESUMED 见到单栏时调用一次；
 *   目标是否有效（已加载/非排序/有效选中）由调用方在回调内解析，无效也消费掉本帧边沿；
 * - 未 RESUMED 期间保留 pending 不消费（重建/回前台/分屏 resize 不丢正常触发）；
 * - 页面被上层全屏路由覆盖（入口生命周期离开 RESUMED 且宿主 Activity 仍 RESUMED）时清 pending，
 *   覆盖期间旋转 L→S 后返回不补推；宿主自身暂停（后台/配置重建）不清，pending 由 rememberSaveable 跨重建恢复。
 */
@Composable
internal fun CollapseAutoOpenEffect(
    split: Boolean,
    active: Boolean,
    onCollapsed: () -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val resumed = lifecycleState == Lifecycle.State.RESUMED
    var pending by rememberSaveable { mutableStateOf(false) }
    val latestOnCollapsed by rememberUpdatedState(onCollapsed)
    val context = LocalContext.current
    val activity = remember(context) { findActivity(context) }

    DisposableEffect(lifecycleOwner, activity) {
        val hostLifecycle = (activity as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                val hostResumed = hostLifecycle?.currentState
                    ?.isAtLeast(Lifecycle.State.RESUMED) == true
                val changingConfigurations = activity?.isChangingConfigurations == true
                if (hostResumed && !changingConfigurations) pending = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(split, active, resumed) {
        val transition = advanceCollapseAutoOpen(
            pending = pending,
            split = split,
            active = active,
            resumed = resumed,
        )
        pending = transition.pending
        if (transition.shouldTrigger) latestOnCollapsed()
    }
}
