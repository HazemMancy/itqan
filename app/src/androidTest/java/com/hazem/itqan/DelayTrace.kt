package com.hazem.itqan

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hazem.itqan.data.Passage
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.recite.EngineState
import com.hazem.itqan.recite.LatencyLog
import com.hazem.itqan.recite.Phase
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.recite.ReciteMode
import com.hazem.itqan.recite.ReciteViewModel
import dev.tilawa.TilawaEvent
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Where the time goes between a mistake in the audio and its mark: every engine event of a take, with the audio time it
 * arrived at and the audio time it is about, and every change on the screen, for the cases the latency test finds slow
 * or misses. Lines go to logcat under ItqanLatency with the prefix TRACE.
 */
@RunWith(AndroidJUnit4::class)
class DelayTrace {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val inst = InstrumentationRegistry.getInstrumentation()

    private fun log(line: String) = Log.i(LatencyBenchmark.TAG, "TRACE $line")

    private fun audio(surah: Int, ayah: Int): FloatArray {
        val bytes = inst.context.assets.open("latency/${surah}_$ayah.f32").use { it.readBytes() }
        val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        return FloatArray(fb.remaining()).also { fb.get(it) }
    }

    private fun ms(samples: Int) = samples * 1000L / 16_000

    private fun waitFor(timeoutMs: Long, what: String, check: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        while (!check()) {
            if (SystemClock.elapsedRealtime() > end) throw AssertionError("timed out waiting for $what")
            Thread.sleep(50)
        }
    }

    private fun describe(e: TilawaEvent): String? = when (e) {
        is TilawaEvent.Position -> {
            val top = e.observed.firstOrNull()
            "position ${e.state} about ${e.timeMs} top ${top?.word?.let { "${it.surah}:${it.ayah}:${it.word}" }} conf ${top?.confidence?.let { "%.2f".format(it) }}" +
                (e.expected?.let { " expected ${it.surah}:${it.ayah}:${it.word}" } ?: "") + (e.hold?.let { " hold $it" } ?: "") +
                (e.relocated?.let { " relocated" } ?: "")
        }
        is TilawaEvent.Checker -> "checker ${e.state}${if (e.due) " due" else ""} ${e.errorClass} ${e.location.surah}:${e.location.ayah}:${e.location.word} about ${e.timeMs} conf ${"%.2f".format(e.confidence)} heard ${e.observed}"
        else -> null
    }

    /** Plays [pcm] over [p] and logs what the engine said and what the screen showed, each with its audio time. */
    private fun trace(label: String, vm: ReciteViewModel, p: Passage, pcm: FloatArray, words: ((com.hazem.itqan.recite.AyahRef, List<String>) -> List<String>)? = null) {
        log("== $label (audio ${ms(pcm.size)} ms)")
        LatencyLog.clear()
        var last = ""
        vm.testOnEvent = { at, e -> describe(e)?.let { log("@$at engine: $it") } }
        inst.runOnMainSync {
            vm.testAudio = pcm
            vm.testWords = words
            vm.setPassage(p, ReciteMode.SHOW)
            vm.start()
        }
        waitFor(20_000, "the take to start") { vm.ui.value.phase == Phase.LISTENING }
        val end = SystemClock.elapsedRealtime() + ms(pcm.size) + 6_000
        while (SystemClock.elapsedRealtime() < end && vm.ui.value.phase != Phase.IDLE) {
            val u = vm.ui.value
            val now = if (vm.testAudioStart != 0L) SystemClock.elapsedRealtime() - vm.testAudioStart else -1
            val shown = "mistakes ${u.mistakes.map { "${it.at.ayah}:${it.at.word} ${it.errorClass}" }} suspects ${u.suspects.map { "${it.ayah}:${it.word}" }} " +
                "off ${u.offPassage?.let { "${it.surah}:${it.ayah}:${it.word}" }} current ${u.current?.let { "${it.ayah}:${it.word}" }}"
            if (shown != last) {
                log("@$now screen: $shown")
                last = shown
            }
            Thread.sleep(10)
        }
        val st = LatencyLog.stats.value
        log("looks (ms taken / audio ms): ${st.aioLooks.joinToString(" ") { "${it.first}/${it.second}" }}")
        log("checks after an ayah: ${st.aioChecks.joinToString(" ") { "${it.first}/${it.second}" }}; engine lag avg ${st.lagAvgMs} max ${st.lagMaxMs}")
        if (vm.ui.value.phase != Phase.IDLE) inst.runOnMainSync { vm.stop() }
        waitFor(40_000, "the take to end") { vm.ui.value.phase == Phase.IDLE }
        val u = vm.ui.value
        log("after the end: mistakes ${u.mistakes.map { "${it.at.ayah}:${it.at.word} ${it.errorClass}" }} not recalled ${u.mistakenAyahs.map { it.ayah }}")
        vm.testOnEvent = null
        inst.runOnMainSync { vm.clearSummary() }
    }

    @Test
    fun traceSlowAndMissed() {
        ReciteEngine.load(app)
        waitFor(15 * 60_000L, "the recitation model") { ReciteEngine.state.value.let { it is EngineState.Ready || it is EngineState.Failed } }
        assertTrue("engine failed: ${ReciteEngine.state.value}", ReciteEngine.state.value is EngineState.Ready)
        com.hazem.itqan.data.Store.get(app).updateSettings { it.copy(harakatNoticeSeen = true) }
        HarakatModel.ensure(app)
        waitFor(15 * 60_000L, "the tashkeel model") { HarakatModel.state.value.let { it == HarakatModel.State.Ready || it is HarakatModel.State.Failed } }
        log("device: ${android.os.Build.MODEL}, ${Runtime.getRuntime().availableProcessors()} cores")
        var vm: ReciteViewModel? = null
        inst.runOnMainSync { vm = ReciteViewModel(app) }
        val v = vm!!
        v.testChecks = true to false
        val a1 = audio(67, 1)
        val a2 = audio(67, 2)
        val foreign = audio(112, 1)
        // Warm-up.
        trace("warm-up 67:1", v, Passage(67, 1, 1), a1)
        // Not caught in every latency run: 112:1 said where 67:2 is due.
        trace("wrong ayah after 67:1 (112:1 in place of 67:2)", v, Passage(67, 1, 2), a1 + foreign)
        // A skipped ayah: shown about 4 s after 67:3 starts.
        trace("skipped 67:2 (67:1 then 67:3)", v, Passage(67, 1, 3), a1 + audio(67, 3))
        // Wrong words from the middle of 67:2: 112:1 from 3.3 s on.
        trace("wrong words in 67:2 from 3320 ms", v, Passage(67, 2, 2), a2.copyOf(3320 * 16) + foreign)
        // A changed haraka in 67:2 word 3 (the reference changed, not the audio).
        trace("tashkeel on 67:2 word 3", v, Passage(67, 2, 2), a2) { ref, w ->
            if (ref.ayah != 2) w else w.mapIndexed { i, x ->
                if (i != 2) x else {
                    val at = x.indexOfFirst { it == 'َ' || it == 'ِ' || it == 'ُ' }
                    if (at < 0) x else x.substring(0, at) + (if (x[at] == 'َ') 'ِ' else 'َ') + x.substring(at + 1)
                }
            }
        }
        v.testChecks = null
    }
}
