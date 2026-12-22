package cn.debubu.tingbili.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.db.TingBiliDatabase
import cn.debubu.tingbili.core.data.di.DatabaseModule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v15 → v26 全链回归 + v11 有界清库回归。
 *
 * 背景：v0.2.5 发的是 DB15、v0.2.6 起 DB16，但 15→16 迁移当时未写（靠无条件破坏性升级蒙混），
 * fallback 收紧为 debuggable 门控后，存量 DB15 用户跳版升级到 release 会因缺迁移当场崩。
 * 此处补齐索引迁移并全链验证；DB≤11（收藏系统大改时明确放弃的旧库）靠
 * fallbackToDestructiveMigrationFrom(1..11) 有界放行重建，仅此区间清库。
 * 最后一个用例反向钉死：≥12 缺迁移时必须当场崩（fail-fast），有界放行不得外溢。
 *
 * 与 HistoryPlaybackModeMigrationTest 同一模式（手工建旧库 + Room 开库触发迁移 + schema 校验）。
 */
@RunWith(RobolectricTestRunner::class)
class Migration15to16Test {

    /** v15 建表语句全集：由 v24 已核实语句反推——去掉 17/18/19/20/23/24 加列、21 新表、16 三条索引 */
    private val v15Tables = listOf(
        "CREATE TABLE `FavoriteFolderEntity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `isDefault` INTEGER NOT NULL DEFAULT 0, `createdAt` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL DEFAULT 0)",
        "CREATE TABLE `FavoriteTrackEntity` (`folderId` INTEGER NOT NULL, `bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `cover` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `videoTitle` TEXT, `pageIndex` INTEGER, `order` INTEGER NOT NULL, PRIMARY KEY(`folderId`, `bvid`, `cid`), FOREIGN KEY(`folderId`) REFERENCES `FavoriteFolderEntity`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX `index_FavoriteTrackEntity_folderId` ON `FavoriteTrackEntity` (`folderId`)",
        "CREATE TABLE `BvFavoriteEntity` (`bvid` TEXT NOT NULL, `title` TEXT NOT NULL, `author` TEXT NOT NULL, `authorMid` INTEGER, `cover` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `pageCount` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, `lastSyncedAt` INTEGER, PRIMARY KEY(`bvid`))",
        "CREATE TABLE `BvFavoritePageEntity` (`bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `pageIndex` INTEGER NOT NULL, `title` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `order` INTEGER NOT NULL, PRIMARY KEY(`bvid`, `cid`), FOREIGN KEY(`bvid`) REFERENCES `BvFavoriteEntity`(`bvid`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX `index_BvFavoritePageEntity_bvid` ON `BvFavoritePageEntity` (`bvid`)",
        "CREATE TABLE `HistoryEntity` (`bvid` TEXT NOT NULL, `cid` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `listenDurationMs` INTEGER NOT NULL, `sourceType` INTEGER NOT NULL, `sourceId` TEXT NOT NULL, `sourceTitle` TEXT, PRIMARY KEY(`sourceType`, `sourceId`))",
        "CREATE TABLE `HomeSnapshotEntity` (`id` INTEGER NOT NULL, `keywordsJson` TEXT NOT NULL, `tracksJson` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE `SubtitleDiskEntity` (`cacheKey` TEXT NOT NULL, `tracksJson` TEXT NOT NULL, `index` INTEGER NOT NULL, `linesJson` TEXT NOT NULL, `label` TEXT NOT NULL, `isAi` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`cacheKey`))",
        "CREATE TABLE `PlayUrlCacheEntity` (`key` TEXT NOT NULL, `url` TEXT NOT NULL, `fetchedAtMs` INTEGER NOT NULL, PRIMARY KEY(`key`))",
        "CREATE TABLE `PlayQueueSnapshotEntity` (`id` INTEGER NOT NULL, `tracksJson` TEXT NOT NULL, `currentIndex` INTEGER NOT NULL, `sourceTitle` TEXT, `sourceFolderId` INTEGER, `playOrder` INTEGER NOT NULL, `shuffleEnabled` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    )

    private fun builder(ctx: Context, name: String): RoomDatabase.Builder<TingBiliDatabase> =
        Room.databaseBuilder(ctx, TingBiliDatabase::class.java, name)
            // 与 DatabaseModule.provideDatabase 一致：DB≤11 有界清库放行
            .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)
            .addMigrations(
                DatabaseModule.MIGRATION_15_16,
                DatabaseModule.MIGRATION_16_17,
                DatabaseModule.MIGRATION_17_18,
                DatabaseModule.MIGRATION_18_19,
                DatabaseModule.MIGRATION_19_20,
                DatabaseModule.MIGRATION_20_21,
                DatabaseModule.MIGRATION_21_22,
                DatabaseModule.MIGRATION_22_23,
                DatabaseModule.MIGRATION_23_24,
                DatabaseModule.MIGRATION_24_25,
                DatabaseModule.MIGRATION_25_26,
            )
            .allowMainThreadQueries()

    private fun createOldDb(
        ctx: Context,
        name: String,
        version: Int,
        tables: List<String>,
        seed: (SQLiteDatabase) -> Unit,
    ) {
        ctx.getDatabasePath(name).apply { parentFile?.mkdirs(); if (exists()) delete() }
        val helper = object : SQLiteOpenHelper(ctx, name, null, version) {
            override fun onCreate(db: SQLiteDatabase) {
                tables.forEach { db.execSQL(it) }
                seed(db)
            }
            override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}
        }
        helper.writableDatabase.close()
    }

    @Test
    fun `migrate 15 to 26 preserves rows and creates v16 indexes`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-15-26-test.db"
        createOldDb(ctx, name, 15, v15Tables) { db ->
            db.execSQL("INSERT INTO FavoriteFolderEntity VALUES (1, '我的最爱', 1, 0, 0)")
            db.execSQL("INSERT INTO FavoriteTrackEntity VALUES (1, 'BV1', 1, '标题', '作者', '', 1000, NULL, NULL, 0)")
            db.execSQL("INSERT INTO HistoryEntity VALUES ('BV1', 1, 42000, 99, 1000, 0, 'BV1', NULL)")
        }
        val db = builder(ctx, name).build()
        try {
            // 数据保留：收藏行与历史行原样，历史新增列默认 0
            assertNotNull(db.favoriteDao().getFolder(1L))
            val row = db.historyDao().getSource(HistoryEntity.SOURCE_BV, "BV1")!!
            assertEquals(42000L, row.positionMs)
            assertEquals(0, row.playbackMode)
            // v16 补的三条索引真实建成（Room schema 校验通过 ≠ 索引存在，单独查 sqlite_master）
            val indexes = mutableSetOf<String>()
            db.openHelper.readableDatabase
                .query("SELECT name FROM sqlite_master WHERE type = 'index'")
                .use { c -> while (c.moveToNext()) indexes.add(c.getString(0)) }
            assertTrue("index_FavoriteTrackEntity_bvid_cid" in indexes)
            assertTrue("index_HistoryEntity_bvid" in indexes)
            assertTrue("index_HistoryEntity_updatedAt" in indexes)
        } finally {
            db.close()
            ctx.getDatabasePath(name).delete()
        }
    }

    @Test
    fun `migrate 11 to 26 recreates schema without crashing`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-11-26-test.db"
        // DB11 旧库：仅需 user_version=11；内容会被有界 fallback 整库重建
        createOldDb(ctx, name, 11, listOf("CREATE TABLE `legacy` (`id` INTEGER PRIMARY KEY)")) { db ->
            db.execSQL("INSERT INTO legacy VALUES (1)")
        }
        val db = builder(ctx, name).build()
        try {
            // 重建后的新库立即可用
            db.historyDao().save(
                HistoryEntity(bvid = "BV9", cid = 1, positionMs = 123L, updatedAt = 1L, listenDurationMs = 0L)
            )
            assertEquals(123L, db.historyDao().getSource(HistoryEntity.SOURCE_BV, "BV9")!!.positionMs)
        } finally {
            db.close()
            ctx.getDatabasePath(name).delete()
        }
    }

    @Test
    fun `missing migration from 12 fails fast instead of destructive fallback`() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-12-failfast-test.db"
        createOldDb(ctx, name, 12, v15Tables) { db ->
            db.execSQL("INSERT INTO HistoryEntity VALUES ('BV1', 1, 42000, 99, 1000, 0, 'BV1', NULL)")
        }
        // 故意漏掉 12→13：有界放行只覆盖 ≤11，≥12 缺迁移必须当场崩而不是静默清库
        val db = Room.databaseBuilder(ctx, TingBiliDatabase::class.java, name)
            .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11)
            .addMigrations(
                DatabaseModule.MIGRATION_13_14,
                DatabaseModule.MIGRATION_14_15,
                DatabaseModule.MIGRATION_15_16,
                DatabaseModule.MIGRATION_16_17,
                DatabaseModule.MIGRATION_17_18,
                DatabaseModule.MIGRATION_18_19,
                DatabaseModule.MIGRATION_19_20,
                DatabaseModule.MIGRATION_20_21,
                DatabaseModule.MIGRATION_21_22,
                DatabaseModule.MIGRATION_22_23,
                DatabaseModule.MIGRATION_23_24,
                DatabaseModule.MIGRATION_24_25,
                DatabaseModule.MIGRATION_25_26,
            )
            .allowMainThreadQueries()
            .build()
        try {
            db.historyDao().getSource(HistoryEntity.SOURCE_BV, "BV1")
            org.junit.Assert.fail("缺 12→13 迁移应 fail-fast 抛 IllegalStateException，而不是静默重建")
        } catch (expected: IllegalStateException) {
            // 预期：A migration from 12 to 26 was required but not found
        } finally {
            db.close()
            ctx.getDatabasePath(name).delete()
        }
    }
}
