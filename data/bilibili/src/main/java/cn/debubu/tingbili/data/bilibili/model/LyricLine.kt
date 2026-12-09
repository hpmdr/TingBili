package cn.debubu.tingbili.data.bilibili.model

import kotlinx.serialization.Serializable

/** 磁盘快照要整体 JSON 存（见 SubtitleCache），故可序列化 */
@Serializable
data class LyricLine(
    val timeMs: Long,
    val text: String,
    /** 行结束时间（字幕 DTO 的 to）；旧快照没有此字段时为 0，渲染侧按下一行起点兜底 */
    val endMs: Long = 0,
)
