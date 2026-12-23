package com.hazem.itqan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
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
 * The dark colours keep the same green and gold, lifted so they read on a near-black background. From 1.11.0 they are
 * the palette of the star-and-Mushaf logo (green #1E5B45, gold #D4AF5A), every text colour at least 4.5:1 on its
 * background in both modes; gold is a fill in light mode (GoldText for gold-coloured text).
 */
object Palette {
    @Volatile var dark = false

    /**
     * True while a Mushaf page is drawn for night reading (see [page]): a black page, white text, and the dark-mode
     * highlight colours whatever the app's own theme.
     */
    @Volatile var nightPage = false
        private set

    private fun pick(light: Long, night: Long) = Color(if (dark || nightPage) night else light)

    /** Runs [block] (a Mushaf page's drawing) with the night-reading colours when [night] is on. */
    inline fun <T> page(night: Boolean, block: () -> T): T {
        if (!night) return block()
        val was = nightPage
        setNightPage(true)
        try {
            return block()
        } finally {
            setNightPage(was)
        }
    }

    @PublishedApi internal fun setNightPage(on: Boolean) {
        nightPage = on
    }

    val Green get() = pick(0xFF1E5B45, 0xFF358A68)
    val GreenDark get() = pick(0xFF153F31, 0xFF276A50)
    /**
     * Green for text, icons and thin marks on the page or a card. In dark mode the button green is too dim for text on a
     * near-black background, so text takes a lighter green.
     */
    val GreenText get() = pick(0xFF1E5B45, 0xFF86D0AC)
    val Gold get() = pick(0xFFD4AF5A, 0xFFD4AF5A)
    /** The background of the word being recited. */
    val SoftGold get() = pick(0xFFF3DFA6, 0xFF5C4B1F)
    val GoldText get() = pick(0xFF7A5B14, 0xFFE3C47A)
    val Cream get() = pick(0xFFF7F1E3, 0xFF0F1A15)
    val Card get() = if (nightPage) Color.Black else pick(0xFFFFFDF7, 0xFF18261F)
    val Ink get() = if (nightPage) Color(0xFFF7F7F2) else pick(0xFF1B2620, 0xFFECE6D6)
    val Muted get() = pick(0xFF55615A, 0xFFA9B3AC)
    val Line get() = pick(0xFFEDE4CC, 0xFF2F3934)
    val NextBg get() = pick(0xFFF7EBCB, 0xFF3A321F)
    val GreenTint get() = pick(0xFFE3EEE7, 0xFF1E3A2D)
    /** Mistakes and errors: the text, and the pale background behind a wrong word. */
    val Red get() = pick(0xFFB3261E, 0xFFF2B8B5)
    val RedBg get() = pick(0xFFFBE9E7, 0xFF4A2421)
    /** Tashkeel (haraka) mistakes: a violet kept apart from the red of word mistakes and from the gold and green. */
    val Haraka get() = pick(0xFF7A3DB8, 0xFFC9A2F2)
    val HarakaBg get() = pick(0xFFEFE5FA, 0xFF35264A)

    /** The ornamented surah frame on the page: gold by day, a vivid copper at night so it stands out on black. */
    val Frame get() = if (nightPage) Color(0xFFE8803F) else Gold
    /** The ayah markers on the page: the ink by day, a clear green at night. */
    val Marker get() = if (nightPage) Color(0xFF4FC79C) else Ink
    /**
     * The colours of al-Ma'sarawi's key for the words of a riwaya Mushaf read differently from Hafs, by
     * [com.hazem.itqan.mushaf.RiwayaKind] ordinal: red usul and farsh, blue naql and sakt, green taqlil and imala, pink
     * ibdal, violet idgham, and a neutral grey for silat al-mim and madd. Each set is checked to keep every pair apart for
     * the common kinds of colour blindness and at 3:1 or more on its page (cream by day; the dark page and black at night).
     */
    fun riwayaKind(kind: Int): Color = when (kind) {
        0 -> pick(0xFFA80401, 0xFFFA3B15)
        1 -> pick(0xFF1E69FA, 0xFF2E99FF)
        2 -> pick(0xFF309143, 0xFF4FB182)
        3 -> pick(0xFFDC5E9C, 0xFFE63FAF)
        4 -> pick(0xFF7612A0, 0xFF8F50ED)
        else -> pick(0xFF878C88, 0xFF8E9590)
    }
    /** The Shatibiyya print's colours: red for rumuz and readers' names, blue for Quranic words. */
    val MatnRed get() = pick(0xFFC62828, 0xFFFF8A80)
    val MatnBlue get() = pick(0xFF1565C0, 0xFF82B1FF)
    /** The page number and the place on the page: gold by day, light grey at night. */
    val PageLabel get() = if (nightPage) Color(0xFFB8B8B8) else GoldText
}

/** Whether the Mushaf pages are drawn for night reading: black page, white text (its own choice, apart from the theme). */
val LocalNightPage = androidx.compose.runtime.staticCompositionLocalOf { false }

val Plex = FontFamily(
    Font(R.font.plex_arabic_regular, FontWeight.Normal),
    Font(R.font.plex_arabic_medium, FontWeight.Medium),
    Font(R.font.plex_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.plex_arabic_semibold, FontWeight.Bold),
)

/** Amiri Quran: Arabic text in a classical hand (hadith, poems, du'as). */
val Mushaf = FontFamily(Font(R.font.amiri_quran, FontWeight.Normal))

/** The King Fahd Complex's Hafs font (KFGQPC Uthmanic Hafs v22): every ayah of the Hafs text, as its Mushaf writes it. */
val Hafs = FontFamily(Font(R.font.uthmanic_hafs_v22, FontWeight.Normal))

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

val QuranStyle get() = TextStyle(fontFamily = Hafs, fontSize = 26.sp, lineHeight = 56.sp, color = Palette.Ink)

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
    MaterialTheme(colorScheme = colors, typography = ItqanTypography) {
        // Text and icons with no colour of their own take the theme's ink. Without this they would be black (Compose's
        // default outside a Surface), which can't be read in dark mode.
        CompositionLocalProvider(LocalContentColor provides Palette.Ink, content = content)
    }
}
