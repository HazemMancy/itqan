package com.hazem.itqan.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.data.Ayah
import com.hazem.itqan.data.Passage
import com.hazem.itqan.data.Plan
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import com.hazem.itqan.recite.EngineState
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.recite.ReciteUi
import com.hazem.itqan.recite.ReciteViewModel
import com.hazem.itqan.recite.WordPos
import com.hazem.itqan.ui.theme.Palette
import com.hazem.itqan.ui.theme.QuranStyle

@Composable
fun ReciteScreen(
    quran: Quran,
    store: Store,
    vm: ReciteViewModel,
    passage: Passage,
    hideMode: Boolean,
    onHideMode: (Boolean) -> Unit,
    onPassage: (Passage) -> Unit,
) {
    val context = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val engine by ReciteEngine.state.collectAsStateWithLifecycle()
    val data by store.data.collectAsStateWithLifecycle()
    val fontScale = data.settings.fontScale
    var pickSurah by remember { mutableStateOf(false) }
    var micDenied by remember { mutableStateOf(false) }

    LaunchedEffect(passage) { vm.setPassage(passage) }
    LaunchedEffect(Unit) {
        if (ReciteEngine.isDownloaded(context)) ReciteEngine.load(context, store.current.settings.telemetry)
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.start() else micDenied = true
    }
    fun startListening() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.start()
        else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    val ayahs = quran.ayahs(passage)
    val surah = quran.surah(passage.surah)
    val portions = remember(passage.surah) { Plan.split(passage.surah, quran.ayahsOf(passage.surah).map { it.words.size }) }

    Column(Modifier.fillMaxSize()) {
        // Header: title, surah picker, show/hide switch.
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (hideMode) R.string.hide_title else R.string.recite_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                ModeSwitch(hideMode, enabled = !ui.listening, onChange = onHideMode)
            }
            Row(
                Modifier
                    .background(Palette.Card, RoundedCornerShape(14.dp))
                    .border(1.dp, Palette.Line, RoundedCornerShape(14.dp))
                    .clickable(enabled = !ui.listening) { pickSurah = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.surah_name, surahLabel(surah)), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.size(6.dp))
                Icon(ItqanIcons.Expand, contentDescription = stringResource(R.string.choose_surah), tint = Palette.Muted, modifier = Modifier.size(20.dp))
            }
            if (portions.size > 1) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(portions) { p ->
                        val selected = p == passage
                        Box(
                            Modifier
                                .background(if (selected) Palette.Green else Palette.Card, RoundedCornerShape(50))
                                .border(1.dp, if (selected) Palette.Green else Palette.Line, RoundedCornerShape(50))
                                .clickable(enabled = !ui.listening) { onPassage(p) }
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        ) {
                            Text(
                                "${num(p.fromAyah)}–${num(p.toAyah)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) Color.White else Palette.Ink,
                            )
                        }
                    }
                }
            }
        }

        // The Mushaf text.
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(Palette.Card, RoundedCornerShape(22.dp))
                .border(1.dp, Palette.Line, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
        ) {
            Text(
                stringResource(R.string.surah_name, surah.nameAr),
                style = QuranStyle.copy(fontSize = 22.sp, color = Palette.GoldText, textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth(),
            )
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Palette.Line)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                if (hideMode) HiddenText(ayahs, ui, vm.reachedAyahs(ui), fontScale)
                else MushafText(ayahs, ui, fontScale)
            }
        }

        // Status and controls.
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (val e = engine) {
                EngineState.Ready -> ReadyControls(ui, vm, hideMode, ayahs.size, onStart = ::startListening)
                EngineState.Idle -> EngineIntro(onDownload = { ReciteEngine.load(context, store.current.settings.telemetry) })
                is EngineState.Loading -> EngineLoading(e.fraction)
                is EngineState.Failed -> {
                    Text(stringResource(R.string.engine_error), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center)
                    Button(onClick = { ReciteEngine.load(context, store.current.settings.telemetry) }, colors = ButtonDefaults.buttonColors(containerColor = Palette.Green)) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
        }
    }

    if (pickSurah) {
        SurahPicker(quran, onDismiss = { pickSurah = false }) { s ->
            pickSurah = false
            onPassage(Plan.split(s, quran.ayahsOf(s).map { it.words.size }).first())
        }
    }
    if (micDenied) {
        AlertDialog(
            onDismissRequest = { micDenied = false },
            confirmButton = { TextButton(onClick = { micDenied = false }) { Text(stringResource(R.string.ok)) } },
            text = { Text(stringResource(R.string.mic_denied)) },
        )
    }
}

@Composable
private fun ModeSwitch(hide: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.background(Palette.Line, RoundedCornerShape(50)).padding(3.dp)) {
        listOf(false to R.string.mode_show, true to R.string.mode_hide).forEach { (value, label) ->
            val on = value == hide
            Box(
                Modifier
                    .background(if (on) Palette.Green else Color.Transparent, RoundedCornerShape(50))
                    .clickable(enabled = enabled) { onChange(value) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = if (on) Color.White else Palette.Ink)
            }
        }
    }
}

/** Words light up as they are recited; a mistake gets a gentle gold underline under the correct word. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MushafText(ayahs: List<Ayah>, ui: ReciteUi, fontScale: Float) {
    val style = QuranStyle.copy(fontSize = QuranStyle.fontSize * fontScale, lineHeight = QuranStyle.lineHeight * fontScale)
    val mistakes = ui.mistakeWords
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        ayahs.forEach { ayah ->
            ayah.words.forEachIndexed { i, word ->
                val pos = WordPos(ayah.number, i + 1)
                val current = ui.listening && ui.current == pos
                val recited = ui.furthest?.let { pos <= it } == true
                val mistake = pos in mistakes
                Text(
                    word,
                    style = style.copy(color = if (recited && !mistake) Palette.Green else if (mistake) Palette.GoldText else Palette.Ink),
                    modifier = Modifier
                        .background(if (current) Palette.SoftGold else Color.Transparent, RoundedCornerShape(8.dp))
                        .then(if (mistake) Modifier.goldUnderline() else Modifier)
                        .padding(horizontal = 2.dp),
                )
            }
            Text(ayahMarker(ayah.number), style = style.copy(color = Palette.Gold))
        }
    }
}

private fun Modifier.goldUnderline() = drawBehind {
    val y = size.height - 6.dp.toPx()
    drawLine(Palette.Gold, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.5.dp.toPx())
}

/** Hide mode: ayahs stay covered until they are recited from memory. */
@Composable
private fun HiddenText(ayahs: List<Ayah>, ui: ReciteUi, reached: Set<Int>, fontScale: Float) {
    val style = QuranStyle.copy(fontSize = QuranStyle.fontSize * fontScale, lineHeight = QuranStyle.lineHeight * fontScale)
    val next = ayahs.firstOrNull { it.number !in reached }?.number
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ayahs.forEach { ayah ->
            if (ayah.number in reached) {
                Text(ayah.text + " " + ayahMarker(ayah.number), style = style.copy(color = Palette.Green))
            } else {
                val isNext = ayah.number == next
                val words = ayah.words.size
                val width = (0.25f + words / 20f).coerceAtMost(1f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .fillMaxWidth(if (isNext && ui.hint) 0.9f else width)
                            .heightIn(min = 40.dp)
                            .background(if (isNext) Palette.NextBg else Palette.Line, RoundedCornerShape(10.dp))
                            .then(if (isNext) Modifier.dashedBorder() else Modifier)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (isNext && ui.hint) Text(ayah.words.first() + " …", style = style.copy(color = Palette.GoldText))
                    }
                    Spacer(Modifier.size(6.dp))
                    Text(ayahMarker(ayah.number), style = style.copy(color = Palette.Gold))
                }
            }
        }
    }
}

private fun Modifier.dashedBorder() = drawBehind {
    drawRoundRect(
        color = Palette.Gold,
        style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()),
    )
}

@Composable
private fun ReadyControls(ui: ReciteUi, vm: ReciteViewModel, hideMode: Boolean, ayahCount: Int, onStart: () -> Unit) {
    val summary = ui.summary
    if (summary != null && !ui.listening) {
        ItqanCard(padding = 14.dp) {
            Text(
                stringResource(if (summary.graduated) R.string.portion_learned else R.string.session_saved),
                style = MaterialTheme.typography.titleSmall,
                color = Palette.Green,
            )
            Text(stringResource(R.string.session_summary, num(summary.solid), num(summary.total)), style = MaterialTheme.typography.bodyMedium)
            if (summary.mistakes > 0) {
                Text(stringResource(R.string.session_mistakes, num(summary.mistakes)), style = MaterialTheme.typography.bodySmall, color = Palette.GoldText)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { vm.clearSummary() }) { Text(stringResource(R.string.session_again), color = Palette.Green) }
        }
        return
    }

    val status = when {
        hideMode && ui.listening && vm.reachedAyahs(ui).size >= ayahCount -> stringResource(R.string.hide_done)
        ui.mistakes.isNotEmpty() && ui.listening -> stringResource(R.string.mistake_note)
        ui.listening && ui.tracking == "lost" -> stringResource(R.string.status_lost)
        ui.listening && ui.furthest == null -> stringResource(R.string.status_finding)
        ui.listening && hideMode -> stringResource(if (ui.hint) R.string.hide_hint_msg else R.string.hide_next)
        ui.listening -> stringResource(R.string.status_listening)
        else -> stringResource(R.string.status_ready)
    }
    if (hideMode) {
        Text(
            stringResource(R.string.hide_count, num(vm.reachedAyahs(ui).size), num(ayahCount)),
            style = MaterialTheme.typography.labelMedium,
            color = Palette.Muted,
        )
    }
    Text(status, style = MaterialTheme.typography.bodyMedium, color = Palette.Ink, textAlign = TextAlign.Center)
    ui.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center) }

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        if (hideMode) {
            OutlinedButton(onClick = { vm.toggleHint() }, enabled = ui.listening) {
                Icon(if (ui.hint) ItqanIcons.Eye else ItqanIcons.Bulb, contentDescription = null, modifier = Modifier.size(18.dp), tint = Palette.GoldText)
                Spacer(Modifier.size(6.dp))
                Text(stringResource(if (ui.hint) R.string.hide_again else R.string.hint), color = Palette.GoldText)
            }
        }
        val label = stringResource(if (ui.listening) R.string.stop_listening else R.string.start_listening)
        Box(
            Modifier
                .size(72.dp)
                .background(if (ui.listening) Palette.Gold else Palette.Green, CircleShape)
                .clickable(onClickLabel = label) { if (ui.listening) vm.stop() else onStart() },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (ui.listening) ItqanIcons.Stop else ItqanIcons.Mic, contentDescription = label, tint = Color.White, modifier = Modifier.size(34.dp))
        }
    }
}

@Composable
private fun EngineIntro(onDownload: () -> Unit) {
    Text(
        stringResource(R.string.engine_first_download, num(ReciteEngine.FIRST_DOWNLOAD_MB)),
        style = MaterialTheme.typography.bodyMedium,
        color = Palette.Muted,
        textAlign = TextAlign.Center,
    )
    Text(stringResource(R.string.settings_privacy), style = MaterialTheme.typography.bodySmall, color = Palette.Muted, textAlign = TextAlign.Center)
    Button(onClick = onDownload, colors = ButtonDefaults.buttonColors(containerColor = Palette.Green), shape = RoundedCornerShape(14.dp)) {
        Icon(ItqanIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(stringResource(R.string.engine_download))
    }
}

@Composable
private fun EngineLoading(fraction: Float?) {
    if (fraction == null || fraction >= 1f) {
        Text(stringResource(R.string.engine_loading), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.Line)
    } else {
        Text(stringResource(R.string.engine_downloading, num((fraction * 100).toInt())), style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.Line)
    }
}

@Composable
fun SurahPicker(quran: Quran, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Card,
        title = { Text(stringResource(R.string.choose_surah)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp)) {
                items(quran.surahs) { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(s.number) }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(num(s.number), style = MaterialTheme.typography.labelMedium, color = Palette.GoldText, modifier = Modifier.size(width = 36.dp, height = 22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(surahLabel(s), style = MaterialTheme.typography.titleSmall)
                        }
                        Text(num(s.ayahCount), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    }
                    HorizontalDivider(color = Palette.Line)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Palette.Green) } },
    )
}
