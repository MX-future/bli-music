package com.biu.music.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Dns
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
const val REFERER = "https://www.bilibili.com/"
const val ORIGIN = "https://www.bilibili.com"

class ApiException(val code: Int, message: String) : Exception(message)

/** 全局 Cookie 存储（持久化到 SharedPreferences），仅对 bilibili.com 域名发送 */
object Cookies {
    private val map = ConcurrentHashMap<String, String>()

    fun init() {
        val raw = Prefs.getString("cookies", "") ?: ""
        if (raw.isNotEmpty()) {
            raw.split("\n").forEach { line ->
                val i = line.indexOf('\t')
                if (i > 0) map[line.substring(0, i)] = line.substring(i + 1)
            }
        }
    }

    private fun persist() {
        Prefs.putString("cookies", map.entries.joinToString("\n") { "${it.key}\t${it.value}" })
    }

    fun get(name: String): String? = map[name]?.takeIf { it.isNotEmpty() }

    fun put(name: String, value: String) {
        if (name.isBlank() || value.isBlank()) return
        val old = map.put(name, value)
        if (old != value) persist()
    }

    fun remove(name: String) { if (map.remove(name) != null) persist() }

    fun headerPairs(): List<Pair<String, String>> = map.entries.filter { it.value.isNotEmpty() }.map { it.key to it.value }

    fun clear() { map.clear(); persist() }

    fun isLoggedIn(): Boolean = !get("SESSDATA").isNullOrEmpty()

    fun mid(): Long = get("DedeUserID")?.toLongOrNull() ?: 0L
}

private object BiliJar : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (!url.host.endsWith("bilibili.com")) return
        cookies.forEach { Cookies.put(it.name, it.value) }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (!url.host.endsWith("bilibili.com")) return emptyList()
        return Cookies.headerPairs().mapNotNull { (k, v) ->
            runCatching { Cookie.Builder().name(k).value(v).domain("bilibili.com").path("/").build() }.getOrNull()
        }
    }
}

object Net {
    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val http: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(BiliJar)
        // 优先 IPv4：部分移动网络 IPv6 不可达时避免首包卡在 AAAA 记录上
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
        })
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", UA)
                .header("Referer", REFERER)
                .header("Origin", ORIGIN)
                .build()
            chain.proceed(req)
        }
        .build()

    private fun HttpUrl.Builder.addAll(params: Map<String, String?>): HttpUrl.Builder {
        params.forEach { (k, v) -> if (v != null) addQueryParameter(k, v) }
        return this
    }

    private suspend fun prepare(params: Map<String, String?>, wbi: Boolean, csrf: Boolean): Map<String, String?> {
        val p = LinkedHashMap<String, String?>()
        params.forEach { (k, v) -> if (v != null) p[k] = v }
        if (csrf) Cookies.get("bili_jct")?.let { p["csrf"] = it }
        return if (wbi) Wbi.sign(p) else p
    }

    suspend fun getJson(
        url: String,
        params: Map<String, String?> = emptyMap(),
        wbi: Boolean = false,
        csrf: Boolean = false,
    ): JsonObject = withContext(Dispatchers.IO) {
        val p = prepare(params, wbi, csrf)
        val httpUrl = (url.toHttpUrlOrNull() ?: throw ApiException(-1, "非法地址"))
            .newBuilder().addAll(p).build()
        val req = Request.Builder().url(httpUrl).get().build()
        execute(req)
    }

    suspend fun postForm(
        url: String,
        form: Map<String, String?> = emptyMap(),
        query: Map<String, String?> = emptyMap(),
        wbi: Boolean = false,
        csrf: Boolean = false,
    ): JsonObject = withContext(Dispatchers.IO) {
        val q = prepare(query, wbi, csrf)
        val httpUrl = (url.toHttpUrlOrNull() ?: throw ApiException(-1, "非法地址"))
            .newBuilder().addAll(q).build()
        val fb = FormBody.Builder()
        form.forEach { (k, v) -> if (v != null) fb.add(k, v) }
        if (csrf) Cookies.get("bili_jct")?.let { fb.add("csrf", it) }
        val req = Request.Builder().url(httpUrl).post(fb.build()).build()
        execute(req)
    }

    suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
        val u = if (url.startsWith("//")) "https:$url" else url
        val req = Request.Builder().url(u).get().build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw ApiException(resp.code, "HTTP ${resp.code}")
            resp.body?.string() ?: ""
        }
    }

    private suspend fun execute(req: Request): JsonObject = withContext(Dispatchers.IO) {
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw ApiException(resp.code, "HTTP ${resp.code}")
            val el = runCatching { json.parseToJsonElement(text) }.getOrNull()
                ?: throw ApiException(-1, "响应解析失败")
            el as? JsonObject ?: throw ApiException(-1, "响应格式异常")
        }
    }

    /** 启动时补齐 buvid3 / buvid4 / b_nut / bili_ticket，降低被风控概率 */
    suspend fun bootstrapCookies() {
        withContext(Dispatchers.IO) {
            runCatching {
                if (Cookies.get("buvid3") == null) {
                    val r = getJson("https://api.bilibili.com/x/frontend/finger/spi_v2")
                    r.obj("data")?.let { d ->
                        d.str("b_3").takeIf { it.isNotEmpty() }?.let { Cookies.put("buvid3", it) }
                        d.str("b_4").takeIf { it.isNotEmpty() }?.let { Cookies.put("buvid4", it) }
                    }
                }
                if (Cookies.get("b_nut") == null) Cookies.put("b_nut", (System.currentTimeMillis() / 1000).toString())
                val exp = Cookies.get("bili_ticket_expires")?.toLongOrNull() ?: 0L
                if (Cookies.get("bili_ticket") == null || exp < System.currentTimeMillis() / 1000 + 3600) {
                    val ts = System.currentTimeMillis() / 1000
                    val hex = hmacSha256("XgwSnGZ1p", "ts$ts")
                    val r = getJson(
                        "https://api.bilibili.com/bapis/bilibili.api.ticket.v1.Ticket/GenWebTicket",
                        mapOf("key_id" to "ec02", "hexsign" to hex, "context[ts]" to ts.toString()),
                    )
                    r.obj("data")?.str("ticket")?.takeIf { it.isNotEmpty() }?.let {
                        Cookies.put("bili_ticket", it)
                        Cookies.put("bili_ticket_expires", (ts + 259200).toString())
                    }
                }
            }
        }
    }

    private fun hmacSha256(key: String, msg: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(), "HmacSHA256"))
        return mac.doFinal(msg.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

/** B 站 WBI 签名 */
object Wbi {
    private val TAB = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41,
        13, 37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34,
        44, 52,
    )
    private var mixinKey: String? = null
    private var expireAt = 0L
    private val mutex = Mutex()
    private val filter = Regex("[!'()*]")

    private fun enc(s: String): String =
        URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("%7E", "~")

    suspend fun ensureKey(force: Boolean = false) {
        if (!force && mixinKey != null && System.currentTimeMillis() < expireAt) return
        mutex.withLock {
            if (!force && mixinKey != null && System.currentTimeMillis() < expireAt) return
            val res = runCatching { Net.getJson("https://api.bilibili.com/x/web-interface/nav") }.getOrNull() ?: return
            val wbi = res.obj("data")?.obj("wbi_img") ?: return
            val img = wbi.str("img_url").substringAfterLast("/").substringBefore(".")
            val sub = wbi.str("sub_url").substringAfterLast("/").substringBefore(".")
            if (img.isEmpty() || sub.isEmpty()) return
            val orig = img + sub
            mixinKey = TAB.joinToString("") { orig.getOrNull(it)?.toString() ?: "" }.take(32)
            expireAt = System.currentTimeMillis() + 6 * 3600_000L
        }
    }

    suspend fun sign(params: Map<String, String?>): Map<String, String?> {
        ensureKey()
        val key = mixinKey ?: return params
        val p = LinkedHashMap<String, String?>()
        params.forEach { (k, v) -> if (v != null) p[k] = v }
        p["wts"] = (System.currentTimeMillis() / 1000).toString()
        val query = p.entries
            .filter { it.value != null }
            .sortedBy { it.key }
            .joinToString("&") { (k, v) -> "${enc(k)}=${enc(v!!.replace(filter, ""))}" }
        p["w_rid"] = md5Hex(query + key)
        return p
    }
}
