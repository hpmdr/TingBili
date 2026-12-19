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
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v23 → v24 迁移回归（S2-1 补课）：`lastAccess` 纯加列，旧数据零丢失。
 * 发版纪律锁死在这里：以后每次改表都照此加一个迁移单测，缺 Migration 进 CI 直接红，
 * 不再靠 `fallbackToDestructiveMigration` 删库（测试期丢的是自己的数据，发版丢的是全量用户的）。
 */
@RunWith(RobolectricTestRunner::class)
class SubtitleMigrationTest {

    /** v23 建表语句全集（照抄 KSP 生成的 createAllTables，唯独字幕表无 `lastAccess` 列） */
    private val v23Tables = listOf(
        "CREATE TABLE `FavoriteFolderEntity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `isDefault` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE `FavoriteTrackEntity` (`folderId` INTEGER NOT NULL, `bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `cover` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `videoTitle` TEXT, `pageIndex` INTEGER, `pageCount` INTEGER NOT NULL DEFAULT 1, `firstFrame` TEXT, `order` INTEGER NOT NULL, PRIMARY KEY(`folderId`, `bvid`, `cid`), FOREIGN KEY(`folderId`) REFERENCES `FavoriteFolderEntity`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX `index_FavoriteTrackEntity_folderId` ON `FavoriteTrackEntity` (`folderId`)",
        "CREATE INDEX `index_FavoriteTrackEntity_bvid_cid` ON `FavoriteTrackEntity` (`bvid`, `cid`)",
        "CREATE TABLE `BvFavoriteEntity` (`bvid` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `authorMid` INTEGER, `cover` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `pageCount` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, `lastSyncedAt` INTEGER, PRIMARY KEY(`bvid`))",
        "CREATE TABLE `BvFavoritePageEntity` (`bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `pageIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `firstFrame` TEXT, `order` INTEGER NOT NULL, PRIMARY KEY(`bvid`, `cid`), FOREIGN KEY(`bvid`) REFERENCES `BvFavoriteEntity`(`bvid`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX `index_BvFavoritePageEntity_bvid` ON `BvFavoritePageEntity` (`bvid`)",
        "CREATE TABLE `HistoryEntity` (`bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `listenDurationMs` INTEGER NOT NULL, `sourceType` INTEGER NOT NULL, `sourceId` TEXT NOT NULL, `sourceTitle` TEXT, PRIMARY KEY(`sourceType`, `sourceId`))",
        "CREATE INDEX `index_HistoryEntity_bvid` ON `HistoryEntity` (`bvid`)",
        "CREATE INDEX `index_HistoryEntity_updatedAt` ON `HistoryEntity` (`updatedAt`)",
        "CREATE TABLE `HomeSnapshotEntity` (`id` INTEGER NOT NULL, `keywordsJson` TEXT NOT NULL, `tracksJson` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        // 字幕表注意：v23 无 `lastAccess` 列
        "CREATE TABLE `SubtitleDiskEntity` (`cacheKey` TEXT NOT NULL, `tracksJson` TEXT NOT NULL, `index` INTEGER NOT NULL, `linesJson` TEXT NOT NULL, `label` TEXT NOT NULL, `isAi` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`))",
        "CREATE TABLE `PlayUrlCacheEntity` (`key` TEXT NOT NULL, `url` TEXT NOT NULL, `fetchedAtMs` INTEGER NOT NULL, `bandwidthBps` INTEGER NOT NULL, `audioCode` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        "CREATE TABLE `AudioQualityRecordEntity` (`key` TEXT NOT NULL, `audioCode` INTEGER NOT NULL, `bandwidthBps` INTEGER NOT NULL, `availableCodes` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        "CREATE TABLE `PlayQueueSnapshotEntity` (`id` INTEGER NOT NULL, `tracksJson` TEXT NOT NULL, `currentIndex` INTEGER NOT NULL, `sourceTitle` TEXT, `sourceFolderId` INTEGER, `playOrder` INTEGER NOT NULL, `playbackMode` INTEGER NOT NULL, `shuffleEnabled` INTEGER NOT NULL, `shuffleOrderJson` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    )

    @Test
    fun `migrate 23 to 24 preserves rows and defaults lastAccess`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-23-24-test.db"
        ctx.getDatabasePath(name).apply { parentFile?.mkdirs(); if (exists()) delete() }
        // 1. 手工建 v23 旧库并灌三表旧数据
        val helper = object : SQLiteOpenHelper(ctx, name, null, 23) {
            override fun onCreate(db: SQLiteDatabase) {
                v23Tables.forEach { db.execSQL(it) }
                db.execSQL("INSERT INTO SubtitleDiskEntity VALUES ('BV1:1', '[]', 0, '[{}]', '中文', 0, 3000)")
                db.execSQL("INSERT INTO FavoriteFolderEntity VALUES (1, '我的最爱', 1, 0, 0)")
                db.execSQL("INSERT INTO HistoryEntity VALUES ('BV1', 1, 42000, 99, 1000, 0, 'BV1', NULL)")
            }
            override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}
        }
        helper.writableDatabase.close()
        // 2. Room 打开触发 23 → 24 迁移（含全库 schema 校验）
        val db = Room.databaseBuilder(ctx, TingBiliDatabase::class.java, name)
            .addMigrations(DatabaseModule.MIGRATION_23_24, DatabaseModule.MIGRATION_24_25, DatabaseModule.MIGRATION_25_26)
            .allowMainThreadQueries()
            .build()
        try {
            // 3. 字幕旧行原样保留，新列默认为 0（下次命中即刷新）
            val snap = db.subtitleDiskDao().get("BV1:1")!!
            assertEquals("中文", snap.label)
            assertEquals(3000L, snap.fetchedAt)
            assertEquals(0L, snap.lastAccess)
            // 新语义立即可用
            db.subtitleDiskDao().touch("BV1:1", 9999L)
            assertEquals(9999L, db.subtitleDiskDao().get("BV1:1")!!.lastAccess)
            // 4. 别家表的数据也没被误伤（删库式升级会全丢）
            assertNotNull(db.favoriteDao().getFolder(1L))
            assertEquals(42000L, db.historyDao().getLatestForTrack("BV1", 1L)!!.positionMs)
        } finally {
            db.close()
            ctx.getDatabasePath(name).delete()
        }
    }
}
