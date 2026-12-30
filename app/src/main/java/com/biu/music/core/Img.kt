package com.biu.music.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** 轻量图片加载器：OkHttp + 内存 LruCache + 磁盘缓存 + 降采样解码（替代 Coil，减小体积） */
object ImgLoader {
    private var cacheDir: File? = null
    private val mem: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(
        (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt().coerceAtMost(40 * 1024),
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun init(ctx: Context) {
        cacheDir = File(ctx.cacheDir, "img").apply { mkdirs() }
    }

    fun memGet(url: String): Bitmap? = if (url.isEmpty()) null else mem.get(url)

    suspend fun load(url: String, targetW: Int = 400): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isEmpty()) return@withContext null
        mem.get(url)?.let { return@withContext it }
        val dir = cacheDir ?: return@withContext null
        val file = File(dir, md5Hex(url))
        val bytes = if (file.exists() && file.length() > 0) {
            runCatching { file.readBytes() }.getOrNull()
        } else {
            null
        } ?: download(url)?.also { b -> runCatching { file.writeBytes(b) } }
        if (bytes == null || bytes.isEmpty()) return@withContext null
        val bmp = runCatching { decode(bytes, targetW) }.getOrNull() ?: return@withContext null
        mem.put(url, bmp)
        bmp
    }

    private val artMem = LruCache<String, ByteArray>(48)

    /**
     * 读取封面并压缩为 JPEG 字节，用于 MediaMetadata.artworkData。
     * 系统通知栏、ColorOS 流体云胶囊 / 锁屏封面只认媒体会话里的位图数据，不一定会去加载 artworkUri。
     */
    suspend fun artworkBytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (url.isEmpty()) return@withContext null
        artMem.get(url)?.let { return@withContext it }
        val raw = download(url) ?: return@withContext null
        val bytes = runCatching {
            val bmp = decode(raw, 512) ?: return@runCatching raw
            val maxSide = maxOf(bmp.width, bmp.height)
            val scaled = if (maxSide > 512) {
                Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * 512f / maxSide).toInt().coerceAtLeast(1),
                    (bmp.height * 512f / maxSide).toInt().coerceAtLeast(1),
                    true,
                )
            } else bmp
            val out = java.io.ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
            out.toByteArray()
        }.getOrNull() ?: raw
        val result = if (bytes.isEmpty() || bytes.size > 800_000) raw else bytes
        artMem.put(url, result)
        result
    }

    private fun download(url: String): ByteArray? {
        val candidates = ArrayList<String>(2)
        candidates.add(url)
        if (url.contains('@')) candidates.add(url.substringBefore('@'))
        for (u in candidates) {
            runCatching {
                val req = Request.Builder().url(u).header("User-Agent", UA).header("Referer", REFERER).build()
                client.newCall(req).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null }
            }.getOrNull()?.let { if (it.isNotEmpty()) return it }
        }
        return null
    }

    private fun decode(bytes: ByteArray, targetW: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > targetW * 1.5) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}

@Composable
fun NetImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    radius: Dp = 8.dp,
    targetW: Int = 400,
    bg: Color = Color(0xFF23232E),
) {
    val key = url.orEmpty()
    var bmp by remember(key) { mutableStateOf(ImgLoader.memGet(key)) }
    LaunchedEffect(key) {
        if (bmp == null && key.isNotEmpty()) bmp = ImgLoader.load(key, targetW)
    }
    Box(modifier.clip(RoundedCornerShape(radius)).background(bg)) {
        bmp?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        }
    }
}
