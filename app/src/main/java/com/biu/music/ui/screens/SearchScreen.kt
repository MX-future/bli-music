package com.biu.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biu.music.core.Prefs
import com.biu.music.data.BiliApi
import com.biu.music.data.Track
import com.biu.music.ui.Pager
import com.biu.music.ui.components.EmptyView
import com.biu.music.ui.components.ErrorView
import com.biu.music.ui.components.LoadMoreFooter
import com.biu.music.ui.components.LoadingView
import com.biu.music.ui.components.PillChip
import com.biu.music.ui.components.TrackRow
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.Surface3
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ORDERS = listOf("totalrank" to "综合", "click" to "最多播放", "pubdate" to "最新", "stow" to "最多收藏")

private fun loadSearchHistory(): List<String> =
    (Prefs.getString("search_history", "") ?: "").split("\n").filter { it.isNotBlank() }

private fun saveSearchHistory(list: List<String>) {
    Prefs.putString("search_history", list.take(18).joinToString("\n"))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    bottomPad: Dp,
    initialQuery: String?,
    onInitialQueryConsumed: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var order by remember { mutableStateOf("totalrank") }
    var musicOnly by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var history by remember { mutableStateOf(loadSearchHistory()) }

    val pager = remember(query, order, musicOnly) {
        Pager<Track> { page -> BiliApi.searchVideos(query, page, order, musicOnly) }
    }
    LaunchedEffect(pager) { if (query.isNotBlank()) pager.refresh() }

    fun submit(kw: String) {
        val k = kw.trim()
        if (k.isEmpty()) return
        input = k
        suggestions = emptyList()
        keyboard?.hide()
        if (k != query || order != "totalrank" || musicOnly) {
            query = k
        } else {
            scope.launch { pager.refresh() }
        }
        history = (listOf(k) + history.filter { it != k }).take(18)
        saveSearchHistory(history)
    }

    // 外部（音乐大咖页歌手名）触发的搜索
    LaunchedEffect(initialQuery) {
        val q = initialQuery?.trim().orEmpty()
        if (q.isNotEmpty()) {
            order = "totalrank"
            musicOnly = false
            submit(q)
            onInitialQueryConsumed()
        }
    }

    // 输入联想（防抖）
    LaunchedEffect(input) {
        val term = input.trim()
        if (term.isEmpty() || term == query) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(280)
        suggestions = runCatching { BiliApi.suggest(term) }.getOrDefault(emptyList())
    }

    Column(Modifier.fillMaxSize()) {
        // 搜索框
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(21.dp)).background(Surface2)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Search, null, tint = TextSub, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        if (it.isBlank()) {
                            query = ""
                            suggestions = emptyList()
                        }
                    },
                    singleLine = true,
                    textStyle = TextStyle(color = TextMain, fontSize = 15.sp),
                    cursorBrush = SolidColor(Pink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit(input) }),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (input.isEmpty()) Text("搜索歌曲、歌手、UP 主", color = TextDim, fontSize = 14.sp)
                            inner()
                        }
                    },
                )
                if (input.isNotEmpty()) {
                    Icon(
                        Icons.Default.Clear,
                        "清空",
                        tint = TextSub,
                        modifier = Modifier.size(18.dp).clickable { input = ""; query = ""; suggestions = emptyList() },
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Text(
                "搜索",
                color = Pink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { submit(input) }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        when {
            // 联想词
            suggestions.isNotEmpty() && input.trim() != query -> {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomPad)) {
                    itemsIndexed(suggestions, key = { i, s -> "s-$i-$s" }) { _, s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { submit(s) }.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Default.Search, null, tint = TextDim, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(s, color = TextMain, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            // 未搜索：历史记录
            query.isBlank() -> {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    if (history.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("搜索历史", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            Icon(
                                Icons.Default.Delete,
                                "清空历史",
                                tint = TextDim,
                                modifier = Modifier.size(18.dp).clickable { history = emptyList(); saveSearchHistory(emptyList()) },
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            history.forEach { h ->
                                Box(
                                    Modifier.clip(RoundedCornerShape(50)).background(Surface2).clickable { submit(h) }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Text(h, color = TextSub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "试试搜索：周杰伦、五月天、邓紫棋、纯音乐、Lo-Fi",
                        color = TextDim,
                        fontSize = 12.sp,
                    )
                }
            }
            // 搜索结果
            else -> {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ORDERS.forEach { (key, label) ->
                        PillChip(label, order == key && !musicOnly) {
                            if (order != key || musicOnly) {
                                musicOnly = false
                                order = key
                            }
                        }
                    }
                    PillChip("音乐区", musicOnly) {
                        if (!musicOnly) {
                            musicOnly = true
                            order = "totalrank"
                        }
                    }
                }
                if (pager.total > 0) {
                    Text(
                        "找到约 ${pager.total} 个结果",
                        color = TextDim,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(start = 18.dp, top = 4.dp),
                    )
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = bottomPad)) {
                    itemsIndexed(pager.items, key = { i, t -> "v-${t.bvid}-$i" }) { i, t ->
                        TrackRow(
                            track = t,
                            onClick = { onPlay(pager.items, i) },
                            subtitle = listOf(
                                t.author,
                                if (t.play > 0) "${com.biu.music.core.fmtCount(t.play)} 播放" else "",
                            ).filter { it.isNotEmpty() }.joinToString(" · "),
                        )
                    }
                    item {
                        when {
                            pager.loading && pager.items.isEmpty() -> LoadingView()
                            pager.error != null && pager.items.isEmpty() -> ErrorView(pager.error!!) { scope.launch { pager.refresh() } }
                            pager.items.isEmpty() && !pager.loading -> EmptyView("没有找到相关内容，换个关键词试试")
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
        }
    }
}
