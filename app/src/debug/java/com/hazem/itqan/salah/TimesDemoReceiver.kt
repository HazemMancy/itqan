package com.hazem.itqan.salah

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hazem.itqan.data.Store
import java.time.Instant

/**
 * Debug builds only: writes the place's prayer times for today and the next two days to the log ("ItqanTimes <prayer
 * 0..5> <epoch ms>", 1 for sunrise), so the adhan timing check can set the clock just before a prayer.
 */
class TimesDemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val s = Store.get(context).current.settings.salah
        val lat = s.lat ?: return
        val lon = s.lon ?: return
        val today = Instant.now().atZone(Salah.zone(s)).toLocalDate()
        for (d in 0L..2L) {
            val date = today.plusDays(d)
            val t = Salah.times(lat, lon, date, Salah.method(s), s.hanafi, s.adjust, SalahAlarms.isRamadan(date))
            for (i in 0 until 6) Log.i("ItqanTimes", "$i ${t[i].toEpochMilli()}")
        }
    }
}
