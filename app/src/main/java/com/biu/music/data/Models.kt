package com.biu.music.data

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val bvid: String = "",
    val aid: Long = 0,
    val cid: Long = 0,
    val title: String = "",
    val author: String = "",
    val cover: String = "",
    val duration: Int = 0,
    val mid: Long = 0,
    val play: Long = 0,
)

@Serializable
data class UserInfo(
    val isLogin: Boolean = false,
    val mid: Long = 0,
    val uname: String = "",
    val face: String = "",
    val vip: Boolean = false,
    val level: Int = 0,
)

data class HistoryEntry(
    val kid: String,
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val title: String,
    val cover: String,
    val author: String,
    val authorMid: Long,
    val duration: Int,
    val progress: Int,
    val viewAt: Long,
)

data class Musician(
    val mid: Long,
    val name: String,
    val face: String,
    val sign: String = "",
    val fans: Long = 0,
    val videos: Int = 0,
)

data class FavFolder(
    val id: Long,
    val title: String,
    val cover: String,
    val count: Int,
)

data class VideoInfo(
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val title: String,
    val cover: String,
    val author: String,
    val mid: Long,
    val duration: Int,
)

data class AudioCandidate(
    val url: String,
    val backup: List<String>,
    val codecs: String,
    val bandwidth: Long,
    val label: String,
)

data class Paged<T>(
    val items: List<T>,
    val hasMore: Boolean,
    val total: Int = 0,
)

data class LyricLine(
    val timeMs: Long,
    val text: String,
)
