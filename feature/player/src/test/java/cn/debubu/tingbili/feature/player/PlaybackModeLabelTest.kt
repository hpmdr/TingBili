package cn.debubu.tingbili.feature.player

import cn.debubu.tingbili.core.media.PlaybackMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 模式分段按钮文案与枚举一一对应，错位会让显示和实际行为相反。 */
class PlaybackModeLabelTest {
    @Test
    fun `labels match each mode`() {
        assertEquals("顺序播放", playbackModeLabel(PlaybackMode.SEQUENTIAL))
        assertEquals("随机播放", playbackModeLabel(PlaybackMode.SHUFFLE))
        assertEquals("单曲循环", playbackModeLabel(PlaybackMode.REPEAT_ONE))
    }

    @Test
    fun `short labels match each mode`() {
        assertEquals("章节", playbackModeShortLabel(PlaybackMode.SEQUENTIAL))
        assertEquals("随机", playbackModeShortLabel(PlaybackMode.SHUFFLE))
        assertEquals("单曲", playbackModeShortLabel(PlaybackMode.REPEAT_ONE))
    }

    @Test
    fun `codes round trip`() {
        PlaybackMode.entries.forEach { assertEquals(it, PlaybackMode.fromCode(it.code)) }
        assertEquals(PlaybackMode.SEQUENTIAL, PlaybackMode.fromCode(-1))
        assertEquals(PlaybackMode.SEQUENTIAL, PlaybackMode.fromCode(99))
    }
}
