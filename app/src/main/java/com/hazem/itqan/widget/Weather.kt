package com.hazem.itqan.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * The weather in the home screen widget (1.12.1): the temperature and the sky now at the Prayer page's place, from
 * Open-Meteo (open-meteo.com, free with no key for apps with no ads or subscription, data under CC BY 4.0). Only the place
 * rounded to two decimals (about a kilometre) is sent, and only while a widget is on the home screen and the reader
 * leaves "Weather in the widget" on. It is read about once an hour, when the phone has a connection; Android may run that
 * later to save battery. A failed read keeps the last one, which the widget shows with its time; prayer times never
 * depend on it.
 */
object Weather {
    private const val PREFS = "salah_widget"
    private const val WORK = "widget-weather"
    private const val NOW = "widget-weather-now"

    /** One reading: °C, the WMO weather code, day or night, when it was read and for which (rounded) place. */
    data class Reading(val celsius: Double, val code: Int, val day: Boolean, val at: Long, val lat: Double, val lon: Double)

    fun enabled(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("weather", true)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("weather", on).apply()
        schedule(context)
        SalahWidget.update(context)
    }

    /** Two decimals of a degree: about 1.1 km north to south, less east to west. */
    fun round(x: Double): Double = (x * 100).roundToInt() / 100.0

    /** The reading is for this place: the same to two decimals (kept as hundredths, so no rounding error creeps in). */
    private fun samePlace(r: Reading, lat: Double, lon: Double): Boolean =
        (r.lat * 100).roundToInt() == (lat * 100).roundToInt() && (r.lon * 100).roundToInt() == (lon * 100).roundToInt()

    fun last(context: Context): Reading? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.contains("wAt")) return null
        return Reading(
            p.getFloat("wTemp", 0f).toDouble(), p.getInt("wCode", 0), p.getBoolean("wDay", true), p.getLong("wAt", 0),
            p.getInt("wLat100", 0) / 100.0, p.getInt("wLon100", 0) / 100.0,
        )
    }

    /** The reading to show for the place set now, or null: none yet, another place, or older than a day. */
    fun shown(context: Context, now: Long = System.currentTimeMillis()): Reading? {
        if (!enabled(context)) return null
        val s = Store.get(context).current.settings.salah
        val lat = s.lat ?: return null
        val lon = s.lon ?: return null
        val r = last(context) ?: return null
        if (!samePlace(r, lat, lon)) return null
        if (now - r.at > 24 * 3_600_000L || r.at - now > 3_600_000L) return null
        return r
    }

    /**
     * Keeps the hourly read going while a widget is on the home screen with the weather on and a place set, and stops it
     * otherwise. Also asks for a read now when the place changed since the last one (or there is none yet).
     */
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        val s = Store.get(context).current.settings.salah
        if (!SalahWidget.has(context) || !enabled(context) || s.lat == null || s.lon == null) {
            wm.cancelUniqueWork(WORK)
            wm.cancelUniqueWork(NOW)
            return
        }
        val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        wm.enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WeatherWorker>(1, TimeUnit.HOURS, 15, TimeUnit.MINUTES).setConstraints(net).build(),
        )
        val r = last(context)
        if (r == null || !samePlace(r, s.lat, s.lon)) {
            wm.enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<WeatherWorker>().setConstraints(net).setInputData(workDataOf("now" to true)).build())
        }
    }

    fun save(context: Context, r: Reading) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putFloat("wTemp", r.celsius.toFloat()).putInt("wCode", r.code).putBoolean("wDay", r.day)
            .putLong("wAt", r.at).putInt("wLat100", (r.lat * 100).roundToInt()).putInt("wLon100", (r.lon * 100).roundToInt())
            .apply()
    }

    /** Reads the weather now and keeps it; false when it could not (no place, no connection, a bad answer). */
    suspend fun fetch(context: Context): Boolean = withContext(Dispatchers.IO) {
        val s = Store.get(context).current.settings.salah
        val lat = round(s.lat ?: return@withContext false)
        val lon = round(s.lon ?: return@withContext false)
        val url = URL(
            String.format(
                Locale.ROOT,
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code,is_day&timezone=GMT",
                lat, lon,
            ),
        )
        val c = url.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 15_000
            if (c.responseCode != 200) return@withContext false
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val cur = JSONObject(body).getJSONObject("current")
            val temp = cur.getDouble("temperature_2m")
            val code = cur.getInt("weather_code")
            if (temp.isNaN() || temp < -90 || temp > 70 || code !in 0..99) return@withContext false
            save(context, Reading(temp, code, cur.optInt("is_day", 1) == 1, System.currentTimeMillis(), lat, lon))
            true
        } catch (e: Exception) {
            false
        } finally {
            c.disconnect()
        }
    }

    /** The sky's name for a WMO weather code, as Open-Meteo's documentation lists them. */
    fun label(code: Int): Int = when (code) {
        0 -> R.string.weather_clear
        1 -> R.string.weather_mainly_clear
        2 -> R.string.weather_partly
        3 -> R.string.weather_overcast
        45, 48 -> R.string.weather_fog
        51, 53, 55 -> R.string.weather_drizzle
        56, 57 -> R.string.weather_freezing_drizzle
        61, 63, 65 -> R.string.weather_rain
        66, 67 -> R.string.weather_freezing_rain
        71, 73, 75, 77 -> R.string.weather_snow
        80, 81, 82 -> R.string.weather_showers
        85, 86 -> R.string.weather_snow_showers
        96, 99 -> R.string.weather_thunder_hail
        in 95..99 -> R.string.weather_thunder
        else -> R.string.weather_unknown
    }

    fun icon(code: Int, day: Boolean): Int = when (code) {
        0, 1 -> if (day) R.drawable.wx_sun else R.drawable.wx_moon
        2 -> if (day) R.drawable.wx_partly_day else R.drawable.wx_partly_night
        3 -> R.drawable.wx_cloud
        45, 48 -> R.drawable.wx_fog
        in 51..67, 80, 81, 82 -> R.drawable.wx_rain
        in 71..77, 85, 86 -> R.drawable.wx_snow
        in 95..99 -> R.drawable.wx_thunder
        else -> R.drawable.wx_cloud
    }
}

class WeatherWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ok = Weather.fetch(applicationContext)
        SalahWidget.update(applicationContext)
        // A periodic read just waits for the next hour; a read asked for now tries again a few times.
        return if (ok || runAttemptCount >= 3 || !inputData.getBoolean("now", false)) Result.success() else Result.retry()
    }
}
