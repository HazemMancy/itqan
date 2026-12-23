package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.data.AyahText
import com.hazem.itqan.data.Daily
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import com.hazem.itqan.hadith.Hadith
import com.hazem.itqan.hadith.HadithBook
import com.hazem.itqan.hadith.HadithData
import com.hazem.itqan.hadith.HadithText
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.theme.Hafs
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter

/** Where the Home screen's links lead. */
class HomeNav(
    val settings: () -> Unit,
    val prayer: () -> Unit,
    val mushaf: () -> Unit,
    val recite: () -> Unit,
    val wird: () -> Unit,
    val mutun: () -> Unit,
    val qibla: () -> Unit,
    val tasbih: () -> Unit,
    val adhkar: (String) -> Unit,
    val hadith: (Int?) -> Unit,
)

/**
 * The Home screen: the way into every part of the app, and the day's three readings. It opens on the date, the next
 * prayer and today's wird; then a tile for each place people open every day; then the ayah, hadith and du'a of the day
 * ([Daily]), each with its source.
 */
@Composable
fun HomeScreen(quran: Quran, store: Store, wird: PortionState?, nav: HomeNav) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val arabic = isArabic()
    val day = rememberToday()
    val epochDay = day.toEpochDay()
    val locale = LocalConfiguration.current.locales[0]
    val hijri = localDigits(day.format(DateTimeFormatter.ofPattern("EEEE", locale)) + " " + HijriDate.of(day).format(arabic), arabic)
    val gregorian = localDigits(day.format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)) + if (arabic) " م" else "", arabic)

    // The clock, to the second, for the next prayer.
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Instant.now()
            delay(1000 - (System.currentTimeMillis() % 1000) + 5)
        }
    }
    val s = data.settings.salah
    val zone = Salah.zone(s)
    val localDay = now.atZone(zone).toLocalDate()
    val times = remember(s, localDay) {
        val la = s.lat
        val lo = s.lon
        if (la == null || lo == null) null else {
            val m = Salah.method(s)
            Salah.times(la, lo, localDay, m, s.hanafi, s.adjust, SalahAlarms.isRamadan(localDay)) to
                Salah.times(la, lo, localDay.plusDays(1), m, s.hanafi, s.adjust, SalahAlarms.isRamadan(localDay.plusDays(1)))[Salah.FAJR]
        }
    }
    val nextIndex = times?.first?.let { t -> Salah.PRAYERS.firstOrNull { t[it].isAfter(now) } }
    val nextAt = times?.let { (t, fajr) -> if (nextIndex != null) t[nextIndex] else fajr }
    // Evening adhkar from Asr (or 3 PM with no place set), morning adhkar before.
    val evening = times?.first?.let { now.isAfter(it[Salah.ASR]) } ?: (now.atZone(zone).hour >= 15)

    Column(
        Modifier.fillMaxSize().background(Palette.Cream).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.greeting), style = MaterialTheme.typography.headlineSmall)
                Text(hijri, style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                Text(gregorian, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            SettingsGear(nav.settings)
        }

        // The next prayer and today's wird, side by side, the two cards always the same height.
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ItqanCard(Modifier.weight(1f).fillMaxHeight().clickable(onClick = nav.prayer), padding = 14.dp) {
                Text(stringResource(R.string.salah_next), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                if (nextAt == null) {
                    Text(stringResource(R.string.salah_set_place), style = MaterialTheme.typography.titleMedium, color = Palette.GreenText)
                } else {
                    Text(stringResource(Salah.NAMES[nextIndex ?: Salah.FAJR]), style = MaterialTheme.typography.titleLarge, color = Palette.GreenText)
                    Text(SalahAlarms.timeText(context, nextAt, zone), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                    Text(
                        localDigits(stringResource(R.string.home_prayer_in, countdown(Duration.between(now, nextAt))), arabic),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                    )
                }
            }
            ItqanCard(Modifier.weight(1f).fillMaxHeight().clickable(onClick = nav.wird), padding = 14.dp) {
                Text(stringResource(R.string.notif_wird_title), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                if (wird == null) {
                    Text(stringResource(R.string.home_wird_done), style = MaterialTheme.typography.titleMedium, color = Palette.GreenText)
                } else {
                    Text(passageTitle(quran, wird.passage), style = MaterialTheme.typography.titleLarge, color = Palette.GreenText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(passageRange(wird.passage), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                    Text(stringResource(R.string.home_wird_go), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
            }
        }

        // Everyday places, two rows of three.
        val tiles: List<Triple<String, ImageVector, () -> Unit>> = listOf(
            Triple(stringResource(R.string.mushaf), ItqanIcons.Quran, nav.mushaf),
            Triple(stringResource(R.string.tab_recite), ItqanIcons.Mic, nav.recite),
            Triple(stringResource(R.string.home_mutun), ItqanIcons.Article, nav.mutun),
            if (evening) Triple(stringResource(R.string.adhkar_evening), ItqanIcons.Moon, { nav.adhkar(Adhkar.EVENING) })
            else Triple(stringResource(R.string.adhkar_morning), ItqanIcons.Sun, { nav.adhkar(Adhkar.MORNING) }),
            Triple(stringResource(R.string.qibla), ItqanIcons.Compass, nav.qibla),
            Triple(stringResource(R.string.tasbih), ItqanIcons.Touch, nav.tasbih),
        )
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (label, icon, go) -> HubTile(label, icon, Modifier.weight(1f), go) }
            }
        }

        AyahOfTheDay(quran, epochDay)
        HadithOfTheDay(epochDay, nav)
        DuaOfTheDay(quran, epochDay)
        Spacer(Modifier.height(8.dp))
    }
}

/** A card of the day: its heading, the text, and its source under it. */
@Composable
private fun DailyCard(title: String, icon: ImageVector, onClick: (() -> Unit)?, content: @Composable () -> Unit) {
    ItqanCard(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = Palette.GoldText)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

private val DailyText get() = TextStyle(fontFamily = Mushaf, fontSize = 21.sp, lineHeight = 44.sp, color = Palette.Ink, textAlign = TextAlign.Start)

@Composable
private fun Source(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun AyahOfTheDay(quran: Quran, epochDay: Long) {
    val context = LocalContext.current
    val marks by produceState<Map<Long, Map<Int, String>>?>(null) { value = AyahText.load(context) }
    val ayah = remember(quran, epochDay) { Daily.ayah(quran, epochDay) }
    var share by remember { mutableStateOf(false) }
    DailyCard(stringResource(R.string.home_ayah), ItqanIcons.Quran, onClick = { share = true }) {
        Text(AyahText.text(ayah, marks ?: emptyMap()) + " " + AyahText.number(ayah.number), style = DailyText.copy(fontFamily = Hafs))
        Source(stringResource(R.string.home_ayah_ref, surahLabel(quran.surah(ayah.surah)), num(ayah.number)))
    }
    if (share) AyahShareDialog(quran, AyahRef(ayah.surah, ayah.number), onDismiss = { share = false })
}

@Composable
private fun HadithOfTheDay(epochDay: Long, nav: HomeNav) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { HadithData.refresh(context) } }
    val state by HadithData.state.collectAsState()
    if (state != HadithData.State.Ready) {
        DailyCard(stringResource(R.string.home_hadith), ItqanIcons.Quote, onClick = { nav.hadith(null) }) {
            Text(stringResource(R.string.home_hadith_get), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
        }
        return
    }
    val picked by produceState<Pair<Hadith, HadithBook>?>(null, epochDay) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val id = Daily.hadithId(context, epochDay) ?: return@runCatching null
                val h = HadithData.hadith(context, id) ?: return@runCatching null
                val b = HadithData.book(context, h.book) ?: return@runCatching null
                h to b
            }.getOrNull()
        }
    }
    val p = picked ?: return
    val (h, book) = p
    DailyCard(stringResource(R.string.home_hadith), ItqanIcons.Quote, onClick = { nav.hadith(h.id) }) {
        Text(h.text.trim(), style = DailyText, maxLines = 9, overflow = TextOverflow.Ellipsis)
        Source(stringResource(R.string.home_hadith_ref, if (isArabic()) book.nameAr else book.nameEn, localDigits(HadithText.citedNumber(h, book.key), isArabic())))
    }
}

@Composable
private fun DuaOfTheDay(quran: Quran, epochDay: Long) {
    val context = LocalContext.current
    when (val d = remember(epochDay) { Daily.dua(epochDay) }) {
        is Daily.Dua.Quran -> {
            val marks by produceState<Map<Long, Map<Int, String>>?>(null) { value = AyahText.load(context) }
            val ayah = quran.ayah(d.surah, d.ayah)
            var share by remember { mutableStateOf(false) }
            DailyCard(stringResource(R.string.home_dua), ItqanIcons.Star, onClick = { share = true }) {
                Text(AyahText.text(ayah, marks ?: emptyMap()) + " " + AyahText.number(ayah.number), style = DailyText.copy(fontFamily = Hafs))
                Source(stringResource(R.string.home_ayah_ref, surahLabel(quran.surah(ayah.surah)), num(ayah.number)))
            }
            if (share) AyahShareDialog(quran, AyahRef(ayah.surah, ayah.number), onDismiss = { share = false })
        }
        is Daily.Dua.Hisn -> {
            val found by produceState<Pair<String, String>?>(null, d) { value = withContext(Dispatchers.IO) { runCatching { Daily.hisn(context, d) }.getOrNull() } }
            val (text, ref) = found ?: return
            DailyCard(stringResource(R.string.home_dua), ItqanIcons.Star, onClick = null) {
                Text(text, style = DailyText)
                Source(stringResource(R.string.home_hisn_ref, ref))
            }
        }
    }
}
