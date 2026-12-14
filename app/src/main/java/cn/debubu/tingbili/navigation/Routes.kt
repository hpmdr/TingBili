package cn.debubu.tingbili.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import kotlinx.serialization.Serializable

/** 主页 Tab 容器（带底栏） */
@Serializable
object MainTabsRoute

@Serializable
object HomeRoute

@Serializable
object FavoritesRoute

@Serializable
object HistoryRoute

/** 「我的」Tab：用户信息 + 外观/设置入口 */
@Serializable
object MeRoute

/** 二级页：外观设置（主题色 / UI 选项） */
@Serializable
object AppearanceRoute

/** 二级页：播放设置（步长 / 字幕字号入口 / 播放封面入口 / 睡眠偏好 / 解码 / 默认音质） */
@Serializable
object SettingsRoute

/** 二级页：存储与缓存（用量总览 / 分别清理 / 音频上限 / 全部清空，单页）。 */
@Serializable
object StorageRoute

/** 二级页：其他设置（图片格式 / 首页推荐词）。 */
@Serializable
object GeneralRoute

/** 三级页：B 站图片格式（其他设置 → 图片格式进入，唯一入口） */
@Serializable
object ImageFormatRoute

/** 三级页：首页推荐词（其他设置 → 推荐词进入，唯一入口） */
@Serializable
object HomeKeywordsRoute

/** 二级页：关于（版本信息 / 更新检查 / 版权与免责声明 / 项目链接） */
@Serializable
object AboutRoute

/** 二级页：备份与恢复（导出/导入收藏、历史、设置与登录账号） */
@Serializable
object BackupRoute

/** 二级页：默认音质（播放设置 → 默认音质进入，唯一入口） */
@Serializable
object QualityRoute

/** 二级页：播放封面（播放设置 → 播放封面进入，唯一入口：来源模式 + 单 P 子开关） */
@Serializable
object CoverSettingsRoute

/** 二级页：字幕（播放设置 → 字幕进入，唯一入口：四档字号 + 实时预览 + 滚动方式） */
@Serializable
object SubtitleSettingsRoute

/** 二级页：随机与循环（播放设置 → 随机与循环进入，唯一入口：两者耦合，必须同屏） */
@Serializable
object ShuffleRepeatSettingsRoute

/** 二级页：本机音频解码器实测列表（MediaCodecList 枚举，仅展示定位用） */
@Serializable
object AudioDecodersRoute

/** 二级页：B 站 Web 扫码登录 + Cookie 导入 */
@Serializable
object LoginRoute

@Serializable
object PlayerRoute

/** B站收藏总页（只读） */
@Serializable
object BiliFavoritesRoute

/** 我的页二级页:收藏夹详情 */
@Serializable
data class BiliFavDetailRoute(val mediaId: Long, val title: String = "")

/** 我的页二级页:B站历史 */
@Serializable
object BiliHistoryRoute

/** B站稍后再看（只读） */
@Serializable
object BiliToviewRoute

/** UP 主主页，携带 UP 的 mid */
@Serializable
data class UpSpaceRoute(val mid: Long)

/** 视频详情页路由，携带 BV 号 */
@Serializable
data class VideoDetailRoute(val bvid: String)

/**
 * BV 评论页路由（详情页右上角菜单进入）。
 * [aid] 是评论接口要的 oid；[title]/[upMid] 只用于评论页副标题与 UP 标。
 */
@Serializable
data class VideoCommentsRoute(
    val bvid: String,
    val aid: Long = 0L,
    val title: String = "",
    val upMid: Long = 0L,
)

/**
 * 楼中楼详情页路由（评论页预览盒/回复数进入，对 PiliPlus replyReply bottomSheet）。
 * [aid] 是评论接口要的 oid；[root] 是楼主 rpid；
 * [title]/[upMid] 只用于副标题与 UP 标。
 */
@Serializable
data class VideoCommentRepliesRoute(
    val aid: Long,
    val root: Long,
    val title: String = "",
    val upMid: Long = 0L,
)

/** 收藏夹详情页路由，携带收藏夹 id */
@Serializable
data class FavoriteFolderRoute(val folderId: Long)

/** BV 收藏缓存页路由，携带 BV 号 */
@Serializable
data class BvFavoriteRoute(val bvid: String)

/** 底部 4 个 Tab 在 HorizontalPager 里的页序号（顺序即底栏从左到右） */
fun mainTabPageOf(route: Any?): Int = when (route) {
    is FavoritesRoute -> 1
    is HistoryRoute -> 2
    is MeRoute -> 3
    else -> 0
}

/** 页序号 → Tab 路由（底栏选中态仍以路由表达，避免两套常量漂移） */
fun mainTabRouteOf(page: Int): Any = when (page) {
    1 -> FavoritesRoute
    2 -> HistoryRoute
    3 -> MeRoute
    else -> HomeRoute
}

/** 主页 4 Tab 的集合，用于判断是否显示底栏 */
fun isMainTabRoute(route: Any?): Boolean = when (route) {
    is HomeRoute, is FavoritesRoute, is HistoryRoute, is MeRoute, is MainTabsRoute -> true
    else -> false
}

/** 主页 Tab 的 destination 判定（底栏/迷你条显隐用）：4 个 Tab + 主容器都算主页，
 * 与 [isMainTabRoute] 同源，改 Tab 时两处一起改，不要在调用方手写 hasRoute 散装判断。 */
fun isMainTabDestination(destination: androidx.navigation.NavDestination?): Boolean =
    destination?.hierarchy?.any {
        it.hasRoute<HomeRoute>() ||
            it.hasRoute<FavoritesRoute>() ||
            it.hasRoute<HistoryRoute>() ||
            it.hasRoute<MeRoute>() ||
            it.hasRoute<MainTabsRoute>()
    } == true
