package com.biu.music.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.biu.music.data.BiliApi
import com.biu.music.data.UserStore
import com.biu.music.ui.theme.Pink
import com.biu.music.ui.theme.Surface1
import com.biu.music.ui.theme.Surface2
import com.biu.music.ui.theme.Surface3
import com.biu.music.ui.theme.TextDim
import com.biu.music.ui.theme.TextMain
import com.biu.music.ui.theme.TextSub
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
private fun SmallButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(Surface2).clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        Text(text, color = TextMain, fontSize = 13.sp)
    }
}

@Composable
private fun QrCode(content: String, modifier: Modifier = Modifier) {
    val matrix = remember(content) {
        runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.MARGIN to 1,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            )
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (matrix == null) {
            CircularProgressIndicator(color = Pink, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val n = matrix.width
                val cell = size.minDimension / n
                val offX = (size.width - cell * n) / 2f
                val offY = (size.height - cell * n) / 2f
                for (y in 0 until n) {
                    for (x in 0 until n) {
                        if (matrix[x, y]) {
                            drawRect(Color.Black, Offset(offX + x * cell, offY + y * cell), Size(cell + 0.6f, cell + 0.6f))
                        }
                    }
                }
            }
        }
    }
}

/**
 * 扫码登录弹层：生成二维码 → 轮询状态 → 成功后 Cookie 自动写入 CookieJar 并刷新用户信息
 * status: 0 待扫码 / 1 已扫码待确认 / 2 已过期 / 3 出错 / 4 成功
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginSheet(onDismiss: () -> Unit) {
    var qrContent by remember { mutableStateOf("") }
    var status by remember { mutableIntStateOf(0) }
    var errMsg by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }

    LaunchedEffect(tick) {
        status = 0
        errMsg = ""
        qrContent = ""
        val gen = runCatching { BiliApi.qrGenerate() }
        if (gen.isFailure) {
            status = 3
            errMsg = gen.exceptionOrNull()?.message ?: "获取二维码失败"
            return@LaunchedEffect
        }
        val (url, key) = gen.getOrThrow()
        qrContent = url
        while (isActive) {
            delay(1800)
            val r = runCatching { BiliApi.qrPoll(key) }
            if (r.isFailure) continue
            val (code, msg) = r.getOrThrow()
            when (code) {
                0 -> {
                    status = 4
                    runCatching { UserStore.refresh() }
                    delay(700)
                    onDismiss()
                    return@LaunchedEffect
                }
                86038 -> {
                    status = 2
                    return@LaunchedEffect
                }
                86090 -> status = 1
                86101 -> status = 0
                else -> {
                    status = 3
                    errMsg = msg.ifEmpty { "登录失败($code)" }
                    return@LaunchedEffect
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Surface1,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Surface3) },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("扫码登录 B 站", color = TextMain, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("打开 B 站手机客户端扫一扫", color = TextSub, fontSize = 12.sp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
                when {
                    status == 4 -> Icon(Icons.Default.CheckCircle, null, tint = Pink, modifier = Modifier.size(64.dp))
                    status == 2 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("二维码已失效", color = TextSub, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        SmallButton("点击刷新") { tick++ }
                    }
                    status == 3 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(errMsg, color = TextSub, fontSize = 13.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        SmallButton("重试") { tick++ }
                    }
                    qrContent.isEmpty() -> CircularProgressIndicator(color = Pink, strokeWidth = 2.dp)
                    else -> QrCode(qrContent, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                when (status) {
                    1 -> "已扫码，请在手机上确认登录"
                    4 -> "登录成功"
                    2 -> "二维码已过期"
                    else -> "请使用 B 站 App 扫描二维码"
                },
                color = if (status == 1 || status == 4) Pink else TextSub,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "登录仅用于同步收藏夹、历史与稍后再看，Cookie 只保存在本机",
                color = TextDim, fontSize = 11.sp, textAlign = TextAlign.Center,
            )
        }
    }
}
