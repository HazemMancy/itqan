package com.hazem.itqan.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R

object Palette {
    val Green = Color(0xFF1E5B45)
    val GreenDark = Color(0xFF153F31)
    val Gold = Color(0xFFC9A24A)
    val SoftGold = Color(0xFFF3DFA6)
    val GoldText = Color(0xFF8A6416)
    val Cream = Color(0xFFF7F1E3)
    val Card = Color(0xFFFFFDF7)
    val Ink = Color(0xFF1F2A24)
    val Muted = Color(0xFF5D6B63)
    val Line = Color(0xFFEDE4CC)
    val NextBg = Color(0xFFF7EBCB)
    val GreenTint = Color(0xFFE3EEE7)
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

val QuranStyle = TextStyle(fontFamily = Mushaf, fontSize = 26.sp, lineHeight = 56.sp, color = Palette.Ink)

@Composable
fun ItqanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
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
        ),
        typography = ItqanTypography,
        content = content,
    )
}
