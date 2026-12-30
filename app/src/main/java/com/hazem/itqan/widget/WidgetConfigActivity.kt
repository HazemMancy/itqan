package com.hazem.itqan.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.hazem.itqan.R

/**
 * The widget's own settings (1.16.0), opened from a long press on the widget ("Settings" on the launcher), from Android
 * 12 on, and when the widget is added on older phones: the look of this one widget, glass in the wallpaper's colours,
 * dark glass or light glass, with the widget itself drawn above the choice as it will look, at the size it has on the home
 * screen. A choice reaches the widget at once (Hazem's choice on Dec 30 didn't, until a Done button was pressed); Done
 * only closes the page. A widget never set here follows the look chosen in the prayer settings.
 */
class WidgetConfigActivity : AppCompatActivity() {
    private var id = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        id = intent.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Added on an older phone and backed out of: the widget stays, with the prayer settings' look.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
        val night = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val ink = if (night) Color.rgb(242, 236, 222) else Color.rgb(22, 34, 28)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(20))
            setBackgroundColor(if (night) Color.rgb(16, 22, 20) else Color.rgb(250, 248, 240))
            layoutDirection = resources.configuration.layoutDirection
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.widget_look)
            textSize = 20f
            setTextColor(ink)
        })
        // The widget as it will look, on a wallpaper-like background.
        val preview = FrameLayout(this).apply {
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                if (night) intArrayOf(Color.rgb(20, 24, 33), Color.rgb(40, 34, 52)) else intArrayOf(Color.rgb(120, 160, 205), Color.rgb(222, 190, 160)),
            ).apply { cornerRadius = dp(18).toFloat() }
        }
        // The layout the widget has on the home screen now, by the height the launcher gives it.
        val o = AppWidgetManager.getInstance(this).getAppWidgetOptions(id)
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0).takeIf { it > 0 } ?: 260
        val size = SalahWidget.sizeFor(this, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320), h)
        root.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(h.coerceIn(120, 420) + 28)).apply { topMargin = dp(14) })
        val looks = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(SalahWidget.Look.YOU to R.string.widget_look_you)
            add(SalahWidget.Look.DARK to R.string.widget_look_dark)
            add(SalahWidget.Look.LIGHT to R.string.widget_look_light)
        }
        var chosen = SalahWidget.lookFor(this, id)
        fun draw() {
            preview.removeAllViews()
            runCatching {
                val v = SalahWidget.views(this, size, lookOverride = chosen).apply(applicationContext, preview)
                preview.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER))
            }
        }
        val group = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        for ((look, label) in looks) {
            group.addView(RadioButton(this).apply {
                text = getString(label)
                textSize = 16f
                setTextColor(ink)
                this.id = 100 + look.ordinal
                isChecked = look == chosen
                setPadding(dp(8), dp(10), dp(8), dp(10))
            })
        }
        group.setOnCheckedChangeListener { _, checked ->
            chosen = SalahWidget.Look.entries[checked - 100]
            draw()
            SalahWidget.setLookFor(this, id, chosen)
            SalahWidget.update(this, AppWidgetManager.getInstance(this), id)
        }
        root.addView(group, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        // The app's own button: rounded, in the app's green (gold on dark), not Android's grey one.
        root.addView(TextView(this).apply {
            text = getString(R.string.widget_look_done)
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(if (night) Color.rgb(16, 22, 20) else Color.WHITE)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(if (night) Color.rgb(226, 190, 99) else Color.rgb(23, 102, 75))
            }
            isClickable = true
            isFocusable = true
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(20) })
        setContentView(root)
        draw()
    }
}
