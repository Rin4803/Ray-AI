package com.rayxe.rayai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val RayColors = darkColorScheme(
    primary = Color(0xFFA99BFF),
    onPrimary = Color(0xFF171327),
    secondary = Color(0xFF74D9D0),
    background = Color(0xFF090B12),
    surface = Color(0xFF141925),
    surfaceVariant = Color(0xFF20283A),
    onBackground = Color(0xFFF0F2FA),
    onSurface = Color(0xFFF0F2FA),
    onSurfaceVariant = Color(0xFFB9C0D2)
)

@Composable
fun RayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = RayColors, content = content)
}
