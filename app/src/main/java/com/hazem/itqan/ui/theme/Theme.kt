package com.hazem.itqan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R

/**
 * The app's colours, light or dark. [dark] is set by [ItqanTheme] before anything is drawn; switching the theme (in
 * Settings, or the phone's own dark mode when Itqan follows it) recreates the screen, so every colour is read afresh.
 * The dark colours keep the same green and gold, lifted so they read on a near-black background.
 */
object Palette {
    @Volatile var dark = false

    private fun pick(light: Long, night: Long) = Color(if (dark) night else light)

    val Green get() = pick(0xFF1E5B45, 0xFF358A68)
    val GreenDark get() = pick(0xFF153F31, 0xFF276A50)
    val Gold get() = pick(0xFFC9A24A, 0xFFD2AE5C)
    /** The background of the word being recited. */
    val SoftGold get() = pick(0xFFF3DFA6, 0xFF5C4B1F)
    val GoldText get() = pick(0xFF8A6416, 0xFFE2C070)
    val Cream get() = pick(0xFFF7F1E3, 0xFF111614)
    val Card get() = pick(0xFFFFFDF7, 0xFF1A211D)
    val Ink get() = pick(0xFF1F2A24, 0xFFE9E4D6)
    val Muted get() = pick(0xFF5D6B63, 0xFF9CAAA2)
    val Line get() = pick(0xFFEDE4CC, 0xFF2F3934)
    val NextBg get() = pick(0xFFF7EBCB, 0xFF3A321F)
    val GreenTint get() = pick(0xFFE3EEE7, 0xFF1E3A2D)
    /** Mistakes and errors: the text, and the pale background behind a wrong word. */
    val Red get() = pick(0xFFB3261E, 0xFFF08A7E)
    val RedBg get() = pick(0xFFFBE9E7, 0xFF4A2421)
    /** Tashkeel (haraka) mistakes: a violet kept apart from the red of word mistakes and from the gold and green. */
    val Haraka get() = pick(0xFF7A3DB8, 0xFFC9A2F2)
    val HarakaBg get() = pick(0xFFEFE5FA, 0xFF35264A)
}

val Plex = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.plex_arabic_semibold, FontWeight.Bold),
)

/** Amiri Quran: the Mushaf text. */
val Mushaf = FontFamily(Font(R.font.amiri_quran, FontWeight.Normal))

private val base = Typography()

private val ItqanTypography = Typography(
    headlineMedium = base.headlineMedium.copy(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 24.sp),
    headlineSmall = base.headlineSmall.copy(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleLarge = base.titleLarge.copy(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 20.sp),
    titleMedium = base.titleMedium.copy(fontFamily = Plex, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    titleSmall = base.titleSmall.copy(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 15.sp),
    bodyLarge = base.bodyLarge.copy(fontFamily = Plex, fontSize = 16.sp),
    bodyMedium = base.bodyMedium.copy(fontFamily = Plex, fontSize = 14.sp),
    bodySmall = base.bodySmall.copy(fontFamily = Plex, fontSize = 13.sp),
    labelLarge = base.labelLarge.copy(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 15.sp),
    labelMedium = base.labelMedium.copy(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 13.sp),
    labelSmall = base.labelSmall.copy(fontFamily = Plex, fontSize = 12.sp),
)

val QuranStyle get() = TextStyle(fontFamily = Mushaf, fontSize = 26.sp, lineHeight = 56.sp, color = Palette.Ink)

/** [dark] follows the phone, or the choice in Settings, which Android applies to the whole app (see MainActivity). */
@Composable
fun ItqanTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    Palette.dark = dark
    val colors = if (dark) {
        darkColorScheme(
            primary = Palette.Green,
            onPrimary = Color.White,
            secondary = Palette.Gold,
            onSecondary = Color(0xFF1A1405),
            background = Palette.Cream,
            onBackground = Palette.Ink,
            surface = Palette.Card,
            onSurface = Palette.Ink,
            surfaceVariant = Palette.Line,
            onSurfaceVariant = Palette.Muted,
            surfaceContainer = Palette.Card,
            surfaceContainerHigh = Palette.Card,
            surfaceContainerHighest = Palette.Card,
            outline = Palette.Line,
            error = Palette.Red,
        )
    } else {
        lightColorScheme(
            primary = Palette.Green,
            onPrimary = Color.White,
            secondary = Palette.Gold,
            onSecondary = Palette.Ink,
            background = Palette.Cream,
            onBackground = Palette.Ink,
            surface = Palette.Card,
            onSurface = Palette.Ink,
            surfaceVariant = Palette.Line,
            onSurfaceVariant = Palette.Muted,
            surfaceContainer = Palette.Card,
            surfaceContainerHigh = Palette.Card,
            outline = Palette.Line,
            error = Color(0xFFA23B2A),
        )
    }
    MaterialTheme(
        colorScheme = colors,
        typography = ItqanTypography,
        content = content,
    )
}
