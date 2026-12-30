package com.hazem.itqan.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.hazem.itqan.R
import com.hazem.itqan.data.HijriDate
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.placeName
import com.hazem.itqan.salah.Events
import com.hazem.itqan.salah.Salah
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.localDigits
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The home screen widget: the Hijri date, the next prayer with a live countdown, and today's wird. Android counts the
 * countdown down itself; the widget is redrawn only at each prayer time and at midnight, by the same single alarm as the
 * reminders, so it costs no battery in between.
 */
class SalahWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        SalahWidget.update(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: android.os.Bundle) {
        SalahWidget.update(context, manager, id)
    }

    override fun onEnabled(context: Context) {
        SalahAlarms.schedule(context)
    }

    override fun onDisabled(context: Context) {
        SalahAlarms.schedule(context)
        runCatching { Weather.schedule(context) }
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

    /**
     * Draws the widget again when the app's language or the phone's has changed since it was last drawn, so a language
     * chosen in Itqan's settings or in the phone's reaches the widget at once, not at the next prayer.
     */
    fun updateIfLanguageChanged(context: Context) {
        if (!has(context)) return
        val now = context.resources.configuration.locales[0].toLanguageTag() + "|" +
            android.content.res.Resources.getSystem().configuration.locales[0].toLanguageTag()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString("drawnLang", null) == now) return
        prefs.edit().putString("drawnLang", now).apply()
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
        for (id in ids) update(context, manager, id)
        // Starts, keeps or stops the hourly weather read, and reads it now when the place changed (1.12.1).
        runCatching { Weather.schedule(context) }
    }

    /** The three layouts by size: 2x1/2x2 shows the next prayer; 4x2 adds the five times; 4x3 and up the wird. */
    enum class Size(val layout: Int) { SMALL(R.layout.widget_salah_small), MEDIUM(R.layout.widget_salah), LARGE(R.layout.widget_salah_large) }

    fun update(context: Context, manager: AppWidgetManager, id: Int) {
        val views = if (Build.VERSION.SDK_INT >= 31) {
            // Android 12+: the launcher picks the layout that fits as the reader resizes the widget, with no redraw.
            RemoteViews(
                mapOf(
                    SizeF(100f, 40f) to views(context, Size.SMALL),
                    SizeF(220f, 100f) to views(context, Size.MEDIUM),
                    SizeF(220f, 190f) to views(context, Size.LARGE),
                ),
            )
        } else {
            val o = manager.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
            views(context, if (w < 220) Size.SMALL else if (h >= 190) Size.LARGE else Size.MEDIUM)
        }
        manager.updateAppWidget(id, views)
    }

    /** The widget's views at one size, filled with the place's times now. Also used by the debug widget gallery. */
    fun views(context: Context, size: Size, now: Instant = Instant.now()): RemoteViews {
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val s = Store.get(context).current.settings.salah
        val v = RemoteViews(context.packageName, size.layout)
        // The launcher draws the clock and the countdown itself, in the phone's language, so with the app in Arabic and
        // the phone in English their digits came out Western beside the widget's Arabic ones (Hazem, Dec 30). Each has
        // a twin in a font of ours whose digits are always the app's: Arabic-Indic shapes for Arabic, Western for
        // English, whatever digits the launcher writes. The widget also takes the app's direction, not the phone's.
        val countdownId = if (arabic) R.id.widget_countdown else R.id.widget_countdown_latn
        v.setViewVisibility(R.id.widget_clock, if (arabic) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.widget_clock_latn, if (arabic) View.GONE else View.VISIBLE)
        v.setViewVisibility(if (arabic) R.id.widget_countdown_latn else R.id.widget_countdown, View.GONE)
        v.setInt(R.id.widget_root, "setLayoutDirection", if (arabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)
        val zone = Salah.zone(s)
        val today = now.atZone(zone).toLocalDate()
        v.setTextViewText(R.id.widget_hijri, localDigits(HijriDate.of(today).format(arabic), arabic))
        if (size != Size.SMALL) v.setTextViewText(R.id.widget_place, s.placeName(arabic))
        if (size == Size.LARGE) {
            val f = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", if (arabic) Locale("ar") else Locale.ENGLISH)
            v.setTextViewText(R.id.widget_greg, localDigits(today.format(f), arabic))
        }
        val next = Events.nextPrayer(s, now, SalahAlarms.isRamadan)
        if (next == null) {
            v.setTextViewText(R.id.widget_next_name, context.getString(R.string.widget_no_place))
            v.setTextViewTextSize(R.id.widget_next_name, TypedValue.COMPLEX_UNIT_SP, 15f)
            v.setViewVisibility(R.id.widget_next_time, View.GONE)
            v.setViewVisibility(countdownId, View.GONE)
            if (size != Size.SMALL) v.setViewVisibility(R.id.widget_next_label, View.GONE)
        } else {
            val (p, at) = next
            v.setTextViewText(R.id.widget_next_name, context.getString(Salah.NAMES[Salah.PRAYERS[p]]))
            v.setTextViewText(R.id.widget_next_time, SalahAlarms.timeText(context, at, zone, short = size == Size.SMALL))
            v.setViewVisibility(countdownId, View.VISIBLE)
            v.setChronometer(countdownId, SystemClock.elapsedRealtime() + (at.toEpochMilli() - now.toEpochMilli()), null, true)
            v.setChronometerCountDown(countdownId, true)
            if (size != Size.SMALL) {
                // The five times of the day the next prayer is on, with that prayer's cell filled.
                val lat = s.lat
                val lon = s.lon
                if (lat != null && lon != null) {
                    val date = at.atZone(zone).toLocalDate()
                    val t = Salah.times(lat, lon, date, Salah.method(s), s.hanafi, s.adjust, SalahAlarms.isRamadan(date))
                    Salah.PRAYERS.forEachIndexed { i, idx ->
                        v.setTextViewText(CELL_TIME[i], SalahAlarms.timeText(context, t[idx], zone, short = true))
                        val isNext = i == p
                        v.setInt(CELLS[i], "setBackgroundResource", if (isNext) R.drawable.widget_cell_next else 0)
                        textColor(context, v, CELL_NAME[i], if (isNext) R.color.wg_on_container else R.color.wg_muted)
                        textColor(context, v, CELL_TIME[i], if (isNext) R.color.wg_on_container else R.color.wg_text)
                    }
                }
            }
        }
        if (size == Size.LARGE) {
            val wird = wird(context)
            v.setTextViewText(R.id.widget_wird, if (wird != null) context.getString(R.string.widget_wird, wird) else context.getString(R.string.widget_wird_none))
            v.setOnClickPendingIntent(R.id.widget_wird_row, SalahAlarms.openIntent(context, "wird", 201))
        }
        weather(context, v, size, zone, now, arabic)
        v.setOnClickPendingIntent(R.id.widget_root, SalahAlarms.openIntent(context, "salah", 200))
        return v
    }

    /**
     * The weather now at the prayer place (1.12.1): the sky's icon and the temperature, and on the larger sizes the sky's
     * name. A reading older than two hours shows the time it was read; none, or one older than a day, hides it all, and
     * nothing else in the widget changes.
     */
    private fun weather(context: Context, v: RemoteViews, size: Size, zone: java.time.ZoneId, now: Instant, arabic: Boolean) {
        val r = Weather.shown(context, now.toEpochMilli())
        val old = r != null && now.toEpochMilli() - r.at > 2 * 3_600_000L
        // The small size has no room to say when an older reading was read, so it shows only a fresh one.
        if (r == null || (old && size == Size.SMALL)) {
            v.setViewVisibility(R.id.widget_wx, View.GONE)
            return
        }
        v.setViewVisibility(R.id.widget_wx, View.VISIBLE)
        v.setImageViewResource(R.id.widget_wx_icon, Weather.icon(r.code, r.day))
        val deg = Math.round(r.celsius).toInt()
        // A minus sign that stays on the left of the number in Arabic text too.
        val num = if (deg < 0) "\u2212" + localDigits((-deg).toString(), arabic) else localDigits(deg.toString(), arabic)
        v.setTextViewText(R.id.widget_wx_temp, "\u2066" + context.getString(R.string.weather_temp, num) + "\u2069")
        if (size != Size.SMALL) {
            val sky = context.getString(Weather.label(r.code))
            v.setTextViewText(
                R.id.widget_wx_sky,
                if (old) context.getString(R.string.weather_as_of, sky, SalahAlarms.timeText(context, Instant.ofEpochMilli(r.at), zone)) else sky,
            )
        }
        v.setContentDescription(R.id.widget_wx, context.getString(R.string.weather_temp, num) + " " + context.getString(Weather.label(r.code)))
    }

    /**
     * A text colour by resource. On Android 12+ the launcher looks the colour up when it draws, so the widget follows the
     * phone's Material You colours and dark mode as they change; before that the colour is fixed now.
     */
    private fun textColor(context: Context, v: RemoteViews, id: Int, color: Int) {
        if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(id, "setTextColor", color) else v.setTextColor(id, context.getColor(color))
    }

    private val CELLS = intArrayOf(R.id.widget_p0, R.id.widget_p1, R.id.widget_p2, R.id.widget_p3, R.id.widget_p4)
    private val CELL_NAME = intArrayOf(R.id.widget_p0_name, R.id.widget_p1_name, R.id.widget_p2_name, R.id.widget_p3_name, R.id.widget_p4_name)
    private val CELL_TIME = intArrayOf(R.id.widget_p0_time, R.id.widget_p1_time, R.id.widget_p2_time, R.id.widget_p3_time, R.id.widget_p4_time)
}
