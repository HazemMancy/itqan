package com.hazem.itqan.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.hazem.itqan.R
import com.hazem.itqan.data.AppData
import com.hazem.itqan.data.Awrad
import com.hazem.itqan.data.AwradData
import com.hazem.itqan.data.PortionState
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Reading
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.WirdKind
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.theme.Palette
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

/** Changes the awrad and sets the next reminder again, off the main thread. */
internal fun changeAwrad(context: Context, store: Store, transform: (AwradData) -> AwradData) {
    store.updateAwrad(transform)
    val app = context.applicationContext
    Thread { runCatching { SalahAlarms.schedule(app) } }.start()
}

/** Runs the block given once Itqan may send notifications, asking first where Android wants that (Android 13 and up). */
@Composable
internal fun rememberWithNotifications(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) pending?.invoke()
        pending = null
    }
    return { block ->
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pending = block
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else block()
    }
}

// With nothing done yet the count is in words ("13 pages today"): an Arabic zero looks like the dot between two parts.

@Composable
internal fun pagesOf(read: Int, all: Int): String =
    if (read == 0) pluralStringResource(R.plurals.pages_today, all, num(all)) else pluralStringResource(R.plurals.pages_of, all, num(read), num(all))

@Composable
internal fun portionsOf(done: Int, all: Int): String =
    if (done == 0) pluralStringResource(R.plurals.portions_today, all, num(all)) else pluralStringResource(R.plurals.portions_of, all, num(done), num(all))

/** A wird as the screens show it. */
internal class WirdView(val kind: WirdKind, val title: String, val short: String, val icon: ImageVector, val progress: Float, val text: String, val done: Boolean, val set: Boolean)

@Composable
internal fun wirdView(kind: WirdKind, quran: Quran, data: AppData, today: Long, hifz: PortionState?): WirdView {
    val done = Awrad.wirdDone(kind, data, today)
    return when (kind) {
        WirdKind.READING -> {
            val g = data.awrad.reading
            val t = g?.let { Reading.today(it, data.awrad.pages, today) }
            WirdView(
                kind, stringResource(R.string.wird_reading), stringResource(R.string.wird_reading_short), ItqanIcons.Book,
                if (t == null) 0f else if (t.target == 0) 1f else t.read.toFloat() / t.target,
                when {
                    t == null -> stringResource(R.string.wird_set_goal)
                    t.finished -> stringResource(R.string.khatma_done_short)
                    else -> pagesOf(t.read, t.target)
                },
                done, g != null,
            )
        }
        WirdKind.REVISION -> {
            val r = Awrad.revisionToday(data, today)
            WirdView(
                kind, stringResource(R.string.wird_revision), stringResource(R.string.wird_revision_short), ItqanIcons.Review,
                if (r == null) 0f else if (r.second == 0) 1f else r.first.toFloat() / r.second,
                when {
                    data.awrad.revision == null -> stringResource(R.string.wird_set_goal)
                    r == null || r.second == 0 -> stringResource(R.string.revision_none_today)
                    else -> portionsOf(r.first, r.second)
                },
                done, data.awrad.revision != null,
            )
        }
        WirdKind.HIFZ -> WirdView(
            kind, stringResource(R.string.wird_hifz), stringResource(R.string.wird_hifz_short), ItqanIcons.Mic,
            if (done || hifz == null) 1f else hifz.solid.size.toFloat() / hifz.passage.size,
            if (done || hifz == null) stringResource(R.string.wird_done_today) else passageTitle(quran, hifz.passage) + " " + num(hifz.passage.fromAyah) + "–" + num(hifz.passage.toAyah),
            done, true,
        )
    }
}

/** A ring that fills with the wird's progress, its icon inside (a tick once done). */
@Composable
internal fun WirdRing(progress: Float, icon: ImageVector, done: Boolean, size: Dp = 64.dp) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val track = Palette.Line
    val color = Palette.GreenText
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.minDimension * 0.086f
            val box = Size(this.size.width - w, this.size.height - w)
            val at = Offset(w / 2, w / 2)
            drawArc(track, 0f, 360f, false, at, box, style = Stroke(w))
            val sweep = 360f * progress.coerceIn(0f, 1f)
            if (sweep > 0f) drawArc(color, -90f, if (rtl) -sweep else sweep, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Icon(if (done) ItqanIcons.Check else icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.4f))
    }
}

/** The last seven days of a wird: a tick where it was done, an open ring for today, a quiet dashed one for the others. */
@Composable
internal fun WeekDots(kind: WirdKind, data: AppData, today: Long) {
    val locale = LocalConfiguration.current.locales[0]
    val days = data.awrad.done[Awrad.taskOf(kind)].orEmpty()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (d in today - 6..today) {
            val done = d in days || (d == today && Awrad.wirdDone(kind, data, today))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val ring = if (d == today) Palette.GreenText else Palette.Muted
                Box(Modifier.size(24.dp).background(if (done) Palette.GreenTint else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                    if (done) Icon(ItqanIcons.Check, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(15.dp))
                    else Canvas(Modifier.fillMaxSize()) {
                        val w = (if (d == today) 2.dp else 1.dp).toPx()
                        drawCircle(ring, this.size.minDimension / 2 - w, style = Stroke(w, pathEffect = if (d == today) null else PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
                    }
                }
                Text(LocalDate.ofEpochDay(d).dayOfWeek.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelSmall, color = Palette.Muted)
            }
        }
    }
}

/** The bar at the top of the awrad and to-do pages. */
@Composable
internal fun PageBar(title: String, sub: String? = null, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
        actions()
    }
}

@Composable
internal fun PickChip(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) Palette.Green else Palette.Card)
            .border(1.dp, if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink, maxLines = 1) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PickSection(title: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) Text(title, style = MaterialTheme.typography.labelMedium, color = Palette.Muted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { content() }
    }
}

/** The week from Saturday, each day on or off; the last one on can't be turned off. */
@Composable
internal fun DayPicks(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (d in listOf(6, 7, 1, 2, 3, 4, 5)) {
            val on = d in days
            val day = java.time.DayOfWeek.of(d)
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) Palette.GreenTint else Color.Transparent)
                    .clickable(onClickLabel = day.getDisplayName(TextStyle.FULL, locale)) { if (!on) onChange(days + d) else if (days.size > 1) onChange(days - d) }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) { Text(day.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelMedium, color = if (on) Palette.GreenText else Palette.Muted) }
        }
    }
}

@Composable
internal fun clockText(hour: Int, minute: Int): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return localDigits(LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", locale)), isArabic())
}

@Composable
internal fun MainButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier, colors = ButtonDefaults.buttonColors(containerColor = Palette.Green, contentColor = Color.White)) {
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
internal fun SideButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier) { Text(label, style = MaterialTheme.typography.labelLarge, color = Palette.GreenText, maxLines = 1) }
}

@Composable
internal fun Bar(progress: Float) {
    LinearProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp),
        color = Palette.GreenText, trackColor = Palette.Line, strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
    )
}

/** A tick circle: filled once [on]. */
@Composable
internal fun TickCircle(on: Boolean, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(24.dp).then(if (on) Modifier.background(Palette.Green, CircleShape) else Modifier.border(2.dp, Palette.Muted, CircleShape)),
            contentAlignment = Alignment.Center,
        ) { if (on) Icon(ItqanIcons.Check, contentDescription = label, tint = Color.White, modifier = Modifier.size(16.dp)) }
    }
}

/** Home's card of the three awrad, each a ring that opens its wird. */
@Composable
internal fun HomeAwradCard(quran: Quran, data: AppData, today: Long, hifz: PortionState?, onAll: () -> Unit, onWird: (WirdKind) -> Unit) {
    ItqanCard(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onAll).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.awrad_today), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.awrad_mine), style = MaterialTheme.typography.labelMedium, color = Palette.GreenText)
        }
        Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
            for (k in WirdKind.entries) {
                val v = wirdView(k, quran, data, today, hifz)
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { onWird(k) }.padding(vertical = 4.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    WirdRing(v.progress, v.icon, v.done)
                    Spacer(Modifier.height(6.dp))
                    Text(v.short, style = MaterialTheme.typography.titleSmall)
                    Text(
                        v.text, style = MaterialTheme.typography.labelSmall, color = if (v.done || !v.set) Palette.GreenText else Palette.Muted,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** A row that opens something: an icon, a title and what it is about. */
@Composable
internal fun LinkCard(icon: ImageVector, title: String, sub: String?, background: Color = Palette.Card, onClick: () -> Unit) {
    ItqanCard(Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick), background = background, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
        }
    }
}
