package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val WaDarkColorScheme = darkColorScheme(
    primary = WaGreen,
    onPrimary = WaBg,
    primaryContainer = WaTeal,
    onPrimaryContainer = WaText,
    secondary = WaDarkGreen,
    onSecondary = WaText,
    secondaryContainer = WaPanel,
    onSecondaryContainer = WaText,
    tertiary = WaAmber,
    onTertiary = WaBg,
    background = WaBg,
    onBackground = WaText,
    surface = WaCard,
    onSurface = WaText,
    surfaceVariant = WaPanel,
    onSurfaceVariant = WaMuted,
    surfaceContainerLowest = WaBg,
    surfaceContainerLow = WaCard,
    surfaceContainer = WaCard,
    surfaceContainerHigh = WaPanel,
    surfaceContainerHighest = WaBorder,
    outline = WaBorder,
    outlineVariant = WaBorder.copy(alpha = 0.6f),
    error = WaRed,
    onError = WaBg,
    errorContainer = WaRedContainer,
    onErrorContainer = WaRed
)

val WaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun WaStoryHdTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = WaDarkColorScheme,
        typography = AppTypography,
        shapes = WaShapes,
        content = content
    )
}
