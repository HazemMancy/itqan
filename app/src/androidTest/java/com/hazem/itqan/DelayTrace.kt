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
        log("word alerts: ${st.all.map { "${it.word.ayah}:${it.word.word} ${it.errorClass}${if (it.early) " early" else ""}" }}; shown early then dropped by the engine: ${st.withdrawn}")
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
        com.hazem.itqan.data.Store.get(app).updateSettings { it.copy(aioNoticeSeen = true) }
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
        // Hazem's false "added word" marks on correct recitation (Dec 26, instant mode): 87:1 word 3 (twice) and 86:12 word 2.
        // Husary's recitation of the same places, the basmala first for al-A'la, with added words shown early as in 1.15.0
        // and then only once the engine confirms them; and a real added word (the start of 112:1 inside 67:2) both ways.
        trace("warm-up again 67:1", v, Passage(67, 1, 1), a1)
        val cutWord = v.testFirstSeen()[com.hazem.itqan.recite.WordPos(67, 2, 4)]
        trace("clean 67:2 (for its word times)", v, Passage(67, 2, 2), a2)
        val at4 = v.testFirstSeen()[com.hazem.itqan.recite.WordPos(67, 2, 4)]
        val inserted = if (at4 != null) {
            val k = (at4 * 16).toInt().coerceIn(0, a2.size)
            a2.copyOf(k) + foreign.copyOf(minOf(foreign.size, 1200 * 16)) + a2.copyOfRange(k, a2.size)
        } else null
        log("67:2 word 4 placed at $at4 ms (67:1 take: $cutWord)")
        for ((label, early) in listOf("added words shown early, as in 1.15.0" to setOf("wrong_word", "added_word"), "added words shown once confirmed" to null)) {
            v.testEarlyClasses = early
            trace("$label: basmala + 87:1-2", v, Passage(87, 1, 2), audio(1, 1) + audio(87, 1) + audio(87, 2))
            trace("$label: 86:11-12", v, Passage(86, 11, 12), audio(86, 11) + audio(86, 12))
            if (inserted != null) trace("$label: an added word in 67:2 (112:1's first 1.2 s before word 4, at ${at4} ms)", v, Passage(67, 2, 2), inserted)
        }
        v.testEarlyClasses = null
        v.testChecks = null
    }

    private fun s16(path: String): FloatArray {
        val b = ByteBuffer.wrap(inst.context.assets.open(path).use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(b.capacity()) { b.get(it) / 32768f }
    }

    /** The isti'adha (none, short, long) before 2:255 and 67:1-2, and the right recordings that open with it. */
    @Test
    fun istiadhaOnly() {
        ReciteEngine.load(app)
        waitFor(15 * 60_000L, "the recitation model") { ReciteEngine.state.value.let { it is EngineState.Ready || it is EngineState.Failed } }
        assertTrue("engine failed: ${ReciteEngine.state.value}", ReciteEngine.state.value is EngineState.Ready)
        com.hazem.itqan.data.Store.get(app).updateSettings { it.copy(aioNoticeSeen = true) }
        HarakatModel.ensure(app)
        waitFor(15 * 60_000L, "the tashkeel model") { HarakatModel.state.value.let { it == HarakatModel.State.Ready || it is HarakatModel.State.Failed } }
        assertTrue("tashkeel model failed: ${HarakatModel.state.value}", HarakatModel.ready)
        var vm: ReciteViewModel? = null
        inst.runOnMainSync { vm = ReciteViewModel(app) }
        val v = vm!!
        trace("warm-up 8:10", v, Passage(8, 10, 10), audio(8, 10))
        for (pre in listOf("none", "short", "long")) {
            trace("isti'adha $pre, then 2:255", v, Passage(2, 255, 255), s16("istiadha/c-$pre-2_255.s16"))
            trace("isti'adha $pre, then the basmala and 67:1-2", v, Passage(67, 1, 2), s16("istiadha/c-$pre-67_1.s16"))
        }
        val cases = org.json.JSONArray(inst.context.assets.open("aio4/vectors.json").use { it.readBytes().toString(Charsets.UTF_8) })
        for (k in 0 until cases.length()) {
            val c = cases.getJSONObject(k)
            val name = c.getString("name")
            if (!name.startsWith("istiadha-")) continue
            val a = c.getJSONArray("ayahs")
            trace("right, with the isti'adha: $name", v, Passage(a.getJSONArray(0).getInt(0), a.getJSONArray(0).getInt(1), a.getJSONArray(a.length() - 1).getInt(1)), s16("aio4/$name.s16"))
        }
    }

    /**
     * 1.16.2 as built (isti'adha fix, left-out words on suspicion, one mark per skip): the al-Anfal skips cut from Husary
     * for speed and single marks, the isti'adha (none, short, long) before 2:255 and 67:1-2, and every right recording
     * for marks on right recitation.
     */
    @Test
    fun release1162() {
        ReciteEngine.load(app)
        waitFor(15 * 60_000L, "the recitation model") { ReciteEngine.state.value.let { it is EngineState.Ready || it is EngineState.Failed } }
        assertTrue("engine failed: ${ReciteEngine.state.value}", ReciteEngine.state.value is EngineState.Ready)
        com.hazem.itqan.data.Store.get(app).updateSettings { it.copy(aioNoticeSeen = true) }
        HarakatModel.ensure(app)
        waitFor(15 * 60_000L, "the tashkeel model") { HarakatModel.state.value.let { it == HarakatModel.State.Ready || it is HarakatModel.State.Failed } }
        assertTrue("tashkeel model failed: ${HarakatModel.state.value}", HarakatModel.ready)
        var vm: ReciteViewModel? = null
        inst.runOnMainSync { vm = ReciteViewModel(app) }
        val v = vm!!
        v.testChecks = true to false
        trace("warm-up 8:10", v, Passage(8, 10, 10), audio(8, 10))
        fun times(a: Int): Map<Int, Long> {
            trace("clean 8:$a (word times)", v, Passage(8, a, a), audio(8, a))
            return v.testFirstSeen().filterKeys { it.surah == 8 && it.ayah == a }.mapKeys { it.key.word }
        }
        fun cut(pcm: FloatArray, t: Map<Int, Long>, from: Int, to: Int): FloatArray? {
            val a = t[from] ?: return null
            val b = t[to + 1] ?: return null
            log("cut words $from-$to: $a to $b ms")
            return pcm.copyOf((a * 16).toInt()) + pcm.copyOfRange((b * 16).toInt(), pcm.size)
        }
        val t11 = times(11); val t12 = times(12); val t15 = times(15)
        cut(audio(8, 11), t11, 1, 3)?.let { trace("skip: 8:10 then 8:11 without its first 3 words", v, Passage(8, 10, 11), audio(8, 10) + it) }
        cut(audio(8, 12), t12, 11, 11)?.let { trace("skip: 8:12 without word 11", v, Passage(8, 12, 12), it) }
        cut(audio(8, 15), t15, 1, 2)?.let { trace("skip: 8:14 then 8:15 without its first 2 words", v, Passage(8, 14, 15), audio(8, 14) + it) }
        cut(audio(8, 15), t15, 2, 2)?.let { trace("skip: 8:14 then 8:15 without word 2", v, Passage(8, 14, 15), audio(8, 14) + it) }
        for (pre in listOf("none", "short", "long")) {
            trace("isti'adha $pre, then 2:255", v, Passage(2, 255, 255), s16("istiadha/c-$pre-2_255.s16"))
            trace("isti'adha $pre, then the basmala and 67:1-2", v, Passage(67, 1, 2), s16("istiadha/c-$pre-67_1.s16"))
        }
        for (a in 10..16) trace("right: Husary 8:$a", v, Passage(8, a, a), audio(8, a))
        trace("right: Husary 67:1-3", v, Passage(67, 1, 3), audio(67, 1) + audio(67, 2) + audio(67, 3))
        trace("right: Husary 86:11-12", v, Passage(86, 11, 12), audio(86, 11) + audio(86, 12))
        trace("right: Husary basmala + 87:1-2", v, Passage(87, 1, 2), audio(1, 1) + audio(87, 1) + audio(87, 2))
        val cases = org.json.JSONArray(inst.context.assets.open("aio4/vectors.json").use { it.readBytes().toString(Charsets.UTF_8) })
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            if (c.getString("kind") != "right") continue
            val name = c.getString("name")
            val a = c.getJSONArray("ayahs")
            val p = Passage(a.getJSONArray(0).getInt(0), a.getJSONArray(0).getInt(1), a.getJSONArray(a.length() - 1).getInt(1))
            trace("right: $name", v, p, s16("aio4/$name.s16"))
        }
        v.testChecks = null
    }

    /**
     * The tajweed test build (1.16.2 + tajweed and the model's left-out words): planted tajweed mistakes and their right
     * readings with both checks on, tajweed alone, both off; one left-out word (one mark), and going back to say it;
     * then every right recording, for marks on right recitation.
     */
    @Test
    fun tajweedBuild() {
        ReciteEngine.load(app)
        waitFor(15 * 60_000L, "the recitation model") { ReciteEngine.state.value.let { it is EngineState.Ready || it is EngineState.Failed } }
        assertTrue("engine failed: ${ReciteEngine.state.value}", ReciteEngine.state.value is EngineState.Ready)
        val store = com.hazem.itqan.data.Store.get(app)
        store.updateSettings { it.copy(aioNoticeSeen = true) }
        HarakatModel.ensure(app)
        waitFor(15 * 60_000L, "the tashkeel model") { HarakatModel.state.value.let { it == HarakatModel.State.Ready || it is HarakatModel.State.Failed } }
        assertTrue("tashkeel model failed: ${HarakatModel.state.value}", HarakatModel.ready)
        var vm: ReciteViewModel? = null
        inst.runOnMainSync { vm = ReciteViewModel(app) }
        val v = vm!!
        v.testChecks = null // the checks as the settings say, as on a phone
        fun checks(tashkeel: Boolean, tajweed: Boolean) {
            // 1.17.0: no switches; both always on (kept as a label in the log).
            log("settings: tashkeel $tashkeel, tajweed $tajweed")
        }
        val cases = org.json.JSONArray(inst.context.assets.open("aio4/vectors.json").use { it.readBytes().toString(Charsets.UTF_8) })
        fun clips(pred: (String, String) -> Boolean): List<Pair<String, Passage>> = (0 until cases.length()).map { cases.getJSONObject(it) }
            .filter { pred(it.getString("name"), it.getString("kind")) }
            .map { c -> val a = c.getJSONArray("ayahs"); c.getString("name") to Passage(a.getJSONArray(0).getInt(0), a.getJSONArray(0).getInt(1), a.getJSONArray(a.length() - 1).getInt(1)) }
        checks(true, true)
        trace("warm-up 8:10", v, Passage(8, 10, 10), audio(8, 10))
        for ((name, p) in clips { n, _ -> n.startsWith("tajweed-") }) trace("both on: $name", v, p, s16("aio4/$name.s16"))
        fun times(a: Int): Map<Int, Long> {
            trace("clean 8:$a (word times)", v, Passage(8, a, a), audio(8, a))
            return v.testFirstSeen().filterKeys { it.surah == 8 && it.ayah == a }.mapKeys { it.key.word }
        }
        val t12 = times(12); val t15 = times(15)
        val a12 = audio(8, 12)
        val w11 = t12[11]; val w12 = t12[12]; val w13 = t12[13]
        if (w11 != null && w12 != null && w13 != null) {
            val i = (w11 * 16).toInt(); val j = (w12 * 16).toInt(); val k = (w13 * 16).toInt()
            trace("both on, skip: 8:12 without word 11", v, Passage(8, 12, 12), a12.copyOf(i) + a12.copyOfRange(j, a12.size))
            trace("both on, skip then back: 8:12 word 12 said without 11, then from word 11 again", v, Passage(8, 12, 12), a12.copyOf(i) + a12.copyOfRange(j, k) + a12.copyOfRange(i, a12.size))
        }
        val f1 = t15[1]; val f3 = t15[3]
        if (f1 != null && f3 != null) {
            val a15 = audio(8, 15)
            trace("both on, skip: 8:14 then 8:15 without its first 2 words", v, Passage(8, 14, 15), audio(8, 14) + a15.copyOf((f1 * 16).toInt()) + a15.copyOfRange((f3 * 16).toInt(), a15.size))
        }
        checks(true, true)
        for (a in 10..16) trace("both on, right: Husary 8:$a", v, Passage(8, a, a), audio(8, a))
        trace("both on, right: Husary 67:1-3", v, Passage(67, 1, 3), audio(67, 1) + audio(67, 2) + audio(67, 3))
        trace("both on, right: Husary 86:11-12", v, Passage(86, 11, 12), audio(86, 11) + audio(86, 12))
        trace("both on, right: Husary basmala + 87:1-2", v, Passage(87, 1, 2), audio(1, 1) + audio(87, 1) + audio(87, 2))
        for ((name, p) in clips { n, k -> k == "right" }) trace("both on, right: $name", v, p, s16("aio4/$name.s16"))
        v.testChecks = null
    }

    /** The delay record kept on the phone: a take with two marks is written, summed up and copied whole. */
    @Test
    fun delayRecordKeepsTakes() {
        val d = com.hazem.itqan.recite.DelayLog
        java.io.File(app.filesDir, "delay-log.txt").delete()
        d.refresh(app)
        assertTrue("summary before any take: ${d.summary.value}", d.summary.value == null)
        d.begin()
        d.mark(com.hazem.itqan.recite.DelayLog.Mark(com.hazem.itqan.recite.HARAKA, com.hazem.itqan.recite.WordPos(67, 2, 3), 1200, com.hazem.itqan.harakat.Harakat.DETAIL_SHADDA_MISSING))
        d.mark(com.hazem.itqan.recite.DelayLog.Mark("wrong_word", com.hazem.itqan.recite.WordPos(67, 2, 5), 2400))
        d.end(app, LatencyLog.Stats(lagAvgMs = 400, lagMaxMs = 900, events = 50, aioSteps = listOf(40L, 50L, 60L)), "aio4", "show")
        val text = d.text(app)
        log("delay record:\n$text")
        assertTrue(text, "67:2:3 tashkeel (shadda missing): 1200 ms" in text && "tashkeel model, each 0.24 s step: 3 steps, median 50 ms" in text && "67:2:5 wrong_word: 2400 ms" in text && "engine behind the voice: avg 400 ms" in text)
        assertTrue("summary ${d.summary.value}", d.summary.value == "1|2|2400" || d.summary.value == "1|2|1200")
        java.io.File(app.filesDir, "delay-log.txt").delete()
    }
}
