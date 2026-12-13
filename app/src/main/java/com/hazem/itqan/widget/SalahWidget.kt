package com.hazem.itqan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.hazem.itqan.R
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.Store
import com.hazem.itqan.salah.Events
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.localDigits
import java.time.Instant
import java.time.LocalDate

/**
 * The home screen widget: the Hijri date, the next prayer with a live countdown, and today's wird. Android counts the
 * countdown down itself; the widget is redrawn only at each prayer time and at midnight, by the same single alarm as the
 * reminders, so it costs no battery in between.
 */
class SalahWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        SalahWidget.update(context)
    }

    override fun onEnabled(context: Context) {
        SalahAlarms.schedule(context)
    }

    override fun onDisabled(context: Context) {
        SalahAlarms.schedule(context)
    }
}

object SalahWidget {
    private const val PREFS = "salah_widget"

    fun has(context: Context): Boolean =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, SalahWidgetProvider::class.java)).isNotEmpty()

    /** Today's wird as the app last worked it out ("Al-Mulk · Ayahs 1–15"), for the widget and the reminder after Fajr. */
    fun wird(context: Context): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("wird", null)

    fun saveWird(context: Context, text: String?) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("wird", null) == text) return
        prefs.edit().putString("wird", text).apply()
        update(context)
    }

    /** Asks the launcher to add the widget (Android 8+, on launchers that allow it). */
    fun requestPin(context: Context): Boolean {
        val m = AppWidgetManager.getInstance(context)
        if (!m.isRequestPinAppWidgetSupported) return false
        return m.requestPinAppWidget(ComponentName(context, SalahWidgetProvider::class.java), null, null)
    }

    fun update(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, SalahWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val s = Store.get(context).current.settings.salah
        val v = RemoteViews(context.packageName, R.layout.widget_salah)
        v.setTextViewText(R.id.widget_hijri, localDigits(HijriDate.of(LocalDate.now()).format(arabic), arabic))
        val next = Events.nextPrayer(s, Instant.now(), SalahAlarms.isRamadan)
        if (next == null) {
            v.setTextViewText(R.id.widget_next, context.getString(R.string.widget_no_place))
            v.setViewVisibility(R.id.widget_countdown, View.GONE)
        } else {
            val (p, at) = next
            val name = context.getString(Salah.NAMES[Salah.PRAYERS[p]])
            v.setTextViewText(R.id.widget_next, context.getString(R.string.widget_next, name, SalahAlarms.timeText(context, at, Salah.zone(s))))
            v.setViewVisibility(R.id.widget_countdown, View.VISIBLE)
            val left = at.toEpochMilli() - System.currentTimeMillis()
            v.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + left, null, true)
            v.setChronometerCountDown(R.id.widget_countdown, true)
        }
        val wird = wird(context)
        v.setTextViewText(R.id.widget_wird, if (wird != null) context.getString(R.string.widget_wird, wird) else context.getString(R.string.widget_wird_none))
        v.setOnClickPendingIntent(R.id.widget_root, SalahAlarms.openIntent(context, "salah", 200))
        manager.updateAppWidget(ids, v)
    }
}
