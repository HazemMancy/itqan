package com.hazem.itqan.harakat

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.recite.LatencyLog

/**
 * The speed check of itqan-aio on this phone: how long each of its two models takes on 2, 4, 8 and 12 seconds of audio,
 * how often its live model can look at the last 8 seconds, the app's memory with both open, and the phone's warmth
 * before and after; with the figures from real recitation since the app started ([LatencyLog]). The result is plain
 * text, to copy and send back. Nothing is saved or sent by the app.
 */
object AioBench {
    private val LENGTHS = intArrayOf(2, 4, 8, 12)
    private const val RUNS = 3
    /** The live looks are timed back to back for this long. */
    private const val LOOKS_MS = 20_000L
    private const val LOOK_AUDIO_S = 8

    /** Quiet noise, the same every time: the models take as long on it as on a voice. */
    private fun audio(seconds: Int): FloatArray {
        var x = 12345L
        return FloatArray(seconds * 16_000) {
            x = (x * 1103515245L + 12345L) and 0x7fffffffL
            ((x % 2000L) - 1000L) / 100_000f
        }
    }

    private fun batteryC(context: Context): String {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return "?"
        val t = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        return if (t == Int.MIN_VALUE) "?" else "%.1f".format(java.util.Locale.ROOT, t / 10f)
    }

    private fun thermal(context: Context): String =
        if (Build.VERSION.SDK_INT >= 29) (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus.toString() else "?"

    private fun median(xs: List<Long>): Long = xs.sorted().let { if (it.isEmpty()) 0 else it[it.size / 2] }

    /** Runs the check (about half a minute) and returns its text, or why it couldn't run. */
    suspend fun run(context: Context): String {
        val app = context.applicationContext
        val out = StringBuilder()
        out.appendLine("itqan-aio speed, Itqan ${BuildConfig.VERSION_NAME}")
        out.appendLine("phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), cores ${Runtime.getRuntime().availableProcessors()}, model threads ${HarakatModel.threads()}")
        HarakatModel.refresh(app)
        if (HarakatModel.choice(app) != HarakatModel.Choice.AIO) return out.appendLine("not run: the tashkeel model chosen in Settings is not the new one").toString()
        if (!HarakatModel.ready) return out.appendLine("not run: the new model isn't on the phone yet").toString()
        out.appendLine("warmth before: battery ${batteryC(app)} C, thermal status ${thermal(app)}")
        val pssBefore = Debug.getPss() / 1024
        val t0 = android.os.SystemClock.elapsedRealtime()
        HarakatModel.aioTimes(app, audio(1)) ?: return out.appendLine("not run: the model didn't load").toString()
        out.appendLine("first load and run: ${android.os.SystemClock.elapsedRealtime() - t0} ms")
        out.appendLine("memory (PSS): ${pssBefore} MB before, ${Debug.getPss() / 1024} MB with both models open; native heap ${Debug.getNativeHeapAllocatedSize() / 1048576} MB")
        for (s in LENGTHS) {
            val a = audio(s)
            val full = ArrayList<Long>()
            val live = ArrayList<Long>()
            repeat(RUNS) {
                val t = HarakatModel.aioTimes(app, a) ?: return out.toString()
                full += t[0]
                live += t[1]
            }
            out.appendLine("${s} s of audio: full ${median(full)} ms, live ${median(live)} ms, check after an ayah ${median(full) + median(live)} ms")
        }
        // Looks one after another on the last 8 seconds, as while reciting (one at a time).
        val a = audio(LOOK_AUDIO_S)
        val looks = ArrayList<Long>()
        val start = android.os.SystemClock.elapsedRealtime()
        while (android.os.SystemClock.elapsedRealtime() - start < LOOKS_MS) {
            val t = HarakatModel.aioTimes(app, a) ?: break
            looks += t[1]
        }
        out.appendLine("live looks on ${LOOK_AUDIO_S} s, back to back for ${LOOKS_MS / 1000} s: ${looks.size} looks, median ${median(looks)} ms, slowest ${looks.maxOrNull() ?: 0} ms")
        out.appendLine("memory (PSS) after: ${Debug.getPss() / 1024} MB")
        out.appendLine("warmth after: battery ${batteryC(app)} C, thermal status ${thermal(app)}")
        val st = LatencyLog.stats.value
        fun summary(xs: List<Pair<Long, Long>>) =
            if (xs.isEmpty()) "none yet" else "${xs.size}, median ${median(xs.map { it.first })} ms, slowest ${xs.maxOf { it.first }} ms, median audio ${median(xs.map { it.second }) / 100 / 10.0} s"
        out.appendLine("while reciting, looks: ${summary(st.aioLooks)}")
        out.appendLine("while reciting, checks after an ayah: ${summary(st.aioChecks)}")
        return out.toString()
    }
}
