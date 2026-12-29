package com.biu.music.core

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        if (sp == null) sp = ctx.applicationContext.getSharedPreferences("biu", Context.MODE_PRIVATE)
    }

    private fun p(): SharedPreferences = sp!!

    fun getString(k: String, d: String? = null): String? = p().getString(k, d)
    fun putString(k: String, v: String?) { p().edit().putString(k, v).apply() }
    fun getBool(k: String, d: Boolean = false): Boolean = p().getBoolean(k, d)
    fun putBool(k: String, v: Boolean) { p().edit().putBoolean(k, v).apply() }
    fun getLong(k: String, d: Long = 0L): Long = p().getLong(k, d)
    fun putLong(k: String, v: Long) { p().edit().putLong(k, v).apply() }
    fun remove(k: String) { p().edit().remove(k).apply() }
    fun clearAll() { p().edit().clear().apply() }
}
