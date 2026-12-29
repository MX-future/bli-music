package com.biu.music.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

fun JsonObject.str(key: String, def: String = ""): String {
    val e = this[key] ?: return def
    if (e is JsonNull) return def
    return if (e is JsonPrimitive) e.content else def
}

fun JsonObject.int(key: String, def: Int = 0): Int = str(key, "").toIntOrNull() ?: def
fun JsonObject.long(key: String, def: Long = 0L): Long = str(key, "").toLongOrNull() ?: def
fun JsonObject.dbl(key: String, def: Double = 0.0): Double = str(key, "").toDoubleOrNull() ?: def

fun JsonObject.bool(key: String, def: Boolean = false): Boolean {
    val e = this[key] ?: return def
    if (e is JsonNull) return def
    if (e is JsonPrimitive) return e.content == "true" || e.content == "1"
    return def
}

fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray

fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
fun JsonElement?.asArr(): JsonArray? = this as? JsonArray

fun JsonObject.objs(key: String): List<JsonObject> = arr(key)?.mapNotNull { it as? JsonObject } ?: emptyList()

fun JsonArray.objs(): List<JsonObject> = mapNotNull { it as? JsonObject }

/** 去掉搜索结果里的 <em class="keyword"> 高亮标签与 HTML 实体 */
fun String.stripHtml(): String =
    this.replace(Regex("<[^>]+>"), "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ").trim()

fun String.fixUrl(): String {
    var s = this.trim()
    if (s.isEmpty()) return s
    if (s.startsWith("//")) s = "https:$s"
    if (s.startsWith("http://")) s = "https://" + s.removePrefix("http://")
    return s
}

/** 给 B 站图片地址追加尺寸/格式处理后缀，减小流量与解码开销 */
fun String.thumb(w: Int, h: Int): String {
    val u = fixUrl()
    if (u.isEmpty() || u.contains('@')) return u
    return "$u@${w}w_${h}h_1c.webp"
}

fun String.faceThumb(size: Int = 160): String = thumb(size, size)
