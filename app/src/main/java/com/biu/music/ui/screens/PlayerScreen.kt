package com.biu.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biu.music.core.NetImage
import com.biu.music.core.fmtMs
import com.biu.music.core.thumb
import com.biu.music.data.LyricLine
import com.biu.music.player.PlayerController
import com.biu.music.ui.components.BiuIcons
import com.biu.music.ui.components.CircleIconButton
import com.biu.music.ui.components.EmptyView
import com.biu.music.ui.components.LoadingView
import com.biu.music.ui.components.TrackRow
import com.biu.music.ui.theme.Bg
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface1
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.Surface3
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import androidx.compose.ui.graphics.vector.ImageVector

private fun loopIcon(mode: Int): ImageVector = when (mode) {
    1 -> BiuIcons.RepeatOne
    2 -> BiuIcons.Shuffle
    else -> BiuIcons.Repeat
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(onClose: () -> Unit) {
    val queue by PlayerController.queue.collectAsState()
    val index by PlayerController.index.collectAsState()
    val playing by PlayerController.playing.collectAsState()
    val buffering by PlayerController.buffering.collectAsState()
    val loading by PlayerController.loading.collectAsState()
    val position by PlayerController.position.collectAsState()
    val duration by PlayerController.duration.collectAsState()
    val loopMode by PlayerController.loopMode.collectAsState()
    val quality by PlayerController.quality.collectAsState()
    val lyrics by PlayerController.lyrics.collectAsState()
    val lyricsLoading by PlayerController.lyricsLoading.collectAsState()
    val error by PlayerController.error.collectAsState()
    val track = queue.getOrNull(index)

    var showLyrics by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf<Float?>(null) }

    Box(Modifier.fillMaxSize().background(Bg)) {
        if (track != null && track.cover.isNotEmpty()) {
            NetImage(
                track.cover.thumb(720, 720), Modifier.fillMaxSize().alpha(0.22f),
                contentScale = ContentScale.Crop, radius = 0.dp, targetW = 720, bg = Bg,
            )
        }
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x990F0F14), Color(0xE60F0F14))))
                .statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircleIconButton(Icons.Default.KeyboardArrowDown, "收起", onClose, size = 40.dp, iconSize = 28.dp)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("正在播放", color = TextSub, fontSize = 11.sp)
                    Text(
                        track?.title ?: "未在播放", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    if (quality.isNotEmpty()) {
                        Text(
                            quality, color = Pink, fontSize = 10.sp,
                            modifier = Modifier.border(0.5.dp, Pink, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Box(
                Modifier.fillMaxWidth().weight(1f).padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (track == null) {
                    Text("还没有正在播放的歌曲", color = TextSub, fontSize = 13.sp)
                } else if (showLyrics) {
                    LyricsView(lyrics, position, lyricsLoading) { ms -> PlayerController.seekTo(ms) }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        NetImage(
                            track.cover.thumb(720, 720),
                            Modifier.fillMaxWidth(0.78f).aspectRatio(1f).clickable { showLyrics = true },
                            radius = 20.dp, targetW = 720, bg = Surface2,
                        )
                        Spacer(Modifier.height(22.dp))
                        Text(
                            track.title, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, lineHeight = 25.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(track.author, color = TextSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (error != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(error!!, color = Color(0xFFFF8A8A), fontSize = 11.sp)
                        }
                    }
                }
            }

            val durSec = (duration / 1000f).coerceAtLeast(0.001f)
            val posSec = (dragValue ?: (position / 1000f)).coerceIn(0f, durSec)
            Slider(
                value = posSec,
                onValueChange = { dragValue = it },
                onValueChangeFinished = {
                    dragValue?.let { PlayerController.seekTo((it * 1000).toLong()) }
                    dragValue = null
                },
                valueRange = 0f..durSec,
                colors = SliderDefaults.colors(
                    thumbColor = Pink, activeTrackColor = Pink, inactiveTrackColor = Surface3,
                    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth().height(30.dp),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(fmtMs((posSec * 1000).toLong()), color = TextSub, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text(fmtMs(duration), color = TextSub, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                CircleIconButton(loopIcon(loopMode), "循环模式", { PlayerController.cycleLoopMode() }, size = 44.dp, iconSize = 24.dp, tint = TextSub)
                CircleIconButton(BiuIcons.SkipPrevious, "上一首", { PlayerController.prev() }, size = 52.dp, iconSize = 34.dp)
                Box(
                    Modifier.size(68.dp).clip(CircleShape).background(Pink).clickable { PlayerController.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (loading || buffering) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    } else {
                        Icon(
                            if (playing) BiuIcons.Pause else Icons.Default.PlayArrow,
                            if (playing) "暂停" else "播放",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                CircleIconButton(BiuIcons.SkipNext, "下一首", { PlayerController.next() }, size = 52.dp, iconSize = 34.dp)
                CircleIconButton(BiuIcons.QueueMusic, "播放队列", { showQueue = true }, size = 44.dp, iconSize = 24.dp, tint = TextSub)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.Center) {
                Text(
                    if (showLyrics) "查看封面" else "查看歌词",
                    color = TextSub, fontSize = 12.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Surface2)
                        .clickable { showLyrics = !showLyrics }.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }
        }
    }

    if (showQueue) {
        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            containerColor = Surface1,
            dragHandle = { BottomSheetDefaults.DragHandle(color = Surface3) },
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("播放队列", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("${queue.size} 首", color = TextDim, fontSize = 12.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "清空",
                        color = TextSub, fontSize = 12.sp,
                        modifier = Modifier.clickable { PlayerController.clearQueue(); showQueue = false }.padding(6.dp),
                    )
                }
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 460.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    itemsIndexed(queue, key = { i, t -> "q-${t.bvid}-$i" }) { i, t ->
                        TrackRow(
                            track = t,
                            onClick = { PlayerController.jumpTo(i); showQueue = false },
                            subtitle = if (i == index) "正在播放" else t.author,
                            trailing = {
                                CircleIconButton(Icons.Default.Close, "移除", { PlayerController.removeAt(i) }, size = 34.dp, iconSize = 18.dp, tint = TextDim)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsView(lyrics: List<LyricLine>, positionMs: Long, loading: Boolean, onSeek: (Long) -> Unit) {
    if (loading && lyrics.isEmpty()) {
        LoadingView()
        return
    }
    if (lyrics.isEmpty()) {
        EmptyView("这首歌暂时没有歌词")
        return
    }
    val listState = rememberLazyListState()
    val current = lyrics.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    LaunchedEffect(current, lyrics) {
        if (current in lyrics.indices) {
            val vh = listState.layoutInfo.viewportSize.height
            runCatching { listState.animateScrollToItem(current, scrollOffset = -((vh / 2) - 48).coerceAtLeast(0)) }
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        itemsIndexed(lyrics) { i, line ->
            Text(
                line.text,
                color = if (i == current) TextMain else TextDim,
                fontSize = if (i == current) 17.sp else 14.sp,
                fontWeight = if (i == current) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp,
                modifier = Modifier.fillMaxWidth().clickable { onSeek(line.timeMs) }.padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}
