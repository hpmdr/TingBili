package cn.debubu.tingbili.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import cn.debubu.tingbili.core.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 横屏贴边坨 Compose UI 测试（Robolectric）：点按展开、未过阈值微抖按规格§8.2/§9.2判点按、
 * 纵拖落点回调、自定义语音动作（展开/收起/播放暂停/上移/下移）、模态计数禁交互、无曲目不组合。
 * 真实吸附动画时长/手感不硬凑：落点档位由 LandscapeMiniBlobPolicyTest 纯函数覆盖。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LandscapeMiniBlobTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun demoTrack() = Track(
        bvid = "BV1xx",
        cid = 1L,
        title = "P1 · 测试章节",
        author = "测试UP",
        cover = "",
        durationMs = 60_000L,
        subtitleUrl = null,
        pageCount = 3,
        videoTitle = "测试书籍",
        pageIndex = 1
    )

    private fun customActionLabels(tag: String): List<String> =
        composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
            .map { it.label }

    private fun invokeCustomAction(tag: String, label: String): Boolean {
        val action = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
            .first { it.label == label }
        return action.action()
    }

    @Test
    fun `blob tap expands to bar`() {
        var expanded by mutableStateOf(false)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = true,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                )
            }
        }
        composeTestRule.onNodeWithTag("landscapeMiniBlob").assertIsDisplayed()
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performClick()
        composeTestRule.waitForIdle()
        assertTrue(expanded)
        composeTestRule.onNodeWithTag("miniPlayerBar").assertExists()
    }

    @Test
    fun `blob sub-slop jitter counts as tap per spec`() {
        // 规格 §8.2/§9.2：位移未过 touchSlop 抬手判点按（微抖不进入拖动态、不被当作拖动落点）
        var expanded by mutableStateOf(false)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = false,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                )
            }
        }
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performTouchInput {
            swipe(
                start = center,
                end = center.copy(y = center.y - 4f),
                durationMillis = 100,
            )
        }
        composeTestRule.waitForIdle()
        assertTrue(expanded)
    }

    @Test
    fun `blob vertical drag reports snapped fraction`() {
        var fraction by mutableFloatStateOf(0.65f)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = true,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = fraction,
                    onFractionYChange = { fraction = it },
                    expanded = false,
                    onExpandedChange = {},
                )
            }
        }
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performTouchInput {
            swipe(
                start = center,
                end = center.copy(y = center.y - 400f),
                durationMillis = 300,
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(1000)
        assertTrue("向上拖动应减小 fraction，实际=$fraction", fraction < 0.65f)
        // 落点须落在 1/8 吸附档上（snap 由政策在松手时写入）
        val eighths = fraction / LANDSCAPE_BLOB_SNAP_STEP_FRACTION
        assertEquals(eighths, eighths.toInt().toFloat(), 0.001f)
    }

    @Test
    fun `collapsed blob exposes custom accessibility actions`() {
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = true,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = false,
                    onExpandedChange = {},
                )
            }
        }
        val labels = customActionLabels("landscapeMiniBlob")
        assertTrue(labels.contains("展开迷你播放器"))
        assertTrue(labels.contains("播放/暂停"))
        assertTrue(labels.contains("上移一档"))
        assertTrue(labels.contains("下移一档"))
    }

    @Test
    fun `expanded blob exposes collapse custom action`() {
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = true,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = true,
                    onExpandedChange = {},
                )
            }
        }
        val labels = customActionLabels("landscapeMiniExpanded")
        assertTrue(labels.contains("收起迷你播放器"))
        assertTrue(labels.contains("播放/暂停"))
        assertTrue(labels.contains("上移一档"))
        assertTrue(labels.contains("下移一档"))
    }

    @Test
    fun `move-up custom action steps fraction to previous tier`() {
        var fraction by mutableFloatStateOf(0.65f)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = true,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = fraction,
                    onFractionYChange = { fraction = it },
                    expanded = false,
                    onExpandedChange = {},
                )
            }
        }
        assertTrue(invokeCustomAction("landscapeMiniBlob", "上移一档"))
        // 0.65 先吸附 0.625，上移一档 = 0.5
        assertEquals(0.5f, fraction, 0.0001f)
    }

    @Test
    fun `modal count disables blob interaction and keeps hoisted expanded`() {
        var fraction by mutableFloatStateOf(0.65f)
        var expanded by mutableStateOf(true)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = true,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = fraction,
                    onFractionYChange = { fraction = it },
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    modalSheetCount = 1,
                )
            }
        }
        // 模态期间强制显示坨（非展开条），且动作全部拒执行；hoist 的 expanded 不被改写
        composeTestRule.onNodeWithTag("landscapeMiniBlob").assertIsDisplayed()
        assertFalse(invokeCustomAction("landscapeMiniBlob", "上移一档"))
        assertFalse(invokeCustomAction("landscapeMiniBlob", "展开迷你播放器"))
        assertEquals(0.65f, fraction, 0.0001f)
        assertTrue(expanded)
    }

    @Test
    fun `collapse button returns from expanded bar to blob`() {
        var expanded by mutableStateOf(true)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = true,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                )
            }
        }
        composeTestRule.onNodeWithContentDescription("收起迷你播放器").performClick()
        composeTestRule.waitForIdle()
        assertFalse(expanded)
        composeTestRule.onNodeWithTag("landscapeMiniBlob").assertIsDisplayed()
    }

    @Test
    fun `blob not composed without track`() {
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = null,
                    isPlaying = false,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    onToggle = {},
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = false,
                    onExpandedChange = {},
                )
            }
        }
        composeTestRule.onNodeWithTag("landscapeMiniBlob").assertDoesNotExist()
        composeTestRule.onNodeWithTag("landscapeMiniExpanded").assertDoesNotExist()
    }
}
