package com.hazem.itqan

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.ThemeMode
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.reminder.Reminder
import com.hazem.itqan.update.Updater

class ItqanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        applyTheme(Store.get(this).current.settings.theme)
        Reminder.createChannel(this)
        Updater.restore(this)
        // Once the model is on the phone, load it at launch so the Recite tab is ready to listen straight away.
        if (ReciteEngine.isDownloaded(this)) ReciteEngine.load(this, Store.get(this).current.settings.telemetry)
    }
}

/**
 * Tells Android which colours Itqan uses. Android then recreates any open screen in light or dark, and the theme (see
 * ItqanTheme) picks its colours from that.
 */
fun applyTheme(mode: ThemeMode) {
    AppCompatDelegate.setDefaultNightMode(
        when (mode) {
            ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }
    )
}
