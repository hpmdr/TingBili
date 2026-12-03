package cn.debubu.tingbili.core.ui.util

import android.content.Context
import android.content.Intent
import android.net.Uri

/** 按 BV 号拉起 B 站的结果：客户端 / 回退浏览器 / 都打不开。 */
enum class BiliOpenResult { APP, BROWSER, FAILED }

private const val BILI_PACKAGE = "tv.danmaku.bili"

/**
 * 按 BV 号拉起官方 B 站客户端并跳到视频页（bilibili://video/{BV}）。
 * 官方客户端未安装或拉起失败时回退浏览器网页，避免用户点了没反应。
 */
fun openInBiliApp(context: Context, bvid: String): BiliOpenResult {
    val bv = bvid.trim()
    if (bv.isEmpty()) return BiliOpenResult.FAILED
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("bilibili://video/$bv")).apply {
        setPackage(BILI_PACKAGE)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
        return BiliOpenResult.APP
    } catch (_: Exception) {
        // 未安装 / 被系统策略拦下：静默回退网页
    }
    return if (openUrlInBrowser(context, "https://www.bilibili.com/video/$bv")) {
        BiliOpenResult.BROWSER
    } else {
        BiliOpenResult.FAILED
    }
}
