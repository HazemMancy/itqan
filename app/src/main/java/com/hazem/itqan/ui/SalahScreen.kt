package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.adhkar.DhikrGroup
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.placeName
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant

/**
 * The prayer and adhkar tab: today's prayer times with the next one counting down, the qibla and tasbih, the adhkar of
 * the moment, and every chapter of Hisn al-Muslim.
 */
@Composable
fun SalahScreen(store: Store, onSettings: () -> Unit, onAdhkar: (String) -> Unit, onQibla: () -> Unit, onTasbih: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val s = data.settings.salah
    val arabic = isArabic()
    val day = rememberToday()
    var groups by remember { mutableStateOf<List<DhikrGroup>>(emptyList()) }
    LaunchedEffect(Unit) { groups = withContext(Dispatchers.IO) { Adhkar.groups(context) } }
    // A place set before 1.9.6 kept its name in one language only: look the city up once and keep both names.
    LaunchedEffect(s.lat, s.lon) {
        val la = s.lat ?: return@LaunchedEffect
        val lo = s.lon ?: return@LaunchedEffect
        if (s.placeAr.isNotBlank() || s.placeEn.isNotBlank()) return@LaunchedEffect
        val city = withContext(Dispatchers.Default) {
            val all = com.hazem.itqan.salah.Cities.all(context)
            all.firstOrNull { !s.fromGps && it.lat == la && it.lon == lo } ?: com.hazem.itqan.salah.Cities.nearest(all, la, lo)
        } ?: return@LaunchedEffect
        if (city.label(true) != s.place && city.label(false) != s.place) return@LaunchedEffect
        store.updateSettings { st ->
            if (st.salah.lat != la || st.salah.lon != lo) st
            else st.copy(salah = st.salah.copy(placeAr = city.label(true), placeEn = city.label(false)))
        }
        com.hazem.itqan.widget.SalahWidget.update(context)
    }

    // The clock, to the second, for the countdown.
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Instant.now()
            delay(1000 - (System.currentTimeMillis() % 1000) + 5)
        }
    }
    val lat = s.lat
    val lon = s.lon
    val zone = Salah.zone(s)
    val method = Salah.method(s)
    val localDay = now.atZone(zone).toLocalDate()
    val today = remember(s, localDay) {
        if (lat == null || lon == null) null else Salah.times(lat, lon, localDay, method, s.hanafi, s.adjust, SalahAlarms.isRamadan(localDay))
    }
    val tomorrowFajr = remember(s, localDay) {
        if (lat == null || lon == null) null else Salah.times(lat, lon, localDay.plusDays(1), method, s.hanafi, s.adjust, SalahAlarms.isRamadan(localDay.plusDays(1)))[Salah.FAJR]
    }
    // The next prayer (its index in the day's six times): today's first one still to come, else tomorrow's Fajr.
    val nextIndex = today?.let { t -> Salah.PRAYERS.firstOrNull { t[it].isAfter(now) } }
    val nextAt = if (nextIndex != null) today?.get(nextIndex) else tomorrowFajr

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.salah_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    localDigits(HijriDate.of(day).format(arabic), arabic),
                    style = MaterialTheme.typography.bodySmall, color = Palette.GoldText,
                )
            }
            IconButton(onClick = onSettings) { Icon(ItqanIcons.Settings, contentDescription = stringResource(R.string.salah_settings), tint = Palette.Ink) }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (today == null) {
                ItqanCard(padding = 16.dp) {
                    Text(stringResource(R.string.salah_no_place_title), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.salah_no_place_text), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                    Spacer(Modifier.height(12.dp))
                    PillButton(stringResource(R.string.salah_set_place), ItqanIcons.MyLocation, onSettings)
                }
            } else {
                ItqanCard(padding = 16.dp, background = Palette.Card) {
                    // The next prayer, counting down.
                    val nextName = stringResource(Salah.NAMES[nextIndex ?: Salah.FAJR])
                    Text(stringResource(R.string.salah_next), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(nextName, style = MaterialTheme.typography.headlineMedium, color = Palette.GreenText, modifier = Modifier.weight(1f))
                        if (nextAt != null) {
                            Text(
                                localDigits(countdown(Duration.between(now, nextAt)), arabic),
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, textDirection = androidx.compose.ui.text.style.TextDirection.Ltr),
                                color = Palette.Ink,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // The six times; the next prayer stands out.
                    for (i in 0..5) {
                        val next = (nextIndex ?: Salah.FAJR) == i
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(if (next) Palette.GreenTint else Color.Transparent, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(Salah.NAMES[i]),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (next) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (i == Salah.SUNRISE) Palette.Muted else Palette.Ink,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                SalahAlarms.timeText(context, today[i], zone),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (next) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (i == Salah.SUNRISE) Palette.Muted else Palette.Ink,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        listOf(s.placeName(isArabic()), stringResource(method.label)).filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                    )
                }
            }

            // Qibla and tasbih.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(stringResource(R.string.qibla), ItqanIcons.Compass, Modifier.weight(1f), onQibla)
                Tile(stringResource(R.string.tasbih), ItqanIcons.Touch, Modifier.weight(1f), onTasbih)
            }

            // The adhkar of the moment first, then the rest of the day's.
            val hour = now.atZone(java.time.ZoneId.systemDefault()).hour
            val pm = today != null && now.isAfter(today[Salah.ASR])
            val main = buildList {
                val morning = Triple(Adhkar.MORNING, R.string.adhkar_morning, ItqanIcons.Sun)
                val evening = Triple(Adhkar.EVENING, R.string.adhkar_evening, ItqanIcons.Moon)
                if (pm || (today == null && hour >= 15)) { add(evening); add(morning) } else { add(morning); add(evening) }
                add(Triple(Adhkar.AFTER_PRAYER, R.string.adhkar_after_prayer, ItqanIcons.Mosque))
                add(Triple(Adhkar.SLEEP, R.string.adhkar_sleep, ItqanIcons.Moon))
                add(Triple(Adhkar.WAKING, R.string.adhkar_waking, ItqanIcons.Sun))
            }
            Text(stringResource(R.string.adhkar_title), style = MaterialTheme.typography.titleMedium)
            main.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (id, label, icon) -> Tile(stringResource(label), icon, Modifier.weight(1f)) { onAdhkar(id) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            // Every chapter of the book, by subject.
            Text(stringResource(R.string.adhkar_all), style = MaterialTheme.typography.titleMedium)
            groups.forEach { g ->
                var open by rememberSaveable(g.id) { mutableStateOf(false) }
                ItqanCard(padding = 0.dp) {
                    Row(
                        Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (arabic) g.title else g.titleEn, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(num(g.chapters.size), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
                        Spacer(Modifier.width(6.dp))
                        Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
                    }
                    if (open) {
                        g.chapters.forEach { c ->
                            Row(
                                Modifier.fillMaxWidth().clickable { onAdhkar(c.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(c.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(num(c.items.size), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** "1:05:09" or "5:09" until the next prayer. */
fun countdown(d: Duration): String {
    val total = d.seconds.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(java.util.Locale.ROOT, h, m, sec) else "%d:%02d".format(java.util.Locale.ROOT, m, sec)
}

@Composable
private fun Tile(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .background(Palette.Card, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).background(Palette.GreenTint, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Palette.Ink)
    }
}

@Composable
fun PillButton(label: String, icon: ImageVector?, onClick: () -> Unit) {
    Row(
        Modifier.background(Palette.Green, RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}
