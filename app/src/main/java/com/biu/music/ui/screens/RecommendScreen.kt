package com.biu.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.itemsIndexed as rowItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biu.music.core.NetImage
import com.biu.music.core.fmtCount
import com.biu.music.core.fmtDuration
import com.biu.music.core.thumb
import com.biu.music.data.BiliApi
import com.biu.music.data.Track
import com.biu.music.ui.Pager
import com.biu.music.ui.components.CoverCard
import com.biu.music.ui.components.EmptyView
import com.biu.music.ui.components.ErrorView
import com.biu.music.ui.components.LoadMoreFooter
import com.biu.music.ui.components.LoadingView
import com.biu.music.ui.components.PillChip
import com.biu.music.ui.components.TrackRow
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import kotlinx.coroutines.launch

private val TABS = listOf("音乐", "鬼畜", "流行")

@Composable
fun RecommendScreen(bottomPad: Dp, onOpenSearch: () -> Unit, onPlay: (List<Track>, Int) -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val pager = remember(tab) {
        Pager<Track> { page ->
            when (tab) {
                0 -> BiliApi.regionRcmd(1003, page)
                1 -> BiliApi.regionRcmd(1007, page)
                else -> BiliApi.musicRank(page)
            }
        }
    }
    LaunchedEffect(pager) { pager.refresh() }

    var newTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    LaunchedEffect(Unit) {
        val banner = runCatching { BiliApi.newMusicBanner() }.getOrDefault(emptyList())
        val news = runCatching { BiliApi.newMusic() }.getOrDefault(emptyList())
        newTracks = (banner + news).distinctBy { it.bvid }.take(12)
    }

    val scope = rememberCoroutineScope()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().statusBarsPadding().clipToBounds(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomPad),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            RecommendTopBar(onOpenSearch)
        }

        if (newTracks.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                NewMusicRow(newTracks) { i -> onPlay(newTracks, i) }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TABS.forEachIndexed { i, name ->
                    PillChip(name, tab == i) { if (tab != i) tab = i }
                }
                Spacer(Modifier.weight(1f))
                if (pager.total > 0 && tab == 2) {
                    Text("共 ${pager.total} 首", color = TextDim, fontSize = 11.sp)
                }
            }
        }

        if (tab == 2) {
            rowItemsIndexed(pager.items, key = { i, t -> "r-${t.bvid}-$i" }) { i, t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${i + 1}",
                        color = if (i < 3) Pink else TextDim,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.width(30.dp).padding(start = 6.dp),
                    )
                    TrackRow(
                        track = t,
                        onClick = { onPlay(pager.items, i) },
                        modifier = Modifier.weight(1f),
                        subtitle = listOf(t.author, if (t.play > 0) "${fmtCount(t.play)} 播放" else "").filter { it.isNotEmpty() }.joinToString(" · "),
                    )
                }
            }
        } else {
            gridItemsIndexed(pager.items, key = { i, t -> "g-${t.bvid}-$i" }) { i, t ->
                CoverCard(t, onClick = { onPlay(pager.items, i) })
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            when {
                pager.loading && pager.items.isEmpty() -> LoadingView()
                pager.error != null && pager.items.isEmpty() -> ErrorView(pager.error!!) { scope.launch { pager.refresh() } }
                pager.items.isEmpty() && !pager.loading -> EmptyView("暂时没有内容，稍后再试试")
                else -> {
                    if (pager.hasMore) {
                        LaunchedEffect(pager.items.size) { pager.loadMore() }
                    }
                    LoadMoreFooter(pager.loadingMore, pager.hasMore, pager.error) { scope.launch { pager.loadMore() } }
                }
            }
        }
    }
}

@Composable
private fun RecommendTopBar(onOpenSearch: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.padding(start = 4.dp)) {
            Text("bli音乐", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("来自 B 站的好音乐", color = TextDim, fontSize = 11.sp)
        }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Surface2).clickable(onClick = onOpenSearch)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Search, null, tint = TextSub, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("搜索歌曲 / UP 主", color = TextSub, fontSize = 12.sp)
        }
    }
}

@Composable
private fun NewMusicRow(tracks: List<Track>, onPlay: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("新歌速递", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            Text("B 站音乐新歌榜", color = TextDim, fontSize = 11.sp)
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(tracks, key = { i, t -> "n-${t.bvid}-$i" }) { i, t ->
                Box(
                    Modifier.size(208.dp, 117.dp).clip(RoundedCornerShape(12.dp)).clickable { onPlay(i) },
                ) {
                    NetImage(t.cover.thumb(480, 270), Modifier.fillMaxSize(), radius = 12.dp)
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color(0x33000000), Color(0x00000000), Color(0xCC000000))),
                        ),
                    )
                    Text(
                        "新歌",
                        color = Color.White,
                        fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(Pink, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                        Text(
                            t.title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 17.sp,
                        )
                        if (t.author.isNotEmpty()) {
                            Text(t.author, color = Color(0xCCFFFFFF), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Suppress("unused")
private fun trackMeta(t: Track): String =
    listOf(t.author, fmtDuration(t.duration.toLong())).filter { it.isNotEmpty() }.joinToString(" · ")
