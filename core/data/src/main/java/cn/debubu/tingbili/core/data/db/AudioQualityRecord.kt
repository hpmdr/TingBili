package cn.debubu.tingbili.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * 「这一集实际用的音频档」的长期记录（key="$bvid:$cid"）。
 *
 * 与 [PlayUrlCacheEntity] 的分工：
 * - 直链缓存是**易失**的（TTL 90 分钟 + 超量淘汰），它记的 `audioCode` 只在直链还有效时可信；
 * - 本表**不过期**，只按条数淘汰。档位是内容属性，不会因为直链过期而改变。
 *
 * 为什么必须单独存在：播放命中音频字节缓存（SimpleCache）时不会走直链解析，
 * `ResolvingDataSource` 不执行，档位这个事实就没有任何人写入。此时若标签回落偏好值，
 * 就会出现「偏好 Hi-Res、实际在放杜比、界面写 Hi-Res」的撒谎
 * （2026-11 实测：BV1kX4y197P4 直链是 -1-30250.m4s，标签显示 Hi-Res）。
 */
@Entity
data class AudioQualityRecordEntity(
    @PrimaryKey val key: String,
    /** 实际选中档的 code（30216..30255，0=未知）；0 不写库，避免污染 */
    val audioCode: Int,
    /** 该档的标称码率（bps，0=未知）；播放信息页码率兜底用 */
    val bandwidthBps: Int = 0,
    val updatedAt: Long = 0L,
) {
    companion object {
        /** 只按条数淘汰：队列+历史量级远小于它，长期运行也不会无限增长 */
        const val MAX_ENTRIES = 500
    }
}

@Dao
interface AudioQualityRecordDao {
    @Query("SELECT * FROM AudioQualityRecordEntity WHERE `key` = :key")
    suspend fun get(key: String): AudioQualityRecordEntity?

    /** 启动时整表预热进内存：组装播放项要同步拿到真实档位拼缓存键，不能等查询 */
    @Query("SELECT * FROM AudioQualityRecordEntity")
    suspend fun getAll(): List<AudioQualityRecordEntity>

    @Upsert
    suspend fun putAll(rows: List<AudioQualityRecordEntity>)

    /** 超上限只留最新的 keep 条（按 updatedAt） */
    @Query("DELETE FROM AudioQualityRecordEntity WHERE `key` NOT IN (SELECT `key` FROM AudioQualityRecordEntity ORDER BY updatedAt DESC LIMIT :keep)")
    suspend fun pruneOverflow(keep: Int)

    @Query("DELETE FROM AudioQualityRecordEntity")
    suspend fun clear()
}
