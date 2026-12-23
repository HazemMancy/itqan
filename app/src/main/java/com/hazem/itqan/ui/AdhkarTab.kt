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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.Adhkar
import com.hazem.itqan.adhkar.DhikrGroup
import com.hazem.itqan.data.AyahText
import com.hazem.itqan.data.Daily
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.theme.Hafs
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * The Adhkar and Du'a tab: the tasbih, the adhkar of the moment (morning or evening first, by the time of Asr), the
 * du'as of the Quran and of the Sunnah ([Daily.DUAS], each with its source), then every chapter of Hisn al-Muslim.
 */
@Composable
fun AdhkarTab(quran: Quran, store: Store, onAdhkar: (String) -> Unit, onTasbih: () -> Unit, onStats: () -> Unit, onSettings: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val arabic = isArabic()
    var groups by remember { mutableStateOf<List<DhikrGroup>>(emptyList()) }
    LaunchedEffect(Unit) { groups = withContext(Dispatchers.IO) { Adhkar.groups(context) } }
    val marks by produceState<Map<Long, Map<Int, String>>?>(null) { value = AyahText.load(context) }
    val hisn by produceState<List<Pair<String, String>>>(emptyList()) {
        value = withContext(Dispatchers.IO) {
            Daily.DUAS.filterIsInstance<Daily.Dua.Hisn>().mapNotNull { runCatching { Daily.hisn(context, it) }.getOrNull() }
        }
    }

    val s = data.settings.salah
    val now = Instant.now()
    val zone = Salah.zone(s)
    val la = s.lat
    val lo = s.lon
    val asr = if (la == null || lo == null) null else {
        val d = now.atZone(zone).toLocalDate()
        Salah.times(la, lo, d, Salah.method(s), s.hanafi, s.adjust, SalahAlarms.isRamadan(d))[Salah.ASR]
    }
    val pm = asr?.let { now.isAfter(it) } ?: (now.atZone(zone).hour >= 15)

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.adhkar_tab_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            SettingsGear(onSettings)
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val main = buildList {
                val morning = Triple(Adhkar.MORNING, R.string.adhkar_morning, ItqanIcons.Sun)
                val evening = Triple(Adhkar.EVENING, R.string.adhkar_evening, ItqanIcons.Moon)
                if (pm) { add(evening); add(morning) } else { add(morning); add(evening) }
                add(Triple(Adhkar.AFTER_PRAYER, R.string.adhkar_after_prayer, ItqanIcons.Mosque))
                add(Triple(Adhkar.SLEEP, R.string.adhkar_sleep, ItqanIcons.Moon))
                add(Triple(Adhkar.WAKING, R.string.adhkar_waking, ItqanIcons.Sun))
            }
            SectionTitle(stringResource(R.string.adhkar_daily))
            main.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { (id, label, icon) -> Tile(stringResource(label), icon, Modifier.weight(1f)) { onAdhkar(id) } }
                    if (row.size == 1) Tile(stringResource(R.string.tasbih), ItqanIcons.Touch, Modifier.weight(1f), onTasbih)
                }
            }
            // The dhikr statistics, with today's count so far.
            val changes by com.hazem.itqan.adhkar.DhikrLog.changes.collectAsState()
            val todayCount by produceState(0L, changes) {
                val d = java.time.LocalDate.now()
                value = com.hazem.itqan.adhkar.DhikrLog.snapshot(context).counts.filter { it.day == d }.sumOf { it.n.toLong() }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Palette.Card, RoundedCornerShape(18.dp))
                    .clickable(onClick = onStats)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(34.dp).background(Palette.GreenTint, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                    Icon(ItqanIcons.Chart, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.dhikr_stats), style = MaterialTheme.typography.labelLarge, color = Palette.Ink)
                    Text(stringResource(R.string.tasbih_today, num(todayCount)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
            }

            // The du'as of the Quran: each ayah as the Mushaf writes it, with its surah and number.
            Fold(stringResource(R.string.adhkar_quran_duas), Daily.DUAS.count { it is Daily.Dua.Quran }) {
                val ayahs = Daily.DUAS.filterIsInstance<Daily.Dua.Quran>().sortedWith(compareBy({ it.surah }, { it.ayah }))
                ayahs.forEachIndexed { i, d ->
                    if (i > 0) HorizontalDivider(color = Palette.Line)
                    val ayah = quran.ayah(d.surah, d.ayah)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(AyahText.text(ayah, marks ?: emptyMap()) + " " + AyahText.number(ayah.number), style = DuaText.copy(fontFamily = Hafs))
                        Text(
                            stringResource(R.string.home_ayah_ref, surahLabel(quran.surah(d.surah)), num(d.ayah)),
                            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                        )
                    }
                }
            }

            // The du'as of the Sunnah from Hisn al-Muslim, with the book's own reference to al-Bukhari or Muslim.
            Fold(stringResource(R.string.adhkar_sunnah_duas), hisn.size) {
                hisn.forEachIndexed { i, (text, ref) ->
                    if (i > 0) HorizontalDivider(color = Palette.Line)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(text, style = DuaText)
                        Text(stringResource(R.string.home_hisn_ref, ref), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                }
            }

            // Every chapter of the book, by subject.
            SectionTitle(stringResource(R.string.adhkar_all))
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

private val DuaText get() = TextStyle(fontFamily = Mushaf, fontSize = 20.sp, lineHeight = 40.sp, color = Palette.Ink)

/** A card that opens to show its list. */
@Composable
private fun Fold(title: String, count: Int, content: @Composable () -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(false) }
    ItqanCard(padding = 0.dp) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(num(count), style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
            Spacer(Modifier.width(6.dp))
            Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
        }
        if (open) content()
    }
}
