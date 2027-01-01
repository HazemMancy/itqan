package com.hazem.itqan.salah

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.util.Log

/**
 * Debug builds only, for the first-opening check: for two minutes the phone's network location says Cairo. An emulator
 * has no cell or Wi-Fi location of its own, and before Android 12 the approximate permission doesn't reach its GPS.
 * Needs "appops set <package> android:mock_location allow".
 */
class PlaceDemoReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val lm = context.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val p = LocationManager.NETWORK_PROVIDER
        Thread {
            runCatching {
                lm.addTestProvider(p, false, false, false, false, false, false, false, Criteria.POWER_LOW, Criteria.ACCURACY_COARSE)
                lm.setTestProviderEnabled(p, true)
                Log.i("ItqanPlace", "network location says Cairo")
                repeat(120) {
                    lm.setTestProviderLocation(p, Location(p).apply {
                        latitude = 30.0444; longitude = 31.2357; accuracy = 500f
                        time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                    })
                    Thread.sleep(1000)
                }
            }.onFailure { Log.i("ItqanPlace", "no test location: $it") }
        }.start()
    }
}
