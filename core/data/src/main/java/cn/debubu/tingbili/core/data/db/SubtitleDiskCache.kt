package cn.debubu.tingbili.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * 字幕磁盘快照（SWR）：冷启动秒显旧字幕、新鲜则免网络。
 *
 * 背景：SubtitleCache 原来是纯内存 LRU，进程一死就清空，冷启动恢复播放必重新拉
 * 两跳网络（轨列表+正文）。和首页快照同一个毛病，同一个解法。
 *
 * - 主键 `bvid:cid`，一行存一集：轨列表 + 当时选中轨的正文。
 * - JSON 存不透明字符串：轨/行的数据类在 data:bilibili 层，core:data 不反向依赖，
 *   编解码由调用方（SubtitleCache）负责，这里只管存取。
 * - 只存成功非空（视频后补字幕靠 TTL 过期后重拉捡回来）。
 * - 有界 50 集（调用方存完即裁，单集几小时字幕也就几十 KB）。
 */
@Entity
data class SubtitleDiskEntity(
    @PrimaryKey val cacheKey: String,
    val tracksJson: String = "[]",
    val index: Int = 0,
    val linesJson: String = "[]",
    val label: String = "",
    val isAi: Boolean = false,
    /** 写入版本：TTL（7 天）只看它，命中不刷新，后补字幕靠过期重拉捡回（S2-1） */
    val fetchedAt: Long = 0L,
    /** LRU 位：每次命中刷新，裁剪只看它（S2-1；与 fetchedAt 解耦） */
    val lastAccess: Long = 0L,
)

@Dao
interface SubtitleDiskDao {
    @Query("SELECT * FROM SubtitleDiskEntity WHERE cacheKey = :key")
    suspend fun get(key: String): SubtitleDiskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(e: SubtitleDiskEntity)

    /** 按最近访问只留 [keep] 集，裁掉最久未访问的（S2-1：按 lastAccess，不是 fetchedAt） */
    @Query("DELETE FROM SubtitleDiskEntity WHERE cacheKey NOT IN (SELECT cacheKey FROM SubtitleDiskEntity ORDER BY lastAccess DESC LIMIT :keep)")
    suspend fun prune(keep: Int)

    /** 命中即刷新 LRU 位（不碰 fetchedAt，TTL 语义不变） */
    @Query("UPDATE SubtitleDiskEntity SET lastAccess = :now WHERE cacheKey = :key")
    suspend fun touch(key: String, now: Long)

    /** 存量 gating 用：凑够 55 才裁，避免 50/51 边界每次存都全表删 */
    @Query("SELECT COUNT(*) FROM SubtitleDiskEntity")
    suspend fun count(): Int

    /** 删掉整个 BV 的快照（刷新时强制重拉用，前缀 `bvid:`） */
    @Query("DELETE FROM SubtitleDiskEntity WHERE cacheKey LIKE :prefix || '%'")
    suspend fun deleteByPrefix(prefix: String)

    @Query("DELETE FROM SubtitleDiskEntity")
    suspend fun clear()

    /** 精确统计用：最多 50 行，调用方按 UTF-8 字节累加（SQLite LENGTH 按字符计，中文会偏小）。 */
    @Query("SELECT tracksJson, linesJson FROM SubtitleDiskEntity")
    suspend fun rowSizes(): List<SubtitleRowSize>
}

/** [SubtitleDiskDao.rowSizes] 的投影：只取计大小需要的两列。 */
data class SubtitleRowSize(
    val tracksJson: String = "",
    val linesJson: String = "",
)
