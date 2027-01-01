package cn.debubu.tingbili.data.bilibili

import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthStore
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.auth.QrStatus
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthRepositoryTest {

    private val server = MockWebServer()
    private val saved = mutableListOf<BiliSession?>()
    private val store = object : AuthStore {
        override fun load(): BiliSession? = null
        override fun save(session: BiliSession?) {
            saved.add(session)
        }
    }
    private val json = Json { ignoreUnknownKeys = true }
    private val repo = AuthRepository(json, store).also {
        val base = server.url("/").toString().trimEnd('/')
        it.passportBase = base
        it.apiBase = base
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `generateQr parses key and url`() = runTest {
        server.enqueue(MockResponse().setBody(
            """{"code":0,"message":"ok","data":{"url":"https://gourl/qr","qrcode_key":"KEY123"}}"""
        ))
        val res = repo.generateQr()
        assertTrue(res.isSuccess)
        assertEquals("KEY123", res.getOrThrow().qrcodeKey)
    }

    @Test
    fun `pollQr maps status codes`() = runTest {
        server.enqueue(MockResponse().setBody("""{"code":86101,"message":"未扫码"}"""))
        assertTrue(repo.pollQr("K") is QrStatus.Waiting)
        server.enqueue(MockResponse().setBody("""{"code":86090,"message":"已扫码"}"""))
        assertTrue(repo.pollQr("K") is QrStatus.Scanned)
        server.enqueue(MockResponse().setBody("""{"code":86038,"message":"过期"}"""))
        assertTrue(repo.pollQr("K") is QrStatus.Expired)
        server.enqueue(MockResponse().setBody(
            """{"code":0,"message":"ok","data":{"url":"${server.url("/done")}","refresh_token":"RT"}}"""
        ))
        val ok = repo.pollQr("K")
        assertTrue(ok is QrStatus.Success)
        assertEquals("RT", (ok as QrStatus.Success).refreshToken)
    }

    @Test
    fun `finishWebLogin walks redirects and saves session`() = runTest {
        // 跳转链：/go -> /landing，沿途各下一颗 Cookie
        server.enqueue(
            MockResponse().setResponseCode(302)
                .addHeader("Location", server.url("/landing").toString())
                .addHeader("Set-Cookie", "SESSDATA=SESS123; Path=/")
        )
        server.enqueue(
            MockResponse().setResponseCode(200)
                .addHeader("Set-Cookie", "bili_jct=JCT1; Path=/")
                .addHeader("Set-Cookie", "DedeUserID=42; Path=/")
                .addHeader("Set-Cookie", "DedeUserID__ckMd5=CK; Path=/")
        )
        server.enqueue(MockResponse().setBody(
            """{"code":0,"message":"ok","data":{"isLogin":true,"mid":42,"uname":"测试用户","face":"https://f/x.jpg"}}"""
        ))
        val res = repo.finishWebLogin(server.url("/go").toString())
        assertTrue(res.isSuccess)
        val s = res.getOrThrow()
        assertEquals("SESS123", s.sessdata)
        assertEquals(42L, s.uid)
        assertEquals("测试用户", s.userName)
        assertEquals("CK", s.extras["DedeUserID__ckMd5"])
        assertEquals(1, saved.size)
        assertEquals(s, repo.sessionFlow.value)
    }

    @Test
    fun `loginWithCookies rejects garbage without network`() = runTest {
        val res = repo.loginWithCookies("just some text")
        assertTrue(res.isFailure)
        assertTrue(saved.isEmpty())
        assertNull(repo.sessionFlow.value)
    }

    @Test
    fun `parseCookieHeader requires sessdata only`() {
        // 没有 SESSDATA 一律拒绝（DedeUserID 可以缺，uid 由 nav 补）
        assertNull(BiliSession.parseCookieHeader("bili_jct=J; DedeUserID=42"))
        val onlySess = BiliSession.parseCookieHeader("SESSDATA=S")
        assertEquals("S", onlySess?.sessdata)
        assertEquals(0L, onlySess?.uid)
        // uid 未知时不能把 DedeUserID=0 发给服务端
        assertTrue(onlySess?.toCookieHeader()?.contains("DedeUserID") == false)
        val ok = BiliSession.parseCookieHeader(
            "buvid3=OLD; SESSDATA=S1; bili_jct=J1; DedeUserID=7; DedeUserID__ckMd5=C; fingerprint=F"
        )
        assertEquals("S1", ok?.sessdata)
        assertEquals(7L, ok?.uid)
        // buvid 保留在 extras（CookieHeaderProvider 要用账号绑定的那份，换新的会被风控 -351）；
        // 但它由 provider 统一拼，不在 toCookieHeader 里重复；fingerprint 丢弃。
        assertEquals("OLD", ok?.extras?.get("buvid3"))
        assertTrue(ok?.toCookieHeader()?.contains("buvid3") == false)
        assertTrue(ok?.toCookieHeader()?.contains("DedeUserID__ckMd5=C") == true)
        assertTrue(ok?.toCookieHeader()?.contains("fingerprint") == false)
    }

    @Test
    fun `parseCookieHeader accepts multiline paste`() {
        // DevTools 的 Cookies 面板按行复制：换行等价于 ';'
        val ok = BiliSession.parseCookieHeader("SESSDATA=S1\nbili_jct=J1\r\nDedeUserID=7")
        assertEquals("S1", ok?.sessdata)
        assertEquals("J1", ok?.biliJct)
        assertEquals(7L, ok?.uid)
    }

    @Test
    fun `document cookie without sessdata is rejected with hint`() {
        // 真机抓的 document.cookie：SESSDATA 是 HttpOnly，所以里面根本没有它
        val raw = "buvid3=BE89B546; b_nut=1791365879; buvid4=A57CC229; DedeUserID=32454802; " +
            "DedeUserID__ckMd5=5c8df11e00a231ac; bili_jct=12365498223c6e8e102617a0099262e0; sid=7pdropal"
        assertNull(BiliSession.parseCookieHeader(raw))
        assertEquals(listOf("SESSDATA"), BiliSession.missingFields(raw))
    }

    @Test
    fun `parseCookieHeader survives real world header`() {
        // 真机粘的整段 Cookie 请求头：值里有 | ( ) ' % { } 和 JWT，不能把解析带偏
        val raw = "buvid3=BE89B546-ABCD; rpdid=|(u))lJ)RR|J0J'u~muJYl))u; " +
            "default_sites=%5B%22CN%22%2C%22OVERSEAS%22%5D; " +
            "bili_ticket=eyJhbGciOiJIUzI1NiJ9.eyJleHAiOjF9.sig; bili_ticket_expires=1793621502; " +
            "SESSDATA=dffb8a6f%2C1808916914%2Ca2bee%2Aa1CjDt; bili_jct=12365498223c6e8e102617a0099262e0; " +
            "DedeUserID=32454802; sid=7pdropal"
        val ok = BiliSession.parseCookieHeader(raw)
        assertEquals("dffb8a6f%2C1808916914%2Ca2bee%2Aa1CjDt", ok?.sessdata)
        assertEquals("12365498223c6e8e102617a0099262e0", ok?.biliJct)
        assertEquals(32454802L, ok?.uid)
        assertEquals("7pdropal", ok?.extras?.get("sid"))
    }

    @Test
    fun `loginWithCookies fills uid from nav when DedeUserID missing`() = runTest {
        server.enqueue(MockResponse().setBody(
            """{"code":0,"message":"ok","data":{"isLogin":true,"mid":32454802,"uname":"测试用户","face":"https://f/x.jpg"}}"""
        ))
        val res = repo.loginWithCookies("SESSDATA=S1; bili_jct=J1")
        assertTrue(res.isSuccess)
        assertEquals(32454802L, res.getOrThrow().uid)
        assertEquals("测试用户", res.getOrThrow().userName)
        val cookieHeader = server.takeRequest().getHeader("Cookie").orEmpty()
        assertTrue(cookieHeader.contains("SESSDATA=S1"))
        assertTrue(!cookieHeader.contains("DedeUserID"))
    }

    @Test
    fun `loginWithCookies maps nav not-logged-in to friendly error`() = runTest {
        // nav 返回 -101（账号未登录）时不能把 B 站原文甩给用户
        server.enqueue(MockResponse().setBody("""{"code":-101,"message":"账号未登录"}"""))
        val res = repo.loginWithCookies("SESSDATA=x")
        assertTrue(res.isFailure)
        assertEquals("Cookie 无效或已过期", res.exceptionOrNull()?.message)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `loginWithCookies rejects mismatched DedeUserID`() = runTest {
        server.enqueue(MockResponse().setBody(
            """{"code":0,"message":"ok","data":{"isLogin":true,"mid":9,"uname":"别人","face":""}}"""
        ))
        val res = repo.loginWithCookies("SESSDATA=S1; DedeUserID=32454802")
        assertTrue(res.isFailure)
        assertTrue(saved.isEmpty())
    }

    @Test
    fun `maintainSession without session does nothing`() = runTest {
        assertTrue(!repo.maintainSession())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `maintainSession skips when refresh not needed`() = runTest {
        repo.save(BiliSession("S", "J", 9L, refreshToken = "RT0"))
        // 先 nav 验活（会话没死），再问 cookie/info 要不要续期
        server.enqueue(MockResponse().setBody(
            """{"code":0,"data":{"isLogin":true,"mid":9,"uname":"u","face":""}}"""
        ))
        server.enqueue(MockResponse().setBody(
            """{"code":0,"data":{"refresh":false,"timestamp":123}}"""
        ))
        assertTrue(repo.maintainSession())
        assertEquals(2, server.requestCount)
        // 会话原样保留
        assertEquals("RT0", repo.sessionFlow.value?.refreshToken)
    }

    @Test
    fun `maintainSession refreshes full chain`() = runTest {
        repo.save(BiliSession("OLD_S", "OLD_J", 9L, "老名字", "", "RT0"))
        repo.correspondBase = server.url("/").toString().trimEnd('/')
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(req: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                val path = req.path.orEmpty()
                return when {
                    path.startsWith("/x/passport-login/web/cookie/info") ->
                        MockResponse().setBody("""{"code":0,"data":{"refresh":true}}""")
                    path.startsWith("/correspond/1/") ->
                        MockResponse().setBody("""<html>"refresh_token":"CSRF123"</html>""")
                    path.startsWith("/x/passport-login/web/cookie/refresh") ->
                        MockResponse()
                            .addHeader("Set-Cookie", "SESSDATA=NEW_S; Path=/")
                            .addHeader("Set-Cookie", "bili_jct=NEW_J; Path=/")
                            .addHeader("Set-Cookie", "DedeUserID=9; Path=/")
                            .setBody("""{"code":0,"data":{"refresh_token":"RT1"}}""")
                    path.startsWith("/x/passport-login/web/confirm/refresh") ->
                        MockResponse().setBody("""{"code":0}""")
                    path.startsWith("/x/web-interface/nav") ->
                        MockResponse().setBody(
                            """{"code":0,"data":{"isLogin":true,"mid":9,"uname":"新名字","face":"https://f/n.jpg"}}"""
                        )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        assertTrue(repo.maintainSession())
        val s = repo.sessionFlow.value
        assertEquals("NEW_S", s?.sessdata)
        assertEquals("NEW_J", s?.biliJct)
        assertEquals("RT1", s?.refreshToken)
        assertEquals("新名字", s?.userName)
        // 验活 nav + info + correspond + refresh + confirm + 验新 nav = 6 次请求
        assertEquals(6, server.requestCount)
    }

    @Test
    fun `sendSms returns captcha key`() = runTest {
        server.enqueue(MockResponse().setBody("""{"code":0,"data":{"captcha_key":"CK1"}}"""))
        val ticket = cn.debubu.tingbili.data.bilibili.auth.AuthRepository.GeeTicket("T", "G", "C")
        val result = AuthRepository.GeeResult("V", "S", "C")
        val res = repo.sendSms(86, "13800000000", ticket, result)
        assertTrue(res.isSuccess)
        assertEquals("CK1", res.getOrThrow())
        val req = server.takeRequest()
        val body = req.body.readUtf8()
        assertTrue(body.contains("captcha_key") || body.contains("tel=13800000000"))
    }

    @Test
    fun `smsLogin completes cookie exchange and saves`() = runTest {
        server.dispatcher = object : okhttp3.mockwebserver.Dispatcher() {
            override fun dispatch(req: okhttp3.mockwebserver.RecordedRequest): MockResponse {
                val path = req.path.orEmpty()
                return when {
                    path.startsWith("/x/passport-login/web/login/sms") ->
                        MockResponse().setBody(
                            """{"code":0,"data":{"url":"${server.url("/go")}","refresh_token":"RTS","timestamp":1}}"""
                        )
                    path.startsWith("/go") ->
                        MockResponse().setResponseCode(302)
                            .addHeader("Location", server.url("/land").toString())
                            .addHeader("Set-Cookie", "SESSDATA=SS; Path=/")
                    path.startsWith("/land") ->
                        MockResponse().setResponseCode(200)
                            .addHeader("Set-Cookie", "DedeUserID=11; Path=/")
                            .addHeader("Set-Cookie", "bili_jct=JJ; Path=/")
                    path.startsWith("/x/web-interface/nav") ->
                        MockResponse().setBody(
                            """{"code":0,"data":{"isLogin":true,"mid":11,"uname":"短信用户","face":""}}"""
                        )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        val res = repo.smsLogin(86, "13800000000", "123456", "CK1")
        assertTrue(res.isSuccess)
        val s = res.getOrThrow()
        assertEquals("SS", s.sessdata)
        assertEquals(11L, s.uid)
        assertEquals("短信用户", s.userName)
        assertEquals("RTS", s.refreshToken)
    }

    @Test
    fun `smsLogin risk status fails with guidance`() = runTest {
        server.enqueue(MockResponse().setBody(
            """{"code":0,"data":{"status":2,"message":"环境存在风险","url":"https://risk/x","refresh_token":""}}"""
        ))
        val res = repo.smsLogin(86, "13800000000", "123456", "CK1")
        assertTrue(res.isFailure)
        assertTrue((res.exceptionOrNull()?.message ?: "").contains("扫码"))
    }

    @Test
    fun `rsaEncrypt round trips with generated keypair`() {
        val kpg = java.security.KeyPairGenerator.getInstance("RSA")
        kpg.initialize(1024)
        val pair = kpg.generateKeyPair()
        val der64 = java.util.Base64.getEncoder().encodeToString(pair.public.encoded)
        val pem = "-----BEGIN PUBLIC KEY-----\n$der64\n-----END PUBLIC KEY-----"
        val cipher = repo.rsaEncrypt(pem, "HASH123secret")
        val dec = javax.crypto.Cipher.getInstance("RSA/ECB/PKCS1Padding")
        dec.init(javax.crypto.Cipher.DECRYPT_MODE, pair.private)
        val plain = String(dec.doFinal(java.util.Base64.getDecoder().decode(cipher)), Charsets.UTF_8)
        assertEquals("HASH123secret", plain)
    }

    // ── 登录失效作废 ──

    @Test
    fun `invalidateIfSessionExpired clears session on -101 and emits once`() = runTest {
        repo.save(BiliSession("SESS", "JCT", 42L, refreshToken = "RT"))
        val events = mutableListOf<Unit>()
        val job = backgroundScope.launch { repo.sessionExpiredEvents.collect { events += it } }
        runCurrent()

        assertTrue(repo.invalidateIfSessionExpired(-101))
        runCurrent()

        assertNull(repo.sessionNow())
        assertNull(saved.last())
        assertEquals(1, events.size)
        job.cancel()
    }

    @Test
    fun `invalidateIfSessionExpired clears session on -111`() = runTest {
        repo.save(BiliSession("SESS", "JCT", 42L, refreshToken = "RT"))
        assertTrue(repo.invalidateIfSessionExpired(-111))
        assertNull(repo.sessionNow())
    }

    @Test
    fun `non-expiry codes keep session`() = runTest {
        repo.save(BiliSession("SESS", "JCT", 42L, refreshToken = "RT"))
        val events = mutableListOf<Unit>()
        val job = backgroundScope.launch { repo.sessionExpiredEvents.collect { events += it } }
        runCurrent()

        // 0 成功，-412/-400/-352 都是风控或业务错误，不是过期，绝不能清登录态
        listOf(0, -412, 412, -400, -352, -404).forEach {
            assertEquals(false, repo.invalidateIfSessionExpired(it))
        }
        runCurrent()

        assertEquals(42L, repo.sessionNow()?.uid)
        assertTrue(events.isEmpty())
        job.cancel()
    }

    @Test
    fun `guest -101 is no-op without event`() = runTest {
        repo.save(null)
        val events = mutableListOf<Unit>()
        val job = backgroundScope.launch { repo.sessionExpiredEvents.collect { events += it } }
        runCurrent()

        // 游客调需登录接口吃 -101 是预期行为，不能误伤（也没东西可清）
        assertEquals(false, repo.invalidateIfSessionExpired(-101))
        runCurrent()

        assertTrue(events.isEmpty())
        job.cancel()
    }

    @Test
    fun `maintainSession drops dead session reported by nav`() = runTest {
        repo.save(BiliSession("DEAD", "JCT", 42L, refreshToken = "RT"))
        server.enqueue(MockResponse().setBody("""{"code":-101,"message":"账号未登录"}"""))

        assertEquals(false, repo.maintainSession())
        assertNull(repo.sessionNow())
        assertNull(saved.last())
    }

    @Test
    fun `maintainSession keeps session when nav check fails on network`() = runTest {
        repo.save(BiliSession("SESS", "JCT", 42L, refreshToken = "RT"))
        // nav 500（验活失败）+ cookie/info 说不用续期：会话保留
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setBody("""{"code":0,"data":{"refresh":false}}"""))

        // 网络失败 = 不知道死活，绝不能登出
        assertEquals(true, repo.maintainSession())
        assertEquals(42L, repo.sessionNow()?.uid)
    }

    // ── checkLoginValidity（只读三态） ──

    @Test
    fun `checkLoginValidity returns true when nav says logged in`() = runTest {
        repo.save(BiliSession("SESS", "JCT", 42L, refreshToken = "RT"))
        server.enqueue(MockResponse().setBody(
            """{"code":0,"data":{"isLogin":true,"mid":42,"uname":"u","face":""}}"""
        ))

        val res = repo.checkLoginValidity()

        assertTrue(res.isSuccess)
        assertEquals(true, res.getOrThrow())
        assertTrue(server.takeRequest().getHeader("Cookie")?.contains("SESSDATA=SESS") == true)
        // 只读：不落盘、不清态
        assertEquals(42L, repo.sessionNow()?.uid)
        assertEquals(1, saved.size)
    }

    @Test
    fun `checkLoginValidity returns false on nav -101 without clearing session`() = runTest {
        repo.save(BiliSession("SESS", "JCT", 42L, refreshToken = "RT"))
        server.enqueue(MockResponse().setBody("""{"code":-101,"message":"账号未登录"}"""))

        val res = repo.checkLoginValidity()

        assertTrue(res.isSuccess)
        assertEquals(false, res.getOrThrow())
        // 明确失效也只报告、不清态：失效后的清态/跳转由 UI 定
        assertEquals(42L, repo.sessionNow()?.uid)
        assertEquals(1, saved.size)
    }

    @Test
    fun `checkLoginValidity returns false when nav isLogin is false`() = runTest {
        repo.save(BiliSession("SESS", "JCT", 42L))
        server.enqueue(MockResponse().setBody(
            """{"code":0,"data":{"isLogin":false,"mid":0,"uname":"","face":""}}"""
        ))

        val res = repo.checkLoginValidity()

        assertTrue(res.isSuccess)
        assertEquals(false, res.getOrThrow())
        assertEquals(42L, repo.sessionNow()?.uid)
    }

    @Test
    fun `checkLoginValidity fails without judging expired on network error`() = runTest {
        repo.save(BiliSession("TOPSECRETSESS", "JCT", 42L, refreshToken = "RT"))
        server.enqueue(MockResponse().setResponseCode(500))

        val res = repo.checkLoginValidity()

        // 网络不确定走 failure，不得误判失效；原因为固定文案、不泄漏 Cookie
        assertTrue(res.isFailure)
        val msg = res.exceptionOrNull()?.message.orEmpty()
        assertEquals("登录态校验未完成，请检查网络后重试", msg)
        assertTrue(!msg.contains("TOPSECRETSESS"))
        assertEquals(42L, repo.sessionNow()?.uid)
        assertEquals(1, saved.size)
    }

    @Test
    fun `checkLoginValidity without session is false without network`() = runTest {
        val res = repo.checkLoginValidity()

        assertTrue(res.isSuccess)
        assertEquals(false, res.getOrThrow())
        assertEquals(0, server.requestCount)
    }
}
