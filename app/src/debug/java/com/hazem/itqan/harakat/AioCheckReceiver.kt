package com.hazem.itqan.harakat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.hazem.itqan.data.Quran
import com.hazem.itqan.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

/**
 * Debug builds only, for the emulator check of itqan-aio: with the app open, puts the new model in the settings, waits
 * for it to download, then (extra "what": "port") runs the 28 reference clips of its package (pushed to files/aio-ref:
 * reference.json and audio/<clip>.wav) through the real models and judge with the app's own words, against the
 * package's verdicts and live scores, or ("bench") runs [AioBench]. Writes files/aio-<what>.txt, ending with DONE.
 */
class AioCheckReceiver : BroadcastReceiver() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val what = intent.getStringExtra("what") ?: "port"
        val outFile = File(app.filesDir, "aio-$what.txt")
        outFile.delete()
        scope.launch {
            val out = StringBuilder()
            fun line(s: String) {
                out.appendLine(s)
                Log.i("AioCheck", s)
                outFile.writeText(out.toString())
            }
            try {
                val store = Store.get(app)
                store.updateSettings(now = true) { it.copy(harakatCheck = true, harakatModel = HarakatModel.Choice.AIO.key) }
                HarakatModel.ensure(app)
                val t0 = SystemClock.elapsedRealtime()
                while (!HarakatModel.ready && SystemClock.elapsedRealtime() - t0 < 600_000) {
                    if (HarakatModel.state.value is HarakatModel.State.Failed) HarakatModel.ensure(app)
                    delay(1_000)
                }
                line("model ready: ${HarakatModel.ready} after ${(SystemClock.elapsedRealtime() - t0) / 1000} s, threads ${HarakatModel.threads()}")
                if (!HarakatModel.ready) return@launch
                when (what) {
                    "bench" -> AioBench.run(app).lines().forEach { line(it) }
                    else -> port(app, ::line)
                }
            } catch (e: Throwable) {
                line("error: $e")
            } finally {
                line("DONE")
            }
        }
    }

    private fun wav(f: File): FloatArray {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        // Find the "data" chunk.
        var p = 12
        while (p + 8 <= b.capacity()) {
            val id = String(ByteArray(4) { b.get(p + it) }, Charsets.US_ASCII)
            val size = b.getInt(p + 4)
            if (id == "data") {
                val n = size / 2
                return FloatArray(n) { b.getShort(p + 8 + it * 2) / 32768f }
            }
            p += 8 + size + (size and 1)
        }
        error("no data in ${f.name}")
    }

    private suspend fun port(app: Context, line: (String) -> Unit) {
        val dir = File(app.filesDir, "aio-ref")
        val ref = JSONArray(File(dir, "reference.json").readText())
        val q = Quran.load(app)
        var words = 0
        var flips = 0
        var worstMean = 0.0
        var worstLive = 0.0
        var liveOver = 0
        var liveN = 0
        for (i in 0 until ref.length()) {
            val c = ref.getJSONObject(i)
            val clip = c.getString("clip")
            val audio = wav(File(dir, "audio/$clip.wav"))
            val ayah = q.ayah(c.getInt("surah"), c.getInt("ayah"))
            val kfgqpc = ayah.shown
            val t = SystemClock.elapsedRealtime()
            val v = HarakatModel.aioVerdicts(app, audio, kfgqpc) ?: error("not ready")
            val ms = SystemClock.elapsedRealtime() - t
            val want = c.getJSONArray("verdict")
            val mean = c.getJSONObject("mistake_sure").getJSONArray("mean")
            val diffs = ArrayList<String>()
            for (k in kfgqpc.indices) {
                words++
                val e = mean.getJSONArray(k)
                worstMean = maxOf(worstMean, Math.abs(v[k].first.mistake - e.getDouble(0)), Math.abs(v[k].first.sure - e.getDouble(1)))
                val got = v[k].second.name.lowercase(Locale.ROOT)
                if (got != want.getString(k)) {
                    flips++
                    diffs += "word ${k + 1}: package ${want.getString(k)}, app $got (mistake ${"%.3f".format(Locale.ROOT, v[k].first.mistake)} v ${"%.3f".format(Locale.ROOT, e.getDouble(0))}, sure ${"%.3f".format(Locale.ROOT, v[k].first.sure)} v ${"%.3f".format(Locale.ROOT, e.getDouble(1))})"
                }
            }
            // Live scores at the package's seconds, on the audio up to then.
            val live = c.optJSONArray("live") ?: JSONArray()
            var clipLive = 0.0
            for (j in 0 until live.length()) {
                val l = live.getJSONObject(j)
                val n = (l.getDouble("seconds") * 16_000).toInt().coerceAtMost(audio.size)
                val got = HarakatModel.liveScores(app, audio.copyOf(n), kfgqpc) ?: continue
                val e = l.getJSONArray("scores")
                for (k in 0 until e.length()) {
                    val d = Math.abs(got[k] - e.getDouble(k))
                    clipLive = maxOf(clipLive, d)
                    liveN++
                    if (d > 0.05) {
                        liveOver++
                        diffs += "live at ${l.getDouble("seconds")} s, word ${k + 1}: package ${"%.3f".format(Locale.ROOT, e.getDouble(k))}, app ${"%.3f".format(Locale.ROOT, got[k])}"
                    }
                    // Whether the two sides of the alert's 0.97 differ.
                    if ((got[k] >= 0.97) != (e.getDouble(k) >= 0.97)) diffs += "live at ${l.getDouble("seconds")} s, word ${k + 1}: on different sides of 0.97 (package ${"%.3f".format(Locale.ROOT, e.getDouble(k))}, app ${"%.3f".format(Locale.ROOT, got[k])})"
                }
            }
            worstLive = maxOf(worstLive, clipLive)
            line("$clip ${c.getInt("surah")}:${c.getInt("ayah")} ${"%.1f".format(Locale.ROOT, audio.size / 16_000f)} s: verdicts in $ms ms, notes ${diffs.size}, live worst ${"%.3f".format(Locale.ROOT, clipLive)}")
            diffs.forEach { line("  $it") }
        }
        line("SUMMARY words $words, verdicts that differ $flips, worst mean-score difference ${"%.4f".format(Locale.ROOT, worstMean)}, live worst ${"%.4f".format(Locale.ROOT, worstLive)}, live scores over 0.05: $liveOver of $liveN")
    }
}
