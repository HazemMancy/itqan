package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Mushaf
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Reading
import com.hazem.itqan.data.Store
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.delay

/** How long each page has been open, in seconds, since the app started: a page left and come back to goes on counting. */
private object PageTime {
    var day = 0L
    val spent = HashMap<Int, Int>()

    fun add(page: Int, today: Long): Int {
        if (day != today) {
            day = today
            spent.clear()
        }
        return (spent[page] ?: 0).plus(1).also { spent[page] = it }
    }
}

/**
 * Counts the [pages] on the screen toward the reading wird: a page counts once it has been open long enough to be read
 * ([Reading.seconds]), never by being turned past. On facing pages the right one counts first. Only with a reading goal.
 */
@Composable
internal fun ReadingTimer(quran: Quran, store: Store, pages: List<Int>, active: Boolean) {
    val data by store.data.collectAsStateWithLifecycle()
    val on = active && data.awrad.reading != null
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(pages, on, owner) {
        if (!on) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            for (p in pages) {
                val need = Reading.seconds(Mushaf.ayahsOn(quran, p).sumOf { it.words.size })
                while (p !in store.current.awrad.pages[Store.today()].orEmpty()) {
                    delay(1000)
                    val today = Store.today()
                    if (PageTime.add(p, today) >= need) store.updateAwrad { Reading.mark(it, listOf(p), today) }
                }
            }
        }
    }
}

/** The reading wird under the Mushaf page: how much of today's share is read, and a tick to set [pages] by hand. */
@Composable
internal fun WirdStrip(store: Store, pages: List<Int>, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val data by store.data.collectAsStateWithLifecycle()
    val goal = data.awrad.reading ?: return
    val today = rememberToday().toEpochDay()
    val t = Reading.today(goal, data.awrad.pages, today)
    if (t.finished && t.target == 0) return
    val now = data.awrad.pages[today].orEmpty()
    val read = pages.all { it in now }
    Row(modifier.fillMaxWidth().background(Palette.Card, RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
                stringResource(R.string.wird_reading_short) + ": " +
                    if (t.done) stringResource(R.string.wird_done_today) else pluralStringResource(R.plurals.pages_of, t.target, num(t.read), num(t.target)),
                style = MaterialTheme.typography.labelMedium, color = if (t.done) Palette.GreenText else Palette.Ink, maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            if (t.target in 2..24) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(t.target) { i -> Spacer(Modifier.weight(1f).height(5.dp).background(if (i < t.read) Palette.GreenText else Palette.Line, RoundedCornerShape(3.dp))) }
            } else Bar(if (t.target == 0) 1f else t.read.toFloat() / t.target)
        }
        TickCircle(read, stringResource(if (read) R.string.wird_unread_page else R.string.wird_read_page)) {
            changeAwrad(context, store) { Reading.mark(it, pages, today, on = !read) }
        }
    }
}
