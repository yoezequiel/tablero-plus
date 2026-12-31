package com.yoezequiel.moto.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Background = Color(0xFF0F1113)
val Surface = Color(0xFF181B1F)
val Line = Color(0xFF2A2E35)
val TextColor = Color(0xFFF1F2F4)
val Muted = Color(0xFF969DA8)
val Accent = Color(0xFFD2372F)
val Ok = Color(0xFF4CC38A)
val Warn = Color(0xFFE5A23D)

private val colors = darkColorScheme(
    primary = Accent, onPrimary = TextColor, background = Background, onBackground = TextColor,
    surface = Surface, onSurface = TextColor, onSurfaceVariant = Muted, outline = Line,
    surfaceContainer = Surface, surfaceContainerHigh = Surface, surfaceContainerHighest = Line,
    secondaryContainer = Line, onSecondaryContainer = TextColor,
)

@Composable
fun TableroTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, content = content)
