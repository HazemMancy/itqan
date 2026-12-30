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
 * The speed check of itqan-aio on this phone (1.16.0, run 4): how long each 0.24 s step of the model takes when it is fed
 * as fast as it can go for [SECONDS] of audio (a step must finish within 0.24 s to keep up with the reader), the app's
 * memory with the model open, and the phone's warmth before and after; with the steps timed during real recitation
 * since the app started ([LatencyLog]). The result is plain text, to copy and send back. Nothing is saved or sent.
 */
object AioBench {
    private const val SECONDS = 20

    /** Quiet noise, the same every time: the model takes as long on it as on a voice. */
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

    private fun pick(xs: List<Long>, q: Double): Long = xs.sorted().let { if (it.isEmpty()) 0 else it[minOf(it.size - 1, (it.size * q).toInt())] }

    /** The steps' figures: how many, median, 90th percentile, slowest, and how many took longer than a step's 240 ms. */
    fun summary(xs: List<Long>): String =
        if (xs.isEmpty()) "none yet" else "${xs.size} steps, median ${pick(xs, .5)} ms, 90% under ${pick(xs, .9)} ms, slowest ${xs.max()} ms, over 240 ms: ${xs.count { it > 240 }}"

    /** Runs the check (about half a minute) and returns its text, or why it couldn't run. */
    suspend fun run(context: Context): String {
        val app = context.applicationContext
        val out = StringBuilder()
        out.appendLine("itqan-aio run 4 speed, Itqan ${BuildConfig.VERSION_NAME}")
        out.appendLine("phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), cores ${Runtime.getRuntime().availableProcessors()}, model threads ${HarakatModel.threads()}")
        HarakatModel.refresh(app)
        if (!HarakatModel.ready) return out.appendLine("not run: the model isn't on the phone yet").toString()
        if (!HarakatModel.noticeSeen(app)) return out.appendLine("not run: the model's notice hasn't been read yet").toString()
        out.appendLine("warmth before: battery ${batteryC(app)} C, thermal status ${thermal(app)}")
        val pssBefore = Debug.getPss() / 1024
        val t0 = android.os.SystemClock.elapsedRealtime()
        val steps = java.util.Collections.synchronizedList(ArrayList<Long>())
        val l = HarakatModel.listener(app, (1..7).map { 1 to it }, 0) { steps += it } ?: return out.appendLine("not run: the model didn't load").toString()
        out.appendLine("load: ${android.os.SystemClock.elapsedRealtime() - t0} ms")
        val a = audio(SECONDS)
        val wall0 = android.os.SystemClock.elapsedRealtime()
        kotlinx.coroutines.withContext(HarakatModel.worker) {
            var at = 0
            while (at < a.size) {
                val n = minOf(3840, a.size - at)
                l.push(a.copyOfRange(at, at + n))
                at += n
            }
        }
        val wall = android.os.SystemClock.elapsedRealtime() - wall0
        out.appendLine("${SECONDS} s of audio read in ${wall} ms: ${summary(steps.toList())}")
        out.appendLine("memory (PSS): ${pssBefore} MB before, ${Debug.getPss() / 1024} MB with the model open; native heap ${Debug.getNativeHeapAllocatedSize() / 1048576} MB")
        out.appendLine("warmth after: battery ${batteryC(app)} C, thermal status ${thermal(app)}")
        out.appendLine("while reciting: ${summary(LatencyLog.stats.value.aioSteps)}")
        return out.toString()
    }
}
