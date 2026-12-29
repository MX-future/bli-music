package com.biu.music.data

import com.biu.music.core.Cookies
import com.biu.music.core.Net
import com.biu.music.core.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object UserStore {
    private val _user = MutableStateFlow(UserInfo())
    val user: StateFlow<UserInfo> = _user.asStateFlow()

    suspend fun refresh(): UserInfo {
        val u = runCatching { BiliApi.nav() }.getOrNull()
        if (u != null) {
            _user.value = u
            if (u.isLogin) {
                runCatching { Prefs.putString("user_cache", Net.json.encodeToString(UserInfo.serializer(), u)) }
            } else {
                Prefs.remove("user_cache")
            }
            return u
        }
        // 网络异常：已有登录态或本地 Cookie 时保持已登录展示，避免误显示为未登录
        if (_user.value.isLogin) return _user.value
        if (Cookies.isLoggedIn()) {
            val cached = Prefs.getString("user_cache", null)?.let {
                runCatching { Net.json.decodeFromString(UserInfo.serializer(), it) }.getOrNull()
            }
            val fallback = cached ?: UserInfo(isLogin = true, mid = Cookies.mid(), uname = "B 站用户")
            _user.value = fallback
            return fallback
        }
        _user.value = UserInfo()
        return _user.value
    }

    fun clear() {
        _user.value = UserInfo()
        Prefs.remove("user_cache")
    }

    fun level(): Int = _user.value.level
    fun mid(): Long = _user.value.mid.takeIf { it > 0 } ?: Cookies.mid()
}
