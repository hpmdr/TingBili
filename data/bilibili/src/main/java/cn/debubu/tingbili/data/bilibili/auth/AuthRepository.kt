package cn.debubu.tingbili.data.bilibili.auth

import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Web 扫码登录状态机（对标 PiliPlus TV 码轮询语义，接口换成 Web 侧无需 app 签名） */
sealed interface QrStatus {
    /** 86101：未扫码 */
    data object Waiting : QrStatus
    /** 86090：已扫码未确认 */
    data object Scanned : QrStatus
    /** 86038：二维码过期 */
    data object Expired : QrStatus
    /** 0：扫码成功，带换 Cookie 的跳转地址 */
    data class Success(val redirectUrl: String, val refreshToken: String) : QrStatus
    data class Failed(val message: String) : QrStatus
}

data class QrData(val qrcodeKey: String, val url: String)

data class NavProfile(val uid: Long, val userName: String, val face: String, val isLogin: Boolean)

/**
 * B 站 Web 登录仓储：扫码二维码生成/轮询、跳转换 Cookie、nav 验态、Cookie 粘贴、退出。
 * 自带独立 OkHttp（不走共享 WbiInterceptor，避免递归与陈旧 Cookie 干扰）。
 */
// 单例：登录态靠内存 StateFlow 跨页面/拦截器共享，多实例会导致登录页成功了别处还显示未登录
@Singleton
open class AuthRepository @Inject constructor(
    private val json: Json,
    private val store: AuthStore,
    // 单测注入 StandardTestDispatcher；生产走 Dispatchers.IO（REVIEW_REPORT D-07）
    @Named(cn.debubu.tingbili.core.data.di.DISPATCHER_IO) private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    internal var passportBase: String = "https://passport.bilibili.com"
    internal var apiBase: String = "https://api.bilibili.com"
    internal var correspondBase: String = "https://www.bilibili.com"

    private val client = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _sessionFlow = MutableStateFlow<BiliSession?>(null)
    val sessionFlow: StateFlow<BiliSession?> = _sessionFlow.asStateFlow()

    /**
     * 登录态失效事件（只发一次/次）：任一需要登录的接口明确返回
     * [SESSION_EXPIRED_CODES]，或保活验出 nav 未登录，作废本地会话后发射。
     * UI 层订阅后提示用户重登（不自动跳页，避免打断播放）。
     */
    private val _sessionExpiredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpiredEvents: SharedFlow<Unit> = _sessionExpiredEvents.asSharedFlow()

    // F7：构造期不再同步读加密存储。首次建 MasterKey 实测 ≈786ms 主线程磁盘读（见 FIX_PLAN §7.1），
    // 改为后台加载：UI 收集 sessionFlow 自动刷新；网络拦截器用 awaitSession() 有界等待，避免首批请求丢 Cookie。
    private val sessionTouched = AtomicBoolean(false)
    private val loaded = CompletableDeferred<BiliSession?>()
    private val loadScope = CoroutineScope(SupervisorJob() + io)

    init {
        loadScope.launch {
            val restored = runCatching { store.load() }.getOrNull()
            // 加载期间可能已经登录/登出（save 的结果更权威），不要用启动读盘结果覆盖
            if (!sessionTouched.get()) _sessionFlow.value = restored
            loaded.complete(restored)
        }
    }

    /** 已读到内存的会话（不阻塞）；未加载完返回 null */
    fun sessionNow(): BiliSession? = _sessionFlow.value

    /**
     * 等待启动期会话加载完成，然后返回**当前**会话（供后台线程使用）。
     * 注意返回 _sessionFlow 的现值而不是加载结果：加载期间可能已经登录/登出，后者更权威。
     */
    suspend fun awaitSession(): BiliSession? {
        if (!loaded.isCompleted) loaded.await()
        return _sessionFlow.value
    }

    // ── 扫码 ─────────────────────────────────────────────

    open suspend fun generateQr(): Result<QrData> = withContext(io) {
        runCatching {
            val body = get("$passportBase/x/passport-login/web/qrcode/generate")
            val dto = json.decodeFromString(QrGenerateDto.serializer(), body)
            require(dto.code == 0 && dto.data != null) { dto.message.ifBlank { "qrcode generate failed: ${dto.code}" } }
            QrData(dto.data.qrcodeKey, dto.data.url)
        }
    }

    open suspend fun pollQr(qrcodeKey: String): QrStatus = withContext(io) {
        try {
            val body = get("$passportBase/x/passport-login/web/qrcode/poll?qrcode_key=$qrcodeKey")
            val dto = json.decodeFromString(QrPollDto.serializer(), body)
            when (dto.code) {
                0 -> {
                    val url = dto.data?.url.orEmpty()
                    if (url.isBlank()) QrStatus.Failed("empty redirect url")
                    else QrStatus.Success(url, dto.data?.refreshToken.orEmpty())
                }
                86101 -> QrStatus.Waiting
                86090 -> QrStatus.Scanned
                86038 -> QrStatus.Expired
                else -> QrStatus.Failed(dto.message.ifBlank { "poll failed: ${dto.code}" })
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            QrStatus.Failed(e.message ?: "poll error")
        }
    }

    /**
     * 带着跳转地址逐跳跟随（最多 5 跳），收集整条链的 Set-Cookie。
     * 扫码成功与 Cookie 粘贴后都要经 nav 验证才落盘。
     */
    suspend fun exchangeCookies(redirectUrl: String): Map<String, String> = withContext(io) {
        val cookies = mutableMapOf<String, String>()
        var url = redirectUrl
        repeat(MAX_REDIRECT_HOPS) {
            val resp = getResponse(url)
            try {
                resp.headers("Set-Cookie").forEach { header ->
                    val pair = header.substringBefore(";")
                    val name = pair.substringBefore("=").trim()
                    val value = pair.substringAfter("=", "").trim()
                    if (name.isNotEmpty() && value.isNotEmpty()) cookies[name] = value
                }
                val next = resp.header("Location")?.takeIf { it.isNotBlank() } ?: return@withContext cookies
                url = next
                if (!next.startsWith("http")) return@withContext cookies
            } finally {
                resp.close()
            }
        }
        cookies
    }

    suspend fun fetchNav(cookieHeader: String): Result<NavProfile> = withContext(io) {
        runCatching {
            val body = get("$apiBase/x/web-interface/nav", cookieHeader)
            val dto = json.decodeFromString(NavDto.serializer(), body)
            // -101 = 账号未登录（Cookie 失效/被风控）：按未登录返回，让调用方给统一提示，
            // 而不是把 B 站原文「账号未登录」甩给用户
            if (dto.code == -101) return@runCatching NavProfile(0L, "", "", false)
            require(dto.code == 0 && dto.data != null) { dto.message.ifBlank { "nav failed: ${dto.code}" } }
            val d = dto.data
            NavProfile(d.mid, d.uname.orEmpty(), d.face.orEmpty(), d.isLogin)
        }
    }

    /** 扫码成功后调用：换 Cookie → nav 验证 → 落盘并发布（含 refresh_token，续期用） */
    open suspend fun finishWebLogin(redirectUrl: String, refreshToken: String = ""): Result<BiliSession> {
        val cookies = try {
            exchangeCookies(redirectUrl)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            return Result.failure(e)
        }
        val sessdata = cookies["SESSDATA"].orEmpty()
        val uid = cookies["DedeUserID"]?.toLongOrNull() ?: 0L
        if (sessdata.isBlank() || uid <= 0L) return Result.failure(IllegalStateException("未换到有效 Cookie"))
        val header = provisionalHeader(cookies)
        val nav = fetchNav(header).getOrElse { return Result.failure(it) }
        if (!nav.isLogin) return Result.failure(IllegalStateException("Cookie 无效（nav 未登录）"))
        val session = BiliSession(
            sessdata = sessdata,
            biliJct = cookies["bili_jct"].orEmpty(),
            uid = uid,
            userName = nav.userName,
            face = nav.face,
            refreshToken = refreshToken,
            extras = cookies.filterKeys { it == "DedeUserID__ckMd5" || it == "sid" },
        )
        save(session)
        return Result.success(session)
    }

    /**
     * Cookie 粘贴登录：解析 → nav 验证 → 落盘。
     * 只要 SESSDATA 就能登（DedeUserID 可缺，uid 从 nav 补）；有 DedeUserID 时与 nav 对账，防混搭/过期。
     */
    open suspend fun loginWithCookies(raw: String): Result<BiliSession> {
        val parsed = BiliSession.parseCookieHeader(raw)
            ?: return Result.failure(IllegalArgumentException(cookieParseError(raw)))
        val nav = fetchNav(parsed.toCookieHeader()).getOrElse {
            return Result.failure(IllegalStateException("Cookie 校验失败，请检查网络后重试（${it.message}）"))
        }
        if (!nav.isLogin || (nav.uid != 0L && parsed.uid != 0L && nav.uid != parsed.uid)) {
            return Result.failure(IllegalStateException("Cookie 无效或已过期"))
        }
        val uid = if (nav.uid != 0L) nav.uid else parsed.uid
        if (uid <= 0L) return Result.failure(IllegalStateException("没拿到账号 UID，请重新复制 Cookie"))
        val session = parsed.copy(
            userName = nav.userName.ifBlank { parsed.userName },
            face = nav.face.ifBlank { parsed.face },
            uid = uid,
        )
        save(session)
        return Result.success(session)
    }

    /** 解析失败的提示：说清缺哪个字段，别只丢一句「请粘贴完整 Cookie」 */
    private fun cookieParseError(raw: String): String {
        val missing = BiliSession.missingFields(raw)
        return if (missing.isEmpty()) {
            "Cookie 格式无法识别，请检查是否复制完整"
        } else {
            "没找到 ${missing.joinToString(" / ")}，请粘贴完整 Cookie"
        }
    }

    /**
     * 只读校验当前本地登录态是否仍有效（给「我的」账号头点按用，L-04/L-26）：
     * 复用 [fetchNav] 的 nav 验活，不落盘、不清态、不续期、不发失效事件——
     * 失效后的清态/跳转由调用方决定。
     *
     * 三态映射到 [Result]：
     * - `success(true)`：nav 明确 `isLogin`，登录态有效；
     * - `success(false)`：nav 明确未登录（-101 或 isLogin=false），或本地根本没有会话；
     * - `failure`：网络/HTTP/解析失败或 nav 返回其他业务码（如风控 412/-352），**不确定**，
     *   调用方不得据此判失效或登出。失败原因为固定文案，不带原始堆栈与 Cookie。
     */
    suspend fun checkLoginValidity(): Result<Boolean> {
        val current = awaitSession() ?: return Result.success(false)
        val nav = fetchNav(current.toCookieHeader()).getOrElse { e ->
            if (e is CancellationException) throw e
            return Result.failure(IllegalStateException("登录态校验未完成，请检查网络后重试"))
        }
        return Result.success(nav.isLogin)
    }

    /**
     * 会话保活（PiliPlus 稳定的内核，Web 侧对等协议）：
     * cookie/info 问是否需要续期 → correspond 拿 refresh_csrf → cookie/refresh
     * 换新 Cookie → confirm 退役旧 token → nav 验证 → 落盘。
     * 无会话 / 无 refresh_token（老会话）/ 网络失败一律返回 false，调用方忽略即可。
     * 进程启动时调一次（MainViewModel），每天自然触发，不额外建定时任务。
     *
     * 续期只懂「要不要换」，不懂「死没死」：这里先拿 nav 验活，
     * 明确未登录就直接作废本地会话（否则「我的」页永远显示缓存头像，
     * 稍后再看之类的登录接口却一路 -101）。
     */
    suspend fun maintainSession(): Boolean {
        val current = _sessionFlow.value ?: return false
        if (current.refreshToken.isBlank()) return false
        if (isSessionDead(current)) {
            invalidateSession()
            return false
        }
        return try {
            refreshSession(current)?.let { save(it); true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 拿 nav 验会话死活：明确 `isLogin == false` 才算死。
     * 网络失败/解析失败一律按「不知道」处理，绝不能因此登出。
     */
    private suspend fun isSessionDead(current: BiliSession): Boolean =
        runCatching {
            fetchNav(current.toCookieHeader()).getOrNull()?.isLogin == false
        }.getOrDefault(false)

    /**
     * 任一接口返回登录态失效码时调这里：作废本地保存的会话。
     *
     * 幂等：本来就没会话（游客态）直接返回 false，不发事件——
     * 游客调需登录接口吃 -101 是预期行为，不能误伤。
     * 有会话才清并返回 true，调用方继续按原错误展示即可。
     */
    fun invalidateIfSessionExpired(code: Int): Boolean {
        if (code !in SESSION_EXPIRED_CODES) return false
        return invalidateSession()
    }

    /**
     * 作废本地会话（内存 + 加密存储），有会话才发失效事件。
     * CookieHeaderProvider 按会话实例缓存，清掉后后续请求自动降为游客，
     * 不会再拿死 Cookie 去撞服务端。
     */
    fun invalidateSession(): Boolean {
        if (_sessionFlow.value == null) return false
        save(null)
        _sessionExpiredEvents.tryEmit(Unit)
        return true
    }

    private suspend fun refreshSession(current: BiliSession): BiliSession? = withContext(io) {
        if (!needsRefresh(current)) return@withContext current
        val csrf = current.biliJct
        if (csrf.isBlank()) return@withContext null
        val refreshCsrf = fetchRefreshCsrf(csrf) ?: return@withContext null
        val form = "csrf=$csrf&refresh_csrf=$refreshCsrf&source=main_web&refresh_token=${current.refreshToken}"
        val resp = postResponse("$passportBase/x/passport-login/web/cookie/refresh", form, current.toCookieHeader())
        resp.use {
            if (!it.isSuccessful) return@withContext null
            val body = it.body.string()
            val dto = json.decodeFromString(CookieRefreshDto.serializer(), body)
            if (dto.code != 0) return@withContext null
            val cookies = mutableMapOf<String, String>()
            it.headers("Set-Cookie").forEach { header ->
                val name = header.substringBefore(";").substringBefore("=").trim()
                val value = header.substringAfter("=", "").substringBefore(";").trim()
                if (name.isNotEmpty() && value.isNotEmpty()) cookies[name] = value
            }
            val sessdata = cookies["SESSDATA"].orEmpty()
            val uid = cookies["DedeUserID"]?.toLongOrNull() ?: 0L
            if (sessdata.isBlank() || uid <= 0L) return@withContext null
            // 新凭证必须验过才落盘
            val header = provisionalHeader(cookies)
            val nav = fetchNav(header).getOrNull()?.takeIf { n -> n.isLogin } ?: return@withContext null
            confirmRefresh(csrf, current.refreshToken, current.toCookieHeader())
            BiliSession(
                sessdata = sessdata,
                biliJct = cookies["bili_jct"].orEmpty(),
                uid = uid,
                userName = nav.userName.ifBlank { current.userName },
                face = nav.face.ifBlank { current.face },
                refreshToken = dto.data?.refreshToken.orEmpty().ifBlank { current.refreshToken },
                extras = cookies.filterKeys { k -> k == "DedeUserID__ckMd5" || k == "sid" },
            )
        }
    }

    private fun needsRefresh(current: BiliSession): Boolean {
        val body = get("$passportBase/x/passport-login/web/cookie/info", current.toCookieHeader())
        val dto = json.decodeFromString(CookieInfoDto.serializer(), body)
        return dto.code == 0 && (dto.data?.refresh == true)
    }

    private fun fetchRefreshCsrf(csrf: String): String? {
        val html = get("$correspondBase/correspond/1/$csrf", null)
        return REFRESH_CSRF_RE.find(html)?.groupValues?.getOrNull(1)
    }

    private fun confirmRefresh(csrf: String, oldToken: String, cookieHeader: String) {
        try {
            post("$passportBase/x/passport-login/web/confirm/refresh", "csrf=$csrf&refresh_token=$oldToken", cookieHeader)
        } catch (_: Exception) {
            // 旧 token 退役尽力而为
        }
    }

    // ── 短信登录（Web，参数形态对标 biu，同 PiliPlus 规则：60s 冷却、验证码 5 分钟有效） ──

    /** 极验票据：先拿 token/gt/challenge，滑完得 validate/seccode，再发短信/密码 */
    data class GeeTicket(val token: String, val gt: String, val challenge: String)

    data class GeeResult(val validate: String, val seccode: String, val challenge: String)

    open suspend fun fetchGeeTicket(): Result<GeeTicket> = withContext(io) {
        runCatching {
            val body = get("$passportBase/x/passport-login/captcha?source=main_web")
            val dto = json.decodeFromString(CaptchaDto.serializer(), body)
            require(dto.code == 0 && dto.data != null) { dto.message.ifBlank { "captcha failed: ${dto.code}" } }
            val g = dto.data.geetest ?: throw IllegalStateException("captcha missing geetest")
            require(g.gt.isNotBlank() && g.challenge.isNotBlank()) { "captcha empty gt/challenge" }
            GeeTicket(dto.data.token, g.gt, g.challenge)
        }
    }

    open suspend fun sendSms(
        cid: Int, tel: String, ticket: GeeTicket, result: GeeResult,
    ): Result<String> = withContext(io) {
        runCatching {
            val form = "cid=$cid&tel=$tel&source=main_web" +
                "&token=${ticket.token}&challenge=${result.challenge}" +
                "&validate=${result.validate}&seccode=${result.seccode}"
            val body = post("$passportBase/x/passport-login/web/sms/send", form, null)
            val dto = json.decodeFromString(SmsSendDto.serializer(), body)
            require(dto.code == 0 && dto.data != null) { dto.message.ifBlank { "sms send failed: ${dto.code}" } }
            val key = dto.data.captchaKey
            require(key.isNotBlank()) { "sms send missing captcha_key" }
            key
        }
    }

    /**
     * 短信登录：成功返回 despite code==0；data.status==2 表示撞风控（需二次验证，
     * 该链路最后一步 oauth 要 app 签名，Web 路径走不通，直接报 message 让用户换扫码/Cookie）。
     */
    open suspend fun smsLogin(cid: Int, tel: String, code: String, captchaKey: String): Result<BiliSession> = withContext(io) {
        val body = try {
            val form = "cid=$cid&tel=$tel&code=$code&source=main_web&captcha_key=$captchaKey&keep=true"
            post("$passportBase/x/passport-login/web/login/sms", form, null)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        return@withContext completePasswordLikeLogin(body)
    }

    // ── 密码登录（Web：web/key 取 RSA 公钥加密 hash+密码，极验票据必填，同 biu） ──

    suspend fun fetchWebKey(): Result<Pair<String, String>> = withContext(io) {
        runCatching {
            val body = get("$passportBase/x/passport-login/web/key")
            val dto = json.decodeFromString(WebKeyDto.serializer(), body)
            require(dto.code == 0 && dto.data != null) { dto.message.ifBlank { "web key failed: ${dto.code}" } }
            val hash = dto.data.hash
            val key = dto.data.key
            require(hash.isNotBlank() && key.isNotBlank()) { "web key empty" }
            hash to key
        }
    }

    /** RSA/ECB/PKCS1Padding 加密（对标 JSEncrypt 默认配置），明文 = hash + 密码 */
    fun rsaEncrypt(pemPublicKey: String, plain: String): String {
        val pem = pemPublicKey
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace("\n", "")
            .replace("\r", "")
            .trim()
        val der = java.util.Base64.getMimeDecoder().decode(pem)
        val keySpec = java.security.spec.X509EncodedKeySpec(der)
        val key = java.security.KeyFactory.getInstance("RSA").generatePublic(keySpec)
        val cipher = javax.crypto.Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return java.util.Base64.getEncoder().encodeToString(encrypted)
    }

    suspend fun passwordLogin(username: String, password: String, ticket: GeeTicket, result: GeeResult): Result<BiliSession> = withContext(io) {
        val (hash, key) = fetchWebKey().getOrElse { return@withContext Result.failure(it) }
        val encrypted = try {
            rsaEncrypt(key, hash + password)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            return@withContext Result.failure(IllegalStateException("密码加密失败，请重试"))
        }
        val body = try {
            val form = "username=$username&password=$encrypted" +
                "&keep=0&token=${ticket.token}&challenge=${result.challenge}" +
                "&validate=${result.validate}&seccode=${result.seccode}&source=main_web"
            post("$passportBase/x/passport-login/web/login", form, null)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            return@withContext Result.failure(e)
        }
        return@withContext completePasswordLikeLogin(body)
    }

    /** 短信/密码登录共用收尾：code==0 且 status==0/缺省 → url 换 Cookie；status==2 风控直接报错 */
    private suspend fun completePasswordLikeLogin(body: String): Result<BiliSession> {
        // 非 JSON 回包（比如风控 412 的空页面）直接报长度，避免把解析异常原文甩给用户
        val trimmed = body.trim()
        if (!trimmed.startsWith("{")) {
            return Result.failure(IllegalStateException("登录接口被拦截（HTTP 风控），请换网络再试"))
        }
        val dto = try {
            json.decodeFromString(PasswordLoginDto.serializer(), body)
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            return Result.failure(e)
        }
        if (dto.code != 0) return Result.failure(IllegalStateException(dto.message.ifBlank { "login failed: ${dto.code}" }))
        val d = dto.data ?: return Result.failure(IllegalStateException("login empty data"))
        if ((d.status ?: 0) == 2) {
            return Result.failure(
                IllegalStateException(d.message.orEmpty().ifBlank { "本次登录环境存在风险，需验证手机号" } + "，请改用扫码或 Cookie 登录")
            )
        }
        val url = d.url.orEmpty()
        if (url.isBlank()) return Result.failure(IllegalStateException("login missing redirect url"))
        return finishWebLogin(url, d.refreshToken.orEmpty())
    }

    suspend fun logout() {
        val csrf = _sessionFlow.value?.biliJct.orEmpty()
        try {
            if (csrf.isNotBlank()) {
                post(
                    "$passportBase/login/exit/v2",
                    "biliCSRF=$csrf",
                    _sessionFlow.value?.toCookieHeader(),
                )
            }
        } catch (_: Exception) {
            // 服务端退出尽力而为，本地必清
        }
        save(null)
    }

    fun save(session: BiliSession?) {
        sessionTouched.set(true)
        store.save(session)
        _sessionFlow.value = session
        if (!loaded.isCompleted) loaded.complete(session)
    }

    // ── 内部 ─────────────────────────────────────────────

    private fun provisionalHeader(cookies: Map<String, String>): String = buildString {
        append("SESSDATA=").append(cookies["SESSDATA"])
        cookies["bili_jct"]?.takeIf { it.isNotBlank() }?.let { append("; bili_jct=").append(it) }
        cookies["DedeUserID"]?.let { append("; DedeUserID=").append(it) }
    }

    private fun baseHeaders(cookieHeader: String? = null): Request.Builder =
        Request.Builder()
            .header("User-Agent", BROWSER_UA)
            .header("Referer", "https://www.bilibili.com")
            .apply { cookieHeader?.takeIf { it.isNotBlank() }?.let { header("Cookie", it) } }

    private fun get(url: String, cookieHeader: String? = null): String {
        val resp = getResponse(url, cookieHeader)
        resp.use {
            require(it.isSuccessful) { "http ${it.code}" }
            return it.body.string()
        }
    }

    private fun getResponse(url: String, cookieHeader: String? = null) =
        client.newCall(baseHeaders(cookieHeader).url(url).get().build()).execute()

    private fun postResponse(url: String, formBody: String, cookieHeader: String? = null) =
        client.newCall(
            baseHeaders(cookieHeader).url(url).post(formBody.toFormBody()).build()
        ).execute()

    private fun String.toFormBody(): okhttp3.RequestBody =
        okhttp3.FormBody.Builder().apply {
            split("&").forEach {
                add(it.substringBefore("="), it.substringAfter("=", ""))
            }
        }.build()

    private fun post(url: String, formBody: String, cookieHeader: String? = null): String {
        postResponse(url, formBody, cookieHeader).use { return it.body.string() }
    }

    @Serializable
    private data class QrGenerateDto(val code: Int = -1, val message: String = "", val data: QrGenerateData? = null)

    @Serializable
    private data class QrGenerateData(val url: String = "", @SerialName("qrcode_key") val qrcodeKey: String = "")

    @Serializable
    private data class QrPollDto(val code: Int = -1, val message: String = "", val data: QrPollData? = null)

    @Serializable
    private data class QrPollData(val url: String = "", @SerialName("refresh_token") val refreshToken: String = "", val timestamp: Long = 0L)

    @Serializable
    private data class NavDto(val code: Int = -1, val message: String = "", val data: NavData? = null)

    @Serializable
    private data class CookieInfoDto(val code: Int = -1, val data: CookieInfoData? = null)

    @Serializable
    private data class CookieInfoData(val refresh: Boolean = false, val timestamp: Long = 0L)

    @Serializable
    private data class CookieRefreshDto(val code: Int = -1, val message: String = "", val data: CookieRefreshData? = null)

    @Serializable
    private data class CookieRefreshData(@SerialName("refresh_token") val refreshToken: String = "")

    @Serializable
    private data class CaptchaDto(val code: Int = -1, val message: String = "", val data: CaptchaData? = null)

    @Serializable
    private data class CaptchaData(
        val type: String = "",
        val token: String = "",
        val geetest: GeeTestInfo? = null,
    )

    @Serializable
    private data class GeeTestInfo(val gt: String = "", val challenge: String = "")

    @Serializable
    private data class SmsSendDto(val code: Int = -1, val message: String = "", val data: SmsSendData? = null)

    @Serializable
    private data class SmsSendData(@SerialName("captcha_key") val captchaKey: String = "")

    @Serializable
    private data class PasswordLoginDto(val code: Int = -1, val message: String = "", val data: PasswordLoginData? = null)

    @Serializable
    private data class PasswordLoginData(
        val status: Int? = null,
        val url: String? = null,
        @SerialName("refresh_token") val refreshToken: String? = null,
        val message: String? = null,
    )

    @Serializable
    private data class WebKeyDto(val code: Int = -1, val message: String = "", val data: WebKeyData? = null)

    @Serializable
    private data class WebKeyData(val hash: String = "", val key: String = "")

    @Serializable
    private data class NavData(
        val isLogin: Boolean = false,
        val mid: Long = 0L,
        val uname: String = "",
        val face: String = "",
    )

    companion object {
        /**
         * B 站「登录态失效」码：-101 账号未登录，-111 csrf 校验失败。
         * 注意 412/-412 是风控（请求太频繁），-352/-351 是业务风控，
         * 都不是过期——误清会导致用户被登出还一脸懵，绝不能混进来。
         */
        val SESSION_EXPIRED_CODES = setOf(-101, -111)
        val REFRESH_CSRF_RE = Regex(""""refresh_token"\s*:\s*"([^"]+)"""")
        const val MAX_REDIRECT_HOPS = 5
        const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 14; 2311DRK48C) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
    }
}
