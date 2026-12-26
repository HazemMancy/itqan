package com.hazem.itqan.recite

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How long each mistake took to show in the reader's own takes, kept on the phone only (a small text file in the app's
 * own storage, the last [MAX_TAKES] takes) until the reader copies it from Settings to send. Nothing leaves the phone
 * by itself.
 *
 * Each mark is timed from the reader's voice, as the recitation engine placed it: a tashkeel mark from the end of its
 * word (when the engine placed the next word), a word mistake from the start of the word before it. The engine's own
 * delay behind the microphone is part of every figure.
 */
object DelayLog {
    /** One mark: what it was, which word, and milliseconds from the voice to the screen (null when the engine gave no time). */
    data class Mark(val kind: String, val word: WordPos, val delayMs: Long?, val live: Boolean)

    private val marks = ArrayList<Mark>()
    private var started = 0L

    private val _summary = MutableStateFlow<String?>(null)
    /** One line on the takes kept, for Settings: how many marks and their typical delay. Null before the first take. */
    val summary: StateFlow<String?> = _summary.asStateFlow()

    private fun file(context: Context) = File(context.applicationContext.filesDir, "delay-log.txt")

    fun begin() {
        marks.clear()
        started = System.currentTimeMillis()
    }

    fun mark(m: Mark) {
        if (marks.size < MAX_MARKS) marks += m
    }

    /** Ends the take: appends its record, with the engine's and the tashkeel model's figures from [st], to the file. */
    fun end(context: Context, st: LatencyLog.Stats, model: String, mode: String) {
        if (started == 0L) return
        val lines = ArrayList<String>()
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(started))
        started = 0L
        if (marks.isEmpty() && st.aioLooks.isEmpty() && st.events == 0) return
        lines += "take $date · $mode · tashkeel model $model"
        lines += "engine behind the voice: avg ${st.lagAvgMs ?: "-"} ms, worst ${st.lagMaxMs ?: "-"} ms (${st.events} answers)"
        fun runs(xs: List<Pair<Long, Long>>) = if (xs.isEmpty()) "none" else
            "${xs.size}, avg ${xs.sumOf { it.first } / xs.size} ms, worst ${xs.maxOf { it.first }} ms, on avg ${xs.sumOf { it.second } / xs.size / 100 / 10.0} s of audio"
        lines += "tashkeel looks while reciting: ${runs(st.aioLooks)}"
        lines += "tashkeel checks after an ayah: ${runs(st.aioChecks)}"
        if (st.harakatRuns > 0 && st.aioLooks.isEmpty()) lines += "tashkeel runs: ${st.harakatRuns}, avg ${st.harakatAvgMs} ms, worst ${st.harakatMaxMs} ms"
        for (m in marks) {
            val how = if (m.kind == HARAKA) (if (m.live) "tashkeel while reciting" else "tashkeel after the ayah") else m.kind
            lines += "  ${m.word.surah}:${m.word.ayah}:${m.word.word} $how: ${m.delayMs?.let { "$it ms" } ?: "no time"}"
        }
        val f = file(context)
        val old = runCatching { f.readText() }.getOrDefault("")
        val takes = (old.split(SEP).map { it.trim() }.filter { it.isNotEmpty() } + lines.joinToString("\n")).takeLast(MAX_TAKES)
        runCatching { f.writeText(takes.joinToString("\n$SEP\n") + "\n") }
        refresh(context)
    }

    /** Everything kept, to copy: the phone's details first. */
    fun text(context: Context): String {
        val body = runCatching { file(context).readText() }.getOrDefault("").trim()
        val head = "Itqan ${com.hazem.itqan.BuildConfig.VERSION_NAME} · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} · ${Runtime.getRuntime().availableProcessors()} cores"
        return if (body.isEmpty()) head else "$head\n$SEP\n$body"
    }

    fun refresh(context: Context) {
        val body = runCatching { file(context).readText() }.getOrDefault("")
        if (body.isBlank()) {
            _summary.value = null
            return
        }
        val takes = body.split(SEP).count { it.isNotBlank() }
        val delays = Regex(""": (\d+) ms$""", RegexOption.MULTILINE).findAll(body).map { it.groupValues[1].toLong() }.toList().sorted()
        _summary.value = if (delays.isEmpty()) "$takes" else "$takes|${delays.size}|${delays[delays.size / 2]}"
    }

    private const val SEP = "----"
    private const val MAX_TAKES = 30
    private const val MAX_MARKS = 200
}
