package com.biu.music.player

import android.content.Context
import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.biu.music.core.Prefs
import com.biu.music.data.AudioCandidate
import com.biu.music.data.BiliApi
import com.biu.music.data.LyricLine
import com.biu.music.data.Track
import com.biu.music.data.VideoInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** 播放控制器：队列、音质解析、歌词、自动下一首、错误重试、队列持久化 */
object PlayerController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(Track.serializer())

    private val _queue = MutableStateFlow<List<Track>>(emptyList())
    val queue: StateFlow<List<Track>> = _queue.asStateFlow()
    private val _index = MutableStateFlow(-1)
    val index: StateFlow<Int> = _index.asStateFlow()
    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing.asStateFlow()
    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()
    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()
    private val _loopMode = MutableStateFlow(Prefs.getLong("loop_mode", 0L).toInt().coerceIn(0, 2))
    val loopMode: StateFlow<Int> = _loopMode.asStateFlow()
    private val _quality = MutableStateFlow("")
    val quality: StateFlow<String> = _quality.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _lyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val lyrics: StateFlow<List<LyricLine>> = _lyrics.asStateFlow()
    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading: StateFlow<Boolean> = _lyricsLoading.asStateFlow()

    private var player: ExoPlayer? = null
    private var appContext: Context? = null
    private var candidates: List<AudioCandidate> = emptyList()
    private var candIndex = 0
    private var currentDurationSec = 0
    private var loadJob: Job? = null
    private var retryCount = 0
    private var pendingPlay = false

    val currentTrack: Track?
        get() = _queue.value.getOrNull(_index.value)

    init {
        runCatching {
            val raw = Prefs.getString("queue", null)
            if (!raw.isNullOrEmpty()) {
                val list = json.decodeFromString(serializer, raw)
                val idx = Prefs.getLong("queue_index", -1L).toInt()
                if (list.isNotEmpty() && idx in list.indices) {
                    _queue.value = list
                    _index.value = idx
                    _duration.value = list[idx].duration * 1000L
                }
            }
        }
        startTicker()
    }

    private fun startTicker() {
        scope.launch {
            var tick = 0
            while (isActive) {
                val p = player
                if (p != null && p.isPlaying) {
                    _position.value = p.currentPosition.coerceAtLeast(0)
                    if (p.duration > 0) _duration.value = p.duration
                    tick++
                    if (tick % 6 == 0) PlayReporter.heartbeat((p.currentPosition / 1000).toInt(), 0)
                }
                delay(500)
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playing.value = isPlaying
        }

        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_BUFFERING -> _buffering.value = true
                Player.STATE_READY -> {
                    _buffering.value = false
                    player?.let { if (it.duration > 0) _duration.value = it.duration }
                }
                Player.STATE_ENDED -> {
                    _buffering.value = false
                    onEnded()
                }
                Player.STATE_IDLE -> _buffering.value = false
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            handleError(error)
        }
    }

    /** 进程启动时尽早注入 Context，保证后台服务被杀后仍能重新拉起 */
    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    fun attach(p: ExoPlayer, ctx: Context) {
        player = p
        appContext = ctx.applicationContext
        p.addListener(listener)
        _playing.value = p.isPlaying
        if (pendingPlay) {
            pendingPlay = false
            loadAndPlay(auto = false)
        }
    }

    fun detach(p: ExoPlayer?) {
        if (p != null && player === p) {
            p.removeListener(listener)
            player = null
            _playing.value = false
            _buffering.value = false
        }
    }

    private fun ensureService() {
        if (player != null) return
        val ctx = appContext ?: return
        runCatching { ctx.startService(Intent(ctx, PlaybackService::class.java)) }
    }

    // ---------------- 队列操作 ----------------

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        if (tracks.isEmpty()) return
        ensureService()
        val list = if (tracks.size > 300) tracks.subList(0, 300).toList() else tracks
        val idx = startIndex.coerceIn(0, list.lastIndex)
        _queue.value = list
        _index.value = idx
        saveQueue()
        loadAndPlay(auto = false)
    }

    /** 播放单曲：已在队列中则跳转，否则插入到当前之后 */
    fun playTrack(track: Track) {
        ensureService()
        val q = _queue.value.toMutableList()
        val existing = q.indexOfFirst { it.bvid == track.bvid }
        if (existing >= 0) {
            _index.value = existing
        } else {
            val at = (_index.value + 1).coerceIn(0, q.size)
            q.add(at, track)
            _queue.value = q
            _index.value = at
        }
        saveQueue()
        loadAndPlay(auto = false)
    }

    /** 下一首播放 */
    fun playNext(track: Track) {
        val q = _queue.value.toMutableList()
        q.removeAll { it.bvid == track.bvid }
        val cur = _index.value.coerceAtLeast(-1)
        val at = (cur + 1).coerceIn(0, q.size)
        q.add(at, track)
        _queue.value = q
        if (_index.value >= at) _index.value = _index.value + 1
        saveQueue()
    }

    fun jumpTo(i: Int) {
        val q = _queue.value
        if (i !in q.indices || i == _index.value) return
        _index.value = i
        saveQueue()
        loadAndPlay(auto = false)
    }

    fun removeAt(i: Int) {
        val q = _queue.value.toMutableList()
        if (i !in q.indices) return
        val cur = _index.value
        q.removeAt(i)
        _queue.value = q
        when {
            q.isEmpty() -> {
                _index.value = -1
                player?.stop()
                saveQueue()
            }
            i < cur -> {
                _index.value = cur - 1
                saveQueue()
            }
            i == cur -> {
                _index.value = i.coerceAtMost(q.lastIndex)
                saveQueue()
                loadAndPlay(auto = false)
            }
            else -> saveQueue()
        }
    }

    fun clearQueue() {
        _queue.value = emptyList()
        _index.value = -1
        player?.stop()
        saveQueue()
    }

    // ---------------- 播放控制 ----------------

    fun toggle() {
        ensureService()
        val p = player ?: return
        if (p.playbackState == Player.STATE_IDLE || p.playbackState == Player.STATE_ENDED) {
            if (currentTrack != null) loadAndPlay(false)
            return
        }
        if (p.isPlaying) {
            p.pause()
            PlayReporter.heartbeat((p.currentPosition / 1000).toInt(), 2, force = true)
        } else {
            p.play()
            PlayReporter.heartbeat((p.currentPosition / 1000).toInt(), 3, force = true)
        }
    }

    fun pause() {
        player?.pause()
    }

    fun seekTo(ms: Long) {
        val p = player ?: return
        val max = _duration.value.coerceAtLeast(0)
        val target = ms.coerceIn(0, if (max > 0) max else ms.coerceAtLeast(0))
        p.seekTo(target)
        _position.value = target
    }

    fun next() = nextInternal(auto = false)

    fun prev() {
        val q = _queue.value
        if (q.isEmpty()) return
        val p = player
        if (p != null && p.playbackState != Player.STATE_IDLE && p.currentPosition > 4000) {
            p.seekTo(0)
            return
        }
        val cur = _index.value
        _index.value = if (cur - 1 >= 0) cur - 1 else q.lastIndex
        saveQueue()
        loadAndPlay(false)
    }

    private fun nextInternal(auto: Boolean) {
        val q = _queue.value
        if (q.isEmpty()) return
        val cur = _index.value
        val next = when (_loopMode.value) {
            2 -> {
                if (q.size <= 1) 0 else {
                    var r = cur
                    while (r == cur) r = (0 until q.size).random()
                    r
                }
            }
            else -> if (cur + 1 < q.size) cur + 1 else 0
        }
        if (next < 0) {
            player?.pause()
            return
        }
        _index.value = next
        saveQueue()
        loadAndPlay(auto)
    }

    fun cycleLoopMode() {
        val next = (_loopMode.value + 1) % 3
        _loopMode.value = next
        Prefs.putLong("loop_mode", next.toLong())
    }

    private fun onEnded() {
        val p = player ?: return
        PlayReporter.heartbeat(currentDurationSec, 4, force = true)
        if (_loopMode.value == 1) {
            p.seekTo(0)
            p.playWhenReady = true
            return
        }
        nextInternal(auto = true)
    }

    // ---------------- 加载与错误处理 ----------------

    private fun loadAndPlay(auto: Boolean) {
        val track = currentTrack ?: return
        val p = player ?: run {
            pendingPlay = true
            ensureService()
            return
        }
        loadJob?.cancel()
        _error.value = null
        _loading.value = true
        _buffering.value = false
        _quality.value = ""
        _lyrics.value = emptyList()
        _lyricsLoading.value = false
        _position.value = 0L
        currentDurationSec = track.duration
        _duration.value = track.duration * 1000L
        PlayReporter.reset()

        loadJob = scope.launch {
            try {
                val resolved = AudioResolver.resolve(track.bvid, force = false)
                if (!isActive) return@launch
                val info = resolved.info
                currentDurationSec = info.duration.takeIf { it > 0 } ?: track.duration
                _duration.value = currentDurationSec * 1000L
                updateTrackMeta(info)
                candidates = resolved.candidates
                candIndex = 0
                retryCount = 0
                _loading.value = false
                prepare(candidates[0], 0L)
                val t = currentTrack ?: track
                PlayReporter.begin(t, info)
                loadLyrics(track.bvid, info.cid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _loading.value = false
                _error.value = e.message ?: "加载失败"
                if (auto && _queue.value.size > 1) {
                    delay(800)
                    nextInternal(auto = true)
                }
            }
        }
        // p 仅用于确保非空
        if (p.playbackState == Player.STATE_IDLE) _buffering.value = false
    }

    private fun updateTrackMeta(info: VideoInfo) {
        val q = _queue.value.toMutableList()
        val i = _index.value
        if (i !in q.indices) return
        val t = q[i]
        val nt = t.copy(
            title = t.title.ifEmpty { info.title },
            author = t.author.ifEmpty { info.author },
            cover = t.cover.ifEmpty { info.cover },
            duration = if (t.duration <= 0) info.duration else t.duration,
            aid = info.aid,
            cid = info.cid,
            mid = if (t.mid == 0L) info.mid else t.mid,
        )
        if (nt != t) {
            q[i] = nt
            _queue.value = q
            saveQueue()
        }
    }

    private fun prepare(c: AudioCandidate, seekMs: Long) {
        val p = player ?: return
        val track = currentTrack ?: return
        _quality.value = c.label
        val item = MediaItem.Builder().setUri(c.url).setMediaId(track.bvid).build()
        p.setMediaItem(item)
        p.prepare()
        if (seekMs > 0) p.seekTo(seekMs)
        p.playWhenReady = true
    }

    private fun handleError(error: PlaybackException) {
        val track = currentTrack ?: return
        val pos = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
        scope.launch {
            if (candIndex + 1 < candidates.size) {
                candIndex++
                prepare(candidates[candIndex], pos)
                return@launch
            }
            if (retryCount < 1) {
                retryCount++
                _buffering.value = true
                val r = runCatching { AudioResolver.resolve(track.bvid, force = true) }.getOrNull()
                if (r != null && r.candidates.isNotEmpty()) {
                    candidates = r.candidates
                    candIndex = 0
                    prepare(candidates[0], pos)
                    return@launch
                }
            }
            _buffering.value = false
            _error.value = "播放失败，已跳到下一首"
            delay(600)
            _error.value = null
            if (_queue.value.size > 1) nextInternal(auto = true)
        }
    }

    private fun loadLyrics(bvid: String, cid: Long) {
        _lyricsLoading.value = true
        scope.launch {
            val l = runCatching { BiliApi.lyrics(bvid, cid) }.getOrDefault(emptyList())
            if (currentTrack?.bvid == bvid) {
                _lyrics.value = l
                _lyricsLoading.value = false
            }
        }
    }

    private fun saveQueue() {
        runCatching {
            Prefs.putString("queue", json.encodeToString(serializer, _queue.value))
            Prefs.putLong("queue_index", _index.value.toLong())
        }
    }

    fun clearError() {
        _error.value = null
    }
}
