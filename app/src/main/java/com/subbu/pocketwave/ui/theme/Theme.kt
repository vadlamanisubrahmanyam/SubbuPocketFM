package com.subbu.pocketwave.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.subbu.pocketwave.data.Settings
import com.subbu.pocketwave.data.ThemeChoice

/** Colours of the radio itself (dial, needle, markers), derived from the chosen background. */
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
    val isLight: Boolean = false,
)

data class Swatch(val name: String, val argb: Int)

/** Background choices in Settings → Look. The first is the default. */
val BackgroundPalette = listOf(
    Swatch("Midnight", 0xFF0E1317.toInt()),
    Swatch("AMOLED black", 0xFF000000.toInt()),
    Swatch("Graphite", 0xFF1C1D20.toInt()),
    Swatch("Slate", 0xFF26303A.toInt()),
    Swatch("Navy", 0xFF0B1A2E.toInt()),
    Swatch("Deep teal", 0xFF06221F.toInt()),
    Swatch("Forest", 0xFF0F1E13.toInt()),
    Swatch("Plum", 0xFF1F1328.toInt()),
    Swatch("Wine", 0xFF260E16.toInt()),
    Swatch("Walnut", 0xFF21170F.toInt()),
    Swatch("Mist", 0xFFE9EEF2.toInt()),
    Swatch("Ivory", 0xFFF3F0E8.toInt()),
)

fun radioColorsFor(bg: Color): RadioColors =
    if (bg.luminance() > 0.45f) RadioColors(
        bg = bg,
        panel = lerp(bg, Color.Black, 0.05f),
        line = lerp(bg, Color.Black, 0.15f),
        fg = Color(0xFF15202A), muted = Color(0xFF55636F),
        amber = Color(0xFFB0650A), onAmber = Color.White,
        teal = Color(0xFF0B727A), danger = Color(0xFFC0362C),
        isLight = true,
    ) else RadioColors(
        bg = bg,
        panel = lerp(bg, Color.White, 0.07f),
        line = lerp(bg, Color.White, 0.15f),
        fg = Color(0xFFE9EEF2), muted = Color(0xFF8D9CA8),
        amber = Color(0xFFFFB04A), onAmber = Color(0xFF1A1206),
        teal = Color(0xFF56C7CE), danger = Color(0xFFFF6B5E),
    )

val DarkRadio = radioColorsFor(Color(0xFF0E1317))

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

private fun schemeFor(r: RadioColors): ColorScheme {
    val container = if (r.isLight) Color(0xFFF6DDB8) else Color(0xFF3A2A14)
    return if (r.isLight) lightColorScheme(
        primary = r.amber, onPrimary = r.onAmber, primaryContainer = container, onPrimaryContainer = r.fg,
        secondary = r.teal, onSecondary = Color.White,
        background = r.bg, onBackground = r.fg, surface = r.bg, onSurface = r.fg,
        surfaceVariant = r.panel, onSurfaceVariant = r.muted,
        surfaceContainer = r.panel, surfaceContainerHigh = r.panel, surfaceContainerHighest = r.line, surfaceContainerLow = r.bg,
        outline = r.line, outlineVariant = r.line, error = r.danger,
    ) else darkColorScheme(
        primary = r.amber, onPrimary = r.onAmber, primaryContainer = container, onPrimaryContainer = r.amber,
        secondary = r.teal, onSecondary = Color(0xFF00201F),
        background = r.bg, onBackground = r.fg, surface = r.bg, onSurface = r.fg,
        surfaceVariant = r.panel, onSurfaceVariant = r.muted,
        surfaceContainer = r.panel, surfaceContainerHigh = r.panel, surfaceContainerHighest = r.line, surfaceContainerLow = r.bg,
        outline = r.line, outlineVariant = r.line, error = r.danger,
    )
}

@Composable
fun PocketWaveTheme(choice: ThemeChoice, background: Int = Settings.DEFAULT_BG, content: @Composable () -> Unit) {
    val bg = if (choice == ThemeChoice.AMOLED) Color.Black else Color(background)
    val radio = radioColorsFor(bg)
    val scheme = if (choice == ThemeChoice.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Material You tints buttons and chrome; the background and dial keep your chosen colours.
        val ctx = LocalContext.current
        val dyn = if (radio.isLight) dynamicLightColorScheme(ctx) else dynamicDarkColorScheme(ctx)
        dyn.copy(background = radio.bg, surface = radio.bg, onBackground = radio.fg, onSurface = radio.fg)
    } else schemeFor(radio)
    CompositionLocalProvider(LocalRadio provides radio) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
