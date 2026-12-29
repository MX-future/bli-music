package com.biu.music

import android.app.Application
import com.biu.music.core.Cookies
import com.biu.music.core.ImgLoader
import com.biu.music.core.Net
import com.biu.music.core.Prefs
import com.biu.music.player.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BiuApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Cookies.init()
        ImgLoader.init(this)
        PlayerController.init(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { Net.bootstrapCookies() }
        }
    }
}
