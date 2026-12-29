package com.biu.music.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0F0F14)
val Surface1 = Color(0xFF17171F)
val Surface2 = Color(0xFF20202B)
val Surface3 = Color(0xFF2A2A38)
val Pink = Color(0xFFFB7299)
val Blue = Color(0xFF23ADE5)
val TextMain = Color(0xFFF2F2F7)
val TextSub = Color(0xFF9C9CAC)
val TextDim = Color(0xFF6E6E80)

private val DarkColors = darkColorScheme(
    primary = Pink,
    onPrimary = Color.White,
    secondary = Blue,
    onSecondary = Color.White,
    background = Bg,
    onBackground = TextMain,
    surface = Surface1,
    onSurface = TextMain,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSub,
    outline = Surface3,
    error = Color(0xFFFF6B6B),
)

private val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = TextMain),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = TextMain),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextMain),
    bodyLarge = TextStyle(fontSize = 15.sp, color = TextMain),
    bodyMedium = TextStyle(fontSize = 13.sp, color = TextMain),
    bodySmall = TextStyle(fontSize = 12.sp, color = TextSub),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp),
    labelSmall = TextStyle(fontSize = 11.sp),
)

@Composable
fun BiuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = AppTypography,
        content = content,
    )
}
