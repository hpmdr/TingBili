package cn.debubu.tingbili.backup

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.backup.BackupData
import cn.debubu.tingbili.core.data.backup.BackupPayload
import cn.debubu.tingbili.core.data.backup.BvFavoriteBackup
import cn.debubu.tingbili.core.data.backup.FolderBackup
import cn.debubu.tingbili.core.data.backup.HistoryBackup
import cn.debubu.tingbili.core.data.backup.ImportMode
import cn.debubu.tingbili.core.data.backup.SettingsBackup
import cn.debubu.tingbili.core.data.backup.TrackBackup
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.BvFavoritePageEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity
import cn.debubu.tingbili.core.data.db.TingBiliDatabase
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthStore
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AppBackupStoreTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var db: TingBiliDatabase
    private lateinit var prefs: PreferencesRepository
    private lateinit var authStore: FakeAuthStore
    private lateinit var auth: AuthRepository
    private lateinit var store: AppBackupStore

    private class FakeAuthStore(var session: BiliSession? = null) : AuthStore {
        override fun load(): BiliSession? = session
        override fun save(session: BiliSession?) {
            this.session = session
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TingBiliDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val file = context.preferencesDataStoreFile("test_backup_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { file },
        )
        prefs = PreferencesRepository(dataStore)
        authStore = FakeAuthStore()
        auth = AuthRepository(
            json = Json { ignoreUnknownKeys = true },
            store = authStore,
            io = Dispatchers.Unconfined,
        )
        store = AppBackupStore(
            db = db,
            favoriteDao = db.favoriteDao(),
            historyDao = db.historyDao(),
            playQueueDao = db.playQueueDao(),
            prefs = prefs,
            auth = auth,
            context = context,
        )
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private suspend fun seed() {
        val folderId = db.favoriteDao().insertFolder(
            FavoriteFolderEntity(name = "我的最爱", isDefault = true)
        )
        db.favoriteDao().insertTrack(
            FavoriteTrackEntity(folderId, "BV1", 1001, "曲目", order = 0)
        )
        db.favoriteDao().upsertBvFavorite(
            BvFavoriteEntity(bvid = "BV1", title = "合集", pageCount = 1)
        )
        db.favoriteDao().insertBvPages(
            listOf(BvFavoritePageEntity("BV1", 1001, 1, "P1"))
        )
        db.historyDao().save(
            HistoryEntity(
                bvid = "BV1",
                cid = 1001,
                positionMs = 5000,
                updatedAt = 1000L,
                listenDurationMs = 3000L,
                sourceType = HistoryEntity.SOURCE_BV,
                sourceId = "BV1",
                sourceTitle = "合集",
            )
        )
        prefs.setStep(30)
        prefs.setAudioQuality(30280)
        prefs.setHomeKeywords(listOf("悬疑"))
        prefs.setKeepScreenOnInPlayer(true)
        auth.save(BiliSession("SESS", "JCT", 42, "user"))
    }

    @Test
    fun `export includes favorites history settings and auth`() = runTest(dispatcher) {
        seed()
        val payload = store.export(includeAuth = true)

        assertEquals("tingbili-backup", payload.format)
        assertTrue(payload.includesAuth)
        assertEquals("SESS", payload.data.auth?.sessdata)
        assertEquals(1, payload.data.folders.size)
        assertEquals(1, payload.data.tracks.size)
        assertEquals(1, payload.data.bvFavorites.size)
        assertEquals(1, payload.data.bvPages.size)
        assertEquals(1, payload.data.history.size)
        assertEquals(30, payload.data.settings.stepSec)
        assertEquals(30280, payload.data.settings.audioQuality)
        assertEquals(listOf("悬疑"), payload.data.settings.homeKeywords)
        assertEquals(true, payload.data.settings.keepScreenOnInPlayer)
    }

    @Test
    fun `replace import restores everything`() = runTest(dispatcher) {
        seed()
        val payload = store.export(includeAuth = true)

        db.favoriteDao().clearTracks()
        db.favoriteDao().clearFolders()
        db.favoriteDao().clearAllBvPages()
        db.favoriteDao().clearAllBvFavorites()
        db.historyDao().clearAll()
        auth.save(null)
        prefs.setStep(5)
        prefs.setKeepScreenOnInPlayer(false)
        advanceUntilIdle()

        val result = store.import(payload, ImportMode.REPLACE)

        assertEquals(1, result.tracksAdded)
        assertEquals(1, result.historyAdded)
        assertEquals(1, result.bvFavorites)
        assertTrue(result.authRestored)
        assertEquals(30, prefs.stepSec.first())
        assertEquals(true, prefs.keepScreenOnInPlayer.first())
        assertEquals("SESS", auth.sessionNow()?.sessdata)
        assertEquals(1, db.favoriteDao().getAllTracks().size)
        assertEquals(1, db.favoriteDao().getAllBvFavorites().size)
        assertEquals(1, db.favoriteDao().getAllBvPages().size)
        assertEquals(5000L, db.historyDao().getAll().first().positionMs)
        assertTrue(db.favoriteDao().hasAnyFavorite())
    }

    @Test
    fun `merge maps folder by name and skips duplicate track`() = runTest(dispatcher) {
        val localFolderId = db.favoriteDao().insertFolder(
            FavoriteFolderEntity(name = "合集A", isDefault = false)
        )
        db.favoriteDao().insertTrack(
            FavoriteTrackEntity(localFolderId, "BV1", 1001, "曲目", order = 0)
        )
        db.historyDao().save(
            HistoryEntity("BV1", 1001, 100, 2000L, sourceId = "BV1")
        )

        val payload = BackupPayload(
            data = BackupData(
                folders = listOf(FolderBackup(99, "合集A")),
                tracks = listOf(TrackBackup(99, "BV1", 1001, "曲目")),
                history = listOf(HistoryBackup("BV1", 1001, 5000, 1000L, sourceId = "BV1")),
            )
        )
        val result = store.import(payload, ImportMode.MERGE)

        assertEquals(1, result.foldersMatched)
        assertEquals(0, result.tracksAdded)
        assertEquals(1, result.tracksSkipped)
        assertEquals(1, db.favoriteDao().getAllFolders().count { !it.isDefault })
        // 本地历史更新（2000 > 1000），不能被打包里的旧进度覆盖
        assertEquals(100L, db.historyDao().getLatestForTrack("BV1", 1001)?.positionMs)
    }

    @Test
    fun `merge updates history when backup is newer`() = runTest(dispatcher) {
        db.historyDao().save(
            HistoryEntity("BV1", 1001, 100, 1000L, sourceId = "BV1")
        )
        val payload = BackupPayload(
            data = BackupData(
                history = listOf(HistoryBackup("BV1", 1001, 9000, 3000L, sourceId = "BV1")),
            )
        )

        val result = store.import(payload, ImportMode.MERGE)

        assertEquals(1, result.historyUpdated)
        assertEquals(9000L, db.historyDao().getLatestForTrack("BV1", 1001)?.positionMs)
    }

    @Test
    fun `import without auth keeps current session`() = runTest(dispatcher) {
        auth.save(BiliSession("CURRENT", "JCT", 7, "me"))
        advanceUntilIdle()

        val payload = BackupPayload(includesAuth = false, data = BackupData())
        val result = store.import(payload, ImportMode.MERGE)

        assertFalse(result.authRestored)
        assertEquals("CURRENT", auth.sessionNow()?.sessdata)
    }

    @Test
    fun `old backup without keep screen on setting keeps local value`() = runTest(dispatcher) {
        prefs.setKeepScreenOnInPlayer(true)

        store.import(
            BackupPayload(data = BackupData(settings = SettingsBackup(stepSec = 20))),
            ImportMode.MERGE,
        )

        assertEquals(20, prefs.stepSec.first())
        assertEquals(true, prefs.keepScreenOnInPlayer.first())
    }

    @Test
    fun `restore clamps out of range settings`() = runTest(dispatcher) {
        val payload = BackupPayload(
            data = BackupData(
                settings = SettingsBackup(stepSec = 999, speed = 99f, audioQuality = 12345),
            )
        )

        store.import(payload, ImportMode.MERGE)

        assertEquals(60, prefs.stepSec.first())
        assertEquals(3f, prefs.speed.first())
        assertEquals(PreferencesRepository.DEFAULT_AUDIO_QUALITY, prefs.audioQuality.first())
    }

    @Test
    fun `export without auth omits session`() = runTest(dispatcher) {
        auth.save(BiliSession("SESS", "JCT", 42, "user"))
        advanceUntilIdle()

        val payload = store.export(includeAuth = false)

        assertFalse(payload.includesAuth)
        assertNotNull(payload.data)
        assertEquals(null, payload.data.auth)
    }

    @Test
    fun `merge appends tracks after local order without collisions`() = runTest(dispatcher) {
        val localFolderId = db.favoriteDao().insertFolder(
            FavoriteFolderEntity(name = "合集A", isDefault = false, sortOrder = 3)
        )
        db.favoriteDao().insertTrack(
            FavoriteTrackEntity(localFolderId, "BV1", 1001, "本地曲", order = 0)
        )
        val payload = BackupPayload(
            data = BackupData(
                folders = listOf(FolderBackup(99, "合集A", sortOrder = 0)),
                tracks = listOf(
                    TrackBackup(99, "BV2", 2002, "备份曲2", order = 1),
                    TrackBackup(99, "BV3", 3003, "备份曲1", order = 0),
                ),
            )
        )

        store.import(payload, ImportMode.MERGE)

        val tracks = db.favoriteDao().getTracks(localFolderId)
        assertEquals(listOf("BV1", "BV3", "BV2"), tracks.map { it.bvid })
        assertEquals(listOf(0, 1, 2), tracks.map { it.order })
        // 本地已有文件夹的顺序不被备份里的 sortOrder 覆盖。
        assertEquals(3, db.favoriteDao().getFolder(localFolderId)?.sortOrder)
    }

    @Test
    fun `merge keeps local bv pages when backup has none`() = runTest(dispatcher) {
        db.favoriteDao().upsertBvFavorite(BvFavoriteEntity(bvid = "BV1", title = "合集"))
        db.favoriteDao().insertBvPages(
            listOf(BvFavoritePageEntity("BV1", 1001, 1, "本地P1"))
        )
        val payload = BackupPayload(
            data = BackupData(bvFavorites = listOf(BvFavoriteBackup("BV1", "合集")))
        )

        store.import(payload, ImportMode.MERGE)

        assertEquals(listOf(1001L), db.favoriteDao().getBvPages("BV1").map { it.cid })
    }

    @Test
    fun `replace import restores unified sort order across folders and bv`() = runTest(dispatcher) {
        // 备份里的统一混排：夹A(0) > BV1(1) > 夹B(2) > BV2(3)
        val payload = BackupPayload(
            data = BackupData(
                folders = listOf(
                    FolderBackup(10, "夹A", createdAt = 100L, sortOrder = 0),
                    FolderBackup(11, "夹B", createdAt = 200L, sortOrder = 2),
                ),
                bvFavorites = listOf(
                    BvFavoriteBackup("BV1", "一", addedAt = 300L, sortOrder = 1),
                    BvFavoriteBackup("BV2", "二", addedAt = 400L, sortOrder = 3),
                ),
            )
        )

        store.import(payload, ImportMode.REPLACE)

        val folders = db.favoriteDao().getAllFolders().filterNot { it.isDefault }
        assertEquals(0, folders.single { it.name == "夹A" }.sortOrder)
        assertEquals(2, folders.single { it.name == "夹B" }.sortOrder)
        assertEquals(1, db.favoriteDao().getBvFavorite("BV1")!!.sortOrder)
        assertEquals(3, db.favoriteDao().getBvFavorite("BV2")!!.sortOrder)
    }

    @Test
    fun `merge import keeps local bv sort order`() = runTest(dispatcher) {
        db.favoriteDao().upsertBvFavorite(
            BvFavoriteEntity(bvid = "BV1", title = "本地", sortOrder = 7)
        )
        val payload = BackupPayload(
            data = BackupData(
                bvFavorites = listOf(
                    BvFavoriteBackup("BV1", "备份", sortOrder = 0),
                    BvFavoriteBackup("BV2", "新", sortOrder = 5),
                ),
            )
        )

        store.import(payload, ImportMode.MERGE)

        assertEquals("备份", db.favoriteDao().getBvFavorite("BV1")!!.title)
        assertEquals(7, db.favoriteDao().getBvFavorite("BV1")!!.sortOrder)
        assertEquals(5, db.favoriteDao().getBvFavorite("BV2")!!.sortOrder)
    }

    @Test
    fun `replace import clears stale play queue snapshot`() = runTest(dispatcher) {
        db.playQueueDao().save(
            PlayQueueSnapshotEntity(
                tracksJson = "[]",
                currentIndex = 0,
                sourceTitle = "旧队列",
                sourceFolderId = 9L,
            )
        )

        store.import(BackupPayload(data = BackupData()), ImportMode.REPLACE)

        assertNull(db.playQueueDao().get())
    }

    @Test
    fun `import result only reports settings restored when backup has settings`() = runTest(dispatcher) {
        val emptyResult = store.import(BackupPayload(data = BackupData()), ImportMode.MERGE)
        assertFalse(emptyResult.settingsRestored)

        val withSettings = store.import(
            BackupPayload(data = BackupData(settings = SettingsBackup(stepSec = 20))),
            ImportMode.MERGE,
        )
        assertTrue(withSettings.settingsRestored)
        assertEquals(20, prefs.stepSec.first())
    }
}
