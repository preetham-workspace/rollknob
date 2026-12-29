package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val RollKnobShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun RollKnobTheme(
    darkTheme: Boolean = false,
    accentColor: Color = Color(0xFF18181B),
    content: @Composable () -> Unit
) {
    // Keep chrome strictly monochrome; accentColor is reserved for the knob itself
    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = MinimalDarkInk,
            onPrimary = MinimalDarkBg,
            primaryContainer = MinimalDarkSurfaceSubtle,
            onPrimaryContainer = MinimalDarkInk,
            secondary = MinimalDarkMuted,
            onSecondary = MinimalDarkBg,
            secondaryContainer = MinimalDarkSurfaceSubtle,
            onSecondaryContainer = MinimalDarkInk,
            tertiary = accentColor,
            background = MinimalDarkBg,
            onBackground = MinimalDarkInk,
            surface = MinimalDarkSurface,
            onSurface = MinimalDarkInk,
            surfaceVariant = MinimalDarkSurfaceSubtle,
            onSurfaceVariant = MinimalDarkMuted,
            surfaceContainerLowest = MinimalDarkBg,
            surfaceContainerLow = MinimalDarkSurface,
            surfaceContainer = MinimalDarkSurfaceSubtle,
            surfaceContainerHigh = MinimalDarkSurfaceSubtle,
            outline = MinimalDarkHairline,
            outlineVariant = MinimalDarkHairline,
            error = MinimalErrorColor
        )
    } else {
        lightColorScheme(
            primary = MinimalLightInk,
            onPrimary = MinimalLightSurface,
            primaryContainer = MinimalLightSurfaceSubtle,
            onPrimaryContainer = MinimalLightInk,
            secondary = MinimalLightMuted,
            onSecondary = MinimalLightSurface,
            secondaryContainer = MinimalLightSurfaceSubtle,
            onSecondaryContainer = MinimalLightInk,
            tertiary = accentColor,
            background = MinimalLightBg,
            onBackground = MinimalLightInk,
            surface = MinimalLightSurface,
            onSurface = MinimalLightInk,
            surfaceVariant = MinimalLightSurfaceSubtle,
            onSurfaceVariant = MinimalLightMuted,
            surfaceContainerLowest = MinimalLightBg,
            surfaceContainerLow = MinimalLightSurface,
            surfaceContainer = MinimalLightSurfaceSubtle,
            surfaceContainerHigh = MinimalLightSurfaceSubtle,
            outline = MinimalLightHairline,
            outlineVariant = MinimalLightHairline,
            error = MinimalErrorColor
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = RollKnobTypography,
        shapes = RollKnobShapes,
        content = content
    )
}
