package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.adhkar.DhikrLog
import com.hazem.itqan.adhkar.DhikrStats
import com.hazem.itqan.adhkar.DhikrStats.Period
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateStyle
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * The dhikr statistics: for a day, a week, a month or a year (and the ones before), how many adhkar were said in all,
 * a chart of each day (or each month of a year), and the adhkar said most. Everything comes from the counts kept on the
 * phone ([DhikrLog]); nothing leaves it.
 */
@Composable
fun DhikrStatsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    val locale = if (arabic) Locale("ar") else Locale.ENGLISH
    val changes by DhikrLog.changes.collectAsState()
    var snap by remember { mutableStateOf<DhikrStats.Snapshot?>(null) }
    LaunchedEffect(changes) { snap = DhikrLog.snapshot(context) }
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    var back by rememberSaveable { mutableIntStateOf(0) }
    var picked by rememberSaveable { mutableIntStateOf(-1) }
    val today = LocalDate.now()
    val weekStart = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val range = DhikrStats.range(period, today, back, weekStart)
    val s = snap
    val summary = s?.let { DhikrStats.summarize(it.counts, period, range) }
    val first = s?.counts?.minOfOrNull { it.day }
    val canOlder = first != null && first < range.start

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.dhikr_stats), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        }
        // Day, week, month or year.
        Row(Modifier.padding(horizontal = 20.dp).background(Palette.Line, RoundedCornerShape(50)).padding(3.dp)) {
            listOf(Period.DAY to R.string.stats_day, Period.WEEK to R.string.stats_week, Period.MONTH to R.string.stats_month, Period.YEAR to R.string.stats_year).forEach { (p, label) ->
                val on = period == p
                Box(
                    Modifier
                        .weight(1f)
                        .background(if (on) Palette.Green else Color.Transparent, RoundedCornerShape(50))
                        .clickable { if (!on) { period = p; back = 0; picked = -1 } }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink) }
            }
        }
        // Which one: this one, or one before it.
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { back += 1; picked = -1 }, enabled = canOlder) {
                Icon(ItqanIcons.ChevronStart, contentDescription = stringResource(R.string.stats_older), tint = if (canOlder) Palette.Ink else Palette.Line)
            }
            Text(
                periodTitle(period, range, back, locale, arabic),
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { back -= 1; picked = -1 }, enabled = back > 0) {
                Icon(ItqanIcons.ChevronEnd, contentDescription = stringResource(R.string.stats_newer), tint = if (back > 0) Palette.Ink else Palette.Line)
            }
        }
        if (summary == null || s == null) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ItqanCard(padding = 16.dp) {
                Row {
                    Figure(stringResource(R.string.stats_total), num(summary.total), Modifier.weight(1f))
                    if (period != Period.DAY) Figure(stringResource(R.string.stats_days), num(summary.days), Modifier.weight(1f))
                    Figure(stringResource(R.string.stats_kinds), num(summary.top.size), Modifier.weight(1f))
                }
            }
            if (summary.total == 0L) {
                ItqanCard(padding = 20.dp) {
                    Text(stringResource(R.string.stats_empty), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                return@Column
            }
            if (summary.bars.isNotEmpty()) {
                ItqanCard(padding = 16.dp) {
                    val p = picked.takeIf { it in summary.bars.indices }
                    Text(
                        if (p == null) stringResource(R.string.stats_tap_bar)
                        else stringResource(R.string.stats_bar_value, barTitle(period, range, p, locale, arabic), num(summary.bars[p])),
                        style = MaterialTheme.typography.labelMedium, color = if (p == null) Palette.Muted else Palette.Ink,
                    )
                    Spacer(Modifier.height(10.dp))
                    Bars(summary.bars, p, today = todayIndex(period, range, today)) { picked = if (picked == it) -1 else it }
                    Row(Modifier.fillMaxWidth()) {
                        summary.bars.indices.forEach { i ->
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                barLabel(period, range, i, locale, arabic)?.let {
                                    Text(it, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = Palette.Muted, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }
            }
            // The adhkar said most, with a bar each against the first.
            ItqanCard(padding = 0.dp) {
                Text(stringResource(R.string.stats_most), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp))
                val most = summary.top.take(10)
                val max = most.firstOrNull()?.second ?: 1L
                most.forEachIndexed { i, (k, n) ->
                    if (i > 0) HorizontalDivider(color = Palette.Line)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                DhikrLog.label(s, k),
                                style = TextStyle(fontFamily = Mushaf, fontSize = 18.sp, lineHeight = 32.sp, color = Palette.Ink),
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(num(n), style = MaterialTheme.typography.titleSmall, color = Palette.GreenText)
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(6.dp).background(Palette.Line, RoundedCornerShape(50))) {
                            Box(Modifier.fillMaxWidth((n.toFloat() / max).coerceIn(0.02f, 1f)).fillMaxHeight().background(Palette.Green, RoundedCornerShape(50)))
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Text(stringResource(R.string.stats_kept), style = MaterialTheme.typography.labelSmall, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = Palette.GreenText)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.Muted, textAlign = TextAlign.Center)
    }
}

/** The chart: one bar a day (or a month), from the start of the reading direction; a tap shows its number. */
@Composable
private fun Bars(bars: List<Long>, picked: Int?, today: Int?, onTap: (Int) -> Unit) {
    val max = bars.maxOrNull()?.takeIf { it > 0 } ?: 1L
    Row(Modifier.fillMaxWidth().height(140.dp), verticalAlignment = Alignment.Bottom) {
        bars.forEachIndexed { i, n ->
            Box(
                Modifier.weight(1f).fillMaxHeight().clickable { onTap(i) },
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (n > 0) Box(
                    Modifier
                        .fillMaxWidth(if (bars.size > 12) 0.7f else 0.55f)
                        .fillMaxHeight((n.toFloat() / max).coerceIn(0.03f, 1f))
                        .background(
                            if (picked == null || picked == i) Palette.Green else Palette.Green.copy(alpha = 0.35f),
                            RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                        ),
                )
                if (today == i) Box(Modifier.fillMaxWidth(0.3f).height(2.dp).background(Palette.Gold))
            }
        }
    }
    HorizontalDivider(color = Palette.Line)
    Spacer(Modifier.height(4.dp))
}

private fun todayIndex(period: Period, range: ClosedRange<LocalDate>, today: LocalDate): Int? = when {
    today !in range -> null
    period == Period.YEAR -> today.monthValue - 1
    period == Period.DAY -> null
    else -> (today.toEpochDay() - range.start.toEpochDay()).toInt()
}

private fun fmt(pattern: String, locale: Locale, arabic: Boolean, d: LocalDate) =
    localDigits(DateTimeFormatter.ofPattern(pattern, locale).format(d), arabic)

/** The period shown, in words: today, a date, the days of a week, a month or a year. */
@Composable
private fun periodTitle(period: Period, range: ClosedRange<LocalDate>, back: Int, locale: Locale, arabic: Boolean): String {
    val a = range.start
    val b = range.endInclusive
    return when (period) {
        Period.DAY -> if (back == 0) stringResource(R.string.stats_today) else fmt("EEEE d MMMM yyyy", locale, arabic, a)
        Period.WEEK -> if (a.month == b.month) "${fmt("d", locale, arabic, a)} – ${fmt("d MMMM yyyy", locale, arabic, b)}"
            else "${fmt("d MMMM", locale, arabic, a)} – ${fmt("d MMMM yyyy", locale, arabic, b)}"
        Period.MONTH -> fmt("MMMM yyyy", locale, arabic, a)
        Period.YEAR -> fmt("yyyy", locale, arabic, a)
    }
}

/** A bar's day or month, in full, for the line above the chart. */
private fun barTitle(period: Period, range: ClosedRange<LocalDate>, i: Int, locale: Locale, arabic: Boolean): String =
    if (period == Period.YEAR) fmt("MMMM yyyy", locale, arabic, range.start.withMonth(i + 1))
    else fmt("EEEE d MMMM", locale, arabic, range.start.plusDays(i.toLong()))

/** The short name under a bar: the day of the week, every fifth day of a month, or the month's number. */
private fun barLabel(period: Period, range: ClosedRange<LocalDate>, i: Int, locale: Locale, arabic: Boolean): String? = when (period) {
    Period.WEEK -> range.start.plusDays(i.toLong()).dayOfWeek.getDisplayName(if (arabic) DateStyle.SHORT else DateStyle.NARROW, locale)
        .removePrefix("ال")
    Period.MONTH -> (i + 1).takeIf { it == 1 || it % 5 == 0 }?.let { localDigits(it.toString(), arabic) }
    Period.YEAR -> localDigits((i + 1).toString(), arabic)
    Period.DAY -> null
}
