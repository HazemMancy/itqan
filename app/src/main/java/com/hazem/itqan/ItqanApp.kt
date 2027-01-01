package com.hazem.itqan

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.appcompat.app.AppCompatDelegate
import com.hazem.itqan.data.HijriMonths
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.ThemeMode
import com.hazem.itqan.harakat.AccurateModel
import com.hazem.itqan.reminder.Reminder
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.update.Updater
import com.hazem.itqan.widget.SalahWidget

class ItqanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        registerActivityLifecycleCallbacks(com.hazem.itqan.update.OnScreen)
        // Newer books, texts and adhans fetched since the last start go in now, before anything is read.
        runCatching { com.hazem.itqan.data.DataRefresh.applyReady(this) }.onFailure { CrashLog.note(this, it) }
        // Before any channel or notification takes its words (Android 8 to 12; Android 13+ does this itself).
        AppLanguage.apply(this)
        applyTheme(Store.get(this).current.settings.theme)
        Reminder.createChannel(this)
        SalahAlarms.createChannels(this)
        HijriMonths.init(this)
        // The newest announced Hijri months, from our repository; the widget and the counter show the new date at once.
        HijriMonths.refresh(this) { SalahWidget.update(this); SalahAlarms.schedule(this) }
        // Re-arms the next prayer or adhkar reminder (one alarm at a time), off the main thread.
        Thread { runCatching { SalahAlarms.schedule(this) }; runCatching { SalahWidget.updateIfLanguageChanged(this) } }.start()
        Updater.restore(this)
        Thread { runCatching { com.hazem.itqan.update.AutoUpdate.start(this) } }.start()
        // The listening model loads when a screen opens (MainActivity), not here: Android also starts the app without a
        // screen for each reminder, and loading it then only costs memory and battery.
    }

    // Android puts back the phone's own language when the phone's settings change (rotation, font size, language).
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLanguage.apply(this)
        // The app's language or the phone's changed: the widget is drawn again in the app's language at once.
        runCatching { SalahWidget.updateIfLanguageChanged(this) }
    }

    /**
     * Once the app has been in the background a while, the accurate model's memory (about as much as its 372 MB file)
     * is given back, so Android doesn't close the app for it; it loads again at the next take.
     */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            AccurateModel.release()
            com.hazem.itqan.harakat.HarakatModel.release()
        }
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
