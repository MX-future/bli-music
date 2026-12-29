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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.biu.music.ui.components.MusicianCard
import com.biu.music.ui.components.SectionTitle
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/** 热门歌手（点击后按关键词搜索） */
private val HOT_SINGERS = listOf(
    "周杰伦", "林俊杰", "邓紫棋", "陈奕迅", "五月天", "薛之谦", "许嵩", "毛不易",
    "华晨宇", "汪苏泷", "王力宏", "张杰", "周深", "李荣浩", "赵雷", "朴树",
    "孙燕姿", "蔡依林", "陶喆", "林宥嘉", "张惠妹", "莫文蔚", "凤凰传奇", "队长",
)

/** 聚合结果与 UP 主资料缓存，切 Tab 回来时秒开并避免重复请求头像 */
private object MusicianCache {
    @Volatile var top: List<Musician>? = null
    val cards = ConcurrentHashMap<Long, Musician>()
}

/** 从音乐榜与音乐分区推荐中聚合出上榜最多的音乐 UP 主 */
private suspend fun loadTopMusicians(): List<Musician> = coroutineScope {
    var lastError: Throwable? = null
    val calls: List<suspend () -> List<Track>> = listOf(
        { BiliApi.musicRank(1).items },
        { BiliApi.musicRank(2).items },
        { BiliApi.regionRcmd(1003, 1).items },
        { BiliApi.regionRcmd(1003, 2).items },
        { BiliApi.newMusic() },
    )
    val lists = calls.map { call ->
        async {
            try {
                call()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                emptyList()
            }
        }
    }.awaitAll().flatten()
    // 全部来源都失败时把错误抛给界面，显示错误态与重试按钮
    if (lists.isEmpty() && lastError != null) throw lastError!!

    lists.filter { it.mid > 0 && it.author.isNotBlank() }
        .groupBy { it.mid }
        .map { (mid, items) ->
            val plays = items.sumOf { it.play }
            val cached = MusicianCache.cards[mid]
            Musician(
                mid = mid,
                name = items.first().author,
                face = cached?.face.orEmpty(),
                fans = cached?.fans ?: 0,
                videos = items.size,
                sign = if (plays > 0) "${fmtCount(plays)} 播放" else cached?.sign.orEmpty(),
            )
        }
        .sortedWith(compareByDescending<Musician> { it.videos }.thenByDescending { it.fans })
        .take(24)
}

/** 逐个补齐 UP 主头像与粉丝数（限流 6 并发，结果写入缓存） */
private suspend fun enrichMusicians(
    current: () -> List<Musician>,
    onUpdate: (Musician) -> Unit,
) = coroutineScope {
    val sem = Semaphore(6)
    current().filter { it.face.isEmpty() }.forEach { m ->
        launch {
            sem.withPermit {
                val card = MusicianCache.cards[m.mid] ?: run {
                    val first = runCatching { BiliApi.userCard(m.mid) }.getOrNull()?.takeIf { it.face.isNotEmpty() }
                    val ok = first ?: run {
                        delay(350)
                        runCatching { BiliApi.userCard(m.mid) }.getOrNull()?.takeIf { it.face.isNotEmpty() }
                    }
                    ok?.also { MusicianCache.cards[m.mid] = it }
                }
                if (card != null && card.face.isNotEmpty()) {
                    onUpdate(card)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicianScreen(
    bottomPad: Dp,
    onOpenMusician: (Musician) -> Unit,
    onSearchSinger: (String) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var musicians by remember { mutableStateOf<List<Musician>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun reload(useCache: Boolean = false) {
        if (useCache) MusicianCache.top?.let { musicians = it; loading = false }
        if (musicians.isEmpty()) loading = true
        error = null
        try {
            val fresh = loadTopMusicians()
            musicians = fresh
            MusicianCache.top = fresh
        } catch (e: Exception) {
            if (musicians.isEmpty()) error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
        enrichMusicians(
            current = { musicians },
            onUpdate = { card ->
                musicians = musicians.map { old ->
                    if (old.mid == card.mid) old.copy(face = card.face, fans = card.fans, sign = old.sign.ifBlank { card.sign }) else old
                }
                MusicianCache.top = musicians
            },
        )
    }
    LaunchedEffect(Unit) { reload(useCache = true) }

    val userPager = remember(query) { Pager<Musician> { page -> BiliApi.searchUsers(query, page) } }
    LaunchedEffect(userPager) { if (query.isNotBlank()) userPager.refresh() }

    fun submitUser(kw: String) {
        val k = kw.trim()
        if (k.isEmpty()) return
        keyboard?.hide()
        if (k == query) scope.launch { userPager.refresh() } else { query = k }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(4),
        modifier = Modifier.fillMaxSize().statusBarsPadding().clipToBounds(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomPad),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("音乐大咖", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp))
                Text("热门歌手与 B 站音乐 UP 主", color = TextDim, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, top = 2.dp))
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(21.dp)).background(Surface2)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Search, null, tint = TextSub, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    BasicTextField(
                        value = input,
                        onValueChange = {
                            input = it
                            if (it.isBlank()) { query = ""; userPager.reset() }
                        },
                        singleLine = true,
                        textStyle = TextStyle(color = TextMain, fontSize = 15.sp),
                        cursorBrush = SolidColor(Pink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitUser(input) }),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (input.isEmpty()) Text("搜索音乐人、歌手、乐队", color = TextDim, fontSize = 14.sp)
                                inner()
                            }
                        },
                    )
                    if (input.isNotEmpty()) {
                        Icon(
                            Icons.Default.Clear,
                            "清空",
                            tint = TextSub,
                            modifier = Modifier.size(18.dp).clickable { input = ""; query = ""; userPager.reset() },
                        )
                    }
                }
            }
        }

        if (query.isBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SectionTitle("热门歌手", Modifier.padding(horizontal = 4.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        HOT_SINGERS.forEach { name ->
                            Box(
                                Modifier.clip(RoundedCornerShape(50)).background(Surface2).clickable { onSearchSinger(name) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(name, color = TextSub, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionTitle("音乐 UP 主", action = "换一批") { scope.launch { reload() } }
            }
            when {
                loading && musicians.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { LoadingView() }
                error != null && musicians.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    ErrorView(error!!) { scope.launch { reload() } }
                }
                musicians.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { EmptyView("暂时没有获取到音乐 UP 主") }
                else -> itemsIndexed(musicians, key = { i, m -> "m-${m.mid}-$i" }) { _, m ->
                    MusicianCard(m, onClick = { onOpenMusician(m) })
                }
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionTitle("音乐人搜索结果", action = "返回热门") { input = ""; query = ""; userPager.reset() }
            }
            when {
                userPager.loading && userPager.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { LoadingView() }
                userPager.error != null && userPager.items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    ErrorView(userPager.error!!) { scope.launch { userPager.refresh() } }
                }
                userPager.items.isEmpty() && !userPager.loading -> item(span = { GridItemSpan(maxLineSpan) }) { EmptyView("没有找到相关音乐人") }
                else -> items(
                    items = userPager.items,
                    key = { m -> "u-${m.mid}" },
                    span = { GridItemSpan(maxLineSpan) },
                ) { m ->
                    MusicianRow(m, onClick = { onOpenMusician(m) })
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                if (userPager.items.isNotEmpty()) {
                    if (userPager.hasMore) {
                        LaunchedEffect(userPager.items.size) { userPager.loadMore() }
                    }
                    LoadMoreFooter(userPager.loadingMore, userPager.hasMore, userPager.error) { scope.launch { userPager.loadMore() } }
                }
            }
        }
    }
}

@Composable
private fun MusicianRow(m: Musician, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(26.dp)).background(Surface2), contentAlignment = Alignment.Center) {
            if (m.face.isNotEmpty()) {
                NetImage(m.face.faceThumb(160), Modifier.fillMaxSize(), radius = 26.dp, targetW = 160, bg = Surface2)
            } else {
                Text(m.name.take(1).ifEmpty { "♪" }, color = Pink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (m.fans > 0) {
                    Spacer(Modifier.width(8.dp))
                    Text("${fmtCount(m.fans)} 粉丝", color = TextDim, fontSize = 11.sp)
                }
            }
            if (m.sign.isNotBlank()) {
                Text(m.sign, color = TextSub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}
