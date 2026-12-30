package com.biu.music.data

import com.biu.music.core.ApiException
import com.biu.music.core.Net
import com.biu.music.core.QualityMode
import com.biu.music.core.asArr
import com.biu.music.core.asObj
import com.biu.music.core.fixUrl
import com.biu.music.core.int
import com.biu.music.core.long
import com.biu.music.core.obj
import com.biu.music.core.objs
import com.biu.music.core.arr
import com.biu.music.core.bool
import com.biu.music.core.dbl
import com.biu.music.core.parseDuration
import com.biu.music.core.str
import com.biu.music.core.stripHtml
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** B 站 Web 接口封装（对应 biu 的 src/service 层） */
object BiliApi {
    private const val API = "https://api.bilibili.com"
    private const val PASSPORT = "https://passport.bilibili.com"
    private const val SEARCH = "https://s.search.bilibili.com"

    private fun JsonObject.ok(): JsonObject {
        val c = int("code", 0)
        if (c != 0) {
            val msg = str("message", "").ifEmpty { "请求失败($c)" }
            throw ApiException(c, if (c == -412) "请求被 B 站风控拦截，请稍后再试" else if (c == -101) "账号未登录" else msg)
        }
        return this
    }

    // ---------------- 账号 ----------------

    suspend fun nav(): UserInfo {
        // 网络异常向上抛出，由 UserStore 决定是否沿用本地登录态
        val res = Net.getJson("$API/x/web-interface/nav")
        val d = res.obj("data") ?: return UserInfo()
        if (!d.bool("isLogin")) return UserInfo()
        return UserInfo(
            isLogin = d.bool("isLogin"),
            mid = d.long("mid"),
            uname = d.str("uname"),
            face = d.str("face").fixUrl(),
            vip = d.int("vipStatus") == 1 || d.int("vipType") > 0,
            level = d.obj("level_info")?.int("current_level") ?: 0,
        )
    }

    suspend fun qrGenerate(): Pair<String, String> {
        val res = Net.getJson("$PASSPORT/x/passport-login/web/qrcode/generate")
        val d = res.obj("data") ?: throw ApiException(-1, res.str("message", "获取二维码失败"))
        val url = d.str("url")
        val key = d.str("qrcode_key")
        if (url.isEmpty() || key.isEmpty()) throw ApiException(-1, "获取二维码失败")
        return url to key
    }

    /** 返回 (状态码, 消息)：0 成功 / 86038 失效 / 86090 已扫码待确认 / 86101 未扫码 */
    suspend fun qrPoll(key: String): Pair<Int, String> {
        val res = Net.getJson("$PASSPORT/x/passport-login/web/qrcode/poll", mapOf("qrcode_key" to key))
        val d = res.obj("data") ?: return -1 to res.str("message", "登录失败")
        return d.int("code", -1) to d.str("message")
    }

    // ---------------- 搜索 ----------------

    suspend fun suggest(term: String): List<String> {
        if (term.isBlank()) return emptyList()
        val res = runCatching {
            Net.getJson(
                "$SEARCH/main/suggest",
                mapOf(
                    "term" to term, "main_ver" to "v1", "func" to "suggest", "suggest_type" to "accurate",
                    "sub_type" to "tag", "tag_num" to "10", "rnd" to System.currentTimeMillis().toString(),
                ),
            )
        }.getOrNull() ?: return emptyList()
        return res.obj("result")?.objs("tag")?.mapNotNull { o ->
            val v = o.str("term").ifEmpty { o.str("value") }.stripHtml()
            v.takeIf { it.isNotEmpty() }
        } ?: emptyList()
    }

    suspend fun searchVideos(keyword: String, page: Int, order: String, musicOnly: Boolean): Paged<Track> {
        val params = mutableMapOf<String, String?>(
            "search_type" to "video",
            "keyword" to keyword,
            "page" to page.toString(),
            "page_size" to "24",
            "order" to order,
        )
        if (musicOnly) params["tids"] = "3"
        val res = Net.getJson("$API/x/web-interface/wbi/search/type", params, wbi = true).ok()
        val data = res.obj("data")
        val list = data?.objs("result").orEmpty().mapNotNull { o ->
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) return@mapNotNull null
            Track(
                bvid = bvid,
                aid = o.long("aid"),
                title = o.str("title").stripHtml(),
                author = o.str("author").stripHtml(),
                cover = o.str("pic").fixUrl(),
                duration = parseDuration(o.str("duration")),
                mid = o.long("mid"),
                play = o.long("play"),
            )
        }
        val total = data?.int("numResults") ?: 0
        return Paged(list, list.isNotEmpty() && page * 24 < total.coerceAtMost(1000), total)
    }

    suspend fun searchUsers(keyword: String, page: Int): Paged<Musician> {
        val res = Net.getJson(
            "$API/x/web-interface/wbi/search/type",
            mapOf("search_type" to "bili_user", "keyword" to keyword, "page" to page.toString(), "page_size" to "20"),
            wbi = true,
        ).ok()
        val data = res.obj("data")
        val list = data?.objs("result").orEmpty().mapNotNull { o ->
            val mid = o.long("mid")
            if (mid == 0L) return@mapNotNull null
            Musician(
                mid = mid,
                name = o.str("uname").stripHtml(),
                face = o.str("upic").fixUrl(),
                sign = o.str("usign").stripHtml(),
                fans = o.long("fans"),
                videos = o.int("videos"),
            )
        }
        return Paged(list, list.size >= 20)
    }

    // ---------------- 推荐 ----------------

    suspend fun newMusic(): List<Track> {
        val res = runCatching {
            Net.getJson("$API/x/centralization/interface/new/music", mapOf("plat" to "2", "web_location" to "333.1351"), csrf = true)
        }.getOrNull() ?: return emptyList()
        return res.obj("data")?.objs("list").orEmpty().mapNotNull { o ->
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) return@mapNotNull null
            Track(
                bvid = bvid, aid = o.long("aid"), cid = o.long("cid"),
                title = o.str("music_title").stripHtml(), author = o.str("author").stripHtml(),
                cover = o.str("cover").fixUrl(), mid = 0,
            )
        }
    }

    suspend fun newMusicBanner(): List<Track> {
        val res = runCatching {
            Net.getJson("$API/x/centralization/interface/new/music/banner", mapOf("web_location" to "333.1351"), csrf = true)
        }.getOrNull() ?: return emptyList()
        return res.obj("data")?.objs("list").orEmpty().mapNotNull { o ->
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) return@mapNotNull null
            Track(
                bvid = bvid, aid = o.long("aid"), cid = o.long("cid"),
                title = o.str("archive_title").stripHtml(), author = o.str("author").stripHtml(),
                cover = o.str("cover").fixUrl(), mid = 0,
            )
        }
    }

    /** 音乐综合榜（流行） */
    suspend fun musicRank(page: Int): Paged<Track> {
        val res = Net.getJson(
            "$API/x/centralization/interface/music/comprehensive/web/rank",
            mapOf("pn" to page.toString(), "ps" to "20", "web_location" to "333.1351"),
        ).ok()
        val list = res.obj("data")?.objs("list").orEmpty().mapNotNull { o ->
            val ra = o.obj("related_archive")
            val bvid = ra?.str("bvid")?.ifEmpty { null } ?: o.str("bvid")
            if (bvid.isEmpty()) return@mapNotNull null
            Track(
                bvid = bvid,
                aid = ra?.str("aid")?.toLongOrNull() ?: o.long("aid"),
                cid = ra?.str("cid")?.toLongOrNull() ?: 0L,
                title = (ra?.str("title")?.ifEmpty { null } ?: o.str("music_title")).stripHtml(),
                author = (ra?.str("username")?.ifEmpty { null } ?: o.str("author")).stripHtml(),
                cover = (ra?.str("cover")?.ifEmpty { null } ?: o.str("cover")).fixUrl(),
                duration = ra?.int("duration") ?: 0,
                mid = ra?.long("uid") ?: 0L,
                play = ra?.long("vv_count") ?: 0L,
            )
        }
        return Paged(list, list.size >= 20)
    }

    /** 分区推荐：1003 音乐 / 1007 鬼畜 */
    suspend fun regionRcmd(region: Int, page: Int): Paged<Track> {
        val res = Net.getJson(
            "$API/x/web-interface/region/feed/rcmd",
            mapOf(
                "display_id" to page.toString(), "request_cnt" to "15", "from_region" to region.toString(),
                "device" to "web", "plat" to "30", "web_location" to "333.40138",
            ),
            wbi = true,
        ).ok()
        val list = res.obj("data")?.objs("archives").orEmpty().mapNotNull { o ->
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) return@mapNotNull null
            Track(
                bvid = bvid, aid = o.long("aid"), cid = o.long("cid"),
                title = o.str("title").stripHtml(),
                author = o.obj("author")?.str("name").orEmpty(),
                cover = o.str("cover").fixUrl(),
                duration = o.int("duration"),
                mid = o.obj("author")?.long("mid") ?: 0L,
                play = o.obj("stat")?.long("view") ?: 0L,
            )
        }
        return Paged(list, list.size >= 15)
    }

    // ---------------- 历史 / 稍后再看 ----------------

    suspend fun history(page: Int): Paged<HistoryEntry> {
        val res = Net.getJson("$API/x/web-interface/history/search", mapOf("pn" to page.toString(), "business" to "archive")).ok()
        val data = res.obj("data")
        val list = data?.objs("list").orEmpty().mapNotNull { o ->
            val h = o.obj("history") ?: return@mapNotNull null
            val bvid = h.str("bvid").ifEmpty { o.str("bvid") }
            if (bvid.isEmpty()) return@mapNotNull null
            val aid = h.long("oid").takeIf { it > 0 } ?: o.long("aid")
            val rawKid = o.str("kid").ifEmpty { o.long("aid").toString() }
            val kid = if (rawKid.contains("_")) rawKid else "${h.str("business", "archive")}_$rawKid"
            HistoryEntry(
                kid = kid, bvid = bvid, aid = aid, cid = h.long("cid"),
                title = o.str("title").stripHtml(), cover = o.str("cover").fixUrl(),
                author = o.str("author_name").stripHtml(), authorMid = o.long("author_mid"),
                duration = o.int("duration"), progress = o.int("progress"), viewAt = o.long("view_at"),
            )
        }
        return Paged(list, data?.bool("has_more") ?: false)
    }

    suspend fun historyDelete(kid: String) {
        Net.postForm("$API/x/v2/history/delete", mapOf("kid" to kid), csrf = true).ok()
    }

    suspend fun historyClear() {
        Net.postForm("$API/x/v2/history/clear", emptyMap(), csrf = true).ok()
    }

    suspend fun toview(page: Int): Paged<Track> {
        val res = Net.getJson("$API/x/v2/history/toview/web", mapOf("pn" to page.toString(), "ps" to "20"), wbi = true).ok()
        val list = res.obj("data")?.objs("list").orEmpty().mapNotNull { o ->
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) return@mapNotNull null
            Track(
                bvid = bvid, aid = o.long("aid"), cid = o.long("cid"),
                title = o.str("title").stripHtml(),
                author = o.obj("owner")?.str("name").orEmpty(),
                cover = o.str("pic").fixUrl(), duration = o.int("duration"),
                mid = o.obj("owner")?.long("mid") ?: 0L, play = o.obj("stat")?.long("view") ?: 0L,
            )
        }
        return Paged(list, list.size >= 20)
    }

    // ---------------- 收藏夹 ----------------

    suspend fun favFolders(mid: Long): List<FavFolder> {
        val res = Net.getJson("$API/x/v3/fav/folder/created/list", mapOf("up_mid" to mid.toString(), "ps" to "50")).ok()
        return res.obj("data")?.objs("list").orEmpty().map { o ->
            FavFolder(o.long("id"), o.str("title").stripHtml(), o.str("cover").fixUrl(), o.int("media_count"))
        }
    }

    suspend fun favResources(mediaId: Long, page: Int): Paged<Track> {
        val res = Net.getJson(
            "$API/x/v3/fav/resource/list",
            mapOf("media_id" to mediaId.toString(), "ps" to "20", "pn" to page.toString(), "platform" to "web", "order" to "mtime"),
        ).ok()
        val data = res.obj("data")
        val list = data?.objs("medias").orEmpty().mapNotNull { o ->
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) return@mapNotNull null
            Track(
                bvid = bvid, aid = o.long("id"), title = o.str("title").stripHtml(),
                author = o.obj("upper")?.str("name").orEmpty(), cover = o.str("cover").fixUrl(),
                duration = o.int("duration"), mid = o.obj("upper")?.long("mid") ?: 0L,
                play = o.obj("cnt_info")?.long("play") ?: 0L,
            )
        }
        return Paged(list, data?.bool("has_more") ?: false)
    }

    // ---------------- UP 主 ----------------

    suspend fun spaceVideos(mid: Long, page: Int, order: String): Paged<Track> {
        val res = Net.getJson(
            "$API/x/space/wbi/arc/search",
            mapOf("mid" to mid.toString(), "ps" to "30", "pn" to page.toString(), "order" to order),
            wbi = true,
        ).ok()
        val data = res.obj("data")
        val list = data?.obj("list")?.objs("vlist").orEmpty().mapNotNull { o ->
            val bvid = o.str("bvid")
            if (bvid.isEmpty()) return@mapNotNull null
            Track(
                bvid = bvid, aid = o.long("aid"), title = o.str("title").stripHtml(),
                author = o.str("author"), cover = o.str("pic").fixUrl(),
                duration = parseDuration(o.str("length")), mid = o.long("mid"), play = o.long("play"),
            )
        }
        val total = data?.obj("page")?.int("count") ?: 0
        return Paged(list, page * 30 < total, total)
    }

    suspend fun userCard(mid: Long): Musician {
        val res = runCatching { Net.getJson("$API/x/web-interface/card", mapOf("mid" to mid.toString(), "photo" to "false")) }.getOrNull()
        val card = res?.obj("data")?.obj("card")
        return Musician(
            mid = mid,
            name = card?.str("name")?.ifEmpty { null } ?: "UP 主",
            face = card?.str("face").orEmpty().fixUrl(),
            sign = card?.str("sign").orEmpty(),
            fans = res?.obj("data")?.long("follower") ?: 0L,
            videos = card?.int("videos") ?: 0,
        )
    }

    // ---------------- 播放 ----------------

    suspend fun view(bvid: String): VideoInfo {
        val res = Net.getJson("$API/x/web-interface/view", mapOf("bvid" to bvid)).ok()
        val d = res.obj("data") ?: throw ApiException(-1, "视频信息为空")
        return VideoInfo(
            bvid = d.str("bvid").ifEmpty { bvid },
            aid = d.long("aid"),
            cid = d.long("cid"),
            title = d.str("title").stripHtml(),
            cover = d.str("pic").fixUrl(),
            author = d.obj("owner")?.str("name").orEmpty(),
            mid = d.obj("owner")?.long("mid") ?: 0L,
            duration = d.int("duration"),
        )
    }

    private fun candidate(a: JsonObject, label: String): AudioCandidate? {
        val url = a.str("baseUrl").ifEmpty { a.str("base_url") }
        val backups = (a.arr("backupUrl") ?: a.arr("backup_url"))
            ?.mapNotNull { (it as? JsonPrimitive)?.content }?.filter { it.isNotEmpty() } ?: emptyList()
        val finalUrl = url.ifEmpty { backups.firstOrNull() ?: return null }
        return AudioCandidate(
            url = finalUrl,
            backup = if (url.isEmpty()) backups.drop(1) else backups,
            codecs = a.str("codecs"),
            bandwidth = a.long("bandwidth"),
            label = label,
        )
    }

    /**
     * 拉取 DASH 音频流，按音质优先度 [mode] 排序（候选顺序即失败时的降级顺序）：
     * - 无损优先：FLAC > 杜比 > 码率降序 AAC
     * - 高品优先：杜比 > 码率降序 AAC（跳过 FLAC）
     * - 省流优先：码率升序 AAC（跳过 FLAC / 杜比）
     */
    suspend fun audioCandidates(bvid: String, cid: Long, mode: Int = QualityMode.get()): List<AudioCandidate> {
        val res = Net.getJson(
            "$API/x/player/wbi/playurl",
            mapOf("bvid" to bvid, "cid" to cid.toString(), "fnval" to "4048", "fnver" to "0", "fourk" to "1"),
            wbi = true,
        ).ok()
        val dash = res.obj("data")?.obj("dash") ?: return emptyList()
        val flac = dash.obj("flac")?.obj("audio")?.let { candidate(it, "无损 FLAC") }
        val dolby = dash.obj("dolby")?.objs("audio")?.firstOrNull()?.let { candidate(it, "杜比全景声") }
        val aac = dash.objs("audio").mapNotNull { a ->
            val codecs = a.str("codecs").lowercase()
            val bw = a.long("bandwidth")
            val label = when {
                codecs.contains("ec-3") -> "杜比"
                bw >= 190_000 -> "192K"
                bw >= 130_000 -> "132K"
                else -> "64K"
            }
            candidate(a, label)
        }.sortedByDescending { it.bandwidth }
        return when (mode) {
            QualityMode.SAVER -> aac.sortedBy { it.bandwidth }.ifEmpty { listOfNotNull(flac, dolby) }
            QualityMode.HIGH -> (listOfNotNull(dolby) + aac).ifEmpty { listOfNotNull(flac) }
            else -> listOfNotNull(flac, dolby) + aac
        }
    }

    /** 歌词：来自 /x/player/wbi/v2 的字幕列表（多为 AI 字幕） */
    suspend fun lyrics(bvid: String, cid: Long): List<LyricLine> {
        val res = runCatching {
            Net.getJson("$API/x/player/wbi/v2", mapOf("bvid" to bvid, "cid" to cid.toString()), wbi = true)
        }.getOrNull() ?: return emptyList()
        val subs = res.obj("data")?.obj("subtitle")?.objs("subtitles") ?: return emptyList()
        val sub = subs.firstOrNull { it.str("lan").startsWith("zh") } ?: subs.firstOrNull() ?: return emptyList()
        val url = sub.str("subtitle_url").ifEmpty { sub.str("subtitle_url_v2") }
        if (url.isEmpty()) return emptyList()
        val text = runCatching { Net.getText(url) }.getOrNull() ?: return emptyList()
        val arr = runCatching { Net.json.parseToJsonElement(text).asObj()?.arr("body") }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val content = o.str("content").replace(Regex("^[♪♫]+|[♪♫]+$"), "").trim()
            if (content.isEmpty()) null else LyricLine((o.dbl("from") * 1000).toLong(), content)
        }.sortedBy { it.timeMs }
    }

    // ---------------- 播放上报 ----------------

    suspend fun clickH5(aid: Long, cid: Long, mid: Long, lv: Int, session: String, startTs: Long) {
        Net.postForm(
            "$API/x/click-interface/click/web/h5",
            form = mapOf(
                "aid" to aid.toString(), "cid" to cid.toString(),
                "mid" to mid.takeIf { it > 0 }?.toString(), "lv" to lv.toString(),
                "type" to "3", "sub_type" to "0", "ftime" to startTs.toString(), "stime" to startTs.toString(),
                "session" to session, "referer_url" to "https://www.bilibili.com/video/", "outer" to "0", "platform" to "web",
            ),
            query = mapOf(
                "w_aid" to aid.toString(), "w_type" to "3", "w_ftime" to startTs.toString(),
                "w_stime" to startTs.toString(), "web_location" to "1315873",
            ),
            wbi = true, csrf = true,
        ).ok()
    }

    suspend fun heartbeat(
        aid: Long, bvid: String, cid: Long, mid: Long, played: Long, duration: Long,
        maxPlayed: Long, startTs: Long, playType: Int, session: String,
    ) {
        Net.postForm(
            "$API/x/click-interface/web/heartbeat",
            form = mapOf(
                "aid" to aid.toString(), "bvid" to bvid, "cid" to cid.toString(),
                "mid" to mid.takeIf { it > 0 }?.toString(),
                "played_time" to played.toString(), "realtime" to played.toString(), "real_played_time" to played.toString(),
                "video_duration" to duration.toString(), "last_play_progress_time" to maxPlayed.toString(),
                "max_play_progress_time" to maxPlayed.toString(), "start_ts" to startTs.toString(),
                "dt" to "2", "outer" to "0", "play_type" to playType.toString(), "session" to session,
            ),
            query = mapOf(
                "w_start_ts" to startTs.toString(), "w_mid" to mid.takeIf { it > 0 }?.toString(),
                "w_aid" to aid.toString(), "w_dt" to "2", "w_realtime" to played.toString(),
                "w_playedtime" to played.toString(), "w_real_played_time" to played.toString(),
                "w_video_duration" to duration.toString(), "w_last_play_progress_time" to maxPlayed.toString(),
                "web_location" to "1315873",
            ),
            wbi = true, csrf = true,
        ).ok()
    }
}
