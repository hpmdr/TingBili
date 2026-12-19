package cn.debubu.tingbili.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoriteFolderEntity::class,
        FavoriteTrackEntity::class,
        BvFavoriteEntity::class,
        BvFavoritePageEntity::class,
        HistoryEntity::class,
        HomeSnapshotEntity::class,
        SubtitleDiskEntity::class,
        PlayUrlCacheEntity::class,
        AudioQualityRecordEntity::class,
        PlayQueueSnapshotEntity::class,
    ],
    // v16：HistoryEntity 补 bvid/updatedAt 索引、FavoriteTrackEntity 补 (bvid,cid) 索引（REVIEW_REPORT E-07）。
    // v17：PlayUrlCacheEntity 补 bandwidthBps 列（Hi-Res FLAC 容器无码率，播放信息页兜底用）。
    // v18：PlayUrlCacheEntity 补 audioCode 列（底部音质标签显示实际生效档）。
    //      简单加列，写手写迁移避免破坏性升级清掉收藏/历史。
    // v19：PlayQueueSnapshotEntity 补 shuffleOrderJson 列（洗牌顺序 App 自持，杀进程恢复接着走）。
    // v20：收藏的分 P 补 firstFrame/pageCount 列（首帧封面只影响播放展示，原 BV 封面保持不变）。
    // v21：新增 AudioQualityRecordEntity（实际音频档的长期记录，与 90 分钟即过期的直链缓存分开）。
    // v22：AudioQualityRecordEntity 补 availableCodes 列（存「这一集有哪几档」，
    //      缓存键才能离线算出来，不必先联网解析）。老行的列表为空，下次播放自然补齐。
    // v24：SubtitleDiskEntity 补 lastAccess 列（命中刷新 LRU；TTL 仍只看 fetchedAt，S2-1）。
    //      破坏性升级（单人测试期口径）：升级即清库，无手写 Migration。
    // v25：HistoryEntity 补 playbackMode 列（播放模式按播单记：顺序/随机/单曲循环）。
    //      纯加列，旧行默认 0=顺序，手写 Migration 保数据。
    // v26：BvFavoriteEntity 补 sortOrder 列，与收藏夹共用统一序号（收藏页混排手动序）。
    //      迁移内按旧「时间倒序混排」回填两表 rank，升级后视觉顺序不变。
    version = 26,
    exportSchema = false,
)
abstract class TingBiliDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun historyDao(): HistoryDao
    abstract fun homeSnapshotDao(): HomeSnapshotDao
    abstract fun subtitleDiskDao(): SubtitleDiskDao
    abstract fun playUrlCacheDao(): PlayUrlCacheDao
    abstract fun audioQualityRecordDao(): AudioQualityRecordDao
    abstract fun playQueueDao(): PlayQueueDao
}
