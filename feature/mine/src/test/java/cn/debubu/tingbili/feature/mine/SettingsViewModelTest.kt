package cn.debubu.tingbili.feature.mine

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.SweepStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var prefs: PreferencesRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.preferencesDataStoreFile("test_settings_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { file }
        )
        prefs = PreferencesRepository(dataStore)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test fun `set step persists`() = runTest(dispatcher) {
        val vm = SettingsViewModel(prefs)
        vm.setStep(30)
        advanceUntilIdle()
        assertEquals(30, prefs.stepSec.first())
    }

    @Test fun `subtitle scale persists and clamps`() = runTest(dispatcher) {
        val vm = SettingsViewModel(prefs)
        vm.setSubtitleScale(1.15f)
        advanceUntilIdle()
        assertEquals(1.15f, prefs.subtitleScale.first())
        vm.setSubtitleScale(99f)
        advanceUntilIdle()
        assertEquals(1.3f, prefs.subtitleScale.first())
    }

    @Test fun `subtitle effect settings default and persist with clamps`() = runTest(dispatcher) {
        assertEquals(33, prefs.fullscreenAnchorRatio.first())
        assertEquals(60, prefs.fullscreenFocusRadius.first())
        assertEquals(88, prefs.fullscreenScaleMin.first())
        assertEquals(115, prefs.fullscreenScaleMax.first())
        assertEquals(false, prefs.showAnchorLine.first())
        assertEquals(true, prefs.karaokeSweep.first())
        assertEquals(true, prefs.edgeFade.first())
        assertEquals(true, prefs.miniGradient.first())
        assertEquals(false, prefs.staticLyrics.first())

        val vm = SettingsViewModel(prefs)
        vm.setFullscreenAnchorRatio(45)
        vm.setFullscreenFocusRadius(55)
        vm.setFullscreenScaleMin(92)
        vm.setFullscreenScaleMax(125)
        vm.setShowAnchorLine(true)
        vm.setEdgeFade(false)
        vm.setMiniGradient(false)
        vm.setStaticLyrics(true)
        advanceUntilIdle()
        assertEquals(45, prefs.fullscreenAnchorRatio.first())
        assertEquals(55, prefs.fullscreenFocusRadius.first())
        assertEquals(92, prefs.fullscreenScaleMin.first())
        assertEquals(125, prefs.fullscreenScaleMax.first())
        assertEquals(true, prefs.showAnchorLine.first())
        assertEquals(false, prefs.edgeFade.first())
        assertEquals(false, prefs.miniGradient.first())
        assertEquals(true, prefs.staticLyrics.first())

        vm.setFullscreenAnchorRatio(99)
        vm.setFullscreenFocusRadius(200)
        vm.setFullscreenScaleMin(5)
        vm.setFullscreenScaleMax(5)
        advanceUntilIdle()
        assertEquals(55, prefs.fullscreenAnchorRatio.first())
        assertEquals(90, prefs.fullscreenFocusRadius.first())
        assertEquals(80, prefs.fullscreenScaleMin.first())
        assertEquals(100, prefs.fullscreenScaleMax.first())
    }

    @Test fun `playback mode derives from static and sweep prefs`() = runTest(dispatcher) {
        val vm = SettingsViewModel(prefs)
        // WhileSubscribed 无订阅不启动：后台 collect 激活。
        backgroundScope.launch { vm.playbackMode.collect {} }
        advanceUntilIdle()
        // 默认：扫光开 + 静态关 = 完整。
        assertEquals(SubtitlePlaybackMode.FULL, vm.playbackMode.value)
        vm.setPlaybackMode(SubtitlePlaybackMode.BALANCED)
        advanceUntilIdle()
        assertEquals(SubtitlePlaybackMode.BALANCED, vm.playbackMode.value)
        assertEquals(false, prefs.karaokeSweep.first())
        assertEquals(false, prefs.staticLyrics.first())
        // 进省电只置 static 位，sweep 原值保留，退出自动回到均衡。
        vm.setPlaybackMode(SubtitlePlaybackMode.POWER_SAVER)
        advanceUntilIdle()
        assertEquals(SubtitlePlaybackMode.POWER_SAVER, vm.playbackMode.value)
        assertEquals(true, prefs.staticLyrics.first())
        assertEquals(false, prefs.karaokeSweep.first())
        // 退出省电：sweep 原值保留，直接回到之前档。
        vm.setPlaybackMode(SubtitlePlaybackMode.BALANCED)
        advanceUntilIdle()
        assertEquals(SubtitlePlaybackMode.BALANCED, vm.playbackMode.value)
        assertEquals(false, prefs.karaokeSweep.first())
        assertEquals(false, prefs.staticLyrics.first())
        vm.setPlaybackMode(SubtitlePlaybackMode.FULL)
        advanceUntilIdle()
        assertEquals(SubtitlePlaybackMode.FULL, vm.playbackMode.value)
        assertEquals(true, prefs.karaokeSweep.first())
        assertEquals(false, prefs.staticLyrics.first())
        // 渐变不再参与推导：老 ECO 值（渐变关）不影响档位。
        prefs.setMiniGradient(false)
        advanceUntilIdle()
        assertEquals(SubtitlePlaybackMode.FULL, vm.playbackMode.value)
    }

    @Test fun `sweep style defaults classic and persists`() = runTest(dispatcher) {
        assertEquals(SweepStyle.CLASSIC, prefs.sweepStyle.first())
        val vm = SettingsViewModel(prefs)
        backgroundScope.launch { vm.sweepStyle.collect {} }
        advanceUntilIdle()
        vm.setSweepStyle(SweepStyle.BRIGHT)
        advanceUntilIdle()
        assertEquals(SweepStyle.BRIGHT, prefs.sweepStyle.first())
        assertEquals(SweepStyle.BRIGHT, vm.sweepStyle.value)
        vm.setSweepStyle(SweepStyle.CLASSIC)
        advanceUntilIdle()
        assertEquals(SweepStyle.CLASSIC, prefs.sweepStyle.first())
    }

    @Test fun `step sheet draft opens clamped and apply persists`() = runTest(dispatcher) {
        val vm = SettingsViewModel(prefs)
        vm.openStepSheet(99)
        assertEquals(true, vm.showStepSheet)
        assertEquals(60, vm.stepDraft)
        vm.stepDraft = 25
        vm.applyStepDraft()
        advanceUntilIdle()
        assertEquals(false, vm.showStepSheet)
        assertEquals(25, prefs.stepSec.first())

        vm.openStepSheet(1)
        assertEquals(5, vm.stepDraft)
        vm.closeStepSheet()
        assertEquals(false, vm.showStepSheet)
    }

    @Test fun `step coerced in range 5 to 60`() = runTest(dispatcher) {
        val vm = SettingsViewModel(prefs)
        vm.setStep(100)
        advanceUntilIdle()
        assertEquals(60, prefs.stepSec.first())
        vm.setStep(1)
        advanceUntilIdle()
        assertEquals(5, prefs.stepSec.first())
    }

    @Test fun `cover display mode and single part exception persist`() = runTest(dispatcher) {
        val vm = SettingsViewModel(prefs)
        vm.setCoverDisplayMode(CoverDisplayMode.FIRST_FRAME)
        vm.setSinglePartUsesBvCover(false)
        advanceUntilIdle()
        assertEquals(CoverDisplayMode.FIRST_FRAME, prefs.coverDisplayMode.first())
        assertEquals(false, prefs.singlePartUsesBvCover.first())
    }

    @Test fun `show queue number persists and defaults on`() = runTest(dispatcher) {
        assertEquals(true, prefs.showQueueNumber.first())
        val vm = SettingsViewModel(prefs)
        vm.setShowQueueNumber(false)
        advanceUntilIdle()
        assertEquals(false, prefs.showQueueNumber.first())
    }

    @Test fun `keep screen on in player persists and defaults off`() = runTest(dispatcher) {
        assertEquals(false, prefs.keepScreenOnInPlayer.first())
        val vm = SettingsViewModel(prefs)
        vm.setKeepScreenOnInPlayer(true)
        advanceUntilIdle()
        assertEquals(true, prefs.keepScreenOnInPlayer.first())
    }

    @Test fun `sleep finish chapter persists`() = runTest(dispatcher) {
        val vm = SettingsViewModel(prefs)
        vm.setSleepFinishChapter(true)
        advanceUntilIdle()
        assertEquals(true, prefs.sleepFinishChapter.first())
    }

    @Test fun `audio quality persists and coerces unknown`() = runTest(dispatcher) {
        val vm = SettingsViewModel(prefs)
        assertEquals(30232, prefs.audioQuality.first())
        vm.setAudioQuality(30280)
        advanceUntilIdle()
        assertEquals(30280, prefs.audioQuality.first())
        vm.setAudioQuality(99999)
        advanceUntilIdle()
        assertEquals(30232, prefs.audioQuality.first())
    }
}
