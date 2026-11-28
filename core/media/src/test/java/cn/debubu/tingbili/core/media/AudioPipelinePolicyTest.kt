package cn.debubu.tingbili.core.media

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * AudioPipelinePolicy 单测：倍速能力运行时判定 + 开关镜像（prefs 真 DataStore）。
 *
 * 关键语义（2026-11 调研修正）：DSP 接管时**不预先拒绝**倍速，而是真发一次再回读实际生效速度。
 * 回读对得上=本机 HAL 支持 offload 变速，放行；对不上=静默丢弃，回 1.0x 并报不支持。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AudioPipelinePolicyTest {

    /**
     * [appliedSpeed] 模拟 HAL 行为：默认接受请求值（支持 offload 变速的高通机）；
     * 设成固定 1f 即模拟"静默丢弃变速请求"的机型。
     */
    class FakeTransport(
        private val acceptsSpeedChange: Boolean = true,
        private val onSpeedRead: () -> Unit = {},
    ) : PlayerHandle {
        var speed = 1f
        override val currentPlaybackSpeed: Float
            get() {
                onSpeedRead()
                return if (acceptsSpeedChange) speed else 1f
            }
        override val currentPosition: Long get() = 0L
        override val duration: Long get() = 0L
        override val isPlaying: Boolean get() = false
        override var repeatMode: Int = Player.REPEAT_MODE_OFF
        override val currentMediaItemIndex: Int get() = 0
        override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMs: Long) {}
        override fun replaceMediaItem(index: Int, item: MediaItem) {}
        override fun addMediaItem(index: Int, item: MediaItem) {}
        override fun removeMediaItem(index: Int) {}
        override fun prepare() {}
        override fun play() {}
        override fun pause() {}
        override fun seekTo(positionMs: Long) {}
        override fun setPlaybackSpeed(speed: Float) { this.speed = speed }
        override fun addListener(listener: Player.Listener) {}
        override fun release() {}
    }

    class FakeListener(var speed: Float = 1f) : AudioPipelinePolicy.Listener {
        var resets = 0
        override fun currentSpeed(): Float = speed
        override fun onSpeedResetTo1x() { resets++; speed = 1f }
    }

    private lateinit var prefs: PreferencesRepository
    private lateinit var listener: FakeListener

    private fun context(): Context = ApplicationProvider.getApplicationContext()

    private fun newPrefs(): PreferencesRepository {
        val file = context().preferencesDataStoreFile("test_audio_prefs_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val ds = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { file },
        )
        return PreferencesRepository(ds)
    }

    @Before
    fun setUp() {
        prefs = newPrefs()
        listener = FakeListener()
        // 粘性标记是 object 单例，跨用例会残留；每例从"本轨尚未接管"开始
        AudioPipelineMonitor.resetTrackState()
    }

    @Test
    fun `offload off allows speed`() = runTest {
        val transport = FakeTransport()
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(false)
        runCurrent()
        val r = policy.requestSpeed(1.5f)
        assertTrue(r is AudioPipelinePolicy.SpeedResult.Applied)
        assertEquals(1.5f, (r as AudioPipelinePolicy.SpeedResult.Applied).speed)
        assertEquals(1.5f, transport.speed, 0.001f)
        // 持久化由 PlayerManager 负责（策略层只动播放器），这里不该写盘
        policy.release()
    }

    /** 本机 HAL 接受 offload 变速：放行，不再一刀切拒绝（这就是本次修正的核心）。 */
    @Test
    fun `offload engaged allows speed when hal accepts it`() = runTest {
        val transport = FakeTransport(acceptsSpeedChange = true)
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        runCurrent()
        assertTrue(policy.offloadEnabled)

        val r = policy.requestSpeed(1.5f)
        assertTrue(r is AudioPipelinePolicy.SpeedResult.Applied)
        assertEquals(1.5f, transport.speed, 0.001f)
        assertEquals(true, AudioPipelineMonitor.offloadSpeedSupported.value)
        policy.release()
    }

    /**
     * 本机 HAL 静默丢弃变速：回读对不上 → 播放器回真实速度、报不支持。
     * **铁律**：绝不改写用户偏好——盘上的 speed 必须原样保留，否则用户会莫名丢失设置。
     */
    @Test
    fun `offload engaged rejects speed when hal silently drops it`() = runTest {
        val transport = FakeTransport(acceptsSpeedChange = false)
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        prefs.setSpeed(1.5f) // 用户此前的偏好
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        runCurrent()

        val r = policy.requestSpeed(2f)
        assertTrue(r is AudioPipelinePolicy.SpeedResult.UnsupportedByOffload)
        assertEquals(1f, transport.speed, 0.001f)
        assertEquals(false, AudioPipelineMonitor.offloadSpeedSupported.value)
        assertEquals(1, listener.resets)
        // 用户偏好未被改写
        assertEquals(1.5f, prefs.speed.first(), 0.001f)
        policy.release()
    }

    /**
     * 高通机型回归：sleeping 只在缓冲满时短暂为真，随后回落 false，但音频仍在 DSP 里。
     * 此时仍要按"接管中"去实测，而不是只看瞬时值就放行。
     */
    @Test
    fun `sticky offload still applies verification after sleeping falls back`() = runTest {
        val transport = FakeTransport(acceptsSpeedChange = false)
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
        runCurrent()
        assertEquals(false, AudioPipelineMonitor.offloadSleeping.value)

        val r = policy.requestSpeed(1.25f)
        assertTrue(r is AudioPipelinePolicy.SpeedResult.UnsupportedByOffload)
        assertEquals(1f, transport.speed, 0.001f)
        policy.release()
    }

    /** 真正回落 CPU（解码器换了 → onDecoderInitialized 清粘性）后倍速直接可用，不做回读验证 */
    @Test
    fun `cpu fallback clears sticky and allows speed`() = runTest {
        val transport = FakeTransport(acceptsSpeedChange = false)
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        AudioPipelineMonitor.onDecoderInitialized("c2.android.aac.decoder")
        runCurrent()
        val r = policy.requestSpeed(1.25f)
        assertTrue(r is AudioPipelinePolicy.SpeedResult.Applied)
        assertEquals(1.25f, transport.speed, 0.001f)
        policy.release()
    }

    @Test
    fun `offload on but fallback allows speed`() = runTest {
        val transport = FakeTransport(acceptsSpeedChange = false)
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
        runCurrent()
        assertTrue(policy.offloadEnabled)
        val r = policy.requestSpeed(1.5f)
        assertTrue(r is AudioPipelinePolicy.SpeedResult.Applied)
        assertEquals(1.5f, transport.speed, 0.001f)
        policy.release()
    }

    /** DSP 接管瞬间：本机吃不下变速 → 播放器回 1.0x，但盘上用户偏好保留 */
    @Test
    fun `offload on resets playing speed to 1x when hal drops it`() = runTest {
        listener.speed = 2f
        val transport = FakeTransport(acceptsSpeedChange = false)
        transport.speed = 2f
        prefs.setSpeed(2f) // 用户偏好 2x
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        runCurrent()
        assertEquals(1f, transport.speed, 0.001f)
        assertEquals(1, listener.resets)
        policy.release()
        // 偏好不被改写：播到支持变速的格式还能回到 2x
        assertEquals(2f, prefs.speed.first(), 0.001f)
    }

    /** DSP 接管瞬间：支持变速的机型保留用户选的倍速，不要无故重置 */
    @Test
    fun `offload on keeps playing speed when hal supports it`() = runTest {
        listener.speed = 2f
        val transport = FakeTransport(acceptsSpeedChange = true)
        transport.speed = 2f
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        runCurrent()
        assertEquals(2f, transport.speed, 0.001f)
        assertEquals(0, listener.resets)
        policy.release()
    }

    @Test
    fun `offload on without engage does not reset speed`() = runTest {
        listener.speed = 2f
        val transport = FakeTransport(acceptsSpeedChange = false)
        transport.speed = 2f
        prefs.setSpeed(2f)
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
        runCurrent()
        assertEquals(2f, transport.speed, 0.001f)
        assertEquals(0, listener.resets)
        policy.release()
        assertEquals(2f, prefs.speed.first(), 0.001f)
    }

    /** 判定结果要缓存：确认支持后，后续变速不再回读，切歌过渡期也不会误判 */
    @Test
    fun `capability is cached so later speed changes skip verification`() = runTest {
        var reads = 0
        val transport = FakeTransport(acceptsSpeedChange = true, onSpeedRead = { reads++ })
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        runCurrent()

        assertTrue(policy.requestSpeed(1.25f) is AudioPipelinePolicy.SpeedResult.Applied)
        val afterFirst = reads
        assertTrue(afterFirst > 0)
        assertTrue(policy.requestSpeed(1.5f) is AudioPipelinePolicy.SpeedResult.Applied)
        // 第二次点击走缓存，不再回读
        assertEquals(afterFirst, reads)
        policy.release()
    }

    @Test
    fun `speed is clamped`() = runTest {
        val transport = FakeTransport()
        val policy = AudioPipelinePolicy(prefs, transport, verifyPollIntervalMs = 0)
        policy.attach(this, listener)
        prefs.setAudioOffload(false)
        runCurrent()
        assertEquals(3f, (policy.requestSpeed(5f) as AudioPipelinePolicy.SpeedResult.Applied).speed)
        assertEquals(0.5f, (policy.requestSpeed(0.1f) as AudioPipelinePolicy.SpeedResult.Applied).speed)
        policy.release()
    }
}
