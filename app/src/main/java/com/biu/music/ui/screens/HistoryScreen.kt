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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biu.music.core.fmtRelativeTime
import com.biu.music.data.BiliApi
import com.biu.music.data.HistoryEntry
import com.biu.music.data.Track
import com.biu.music.data.UserInfo
import com.biu.music.ui.Pager
import com.biu.music.ui.components.BiuIcons
import com.biu.music.ui.components.CircleIconButton
import com.biu.music.ui.components.EmptyView
import com.biu.music.ui.components.ErrorView
import com.biu.music.ui.components.LoadMoreFooter
import com.biu.music.ui.components.LoadingView
import com.biu.music.ui.components.TrackRow
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import kotlinx.coroutines.launch

private fun HistoryEntry.toTrack(): Track = Track(
    bvid = bvid, aid = aid, cid = cid, title = title, author = author,
    cover = cover, duration = duration, mid = authorMid,
)

@Composable
fun HistoryScreen(
    bottomPad: Dp,
    user: UserInfo,
    onLogin: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    if (!user.isLogin) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Icon(BiuIcons.History, null, tint = TextDim, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(14.dp))
            Text("登录后同步 B 站历史记录", color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(
                "你在 B 站看过的音乐视频会出现在这里，播放也会自动记入 B 站历史",
                color = TextSub, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
            )
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Pink).clickable(onClick = onLogin)
                    .padding(horizontal = 28.dp, vertical = 10.dp),
            ) {
                Text("登录 B 站", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        return
    }

    val pager = remember(user.mid) { Pager<HistoryEntry> { page -> BiliApi.history(page) } }
    LaunchedEffect(pager) { pager.refresh() }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("历史记录", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("同步自 B 站观看记录", color = TextDim, fontSize = 11.sp)
            }
            CircleIconButton(Icons.Default.Refresh, "刷新", { scope.launch { pager.refresh() } }, size = 40.dp, iconSize = 22.dp, tint = TextSub)
            CircleIconButton(Icons.Default.Delete, "清空历史", { confirmClear = true }, size = 40.dp, iconSize = 22.dp, tint = TextSub)
        }

        if (msg != null) {
            Text(
                msg!!,
                color = Color(0xFFFF8A8A),
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().clickable { msg = null }.padding(horizontal = 18.dp, vertical = 6.dp),
            )
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad)) {
            itemsIndexed(pager.items, key = { i, e -> "h-${e.kid}-$i" }) { i, e ->
                val progress = if (e.duration > 0) (e.progress.toFloat() / e.duration).coerceIn(0f, 1f) else null
                val sub = listOf(
                    e.author,
                    fmtRelativeTime(e.viewAt),
                    if (e.progress > 0 && e.duration > 0) "看到 ${com.biu.music.core.fmtDuration(e.progress.toLong())}" else "",
                ).filter { it.isNotEmpty() }.joinToString(" · ")
                TrackRow(
                    track = e.toTrack(),
                    onClick = { onPlay(pager.items.map { it.toTrack() }, i) },
                    subtitle = sub,
                    progress = progress,
                    trailing = {
                        CircleIconButton(Icons.Default.Delete, "删除", {
                            scope.launch {
                                runCatching { BiliApi.historyDelete(e.kid) }
                                    .onSuccess { pager.update { list -> list.filter { it.kid != e.kid } } }
                                    .onFailure { msg = it.message ?: "删除失败" }
                            }
                        }, size = 36.dp, iconSize = 18.dp, tint = TextDim)
                    },
                )
            }
            item {
                when {
                    pager.loading && pager.items.isEmpty() -> LoadingView()
                    pager.error != null && pager.items.isEmpty() -> ErrorView(pager.error!!) { scope.launch { pager.refresh() } }
                    pager.items.isEmpty() && !pager.loading -> EmptyView("还没有观看记录，去听几首歌吧")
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

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Surface2,
            title = { Text("清空历史记录", color = TextMain) },
            text = { Text("将清空 B 站账号下的全部观看历史，且无法恢复。", color = TextSub, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    scope.launch {
                        runCatching { BiliApi.historyClear() }
                            .onSuccess { pager.refresh() }
                            .onFailure { msg = it.message ?: "清空失败" }
                    }
                }) { Text("清空", color = Pink) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消", color = TextSub) }
            },
        )
    }
}
