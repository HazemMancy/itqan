package com.hazem.itqan.salah

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * The phone's approximate place: at the first opening once allowed ([firstPlace]), or when the reader asks for it. Only the coarse location permission is used: a
 * city-level fix is all prayer times and the qibla need. Nothing is kept but the result, and nothing leaves the phone.
 */
object Locate {
    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun enabled(context: Context): Boolean =
        LocationManagerCompat.isLocationEnabled(context.getSystemService(Context.LOCATION_SERVICE) as LocationManager)

    private fun providers(lm: LocationManager): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= 31 && lm.allProviders.contains(LocationManager.FUSED_PROVIDER)) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
    }.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }

    /**
     * The newest place the phone already knows, from any provider, if it is from the past [maxAgeMs]: no waiting at
     * all, so the times show at once. Six hours: a city-level place rarely changes faster than that.
     */
    @SuppressLint("MissingPermission")
    fun lastKnown(context: Context, maxAgeMs: Long = 6 * 3_600_000L): Location? {
        if (!allowed(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return providers(lm).mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .filter { System.currentTimeMillis() - it.time in 0..maxAgeMs }
            .maxByOrNull { it.time }
    }

    /**
     * A fresh fix from whichever provider answers first (all are asked at once), or null after [timeoutMs]. 1.3.0 asked
     * them one after another, each with 20 s to answer, which made "Use my location" slow.
     */
    @SuppressLint("MissingPermission")
    suspend fun fresh(context: Context, timeoutMs: Long = 12_000): Location? {
        if (!allowed(context)) return null
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val ps = providers(lm)
        if (ps.isEmpty()) return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val signals = ps.map { CancellationSignal() }
                cont.invokeOnCancellation { signals.forEach { it.cancel() } }
                var nulls = 0
                ps.forEachIndexed { i, p ->
                    runCatching {
                        LocationManagerCompat.getCurrentLocation(lm, p, signals[i], ContextCompat.getMainExecutor(context)) { loc ->
                            if (!cont.isActive) return@getCurrentLocation
                            if (loc != null) {
                                signals.forEach { it.cancel() }
                                cont.resume(loc)
                            } else if (++nulls == ps.size) cont.resume(null)
                        }
                    }.onFailure { if (cont.isActive && ++nulls == ps.size) cont.resume(null) }
                }
            }
        }
    }

    private val looking = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * From 1.18.0 (Hazem, Jan 1): with no place set yet and the location allowed, the phone's approximate place becomes
     * the prayer place by itself, and the times, the counter and the adhan start from it, as they are set. Without a fix
     * (the phone's location off, or none found in time) it is tried again each time Itqan opens. A place already set is
     * never touched, and neither is any switch.
     */
    suspend fun firstPlace(context: Context) {
        val store = com.hazem.itqan.data.Store.get(context)
        if (store.current.settings.salah.lat != null || !allowed(context) || !looking.compareAndSet(false, true)) return
        try {
            // A phone just asked may need a moment before its first fix: a few tries, over about three minutes.
            val until = android.os.SystemClock.elapsedRealtime() + 180_000
            while (allowed(context) && store.current.settings.salah.lat == null) {
                val quick = lastKnown(context)
                if (quick != null) setFirst(context, store, quick)
                val fresh = fresh(context, if (quick != null) 20_000 else 40_000)
                if (fresh != null && (quick == null || fresh.distanceTo(quick) > 1_000)) setFirst(context, store, fresh, quick)
                if (quick != null || fresh != null) break
                if (android.os.SystemClock.elapsedRealtime() > until) {
                    android.util.Log.i("ItqanLocate", "no first place yet")
                    break
                }
                kotlinx.coroutines.delay(5_000)
            }
        } finally {
            looking.set(false)
        }
    }

    /** Sets the place while none is set, or while it is still [instead]: a city picked meanwhile stays. */
    private suspend fun setFirst(context: Context, store: com.hazem.itqan.data.Store, loc: Location, instead: Location? = null) {
        val city = Cities.nearest(Cities.all(context), loc.latitude, loc.longitude)
        val country = city?.country ?: runCatching { android.icu.util.TimeZone.getRegion(java.util.TimeZone.getDefault().id) }.getOrDefault("")
        val arabic = context.resources.configuration.locales[0].language == "ar"
        store.updateSettings { st ->
            val c = st.salah
            if (if (instead == null) c.lat != null else !c.fromGps || c.lat != instead.latitude || c.lon != instead.longitude) st
            else st.copy(salah = c.copy(
                lat = loc.latitude, lon = loc.longitude, fromGps = true, cityTz = null, country = country,
                place = city?.label(arabic) ?: "%.3f, %.3f".format(java.util.Locale.ROOT, loc.latitude, loc.longitude),
                placeAr = city?.label(true) ?: "", placeEn = city?.label(false) ?: "",
            ))
        }
        android.util.Log.i("ItqanLocate", "first place set")
        SalahAlarms.schedule(context)
        com.hazem.itqan.widget.SalahWidget.update(context)
    }

    private var lastFollow = 0L

    /**
     * When the place comes from the phone's location: each time Itqan opens (at most every half hour), the phone's
     * newest place; if it is more than 5 km from the place the times are set for, the place moves there and the
     * reminders are set again. A place picked from the list of cities is left as it is.
     */
    suspend fun followPhone(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastFollow < 30 * 60_000L) return
        val store = com.hazem.itqan.data.Store.get(context)
        val s = store.current.settings.salah
        if (!s.fromGps || s.lat == null || s.lon == null || !allowed(context) || !enabled(context)) return
        lastFollow = now
        val loc = lastKnown(context, 30 * 60_000L) ?: fresh(context, 15_000) ?: return
        val was = Location("itqan").apply { latitude = s.lat; longitude = s.lon }
        if (loc.distanceTo(was) <= 5_000f) return
        val city = Cities.nearest(Cities.all(context), loc.latitude, loc.longitude)
        val arabic = context.resources.configuration.locales[0].language == "ar"
        store.updateSettings { st ->
            val c = st.salah
            if (!c.fromGps) st else st.copy(salah = c.copy(
                lat = loc.latitude, lon = loc.longitude, cityTz = null, country = city?.country ?: c.country,
                place = city?.label(arabic) ?: "%.3f, %.3f".format(java.util.Locale.ROOT, loc.latitude, loc.longitude),
                placeAr = city?.label(true) ?: "", placeEn = city?.label(false) ?: "",
            ))
        }
        android.util.Log.i("ItqanLocate", "place followed the phone (moved ${(loc.distanceTo(was) / 1000).toInt()} km)")
        SalahAlarms.schedule(context)
    }
}
