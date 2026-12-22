package cn.debubu.tingbili.core.data.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import cn.debubu.tingbili.core.data.db.FavoriteDao
import cn.debubu.tingbili.core.data.db.HistoryDao
import cn.debubu.tingbili.core.data.db.HomeSnapshotDao
import cn.debubu.tingbili.core.data.db.AudioQualityRecordDao
import cn.debubu.tingbili.core.data.db.PlayUrlCacheDao
import cn.debubu.tingbili.core.data.db.PlayQueueDao
import cn.debubu.tingbili.core.data.db.SubtitleDiskDao
import cn.debubu.tingbili.core.data.db.TingBiliDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Room 归 core:data 所有。
 *
 * 收藏系统这次是明确的“全库清空”升级：旧版（v11 及以前）不提供 Migration，
 * provideDatabase 以 fallbackToDestructiveMigrationFrom(1..11) 有界放行：仅从 DB≤11 升级时
 * drop 所有表并重建当前 schema（该存量按原设计本就清库）。
 * v12→v13 只给播放队列快照补 `sourceFolderId`（队列跟随收藏夹），手写 Migration 保数据。
 *
 * 删库 fallback 仅 debuggable 包可用全量放行（provideDatabase 内门控）：v12 起所有公开版本跳跃
 * 都有手写 Migration（含补齐的 15→16）；release 缺 ≥12 的 Migration 当场崩，不静默清库。
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /** v13：播放队列记住来源收藏夹，冷启动恢复后仍能跟随夹内增删/排序。 */
    internal val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE PlayQueueSnapshotEntity ADD COLUMN sourceFolderId INTEGER")
        }
    }

    /** v14：播放列表自己的正/倒序与随机开关（随当前队列保存，不是全局偏好）。 */
    internal val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE PlayQueueSnapshotEntity ADD COLUMN playOrder INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                "ALTER TABLE PlayQueueSnapshotEntity ADD COLUMN shuffleEnabled INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    /**
     * v15：历史从「一个 BV 一行」升级为「一个播单一行」（BV / 收藏夹），
     * 主键改为 (sourceType, sourceId)；旧数据全部视为 BV 播单，位置不丢。
     */
    internal val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `HistoryEntity_new` (
                    `bvid` TEXT NOT NULL,
                    `cid` INTEGER NOT NULL,
                    `positionMs` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    `listenDurationMs` INTEGER NOT NULL,
                    `sourceType` INTEGER NOT NULL,
                    `sourceId` TEXT NOT NULL,
                    `sourceTitle` TEXT,
                    PRIMARY KEY(`sourceType`, `sourceId`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `HistoryEntity_new`
                    (`bvid`, `cid`, `positionMs`, `updatedAt`, `listenDurationMs`, `sourceType`, `sourceId`, `sourceTitle`)
                SELECT `bvid`, `cid`, `positionMs`, `updatedAt`, `listenDurationMs`, 0, `bvid`, NULL
                FROM `HistoryEntity`
                """.trimIndent()
            )
            db.execSQL("DROP TABLE `HistoryEntity`")
            db.execSQL("ALTER TABLE `HistoryEntity_new` RENAME TO `HistoryEntity`")
        }
    }

    /**
     * v16：仅补三条索引（v0.2.6 当时靠无条件破坏性升级蒙混、未写迁移，v0.2.5 存量
     * 用户跳版升级到 ≥v0.2.6 的 release 会因缺迁移当场崩——此处补齐，手写迁移保数据）。
     */
    internal val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX `index_FavoriteTrackEntity_bvid_cid` ON `FavoriteTrackEntity` (`bvid`, `cid`)")
            db.execSQL("CREATE INDEX `index_HistoryEntity_bvid` ON `HistoryEntity` (`bvid`)")
            db.execSQL("CREATE INDEX `index_HistoryEntity_updatedAt` ON `HistoryEntity` (`updatedAt`)")
        }
    }

    /** v17：直链缓存补 bandwidthBps（Hi-Res FLAC 容器无码率，播放信息页兜底用）。 */
    internal val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `PlayUrlCacheEntity` ADD COLUMN `bandwidthBps` INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    /** v18：直链缓存补 audioCode（底部音质标签显示实际生效档）。 */
    internal val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `PlayUrlCacheEntity` ADD COLUMN `audioCode` INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    /** v19：队列快照补 shuffleOrderJson（洗牌顺序 App 自持，恢复后续播同一套顺序）。 */
    internal val MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `PlayQueueSnapshotEntity` ADD COLUMN `shuffleOrderJson` TEXT NOT NULL DEFAULT '[]'"
            )
        }
    }

    /** v20：收藏分 P 保存首帧预览地址，播放时可选择与 BV 封面分开展示。 */
    internal val MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `FavoriteTrackEntity` ADD COLUMN `firstFrame` TEXT")
            db.execSQL("ALTER TABLE `FavoriteTrackEntity` ADD COLUMN `pageCount` INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE `BvFavoritePageEntity` ADD COLUMN `firstFrame` TEXT")
        }
    }

    /** v21：新增「实际音频档」长期记录表（直链缓存 90 分钟就过期，档位不该跟着丢）。 */
    internal val MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `AudioQualityRecordEntity` (
                    `key` TEXT NOT NULL,
                    `audioCode` INTEGER NOT NULL,
                    `bandwidthBps` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`key`)
                )
                """.trimIndent()
            )
        }
    }

    /** v22：档位档案补 availableCodes（服务端给了哪几档），缓存键据此离线算出来。 */
    internal val MIGRATION_21_22 = object : Migration(21, 22) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `AudioQualityRecordEntity` ADD COLUMN `availableCodes` TEXT NOT NULL DEFAULT ''"
            )
        }
    }

    /** v23：播放模式（顺序/随机/单曲循环）随当前队列保存，与正倒序、随机开关同级。 */
    internal val MIGRATION_22_23 = object : Migration(22, 23) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE PlayQueueSnapshotEntity ADD COLUMN playbackMode INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    /**
     * v24：字幕快照 LRU 与 TTL 解耦（S2-1）：补 `lastAccess`（命中刷新），TTL 仍只看 `fetchedAt`。
     * 纯加列，旧行 `lastAccess` 默认为 0（下次命中即刷新），数据零丢失。
     * 发版纪律：此后每次改表必须追加 Migration + 迁移单测（见 SubtitleMigrationTest），
     * 禁止靠 `fallbackToDestructiveMigration` 蒙混过关——那是测试期特权，发版即全量清库。
     */
    internal val MIGRATION_23_24 = object : Migration(23, 24) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `SubtitleDiskEntity` ADD COLUMN `lastAccess` INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    /**
     * v25：历史补 playbackMode（模式跟播单走）。旧行默认 0=顺序——旧版没有按列表存模式，
     * 只有当前队列那一份在 PlayQueueSnapshot 里，恢复播放后下一次落盘自然回填真实模式，
     * 不按快照猜其他列表。数据零丢失。
     */
    internal val MIGRATION_24_25 = object : Migration(24, 25) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `HistoryEntity` ADD COLUMN `playbackMode` INTEGER NOT NULL DEFAULT 0"
            )
        }
    }

    /**
     * v26：BvFavoriteEntity 补 `sortOrder`，与收藏夹共用统一序号（收藏页混排手动序）。
     * 迁移内按旧规则（手动夹 `createdAt`、BV `addedAt` 统一时间倒序；同刻文件夹排 BV 前，
     * 同类同刻按主键升序）回填两表 rank 0..n-1，升级后视觉顺序与迁移前一致；默认夹不参与。
     */
    internal val MIGRATION_25_26 = object : Migration(25, 26) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `BvFavoriteEntity` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0"
            )
            db.execSQL(
                """
                UPDATE `FavoriteFolderEntity` SET `sortOrder` = (
                    (SELECT COUNT(*) FROM `FavoriteFolderEntity` f2
                        WHERE f2.`isDefault` = 0 AND f2.`id` != `FavoriteFolderEntity`.`id`
                          AND (f2.`createdAt` > `FavoriteFolderEntity`.`createdAt`
                               OR (f2.`createdAt` = `FavoriteFolderEntity`.`createdAt`
                                   AND f2.`id` < `FavoriteFolderEntity`.`id`)))
                    + (SELECT COUNT(*) FROM `BvFavoriteEntity` b
                        WHERE b.`addedAt` > `FavoriteFolderEntity`.`createdAt`)
                ) WHERE `isDefault` = 0
                """.trimIndent()
            )
            db.execSQL(
                """
                UPDATE `BvFavoriteEntity` SET `sortOrder` = (
                    (SELECT COUNT(*) FROM `BvFavoriteEntity` b2
                        WHERE b2.`bvid` != `BvFavoriteEntity`.`bvid`
                          AND (b2.`addedAt` > `BvFavoriteEntity`.`addedAt`
                               OR (b2.`addedAt` = `BvFavoriteEntity`.`addedAt`
                                   AND b2.`bvid` < `BvFavoriteEntity`.`bvid`)))
                    + (SELECT COUNT(*) FROM `FavoriteFolderEntity` f
                        WHERE f.`isDefault` = 0 AND f.`createdAt` >= `BvFavoriteEntity`.`addedAt`)
                )
                """.trimIndent()
            )
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): TingBiliDatabase {
        val builder = Room.databaseBuilder(ctx, TingBiliDatabase::class.java, "tingbili.db")
            // v12 之前（≤v0.2.4 / DB≤11）是收藏系统大改时明确放弃的旧库：无手写迁移路径，
            // 有界放行破坏性重建（仅从 1..11 升级时；该 API 按传入版本匹配，
            // Migration15to16Test 的 fail-fast 用例钉死 ≥12 不受影响）；v12 起缺迁移仍 fail-fast。
            .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)
            .addMigrations(
                MIGRATION_12_13,
                MIGRATION_13_14,
                MIGRATION_14_15,
                MIGRATION_15_16,
                MIGRATION_16_17,
                MIGRATION_17_18,
                MIGRATION_18_19,
                MIGRATION_19_20,
                MIGRATION_20_21,
                MIGRATION_21_22,
                MIGRATION_22_23,
                MIGRATION_23_24,
                MIGRATION_24_25,
                MIGRATION_25_26,
            )
        // 发版纪律：删库只允许可调试包（debug；perfDebug 是 isDebuggable=false，视同 release）。
        // release 缺 Migration 必须当场崩（fail fast 进测试报告），绝不允许静默清全量用户数据。
        // 判定走 ApplicationInfo（跟随构建类型），不走 BuildConfig（library 模块的 DEBUG 语义不可靠）。
        // 注意：不要再接 fallbackToDestructiveMigrationOnDowngrade(true)，
        // 它会把 requireMigration 重新设为 true，导致升级 fallback 失效。
        if (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            builder.fallbackToDestructiveMigration()
        }
        return builder.build()
    }

    @Provides
    fun provideFavoriteDao(db: TingBiliDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    fun provideHistoryDao(db: TingBiliDatabase): HistoryDao = db.historyDao()

    @Provides
    fun provideHomeSnapshotDao(db: TingBiliDatabase): HomeSnapshotDao = db.homeSnapshotDao()

    @Provides
    fun provideSubtitleDiskDao(db: TingBiliDatabase): SubtitleDiskDao = db.subtitleDiskDao()

    @Provides
    fun providePlayUrlCacheDao(db: TingBiliDatabase): PlayUrlCacheDao = db.playUrlCacheDao()

    @Provides
    fun provideAudioQualityRecordDao(db: TingBiliDatabase): AudioQualityRecordDao =
        db.audioQualityRecordDao()

    @Provides
    fun providePlayQueueDao(db: TingBiliDatabase): PlayQueueDao = db.playQueueDao()
}
