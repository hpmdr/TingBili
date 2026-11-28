package cn.debubu.tingbili.core.media

import cn.debubu.tingbili.core.data.db.AudioQualityRecordDao
import cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 实测档的登记与落盘：标签要显示「实际生效档」，缓存直放时只能靠这里记下的历史。
 */
class AudioBitrateRegistryTest {

    class FakeDao : AudioQualityRecordDao {
        val map = ConcurrentHashMap<String, AudioQualityRecordEntity>()
        override suspend fun get(key: String): AudioQualityRecordEntity? = map[key]
        override suspend fun getAll(): List<AudioQualityRecordEntity> = map.values.toList()
        override suspend fun putAll(rows: List<AudioQualityRecordEntity>) {
            rows.forEach { map[it.key] = it }
        }
        override suspend fun pruneOverflow(keep: Int) {
            map.values.sortedByDescending { it.updatedAt }.drop(keep).map { it.key }
                .forEach { map.remove(it) }
        }
        override suspend fun clear() {
            map.clear()
        }
    }

    @After
    fun tearDown() {
        AudioBitrateRegistry.clear()
    }

    @Test
    fun `put records actual code and blanks pending`() {
        AudioBitrateRegistry.setPending("BV1", 1, 30251)
        assertEquals(30251, AudioBitrateRegistry.displayCodeOf("BV1", 1))
        AudioBitrateRegistry.put("BV1", 1, 448_000, 30250)
        // 真正加载后以实测为准，目标档作废
        assertEquals(30250, AudioBitrateRegistry.codeOf("BV1", 1))
        assertEquals(30250, AudioBitrateRegistry.displayCodeOf("BV1", 1))
        assertEquals(448, AudioBitrateRegistry.entryOf("BV1", 1)?.bandwidthKbps)
    }

    /** 档位 0 没有信息量，不得覆盖已有记录 */
    @Test
    fun `zero code does not overwrite previously recorded value`() {
        AudioBitrateRegistry.put("BV1", 1, 448_000, 30250)
        AudioBitrateRegistry.put("BV1", 1, 0, 0)
        assertEquals(30250, AudioBitrateRegistry.codeOf("BV1", 1))
    }

    /** restore 只填空缺，不覆盖本轮实测值 */
    @Test
    fun `restore does not overwrite live value`() {
        AudioBitrateRegistry.put("BV1", 1, 448_000, 30250)
        AudioBitrateRegistry.restore("BV1", 1, 30251, 1_200_000)
        assertEquals(30250, AudioBitrateRegistry.codeOf("BV1", 1))
    }

    @Test
    fun `restore fills empty slot`() {
        AudioBitrateRegistry.restore("BV1", 1, 30250, 448_000)
        assertEquals(30250, AudioBitrateRegistry.codeOf("BV1", 1))
    }

    @Test
    fun `unknown key returns null and does not fall back to any default`() {
        assertNull(AudioBitrateRegistry.displayCodeOf("BV1", 1))
        assertNull(AudioBitrateRegistry.codeOf("BV1", 1))
        assertNull(AudioBitrateRegistry.entryOf("BV1", 1)?.bandwidthKbps)
    }

    /** put 之后要真的落进记录表：这是「杀进程重启/缓存直放」时唯一还能说真话的依据 */
    @Test
    fun `put persists to record dao`() = runTest {
        val dao = FakeDao()
        AudioBitrateRegistry.attachPersistent(dao)
        AudioBitrateRegistry.put("BV1", 1, 448_000, 30250)
        // 直接驱动一次同步落盘，避免依赖后台协程的时序（并发跑测试时会被其他用例干扰）
        AudioBitrateRegistry.flushNow()
        val row = dao.map["BV1:1"]
        assertEquals(30250, row?.audioCode)
        assertEquals(448_000, row?.bandwidthBps)
    }

    /** 档位为 0 时不落盘：没有信息量，写进去只会污染记录 */
    @Test
    fun `unknown code is not persisted`() = runTest {
        val dao = FakeDao()
        AudioBitrateRegistry.attachPersistent(dao)
        AudioBitrateRegistry.put("BV1", 1, 0, 0)
        AudioBitrateRegistry.flushNow()
        assertEquals(null, dao.map["BV1:1"])
    }
}
