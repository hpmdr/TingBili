package cn.debubu.tingbili.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import cn.debubu.tingbili.core.data.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 横屏 v4 盘面 Compose UI 测试（Robolectric）：播放中央无钮（仅轴点）/ 暂停中央钮直恢 /
 * 盘面其余点展开 / 中央触控分区 / 展开横条无上下首 / 环进度值同步 / 加载优先 /
 * 自定义动作两态取舍 / 模态禁交互 / 无曲目。慢转与律动的像素运动不在 Robolectric 断言范围：
 * 仅测其状态门控节点（轴点/律动层存在性）与政策纯函数（LandscapeMiniBlobPolicyTest），如实标注。
 * mainClock 关闭自动推进：播放态慢转/律动为持续动画，自动推进会让 waitForIdle 不收敛；
 * 形变落定统一 advanceTimeBy 到位后断言。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LandscapeMiniBlobTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun disableClockAutoAdvance() {
        composeTestRule.mainClock.autoAdvance = false
    }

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
        composeTestRule.mainClock.advanceTimeBy(400)
        assertTrue(expanded)
        composeTestRule.onNodeWithTag("miniPlayerBar").assertExists()
    }

    @Test
    fun `playing collapsed has no center button only spindle`() {
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = true,
                    isLoading = false,
                    positionMs = 30_000L,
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
        // 播放态：中央无按钮节点、仅静态轴点装饰；律动层在场（像素运动不测，仅门控）
        composeTestRule.onNodeWithTag("landscapeMiniCenterPlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("landscapeMiniSpindle").assertExists()
        composeTestRule.onNodeWithTag("landscapeMiniDiscPulse").assertExists()
        // 播放态动作集不挂播停（暂停收敛到展开条，防误导）
        val labels = customActionLabels("landscapeMiniBlob")
        assertFalse(labels.contains("播放/暂停"))
        assertFalse(labels.contains("暂停时播放"))
        assertTrue(labels.contains("展开迷你播放器"))
        assertTrue(labels.contains("上移一档"))
        assertTrue(labels.contains("下移一档"))
    }

    @Test
    fun `paused center button toggles play without expanding`() {
        var toggleCount = 0
        var expanded by mutableStateOf(false)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = false,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = { toggleCount++ },
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                )
            }
        }
        composeTestRule.onNodeWithTag("landscapeMiniCenterPlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("landscapeMiniSpindle").assertDoesNotExist()
        composeTestRule.onNodeWithTag("landscapeMiniCenterPlay").performClick()
        composeTestRule.mainClock.advanceTimeBy(100)
        assertEquals(1, toggleCount)
        assertFalse(expanded)
        // 暂停态动作集含恢复语义
        assertTrue(customActionLabels("landscapeMiniBlob").contains("暂停时播放"))
    }

    @Test
    fun `paused center touch toggles and off-center touch expands`() {
        var toggleCount = 0
        var expanded by mutableStateOf(false)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = false,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = { toggleCount++ },
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                )
            }
        }
        // 中央触控（真实 pointer 路径）：直恢且不展开
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performTouchInput { click(center) }
        composeTestRule.mainClock.advanceTimeBy(100)
        assertEquals(1, toggleCount)
        assertFalse(expanded)
        // 盘面其余区域（左上角，距心远超 48dp 热区半径）：展开且不播停
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performTouchInput { click(Offset(4f, 4f)) }
        composeTestRule.mainClock.advanceTimeBy(100)
        assertTrue(expanded)
        assertEquals(1, toggleCount)
    }

    @Test
    fun `ring progress reflects position ratio and loading takes precedence`() {
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = false,
                    isLoading = true,
                    positionMs = 30_000L,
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
        // 进度语义只挂外层盘面节点一处（值 = currentPosition/duration = 0.5）；环层清语义无进度属性
        val rangeInfo = composeTestRule.onNodeWithTag("landscapeMiniBlob", useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0.5f, rangeInfo.current, 0.0001f)
        assertEquals(0f..1f, rangeInfo.range)
        composeTestRule.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.5f, 0f..1f)))
            .assertCountEquals(1)
        assertThrows(Throwable::class.java) {
            composeTestRule.onNodeWithTag("landscapeMiniBlobProgress", useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[SemanticsProperties.ProgressBarRangeInfo]
        }
        // 加载优先：中央加载圈、不出暂停播放钮、不出律动层；加载模板不挂恢复动作
        composeTestRule.onNodeWithTag("landscapeMiniBlobLoading").assertExists()
        composeTestRule.onNodeWithTag("landscapeMiniCenterPlay").assertDoesNotExist()
        composeTestRule.onNodeWithTag("landscapeMiniDiscPulse").assertDoesNotExist()
        val loadingLabels = customActionLabels("landscapeMiniBlob")
        assertFalse(loadingLabels.contains("暂停时播放"))
        assertFalse(loadingLabels.contains("播放/暂停"))
        assertTrue(loadingLabels.contains("展开迷你播放器"))
    }

    @Test
    fun `expanded bar has no prev next buttons`() {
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
        composeTestRule.onNodeWithTag("miniPlayerBar").assertExists()
        // 全站一致：展开横条只有播停，不加上下首
        composeTestRule.onNodeWithContentDescription("上一首").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("下一首").assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("暂停").assertExists()
    }

    @Test
    fun `blob sub-slop jitter counts as tap per spec`() {
        // 规格：位移未过 touchSlop 抬手判点按（播放态整盘点按=展开；暂停态中心点按走直恢见专门用例）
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
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performTouchInput {
            swipe(
                start = center,
                end = center.copy(y = center.y - 4f),
                durationMillis = 100,
            )
        }
        composeTestRule.mainClock.advanceTimeBy(100)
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
        composeTestRule.mainClock.advanceTimeBy(400)
        assertTrue("向上拖动应减小 fraction，实际=$fraction", fraction < 0.65f)
        // 落点须落在 1/8 吸附档上（snap 由政策在松手时写入）
        val eighths = fraction / LANDSCAPE_BLOB_SNAP_STEP_FRACTION
        assertEquals(eighths, eighths.toInt().toFloat(), 0.001f)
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
        // 模态期间强制显示盘面（非展开条），且动作全部拒执行；hoist 的 expanded 不被改写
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
        composeTestRule.mainClock.advanceTimeBy(400)
        assertFalse(expanded)
        composeTestRule.onNodeWithTag("landscapeMiniBlob").assertIsDisplayed()
    }

    @Test
    fun `expanded height equals intrinsic height at 1x`() {
        // 1x：终高 = 不限高固有高（容器高等于条高，非形变受限高）。本用例独立 setContent 一次。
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
        composeTestRule.mainClock.advanceTimeBy(100)
        val expandedBounds1x = composeTestRule.onNodeWithTag("landscapeMiniExpanded")
            .fetchSemanticsNode().boundsInWindow
        val barBounds1x = composeTestRule.onNodeWithTag("miniPlayerBar")
            .fetchSemanticsNode().boundsInWindow
        // 固有高构成（Robolectric 测量口径，密度 1）：顶 padding 8 + 内容行 72 + 间隔 4 + 进度线 3 = 87。
        // 内容行 72 = MiniPlayerBar Row(IntrinsicSize.Max) 的文本列固有高（标题 maxLines=2 按 minWidth 查询触上限 2 行
        // 与章节行各含 fontPadding 合计 72）超过封面 63 下限，故行取 72 而非 63；旧「78」名义值（8+63+4+3）假设文本列
        // 固有高 ≤63（真机 fontPadding=false 口径下成立），在本测试测量口径下作废——审查 P1-1 硬要求是终高=不限高固有高
        // （且与条自身 bounds 等高，下行等值断言），不是终高必须为 78。
        assertEquals(87f, expandedBounds1x.height, 0.01f)
        assertEquals(barBounds1x.height, expandedBounds1x.height, 0.01f)
    }

    @Test
    fun `expanded height grows beyond 1x intrinsic at 2x font without clipping`() {
        // 2x 字体独立用例（各自 Activity/setContent 只设一次；不与 1x 用例同测内二次 setContent）。
        // 本会话执行环境不可实测 2x 确切固有高数值，故以等值关系 + 下界 + 包裹包含断言替代单值等值：
        // 终高 == 条自身实测固有高（不限高测量回写）且 >87、播控节点完整落入终高 bounds（不裁切）。
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 1f, fontScale = 2f)) {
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
        }
        composeTestRule.mainClock.advanceTimeBy(100)
        val expandedBounds2x = composeTestRule.onNodeWithTag("landscapeMiniExpanded")
            .fetchSemanticsNode().boundsInWindow
        val barBounds2x = composeTestRule.onNodeWithTag("miniPlayerBar")
            .fetchSemanticsNode().boundsInWindow
        assertTrue("2x 终高应大于 1x 固有高 87，实际=${expandedBounds2x.height}", expandedBounds2x.height > 87f)
        assertEquals(barBounds2x.height, expandedBounds2x.height, 0.01f)
        val toggleBounds = composeTestRule.onNodeWithContentDescription("暂停")
            .fetchSemanticsNode().boundsInWindow
        assertTrue(toggleBounds.top >= expandedBounds2x.top)
        assertTrue(toggleBounds.bottom <= expandedBounds2x.bottom)
        val progressBounds = composeTestRule.onNodeWithTag("miniProgress")
            .fetchSemanticsNode().boundsInWindow
        assertTrue(progressBounds.top >= expandedBounds2x.top)
        assertTrue(progressBounds.bottom <= expandedBounds2x.bottom + 0.01f)
    }

    @Test
    fun `modal touch input produces zero toggle and zero expand`() {
        var toggleCount = 0
        var expanded by mutableStateOf(false)
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize()) {
                LandscapeMiniBlobContent(
                    track = demoTrack(),
                    isPlaying = false,
                    isLoading = false,
                    positionMs = 0L,
                    durationMs = 60_000L,
                    onToggle = { toggleCount++ },
                    onOpen = {},
                    fractionY = 0.65f,
                    onFractionYChange = {},
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    modalSheetCount = 1,
                )
            }
        }
        // 模态期中央钮子节点语义已清除：无「播放」desc 节点
        composeTestRule.onNodeWithContentDescription("播放").assertDoesNotExist()
        // 真实触控：点中央与点盘面角落均零回调（不播停、不展开）
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performTouchInput { click(center) }
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performTouchInput { click(Offset(4f, 4f)) }
        composeTestRule.mainClock.advanceTimeBy(100)
        assertEquals(0, toggleCount)
        assertFalse(expanded)
    }

    @Test
    fun `morph reversal collapse during expand and expand during shrink`() {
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
        // 展开途中（p 约半程后横条已组合）：点收起钮折返，第二次目标（收起）达成
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performClick()
        composeTestRule.mainClock.advanceTimeBy(200)
        assertTrue(expanded)
        composeTestRule.onNodeWithContentDescription("收起迷你播放器").performClick()
        composeTestRule.mainClock.advanceTimeBy(400)
        assertFalse(expanded)
        composeTestRule.onNodeWithTag("landscapeMiniBlob").assertIsDisplayed()
        // 收起途中：按 P2-c 选型，横条相位（p>0.4）盘面层不组合、盘面触控入口本就不存在；
        // 该相位的折返入口是横条面本身（MiniPlayerBar onOpen 形变守卫：收起途中点条面→展开，p<0.4 盘面相位再走盘面点按）。
        // 故在收起刚开始（横条仍组合）点条面折返，第二次目标（展开）达成——不断言 morphing 期盘面节点在场。
        composeTestRule.onNodeWithTag("landscapeMiniBlob").performClick()
        composeTestRule.mainClock.advanceTimeBy(400)
        assertTrue(expanded)
        composeTestRule.onNodeWithContentDescription("收起迷你播放器").performClick()
        // 窗口探针（确定性、不依赖单点动画时刻）：逐帧推进并在每帧探查——横条节点存在（p>0.4 组合阈值）
        // ∧ 条宽已收缩至落定宽 272dp 之下（p<1、确处 animating）两条件同真即守卫窗口
        // （morphAnimating&&!effectiveExpanded 分支，收起 240ms 内约前 90ms）。窗口内真实触控点条面中央
        // （文本区，非播控钮/收起钮命中区），命中即折返；未命中则下一帧重试，至多 12 帧。
        // 背景：单点时刻点击两轮均失败于 assertTrue(expanded) 本身——要么动画首帧 startTime 使 p 仍为 1.0
        // 落 else 吞点击，要么推进过量越过 p>0.4 窗口；探针以节点实测 bounds 替代时刻猜测。
        composeTestRule.mainClock.advanceTimeByFrame()
        var probeAttempts = 0
        while (!expanded && probeAttempts < 12) {
            composeTestRule.mainClock.advanceTimeByFrame()
            probeAttempts++
            val barBounds = runCatching {
                composeTestRule.onNodeWithTag("miniPlayerBar")
                    .fetchSemanticsNode().boundsInWindow
            }.getOrNull() ?: continue
            if (barBounds.width >= 271f) continue
            composeTestRule.onNodeWithTag("miniPlayerBar").performTouchInput { click(center) }
        }
        composeTestRule.mainClock.advanceTimeBy(400)
        assertTrue(expanded)
        composeTestRule.onNodeWithTag("miniPlayerBar").assertExists()
        // 折返后落定态 bounds 为展开尺寸：容器宽 >76 盘面宽且容器高等于条固有高
        val settledBarBounds = composeTestRule.onNodeWithTag("miniPlayerBar")
            .fetchSemanticsNode().boundsInWindow
        val settledExpandedBounds = composeTestRule.onNodeWithTag("landscapeMiniExpanded")
            .fetchSemanticsNode().boundsInWindow
        assertTrue(
            "折返后容器宽应为展开宽（>76），实际=${settledExpandedBounds.width}",
            settledExpandedBounds.width > 76f,
        )
        assertEquals(settledBarBounds.height, settledExpandedBounds.height, 0.01f)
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
