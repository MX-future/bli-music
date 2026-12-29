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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biu.music.core.NetImage
import com.biu.music.core.faceThumb
import com.biu.music.core.fmtCount
import com.biu.music.data.BiliApi
import com.biu.music.data.Musician
import com.biu.music.data.Track
import com.biu.music.ui.Pager
import com.biu.music.ui.components.EmptyView
import com.biu.music.ui.components.ErrorView
import com.biu.music.ui.components.LoadMoreFooter
import com.biu.music.ui.components.LoadingView
import com.biu.music.ui.components.PillChip
import com.biu.music.ui.components.TrackRow
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface3
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import kotlinx.coroutines.launch

@Composable
fun MusicianDetailScreen(
    mid: Long,
    initialName: String,
    initialFace: String,
    onBack: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var info by remember(mid) { mutableStateOf(Musician(mid, initialName, initialFace)) }
    var order by remember(mid) { mutableStateOf("pubdate") }

    LaunchedEffect(mid) {
        val card = runCatching { BiliApi.userCard(mid) }.getOrNull()
        if (card != null) info = card.copy(name = card.name.ifEmpty { initialName }, face = card.face.ifEmpty { initialFace })
    }

    val pager = remember(mid, order) { Pager<Track> { page -> BiliApi.spaceVideos(mid, page, order) } }
    LaunchedEffect(pager) { pager.refresh() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().clipToBounds(),
        contentPadding = PaddingValues(bottom = 40.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.ArrowBack, "返回", tint = TextMain, modifier = Modifier.size(24.dp))
                }
                Text(
                    info.name,
                    color = TextMain,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp).weight(1f),
                )
            }
        }

        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(72.dp).clip(CircleShape).background(Surface3), contentAlignment = Alignment.Center) {
                        if (info.face.isNotEmpty()) {
                            NetImage(info.face.faceThumb(240), Modifier.fillMaxSize(), radius = 36.dp, targetW = 240, bg = Surface3)
                        } else {
                            Text(info.name.take(1).ifEmpty { "♪" }, color = Pink, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(info.name, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            listOf(
                                if (info.fans > 0) "${fmtCount(info.fans)} 粉丝" else "",
                                if (pager.total > 0) "${pager.total} 个投稿" else "",
                            ).filter { it.isNotEmpty() }.joinToString(" · "),
                            color = TextSub,
                            fontSize = 12.sp,
                        )
                    }
                }
                if (info.sign.isNotBlank()) {
                    Text(info.sign, color = TextDim, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
                }
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Pink)
                        .clickable(enabled = pager.items.isNotEmpty()) { onPlay(pager.items, 0) }
                        .padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.PlayArrow, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("播放全部", color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillChip("最新发布", order == "pubdate") { if (order != "pubdate") order = "pubdate" }
                PillChip("最多播放", order == "click") { if (order != "click") order = "click" }
            }
        }

        itemsIndexed(pager.items, key = { i, t -> "sv-${t.bvid}-$i" }) { i, t ->
            TrackRow(
                track = t,
                onClick = { onPlay(pager.items, i) },
                subtitle = listOf(t.author, if (t.play > 0) "${fmtCount(t.play)} 播放" else "").filter { it.isNotEmpty() }.joinToString(" · "),
            )
        }

        item {
            when {
                pager.loading && pager.items.isEmpty() -> LoadingView()
                pager.error != null && pager.items.isEmpty() -> ErrorView(pager.error!!) { scope.launch { pager.refresh() } }
                pager.items.isEmpty() && !pager.loading -> EmptyView("这位 UP 主还没有可播放的投稿")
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
