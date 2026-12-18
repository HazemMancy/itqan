package com.hazem.itqan

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import java.util.Locale

/**
 * Itqan's own language (Arabic, or English if chosen in Settings) for what Android shows outside the app's screens:
 * the prayer counter, the adhan and dhikr notifications, the widget and the channel names.
 *
 * From Android 13 Android itself gives the whole app the chosen language. On Android 8 to 12 only the app's screens got
 * it (through AppCompat), so the notifications came in the phone's own language, English on many phones, while the app
 * was in Arabic. On those versions the choice is kept here and given to the whole app as it starts.
 */
object AppLanguage {
    private const val PREFS = "itqan_device"
    private const val KEY = "lang"

    /** Keeps the language the app's screens use now (called as a screen opens, after AppCompat has set it). */
    fun remember(context: Context) {
        if (Build.VERSION.SDK_INT >= 33) return
        val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (tag.isNotEmpty() && prefs.getString(KEY, null) != tag) prefs.edit().putString(KEY, tag).apply()
        apply(context.applicationContext)
    }

    /** Gives the whole app the kept language, on Android 8 to 12. */
    @Suppress("DEPRECATION")
    fun apply(app: Context) {
        if (Build.VERSION.SDK_INT >= 33) return
        val tag = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return
        val locale = Locale.forLanguageTag(tag.substringBefore(','))
        if (locale.language.isEmpty()) return
        Locale.setDefault(locale)
        val res = app.resources
        if (res.configuration.locales[0] == locale) return
        val config = Configuration(res.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        res.updateConfiguration(config, res.displayMetrics)
    }
}
