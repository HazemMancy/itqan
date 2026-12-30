package com.hazem.itqan.widget

import android.app.Activity
import android.os.Bundle

/** Debug builds only: asks the launcher to add the widget, for the check that photographs it on a real home screen. */
class WidgetPinActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        android.util.Log.i("ItqanWidgetPin", "asked ${SalahWidget.requestPin(this)}")
        window.decorView.postDelayed({ finish() }, 4000)
    }
}
