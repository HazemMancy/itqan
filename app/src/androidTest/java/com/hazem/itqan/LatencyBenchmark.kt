package com.hazem.itqan

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hazem.itqan.data.Passage
import com.hazem.itqan.harakat.AccurateModel
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.recite.AyahRef
import com.hazem.itqan.recite.EngineState
import com.hazem.itqan.recite.HARAKA
import com.hazem.itqan.recite.LatencyLog
import com.hazem.itqan.recite.Phase
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.recite.ReciteMode
import com.hazem.itqan.recite.ReciteViewModel
import com.hazem.itqan.recite.WordPos
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How long a mistake takes to show, on real recitation (Al-Husary, from the same audio the app plays), fed to a take at
 * real speed in place of the microphone. Each figure is from the moment the mistake starts in the audio to the moment it
 * shows on the screen. Results go to logcat under the tag ItqanLatency; the latency workflow turns them into notes.
 *
 * It needs the audio in assets/latency (16 kHz mono float32, made by the workflow) and the internet for the models.
 */
@RunWith(AndroidJUnit4::class)
class LatencyBenchmark {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val results = ArrayList<String>()

    private fun log(line: String) {
        Log.i(TAG, line)
        results += line
    }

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

    /** What one take showed: when each mistake first appeared (wall clock), and the take's audio start. */
    private class Take(val audioStart: Long, val firstShown: Map<String, Pair<Long, String>>, val firstSeen: Map<WordPos, Long>)

    /** Plays [pcm] into a take over [p] and records when each mistake appears. */
    private fun take(vm: ReciteViewModel, p: Passage, pcm: FloatArray, words: ((AyahRef, List<String>) -> List<String>)? = null): Take {
        LatencyLog.clear()
        inst.runOnMainSync {
            vm.testAudio = pcm
            vm.testWords = words
            vm.setPassage(p, ReciteMode.SHOW)
            vm.start()
        }
        val shown = LinkedHashMap<String, Pair<Long, String>>()
        // The accurate check is slower, and its last checks may end well after the audio does.
        val extra = if (vm.testChecks?.second == true) 15_000 else 0
        val end = SystemClock.elapsedRealtime() + ms(pcm.size) + 3_000 + 2_500 + extra
        waitFor(20_000, "the take to start") { vm.ui.value.phase == Phase.LISTENING }
        // Until the take ends by itself (after the passage's last word, once the checks still running are done) or the time is up.
        while (SystemClock.elapsedRealtime() < end) {
            val now = SystemClock.elapsedRealtime()
            val u = vm.ui.value
            for (m in u.mistakes) if (m.id !in shown) shown[m.id] = now to m.errorClass
            // Reciting from outside the passage shows too (with its own alert), so it counts as caught.
            if (u.offPassage != null && "off" !in shown) shown["off"] = now to "off_passage"
            if (u.phase == Phase.IDLE) break
            Thread.sleep(5)
        }
        val start = vm.testAudioStart
        val seen = vm.testFirstSeen()
        if (vm.ui.value.phase != Phase.IDLE) inst.runOnMainSync { vm.stop() }
        waitFor(20_000, "the take to end") { vm.ui.value.phase == Phase.IDLE }
        inst.runOnMainSync { vm.clearSummary() }
        return Take(start, shown, seen)
    }

    private fun stats(): String {
        val s = LatencyLog.stats.value
        val sus = s.all.mapNotNull { it.fromSuspectMs }
        val hold = if (sus.isEmpty()) "" else "suspicion to screen avg ${sus.sum() / sus.size} ms; "
        val acc = if (s.accurateRuns == 0) "" else "; accurate model avg ${s.accurateAvgMs} max ${s.accurateMaxMs} ms over ${s.accurateRuns} checks"
        return hold + "engine lag avg ${s.lagAvgMs} max ${s.lagMaxMs} ms; tashkeel model avg ${s.harakatAvgMs} max ${s.harakatMaxMs} ms over ${s.harakatRuns} checks" + acc
    }

    /** Milliseconds from [refAudioMs] (audio time) to the first mistake shown that [match] accepts, or null. */
    private fun latency(t: Take, refAudioMs: Long, match: (String) -> Boolean): Long? =
        t.firstShown.values.filter { match(it.second) }.minOfOrNull { it.first }?.let { it - (t.audioStart + refAudioMs) }

    /** Changes one haraka in word [k] (1-based): a fatha becomes a kasra, or else a kasra or damma becomes a fatha. */
    private fun changeHaraka(words: List<String>, k: Int): List<String> = words.mapIndexed { i, w ->
        if (i != k - 1) w else {
            val at = w.indexOfFirst { it == 'َ' || it == 'ِ' || it == 'ُ' }
            if (at < 0) w else w.substring(0, at) + (if (w[at] == 'َ') 'ِ' else 'َ') + w.substring(at + 1)
        }
    }

    @Test
    fun mistakeLatency() {
        ReciteEngine.load(app)
        waitFor(15 * 60_000L, "the recitation model") { ReciteEngine.state.value.let { it is EngineState.Ready || it is EngineState.Failed } }
        assertTrue("engine failed: ${ReciteEngine.state.value}", ReciteEngine.state.value is EngineState.Ready)
        HarakatModel.ensure(app)
        waitFor(15 * 60_000L, "the tashkeel model") { HarakatModel.state.value.let { it == HarakatModel.State.Ready || it is HarakatModel.State.Failed } }
        assertTrue("tashkeel model failed: ${HarakatModel.state.value}", HarakatModel.ready)
        log("device: ${android.os.Build.MODEL}, ${Runtime.getRuntime().availableProcessors()} cores, ${LatencyLog.stats.value.model}, threads ${LatencyLog.stats.value.threads}")

        var vm: ReciteViewModel? = null
        inst.runOnMainSync { vm = ReciteViewModel(app) }
        val v = vm!!
        // The fast check alone first, as before: the accurate check gets its own round below.
        v.testChecks = true to false
        val word = { c: String -> c != HARAKA }
        val haraka = { c: String -> c == HARAKA }
        val wordLat = ArrayList<Long>()
        val harakaLat = ArrayList<Long>()
        var falseAlarms = 0
        var missed = 0

        // Warm-up take: only its false alarms count.
        take(v, Passage(67, 1, 1), audio(67, 1)).let {
            falseAlarms += it.firstShown.size
            log("67:1 clean (warm-up): ${it.firstShown.size} false alarm(s) ${it.firstShown.values.map { m -> m.second }}")
        }

        val foreign = audio(112, 1)
        for (ayah in AYAHS) {
            val pcm = audio(67, ayah)
            val p = Passage(67, ayah, ayah)

            val clean = take(v, p, pcm)
            val fa = clean.firstShown.size
            falseAlarms += fa
            log("67:$ayah clean: ${fa} false alarm(s) ${clean.firstShown.values.map { it.second }}; ${stats()}")

            // Wrong words from the middle of the ayah: from about word K on, the audio is another surah's ayah.
            val cut = clean.firstSeen[WordPos(67, ayah, K)]
            if (cut != null) {
                val samples = (cut * 16).toInt().coerceIn(0, pcm.size)
                val spliced = pcm.copyOf(samples) + foreign
                val t = take(v, p, spliced)
                val l = latency(t, ms(samples), word)
                if (l == null) missed++ else wordLat += l
                log("67:$ayah wrong words from ${ms(samples)} ms: ${l ?: "not caught"} ms; ${stats()}")
            } else {
                log("67:$ayah: word $K was not placed on the clean take, wrong-words case skipped")
            }

            // A tashkeel mistake: the same audio, with one haraka of word K changed in the expected text.
            val seenK = clean.firstSeen[WordPos(67, ayah, K)]
            val t = take(v, p, pcm) { ref, w -> if (ref.ayah == ayah) changeHaraka(w, K) else w }
            val l = if (seenK != null) latency(t, seenK, haraka) else null
            if (l == null) missed++ else harakaLat += l
            log("67:$ayah tashkeel on word $K (heard at $seenK ms): ${l ?: "not caught"} ms; ${stats()}")
        }

        // A skipped ayah: 67:1 then 67:3 in a take over 67:1-3, measured from the start of 67:3.
        val a1 = audio(67, 1)
        val skip = take(v, Passage(67, 1, 3), a1 + audio(67, 3))
        latency(skip, ms(a1.size), word).let { if (it == null) missed++ else wordLat += it; log("skipped ayah 67:2: ${it ?: "not caught"} ms; ${stats()}") }

        // Words from elsewhere right after an ayah: 67:1 then 112:1 in a take over 67:1-2.
        val other = take(v, Passage(67, 1, 2), a1 + foreign)
        latency(other, ms(a1.size), word).let { if (it == null) missed++ else wordLat += it; log("wrong ayah after 67:1: ${it ?: "not caught"} ms; ${stats()}") }

        fun summary(xs: List<Long>) = if (xs.isEmpty()) "none" else "median ${xs.sorted()[xs.size / 2]} ms, avg ${xs.sum() / xs.size} ms, worst ${xs.max()} ms (n=${xs.size})"
        log("SUMMARY word mistakes: ${summary(wordLat)}")
        log("SUMMARY tashkeel mistakes: ${summary(harakaLat)}")
        log("SUMMARY false alarms on correct recitation: $falseAlarms; mistakes not caught: $missed")

        accurateRound(v)
    }

    /**
     * The accurate check (Quran Muaalem, downloaded from the release) alone, with the fast check off: how long a tashkeel
     * mistake takes to show, and false alarms on correct recitation. Then both checks together, for the word mistakes:
     * the engine shares the processor with both models then.
     */
    private fun accurateRound(v: ReciteViewModel) {
        AccurateModel.ensure(app)
        waitFor(30 * 60_000L, "the accurate model") { AccurateModel.state.value.let { it == AccurateModel.State.Ready || it is AccurateModel.State.Failed } }
        if (!AccurateModel.ready) {
            log("accurate model not available: ${AccurateModel.state.value}")
            return
        }
        v.testChecks = false to true
        val harakaLat = ArrayList<Long>()
        val wordLat = ArrayList<Long>()
        var falseAlarms = 0
        var missed = 0
        val haraka = { c: String -> c == HARAKA }
        val word = { c: String -> c != HARAKA }
        take(v, Passage(67, 1, 1), audio(67, 1)).let {
            falseAlarms += it.firstShown.size
            log("accurate 67:1 clean (warm-up): ${it.firstShown.size} false alarm(s) ${it.firstShown.values.map { m -> m.second }}; ${stats()}")
        }
        val foreign = audio(112, 1)
        for (ayah in AYAHS) {
            val pcm = audio(67, ayah)
            val p = Passage(67, ayah, ayah)
            v.testChecks = false to true
            val clean = take(v, p, pcm)
            falseAlarms += clean.firstShown.size
            log("accurate 67:$ayah clean: ${clean.firstShown.size} false alarm(s) ${clean.firstShown.values.map { it.second }}; ${stats()}")
            for (k in listOf(K, K + 3)) {
                val seenK = clean.firstSeen[WordPos(67, ayah, k)] ?: continue
                val t = take(v, p, pcm) { ref, w -> if (ref.ayah == ayah) changeHaraka(w, k) else w }
                val l = latency(t, seenK, haraka)
                if (l == null) missed++ else harakaLat += l
                log("accurate 67:$ayah tashkeel on word $k (heard at $seenK ms): ${l ?: "not caught"} ms; ${stats()}")
            }
            // Both checks on: a wrong word, to see whether the engine slows down beside the two models.
            val cut = clean.firstSeen[WordPos(67, ayah, K)] ?: continue
            v.testChecks = true to true
            val samples = (cut * 16).toInt().coerceIn(0, pcm.size)
            val t = take(v, p, pcm.copyOf(samples) + foreign)
            val l = latency(t, ms(samples), word)
            if (l != null) wordLat += l
            log("both checks 67:$ayah wrong words from ${ms(samples)} ms: ${l ?: "not caught"} ms; ${stats()}")
        }
        v.testChecks = null
        fun summary(xs: List<Long>) = if (xs.isEmpty()) "none" else "median ${xs.sorted()[xs.size / 2]} ms, avg ${xs.sum() / xs.size} ms, worst ${xs.max()} ms (n=${xs.size})"
        log("SUMMARY accurate check, tashkeel mistakes: ${summary(harakaLat)}; not caught: $missed; false alarms: $falseAlarms")
        log("SUMMARY both checks on, word mistakes: ${summary(wordLat)}")
    }

    companion object {
        const val TAG = "ItqanLatency"
        val AYAHS = listOf(2, 3, 5)
        const val K = 3
    }
}
