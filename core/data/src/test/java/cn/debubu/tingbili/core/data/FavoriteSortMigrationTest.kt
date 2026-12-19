package cn.debubu.tingbili.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.db.TingBiliDatabase
import cn.debubu.tingbili.core.data.di.DatabaseModule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v25 → v26 迁移回归：BV 补 `sortOrder` 并与收藏夹共用统一序号。
 * 迁移按旧混排规则（时间倒序；同刻文件夹排 BV 前、同类同刻主键升序）回填 rank，
 * 本测试锁死该顺序，升级后收藏页视觉顺序不变。
 */
@RunWith(RobolectricTestRunner::class)
class FavoriteSortMigrationTest {

    /** v25 建表语句全集（照抄 KSP 生成的 createAllTables，BV 表无 `sortOrder` 列） */
    private val v25Tables = listOf(
        "CREATE TABLE `FavoriteFolderEntity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `isDefault` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE `FavoriteTrackEntity` (`folderId` INTEGER NOT NULL, `bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `cover` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `videoTitle` TEXT, `pageIndex` INTEGER, `pageCount` INTEGER NOT NULL DEFAULT 1, `firstFrame` TEXT, `order` INTEGER NOT NULL, PRIMARY KEY(`folderId`, `bvid`, `cid`), FOREIGN KEY(`folderId`) REFERENCES `FavoriteFolderEntity`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX `index_FavoriteTrackEntity_folderId` ON `FavoriteTrackEntity` (`folderId`)",
        "CREATE INDEX `index_FavoriteTrackEntity_bvid_cid` ON `FavoriteTrackEntity` (`bvid`, `cid`)",
        "CREATE TABLE `BvFavoriteEntity` (`bvid` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `authorMid` INTEGER, `cover` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `pageCount` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, `lastSyncedAt` INTEGER, PRIMARY KEY(`bvid`))",
        "CREATE TABLE `BvFavoritePageEntity` (`bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `pageIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `firstFrame` TEXT, `order` INTEGER NOT NULL, PRIMARY KEY(`bvid`, `cid`), FOREIGN KEY(`bvid`) REFERENCES `BvFavoriteEntity`(`bvid`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX `index_BvFavoritePageEntity_bvid` ON `BvFavoritePageEntity` (`bvid`)",
        "CREATE TABLE `HistoryEntity` (`bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `listenDurationMs` INTEGER NOT NULL, `sourceType` INTEGER NOT NULL, `sourceId` TEXT NOT NULL, `sourceTitle` TEXT, `playbackMode` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`sourceType`, `sourceId`))",
        "CREATE INDEX `index_HistoryEntity_bvid` ON `HistoryEntity` (`bvid`)",
        "CREATE INDEX `index_HistoryEntity_updatedAt` ON `HistoryEntity` (`updatedAt`)",
        "CREATE TABLE `HomeSnapshotEntity` (`id` INTEGER NOT NULL, `keywordsJson` TEXT NOT NULL, `tracksJson` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE `SubtitleDiskEntity` (`cacheKey` TEXT NOT NULL, `tracksJson` TEXT NOT NULL, `index` INTEGER NOT NULL, `linesJson` TEXT NOT NULL, `label` TEXT NOT NULL, `isAi` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, `lastAccess` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`cacheKey`))",
        "CREATE TABLE `PlayUrlCacheEntity` (`key` TEXT NOT NULL, `url` TEXT NOT NULL, `fetchedAtMs` INTEGER NOT NULL, `bandwidthBps` INTEGER NOT NULL, `audioCode` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        "CREATE TABLE `AudioQualityRecordEntity` (`key` TEXT NOT NULL, `audioCode` INTEGER NOT NULL, `bandwidthBps` INTEGER NOT NULL, `availableCodes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        "CREATE TABLE `PlayQueueSnapshotEntity` (`id` INTEGER NOT NULL, `tracksJson` TEXT NOT NULL, `currentIndex` INTEGER NOT NULL, `sourceTitle` TEXT, `sourceFolderId` INTEGER, `playOrder` INTEGER NOT NULL, `shuffleEnabled` INTEGER NOT NULL, `shuffleOrderJson` TEXT NOT NULL, `playbackMode` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    )

    @Test
    fun `migrate 25 to 26 backfills unified order by old time-desc mix`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-25-26-test.db"
        ctx.getDatabasePath(name).apply { parentFile?.mkdirs(); if (exists()) delete() }
        val helper = object : SQLiteOpenHelper(ctx, name, null, 25) {
            override fun onCreate(db: SQLiteDatabase) {
                v25Tables.forEach { db.execSQL(it) }
                // 默认夹不参与统一序号；A/B 为手动夹（旧 sortOrder 是夹内序号，迁移后被统一 rank 覆写）
                db.execSQL("INSERT INTO FavoriteFolderEntity VALUES (1, '我的最爱', 1, 0, 0)")
                db.execSQL("INSERT INTO FavoriteFolderEntity VALUES (2, 'A', 0, 1000, 7)")
                db.execSQL("INSERT INTO FavoriteFolderEntity VALUES (3, 'B', 0, 3000, 9)")
                db.execSQL("INSERT INTO BvFavoriteEntity VALUES ('BV1', '一', '', NULL, '', 0, 1, 2000, NULL)")
                db.execSQL("INSERT INTO BvFavoriteEntity VALUES ('BV2', '二', '', NULL, '', 0, 1, 4000, NULL)")
                // 与夹 B 同刻：文件夹排 BV 前
                db.execSQL("INSERT INTO BvFavoriteEntity VALUES ('BV3', '三', '', NULL, '', 0, 1, 3000, NULL)")
            }
            override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}
        }
        helper.writableDatabase.close()

        val db = Room.databaseBuilder(ctx, TingBiliDatabase::class.java, name)
            .addMigrations(DatabaseModule.MIGRATION_25_26)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.favoriteDao()
            // 期望统一序：BV2(4000) > B(3000,夹) > BV3(3000,BV) > BV1(2000) > A(1000)
            assertEquals(0, dao.getBvFavorite("BV2")!!.sortOrder)
            assertEquals(1, dao.getFolder(3L)!!.sortOrder)
            assertEquals(2, dao.getBvFavorite("BV3")!!.sortOrder)
            assertEquals(3, dao.getBvFavorite("BV1")!!.sortOrder)
            assertEquals(4, dao.getFolder(2L)!!.sortOrder)
            assertEquals(0, dao.getFolder(1L)!!.sortOrder)
        } finally {
            db.close()
            ctx.getDatabasePath(name).delete()
        }
    }
}
