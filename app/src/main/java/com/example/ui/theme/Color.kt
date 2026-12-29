package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Calm Minimal Light Palette (default)
val MinimalLightBg = Color(0xFFFAFAFA)
val MinimalLightSurface = Color(0xFFFFFFFF)
val MinimalLightSurfaceSubtle = Color(0xFFF2F2F3)
val MinimalLightInk = Color(0xFF141416)
val MinimalLightMuted = Color(0xFF71717A)
val MinimalLightHairline = Color(0xFFE4E4E7)

// Calm Minimal Dark Palette
val MinimalDarkBg = Color(0xFF0C0C0E)
val MinimalDarkSurface = Color(0xFF141417)
val MinimalDarkSurfaceSubtle = Color(0xFF1C1C20)
val MinimalDarkInk = Color(0xFFF4F4F5)
val MinimalDarkMuted = Color(0xFF8E8E93)
val MinimalDarkHairline = Color(0xFF27272A)

val MinimalSuccessDot = Color(0xFF10B981)
val MinimalPendingDot = Color(0xFFD97706)
val MinimalErrorColor = Color(0xFFDC2626)

fun Color.contrastingForeground(): Color {
    val luminance = 0.299f * red + 0.587f * green + 0.114f * blue
    return if (luminance > 0.62f) Color(0xFF111113) else Color(0xFFFFFFFF)
}
