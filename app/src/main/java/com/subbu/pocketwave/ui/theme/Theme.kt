package com.subbu.pocketwave.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.subbu.pocketwave.data.Appearance
import com.subbu.pocketwave.data.Settings
import com.subbu.pocketwave.data.ThemeChoice

/** Colours of the whole app and the radio itself (dial, needle, markers). */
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

/** Light backgrounds (always paired with dark text). The first is the default. */
val LightPalette = listOf(
    Swatch("Cloud", 0xFFF3F5F7.toInt()),
    Swatch("Snow", 0xFFFFFFFF.toInt()),
    Swatch("Pearl", 0xFFE7E8EB.toInt()),
    Swatch("Mist", 0xFFE6EDF2.toInt()),
    Swatch("Sky", 0xFFE3EEFA.toInt()),
    Swatch("Aqua", 0xFFDDF1F1.toInt()),
    Swatch("Mint", 0xFFE3F3EA.toInt()),
    Swatch("Sage", 0xFFE2E8DC.toInt()),
    Swatch("Lemon", 0xFFF8F3D9.toInt()),
    Swatch("Ivory", 0xFFF6F2E8.toInt()),
    Swatch("Sand", 0xFFEFE5D3.toInt()),
    Swatch("Peach", 0xFFFBE8DC.toInt()),
    Swatch("Blush", 0xFFF8E6EA.toInt()),
    Swatch("Lavender", 0xFFECE8F7.toInt()),
)

/** Dark backgrounds (always paired with light text). */
val DarkPalette = listOf(
    Swatch("Midnight", 0xFF0E1317.toInt()),
    Swatch("True black", 0xFF000000.toInt()),
    Swatch("Charcoal", 0xFF1A1A1D.toInt()),
    Swatch("Ink", 0xFF101828.toInt()),
    Swatch("Ocean", 0xFF0B2533.toInt()),
    Swatch("Evergreen", 0xFF10241C.toInt()),
    Swatch("Aubergine", 0xFF22152B.toInt()),
    Swatch("Espresso", 0xFF221A15.toInt()),
)

/** Text colours offered on light backgrounds. */
val LightTextPalette = listOf(
    Swatch("Charcoal", 0xFF15202A.toInt()),
    Swatch("Black", 0xFF000000.toInt()),
    Swatch("Navy", 0xFF0C2342.toInt()),
    Swatch("Forest", 0xFF14301F.toInt()),
    Swatch("Brown", 0xFF3A2A1E.toInt()),
    Swatch("Plum", 0xFF33183F.toInt()),
)

/** Accent (needle, play button, highlights): a light-background and a dark-background shade each. */
data class Accent(val name: String, val onLight: Int, val onDark: Int)

val AccentPalette = listOf(
    Accent("Amber", 0xFFB0650A.toInt(), 0xFFFFB04A.toInt()),
    Accent("Coral", 0xFFC2410C.toInt(), 0xFFFF8A65.toInt()),
    Accent("Red", 0xFFB91C1C.toInt(), 0xFFFF6B6B.toInt()),
    Accent("Rose", 0xFFBE185D.toInt(), 0xFFF472B6.toInt()),
    Accent("Violet", 0xFF6D28D9.toInt(), 0xFFB39DFF.toInt()),
    Accent("Blue", 0xFF1D4ED8.toInt(), 0xFF7CB4FF.toInt()),
    Accent("Teal", 0xFF0F766E.toInt(), 0xFF4FD1C5.toInt()),
    Accent("Green", 0xFF15803D.toInt(), 0xFF7BDC8C.toInt()),
)

fun radioColorsFor(bg: Color, lightText: Color = Color(0xFF15202A), accent: Accent = AccentPalette[0]): RadioColors {
    // Text follows the real brightness of the background, so a custom colour is always readable.
    return if (bg.luminance() > 0.4f) RadioColors(
        bg = bg,
        panel = lerp(bg, Color.Black, 0.05f),
        line = lerp(bg, Color.Black, 0.15f),
        fg = lightText,
        muted = lerp(lightText, bg, 0.42f),
        amber = Color(accent.onLight), onAmber = Color.White,
        teal = Color(0xFF0B727A), danger = Color(0xFFC0362C),
        isLight = true,
    ) else RadioColors(
        bg = bg,
        panel = lerp(bg, Color.White, 0.07f),
        line = lerp(bg, Color.White, 0.15f),
        fg = Color(0xFFE9EEF2), muted = Color(0xFF8D9CA8),
        amber = Color(accent.onDark), onAmber = Color(0xFF1A1206),
        teal = Color(0xFF56C7CE), danger = Color(0xFFFF6B5E),
    )
}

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
    val container = lerp(r.bg, r.amber, 0.22f)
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

/** Works out the colours from Settings → Look. */
@Composable
fun resolveRadioColors(s: Settings): RadioColors {
    val dark = when (s.appearance) {
        Appearance.DARK -> true
        Appearance.LIGHT -> false
        Appearance.SYSTEM -> isSystemInDarkTheme()
    }
    val bg = when {
        dark && s.theme == ThemeChoice.AMOLED -> Color.Black
        dark -> Color(s.bgColor)
        else -> Color(s.lightBgColor)
    }
    val text = Color(LightTextPalette.getOrElse(s.lightText) { LightTextPalette[0] }.argb)
    val accent = AccentPalette.getOrElse(s.accent) { AccentPalette[0] }
    return radioColorsFor(bg, text, accent)
}

@Composable
fun PocketWaveTheme(settings: Settings = Settings(), content: @Composable () -> Unit) {
    val radio = resolveRadioColors(settings)
    val scheme = if (settings.theme == ThemeChoice.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Material You tints buttons and chrome; background, text and dial keep your choices.
        val ctx = LocalContext.current
        val dyn = if (radio.isLight) dynamicLightColorScheme(ctx) else dynamicDarkColorScheme(ctx)
        dyn.copy(background = radio.bg, surface = radio.bg, onBackground = radio.fg, onSurface = radio.fg)
    } else schemeFor(radio)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // Dark status-bar icons on a light background, light icons on a dark one.
            (view.context as? Activity)?.window?.let { w ->
                WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = radio.isLight
                    isAppearanceLightNavigationBars = radio.isLight
                }
                w.decorView.setBackgroundColor(radio.bg.toArgb())
            }
        }
    }
    CompositionLocalProvider(LocalRadio provides radio) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
