package com.hazem.itqan.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Debug builds only: reads the weather from Open-Meteo once, as the widget's hourly read does, and logs what came back. */
class WeatherDemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val done = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val ok = Weather.fetch(context)
            val r = Weather.last(context)
            Log.i("ItqanWeather", "fetch ok=$ok reading=$r shown=${Weather.shown(context)}")
            done.finish()
        }
    }
}
