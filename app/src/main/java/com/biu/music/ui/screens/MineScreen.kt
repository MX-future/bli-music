package com.biu.music.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.biu.music.BuildConfig
import com.biu.music.core.NetImage
import com.biu.music.core.Prefs
import com.biu.music.core.QualityMode
import com.biu.music.core.faceThumb
import com.biu.music.data.UserInfo
import com.biu.music.player.AudioResolver
import com.biu.music.ui.components.BiuIcons
import com.biu.music.ui.theme.Blue
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface1
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.Surface3
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub

@Composable
fun MineScreen(
    user: UserInfo,
    bottomPad: Dp,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenLater: () -> Unit,
) {
    var reportHistory by remember { mutableStateOf(Prefs.getBool("report_history", true)) }
    var qualityMode by remember { mutableStateOf(QualityMode.get()) }
    var showQualityDialog by remember { mutableStateOf(false) }
    val selectQuality: (Int) -> Unit = { m ->
        qualityMode = m
        QualityMode.set(m)
        AudioResolver.clear()
        showQualityDialog = false
    }
    val context = LocalContext.current
    var notifyEnabled by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notifyEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).clipToBounds()
            .padding(horizontal = 16.dp),
    ) {
        Text("我的", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp))

        // 账号卡片
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface1).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(58.dp).clip(CircleShape).background(Surface3), contentAlignment = Alignment.Center) {
                if (user.isLogin && user.face.isNotEmpty()) {
                    NetImage(user.face.faceThumb(240), Modifier.fillMaxSize(), radius = 29.dp, targetW = 240, bg = Surface3)
                } else {
                    Icon(Icons.Default.Person, null, tint = TextSub, modifier = Modifier.size(32.dp))
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (user.isLogin) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(user.uname, color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (user.vip) {
                            Spacer(Modifier.width(6.dp))
                            Text("大会员", color = Pink, fontSize = 10.sp, modifier = Modifier.background(Color(0x33FB7299), RoundedCornerShape(4.dp)).padding(horizontal = 5.dp, vertical = 1.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("LV${user.level} · UID ${user.mid}", color = TextDim, fontSize = 12.sp)
                } else {
                    Text("未登录", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text("登录后同步收藏夹、历史与稍后再看", color = TextSub, fontSize = 12.sp)
                }
            }
            if (!user.isLogin) {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(Pink).clickable(onClick = onLogin)
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text("登录", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface1)) {
            MenuRow(BiuIcons.History, "历史记录", "同步自 B 站观看记录", onOpenHistory)
            Divider()
            MenuRow(Icons.Default.Favorite, "收藏夹", "B 站收藏夹内容", onOpenFavorites)
            Divider()
            MenuRow(BiuIcons.QueueMusic, "稍后再看", "B 站稍后再看列表", onOpenLater)
        }

        Spacer(Modifier.height(14.dp))

        // 通知权限：媒体通知是状态栏胶囊（流体云 / 灵动岛）/ 通知栏 / 锁屏控制的前提
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface1)) {
            Row(
                Modifier.fillMaxWidth().clickable { openNotificationSettings(context) }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Notifications, null, tint = if (notifyEnabled) Blue else Pink, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("通知与流体云 / 灵动岛", color = TextMain, fontSize = 14.sp)
                    Text(
                        if (notifyEnabled) "已开启 · 播放时显示在状态栏胶囊、通知栏与锁屏"
                        else "未开启 · 开启后才会在状态栏胶囊和通知栏显示",
                        color = if (notifyEnabled) TextDim else Pink,
                        fontSize = 11.sp,
                    )
                }
                if (!notifyEnabled) {
                    Text("去开启", color = Pink, fontSize = 12.sp)
                }
                Icon(Icons.Default.KeyboardArrowRight, null, tint = TextDim, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(Modifier.height(14.dp))

        // 音质优先度：决定音频流候选顺序（无损 / 高品 / 省流）
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface1)) {
            Row(
                Modifier.fillMaxWidth().clickable { showQualityDialog = true }
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Settings, null, tint = Blue, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("音质优先度", color = TextMain, fontSize = 14.sp)
                    Text(
                        "${QualityMode.label(qualityMode)} · ${QualityMode.summary(qualityMode)}",
                        color = TextDim,
                        fontSize = 11.sp,
                    )
                }
                Icon(Icons.Default.KeyboardArrowRight, null, tint = TextDim, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface1)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("上报播放历史", color = TextMain, fontSize = 14.sp)
                    Text("播放时写入 B 站历史记录（需登录）", color = TextDim, fontSize = 11.sp)
                }
                Switch(
                    checked = reportHistory,
                    onCheckedChange = { reportHistory = it; Prefs.putBool("report_history", it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Pink, uncheckedThumbColor = TextSub, uncheckedTrackColor = Surface3),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Surface1).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Pink), contentAlignment = Alignment.Center) {
                    Icon(BiuIcons.MusicNote, null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("bli音乐 · Android", color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("v${BuildConfig.VERSION_NAME} · 原生 Compose + Media3", color = TextDim, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "基于开源项目 wood3n/biu 的 B 站公开接口实现的个人自用版本，非 B 站官方应用。所有内容版权归原作者及 B 站所有，仅供学习研究与个人使用。",
                color = TextDim, fontSize = 11.sp, lineHeight = 17.sp,
            )
        }

        if (user.isLogin) {
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(Surface2).clickable(onClick = onLogout).padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("退出登录", color = Color(0xFFFF8A8A), fontSize = 14.sp)
            }
        }

        Spacer(Modifier.height(bottomPad))
    }

    if (showQualityDialog) {
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            containerColor = Surface2,
            title = { Text("音质优先度", color = TextMain) },
            text = {
                Column {
                    Text("切换后对新播放的歌曲生效，当前播放不受影响。", color = TextSub, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    for (m in 0 until QualityMode.COUNT) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { selectQuality(m) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = qualityMode == m,
                                onClick = { selectQuality(m) },
                                colors = RadioButtonDefaults.colors(selectedColor = Pink, unselectedColor = TextSub),
                            )
                            Spacer(Modifier.width(2.dp))
                            Column(Modifier.weight(1f)) {
                                Text(QualityMode.label(m), color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(QualityMode.detail(m), color = TextDim, fontSize = 11.sp, lineHeight = 15.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityDialog = false }) { Text("关闭", color = Pink) }
            },
        )
    }
}

private fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Blue, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextMain, fontSize = 14.sp)
            Text(subtitle, color = TextDim, fontSize = 11.sp)
        }
        Icon(Icons.Default.KeyboardArrowRight, null, tint = TextDim, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().padding(start = 50.dp).height(0.5.dp).background(Surface3))
}
