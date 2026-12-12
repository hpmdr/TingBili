package cn.debubu.tingbili.navigation

import androidx.navigation.NavHostController

/** 返回栈里是否已有播放页条目（getBackStackEntry 找不到抛异常，用作存在性探针）。 */
fun NavHostController.hasPlayerInBackStack(): Boolean = try {
    getBackStackEntry(PlayerRoute)
    true
} catch (_: Exception) {
    false
}

/**
 * 进播放页唯一入口：真单例，7 处调用收敛到这里。
 * - 栈里没有播放页：压栈。
 * - 已有：回到已有实例，不再压新实例。
 *   有播放页垫底的二级页上迷你条已隐藏，正常走不到分支二；
 *   唯一能走到的是详情页“播放”按钮（明确要去播放页）：弹回已有实例。
 */
fun NavHostController.navigateToPlayer() {
    if (!hasPlayerInBackStack()) {
        navigate(PlayerRoute) { launchSingleTop = true }
        return
    }
    popBackStack(PlayerRoute, inclusive = false)
}
