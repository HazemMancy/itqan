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

    override fun onDeleted(context: Context, ids: IntArray) {
        ids.forEach { SalahWidget.forget(context, it) }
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
        if (!has(context) && !LockWidget.has(context)) return
        val now = context.resources.configuration.locales[0].toLanguageTag() + "|" + phoneLocale(context).toLanguageTag()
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
        // The lock screen widget is drawn with it, at the same moments.
        runCatching { LockWidget.update(context) }
        runCatching { scheduleTick(context) }
        // Starts, keeps or stops the hourly weather read, and reads it now when the place changed (1.12.1).
        runCatching { Weather.schedule(context) }
    }

    /**
     * The layouts by size, after the design Hazem approved (Dec 30): 2x1/2x2 the next prayer; 4x2 ([COMPACT], about 180 dp
     * high on One UI) the Hijri date, place, weather and clock, then the next prayer's name, its countdown, the day bar
     * and the five times; 4x3 adds the Gregorian date and the "next prayer" label at the design's sizes; 4x4 and up the
     * wird and the adhkar; a 4x2 too short for the five times ([SHORT]) leaves them out. Each is used from the height it
     * shows whole at, measured on the phone ([needs]).
     */
    enum class Size(val layout: Int) { MINI(R.layout.widget_salah_small), SMALL(R.layout.widget_salah_small), SHORT(R.layout.widget_salah_compact), COMPACT(R.layout.widget_salah_compact), MEDIUM(R.layout.widget_salah), LARGE(R.layout.widget_salah_large);
        /** The 2x1 and 2x2 layout. */
        val small get() = this == MINI || this == SMALL
    }

    fun update(context: Context, manager: AppWidgetManager, id: Int) {
        val look = lookSet(context, id)
        val views = if (Build.VERSION.SDK_INT >= 31) {
            // Android 12+: the launcher picks the layout that fits as the reader resizes the widget, with no redraw.
            RemoteViews(
                mapOf(
                    SizeF(100f, 40f) to views(context, Size.MINI, lookOverride = look),
                    SizeF(100f, needs(context, Size.SMALL)) to views(context, Size.SMALL, lookOverride = look),
                    SizeF(220f, needs(context, Size.SHORT)) to views(context, Size.SHORT, lookOverride = look),
                    SizeF(220f, needs(context, Size.COMPACT)) to views(context, Size.COMPACT, lookOverride = look),
                    SizeF(220f, needs(context, Size.MEDIUM)) to views(context, Size.MEDIUM, lookOverride = look),
                    SizeF(220f, needs(context, Size.LARGE)) to views(context, Size.LARGE, lookOverride = look),
                ),
            )
        } else {
            val o = manager.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
            views(context, sizeFor(context, w, h), lookOverride = look)
        }
        manager.updateAppWidget(id, views)
    }

    /** The layout for a widget [w] by [h] dp, as the launcher picks it on Android 12+. */
    fun sizeFor(context: Context, w: Int, h: Int): Size =
        if (w < 220 || h < needs(context, Size.SHORT)) (if (h >= needs(context, Size.SMALL)) Size.SMALL else Size.MINI)
        else listOf(Size.LARGE, Size.MEDIUM, Size.COMPACT).firstOrNull { h >= needs(context, it) } ?: Size.SHORT

    private val needed = java.util.concurrent.ConcurrentHashMap<String, Float>()

    /**
     * The height (dp) layout [size] needs to show whole, measured on this phone: Arabic text is taller in some fonts than
     * others, and the reader's text size changes it too, so each layout is drawn once here (at a 4x2 widget's width) and
     * measured, and the launcher is told to use it only from that height on. Hazem's 4x2 on One UI (about 190 dp high)
     * got a layout that needed more, cut off at the top and bottom.
     */
    fun needs(context: Context, size: Size): Float {
        val conf = context.resources.configuration
        val key = "${size.name}|${conf.fontScale}|${conf.densityDpi}|${conf.locales[0]}|${phoneLocale(context)}"
        return needed.getOrPut(key) {
            runCatching {
                val parent = android.widget.FrameLayout(context)
                val view = views(context, size).apply(context.applicationContext, parent)
                val dm = context.resources.displayMetrics
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(((if (size.small) 160f else WIDTH_DP) * dm.density).toInt(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                )
                view.measuredHeight / dm.density + 2f
            }.getOrElse { FALLBACK_DP[size.ordinal] }
        }
    }

    /** The width the layouts are measured at: a 4x2 widget's on most phones. */
    private const val WIDTH_DP = 320f
    /** The heights when a layout can't be measured (as measured on the emulator in 1.16.0). */
    private val FALLBACK_DP = floatArrayOf(80f, 143f, 135f, 180f, 285f, 390f)

    /** The three looks (1.16.0): glass in the wallpaper's colours (Android 12+), dark glass and light glass. */
    enum class Look { YOU, DARK, LIGHT }

    /** The phone's own light or dark mode (the app's theme choice doesn't reach the launcher). */
    private fun phoneNight(): Boolean =
        android.content.res.Resources.getSystem().configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    /** The look set for widget [id] in its own settings ([WidgetConfigActivity]), or null to follow the prayer settings. */
    private fun lookSet(context: Context, id: Int): Look? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("look_$id", null)?.let { k -> Look.entries.firstOrNull { it.name == k } }
            ?.takeIf { it != Look.YOU || Build.VERSION.SDK_INT >= 31 }

    /** Widget [id]'s look as it shows now. */
    fun lookFor(context: Context, id: Int): Look = lookSet(context, id) ?: look(Store.get(context).current.settings.salah)

    fun setLookFor(context: Context, id: Int, look: Look) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("look_$id", look.name).apply()
    }

    fun forget(context: Context, id: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove("look_$id").apply()
    }

    fun look(s: com.hazem.itqan.data.SalahSettings): Look = when (s.widgetLook) {
        "dark" -> Look.DARK
        "light" -> Look.LIGHT
        else -> if (Build.VERSION.SDK_INT >= 31) Look.YOU else if (phoneNight()) Look.DARK else Look.LIGHT
    }

    private enum class Role(val res: Int) { TEXT(R.color.wgy_text), MUTED(R.color.wgy_muted), ACCENT(R.color.wgy_accent), GOLD(R.color.wgy_gold) }

    /**
     * A look's colours. The wallpaper look's are Android's own colour resources, which the launcher looks up as it draws
     * (so they follow the wallpaper and the phone's mode as they change); the glass looks' are fixed.
     */
    private class Pal(val look: Look, context: Context) {
        val dynamic = look == Look.YOU && Build.VERSION.SDK_INT >= 31
        val bg = when (look) { Look.DARK -> R.drawable.widget_glass_dark; Look.LIGHT -> R.drawable.widget_glass_light; Look.YOU -> R.drawable.widget_glass_you }
        val card = when (look) { Look.DARK -> R.drawable.widget_glass_card_dark; Look.LIGHT -> R.drawable.widget_glass_card_light; Look.YOU -> R.drawable.widget_glass_card_you }
        private val themed: Context = run {
            val conf = android.content.res.Configuration(context.resources.configuration)
            conf.uiMode = (conf.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                (if (phoneNight()) android.content.res.Configuration.UI_MODE_NIGHT_YES else android.content.res.Configuration.UI_MODE_NIGHT_NO)
            context.createConfigurationContext(conf)
        }
        fun int(role: Role): Int = when (look) {
            Look.DARK -> when (role) { Role.TEXT -> 0xFFF2ECDE.toInt(); Role.MUTED -> 0xFFBAC4BC.toInt(); else -> 0xFFE2BE63.toInt() }
            Look.LIGHT -> when (role) { Role.TEXT -> 0xFF16221C.toInt(); Role.MUTED -> 0xFF54665C.toInt(); Role.ACCENT -> 0xFF17664B.toInt(); Role.GOLD -> 0xFFB08828.toInt() }
            Look.YOU -> themed.getColor(role.res)
        }
        fun text(v: RemoteViews, id: Int, role: Role) {
            if (dynamic) v.setColorStateList(id, "setTextColor", role.res) else v.setTextColor(id, int(role))
        }
        fun tint(v: RemoteViews, id: Int, role: Role) {
            // From Android 12 every look tints the same way (a colour filter left by one look would hide another's tint
            // when the launcher applies an update on top of the views it shows).
            when {
                dynamic -> v.setColorStateList(id, "setImageTintList", role.res)
                Build.VERSION.SDK_INT >= 31 -> v.setColorStateList(id, "setImageTintList", android.content.res.ColorStateList.valueOf(int(role)))
                else -> v.setInt(id, "setColorFilter", int(role))
            }
        }
    }

    /**
     * Whether the widget writes the clock and the countdown itself. The launcher draws a TextClock and a Chronometer
     * with the phone's language, so their digits are the phone's: with the app in Arabic and the phone in English they
     * came out Western beside the widget's Arabic ones (Hazem, Dec 30). When the phone's digits differ from the app's,
     * the widget writes both in the app's digits, each minute ([tick]), with the countdown in hours and minutes.
     */
    fun ownDigits(context: Context): Boolean {
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val phone = phoneLocale(context)
        val phoneArabic = java.text.DecimalFormatSymbols.getInstance(phone).zeroDigit == '\u0660'
        return arabic != phoneArabic
    }

    /**
     * The phone's own language, which the launcher and the shade write in. From Android 13 an app with a language of its
     * own sees it everywhere in its process, Resources.getSystem() included, so the phone's is asked of Android.
     */
    fun phoneLocale(context: Context): Locale =
        (if (Build.VERSION.SDK_INT >= 33) runCatching { context.getSystemService(android.app.LocaleManager::class.java).systemLocales[0] }.getOrNull() else null)
            ?: android.content.res.Resources.getSystem().configuration.locales[0]

    /** The widget's views at one size, filled with the place's times now. Also used by the debug widget gallery. */
    fun views(context: Context, size: Size, now: Instant = Instant.now(), lookOverride: Look? = null): RemoteViews {
        val arabic = context.resources.configuration.locales[0].language == "ar"
        val s = Store.get(context).current.settings.salah
        val v = RemoteViews(context.packageName, size.layout)
        val pal = Pal(lookOverride ?: look(s), context)
        val own = ownDigits(context)
        // The widget takes the app's direction and every word from the app, never the phone's (the launcher would
        // otherwise read the layout's words and direction in the phone's language).
        v.setInt(R.id.widget_root, "setLayoutDirection", if (arabic) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)
        v.setInt(R.id.widget_root, "setBackgroundResource", pal.bg)
        val zone = Salah.zone(s)
        val today = now.atZone(zone).toLocalDate()
        v.setTextViewText(R.id.widget_hijri, localDigits(HijriDate.of(today).format(arabic), arabic))
        pal.text(v, R.id.widget_hijri, if (size.small) Role.MUTED else Role.ACCENT)
        if (!size.small) {
            v.setTextViewText(R.id.widget_place, s.placeName(arabic))
            pal.text(v, R.id.widget_place, Role.MUTED)
            v.setInt(R.id.widget_next_card, "setBackgroundResource", pal.card)
            v.setTextViewText(R.id.widget_next_label, context.getString(R.string.salah_next))
            pal.text(v, R.id.widget_next_label, Role.MUTED)
        }
        if (size == Size.MEDIUM || size == Size.LARGE) {
            val f = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", if (arabic) Locale("ar") else Locale.ENGLISH)
            v.setTextViewText(R.id.widget_greg, localDigits(today.format(f), arabic))
            pal.text(v, R.id.widget_greg, Role.MUTED)
        }
        clock(context, v, own, now, zone, arabic, pal)
        // A 2x1 (as on a lock screen, Samsung's LockStar among them) has room for the next prayer alone.
        if (size.small) for (id in intArrayOf(R.id.widget_top, R.id.widget_hijri)) v.setViewVisibility(id, if (size == Size.MINI) View.GONE else View.VISIBLE)
        val next = Events.nextPrayer(s, now, SalahAlarms.isRamadan)
        pal.text(v, R.id.widget_next_time, Role.MUTED)
        // Every view either branch hides is set in both: a launcher applies a new update on top of the views it already
        // shows (same layout), so a view hidden once stays hidden unless shown again. Hazem's widget kept "open Itqan and
        // set your place" in place of the next prayer, with no day bar, from a draw made before the app's data was read.
        if (next == null) {
            v.setTextViewText(R.id.widget_next_name, context.getString(R.string.widget_no_place))
            v.setViewVisibility(R.id.widget_next_name, View.VISIBLE)
            pal.text(v, R.id.widget_next_name, Role.TEXT)
            v.setViewVisibility(R.id.widget_name_img, View.GONE)
            v.setViewVisibility(R.id.widget_next_time, View.GONE)
            v.setViewVisibility(R.id.widget_countdown, View.GONE)
            v.setViewVisibility(R.id.widget_countdown_own, View.GONE)
            if (!size.small) {
                v.setViewVisibility(R.id.widget_next_label, View.GONE)
                v.setViewVisibility(R.id.widget_bar_box, View.GONE)
                v.setViewVisibility(R.id.widget_cells, View.GONE)
            }
        } else {
            val (p, at) = next
            v.setViewVisibility(R.id.widget_next_name, View.GONE)
            v.setViewVisibility(R.id.widget_name_img, View.VISIBLE)
            v.setViewVisibility(R.id.widget_next_time, View.VISIBLE)
            if (!size.small) {
                v.setViewVisibility(R.id.widget_next_label, if (size == Size.COMPACT || size == Size.SHORT) View.GONE else View.VISIBLE)
                v.setViewVisibility(R.id.widget_bar_box, if (s.lat != null && s.lon != null) View.VISIBLE else View.GONE)
                // A 4x2 too short for the five times ([SHORT]) gives up the five times, never the name, countdown or day bar.
                v.setViewVisibility(R.id.widget_cells, if (s.lat != null && s.lon != null && size != Size.SHORT) View.VISIBLE else View.GONE)
            }
            val name = context.getString(Salah.NAMES[Salah.PRAYERS[p]])
            // The prayer's name in Amiri's naskh, drawn by the app (a launcher can't use an app's own font).
            // Drawn white and tinted by the launcher, so with the wallpaper look it takes a new wallpaper's colour at once
            // (a colour drawn into the picture stayed the old one until the next update).
            v.setImageViewBitmap(R.id.widget_name_img, nameBitmap(context, name, NAME_DP[size.ordinal], android.graphics.Color.WHITE))
            pal.tint(v, R.id.widget_name_img, Role.TEXT)
            v.setContentDescription(R.id.widget_name_img, name)
            v.setTextViewText(R.id.widget_next_time, SalahAlarms.timeText(context, at, zone, short = size.small))
            countdown(context, v, own, at, now, arabic, pal)
            if (!size.small) {
                // The five times of the day the next prayer is on, the next one in the accent colour, and the day bar.
                val lat = s.lat
                val lon = s.lon
                if (lat != null && lon != null) {
                    val date = at.atZone(zone).toLocalDate()
                    val t = Salah.times(lat, lon, date, Salah.method(s), s.hanafi, s.adjust, SalahAlarms.isRamadan(date))
                    Salah.PRAYERS.forEachIndexed { i, idx ->
                        v.setTextViewText(CELL_NAME[i], context.getString(Salah.NAMES[idx]))
                        v.setTextViewText(CELL_TIME[i], SalahAlarms.timeText(context, t[idx], zone, short = true))
                        val isNext = i == p
                        pal.text(v, CELL_NAME[i], if (isNext) Role.ACCENT else Role.MUTED)
                        pal.text(v, CELL_TIME[i], if (isNext) Role.ACCENT else Role.TEXT)
                    }
                    val (part, fraction) = dayPart(s, now, lat, lon, zone)
                    v.setImageViewBitmap(R.id.widget_bar_track, barBitmap(context, part, fraction, arabic, fill = false))
                    v.setImageViewBitmap(R.id.widget_bar_fill, barBitmap(context, part, fraction, arabic, fill = true))
                    pal.tint(v, R.id.widget_bar_track, Role.MUTED)
                    pal.tint(v, R.id.widget_bar_fill, Role.GOLD)
                }
            }
        }
        if (size == Size.LARGE) rows(context, v, s, now, zone, pal)
        weather(context, v, size, zone, now, arabic)
        pal.tint(v, R.id.widget_wx_icon, Role.GOLD)
        pal.text(v, R.id.widget_wx_temp, Role.TEXT)
        if (!size.small) pal.text(v, R.id.widget_wx_sky, Role.MUTED)
        v.setOnClickPendingIntent(R.id.widget_root, SalahAlarms.openIntent(context, "salah", 200))
        return v
    }

    private val NAME_DP = intArrayOf(30, 32, 36, 36, 42, 46)

    /** The clock: the launcher's own, or written by the widget in the app's digits ([ownDigits]). */
    private fun clock(context: Context, v: RemoteViews, own: Boolean, now: Instant, zone: java.time.ZoneId, arabic: Boolean, pal: Pal) {
        v.setViewVisibility(R.id.widget_clock, if (own) View.GONE else View.VISIBLE)
        v.setViewVisibility(R.id.widget_clock_own, if (own) View.VISIBLE else View.GONE)
        pal.text(v, R.id.widget_clock, Role.TEXT)
        pal.text(v, R.id.widget_clock_own, Role.TEXT)
        if (own) {
            val h24 = android.text.format.DateFormat.is24HourFormat(context)
            val f = DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm", Locale.ENGLISH)
            v.setTextViewText(R.id.widget_clock_own, localDigits(now.atZone(java.time.ZoneId.systemDefault()).format(f), arabic))
        }
    }

    /** The countdown to [at]: Android's own, counting the seconds, or the widget's, in hours and minutes ([ownDigits]). */
    private fun countdown(context: Context, v: RemoteViews, own: Boolean, at: Instant, now: Instant, arabic: Boolean, pal: Pal) {
        v.setViewVisibility(R.id.widget_countdown, if (own) View.GONE else View.VISIBLE)
        v.setViewVisibility(R.id.widget_countdown_own, if (own) View.VISIBLE else View.GONE)
        pal.text(v, R.id.widget_countdown, Role.GOLD)
        pal.text(v, R.id.widget_countdown_own, Role.GOLD)
        if (own) {
            // Rounded up, so it never shows 0:00 before the adhan.
            val mins = ((at.toEpochMilli() - now.toEpochMilli() + 59_999) / 60_000).coerceAtLeast(0)
            v.setTextViewText(R.id.widget_countdown_own, localDigits("%d:%02d".format(Locale.ROOT, mins / 60, mins % 60), arabic))
        } else {
            v.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + (at.toEpochMilli() - now.toEpochMilli()), null, true)
            v.setChronometerCountDown(R.id.widget_countdown, true)
        }
    }

    /**
     * The part of the day now (0 from Fajr to Dhuhr ... 4 from Isha to the next Fajr) and how far into it, for the day bar.
     */
    internal fun dayPart(s: com.hazem.itqan.data.SalahSettings, now: Instant, lat: Double, lon: Double, zone: java.time.ZoneId): Pair<Int, Float> {
        val date = now.atZone(zone).toLocalDate()
        fun day(d: java.time.LocalDate) = Salah.times(lat, lon, d, Salah.method(s), s.hanafi, s.adjust, SalahAlarms.isRamadan(d))
        val t = day(date)
        val marks = Salah.PRAYERS.map { t[it] }
        if (now.isBefore(marks[0])) {
            val isha = day(date.minusDays(1))[Salah.PRAYERS[4]]
            return 4 to frac(isha, marks[0], now)
        }
        for (i in 0 until 4) if (now.isBefore(marks[i + 1])) return i to frac(marks[i], marks[i + 1], now)
        return 4 to frac(marks[4], day(date.plusDays(1))[Salah.PRAYERS[0]], now)
    }

    private fun frac(a: Instant, b: Instant, now: Instant): Float =
        ((now.toEpochMilli() - a.toEpochMilli()).toFloat() / (b.toEpochMilli() - a.toEpochMilli()).coerceAtLeast(1)).coerceIn(0f, 1f)

    private fun dp(context: Context, v: Float) = v * context.resources.displayMetrics.density

    /** The prayer's name in Amiri (in the app), cut to its ink, [heightDp] high. */
    private fun nameBitmap(context: Context, text: String, heightDp: Int, color: Int): android.graphics.Bitmap {
        val h = dp(context, heightDp.toFloat()).toInt().coerceAtLeast(8)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.amiri_quran)
            this.color = color
            textSize = h.toFloat()
        }
        val r = android.graphics.Rect()
        paint.getTextBounds(text, 0, text.length, r)
        // The size that makes the ink as high as the space for it.
        paint.textSize = paint.textSize * h / r.height().coerceAtLeast(1)
        paint.getTextBounds(text, 0, text.length, r)
        val pad = dp(context, 2f).toInt()
        val bmp = android.graphics.Bitmap.createBitmap((r.width() + 2 * pad).coerceAtLeast(1), h, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(bmp).drawText(text, (pad - r.left).toFloat(), (-r.top).toFloat(), paint)
        return bmp
    }

    /**
     * The day bar: one part for each prayer's time, filled up to now, Fajr's at the start (the right in Arabic). Two white
     * masks, the track ([fill] false, faint) and what is filled with its knob, each tinted as the launcher draws it.
     */
    private fun barBitmap(context: Context, part: Int, fraction: Float, arabic: Boolean, fill: Boolean): android.graphics.Bitmap {
        val w = dp(context, 300f).toInt()
        val h = dp(context, 12f).toInt()
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val gap = dp(context, 6f)
        val bar = dp(context, 6f)
        val top = (h - bar) / 2f
        val seg = (w - 4 * gap) / 5f
        val track = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; alpha = 70 }
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        for (i in 0 until 5) {
            // Left to right in English; right to left in Arabic.
            val x0 = if (arabic) w - (i + 1) * seg - i * gap else i * (seg + gap)
            if (!fill) { c.drawRoundRect(x0, top, x0 + seg, top + bar, bar / 2, bar / 2, track); continue }
            val f = if (i < part) 1f else if (i == part) fraction else 0f
            if (f > 0f) {
                val len = seg * f
                if (arabic) c.drawRoundRect(x0 + seg - len, top, x0 + seg, top + bar, bar / 2, bar / 2, paint)
                else c.drawRoundRect(x0, top, x0 + len, top + bar, bar / 2, bar / 2, paint)
            }
            if (i == part) {
                val x = if (arabic) x0 + seg - seg * fraction else x0 + seg * fraction
                c.drawCircle(x, h / 2f, h / 2f - 1, paint)
            }
        }
        return bmp
    }

    /** Today's wird and the adhkar of the time of day, each opening its place in the app. */
    private fun rows(context: Context, v: RemoteViews, s: com.hazem.itqan.data.SalahSettings, now: Instant, zone: java.time.ZoneId, pal: Pal) {
        val wird = wird(context)
        v.setTextViewText(R.id.widget_wird_label, context.getString(R.string.widget_wird_label))
        v.setTextViewText(R.id.widget_wird, wird ?: context.getString(R.string.widget_wird_open))
        v.setOnClickPendingIntent(R.id.widget_wird_row, SalahAlarms.openIntent(context, "wird", 201))
        // Morning adhkar from Fajr until Dhuhr, the evening's after Asr; between, the next ones, with when they come.
        val lat = s.lat
        val lon = s.lon
        val (text, morning) = if (lat == null || lon == null) context.getString(R.string.widget_adhkar_morning) to true else {
            val date = now.atZone(zone).toLocalDate()
            val t = Salah.times(lat, lon, date, Salah.method(s), s.hanafi, s.adjust, SalahAlarms.isRamadan(date))
            when {
                now.isBefore(t[Salah.PRAYERS[0]]) -> context.getString(R.string.widget_adhkar_morning_after) to true
                now.isBefore(t[Salah.PRAYERS[1]]) -> context.getString(R.string.widget_adhkar_morning) to true
                now.isBefore(t[Salah.PRAYERS[2]]) -> context.getString(R.string.widget_adhkar_evening_after) to false
                now.isBefore(t[Salah.PRAYERS[4]]) -> context.getString(R.string.widget_adhkar_evening) to false
                else -> context.getString(R.string.widget_adhkar_morning_after) to true
            }
        }
        v.setTextViewText(R.id.widget_adhkar_label, context.getString(R.string.widget_adhkar_label))
        v.setTextViewText(R.id.widget_adhkar, text)
        v.setOnClickPendingIntent(R.id.widget_adhkar_row, SalahAlarms.openIntent(context, if (morning) "adhkar:morning" else "adhkar:evening", 202))
        for (id in intArrayOf(R.id.widget_wird_row, R.id.widget_adhkar_row)) v.setInt(id, "setBackgroundResource", pal.card)
        for (id in intArrayOf(R.id.widget_wird_label, R.id.widget_adhkar_label)) pal.text(v, id, Role.TEXT)
        for (id in intArrayOf(R.id.widget_wird, R.id.widget_adhkar)) pal.text(v, id, Role.MUTED)
        for (id in intArrayOf(R.id.widget_wird_icon, R.id.widget_adhkar_icon)) pal.tint(v, id, Role.ACCENT)
        for (id in intArrayOf(R.id.widget_wird_chevron, R.id.widget_adhkar_chevron)) pal.tint(v, id, Role.MUTED)
    }

    /**
     * Each minute while the widget writes its own clock ([ownDigits]): the clock, the countdown and the day bar are
     * written again (nothing else), and the next minute is set. Android's alarm wakes nothing: while the screen is off
     * it waits, and comes when the phone wakes.
     */
    fun tick(context: Context) {
        if (!ownDigits(context)) { scheduleTick(context); return }
        if (com.hazem.itqan.salah.PrayerCounter.showing(context)) runCatching { com.hazem.itqan.salah.PrayerCounter.refresh(context, quiet = true) }
        if (has(context) || LockWidget.has(context)) update(context) else scheduleTick(context)
    }

    private const val ACTION_TICK = "com.hazem.itqan.WIDGET_TICK"

    fun isTick(intent: android.content.Intent) = intent.action == ACTION_TICK

    private fun tickIntent(context: Context) = android.app.PendingIntent.getBroadcast(
        context, 205,
        android.content.Intent(context, com.hazem.itqan.salah.SalahAlarmReceiver::class.java).setAction(ACTION_TICK),
        android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Sets the next minute's [tick] when the widget is on the home screen and writes its own clock, or takes it away. */
    fun scheduleTick(context: Context) {
        val am = context.getSystemService(android.app.AlarmManager::class.java) ?: return
        val pi = tickIntent(context)
        if (!ownDigits(context) || !(has(context) || LockWidget.has(context) || com.hazem.itqan.salah.PrayerCounter.showing(context))) { am.cancel(pi); return }
        val now = System.currentTimeMillis()
        val next = now - now % 60_000L + 60_000L + 300L
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        runCatching {
            if (exact) am.setExact(android.app.AlarmManager.RTC, next, pi) else am.setWindow(android.app.AlarmManager.RTC, next, 15_000L, pi)
        }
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
        if (r == null || (old && size.small)) {
            v.setViewVisibility(R.id.widget_wx, View.GONE)
            return
        }
        v.setViewVisibility(R.id.widget_wx, View.VISIBLE)
        v.setImageViewResource(R.id.widget_wx_icon, Weather.icon(r.code, r.day))
        val deg = Math.round(r.celsius).toInt()
        // A minus sign that stays on the left of the number in Arabic text too.
        val num = if (deg < 0) "\u2212" + localDigits((-deg).toString(), arabic) else localDigits(deg.toString(), arabic)
        v.setTextViewText(R.id.widget_wx_temp, "\u2066" + context.getString(R.string.weather_temp, num) + "\u2069")
        if (!size.small) {
            val sky = context.getString(Weather.label(r.code))
            v.setTextViewText(
                R.id.widget_wx_sky,
                if (old) context.getString(R.string.weather_as_of, sky, SalahAlarms.timeText(context, Instant.ofEpochMilli(r.at), zone)) else sky,
            )
        }
        v.setContentDescription(R.id.widget_wx, context.getString(R.string.weather_temp, num) + " " + context.getString(Weather.label(r.code)))
    }

    private val CELL_NAME = intArrayOf(R.id.widget_p0_name, R.id.widget_p1_name, R.id.widget_p2_name, R.id.widget_p3_name, R.id.widget_p4_name)
    private val CELL_TIME = intArrayOf(R.id.widget_p0_time, R.id.widget_p1_time, R.id.widget_p2_time, R.id.widget_p3_time, R.id.widget_p4_time)
}
