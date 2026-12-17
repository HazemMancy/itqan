package com.hazem.itqan.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hazem.itqan.R
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.HijriMonths
import com.hazem.itqan.data.SalahSettings
import com.hazem.itqan.ui.theme.Palette
import java.time.LocalDate

/**
 * Whose crescent announcements set the Hijri date (Egypt's Dar al-Ifta, Saudi Arabia's, or by the place: Egypt in
 * Egypt, Saudi Arabia elsewhere), or the Umm al-Qura calendar alone; and a day or two either way to match the local
 * sighting.
 */
@Composable
internal fun HijriCard(s: SalahSettings, set: ((SalahSettings) -> SalahSettings) -> Unit) {
    val arabic = isArabic()
    ItqanCard(padding = 16.dp) {
        Text(stringResource(R.string.hijri_title), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        val today = runCatching { HijriDate.of(LocalDate.now(), s).format(arabic) }.getOrNull()
        if (today != null) Text(localDigits(today, arabic), style = MaterialTheme.typography.bodyMedium, color = Palette.GreenText)
        Spacer(Modifier.height(10.dp))
        val options = listOf(HijriMonths.SOURCE_AUTO, HijriMonths.SOURCE_EGYPT, HijriMonths.SOURCE_SAUDI, HijriMonths.SOURCE_CALENDAR)
        Segmented(
            listOf(
                stringResource(R.string.hijri_auto), stringResource(R.string.hijri_egypt),
                stringResource(R.string.hijri_saudi), stringResource(R.string.hijri_calendar),
            ),
            options.indexOf(s.hijriSource).coerceAtLeast(0),
        ) { i -> set { it.copy(hijriSource = options[i]) } }
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(
                when (s.hijriSource) {
                    HijriMonths.SOURCE_EGYPT -> R.string.hijri_egypt_sub
                    HijriMonths.SOURCE_SAUDI -> R.string.hijri_saudi_sub
                    HijriMonths.SOURCE_CALENDAR -> R.string.hijri_calendar_sub
                    else -> R.string.hijri_auto_sub
                },
            ),
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
        )
        Spacer(Modifier.height(6.dp))
        Stepper(stringResource(R.string.hijri_adjust), s.hijriAdjust, -2, 2, signed = true) { v -> set { it.copy(hijriAdjust = v) } }
    }
}
