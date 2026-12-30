package com.biu.music.core

/**
 * 音质优先度：决定从 playurl 返回的音频流（dash.flac / dash.dolby / dash.audio）里优先选用哪一档。
 * 只影响之后新播放的歌曲；切换后由调用方清空 AudioResolver 的缓存。
 */
object QualityMode {
    /** 无损优先：FLAC > 杜比 > 高码率 AAC（默认） */
    const val LOSSLESS = 0

    /** 高品优先：杜比 > 高码率 AAC，跳过无损 FLAC */
    const val HIGH = 1

    /** 省流优先：低码率 AAC 优先，跳过无损与杜比 */
    const val SAVER = 2

    const val COUNT = 3
    private const val KEY = "quality_mode"

    fun get(): Int = Prefs.getLong(KEY, LOSSLESS.toLong()).toInt().coerceIn(0, COUNT - 1)

    fun set(mode: Int) {
        Prefs.putLong(KEY, mode.coerceIn(0, COUNT - 1).toLong())
    }

    fun label(mode: Int): String = when (mode) {
        HIGH -> "高品优先"
        SAVER -> "省流优先"
        else -> "无损优先"
    }

    /** 设置项副标题：当前档位的取舍与大致流量 */
    fun summary(mode: Int): String = when (mode) {
        HIGH -> "杜比 > 192K，跳过无损 · 约 90~200 MB/小时"
        SAVER -> "优先 64K，其次 132K / 192K · 约 30 MB/小时"
        else -> "FLAC > 杜比 > 192K，音质最好 · 无损约 500 MB/小时"
    }

    /** 弹窗里的详细说明 */
    fun detail(mode: Int): String = when (mode) {
        HIGH -> "跳过无损 FLAC，优先杜比全景声与最高码率 AAC（192K > 132K > 64K），音质与流量的折中选择"
        SAVER -> "只用 AAC 有损音轨并优先最低码率（64K > 132K > 192K），最省流量，适合外放或流量紧张时"
        else -> "音质最好：优先无损 FLAC，其次杜比全景声，再按 192K > 132K > 64K 依次降级"
    }
}
