package cn.debubu.tingbili.core.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

/**
 * 一集（`bvid:cid`）的音频档位档案：**服务端实际给了哪几档** + 上次选中哪一档。
 *
 * 为什么需要它（2026-11 实测教训）：播放命中音频字节缓存（SimpleCache）时不会走直链解析，
 * `ResolvingDataSource` 不执行，「这一集有哪些档」这个事实就没有任何来源。此时若拿偏好值
 * 冒充实际档，会出现「偏好 Hi-Res、实际在放杜比、界面却写 Hi-Res」
 * （BV1kX4y197P4 直链是 -1-30250.m4s，标签写 Hi-Res）。
 *
 * 存的是**档位集合**而不是单一结果，这样缓存键可以完全离线算出来：
 * `pickAudio(availableCodes, 偏好)` → 实际档 Q → 键 `bvid:cid:Q`。零网络请求。
 *
 * ## 陈旧性（已与用户确认的取舍）
 * 列表可能过期（会员到期 / 登出 / 风控降级后服务端给的档变少）。按约定**不做主动清缓存**：
 * 读到旧档字节就照放，标签如实显示那份字节的档——「标签 == 正在解码的字节」始终成立，
 * 只是可能不是「此刻本可拿到的最高档」。下次解析到新列表时顺手更新，之后自然变准。
 */
@Entity
data class AudioQualityRecordEntity(
    @PrimaryKey val key: String,
    /** 上次实际选中档的 code（30216..30255，0=未知） */
    val audioCode: Int,
    /** 该档的标称码率（bps，0=未知）；播放信息页码率兜底用 */
    val bandwidthBps: Int = 0,
    /** 服务端提供的全部可用档位 code（逗号分隔，如 "30251,30250,30280"）；空=尚未解析过 */
    val availableCodes: String = "",
    val updatedAt: Long = 0L,
) {
    /** 可用档位列出（去空去重，转 Int） */
    fun availableCodeList(): List<Int> =
        availableCodes.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it > 0 }

    companion object {
        /** 只按条数淘汰：队列+历史量级远小于它，长期运行也不会无限增长 */
        const val MAX_ENTRIES = 500

        fun encodeAvailable(codes: Collection<Int>): String =
            codes.filter { it > 0 }.distinct().joinToString(",")
    }
}

@Dao
interface AudioQualityRecordDao {
    @Query("SELECT * FROM AudioQualityRecordEntity WHERE `key` = :key")
    suspend fun get(key: String): AudioQualityRecordEntity?

    /** 启动时整表预热进内存：组装播放项要同步算出真实档位拼缓存键，不能等查询 */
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
