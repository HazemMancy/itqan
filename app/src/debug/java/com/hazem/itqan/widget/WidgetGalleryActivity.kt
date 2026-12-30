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
            val wall = java.io.File(filesDir, "busy-wallpaper.jpg").takeIf { it.isFile }?.let { android.graphics.BitmapFactory.decodeFile(it.path) }
            background = if (wall != null) android.graphics.drawable.BitmapDrawable(resources, wall) else GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (night) intArrayOf(Color.rgb(20, 24, 33), Color.rgb(40, 34, 52)) else intArrayOf(Color.rgb(120, 160, 205), Color.rgb(222, 190, 160)),
            )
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
