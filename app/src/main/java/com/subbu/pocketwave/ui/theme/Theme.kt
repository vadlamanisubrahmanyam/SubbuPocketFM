package com.subbu.pocketwave.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.subbu.pocketwave.data.ThemeChoice

/** Colours of the radio itself (dial, needle, markers); fixed in every theme. */
@Immutable
data class RadioColors(
    val bg: Color,
    val panel: Color,
    val line: Color,
    val fg: Color,
    val muted: Color,
    val amber: Color,
    val onAmber: Color,
    val teal: Color,
    val danger: Color,
)

val DarkRadio = RadioColors(
    bg = Color(0xFF0E1317), panel = Color(0xFF182027), line = Color(0xFF2A353F),
    fg = Color(0xFFE9EEF2), muted = Color(0xFF8696A3), amber = Color(0xFFFFB04A),
    onAmber = Color(0xFF1A1206), teal = Color(0xFF56C7CE), danger = Color(0xFFFF6B5E),
)

val LocalRadio = staticCompositionLocalOf { DarkRadio }

val MonoFamily = FontFamily.Monospace

private val type = Typography(
    displayLarge = TextStyle(fontFamily = MonoFamily, fontWeight = FontWeight.SemiBold, fontSize = 64.sp, letterSpacing = (-1).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelSmall = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp, letterSpacing = 1.sp),
)

@Composable
fun PocketWaveTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    val radio = if (choice == ThemeChoice.AMOLED) DarkRadio.copy(bg = Color.Black, panel = Color(0xFF111619)) else DarkRadio
    val base = darkColorScheme(
        primary = radio.amber,
        onPrimary = radio.onAmber,
        primaryContainer = Color(0xFF3A2A14),
        onPrimaryContainer = radio.amber,
        secondary = radio.teal,
        onSecondary = Color(0xFF00201F),
        background = radio.bg,
        onBackground = radio.fg,
        surface = radio.bg,
        onSurface = radio.fg,
        surfaceVariant = radio.panel,
        onSurfaceVariant = radio.muted,
        surfaceContainer = radio.panel,
        surfaceContainerHigh = radio.panel,
        surfaceContainerHighest = radio.line,
        surfaceContainerLow = radio.bg,
        outline = radio.line,
        outlineVariant = radio.line,
        error = radio.danger,
    )
    val scheme = if (choice == ThemeChoice.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Material You tints the chrome; the dial keeps its amber needle.
        dynamicDarkColorScheme(LocalContext.current)
    } else base
    CompositionLocalProvider(LocalRadio provides radio) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
