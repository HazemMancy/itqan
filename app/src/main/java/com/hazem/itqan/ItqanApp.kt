package com.hazem.itqan

import android.app.Application
import android.content.ComponentCallbacks2
import androidx.appcompat.app.AppCompatDelegate
import com.hazem.itqan.data.HijriMonths
import com.hazem.itqan.data.Store
import com.hazem.itqan.data.ThemeMode
import com.hazem.itqan.harakat.AccurateModel
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.reminder.Reminder
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.update.Updater
import com.hazem.itqan.widget.SalahWidget

class ItqanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        applyTheme(Store.get(this).current.settings.theme)
        Reminder.createChannel(this)
        SalahAlarms.createChannels(this)
        HijriMonths.init(this)
        // The newest announced Hijri months, from our repository; the widget and the counter show the new date at once.
        HijriMonths.refresh(this) { SalahWidget.update(this); SalahAlarms.schedule(this) }
        // Re-arms the next prayer or adhkar reminder (one alarm at a time), off the main thread.
        Thread { runCatching { SalahAlarms.schedule(this) } }.start()
        Updater.restore(this)
        // Once the model is on the phone, load it at launch so the Recite tab is ready to listen straight away.
        if (ReciteEngine.isDownloaded(this)) ReciteEngine.load(this)
    }

    /**
     * Once the app has been in the background a while, the accurate model's memory (about as much as its 372 MB file)
     * is given back, so Android doesn't close the app for it; it loads again at the next take.
     */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) AccurateModel.release()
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
