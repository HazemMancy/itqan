package com.hazem.itqan.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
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
 * dark glass or light glass, with the widget itself drawn above the choice as it will look. A widget never set here
 * follows the look chosen in the prayer settings. Backing out keeps the widget as it was.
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
        root.addView(preview, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(230)).apply { topMargin = dp(14) })
        val looks = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(SalahWidget.Look.YOU to R.string.widget_look_you)
            add(SalahWidget.Look.DARK to R.string.widget_look_dark)
            add(SalahWidget.Look.LIGHT to R.string.widget_look_light)
        }
        var chosen = SalahWidget.lookFor(this, id)
        fun draw() {
            preview.removeAllViews()
            runCatching {
                val v = SalahWidget.views(this, SalahWidget.Size.MEDIUM, lookOverride = chosen).apply(applicationContext, preview)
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
        }
        root.addView(group, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) })
        root.addView(Button(this).apply {
            text = getString(R.string.widget_look_done)
            setOnClickListener {
                SalahWidget.setLookFor(this@WidgetConfigActivity, id, chosen)
                SalahWidget.update(this@WidgetConfigActivity, AppWidgetManager.getInstance(this@WidgetConfigActivity), id)
                finish()
            }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) })
        setContentView(root)
        draw()
    }
}
