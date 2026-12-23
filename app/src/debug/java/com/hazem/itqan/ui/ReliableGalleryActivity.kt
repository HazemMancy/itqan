package com.hazem.itqan.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.hazem.itqan.ui.theme.ItqanTheme

/**
 * Debug builds only: the "Keep the adhan on time" list as it reads on this phone now, for the adhan timing check to
 * photograph. "late" shows it as offered after an adhan that came that many minutes late; "night" picks dark.
 */
class ReliableGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val late = intent.getIntExtra("late", -1).takeIf { it >= 0 }?.toLong()
        val night = intent.getBooleanExtra("night", false)
        setContent { ItqanTheme(dark = night) { AdhanReliableDialog(lateMinutes = late) { finish() } } }
    }
}
