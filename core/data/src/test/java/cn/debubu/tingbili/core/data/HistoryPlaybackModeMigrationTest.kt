package cn.debubu.tingbili.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.db.TingBiliDatabase
import cn.debubu.tingbili.core.data.di.DatabaseModule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v24 → v25 迁移回归：HistoryEntity 纯加列 playbackMode，旧的历史行（BV 一行、收藏夹一行）
 * 原样保留，新列默认为 0=顺序；其后按行写入的模式可正常回读。
 * 与 SubtitleMigrationTest 同一模式（手工建旧库 + Room 开库触发迁移 + 全库 schema 校验）。
 */
@RunWith(RobolectricTestRunner::class)
class HistoryPlaybackModeMigrationTest {

    /** v24 建表语句全集（照抄 KSP 生成的 createAllTables，唯独历史表无 playbackMode 列） */
    private val v24Tables = listOf(
        "CREATE TABLE `FavoriteFolderEntity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `isDefault` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE `FavoriteTrackEntity` (`folderId` INTEGER NOT NULL, `bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `cover` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `videoTitle` TEXT, `pageIndex` INTEGER, `pageCount` INTEGER NOT NULL DEFAULT 1, `firstFrame` TEXT, `order` INTEGER NOT NULL, PRIMARY KEY(`folderId`, `bvid`, `cid`), FOREIGN KEY(`folderId`) REFERENCES `FavoriteFolderEntity`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX `index_FavoriteTrackEntity_folderId` ON `FavoriteTrackEntity` (`folderId`)",
        "CREATE INDEX `index_FavoriteTrackEntity_bvid_cid` ON `FavoriteTrackEntity` (`bvid`, `cid`)",
        "CREATE TABLE `BvFavoriteEntity` (`bvid` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `authorMid` INTEGER, `cover` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `pageCount` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, `lastSyncedAt` INTEGER, PRIMARY KEY(`bvid`))",
        "CREATE TABLE `BvFavoritePageEntity` (`bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `pageIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `firstFrame` TEXT, `order` INTEGER NOT NULL, PRIMARY KEY(`bvid`, `cid`), FOREIGN KEY(`bvid`) REFERENCES `BvFavoriteEntity`(`bvid`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX `index_BvFavoritePageEntity_bvid` ON `BvFavoritePageEntity` (`bvid`)",
        // 历史表注意：v24 无 playbackMode 列
        "CREATE TABLE `HistoryEntity` (`bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `listenDurationMs` INTEGER NOT NULL, `sourceType` INTEGER NOT NULL, `sourceId` TEXT NOT NULL, `sourceTitle` TEXT, PRIMARY KEY(`sourceType`, `sourceId`))",
        "CREATE INDEX `index_HistoryEntity_bvid` ON `HistoryEntity` (`bvid`)",
        "CREATE INDEX `index_HistoryEntity_updatedAt` ON `HistoryEntity` (`updatedAt`)",
        "CREATE TABLE `HomeSnapshotEntity` (`id` INTEGER NOT NULL, `keywordsJson` TEXT NOT NULL, `tracksJson` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE `SubtitleDiskEntity` (`cacheKey` TEXT NOT NULL, `tracksJson` TEXT NOT NULL, `index` INTEGER NOT NULL, `linesJson` TEXT NOT NULL, `label` TEXT NOT NULL, `isAi` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, `lastAccess` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`))",
        "CREATE TABLE `PlayUrlCacheEntity` (`key` TEXT NOT NULL, `url` TEXT NOT NULL, `fetchedAtMs` INTEGER NOT NULL, `bandwidthBps` INTEGER NOT NULL, `audioCode` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        "CREATE TABLE `AudioQualityRecordEntity` (`key` TEXT NOT NULL, `audioCode` INTEGER NOT NULL, `bandwidthBps` INTEGER NOT NULL, `availableCodes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        "CREATE TABLE `PlayQueueSnapshotEntity` (`id` INTEGER NOT NULL, `tracksJson` TEXT NOT NULL, `currentIndex` INTEGER NOT NULL, `sourceTitle` TEXT, `sourceFolderId` INTEGER, `playOrder` INTEGER NOT NULL, `playbackMode` INTEGER NOT NULL, `shuffleEnabled` INTEGER NOT NULL, `shuffleOrderJson` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    )

    @Test
    fun `migrate 24 to 25 preserves history rows and defaults playbackMode`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-24-25-test.db"
        ctx.getDatabasePath(name).apply { parentFile?.mkdirs(); if (exists()) delete() }
        // 1. 手工建 v24 旧库并灌 BV 行 + 收藏夹行 + 收藏夹本体
        val helper = object : SQLiteOpenHelper(ctx, name, null, 24) {
            override fun onCreate(db: SQLiteDatabase) {
                v24Tables.forEach { db.execSQL(it) }
                db.execSQL("INSERT INTO FavoriteFolderEntity VALUES (1, '我的最爱', 1, 0, 0)")
                db.execSQL("INSERT INTO HistoryEntity VALUES ('BV1', 1, 42000, 99, 1000, 0, 'BV1', NULL)")
                db.execSQL("INSERT INTO HistoryEntity VALUES ('BV2', 5, 60000, 100, 2000, 1, '1', '我的最爱')")
            }
            override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}
        }
        helper.writableDatabase.close()
        // 2. Room 打开触发 24 → 25 迁移（含全库 schema 校验）
        val db = Room.databaseBuilder(ctx, TingBiliDatabase::class.java, name)
            .addMigrations(DatabaseModule.MIGRATION_24_25, DatabaseModule.MIGRATION_25_26)
            .allowMainThreadQueries()
            .build()
        try {
            // 3. 两行原样保留，新列默认为 0=顺序
            val bvRow = db.historyDao().getSource(HistoryEntity.SOURCE_BV, "BV1")!!
            assertEquals(42000L, bvRow.positionMs)
            assertEquals(0, bvRow.playbackMode)
            val folderRow = db.historyDao().getSource(HistoryEntity.SOURCE_FOLDER, "1")!!
            assertEquals("我的最爱", folderRow.sourceTitle)
            assertEquals(0, folderRow.playbackMode)
            // 4. 新语义立即可用：写入单曲循环后回读一致
            db.historyDao().save(bvRow.copy(playbackMode = 2))
            assertEquals(2, db.historyDao().getSource(HistoryEntity.SOURCE_BV, "BV1")!!.playbackMode)
            // 5. 别家表的数据也没被误伤
            assertNotNull(db.favoriteDao().getFolder(1L))
        } finally {
            db.close()
            ctx.getDatabasePath(name).delete()
        }
    }
}
