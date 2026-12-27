package cn.debubu.tingbili.feature.mine

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.WebViewClient
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cn.debubu.tingbili.core.ui.component.SheetOverlayHost
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import org.json.JSONObject

/**
 * 极验滑块弹窗：HTML/JS 移植自 PiliPlus（geetest_webview_dialog.dart），
 * 只把 flutter 桥换成 Android addJavascriptInterface，其余一字不改。
 * 成功回传 validate/seccode/challenge；关闭/失败走 onCancel。
 */
// 极验滑块页本身由 JS 驱动，必须开 JS；加固方案见 docs/FIX_PLAN.md F3a（域名白名单 + bridge token + 混合内容降级）
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GeetestDialog(
    gt: String,
    challenge: String,
    onSuccess: (validate: String, seccode: String, challenge: String) -> Unit,
    onCancel: () -> Unit,
) {
    var error by remember { mutableStateOf<String?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val html = remember(gt, challenge) { buildGeetestHtml(gt, challenge) }

    // 与页面同窗口的居中弹层（无拖拽手柄）：标题与取消行固定，
    // 错误行 + WebView 共享剩余高度预算，WebView 高度按剩余空间自适应；
    // 极小窗/大字体/IME 挤压时中段可滚动兜底，取消按钮不被裁切。
    SheetOverlayHost(onDismiss = onCancel, centered = true, showHandle = false) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val boundedHeight = constraints.hasBoundedHeight
            val density = LocalDensity.current
            var errorHeightPx by remember { mutableIntStateOf(0) }
            val errorHeight = if (error == null) {
                0.dp
            } else {
                with(density) { errorHeightPx.toDp() }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = TingBiliDimens.space5,
                        vertical = TingBiliDimens.space4,
                    ),
            ) {
                Text(
                    text = "安全验证",
                    style = MaterialTheme.typography.titleLarge,
                )
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (boundedHeight) Modifier.weight(1f, fill = false) else Modifier),
                ) {
                    val webHeight = resolveGeetestWebHeight(
                        availableHeight = maxHeight,
                        errorHeight = errorHeight,
                        spacing = TingBiliDimens.space1,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxHeight)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        error?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { size -> errorHeightPx = size.height }
                                    .padding(top = TingBiliDimens.space1),
                            )
                        }
                        Spacer(Modifier.height(TingBiliDimens.space1))
                        var webView by remember { mutableStateOf<WebView?>(null) }
                        DisposableEffect(Unit) {
                            onDispose {
                                webView?.destroy()
                                webView = null
                            }
                        }
                        AndroidView(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(webHeight),
                            factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            // 照抄 PiliPlus：伪装成纯手机 Chrome（无 wv 标记），且与取票据时的 UA
                            // 保持完全一致，否则极验风控直接报“安全参数错误”
                            settings.userAgentString =
                                cn.debubu.tingbili.data.bilibili.auth.AuthRepository.BROWSER_UA
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = false
                            settings.databaseEnabled = false
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                            // 不再放行全部混合内容（REVIEW_REPORT F-07）：极验页只需 https 资源；
                            // 万一有兼容性诉求，COMPATIBILITY_MODE 仍按浏览器标准处理，而不是「总是允许」。
                            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            // 极验页不读本地文件、不加载 content://，关掉缩小攻击面
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webChromeClient = object : android.webkit.WebChromeClient() {
                                override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                                    Log.d(TAG, "console [${msg.messageLevel()}] ${msg.message()} @${msg.lineNumber()}")
                                    return true
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(
                                    view: WebView,
                                    request: android.webkit.WebResourceRequest,
                                    error: android.webkit.WebResourceError,
                                ) {
                                    Log.d(TAG, "page error url=${request.url} code=${error.errorCode}")
                                }

                                // 导航白名单（REVIEW_REPORT F-07）：只允许站内护照域，其余一律拦下，
                                // 防止页面被诱导跳出仍持有 Android 桥。
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: android.webkit.WebResourceRequest,
                                ): Boolean = !isAllowedGeeUrl(request.url)
                            }
                            android.webkit.CookieManager.getInstance()
                                .setAcceptThirdPartyCookies(this, false)
                            // 桥只接受一次有效结果：成功后的后续消息（含被注入内容伪造的 success）直接丢弃。
                            // 极验页由 loadDataWithBaseURL(passport) 承载、页面自身不跳转，导航另有白名单。
                            var bridgeConsumed = false
                            addJavascriptInterface(
                                GeeBridge { raw ->
                                    if (bridgeConsumed) {
                                        Log.w(TAG, "bridge ignored after consume")
                                        return@GeeBridge
                                    }
                                    mainHandler.post {
                                        handleGeeMessage(raw, onSuccess, onCancel) { error = it }
                                        bridgeConsumed = true
                                    }
                                },
                                "Android",
                            )
                            loadDataWithBaseURL("https://passport.bilibili.com", html, "text/html", "UTF-8", null)
                        }.also { webView = it }
                            },
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = TingBiliDimens.space2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "请完成滑块验证",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCancel) { Text("取消") }
                }
            }
        }
    }
}

private val GEETEST_WEB_MIN_HEIGHT = 140.dp
private val GEETEST_WEB_MAX_HEIGHT = 400.dp

/**
 * 极验 WebView 高度：按中段可用高度减去错误行与间距后的剩余空间自适应，
 * 限制在 140–400dp；高度不足时由外层滚动兜底（不再写死 148dp 预留）。
 */
internal fun resolveGeetestWebHeight(
    availableHeight: Dp,
    errorHeight: Dp,
    spacing: Dp,
): Dp = (availableHeight - errorHeight - spacing).coerceIn(
    GEETEST_WEB_MIN_HEIGHT,
    GEETEST_WEB_MAX_HEIGHT,
)

// 注意：构造参数绝不能与方法同名——Kotlin 里 onMessage(msg) 会优先解析成
// 方法自身的递归调用（而不是参数 lambda），之前因此 StackOverflow，桥直接死亡。
private class GeeBridge(private val onJsMessage: (String) -> Unit) {
    @JavascriptInterface
    fun onMessage(msg: String) {
        onJsMessage(msg)
    }
}

private const val TAG = "GeeDialog"

// 极验页与护照域：只允许这些 host 在弹窗内导航（REVIEW_REPORT F-07 的域名白名单）
private fun isAllowedGeeUrl(uri: android.net.Uri?): Boolean {
    val host = uri?.host?.lowercase() ?: return false
    return host == "passport.bilibili.com" || host.endsWith(".bilibili.com")
}

private fun handleGeeMessage(
    raw: String,
    onSuccess: (String, String, String) -> Unit,
    onCancel: () -> Unit,
    onError: (String) -> Unit,
) {
    // 只打长度与类型，票据内容不落日志
    Log.d(TAG, "bridge msg name=${raw.substringBefore(":")} len=${raw.length}")
    val name = raw.substringBefore(":")
    val payload = raw.substringAfter(":", "")
    when (name) {
        "success" -> try {
            val o = JSONObject(payload)
            onSuccess(
                o.optString("geetest_validate"),
                o.optString("geetest_seccode"),
                o.optString("geetest_challenge"),
            )
        } catch (_: Exception) {
            onError("验证结果解析失败，请重试")
        }
        "close" -> onCancel()
        else -> onError("验证码加载失败，请重试")
    }
}

/**
 * 极验初始化改用 gt.js + initGeetest（对标 biu，同 web 接口已验证可行）。
 * 之前照抄 PiliPlus 的 fullpage.js 方案，在 B 站当前下发的 challenge 上报“配置错误”；
 * fullpage 与 gt.js 是两代 SDK，challenge 只能配对能解析它的那一代。
 */
internal fun buildGeetestHtml(gt: String, challenge: String): String {
    // 注意：三引号内 $gt/$challenge 是 Kotlin 插值，其余 $ 一律转义成 ${'$'}
    return """
<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width"></head>
<style>#E{position:fixed;inset:0;display:flex;align-items:center;justify-content:center;color:red}</style>
<body><div id="E"></div>
<script>
R=(n,o)=>window.Android.onMessage(n+':'+JSON.stringify(o));
W=()=>{
if(typeof initGeetest!=="function"){E();return;}
initGeetest({gt:"$gt",challenge:"$challenge",offline:false,new_captcha:true,product:"bind",https:true},
function(c){
c.onReady(function(){c.verify();});
c.onSuccess(function(){var r=c.getValidate();
if(r&&typeof r!=="boolean"){R("success",r)}else{R("error","empty validate")}});
c.onError(function(e){R("error",JSON.stringify(e||"geetest error"));});
if(c.onClose){c.onClose(function(){R("close","")})}});};
E=()=>{document.getElementById("E").textContent="VERIFY_LOAD_FAIL";R("error","gt.js load failed")}
</script>
<script src="https://static.geetest.com/static/tools/gt.js" onload="W()" onerror="E()"></script>
</body></html>
""".trimIndent()
}
