package com.hazem.itqan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import com.hazem.itqan.salah.Events
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.localDigits
import java.time.Instant
import java.util.Locale

/** The lock screen widget's provider (see [LockWidget]). */
class LockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        LockWidget.update(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        LockWidget.update(context, manager, id)
    }

    override fun onEnabled(context: Context) {
        SalahAlarms.schedule(context)
    }

    override fun onDisabled(context: Context) {
        SalahAlarms.schedule(context)
    }
}

/**
 * The next prayer on the lock screen (after 1.16.0, Hazem, Dec 30): its name, its adhan time and the time left, in 1x1
 * and 2x1. On Samsung's One UI it is offered in the lock screen's own widget list (Wallpaper and style, then the widget
 * box under the clock), in one colour: it draws white on nothing, and One UI paints it in the lock screen clock's colour.
 * Android's own lock screen widgets (from Android 16 on the phones that have them) list it too; there it gets a dark
 * glass of its own, since nothing recolours it. Every word and digit is in the app's language, as on the home widget.
 *
 * It is drawn again with the home widget (at each prayer, at a change of place, settings or language, and each minute
 * while the time left is written by the app in its own digits), so it needs no updates of its own.
 */
object LockWidget {
    fun has(context: Context): Boolean = ids(context).isNotEmpty()

    private fun ids(context: Context): IntArray = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, LockWidgetProvider::class.java))
    }.getOrDefault(IntArray(0))

    fun update(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        for (id in ids(context)) runCatching { update(context, manager, id) }
    }

    fun update(context: Context, manager: AppWidgetManager, id: Int) {
        // Android's own lock screen (keyguard) draws widgets as they are; Samsung's lock screen asks for one colour.
        val keyguard = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_HOST_CATEGORY, -1) == AppWidgetProviderInfoKeyguard
        val views = if (Build.VERSION.SDK_INT >= 31) {
            RemoteViews(mapOf(SizeF(40f, 40f) to views(context, tiny = true, keyguard), SizeF(110f, 40f) to views(context, tiny = false, keyguard)))
        } else {
            val w = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 120)
            views(context, tiny = w < 110, keyguard)
        }
        manager.updateAppWidget(id, views)
    }

    private const val AppWidgetProviderInfoKeyguard = 2 // AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD

    /** The widget's views: 1x1 ([tiny]) or 2x1, white text, on a dark glass only on Android's own lock screen ([keyguard]). */
    fun views(context: Context, tiny: Boolean, keyguard: Boolean = false, now: Instant = Instant.now(), layout: Int? = null, joined: Boolean = true): RemoteViews {
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val s = Store.get(context).current.settings.salah
        val v = RemoteViews(context.packageName, layout ?: if (tiny) R.layout.widget_lock_tiny else R.layout.widget_lock_small)
        v.setInt(R.id.lock_root, "setLayoutDirection", if (arabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)
        // One UI's lock screen paints the widget in its clock's colour on a glass of its own (Hazem likes it as it is,
        // Dec 30): white on nothing there. Android's own lock screen paints nothing, so there it gets a dark glass.
        v.setInt(R.id.lock_root, "setBackgroundResource", if (keyguard) R.drawable.widget_glass_dark else 0)
        v.setOnClickPendingIntent(R.id.lock_root, SalahAlarms.openIntent(context, "salah", 210))
        val next = Events.nextPrayer(s, now, SalahAlarms.isRamadan)
        // Every view either branch changes is set in both (a launcher applies an update on top of what it shows).
        if (next == null) {
            v.setTextViewText(R.id.lock_name, context.getString(R.string.widget_no_place))
            v.setViewVisibility(R.id.lock_countdown, View.GONE)
            v.setViewVisibility(R.id.lock_countdown_own, View.GONE)
            if (!tiny) v.setViewVisibility(R.id.lock_time, View.GONE)
            return v
        }
        val (p, at) = next
        val zone = Salah.zone(s)
        val name = context.getString(Salah.nameOn(Salah.PRAYERS[p], at.atZone(zone).toLocalDate(), short = tiny))
        v.setTextViewText(R.id.lock_name, name)
        val time = SalahAlarms.timeText(context, at, zone)
        if (!tiny && !joined) {
            v.setViewVisibility(R.id.lock_time, View.VISIBLE)
            v.setTextViewText(R.id.lock_time, time)
        }
        // 2x1: the adhan time and the time left in one line written whole ("14:46 · in 1:29"), so its parts never drift
        // apart; 1x1: the time left alone.
        val inWord = context.getString(R.string.widget_lock_in) + " "
        val prefix = when { tiny -> ""; joined -> "$time · $inWord"; else -> inWord }
        // The time left: Android's own countdown when the phone writes the app's digits, else the app's own, each minute.
        val own = SalahWidget.ownDigits(context)
        v.setViewVisibility(R.id.lock_countdown, if (own) View.GONE else View.VISIBLE)
        v.setViewVisibility(R.id.lock_countdown_own, if (own) View.VISIBLE else View.GONE)
        if (own) {
            val mins = ((at.toEpochMilli() - now.toEpochMilli() + 59_999) / 60_000).coerceAtLeast(0)
            v.setTextViewText(R.id.lock_countdown_own, prefix + localDigits("%d:%02d".format(Locale.ROOT, mins / 60, mins % 60), arabic))
        } else {
            v.setChronometer(R.id.lock_countdown, SystemClock.elapsedRealtime() + (at.toEpochMilli() - now.toEpochMilli()), if (tiny) null else "$prefix%s", true)
            v.setChronometerCountDown(R.id.lock_countdown, true)
        }
        v.setContentDescription(R.id.lock_root, listOf(name, SalahAlarms.timeText(context, at, zone)).joinToString(" "))
        return v
    }
}
