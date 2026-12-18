package com.hazem.itqan.salah

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.ZoneId

/**
 * Debug builds only: shows the prayer counter at once, for the counter check that photographs it on several Android
 * versions. "phase" is "before" (the adhan "minutes" ahead) or "after" (the adhan "minutes" ago); "prayer" is 0 to 5
 * (5 for sunrise). Nothing else of the app is touched.
 */
class CounterDemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        PrayerCounter.createChannel(context)
        val after = intent.getStringExtra("phase") == "after"
        val minutes = intent.getIntExtra("minutes", if (after) 5 else 27).toLong()
        val prayer = intent.getIntExtra("prayer", 3).coerceIn(0, Salah.SUNRISE_CHOICE)
        val now = Instant.now()
        val at = if (after) now.minusSeconds(minutes * 60 + 26) else now.plusSeconds(minutes * 60 + 26)
        val arabic = context.resources.configuration.locales[0].language == "ar"
        // The app's own refresh leaves this counter alone for 10 minutes, though the real clock has none due.
        context.getSharedPreferences("prayer_counter", Context.MODE_PRIVATE).edit()
            .putLong("demoUntil", now.plusSeconds(10 * 60).toEpochMilli()).apply()
        PrayerCounter.post(context, prayer, at, after, at.plusSeconds(30 * 60), ZoneId.of("Africa/Cairo"), if (arabic) "القاهرة" else "Cairo", now)
    }
}
