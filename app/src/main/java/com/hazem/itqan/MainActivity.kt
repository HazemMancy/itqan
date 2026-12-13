package com.hazem.itqan

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.ItqanRoot
import com.hazem.itqan.ui.PendingOpen
import com.hazem.itqan.ui.theme.ItqanTheme

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Itqan opens in Arabic. English is a choice in Settings, which Android then remembers for the app.
        val prefs = getSharedPreferences("itqan", MODE_PRIVATE)
        if (!prefs.getBoolean("localeInitialized", false)) {
            prefs.edit().putBoolean("localeInitialized", true).apply()
            if (AppCompatDelegate.getApplicationLocales().isEmpty) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
            }
        }
        super.onCreate(savedInstanceState)
        // The system lays every screen out below the status bar and above the navigation bar, so no screen can slide
        // under the clock, the signal or the battery icons, whatever the phone's maker does with window insets.
        WindowCompat.setDecorFitsSystemWindows(window, true)
        if (savedInstanceState == null) takeOpen(intent)
        setContent {
            ItqanTheme {
                ItqanRoot()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeOpen(intent)
    }

    /** A notification or the widget names the screen to open; ItqanRoot opens it. */
    private fun takeOpen(intent: Intent?) {
        val open = intent?.getStringExtra(SalahAlarms.EXTRA_OPEN) ?: return
        intent.removeExtra(SalahAlarms.EXTRA_OPEN)
        PendingOpen.target.value = open
    }
}
