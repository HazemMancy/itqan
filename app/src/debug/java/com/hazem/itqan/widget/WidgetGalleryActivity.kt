package com.hazem.itqan.widget

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import com.hazem.itqan.R
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Debug builds only: the home screen widget drawn by its own RemoteViews at the three sizes, on a wallpaper-like
 * background, in light then dark, so the UI check can photograph every size without resizing it on a launcher.
 * "night" in the intent picks dark.
 */
class WidgetGalleryActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night = intent.getBooleanExtra("night", false)
        // "wx": a sample weather reading (WMO code), "wxAgeMin" its age and "wxTemp" its temperature, so the check can
        // photograph the weather without the network; -1 shows the widget with no reading.
        val wx = intent.getIntExtra("wx", Int.MIN_VALUE)
        if (wx != Int.MIN_VALUE) {
            val s = com.hazem.itqan.data.Store.get(this).current.settings.salah
            if (wx < 0 || s.lat == null || s.lon == null) {
                getSharedPreferences("salah_widget", MODE_PRIVATE).edit().remove("wAt").commit()
            } else {
                Weather.save(
                    this,
                    Weather.Reading(
                        intent.getIntExtra("wxTemp", 21).toDouble(), wx, intent.getBooleanExtra("wxDay", true),
                        System.currentTimeMillis() - intent.getIntExtra("wxAgeMin", 5) * 60_000L, Weather.round(s.lat), Weather.round(s.lon),
                    ),
                )
            }
        }
        val conf = Configuration(resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        val themed = createConfigurationContext(conf)
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(40), dp(16), dp(24))
            // The launcher check's photo-like wallpaper when it was copied in, else a soft gradient.
            val wall = java.io.File(filesDir, getSharedPreferences("gallery", MODE_PRIVATE).getString("wall", null) ?: "busy-wallpaper.jpg")
                .takeIf { it.isFile }?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
            background = if (wall != null) android.graphics.drawable.BitmapDrawable(resources, wall) else GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (night) intArrayOf(Color.rgb(20, 24, 33), Color.rgb(40, 34, 52)) else intArrayOf(Color.rgb(120, 160, 205), Color.rgb(222, 190, 160)),
            )
        }
        // "lock": the lock screen widget (1x1 and 2x1) as One UI shows it, white, then painted in a lock screen clock's
        // colour as One UI does, and on Android's own lock screen with its dark glass. Lock screen cells are about 72 dp.
        // "lockdesign": three 2x1 designs side by side (A, B as built, C) and the 1x1, on One UI's glass in the lock screen
        // clock's colour, with today's prayer, the longest words in 12-hour time, and 24-hour time with 0:05 left.
        if (intent.getBooleanExtra("lockdesign", false)) {
            val ar = themed.resources.configuration.locales[0].language == "ar"
            val inWord = if (ar) "بعد " else "in "
            fun paint(v: android.view.View, c: Int) {
                if (v is TextView) v.setTextColor(c)
                if (v is ViewGroup) for (i in 0 until v.childCount) paint(v.getChildAt(i), c)
            }
            val cases = listOf(
                Triple(null, null, null),
                Triple(if (ar) "المغرب" else "Maghrib", if (ar) "١٢:٥٨ م" else "12:58 PM", if (ar) "١٠:٥٩" else "10:59"),
                Triple(if (ar) "العشاء" else "Isha", if (ar) "١٩:٢٢" else "19:22", if (ar) "٠:٠٥" else "0:05"),
            )
            val designs = listOf(
                "D (centred)" to R.layout.widget_lock_small,
                "E (start edge)" to resources.getIdentifier("widget_lock_small_a", "layout", packageName),
                "F (name beside the times)" to resources.getIdentifier("widget_lock_small_c", "layout", packageName),
                "1x1" to R.layout.widget_lock_tiny,
            )
            for ((name, layout) in designs) {
                column.addView(TextView(this).apply {
                    text = "Design $name"
                    setTextColor(Color.WHITE); setShadowLayer(4f, 0f, 0f, Color.BLACK); textSize = 12f
                    setPadding(0, dp(10), 0, dp(4))
                })
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                for ((n, t, left) in cases) {
                    val holder = FrameLayout(this).apply {
                        background = GradientDrawable().apply { cornerRadius = dp(22).toFloat(); setColor(Color.argb(110, 40, 40, 40)) }
                    }
                    val tiny = name == "1x1"
                    val joined = !name.startsWith("F")
                    val drawn = LockWidget.views(themed, tiny, false, layout = layout, joined = joined).apply(themed, holder)
                    if (n != null) {
                        drawn.findViewById<TextView>(R.id.lock_name)?.text = n
                        drawn.findViewById<TextView>(R.id.lock_time)?.text = t
                        drawn.findViewById<TextView>(R.id.lock_countdown_own)?.let { it.text = when { tiny -> left; joined -> "$t · $inWord$left"; else -> inWord + left }; it.visibility = android.view.View.VISIBLE }
                        drawn.findViewById<android.view.View>(R.id.lock_countdown)?.visibility = android.view.View.GONE
                    }
                    paint(drawn, Color.rgb(246, 240, 226))
                    holder.addView(drawn, FrameLayout.LayoutParams(dp(if (tiny) 56 else 128), dp(56)))
                    row.addView(holder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(4) })
                }
                column.addView(row)
            }
            Log.i("ItqanGallery", "drew lock designs")
            setContentView(ScrollView(this).apply { addView(column) })
            return
        }
        if (intent.getBooleanExtra("lock", false)) {
            fun paint(v: android.view.View, c: Int) {
                if (v is TextView) v.setTextColor(c)
                if (v is ViewGroup) for (i in 0 until v.childCount) paint(v.getChildAt(i), c)
            }
            for ((label, keyguard, colour) in listOf(
                Triple("One UI lock screen (white)", false, Color.WHITE),
                Triple("One UI lock screen (clock colour)", false, Color.rgb(220, 231, 117)),
                Triple("Android's own lock screen", true, Color.WHITE),
            )) {
                // Sizes as One UI's lock screen gave them on Hazem's phone (about 128 x 56 dp for 2x1); then the longest words.
                for ((tiny, w, longest) in listOf(Triple(true, 56, false), Triple(false, 128, false), Triple(true, 56, true), Triple(false, 128, true))) {
                    column.addView(TextView(this).apply {
                        text = "$label, ${if (tiny) "1x1" else "2x1"}${if (longest) ", longest words" else ""}"
                        setTextColor(Color.WHITE)
                        setShadowLayer(4f, 0f, 0f, Color.BLACK)
                        textSize = 12f
                        setPadding(0, dp(12), 0, dp(4))
                    })
                    val holder = FrameLayout(this)
                    val drawn = LockWidget.views(themed, tiny, keyguard).apply(themed, holder)
                    if (longest) {
                        val ar = themed.resources.configuration.locales[0].language == "ar"
                        drawn.findViewById<TextView>(R.id.lock_name)?.text = if (ar) "المغرب" else "Maghrib"
                        drawn.findViewById<TextView>(R.id.lock_time)?.text = if (ar) "١٢:٥٨ م" else "12:58 PM"
                        drawn.findViewById<TextView>(R.id.lock_countdown_own)?.let { it.text = (if (tiny) "" else if (ar) "١٢:٥٨ م · بعد " else "12:58 PM · in ") + (if (ar) "١٠:٥٩" else "10:59"); it.visibility = android.view.View.VISIBLE }
                        drawn.findViewById<android.view.View>(R.id.lock_countdown)?.visibility = android.view.View.GONE
                    }
                    if (colour != Color.WHITE) paint(drawn, colour)
                    holder.addView(drawn, FrameLayout.LayoutParams(dp(w), dp(56)))
                    column.addView(holder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
                }
            }
            Log.i("ItqanGallery", "drew lock widget")
            setContentView(ScrollView(this).apply { addView(column) })
            return
        }
        for ((size, w, h) in listOf(Triple(SalahWidget.Size.MINI, 170, 0), Triple(SalahWidget.Size.SMALL, 170, 0), Triple(SalahWidget.Size.SHORT, 320, 0), Triple(SalahWidget.Size.COMPACT, 320, 0), Triple(SalahWidget.Size.MEDIUM, 320, 0), Triple(SalahWidget.Size.LARGE, 320, 0))) {
            column.addView(TextView(this).apply {
                text = "${size.name.lowercase()} ${w}x${if (h > 0) h else SalahWidget.needs(themed, size).toInt()} dp"
                setTextColor(Color.WHITE)
                textSize = 12f
                setPadding(0, dp(10), 0, dp(4))
            })
            val holder = FrameLayout(this)
            // "look": you, dark or light, to photograph each look (1.16.0); none: the reader's own.
            val look = intent.getStringExtra("look")?.let { l -> SalahWidget.Look.entries.firstOrNull { it.name.equals(l, true) } }
            val views = SalahWidget.views(themed, size, lookOverride = look)
            val drawn = views.apply(themed, holder)
            // Each at the height the app gives the launcher for it (0: that measured height), to see it whole there.
            val hh = if (h > 0) h else SalahWidget.needs(themed, size).toInt()
            holder.addView(drawn, FrameLayout.LayoutParams(dp(w), dp(hh)))
            if (drawn.findViewById<android.view.View>(R.id.widget_root) != null) {
                // The height the layout needs to show whole at this width, for the sizes' heights in SalahWidget.
                drawn.measure(android.view.View.MeasureSpec.makeMeasureSpec(dp(w), android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED))
                Log.i("ItqanGallery", "drew widget ${size.name.lowercase()}, needs ${(drawn.measuredHeight / resources.displayMetrics.density).toInt()} dp at $w dp wide; the app's own measure (320 dp wide): ${SalahWidget.needs(themed, size)}")
            }
            column.addView(holder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
        setContentView(ScrollView(this).apply { addView(column) })
    }
}
