package com.hazem.itqan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hazem.itqan.R
import com.hazem.itqan.harakat.AioBench
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import com.hazem.itqan.data.DetectSpeed
import com.hazem.itqan.recite.LatencyLog
import com.hazem.itqan.ui.theme.Palette

/**
 * Hidden screen (tap the version in Settings three times): how quickly this phone's engine answers and how long each
 * mistake alert took, so a "still slow" can be put in numbers. Figures are in milliseconds and kept in memory only.
 */
@Composable
fun LatencyScreen(onBack: () -> Unit) {
    val st by LatencyLog.stats.collectAsStateWithLifecycle()
    val dash = "–"
    @Composable fun ms(v: Long?) = v?.let { num(it) } ?: dash

    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Text(stringResource(R.string.latency_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { LatencyLog.clear() }) { Text(stringResource(R.string.latency_clear), color = Palette.GreenText) }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.latency_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            CopyAllCard(st)
            AioBenchCard()
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.latency_engine), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.latency_lag, ms(st.lagLastMs), ms(st.lagAvgMs), ms(st.lagMaxMs)), style = MaterialTheme.typography.bodyMedium)
                Text(stringResource(R.string.latency_events, num(st.events)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                Text(stringResource(R.string.latency_model, st.model ?: dash, num(st.threads)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
            }
            val modes = LatencyLog.byMode(st, DetectSpeed.entries.map { it.name })
            if (modes.isNotEmpty()) {
                ItqanCard(padding = 16.dp) {
                    Text(stringResource(R.string.latency_by_mode), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.latency_by_mode_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                    modes.forEach { m ->
                        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Palette.Line)
                        Text(modeName(m.mode), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            stringResource(R.string.latency_mode_row, num(m.alerts), ms(m.avgFromWordMs), ms(m.avgFromSuspectMs), num(m.withdrawn)),
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                    }
                }
            }
            ItqanCard(padding = 16.dp) {
                Text(stringResource(R.string.latency_alerts), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                if (st.alerts.isEmpty()) {
                    Text(stringResource(R.string.latency_none), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                st.alerts.asReversed().forEachIndexed { i, a ->
                    if (i > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp), color = Palette.Line)
                    val kind = stringResource(if (a.early) R.string.latency_early else R.string.latency_confirmed)
                    val mode = if (a.mode.isEmpty()) "" else " · " + modeName(a.mode)
                    Text("${num(a.word.surah)}:${num(a.word.ayah)}:${num(a.word.word)} · ${a.errorClass} · $kind$mode", style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.latency_alert_row, ms(a.fromWordMs), ms(a.fromSuspectMs)), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Every figure of this phone in one text to copy and send: the phone, the two models, how far listening trails the
 * microphone during the takes since the screen was cleared, the tashkeel checks' times, the app's memory now, and the
 * delay record of the last takes (both models working together during real recitation).
 */
@Composable
private fun CopyAllCard(st: LatencyLog.Stats) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    ItqanCard(padding = 16.dp) {
        Text(stringResource(R.string.latency_all_title), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(R.string.latency_all_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        TextButton(onClick = {
            val text = allFigures(context, st)
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("itqan-speed", text))
            copied = true
        }) { Text(stringResource(if (copied) R.string.latency_all_copied else R.string.latency_all_copy), color = Palette.GreenText) }
    }
}

private fun allFigures(context: Context, st: LatencyLog.Stats): String {
    val mi = android.os.Debug.MemoryInfo()
    android.os.Debug.getMemoryInfo(mi)
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
    val sys = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    return buildString {
        appendLine("Itqan ${com.hazem.itqan.BuildConfig.VERSION_NAME} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE} · cores ${Runtime.getRuntime().availableProcessors()}")
        appendLine("listening model: ${st.model ?: "-"} · threads ${st.threads}")
        appendLine("listening lag ms: last ${st.lagLastMs ?: "-"} avg ${st.lagAvgMs ?: "-"} max ${st.lagMaxMs ?: "-"} · events ${st.events}")
        appendLine("tashkeel check ms: avg ${st.harakatAvgMs ?: "-"} max ${st.harakatMaxMs ?: "-"} · runs ${st.harakatRuns}")
        appendLine("alerts ${st.all.size} · withdrawn ${st.withdrawn.values.sum()}")
        appendLine("memory now MB: app ${mi.totalPss / 1024} · phone free ${sys.availMem / 1_048_576} of ${sys.totalMem / 1_048_576}")
        appendLine()
        append(com.hazem.itqan.recite.DelayLog.text(context))
    }
}

@Composable
private fun modeName(mode: String): String =
    DetectSpeed.entries.firstOrNull { it.name == mode }?.let { stringResource(it.label()) } ?: mode

/**
 * The speed check of the new tashkeel model on this phone ([AioBench]): one button runs it (about half a minute), and its
 * text can be copied or shared to send back.
 */
@Composable
private fun AioBenchCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    ItqanCard(padding = 16.dp) {
        Text(stringResource(R.string.aio_bench_title), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.aio_bench_sub), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        Row {
            TextButton(enabled = !running, onClick = {
                running = true
                scope.launch {
                    result = runCatching { AioBench.run(context) }.getOrElse { "error: ${it.message ?: it.javaClass.simpleName}" }
                    running = false
                }
            }) { Text(stringResource(if (running) R.string.aio_bench_running else R.string.aio_bench_run), color = Palette.GreenText) }
            val r = result
            if (r != null && !running) {
                TextButton(onClick = {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("itqan-aio", r))
                }) { Text(stringResource(R.string.aio_bench_copy), color = Palette.GreenText) }
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r)
                    context.startActivity(Intent.createChooser(send, null))
                }) { Text(stringResource(R.string.aio_bench_share), color = Palette.GreenText) }
            }
        }
        result?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Ink) }
    }
}
