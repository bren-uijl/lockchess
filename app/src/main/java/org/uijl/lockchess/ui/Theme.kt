package org.uijl.lockchess.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LockChessColors = lightColorScheme(
    primary = Color(0xFF356859),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7E8DC),
    onPrimaryContainer = Color(0xFF17382D),
    secondary = Color(0xFF9A6A32),
    background = Color(0xFFF7F8F3),
    onBackground = Color(0xFF17201B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF17201B),
    surfaceVariant = Color(0xFFE4E9DF),
    onSurfaceVariant = Color(0xFF435047)
)

@Composable
fun LockChessTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LockChessColors, content = content)
}
