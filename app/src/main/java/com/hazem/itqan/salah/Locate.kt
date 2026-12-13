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
 * The phone's approximate place, once, when the reader asks for it. Only the coarse location permission is used: a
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
}
