package com.hazem.itqan

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.hazem.itqan.ui.ItqanRoot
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
        enableEdgeToEdge()
        setContent {
            ItqanTheme {
                ItqanRoot()
            }
        }
    }
}
