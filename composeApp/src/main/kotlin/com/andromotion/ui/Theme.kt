package com.andromotion.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// True AMOLED Pure Black (#000000) & Pure White (#FFFFFF)
private val AmoledDark = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    secondary = Color(0xFF00D4C8),
    onSecondary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0D0D10),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF18181C),
    onSurfaceVariant = Color(0xFFA1A1AA),
    outline = Color(0xFF27272A)
)

private val AmoledLight = lightColorScheme(
    primary = Color(0xFF0A0A0C),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF00B8AD),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0A0A0C),
    surface = Color(0xFFF6F6F8),
    onSurface = Color(0xFF0A0A0C),
    surfaceVariant = Color(0xFFFFFFFF),
    onSurfaceVariant = Color(0xFF6B7280),
    outline = Color(0xFFE5E7EB)
)

private val Yellow = Color(0xFFFFD60A)
private val Legacy = darkColorScheme(
    primary = Yellow, onPrimary = Color.Black, secondary = Yellow, onSecondary = Color.Black,
    secondaryContainer = Color(0xFF2C2C2E), onSecondaryContainer = Color.White,
    background = Color.Black, onBackground = Color.White,
    surface = Color(0xFF1C1C1E), onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = Color(0xFF98989F),
    surfaceContainerLow = Color(0xFF1C1C1E), surfaceContainerHighest = Color(0xFF2C2C2E),
    outline = Color(0xFF38383A)
)

val LocalLegacy = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun AndroMotionTheme(amoledBlack: Boolean, legacy: Boolean = false, content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalLegacy provides legacy) { MaterialTheme(
        colorScheme = if (legacy) Legacy else if (amoledBlack) AmoledDark else AmoledLight,
        shapes = if (legacy) Shapes(small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp)) else Shapes(),
        typography = Typography(),
        content = content
    ) }
}
