package com.biu.music.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

fun fmtCount(n: Long): String {
    if (n <= 0) return "0"
    return when {
        n >= 100_000_000L -> String.format(Locale.CHINA, "%.1f亿", n / 100_000_000.0)
        n >= 10_000L -> String.format(Locale.CHINA, "%.1f万", n / 10_000.0)
        else -> n.toString()
    }
}

fun fmtCount(s: String?): String = fmtCount(s?.toLongOrNull() ?: 0L)

/** 秒 -> m:ss 或 h:mm:ss */
fun fmtDuration(sec: Long): String {
    val s = sec.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val ss = s % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, ss) else String.format(Locale.US, "%d:%02d", m, ss)
}

fun fmtMs(ms: Long): String = fmtDuration(ms / 1000)

/** "mm:ss" / "hh:mm:ss" 或纯秒数 -> 秒 */
fun parseDuration(v: Any?): Int {
    val s = v?.toString()?.trim() ?: return 0
    if (s.isEmpty()) return 0
    s.toIntOrNull()?.let { return it }
    val parts = s.split(":").mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> 0
    }
}

fun fmtRelativeTime(tsSec: Long): String {
    if (tsSec <= 0) return ""
    val now = System.currentTimeMillis() / 1000
    val diff = now - tsSec
    return when {
        diff < 60 -> "刚刚"
        diff < 3600 -> "${diff / 60} 分钟前"
        diff < 86400 -> "${diff / 3600} 小时前"
        diff < 86400 * 2 -> "昨天"
        diff < 86400 * 30 -> "${diff / 86400} 天前"
        else -> SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(tsSec * 1000))
    }
}

fun fmtDate(tsSec: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(tsSec * 1000))

fun md5Hex(s: String): String {
    val md = java.security.MessageDigest.getInstance("MD5")
    return md.digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

fun absDiff(a: Long, b: Long): Long = abs(a - b)
