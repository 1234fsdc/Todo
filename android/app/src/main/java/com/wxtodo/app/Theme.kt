package com.wxtodo.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// 配色取自原 app.wxss：纸质手账 · 米白纸 + 靛蓝墨水
private val PaperLight = lightColorScheme(
    primary = Color(0xFF3E68A8),
    onPrimary = Color(0xFFFBF8F0),
    primaryContainer = Color(0xFFE9EFF8),
    onPrimaryContainer = Color(0xFF33578F),
    background = Color(0xFFF2EDE2),
    onBackground = Color(0xFF2E2A24),
    surface = Color(0xFFFBF8F0),
    onSurface = Color(0xFF2E2A24),
    surfaceVariant = Color(0xFFF4EFE5),
    onSurfaceVariant = Color(0xFF6E665A),
    outline = Color(0xFFE2DAC8),
    outlineVariant = Color(0xFFE2DAC8),
    error = Color(0xFFB0574E),
    tertiary = Color(0xFF5E8C61),
)

private val PaperDark = darkColorScheme(
    primary = Color(0xFF9DB9E0),
    onPrimary = Color(0xFF201C15),
    primaryContainer = Color(0xFF3B352A),
    onPrimaryContainer = Color(0xFF8AA8D4),
    background = Color(0xFF201C15),
    onBackground = Color(0xFFEDE7D8),
    surface = Color(0xFF2B261E),
    onSurface = Color(0xFFEDE7D8),
    surfaceVariant = Color(0xFF332D24),
    onSurfaceVariant = Color(0xFFB3AA98),
    outline = Color(0xFF3B352A),
    outlineVariant = Color(0xFF3B352A),
    error = Color(0xFFD08B82),
    tertiary = Color(0xFF8FBB92),
)

/** 衬线标题字体：原设计用 Georgia / Songti SC */
val SerifTitle = FontFamily.Serif

val TitleTextStyle
    @Composable get() = MaterialTheme.typography.headlineMedium.copy(
        fontFamily = SerifTitle,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
    )

@Composable
fun AiTodoTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) PaperDark else PaperLight,
        content = content
    )
}
