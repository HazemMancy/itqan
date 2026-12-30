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

    /**
     * What one take showed: when each mistake first appeared (wall clock), the take's audio start, when the engine placed
     * each word, when each tashkeel mistake showed in full and when each word was first marked at all (lightly by the
     * fast check while the accurate check looks, or in full), and the linked check's counts.
     */
    private class Take(
        val audioStart: Long,
        val firstShown: Map<String, Pair<Long, String>>,
        val firstSeen: Map<WordPos, Long>,
        val haraka: Map<WordPos, Long> = emptyMap(),
        val marked: Map<WordPos, Long> = emptyMap(),
        val log: LatencyLog.Stats? = null,
        /** Each mistake shown: where, its class, what was heard (or the tashkeel finding), and whether it was still up at the end. */
        val where: Map<String, String> = emptyMap(),
    )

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
        val where = LinkedHashMap<String, String>()
        val haraka = HashMap<WordPos, Long>()
        val marked = HashMap<WordPos, Long>()
        // The accurate check is slower, and its last checks may end well after the audio does.
        val extra = if (vm.testChecks?.second == true) 15_000 else 0
        val end = SystemClock.elapsedRealtime() + ms(pcm.size) + 3_000 + 2_500 + extra
        waitFor(20_000, "the take to start") { vm.ui.value.phase == Phase.LISTENING }
        // Until the take ends by itself (after the passage's last word, once the checks still running are done) or the time is up.
        while (SystemClock.elapsedRealtime() < end) {
            val now = SystemClock.elapsedRealtime()
            val u = vm.ui.value
            for (m in u.mistakes) {
                if (m.id !in shown) shown[m.id] = now to m.errorClass
                if (m.id !in where) where[m.id] = "${m.at.surah}:${m.at.ayah}:${m.at.word} ${m.errorClass}${m.detail?.let { " ($it)" } ?: ""}"
                if (m.errorClass == HARAKA) {
                    haraka.putIfAbsent(m.at, now)
                    marked.putIfAbsent(m.at, now)
                }
            }
            for (w in u.suspects) marked.putIfAbsent(w, now)
            // Reciting from outside the passage shows too (with its own alert), so it counts as caught.
            if (u.offPassage != null && "off" !in shown) shown["off"] = now to "off_passage"
            if (u.phase == Phase.IDLE) break
            Thread.sleep(5)
        }
        val start = vm.testAudioStart
        val seen = vm.testFirstSeen()
        if (vm.ui.value.phase != Phase.IDLE) inst.runOnMainSync { vm.stop() }
        waitFor(40_000, "the take to end") { vm.ui.value.phase == Phase.IDLE }
        // Mistakes the take's last checks added while it ended.
        for (m in vm.ui.value.mistakes) if (m.errorClass == HARAKA) {
            haraka.putIfAbsent(m.at, SystemClock.elapsedRealtime())
            marked.putIfAbsent(m.at, SystemClock.elapsedRealtime())
        }
        val end2 = vm.ui.value.mistakes.map { it.id }.toSet()
        for (k in where.keys.toList()) where[k] = where[k] + if (k in end2) " kept" else " taken back"
        inst.runOnMainSync { vm.clearSummary() }
        return Take(start, shown, seen, haraka, marked, LatencyLog.stats.value, where)
    }

    private fun stats(): String {
        val s = LatencyLog.stats.value
        val sus = s.all.mapNotNull { it.fromSuspectMs }
        val hold = if (sus.isEmpty()) "" else "suspicion to screen avg ${sus.sum() / sus.size} ms; "
        val acc = if (s.accurateRuns == 0) "" else "; accurate model avg ${s.accurateAvgMs} max ${s.accurateMaxMs} ms over ${s.accurateRuns} checks"
        val link = if (s.suspected == 0 && s.accurateOnly == 0) "" else
            "; linked: ${s.suspected} light mark(s), ${s.confirmed} confirmed, ${s.cleared} cleared, ${s.fallback} shown on the fast check alone, ${s.accurateOnly} found by the accurate check alone, answer avg ${s.verdictAvgMs} ms"
        return hold + "engine lag avg ${s.lagAvgMs} max ${s.lagMaxMs} ms; tashkeel model ${com.hazem.itqan.harakat.AioBench.summary(s.aioSteps)}" + acc + link
    }

    /**
     * Each mistake [t] showed, in order: its class, milliseconds from [refAudioMs], and whether it was still on screen at
     * the end (or taken back: an early mark the engine dropped); and the first tashkeel mark after [refAudioMs].
     */
    private fun shownDetail(t: Take, refAudioMs: Long): String {
        val kept = t.log?.all?.map { it.word }.orEmpty()
        val marks = t.firstShown.values.sortedBy { it.first }.joinToString(", ") { (at, cls) -> "$cls at ${at - (t.audioStart + refAudioMs)} ms" }
        val dropped = t.log?.withdrawn?.values?.sum() ?: 0
        val haraka = t.haraka.values.filter { it >= t.audioStart + refAudioMs }.minOrNull()?.let { it - (t.audioStart + refAudioMs) }
        return "[$marks]; early marks taken back $dropped; first tashkeel mark ${haraka ?: "none"} ms; word alerts ${kept.size}"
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
        // The reader of this test has read the Quranic Teacher notice that Itqan's model needs before first use.
        com.hazem.itqan.data.Store.get(app).updateSettings { it.copy(aioNoticeSeen = true) }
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
        val wordLat = ArrayList<Long>()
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
                log("67:$ayah wrong words, what showed: ${shownDetail(t, ms(samples))}")
            } else {
                log("67:$ayah: word $K was not placed on the clean take, wrong-words case skipped")
            }
        }

        // A skipped ayah: 67:1 then 67:3 in a take over 67:1-3, measured from the start of 67:3.
        val a1 = audio(67, 1)
        val skip = take(v, Passage(67, 1, 3), a1 + audio(67, 3))
        latency(skip, ms(a1.size), word).let { if (it == null) missed++ else wordLat += it; log("skipped ayah 67:2: ${it ?: "not caught"} ms; ${stats()}") }

        // Words from elsewhere right after an ayah: 67:1 then 112:1 in a take over 67:1-2.
        val other = take(v, Passage(67, 1, 2), a1 + foreign)
        latency(other, ms(a1.size), word).let { if (it == null) missed++ else wordLat += it; log("wrong ayah after 67:1: ${it ?: "not caught"} ms; ${stats()}") }

        log("SUMMARY word mistakes: ${summary(wordLat)}")
        log("SUMMARY false alarms on correct recitation (fast check): $falseAlarms; word mistakes not caught: $missed")

        // The tashkeel checks on the same cases: the fast check alone, the accurate check alone, then the two linked.
        val rounds = ArrayList<String>()
        rounds += tashkeelRound(v, "fast check alone", true to false)
        AccurateModel.ensure(app)
        waitFor(30 * 60_000L, "the accurate model") { AccurateModel.state.value.let { it == AccurateModel.State.Ready || it is AccurateModel.State.Failed } }
        if (AccurateModel.ready) {
            // Linked, with each flagged word waiting as long as it takes for the accurate answer: how often it confirms a
            // real mistake and clears a false one, whatever the emulator's speed (on a phone it answers far sooner).
            v.testFlagWaitMs = 30_000L
            rounds += tashkeelRound(v, "linked, waiting for the answer", true to true)
            v.testFlagWaitMs = null
            rounds += tashkeelRound(v, "linked", true to true)
            rounds += tashkeelRound(v, "accurate check alone", false to true)
            // Both checks on: a wrong word, to see whether the engine slows down beside the two models.
            v.testChecks = true to true
            val both = ArrayList<Long>()
            for (ayah in AYAHS) {
                val pcm = audio(67, ayah)
                val cut = take(v, Passage(67, ayah, ayah), pcm).firstSeen[WordPos(67, ayah, K)] ?: continue
                val samples = (cut * 16).toInt().coerceIn(0, pcm.size)
                val t = take(v, Passage(67, ayah, ayah), pcm.copyOf(samples) + foreign)
                val l = latency(t, ms(samples), word)
                if (l != null) both += l
                log("linked 67:$ayah wrong words from ${ms(samples)} ms: ${l ?: "not caught"} ms; ${stats()}")
            }
            rounds += "SUMMARY linked, word mistakes: ${summary(both)}"
        } else {
            log("accurate model not available: ${AccurateModel.state.value}")
        }
        v.testChecks = null
        v.testFlagWaitMs = null
        rounds.forEach(::log)
    }

    /**
     * The three ayahs that gave false marks on a phone in 1.15.0 and its test build (2:13, 86:11-12, 87:1-2), read right
     * by five reciters, with and without the basmala (the tashkeel model's package, src/test/resources/aio4/vectors,
     * copied to assets/aio4 by the workflow): played through the whole app, with Tilawa and the tashkeel model, no mark of
     * any kind may show.
     */
    @Test
    fun rightRecordingsNoMarks() {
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
        val cases = org.json.JSONArray(inst.context.assets.open("aio4/vectors.json").use { it.readBytes().toString(Charsets.UTF_8) })
        var marks = 0
        var files = 0
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            if (c.getString("kind") != "right") continue
            val name = c.getString("name")
            val a = c.getJSONArray("ayahs")
            val surah = a.getJSONArray(0).getInt(0)
            val p = Passage(surah, a.getJSONArray(0).getInt(1), a.getJSONArray(a.length() - 1).getInt(1))
            val b = java.nio.ByteBuffer.wrap(inst.context.assets.open("aio4/$name.s16").use { it.readBytes() }).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val pcm = FloatArray(b.capacity()) { b.get(it) / 32768f }
            val t = take(v, p, pcm)
            files++
            marks += t.firstShown.size
            log("$name: ${t.firstShown.size} mark(s) ${t.where.values}; ${stats()}")
        }
        v.testChecks = null
        log("SUMMARY right recordings of 2:13, 86:11-12, 87:1-2, 8:2 and 8:4: $files played, $marks mark(s)")
        assertTrue("$marks false mark(s) on right recitation", marks == 0)
    }

    /** The last error line the take showed while [run] watched it, if any. */
    private var errorSeen: String? = null

    /** Plays [pcm] into a take over [p] in [mode] until it ends by itself (or the audio is over), and returns what it showed last. */
    private fun run(vm: ReciteViewModel, p: Passage, mode: ReciteMode, pcm: FloatArray, stopAfterMs: Long? = null): com.hazem.itqan.recite.ReciteUi {
        inst.runOnMainSync {
            vm.testAudio = pcm
            vm.testWords = null
            vm.setPassage(p, mode)
            vm.start()
        }
        waitFor(20_000, "the take to start") { vm.ui.value.phase == Phase.LISTENING }
        val end = SystemClock.elapsedRealtime() + (stopAfterMs ?: (ms(pcm.size) + 5_500))
        errorSeen = null
        while (SystemClock.elapsedRealtime() < end && vm.ui.value.phase != Phase.IDLE) {
            vm.ui.value.error?.let { errorSeen = it }
            Thread.sleep(20)
        }
        val live = vm.ui.value
        if (vm.ui.value.phase != Phase.IDLE) inst.runOnMainSync { vm.stop() }
        waitFor(40_000, "the take to end") { vm.ui.value.phase == Phase.IDLE }
        val last = vm.ui.value
        inst.runOnMainSync { vm.clearSummary() }
        return if (stopAfterMs != null) live.copy(summary = last.summary) else last
    }

    /**
     * The 1.9.0 recitation rework on real recitation: a take over a page that the reader starts at its second ayah, free
     * recitation stopped in the middle of an ayah (only the words said are placed), and the score of a clean take.
     */
    @Test
    fun startAnywhereAndScore() {
        ReciteEngine.load(app)
        waitFor(15 * 60_000L, "the recitation model") { ReciteEngine.state.value.let { it is EngineState.Ready || it is EngineState.Failed } }
        assertTrue("engine failed: ${ReciteEngine.state.value}", ReciteEngine.state.value is EngineState.Ready)
        var vm: ReciteViewModel? = null
        inst.runOnMainSync { vm = ReciteViewModel(app) }
        val v = vm!!
        v.testChecks = false to false
        val problems = ArrayList<String>()

        // Started at the second ayah of 67:1-3: no skip of 67:1, and the score counts 67:2-3 only.
        val late = run(v, Passage(67, 1, 3), ReciteMode.SHOW, audio(67, 2) + audio(67, 3))
        val ls = late.summary
        log("REWORK start at 67:2 of 67:1-3: start ayah ${late.startAyah}, mistakes ${late.mistakes.map { "${it.at.ayah}:${it.at.word} ${it.errorClass}" }}, " +
            "summary ${ls?.solid}/${ls?.total} ayahs, ${ls?.percent}% of ${ls?.words} words")
        if (late.startAyah != 2) problems += "start ayah ${late.startAyah}, not 2"
        if (late.mistakes.any { it.at.ayah == 1 }) problems += "a mistake on 67:1, which the reader didn't start at"
        if (ls == null || ls.total != 2) problems += "the score counts ${ls?.total} ayahs, not 2"

        // Free recitation stopped about halfway through 67:2: only the words said are placed.
        val a2 = audio(67, 2)
        val half = run(v, Passage(67, 1, 1), ReciteMode.FREE, a2.copyOf(a2.size / 2), stopAfterMs = ms(a2.size / 2) + 2_500)
        val placed = half.recited.filter { it.surah == 67 && it.ayah == 2 }.size
        log("REWORK free, half of 67:2: heard ${half.heardAyahs}, ${placed} words of 67:2 placed, words ${half.recited.sortedBy { it.word }.map { "${it.ayah}:${it.word}" }}")
        if (half.heardAyahs.firstOrNull()?.let { it.surah == 67 && it.ayah == 2 } != true) problems += "free recitation heard ${half.heardAyahs}, not 67:2"
        if (placed == 0 || placed >= 12) problems += "free recitation placed $placed of the 12 words of 67:2 from half its audio"

        // A clean take of 67:1-3 from its top.
        val clean = run(v, Passage(67, 1, 3), ReciteMode.SHOW, audio(67, 1) + audio(67, 2) + audio(67, 3))
        val cs = clean.summary
        log("REWORK clean 67:1-3: start ayah ${clean.startAyah}, mistakes ${clean.mistakes.map { "${it.at.ayah}:${it.at.word} ${it.errorClass}" }}, " +
            "summary ${cs?.solid}/${cs?.total} ayahs, ${cs?.percent}% of ${cs?.words} words")
        if (cs == null || cs.total != 3 || (cs.percent ?: 0) < 90) problems += "clean take scored ${cs?.solid}/${cs?.total}, ${cs?.percent}%"

        v.testChecks = null
        log("SUMMARY rework checks: ${if (problems.isEmpty()) "all as expected" else problems.joinToString("; ")}")
        assertTrue(problems.joinToString("; "), problems.isEmpty())
    }

    /**
     * 1.10.0: the basmala said before the first ayah of a surah is not a mistake (Al-Husary's al-Fatiha 1:1, the basmala,
     * then al-Mulk 1), in a memorized passage and in free recitation; before at-Tawba, which has none, it still is.
     */
    @Test
    fun basmalaAtSurahStart() {
        ReciteEngine.load(app)
        waitFor(15 * 60_000L, "the recitation model") { ReciteEngine.state.value.let { it is EngineState.Ready || it is EngineState.Failed } }
        assertTrue("engine failed: ${ReciteEngine.state.value}", ReciteEngine.state.value is EngineState.Ready)
        var vm: ReciteViewModel? = null
        inst.runOnMainSync { vm = ReciteViewModel(app) }
        val v = vm!!
        v.testChecks = false to false
        val problems = ArrayList<String>()
        val basmala = audio(1, 1)
        fun show(u: com.hazem.itqan.recite.ReciteUi) = u.mistakes.map { "${it.at.surah}:${it.at.ayah}:${it.at.word} ${it.errorClass}" }

        val mulk = run(v, Passage(67, 1, 1), ReciteMode.SHOW, basmala + audio(67, 1))
        log("BASMALA 67:1 with the basmala first: mistakes ${show(mulk)}, basmala reports dropped ${v.testPreamble}, words placed ${mulk.recited.count { it.surah == 67 && it.ayah == 1 }}")
        if (mulk.mistakes.isNotEmpty()) problems += "mistakes on 67:1 after the basmala: ${show(mulk)}"
        if (mulk.recited.none { it.surah == 67 && it.ayah == 1 }) problems += "67:1 not followed after the basmala"

        val free = run(v, Passage(67, 1, 1), ReciteMode.FREE, basmala + audio(67, 1))
        log("BASMALA free recitation, basmala then 67:1: heard ${free.heardAyahs}, mistakes ${show(free)}, basmala reports dropped ${v.testPreamble}")
        if (free.mistakes.any { it.at.surah == 67 }) problems += "free recitation: mistakes on 67 after the basmala: ${show(free)}"

        // The same with the tashkeel check on (the fast check, as the app ships), which hears from 1.5 s before the ayah.
        v.testChecks = true to false
        for ((label, pcm) in listOf("with the basmala" to basmala + audio(67, 1), "without it" to audio(67, 1))) {
            val t = take(v, Passage(67, 1, 1), pcm)
            log("BASMALA tashkeel check on, 67:1 $label: shown ${t.firstShown.values.map { it.second }}, tashkeel marks ${t.haraka.keys.map { "${it.ayah}:${it.word}" }}")
            if (label == "with the basmala" && t.firstShown.values.any { it.second != HARAKA }) problems += "word mistakes on 67:1 after the basmala with the tashkeel check on"
        }
        v.testChecks = false to false

        // From the end of at-Tahrim on into al-Mulk, as the take goes on to the next page: 66:12, the basmala, 67:1-2.
        val q2words = kotlinx.coroutines.runBlocking { com.hazem.itqan.data.Quran.load(app) }.ayah(67, 2).words.size
        v.nextPassage = { p -> if (p.surah == 66) Passage(67, 1, 2) else null }
        val roll = run(v, Passage(66, 12, 12), ReciteMode.SHOW, audio(66, 12) + basmala + audio(67, 1) + audio(67, 2))
        v.nextPassage = null
        log("BASMALA page roll 66:12 -> basmala -> 67:1-2: mistakes ${show(roll)}, basmala reports dropped ${v.testPreamble}, words of 67 placed ${roll.recited.count { it.surah == 67 }}")
        if (roll.mistakes.isNotEmpty()) problems += "page roll into al-Mulk with the basmala: ${show(roll)}"
        // Dec 27: the page turn showed "StandaloneCoroutine was cancelled" as an error line (the old page's listener,
        // stopped on purpose). No error line, and the new page's words are followed.
        log("BASMALA page roll: error line ${errorSeen ?: "none"}, words of 67:1 placed ${roll.recited.count { it.surah == 67 && it.ayah == 1 }}, of 67:2 ${roll.recited.count { it.surah == 67 && it.ayah == 2 }}")
        if (errorSeen != null) problems += "page roll showed an error line: $errorSeen"
        if (roll.recited.count { it.surah == 67 && it.ayah == 2 } < q2words - 1) problems += "page roll lost words of 67:2: ${roll.recited.count { it.surah == 67 && it.ayah == 2 }} of $q2words placed"

        // Memorization (Hide), as Hazem uses it: the basmala, then 67:1-2. No mistake, no ayah counted as not recalled,
        // no "reciting from another place".
        for (mode in listOf(ReciteMode.HIDE, ReciteMode.SHOW)) {
            var off = false
            inst.runOnMainSync {
                v.testAudio = basmala + audio(67, 1) + audio(67, 2)
                v.testWords = null
                v.setPassage(Passage(67, 1, 2), mode)
                v.start()
            }
            waitFor(20_000, "the take to start") { v.ui.value.phase == Phase.LISTENING }
            val end = SystemClock.elapsedRealtime() + ms(basmala.size + audio(67, 1).size + audio(67, 2).size) + 5_500
            while (SystemClock.elapsedRealtime() < end && v.ui.value.phase != Phase.IDLE) {
                if (v.ui.value.offPassage != null) off = true
                Thread.sleep(20)
            }
            if (v.ui.value.phase != Phase.IDLE) inst.runOnMainSync { v.stop() }
            waitFor(40_000, "the take to end") { v.ui.value.phase == Phase.IDLE }
            val u = v.ui.value
            log("BASMALA $mode 67:1-2 with the basmala first: mistakes ${show(u)}, not recalled ${u.mistakenAyahs}, " +
                "another place ${if (off) "shown" else "never"}, score ${u.summary?.solid}/${u.summary?.total}")
            if (u.mistakes.isNotEmpty() || u.mistakenAyahs.isNotEmpty() || off) problems += "$mode: basmala counted against 67:1-2"
            inst.runOnMainSync { v.clearSummary() }
        }

        val plain = run(v, Passage(67, 1, 1), ReciteMode.SHOW, audio(67, 1))
        log("BASMALA 67:1 without it: mistakes ${show(plain)}")

        val tawba = run(v, Passage(9, 1, 1), ReciteMode.SHOW, basmala + audio(9, 1))
        log("BASMALA 9:1 with the basmala first (at-Tawba has none): mistakes ${show(tawba)}, basmala reports dropped ${v.testPreamble}")

        v.testChecks = null
        log("SUMMARY basmala checks: ${if (problems.isEmpty()) "all as expected" else problems.joinToString("; ")}")
        assertTrue(problems.joinToString("; "), problems.isEmpty())
    }

    private fun summary(xs: List<Long>) = if (xs.isEmpty()) "none" else "median ${xs.sorted()[xs.size / 2]} ms, avg ${xs.sum() / xs.size} ms, worst ${xs.max()} ms (n=${xs.size})"

    /**
     * One way of checking tashkeel ([checks]: the fast check, the accurate check) on the same cases: a clean take of each
     * ayah, then one haraka changed in word K and in word K+3. For each case, the time from the word in the audio to its
     * first mark (light or full) and to its full mark; marks on any other word count as false. Returns its summary line.
     */
    private fun tashkeelRound(v: ReciteViewModel, label: String, checks: Pair<Boolean, Boolean>): String {
        v.testChecks = checks
        val first = ArrayList<Long>()
        val full = ArrayList<Long>()
        var cases = 0
        var missed = 0
        var falseFull = 0
        var falseLight = 0
        var suspected = 0
        var confirmed = 0
        var cleared = 0
        var fallback = 0
        var accurateOnly = 0
        fun count(t: Take) = t.log?.let {
            suspected += it.suspected; confirmed += it.confirmed; cleared += it.cleared; fallback += it.fallback; accurateOnly += it.accurateOnly
        }
        take(v, Passage(67, 1, 1), audio(67, 1)).let {
            falseFull += it.haraka.size
            falseLight += (it.marked.keys - it.haraka.keys).size
            count(it)
            log("[$label] 67:1 clean (warm-up): ${it.haraka.size} tashkeel false alarm(s); ${stats()}")
        }
        for (ayah in AYAHS) {
            val pcm = audio(67, ayah)
            val p = Passage(67, ayah, ayah)
            val clean = take(v, p, pcm)
            falseFull += clean.haraka.size
            falseLight += (clean.marked.keys - clean.haraka.keys).size
            count(clean)
            log("[$label] 67:$ayah clean: ${clean.haraka.size} tashkeel false alarm(s) ${clean.haraka.keys.map { it.word }}; ${stats()}")
            for (k in listOf(K, K + 3)) {
                val seenK = clean.firstSeen[WordPos(67, ayah, k)] ?: continue
                var changed = false
                val t = take(v, p, pcm) { ref, w ->
                    if (ref.ayah != ayah) w else changeHaraka(w, k).also { if (it != w) changed = true }
                }
                if (!changed) continue
                cases++
                count(t)
                val target = WordPos(67, ayah, k)
                val at = t.audioStart + seenK
                val shownAt = t.haraka[target]?.let { it - at }
                val markedAt = t.marked[target]?.let { it - at }
                val others = t.haraka.keys - target
                falseFull += others.size
                falseLight += (t.marked.keys - t.haraka.keys - target).size
                if (shownAt == null) missed++ else full += shownAt
                if (markedAt != null) first += markedAt
                log("[$label] 67:$ayah tashkeel on word $k: first mark ${markedAt ?: "none"} ms, full mark ${shownAt ?: "not caught"} ms, other words ${others.map { it.word }}; ${stats()}")
            }
        }
        val link = if (checks.first && checks.second) "; light marks $suspected: confirmed $confirmed, cleared $cleared, shown on the fast check alone $fallback; found by the accurate check alone $accurateOnly" else ""
        return "SUMMARY tashkeel [$label]: first mark ${summary(first)}; full mark ${summary(full)}; caught ${cases - missed}/$cases; " +
            "false full marks $falseFull, false light marks $falseLight$link"
    }

    companion object {
        const val TAG = "ItqanLatency"
        val AYAHS = listOf(2, 3, 5)
        const val K = 3
    }
}
