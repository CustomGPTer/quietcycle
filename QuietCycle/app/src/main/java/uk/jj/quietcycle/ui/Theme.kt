// SPDX-License-Identifier: GPL-3.0-only
// QuietCycle – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.quietcycle.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import uk.jj.quietcycle.R
import uk.jj.quietcycle.data.ThemeMode

@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val inset: Color,
    val line: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val onInk: Color,
    val low: Color,
    val mid: Color,
    val high: Color,
    val accent: Color,
    val accentSoft: Color,
    val danger: Color,
    /** Period days. Fixed, so it means the same thing whatever accent is chosen. */
    val period: Color,
    val periodSoft: Color,
    /** Text and marks drawn on a period fill: white on the deep pink of the light theme, near-black on the light pink of the dark theme. */
    val onPeriod: Color,
    /** Estimated fertile days and the ovulation range. */
    val fertile: Color,
    val fertileSoft: Color,
) {
    /** Smoothly blends calm green, amber and terracotta across 0..10. */
    fun level(level: Float): Color = when {
        level <= 3f -> low
        level <= 5f -> lerp(low, mid, (level - 3f) / 2f)
        level <= 7f -> lerp(mid, high, (level - 5f) / 2f)
        else -> high
    }

    fun level(level: Int) = level(level.toFloat())
}

data class AccentChoice(val name: String, val light: Color, val dark: Color)

val Accents = listOf(
    AccentChoice("Lavender", Color(0xFF6B5BA5), Color(0xFFAFA2E0)),
    AccentChoice("Sage", Color(0xFF4F7F5F), Color(0xFF8FC09D)),
    AccentChoice("Sea", Color(0xFF3B8180), Color(0xFF7CC3C1)),
    AccentChoice("Rose", Color(0xFFA65B74), Color(0xFFE29DB3)),
    AccentChoice("Clay", Color(0xFFB8653F), Color(0xFFE6A07E)),
)

fun palette(dark: Boolean, accent: Int): Palette {
    val a = Accents[accent.coerceIn(0, Accents.lastIndex)]
    return if (!dark) Palette(
        dark = false,
        bg = Color(0xFFF4EFE9), surface = Color(0xFFFBF8F5), inset = Color(0xFFECE5DE), line = Color(0xFFE3DAD1),
        ink = Color(0xFF221C28), inkSoft = Color(0xFF675F6C), inkFaint = Color(0xFF6F6873), onInk = Color(0xFFFBF8F5),
        low = Color(0xFF4F7F5F), mid = Color(0xFFAE7B22), high = Color(0xFFB4523C),
        accent = a.light, accentSoft = a.light.copy(alpha = 0.14f), danger = Color(0xFFB4523C),
        period = Color(0xFFB5506F), periodSoft = Color(0xFFF3D9E0), onPeriod = Color.White, fertile = Color(0xFF3B8180), fertileSoft = Color(0xFFD3E9E7),
    ) else Palette(
        dark = true,
        bg = Color(0xFF17141B), surface = Color(0xFF211D26), inset = Color(0xFF2C2731), line = Color(0xFF39333F),
        ink = Color(0xFFF1ECF2), inkSoft = Color(0xFFB9B1BD), inkFaint = Color(0xFF9A929E), onInk = Color(0xFF1B171F),
        low = Color(0xFF86B893), mid = Color(0xFFDDAA4E), high = Color(0xFFE0806A),
        accent = a.dark, accentSoft = a.dark.copy(alpha = 0.16f), danger = Color(0xFFE0806A),
        period = Color(0xFFE596AF), periodSoft = Color(0xFF4A2B38), onPeriod = Color(0xFF1B171F), fertile = Color(0xFF7CC3C1), fertileSoft = Color(0xFF23403F),
    )
}

val LocalPalette = staticCompositionLocalOf { palette(false, 3) }
val LocalReduceMotion = staticCompositionLocalOf { false }

val Serif = FontFamily(
    Font(R.font.newsreader_text, FontWeight.Normal),
    Font(R.font.newsreader_medium, FontWeight.Medium),
    Font(R.font.newsreader_semibold, FontWeight.SemiBold),
)
val Sans = FontFamily(
    Font(R.font.dmsans_regular, FontWeight.Normal),
    Font(R.font.dmsans_medium, FontWeight.Medium),
    Font(R.font.dmsans_semibold, FontWeight.SemiBold),
)

object Type {
    val display = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.01).em)
    val title = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 32.sp)
    val heading = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp)
    val bar = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp)
    val body = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp)
    val bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp)
    val small = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
    val smallMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
    val label = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 0.14.em)
    val button = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
    val bigNumber = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 96.sp, lineHeight = 100.sp)
}

@Composable
fun QuietTheme(mode: ThemeMode, accent: Int, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val p = palette(dark, accent)
    val scheme = if (dark) darkColorScheme(
        primary = p.ink, onPrimary = p.onInk, background = p.bg, surface = p.surface, onSurface = p.ink,
        onBackground = p.ink, secondary = p.accent, outline = p.line, surfaceVariant = p.inset, onSurfaceVariant = p.inkSoft,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface, surfaceContainer = p.surface,
    ) else lightColorScheme(
        primary = p.ink, onPrimary = p.onInk, background = p.bg, surface = p.surface, onSurface = p.ink,
        onBackground = p.ink, secondary = p.accent, outline = p.line, surfaceVariant = p.inset, onSurfaceVariant = p.inkSoft,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface, surfaceContainer = p.surface,
    )
    CompositionLocalProvider(LocalPalette provides p, LocalReduceMotion provides reduceMotion) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
