package com.biu.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biu.music.core.Cookies
import com.biu.music.core.Net
import com.biu.music.core.NetImage
import com.biu.music.core.thumb
import com.biu.music.data.Musician
import com.biu.music.data.Track
import com.biu.music.data.UserInfo
import com.biu.music.data.UserStore
import com.biu.music.player.PlayerController
import com.biu.music.ui.components.BiuIcons
import com.biu.music.ui.components.CircleIconButton
import com.biu.music.ui.screens.FavDetailScreen
import com.biu.music.ui.screens.FavoritesScreen
import com.biu.music.ui.screens.HistoryScreen
import com.biu.music.ui.screens.LaterScreen
import com.biu.music.ui.screens.LoginSheet
import com.biu.music.ui.screens.MineScreen
import com.biu.music.ui.screens.MusicianDetailScreen
import com.biu.music.ui.screens.MusicianScreen
import com.biu.music.ui.screens.PlayerScreen
import com.biu.music.ui.screens.RecommendScreen
import com.biu.music.ui.screens.SearchScreen
import com.biu.music.ui.theme.Bg
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.Surface3
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import kotlinx.coroutines.launch

sealed interface Screen {
    data class Main(val tab: Int = 0) : Screen
    data class MusicianDetail(val mid: Long, val name: String, val face: String) : Screen
    data object Favorites : Screen
    data class FavDetail(val mediaId: Long, val title: String) : Screen
    data object Later : Screen
}

private const val CONTENT_BOTTOM_PAD = 132

@Composable
fun AppRoot() {
    val user by UserStore.user.collectAsState()
    var stack by remember { mutableStateOf<List<Screen>>(listOf(Screen.Main(0))) }
    var playerOpen by remember { mutableStateOf(false) }
    var loginOpen by remember { mutableStateOf(false) }
    var searchSeed by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val current = stack.last()

    // 点击流体云胶囊 / 通知栏媒体卡片 → 直接打开全屏播放器
    val openPlayerTick by PlayerController.openPlayerTick.collectAsState()
    LaunchedEffect(openPlayerTick) {
        if (openPlayerTick > 0) {
            PlayerController.consumeOpenPlayer()
            if (PlayerController.currentTrack != null) playerOpen = true
        }
    }

    fun push(s: Screen) { stack = stack + s }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun switchTab(i: Int) { stack = listOf(Screen.Main(i)) }
    fun playAll(list: List<Track>, i: Int) {
        if (list.isEmpty()) return
        PlayerController.playQueue(list, i)
        playerOpen = true
    }

    BackHandler(enabled = playerOpen || stack.size > 1 || (current is Screen.Main && current.tab != 0)) {
        when {
            playerOpen -> playerOpen = false
            stack.size > 1 -> pop()
            else -> switchTab(0)
        }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        when (current) {
            is Screen.Main -> MainScaffold(
                tab = current.tab,
                user = user,
                onSelectTab = { switchTab(it) },
                onOpenSearch = { switchTab(1) },
                searchSeed = searchSeed,
                onSearchSeedConsumed = { searchSeed = null },
                onPlay = ::playAll,
                onOpenPlayer = { if (PlayerController.currentTrack != null) playerOpen = true },
                onOpenLogin = { loginOpen = true },
                onOpenMusician = { m: Musician -> push(Screen.MusicianDetail(m.mid, m.name, m.face)) },
                onSearchSinger = { name: String -> searchSeed = name; switchTab(1) },
                onOpenFavorites = { push(Screen.Favorites) },
                onOpenLater = { push(Screen.Later) },
                onOpenHistory = { switchTab(3) },
                onLogout = {
                    Cookies.clear()
                    UserStore.clear()
                    scope.launch { runCatching { Net.bootstrapCookies() } }
                },
            )

            is Screen.MusicianDetail -> Box(Modifier.fillMaxSize().background(Bg)) {
                MusicianDetailScreen(
                    mid = current.mid, initialName = current.name, initialFace = current.face,
                    onBack = { pop() }, onPlay = ::playAll,
                )
            }

            Screen.Favorites -> Box(Modifier.fillMaxSize().background(Bg)) {
                FavoritesScreen(
                    mid = user.mid,
                    onBack = { pop() },
                    onOpenFolder = { f -> push(Screen.FavDetail(f.id, f.title)) },
                )
            }

            is Screen.FavDetail -> Box(Modifier.fillMaxSize().background(Bg)) {
                FavDetailScreen(mediaId = current.mediaId, title = current.title, onBack = { pop() }, onPlay = ::playAll)
            }

            Screen.Later -> Box(Modifier.fillMaxSize().background(Bg)) {
                LaterScreen(onBack = { pop() }, onPlay = ::playAll)
            }
        }

        AnimatedVisibility(
            visible = playerOpen,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            PlayerScreen(onClose = { playerOpen = false })
        }

        if (loginOpen) {
            LoginSheet(onDismiss = { loginOpen = false })
        }
    }
}

@Composable
private fun MainScaffold(
    tab: Int,
    user: UserInfo,
    onSelectTab: (Int) -> Unit,
    onOpenSearch: () -> Unit,
    searchSeed: String?,
    onSearchSeedConsumed: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenMusician: (Musician) -> Unit,
    onSearchSinger: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenLater: () -> Unit,
    onOpenHistory: () -> Unit,
    onLogout: () -> Unit,
) {
    Scaffold(
        containerColor = Bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column {
                MiniPlayerBar(onOpenPlayer)
                BottomBar(tab, onSelectTab)
            }
        },
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            when (tab) {
                0 -> RecommendScreen(bottomPad = CONTENT_BOTTOM_PAD.dp, onOpenSearch = onOpenSearch, onPlay = onPlay)
                1 -> SearchScreen(
                    bottomPad = CONTENT_BOTTOM_PAD.dp,
                    initialQuery = searchSeed,
                    onInitialQueryConsumed = onSearchSeedConsumed,
                    onPlay = onPlay,
                )
                2 -> MusicianScreen(
                    bottomPad = CONTENT_BOTTOM_PAD.dp,
                    onOpenMusician = onOpenMusician,
                    onSearchSinger = onSearchSinger,
                )
                3 -> HistoryScreen(bottomPad = CONTENT_BOTTOM_PAD.dp, user = user, onLogin = onOpenLogin, onPlay = onPlay)
                else -> MineScreen(
                    user = user,
                    bottomPad = CONTENT_BOTTOM_PAD.dp,
                    onLogin = onOpenLogin,
                    onLogout = onLogout,
                    onOpenHistory = onOpenHistory,
                    onOpenFavorites = onOpenFavorites,
                    onOpenLater = onOpenLater,
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerBar(onClick: () -> Unit) {
    val queue by PlayerController.queue.collectAsState()
    val index by PlayerController.index.collectAsState()
    val playing by PlayerController.playing.collectAsState()
    val loading by PlayerController.loading.collectAsState()
    val buffering by PlayerController.buffering.collectAsState()
    val position by PlayerController.position.collectAsState()
    val duration by PlayerController.duration.collectAsState()
    val track = queue.getOrNull(index) ?: return
    val frac = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 4.dp)
            .clip(RoundedCornerShape(14.dp)).background(Surface2).clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(Surface3)) {
            Box(Modifier.fillMaxWidth(frac).height(2.dp).background(Pink))
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NetImage(track.cover.thumb(160, 160), Modifier.size(42.dp), radius = 8.dp, targetW = 160)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(track.title, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.author.ifEmpty { " " }, color = TextSub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (loading || buffering) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Pink, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                }
            } else {
                CircleIconButton(
                    if (playing) BiuIcons.Pause else Icons.Default.PlayArrow,
                    if (playing) "暂停" else "播放",
                    { PlayerController.toggle() },
                    size = 40.dp, iconSize = 28.dp,
                )
            }
            CircleIconButton(BiuIcons.SkipNext, "下一首", { PlayerController.next() }, size = 40.dp, iconSize = 28.dp)
        }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val items: List<Pair<String, ImageVector>> = listOf(
        "推荐" to Icons.Default.Home,
        "搜索" to Icons.Default.Search,
        "大咖" to BiuIcons.Explore,
        "历史" to BiuIcons.History,
        "我的" to Icons.Default.Person,
    )
    Row(
        Modifier.fillMaxWidth().background(Color(0xF2111118)).navigationBarsPadding().padding(top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEachIndexed { i, (label, icon) ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { onSelect(i) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, label, tint = if (i == selected) Pink else TextDim, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(2.dp))
                Text(label, color = if (i == selected) Pink else TextDim, fontSize = 11.sp, fontWeight = if (i == selected) FontWeight.Medium else FontWeight.Normal)
            }
        }
    }
}
