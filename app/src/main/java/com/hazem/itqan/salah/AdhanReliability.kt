package com.hazem.itqan.salah

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import androidx.core.content.PackageManagerCompat
import androidx.core.content.UnusedAppRestrictionsConstants
import java.util.concurrent.TimeUnit

/**
 * The steps that keep the adhan and the prayer counter on time on this phone (1.12.1): Android's own settings, which
 * Itqan can read and open, and the maker's battery manager, which no app can read or switch, only open for the reader.
 * Only the steps this phone has are listed, each with whether it is done, missing, or can't be checked.
 */
object AdhanReliability {
    enum class State { DONE, MISSING, UNKNOWN }

    enum class Step {
        /** Itqan's notifications are allowed. */
        NOTIFICATIONS,
        /** The prayer alert and counter channels aren't turned off. */
        CHANNELS,
        /** Alarms at the exact minute (Android 12+). */
        EXACT,
        /** Left out of Android's battery saving. */
        BATTERY,
        /** Not restricted in the background from the app's battery page (Android 9+). */
        BACKGROUND,
        /** Not paused for being unused (Android 11+, and older phones through Google Play). */
        UNUSED,
        /** The maker's own battery manager: auto-start, app launch, never sleeping. */
        MAKER,
    }

    class Item(val step: Step, val state: State, val channel: String? = null)

    private val CHANNELS_CHECKED = listOf(SalahAlarms.CHANNEL_PRAYER_ADHAN, SalahAlarms.CHANNEL_PRAYER, PrayerCounter.CHANNEL)

    /** This phone's steps, as they stand now. Call off the main thread: the unused-app check can wait on Google Play. */
    fun check(context: Context): List<Item> {
        val out = ArrayList<Item>()
        val nm = NotificationManagerCompat.from(context)
        out += Item(Step.NOTIFICATIONS, if (nm.areNotificationsEnabled()) State.DONE else State.MISSING)
        if (Build.VERSION.SDK_INT >= 26 && nm.areNotificationsEnabled()) {
            val sys = context.getSystemService(NotificationManager::class.java)
            val off = CHANNELS_CHECKED.firstOrNull { id -> sys.getNotificationChannel(id)?.importance == NotificationManager.IMPORTANCE_NONE }
            out += Item(Step.CHANNELS, if (off == null) State.DONE else State.MISSING, off)
        }
        if (Build.VERSION.SDK_INT >= 31) out += Item(Step.EXACT, if (SalahAlarms.canExact(context)) State.DONE else State.MISSING)
        if (Build.VERSION.SDK_INT >= 23) out += Item(Step.BATTERY, if (SalahAlarms.unrestricted(context)) State.DONE else State.MISSING)
        if (Build.VERSION.SDK_INT >= 28) {
            val restricted = context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true
            out += Item(Step.BACKGROUND, if (restricted) State.MISSING else State.DONE)
        }
        val unused = runCatching { PackageManagerCompat.getUnusedAppRestrictionsStatus(context).get(3, TimeUnit.SECONDS) }.getOrNull()
        when (unused) {
            UnusedAppRestrictionsConstants.API_30_BACKPORT, UnusedAppRestrictionsConstants.API_30, UnusedAppRestrictionsConstants.API_31 ->
                out += Item(Step.UNUSED, State.MISSING)
            UnusedAppRestrictionsConstants.DISABLED -> out += Item(Step.UNUSED, State.DONE)
            else -> Unit
        }
        if (MakerBattery.maker() != null) out += Item(Step.MAKER, State.UNKNOWN)
        return out
    }

    /** True when every step that can be read is done. */
    fun allDone(items: List<Item>) = items.none { it.state == State.MISSING }

    /** Opens the screen for [item]: Android's own question where it has one, else the page where the reader turns it on. */
    fun open(context: Context, item: Item): Boolean {
        val pkg = context.packageName
        fun go(i: Intent) = runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        return when (item.step) {
            Step.NOTIFICATIONS -> Build.VERSION.SDK_INT >= 26 &&
                go(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)) || go(details)
            Step.CHANNELS -> Build.VERSION.SDK_INT >= 26 && go(
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, item.channel),
            ) || go(details)
            Step.EXACT -> Build.VERSION.SDK_INT >= 31 && go(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$pkg"))) || go(details)
            Step.BATTERY -> {
                SalahAlarms.askUnrestricted(context)
                true
            }
            Step.BACKGROUND -> go(details)
            Step.UNUSED -> go(IntentCompat.createManageUnusedAppRestrictionsIntent(context, pkg)) || go(details)
            Step.MAKER -> MakerBattery.open(context)
        }
    }
}
