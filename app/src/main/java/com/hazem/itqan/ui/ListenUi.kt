package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.AyahSpeed
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Settings
import com.hazem.itqan.data.Store
import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.listen.SurahAudio
import com.hazem.itqan.listen.SurahReciter
import com.hazem.itqan.listen.Reciter
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.ui.theme.Palette

/** The ayah playing now, or null. */
@Composable
fun playingAyah(): AyahRef? {
    val st by AyahPlayer.state.collectAsStateWithLifecycle()
    return (st as? AyahPlayer.State.Playing)?.takeIf { !it.whole }?.ayah
}

@Composable
fun reciterName(r: Reciter): String = if (isArabic()) r.nameAr else r.nameEn

/** A whole-surah recitation's name with its riwaya and kind: "عبد الرشيد صوفي (السوسي عن أبي عمرو، مرتل)". */
@Composable
fun surahReciterName(r: SurahReciter): String =
    if (isArabic()) "${r.nameAr} (${r.riwayaAr}، ${r.kindAr})" else "${r.nameEn} (${r.riwayaEn}, ${r.kindEn})"

/** The recitation listening uses: the whole-surah one when chosen, otherwise the ayah-by-ayah reciter. */
fun chosenReciter(s: Settings): String = if (s.listenWhole && SurahAudio.isWhole(s.surahReciter)) s.surahReciter else s.reciter

/** The settings with [id] chosen for listening, whole-surah or ayah by ayah. */
fun withReciter(s: Settings, id: String): Settings =
    if (SurahAudio.isWhole(id)) s.copy(surahReciter = id, listenWhole = true) else s.copy(reciter = id, listenWhole = false)

/** The name of any recitation, whole-surah ones marked as such. */
@Composable
fun anyReciterName(id: String): String = SurahAudio.reciter(id)?.let { surahReciterName(it) + " · " + stringResource(R.string.listen_whole_tag) }
    ?: reciterName(AyahPlayer.reciter(id))

@Composable
fun chosenReciterName(s: Settings): String = anyReciterName(chosenReciter(s))

/**
 * Plays [ayahs] with the recitation and repeats from the settings. A whole-surah recitation plays each of their surahs
 * whole, from its start.
 */
fun playAyahs(context: android.content.Context, quran: Quran, store: Store, ayahs: List<AyahRef>) {
    val s = store.current.settings
    AyahPlayer.setSpeed(s.listenSpeed)
    val id = chosenReciter(s)
    if (SurahAudio.isWhole(id)) AyahPlayer.playSurahs(context, id, ayahs.map { it.surah }.distinct(), s.rangeRepeat)
    else AyahPlayer.play(context, quran, AyahPlayer.Plan(ayahs, s.reciter, s.ayahRepeat, s.rangeRepeat))
}

/** Listen and repeat: choose the reciter, the range and the repeats, then play. */
@Composable
fun ListenDialog(quran: Quran, store: Store, passage: Passage, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val s = store.current.settings
    var reciter by remember { mutableStateOf(chosenReciter(s)) }
    var ayahRepeat by remember { mutableIntStateOf(s.ayahRepeat) }
    var rangeRepeat by remember { mutableIntStateOf(s.rangeRepeat) }
    var speed by remember { mutableIntStateOf(s.listenSpeed) }
    var from by remember { mutableIntStateOf(passage.fromAyah) }
    var to by remember { mutableIntStateOf(passage.toAyah) }
    var pickReciter by remember { mutableStateOf(false) }
    val max = quran.surah(passage.surah).ayahCount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.listen)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Label(stringResource(R.string.listen_reciter))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Palette.Card, RoundedCornerShape(12.dp))
                        .border(1.dp, Palette.Line, RoundedCornerShape(12.dp))
                        .clickable { pickReciter = true }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(anyReciterName(reciter), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.Muted, modifier = Modifier.size(20.dp))
                }
                val whole = SurahAudio.isWhole(reciter)
                if (whole) Text(
                    stringResource(R.string.listen_whole_note, surahLabel(quran.surah(passage.surah))),
                    style = MaterialTheme.typography.bodySmall, color = Palette.GoldText,
                )
                if (!whole) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Label(stringResource(R.string.listen_from))
                        Stepper(from, onMinus = { if (from > 1) from-- }, onPlus = { if (from < max) { from++; if (to < from) to = from } })
                    }
                    Column(Modifier.weight(1f)) {
                        Label(stringResource(R.string.listen_to))
                        Stepper(to, onMinus = { if (to > 1) { to--; if (from > to) from = to } }, onPlus = { if (to < max) to++ })
                    }
                }
                if (!whole) {
                    Label(stringResource(R.string.listen_ayah_repeat))
                    Choices(listOf(1, 3, 5, 10), ayahRepeat) { ayahRepeat = it }
                }
                Label(stringResource(if (whole) R.string.listen_surah_repeat else R.string.listen_range_repeat))
                Choices(listOf(1, 2, 3, 5), rangeRepeat) { rangeRepeat = it }
                Label(stringResource(R.string.listen_speed))
                SpeedStepper(speed) { speed = it }
                if (!whole) Text(stringResource(R.string.listen_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                store.updateSettings { withReciter(it, reciter).copy(ayahRepeat = ayahRepeat, rangeRepeat = rangeRepeat, listenSpeed = speed) }
                AyahPlayer.setSpeed(speed)
                if (SurahAudio.isWhole(reciter)) AyahPlayer.playSurahs(context, reciter, listOf(passage.surah), rangeRepeat)
                else AyahPlayer.play(context, quran, AyahPlayer.Plan((from..to).map { AyahRef(passage.surah, it) }, reciter, ayahRepeat, rangeRepeat))
                onDismiss()
            }) { Text(stringResource(R.string.listen_play), color = Palette.GreenText) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
    if (pickReciter) {
        ReciterPicker(reciter, onDismiss = { pickReciter = false }) {
            reciter = it
            pickReciter = false
        }
    }
}

@Composable
fun ReciterPicker(current: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.listen_reciter)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                item { Label(stringResource(R.string.listen_per_ayah_section)) }
                items(AyahPlayer.RECITERS) { r ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(r.id) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = r.id == current, onClick = { onPick(r.id) }, colors = RadioButtonDefaults.colors(selectedColor = Palette.Green))
                        Text(reciterName(r), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                item {
                    Spacer(Modifier.size(8.dp))
                    Label(stringResource(R.string.listen_whole_section))
                    Text(stringResource(R.string.listen_whole_section_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                items(SurahAudio.RECITERS) { r ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(r.id) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = r.id == current, onClick = { onPick(r.id) }, colors = RadioButtonDefaults.colors(selectedColor = Palette.Green))
                        Column {
                            Text(if (isArabic()) r.nameAr else r.nameEn, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (isArabic()) "${r.riwayaAr} · ${r.kindAr} · " + stringResource(R.string.listen_whole_tag)
                                else "${r.riwayaEn} · ${r.kindEn} · " + stringResource(R.string.listen_whole_tag),
                                style = MaterialTheme.typography.bodySmall, color = Palette.GoldText,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Muted) } },
    )
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = Palette.Muted)

@Composable
private fun Stepper(value: Int, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Palette.Card, RoundedCornerShape(12.dp)).border(1.dp, Palette.Line, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onMinus) { Text("−", style = MaterialTheme.typography.titleLarge, color = Palette.GreenText) }
        Text(num(value), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = onPlus) { Text("+", style = MaterialTheme.typography.titleLarge, color = Palette.GreenText) }
    }
}

/** The speed, ×0.7 to ×1.5, a tenth at a time. */
@Composable
private fun SpeedStepper(value: Int, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Palette.Card, RoundedCornerShape(12.dp)).border(1.dp, Palette.Line, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = { onChange(value - 1) }, enabled = value > AyahSpeed.MIN) { Text("−", style = MaterialTheme.typography.titleLarge, color = Palette.GreenText) }
        Text(speedLabel(value), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        TextButton(onClick = { onChange(value + 1) }, enabled = value < AyahSpeed.MAX) { Text("+", style = MaterialTheme.typography.titleLarge, color = Palette.GreenText) }
    }
}

/** "×1.0", in Arabic digits in Arabic. */
@Composable
fun speedLabel(tenths: Int): String = "×" + localDigits(AyahSpeed.label(tenths), isArabic()).let { if (isArabic()) it.replace('.', '٫') else it }

@Composable
private fun Choices(values: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        values.forEach { v ->
            val on = v == selected
            Box(
                Modifier
                    .background(if (on) Palette.Green else Palette.Card, RoundedCornerShape(50))
                    .border(1.dp, if (on) Palette.Green else Palette.Line, RoundedCornerShape(50))
                    .clickable { onPick(v) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text("×" + num(v), style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Palette.Ink)
            }
        }
    }
}

/** While a recitation plays: which ayah and repeat, and a Stop button. Shows playback errors too. */
@Composable
fun ListenBar(quran: Quran, store: Store, showSurah: Boolean, modifier: Modifier = Modifier) {
    val st by AyahPlayer.state.collectAsStateWithLifecycle()
    val speed by AyahPlayer.speed.collectAsStateWithLifecycle()
    var pickSpeed by remember { mutableStateOf(false) }
    when (val s = st) {
        is AyahPlayer.State.Playing -> Row(
            modifier
                .fillMaxWidth()
                .background(Palette.GreenTint, RoundedCornerShape(14.dp))
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (s.loading) CircularProgressIndicator(Modifier.size(18.dp), color = Palette.GreenText, strokeWidth = 2.dp)
            else Icon(ItqanIcons.Headphones, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (s.whole) {
                        val name = surahLabel(quran.surah(s.ayah.surah))
                        if (s.loading && s.percent != null) stringResource(R.string.listen_whole_loading, name, num(s.percent))
                        else if (s.loading) stringResource(R.string.listen_loading)
                        else stringResource(R.string.listen_whole_now, name)
                    }
                    else if (s.loading) stringResource(R.string.listen_loading)
                    else if (showSurah) stringResource(R.string.listen_now_surah, surahLabel(quran.surah(s.ayah.surah)), num(s.ayah.ayah), num(s.rep), num(s.reps))
                    else stringResource(R.string.listen_now, num(s.ayah.ayah), num(s.rep), num(s.reps)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.GreenText,
                )
                if (s.rounds > 1) Text(stringResource(R.string.listen_round, num(s.round), num(s.rounds)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            Box {
                TextButton(onClick = { pickSpeed = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    Text(speedLabel(speed), style = MaterialTheme.typography.labelLarge, color = Palette.GreenText)
                }
                androidx.compose.material3.DropdownMenu(expanded = pickSpeed, onDismissRequest = { pickSpeed = false }) {
                    AyahSpeed.ALL.forEach { v ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(speedLabel(v), color = if (v == speed) Palette.GreenText else Palette.Ink) },
                            onClick = {
                                pickSpeed = false
                                AyahPlayer.setSpeed(v)
                                store.updateSettings { it.copy(listenSpeed = v) }
                            },
                        )
                    }
                }
            }
            IconButton(onClick = { AyahPlayer.stop() }, modifier = Modifier.background(Palette.Card, CircleShape)) {
                Icon(ItqanIcons.Stop, contentDescription = stringResource(R.string.listen_stop), tint = Palette.GreenText)
            }
        }
        is AyahPlayer.State.Failed -> Row(
            modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.listen_error), style = MaterialTheme.typography.bodySmall, color = Palette.GoldText, modifier = Modifier.weight(1f))
            IconButton(onClick = { AyahPlayer.clearError() }) { Icon(ItqanIcons.Close, contentDescription = stringResource(R.string.cancel), tint = Palette.GoldText) }
        }
        AyahPlayer.State.Idle -> {}
    }
}
