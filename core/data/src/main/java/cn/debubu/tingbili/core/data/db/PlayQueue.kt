package cn.debubu.tingbili.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import cn.debubu.tingbili.core.data.model.Track
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * 播放队列快照（单行 id=0）：队列 + 在播下标 + 合集名，一次 Upsert 原子落盘。
 *
 * 之前住 DataStore（last_queue_json/last_index/last_source_title 三个键分三次写，
 * 进程在中间被杀即出现“队列新、下标旧”的错位）。进度（positionMs 高频 10s 写）
 * 仍放 DataStore，见 PreferencesRepository.lastPositionMs。
 * tracksJson 复用 core:data.model.Track 的 kotlinx 序列化。
 * 洗牌顺序（SHUFFLE 模式）由 App 自己持有记在这里，Exo 只按顺序放：
 * MediaController 拿不到也塞不回 Exo 内部牌序，恢复必须靠这套顺序接着走。
 */
@Entity
data class PlayQueueSnapshotEntity(
    @PrimaryKey val id: Int = 0,
    val tracksJson: String = "[]",
    val currentIndex: Int = -1,
    val sourceTitle: String? = null,
    /**
     * 队列来源的本地收藏夹 id（非空 = 该队列跟随收藏夹内容变化）。
     * 搜索/历史/BV 分 P 等其它来源为 null。
     */
    val sourceFolderId: Long? = null,
    /** 当前播放列表的顺序（0=正序，1=倒序）；只属于这条队列 */
    val playOrder: Int = 0,
    /** 当前播放模式（0=顺序，1=随机，2=单曲循环）；只属于这条队列 */
    val playbackMode: Int = 0,
    /** 当前播放列表的随机开关（由 playbackMode 推导，保留供洗牌序逻辑读取） */
    val shuffleEnabled: Boolean = false,
    /** 洗牌顺序：queue 下标排列，当前项为第一位；空 = 未洗牌/纯随机 */
    val shuffleOrderJson: String = "[]",
    val updatedAt: Long = 0L,
)

@Dao
interface PlayQueueDao {
    @Query("SELECT * FROM PlayQueueSnapshotEntity WHERE id = 0")
    suspend fun get(): PlayQueueSnapshotEntity?

    @Upsert
    suspend fun save(snapshot: PlayQueueSnapshotEntity)

    @Query("DELETE FROM PlayQueueSnapshotEntity")
    suspend fun clear()
}

/** 队列 JSON 编解码（与旧 DataStore 快照同格式，损坏返回空列表静默忽略） */
object PlayQueueJson {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(tracks: List<Track>): String =
        Json.encodeToString(ListSerializer(Track.serializer()), tracks)

    fun decode(raw: String): List<Track> = try {
        Json.decodeFromString(ListSerializer(Track.serializer()), raw)
    } catch (_: Exception) {
        emptyList()
    }

    /** 洗牌顺序编解码：queue 下标排列；损坏返回空列表（调用方视为未洗牌自愈）。 */
    fun encodeOrder(order: List<Int>): String =
        Json.encodeToString(ListSerializer(Int.serializer()), order)

    fun decodeOrder(raw: String): List<Int> = try {
        Json.decodeFromString(ListSerializer(Int.serializer()), raw)
    } catch (_: Exception) {
        emptyList()
    }
}
