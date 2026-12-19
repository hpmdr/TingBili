package cn.debubu.tingbili.core.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

const val BACKUP_FORMAT = "tingbili-backup"
const val BACKUP_FORMAT_VERSION = 1

/** 备份文件根节点：format/version 先校验，data 才是业务数据。 */
@Serializable
data class BackupPayload(
    val format: String = BACKUP_FORMAT,
    val formatVersion: Int = BACKUP_FORMAT_VERSION,
    val appVersion: String = "",
    val exportedAt: Long = 0L,
    /** 文件里是否真的带了登录账号（UI 预览/导入确认用）。 */
    val includesAuth: Boolean = false,
    val data: BackupData = BackupData(),
)

@Serializable
data class BackupData(
    val settings: SettingsBackup = SettingsBackup(),
    val folders: List<FolderBackup> = emptyList(),
    val tracks: List<TrackBackup> = emptyList(),
    val bvFavorites: List<BvFavoriteBackup> = emptyList(),
    val bvPages: List<BvPageBackup> = emptyList(),
    val history: List<HistoryBackup> = emptyList(),
    /** 缺省/null = 不含登录账号。 */
    val auth: AuthBackup? = null,
)

@Serializable
data class FolderBackup(
    val id: Long,
    val name: String,
    val isDefault: Boolean = false,
    val createdAt: Long = 0L,
    val sortOrder: Int = 0,
)

@Serializable
data class TrackBackup(
    val folderId: Long,
    val bvid: String,
    val cid: Long,
    val title: String,
    val author: String = "",
    val cover: String = "",
    val durationMs: Long = 0L,
    val videoTitle: String? = null,
    val pageIndex: Int? = null,
    val pageCount: Int = 1,
    val firstFrame: String? = null,
    val order: Int = 0,
)

@Serializable
data class BvFavoriteBackup(
    val bvid: String,
    val title: String,
    val author: String = "",
    val authorMid: Long? = null,
    val cover: String = "",
    val durationMs: Long = 0L,
    val pageCount: Int = 0,
    val addedAt: Long = 0L,
    val lastSyncedAt: Long? = null,
    /** 与收藏夹 sortOrder 共用的统一序号；旧备份缺省 0，导入后按时间破平局近似旧序 */
    val sortOrder: Int = 0,
)

@Serializable
data class BvPageBackup(
    val bvid: String,
    val cid: Long,
    val pageIndex: Int,
    val title: String,
    val durationMs: Long = 0L,
    val firstFrame: String? = null,
    val order: Int = 0,
)

@Serializable
data class HistoryBackup(
    val bvid: String,
    val cid: Long,
    val positionMs: Long,
    val updatedAt: Long = 0L,
    val listenDurationMs: Long = 0L,
    val sourceType: Int = 0,
    val sourceId: String = "",
    val sourceTitle: String? = null,
    /** 播放模式（0=顺序，1=随机，2=单曲循环）；旧备份无此字段时默认 0 */
    val playbackMode: Int = 0,
)

/**
 * 设置快照：字段全部可空，导入时只写非空项，兼容旧备份文件缺字段。
 * 搜索历史也走 DataStore，顺手放这里一起备份。
 */
@Serializable
data class SettingsBackup(
    val stepSec: Int? = null,
    val repeatMode: Int? = null,
    /** 列表播完后是否循环（新偏好；旧备份没有此字段时用 repeatMode==ALL 兜底） */
    val loopAfterListEnd: Boolean? = null,
    val randomPlayMode: Int? = null,
    val speed: Float? = null,
    val subtitleScale: Float? = null,
    /** 全屏歌词锚点位置（10~55，默认 33） */
    val fullscreenAnchorRatio: Int? = null,
    /** 全屏当前行最小缩放（80~100，默认 88） */
    val fullscreenScaleMin: Int? = null,
    /** 全屏歌词焦点半径（20~90，默认 40） */
    val fullscreenFocusRadius: Int? = null,
    /** 全屏当前行最大缩放（100~130，默认 114） */
    val fullscreenScaleMax: Int? = null,
    /** 字幕行间距（小卡与全屏共用，dp 0~12，默认 2） */
    val subtitleLineSpacing: Int? = null,
    /** 全屏行内软边扫光（默认开） */
    val karaokeSweep: Boolean? = null,
    val karaokeSweepOffsetMs: Int? = null,
    /** 扫光样式（CLASSIC/BRIGHT；旧备份缺字段=null，按默认经典处理） */
    val sweepStyle: String? = null,
    /** 全屏视口上下渐隐（默认开） */
    val edgeFade: Boolean? = null,
    /** 小卡行间连续渐变（默认开） */
    val miniGradient: Boolean? = null,
    /** 静态歌词无动画闪现（默认关） */
    val staticLyrics: Boolean? = null,
    /** 全屏显示歌词锚线（调试辅助，默认关） */
    val showAnchorLine: Boolean? = null,
    val audioHwDecode: Boolean? = null,
    val audioOffload: Boolean? = null,
    val audioQuality: Int? = null,
    val sleepFinishChapter: Boolean? = null,
    val sleepLastMinutes: Int? = null,
    val themeMode: String? = null,
    val customThemeColor: Int? = null,
    val darkMode: String? = null,
    val darkThemeStyle: String? = null,
    val imageFormat: String? = null,
    val coverDisplayMode: String? = null,
    val singlePartUsesBvCover: Boolean? = null,
    val showQueueNumber: Boolean? = null,
    /** 播放页常亮（默认关）：仅播放中且停留在播放页（含全屏歌词）时生效 */
    val keepScreenOnInPlayer: Boolean? = null,
    val homeKeywords: List<String>? = null,
    val cacheMaxMb: Int? = null,
    val autoCheckUpdate: Boolean? = null,
    val searchHistory: List<String>? = null,
)

/** 统计已填写的设置项：用序列化结果数非空字段，新增设置字段时无需再维护一份手写清单。 */
private val settingsCountJson = Json { encodeDefaults = false }

private fun SettingsBackup.nonNullFieldCount(): Int =
    settingsCountJson.encodeToJsonElement(SettingsBackup.serializer(), this).jsonObject.size

/** 设置项数量（不含单独展示的搜索历史）。 */
fun SettingsBackup.settingCount(): Int =
    nonNullFieldCount() - if (searchHistory != null) 1 else 0

/** 备份里是否带了任何设置或搜索历史。 */
fun SettingsBackup.hasAnyData(): Boolean = nonNullFieldCount() > 0

/** 登录账号快照（明文；SESSDATA 等同长期密码，导出前必须强提示）。 */
@Serializable
data class AuthBackup(
    val sessdata: String,
    val biliJct: String = "",
    val uid: Long = 0L,
    val userName: String = "",
    val face: String = "",
    val refreshToken: String = "",
    val extras: Map<String, String> = emptyMap(),
)

enum class ImportMode { MERGE, REPLACE }

data class ImportResult(
    val foldersAdded: Int = 0,
    val foldersMatched: Int = 0,
    val tracksAdded: Int = 0,
    val tracksSkipped: Int = 0,
    val bvFavorites: Int = 0,
    val historyAdded: Int = 0,
    val historyUpdated: Int = 0,
    val settingsRestored: Boolean = false,
    val authRestored: Boolean = false,
)

/** 导入前预览，不落库。 */
data class BackupPreview(
    val appVersion: String,
    val exportedAt: Long,
    val includesAuth: Boolean,
    val folderCount: Int,
    val trackCount: Int,
    val bvFavoriteCount: Int,
    val historyCount: Int,
    val searchHistoryCount: Int,
    val settingsCount: Int,
)
