package com.biu.music.player

import com.biu.music.core.Cookies
import com.biu.music.core.Prefs
import com.biu.music.data.BiliApi
import com.biu.music.data.Track
import com.biu.music.data.UserStore
import com.biu.music.data.VideoInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.UUID

/** 播放心跳上报：让播放记录出现在 B 站「历史记录」中 */
object PlayReporter {
    private class Session(
        val id: String,
        val startTs: Long,
        val aid: Long,
        val cid: Long,
        val bvid: String,
        val duration: Int,
    ) {
        var maxPlayed: Int = 0
        var lastReportAt: Long = 0
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var current: Session? = null

    fun begin(track: Track, info: VideoInfo) {
        current = null
        if (!Prefs.getBool("report_history", true)) return
        if (!Cookies.isLoggedIn()) return
        val aid = info.aid.takeIf { it > 0 } ?: track.aid
        if (aid <= 0) return
        val cid = info.cid.takeIf { it > 0 } ?: track.cid
        if (cid <= 0) return
        val now = System.currentTimeMillis() / 1000
        val s = Session(
            id = UUID.randomUUID().toString().replace("-", ""),
            startTs = now, aid = aid, cid = cid, bvid = track.bvid,
            duration = info.duration.takeIf { it > 0 } ?: track.duration,
        )
        current = s
        scope.launch {
            runCatching {
                BiliApi.clickH5(s.aid, s.cid, UserStore.mid(), UserStore.level(), s.id, s.startTs)
            }
        }
    }

    /** playType：0 播放中 / 1 开始播放 / 2 暂停 / 3 继续播放 / 4 结束播放 */
    fun heartbeat(positionSec: Int, playType: Int = 0, force: Boolean = false) {
        val s = current ?: return
        val now = System.currentTimeMillis() / 1000
        val played = positionSec.coerceAtLeast(0)
        if (played > s.maxPlayed) s.maxPlayed = played
        if (!force && playType == 0 && now - s.lastReportAt < 30) return
        s.lastReportAt = now
        scope.launch {
            runCatching {
                BiliApi.heartbeat(
                    s.aid, s.bvid, s.cid, UserStore.mid(),
                    played.toLong(), s.duration.toLong(), s.maxPlayed.toLong(),
                    s.startTs, playType, s.id,
                )
            }
        }
    }

    fun end(positionSec: Int) {
        heartbeat(positionSec, 4, force = true)
        current = null
    }

    fun reset() {
        current = null
    }
}
