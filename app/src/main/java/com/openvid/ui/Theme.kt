package com.openvid.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

val Accent = Color(0xFF5B4BFF)

private val Light = lightColorScheme(
    primary = Accent, onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E7FF), onPrimaryContainer = Color(0xFF1B1480),
    background = Color(0xFFF6F7FA), onBackground = Color(0xFF14151A),
    surface = Color(0xFFF6F7FA), onSurface = Color(0xFF14151A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFEFF0F5),
    surfaceContainerHigh = Color(0xFFE6E8EF), onSurfaceVariant = Color(0xFF656877),
    outlineVariant = Color(0xFFDCDEE7), error = Color(0xFFD33A3A),
)
private val Dark = darkColorScheme(
    primary = Color(0xFF8F84FF), onPrimary = Color(0xFF0E0A3D),
    primaryContainer = Color(0xFF2A2468), onPrimaryContainer = Color(0xFFE0DDFF),
    background = Color(0xFF0E0F14), onBackground = Color(0xFFECEDF3),
    surface = Color(0xFF0E0F14), onSurface = Color(0xFFECEDF3),
    surfaceContainerLowest = Color(0xFF1A1B22), surfaceContainerLow = Color(0xFF22242C),
    surfaceContainerHigh = Color(0xFF2B2D37), onSurfaceVariant = Color(0xFF9A9DAE),
    outlineVariant = Color(0xFF33353F), error = Color(0xFFFF7A7A),
)

/**
 * Fonts: AI replies and greetings use a serif face, UI uses the system sans.
 * To use a custom font: put e.g. newsreader_regular.ttf in res/font and set
 *   val serif = FontFamily(Font(R.font.newsreader_regular))
 */
object AppType {
    val serif: FontFamily = FontFamily.Serif
    val greeting = TextStyle(fontFamily = serif, fontSize = 34.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp, textAlign = TextAlign.Center)
    val sub = TextStyle(fontFamily = serif, fontSize = 20.sp, lineHeight = 28.sp, textAlign = TextAlign.Center)
    val reply = TextStyle(fontFamily = serif, fontSize = 17.sp, lineHeight = 28.sp)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 23.sp)
    val label = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium)
    val code = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 20.sp)
}

@Composable
fun OpenVidTheme(dark: Boolean, dynamic: Boolean = false, colorfulIcons: Boolean = true, content: @Composable () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cs = if (dynamic && android.os.Build.VERSION.SDK_INT >= 31) { if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx) } else if (dark) Dark else Light
    CompositionLocalProvider(LocalIconDarkTheme provides dark, LocalColorfulIcons provides colorfulIcons) {
      MaterialTheme(colorScheme = cs) {
        Surface(Modifier.fillMaxSize(), color = cs.background, contentColor = cs.onBackground, content = content)
      }
    }
}

/** Global icon appearance. Colorful is the default; Legacy is theme-aware monochrome. */
val LocalColorfulIcons = androidx.compose.runtime.staticCompositionLocalOf { true }
val LocalIconDarkTheme = androidx.compose.runtime.staticCompositionLocalOf { false }

@Composable
fun OpenVidIcon(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
) {
    val colorful = LocalColorfulIcons.current
    val dark = LocalIconDarkTheme.current
    val resolvedTint = if (!colorful) {
        if (dark) Color.White else Color.Black
    } else if (tint != Color.Unspecified) tint else colorfulIconTint(imageVector.name)
    Icon(imageVector = imageVector, contentDescription = contentDescription, modifier = modifier, tint = resolvedTint)
}

private fun colorfulIconTint(name: String): Color {
    val key = name.lowercase()
    return when {
        listOf("search", "visibility", "eye", "arrow", "play", "volume").any(key::contains) -> Color(0xFF2878D0)
        listOf("edit", "write", "pencil", "description", "file", "copy").any(key::contains) -> Color(0xFF168B83)
        listOf("check", "done", "thumbup", "add", "send").any(key::contains) -> Color(0xFF269B62)
        listOf("delete", "error", "close", "cancel", "thumbdown").any(key::contains) -> Color(0xFFD45151)
        listOf("settings", "tune", "build", "terminal", "calculate").any(key::contains) -> Color(0xFFB77A22)
        listOf("light", "autoawesome", "sparkle", "star").any(key::contains) -> Color(0xFF9165D8)
        listOf("menu", "keyboard", "expand", "arrowdown", "arrowup").any(key::contains) -> Color(0xFF64748B)
        else -> Color(0xFF477CCB)
    }
}
