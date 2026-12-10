package cn.debubu.tingbili.core.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.db.SubtitleDiskEntity
import cn.debubu.tingbili.core.data.db.TingBiliDatabase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SubtitleDiskCacheTest {

    private fun db() = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), TingBiliDatabase::class.java
    ).allowMainThreadQueries().build()

    @Test
    fun `disk save get prune roundtrips`() = runTest {
        val dao = db().subtitleDiskDao()
        assertNull(dao.get("BV1:1"))
        dao.save(SubtitleDiskEntity("BV1:1", linesJson = "[{}]", label = "中文", fetchedAt = 3L, lastAccess = 3L))
        assertNotNull(dao.get("BV1:1"))
        // S2-1：裁剪看 lastAccess（最近访问），不是 fetchedAt
        dao.save(SubtitleDiskEntity("BV2:2", fetchedAt = 5L, lastAccess = 5L))
        dao.prune(1)
        assertNull(dao.get("BV1:1"))
        assertNotNull(dao.get("BV2:2"))
        dao.clear()
        assertNull(dao.get("BV2:2"))
    }

    @Test
    fun `touch refreshes lru and count gates prune`() = runTest {
        val dao = db().subtitleDiskDao()
        dao.save(SubtitleDiskEntity("BV1:1", fetchedAt = 1000L, lastAccess = 1000L))
        dao.save(SubtitleDiskEntity("BV2:2", fetchedAt = 2000L, lastAccess = 2000L))
        assertEquals(2, dao.count())
        // 命中旧行：lastAccess 刷新，fetchedAt 不动
        dao.touch("BV1:1", 9999L)
        val e = dao.get("BV1:1")!!
        assertEquals(9999L, e.lastAccess)
        assertEquals(1000L, e.fetchedAt)
        // 裁到 1：刚访问的 BV1 留下
        dao.prune(1)
        assertNotNull(dao.get("BV1:1"))
        assertNull(dao.get("BV2:2"))
    }

}
