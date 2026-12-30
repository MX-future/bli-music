package com.biu.music.player

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.biu.music.MainActivity
import com.biu.music.R
import com.biu.music.core.ORIGIN
import com.biu.music.core.REFERER
import com.biu.music.core.UA

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()

        val headers = mapOf(
            "Referer" to REFERER,
            "User-Agent" to UA,
            "Origin" to ORIGIN,
        )
        val httpFactory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(headers)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)

        // 按 scheme 分流：http/https 走带 B 站请求头的 HttpDataSource，file/content 走本地数据源
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val audioAttrs = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        // 点击通知 / 流体云胶囊 / 锁屏卡片时直接打开全屏播放器
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        player = p
        session = MediaSession.Builder(this, SessionPlayer(p))
            .setSessionActivity(openApp)
            .build()

        val provider = DefaultMediaNotificationProvider.Builder(this).build()
        provider.setSmallIcon(R.drawable.ic_stat_music)
        setMediaNotificationProvider(provider)

        PlayerController.attach(p, this)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        PlayerController.detach(player)
        session?.release()
        session = null
        player?.release()
        player = null
        super.onDestroy()
    }

    /**
     * 会话播放器包装。应用自己维护播放队列，ExoPlayer 里始终只有当前这一首，
     * 只有一首且未开启循环时 hasNextMediaItem() 为 false，ExoPlayer 就不会声明 COMMAND_SEEK_TO_NEXT，
     * 媒体会话的 PlaybackState 里因此缺少 ACTION_SKIP_TO_NEXT，系统媒体控件（流体云展开面板、锁屏、蓝牙设备）
     * 只会显示“上一曲”而不会显示“下一曲”。
     * 这里显式补上上一曲 / 下一曲能力，并把系统下发的切换命令转回 PlayerController 的队列逻辑。
     */
    @OptIn(UnstableApi::class)
    private class SessionPlayer(player: Player) : ForwardingPlayer(player) {
        override fun getAvailableCommands(): Player.Commands {
            val base = super.getAvailableCommands()
            // 没有加载媒体（时间线为空）时不额外声明，避免空会话也暴露切歌按钮
            if (!base.contains(Player.COMMAND_SEEK_TO_PREVIOUS)) return base
            return base.buildUpon()
                .addAll(
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                )
                .build()
        }

        override fun seekToNext() = PlayerController.next()

        override fun seekToNextMediaItem() = PlayerController.next()

        override fun seekToPrevious() = PlayerController.prev()

        override fun seekToPreviousMediaItem() = PlayerController.prev()
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "open_player"
    }
}
