package com.biu.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import com.biu.music.player.PlaybackService
import com.biu.music.player.PlayerController
import com.biu.music.ui.AppRoot
import com.biu.music.ui.theme.BiuTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 应用恒为深色主题：显式使用深色背景样式（浅色图标），避免系统浅色模式下状态栏图标变黑不可见
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        // 提前拉起播放服务（进程内单例，UI 直接控制 ExoPlayer）
        runCatching { startService(Intent(this, PlaybackService::class.java)) }
        requestNotificationPermission()
        handleIntent(intent)
        setContent {
            BiuTheme { AppRoot() }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { com.biu.music.data.UserStore.refresh() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** 处理来自通知 / 流体云胶囊的点击（打开全屏播放器）以及调试自检指令 */
    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_PLAYER, false)) {
            intent.removeExtra(PlaybackService.EXTRA_OPEN_PLAYER)
            PlayerController.requestOpenPlayer()
        }
        if (BuildConfig.DEBUG && intent.getBooleanExtra("demo_play", false)) {
            intent.removeExtra("demo_play")
            PlayerController.init(applicationContext)
            Handler(Looper.getMainLooper()).postDelayed({ PlayerController.playLocalDemo(applicationContext) }, 1200)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                runCatching { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001) }
            }
        }
    }
}
