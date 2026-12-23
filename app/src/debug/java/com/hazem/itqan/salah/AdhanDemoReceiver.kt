package com.hazem.itqan.salah

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.Instant

/**
 * Debug builds only: plays prayer "prayer"'s alert (0 Fajr .. 4 Isha) now, with the sound chosen for it, as at its time,
 * for the adhan check (that it plays to the end and that its stop controls work). Nothing else of the app is touched.
 */
class AdhanDemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SalahAlarms.createChannels(context)
        SalahAlarms.prayer(context, intent.getIntExtra("prayer", 0).coerceIn(0, 4), Instant.now())
    }
}
