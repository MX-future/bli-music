package com.biu.music.player

import com.biu.music.core.ApiException
import com.biu.music.core.QualityMode
import com.biu.music.data.AudioCandidate
import com.biu.music.data.BiliApi
import com.biu.music.data.VideoInfo
import java.util.concurrent.ConcurrentHashMap

/** 解析视频对应的 DASH 音频流（带内存缓存与过期时间） */
object AudioResolver {
    data class Resolved(val info: VideoInfo, val candidates: List<AudioCandidate>)

    private data class CacheEntry(val resolved: Resolved, val expireAt: Long)

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val infoCache = ConcurrentHashMap<String, VideoInfo>()

    suspend fun resolve(bvid: String, force: Boolean = false): Resolved {
        val now = System.currentTimeMillis()
        // 缓存键带上音质优先度：切换设置后不会命中旧档位的候选列表
        val mode = QualityMode.get()
        val key = "$bvid#$mode"
        val c = cache[key]
        if (!force && c != null && c.expireAt > now && c.resolved.candidates.isNotEmpty()) return c.resolved

        val info = if (!force) infoCache[bvid] ?: BiliApi.view(bvid).also { infoCache[bvid] = it }
        else BiliApi.view(bvid).also { infoCache[bvid] = it }

        val cands = BiliApi.audioCandidates(bvid, info.cid, mode)
        if (cands.isEmpty()) throw ApiException(-1, "未获取到音频流（可能需要登录或该稿件无音频）")

        val r = Resolved(info, cands)
        cache[key] = CacheEntry(r, computeExpire(cands))
        return r
    }

    /** 取所有候选链接里最早的 deadline（提前 3 分钟过期），最长缓存 1 小时 */
    private fun computeExpire(cands: List<AudioCandidate>): Long {
        var expire = System.currentTimeMillis() + 3600_000L
        val regex = Regex("[?&]deadline=(\\d+)")
        cands.forEach { c ->
            val deadline = regex.find(c.url)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return@forEach
            val t = (deadline - 180) * 1000L
            if (t in 1..expire) expire = t
        }
        return expire
    }

    fun clear() {
        cache.clear()
        infoCache.clear()
    }
}
