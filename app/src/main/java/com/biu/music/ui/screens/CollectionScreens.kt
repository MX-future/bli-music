package com.biu.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biu.music.core.NetImage
import com.biu.music.core.fmtCount
import com.biu.music.core.thumb
import com.biu.music.data.BiliApi
import com.biu.music.data.FavFolder
import com.biu.music.data.Track
import com.biu.music.ui.Pager
import com.biu.music.ui.components.EmptyView
import com.biu.music.ui.components.ErrorView
import com.biu.music.ui.components.LoadMoreFooter
import com.biu.music.ui.components.LoadingView
import com.biu.music.ui.components.TrackRow
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.Surface3
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import kotlinx.coroutines.launch

@Composable
private fun BackTopBar(title: String, onBack: () -> Unit, statusBarPad: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().then(if (statusBarPad) Modifier.statusBarsPadding() else Modifier)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.ArrowBack, "返回", tint = TextMain, modifier = Modifier.size(24.dp))
        }
        Text(
            title,
            color = TextMain,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp).weight(1f),
        )
    }
}

@Composable
private fun PlayAllButton(enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (enabled) Pink else Surface2)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("播放全部", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** 收藏夹列表 */
@Composable
fun FavoritesScreen(mid: Long, onBack: () -> Unit, onOpenFolder: (FavFolder) -> Unit) {
    val scope = rememberCoroutineScope()
    var folders by remember { mutableStateOf<List<FavFolder>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        loading = true
        error = null
        try {
            folders = BiliApi.favFolders(mid)
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(mid) { reload() }

    Column(Modifier.fillMaxSize()) {
        BackTopBar("收藏夹", onBack)
        when {
            loading && folders.isEmpty() -> LoadingView()
            error != null && folders.isEmpty() -> ErrorView(error!!) { scope.launch { reload() } }
            folders.isEmpty() && !loading -> EmptyView("还没有收藏夹")
            else -> LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 40.dp),
            ) {
                itemsIndexed(folders, key = { i, f -> "f-${f.id}-$i" }) { _, f ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenFolder(f) }.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NetImage(f.cover.thumb(320, 200), Modifier.size(112.dp, 68.dp), radius = 10.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(f.title, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(4.dp))
                            Text("${f.count} 个内容", color = TextSub, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

/** 收藏夹详情 */
@Composable
fun FavDetailScreen(mediaId: Long, title: String, onBack: () -> Unit, onPlay: (List<Track>, Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val pager = remember(mediaId) { Pager<Track> { page -> BiliApi.favResources(mediaId, page) } }
    LaunchedEffect(pager) { pager.refresh() }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().clipToBounds().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp)) {
        item { BackTopBar(title, onBack, statusBarPad = false) }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (pager.items.isNotEmpty()) {
                        Text("${pager.items.size} 首可播放", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
                PlayAllButton(pager.items.isNotEmpty()) { onPlay(pager.items, 0) }
            }
        }
        itemsIndexed(pager.items, key = { i, t -> "fv-${t.bvid}-$i" }) { i, t ->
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
                pager.items.isEmpty() && !pager.loading -> EmptyView("收藏夹里暂时没有可播放的视频")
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

/** 稍后再看 */
@Composable
fun LaterScreen(onBack: () -> Unit, onPlay: (List<Track>, Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val pager = remember { Pager<Track> { page -> BiliApi.toview(page) } }
    LaunchedEffect(pager) { pager.refresh() }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().clipToBounds().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 40.dp)) {
        item { BackTopBar("稍后再看", onBack, statusBarPad = false) }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("稍后再看", color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (pager.items.isNotEmpty()) {
                        Text("${pager.items.size} 个视频", color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                }
                PlayAllButton(pager.items.isNotEmpty()) { onPlay(pager.items, 0) }
            }
        }
        itemsIndexed(pager.items, key = { i, t -> "tv-${t.bvid}-$i" }) { i, t ->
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
                pager.items.isEmpty() && !pager.loading -> EmptyView("稍后再看是空的")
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

@Suppress("unused")
private val unusedSurface3 = Surface3
