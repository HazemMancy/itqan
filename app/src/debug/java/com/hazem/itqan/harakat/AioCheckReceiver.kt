package com.hazem.itqan.harakat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import com.hazem.itqan.data.Store
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Debug builds only, for the emulator check of itqan-aio run 4: with the app open, turns the check on (the notice read),
 * waits for the model to download from the repository, then (extra "what": "port") feeds the 28 recordings of its
 * package (pushed to files/aio4-vectors: vectors.json and <name>.s16, 16-bit 16 kHz mono) to the app's own listener in
 * pieces as the microphone gives them: no alert may come on the 18 recorded right, and on the people's recordings each
 * alert of the package's over 1.5 (0.5 when late) must come. Or ("bench") runs [AioBench]. Writes
 * files/aio-<what>.txt, ending with DONE.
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
                store.updateSettings(now = true) { it.copy(harakatCheck = true, aioNoticeSeen = true) }
                HarakatModel.ensure(app)
                val t0 = SystemClock.elapsedRealtime()
                while (!HarakatModel.ready && SystemClock.elapsedRealtime() - t0 < 900_000) {
                    if (HarakatModel.state.value is HarakatModel.State.Failed) {
                        line("download failed: ${(HarakatModel.state.value as HarakatModel.State.Failed).message}; again")
                        HarakatModel.ensure(app)
                    }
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

    private fun s16(f: File): FloatArray {
        val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(b.capacity()) { b.get(it) / 32768f }
    }

    private suspend fun port(app: Context, line: (String) -> Unit) {
        val dir = File(app.filesDir, "aio4-vectors")
        val cases = JSONArray(File(dir, "vectors.json").readText())
        var rightFiles = 0
        var falseAlerts = 0
        var due = 0
        var came = 0
        val steps = java.util.Collections.synchronizedList(ArrayList<Long>())
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.getString("name")
            val a = c.getJSONArray("ayahs")
            val ayahs = List(a.length()) { a.getJSONArray(it).let { p -> p.getInt(0) to p.getInt(1) } }
            val l = HarakatModel.listener(app, ayahs, c.getInt("start"), tajweed = c.getString("kind") == "right" || c.optBoolean("tajweed")) { steps += it } ?: run { line("$name: the listener didn't open"); return }
            val sound = s16(File(dir, "$name.s16"))
            val got = withContext(HarakatModel.worker) {
                val alerts = ArrayList<Aio4.Alert>()
                var at = 0
                // The microphone's pieces: 100 ms.
                while (at < sound.size) {
                    val n = minOf(1600, sound.size - at)
                    alerts += l.push(sound.copyOfRange(at, at + n))
                    at += n
                }
                alerts += l.finish()
                alerts
            }
            val told = got.joinToString { "${it.ayah}:${it.word}${it.kind}%.2f".format(java.util.Locale.ROOT, it.score) }
            if (c.getString("kind") == "right") {
                rightFiles++
                falseAlerts += got.size
                line("${if (got.isEmpty()) "ok" else "WRONG"} $name: ${got.size} alerts $told")
            } else {
                val want = c.getJSONArray("alerts")
                val missing = ArrayList<String>()
                for (k in 0 until want.length()) {
                    val w = want.getJSONObject(k)
                    val limit = if (w.getBoolean("late")) 0.5 else 1.5
                    if (w.getString("kind") !in "Ss" && (w.getDouble("score") <= limit || c.getString("kind") == "left out")) continue
                    due++
                    // Words cut out: the place may be a word off, as the sound's own small differences decide it.
                    val near = if (w.getString("kind") in "Ss") 1 else 0
                    if (got.any { kotlin.math.abs(it.index - w.getInt("index")) <= near && it.kind.toString() == w.getString("kind") }) came++
                    else missing += "${w.getInt("ayah")}:${w.getInt("word")}${w.getString("kind")}"
                }
                line("${if (missing.isEmpty()) "ok" else "WRONG"} $name: alerts $told${if (missing.isEmpty()) "" else "; missing ${missing.joinToString()}"}")
            }
        }
        line("steps: ${AioBench.summary(steps.toList())}")
        line("SUMMARY right recordings ${rightFiles}, false alerts ${falseAlerts}; people's alerts due ${due}, came ${came}")
        line(if (falseAlerts == 0 && came == due) "PASS" else "FAIL")
    }
}
