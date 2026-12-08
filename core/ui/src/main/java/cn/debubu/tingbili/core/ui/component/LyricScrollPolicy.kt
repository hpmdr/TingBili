package cn.debubu.tingbili.core.ui.component

/** 歌词行推进时的滚动方式（设置项，默认 SMOOTH） */
enum class LyricScrollMode { SNAP, SMOOTH }

/** 滚动决策结果；NONE 表示不需要动列表 */
enum class LyricScrollCommand { NONE, SNAP, SMOOTH }

/**
 * 纯滚动决策：给定当前状态与上次已应用的位置，决定这一帧要不要滚、怎么滚。
 *
 * 没有 Compose 依赖、没有可变状态，方便在 JVM 单测里穷举：
 * - 导航（跳转/切轨/换曲/重试）靠 generation 变化表达，一律 SNAP，绝不飞越几十行；
 * - 用户拖动接管期间不跟随，恢复后由调用方重新触发；
 * - 仅切 mode 不会引发滚动（lastAppliedIndex 未变）。
 */
object LyricScrollPolicy {
    /**
     * 注：当前 Compose 的 animateScrollToItem 不接受 AnimationSpec（内部 spring，且长距离会拉长）。
     * 因此平滑只用于相邻行推进；导航类的大位移一律 SNAP，规避长距离动画的帧成本。
     */
    fun decide(
        currentIndex: Int,
        itemCount: Int,
        generation: Int,
        mode: LyricScrollMode,
        followSuspended: Boolean,
        lastAppliedIndex: Int,
        lastAppliedGeneration: Int,
    ): LyricScrollCommand = when {
        currentIndex !in 0 until itemCount -> LyricScrollCommand.NONE
        generation != lastAppliedGeneration -> LyricScrollCommand.SNAP
        followSuspended -> LyricScrollCommand.NONE
        lastAppliedIndex == currentIndex -> LyricScrollCommand.NONE
        mode == LyricScrollMode.SMOOTH -> LyricScrollCommand.SMOOTH
        else -> LyricScrollCommand.SNAP
    }
}