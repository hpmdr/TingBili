package cn.debubu.tingbili.feature.player

import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.model.episodeLabel
import cn.debubu.tingbili.core.data.model.queueLabel

/**
 * 播放页顶栏标题 = 当前播放列表的名字。播放列表只有两种：BV 与手动收藏夹。
 *
 * - 收藏夹队列（[sourceFolderId] 非空）：列表名是夹名（[sourceTitle]），夹里各集分属不同 BV 时
 *   单集的 BV 名各说各话还会逐集跳变，必须用稳定的夹名；夹名为空才退回 BV 名。
 * - BV 队列（sourceFolderId 为空）：优先 BV 合集名（[Track.videoTitle]），退化分 P 名。
 *   章节列表「来自「播放历史」」只是续播来源说明，不是列表名，故历史续播 BV 仍显示 BV 名。
 *
 * 分 P 名常是 UP 主随手起的（如 “M　1-30”），只有合集名能回答“在听哪本书/哪个合集”；
 * 搜索进来的单集没有分 P 名差异，退化结果即视频标题。
 */
internal fun playerHeaderTitle(
    track: Track?,
    sourceTitle: String? = null,
    sourceFolderId: Long? = null,
): String {
    if (sourceFolderId != null) {
        sourceTitle?.takeIf { it.isNotBlank() }?.let { return it }
    }
    return track?.videoTitle?.takeIf { it.isNotBlank() }
        ?: track?.title?.takeIf { it.isNotBlank() }
        ?: "未播放"
}

/**
 * 封面下方章节行：`03 · 章节名`（队列序号 + 分 P 名），与通知栏/迷你条统一口径。
 *
 * 混播收藏夹里各条分属不同 BV，`P{n}` 各说各话；队列序号才是统一口径。
 * `queueIndex` 为 0-based 的当前下标；无效（<0）时退化到分 P 标题。
 * [showNumber] 来自播放设置「显示序号」，关闭时只给 P 名（迷你条/通知栏传同一开关保持口径）。
 */
internal fun playerChapterLabel(track: Track?, queueIndex: Int = -1, showNumber: Boolean = true): String {
    if (track == null || track.title.isBlank()) return "未播放"
    if (queueIndex >= 0) return track.queueLabel(queueIndex, showNumber)
    return track.episodeLabel()
}
