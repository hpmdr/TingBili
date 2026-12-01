package cn.debubu.tingbili.core.media

/**
 * 播放页的互斥播放模式（只属于当前队列，不是 App 级偏好）。
 *
 * - [SEQUENTIAL]：按列表顺序播，到队尾是否回头由全局 loopAfterListEnd 决定；
 * - [SHUFFLE]：随机播，具体方式（洗牌 / 纯随机）由 RandomPlayMode 决定；
 * - [REPEAT_ONE]：单曲循环，与随机互斥——选它就关随机。
 */
enum class PlaybackMode(val code: Int) {
    SEQUENTIAL(0),
    SHUFFLE(1),
    REPEAT_ONE(2),
    ;

    companion object {
        fun fromCode(code: Int): PlaybackMode =
            entries.firstOrNull { it.code == code } ?: SEQUENTIAL
    }
}
