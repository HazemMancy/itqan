package com.hazem.itqan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import com.hazem.itqan.data.Store
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.ItqanRoot
import com.hazem.itqan.ui.PendingOpen
import com.hazem.itqan.ui.theme.ItqanTheme

class MainActivity : AppCompatActivity() {
    // From 1.9.8 the adhan alert, the prayer counter and the dhikr reminder are on for everyone. On Android 13 and up
    // notifications need the reader's leave, so Itqan asks once; the answer sets the next alarm either way.
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        Thread { runCatching { SalahAlarms.schedule(applicationContext) } }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Itqan opens in Arabic. English is a choice in Settings, which Android then remembers for the app. This has to
        // come after super.onCreate: on Android 13 and up AppCompat reaches Android's language service only through a
        // screen that has started, and before it the choice was silently dropped, so a new install there opened in the
        // phone's own language. Android redraws the screen once in Arabic. A new key, so phones where it was dropped get
        // Arabic now; a language already chosen (Arabic or English) is kept.
        val prefs = getSharedPreferences("itqan", MODE_PRIVATE)
        if (!prefs.getBoolean("localeInitialized2", false)) {
            prefs.edit().putBoolean("localeInitialized2", true).apply()
            if (AppCompatDelegate.getApplicationLocales().isEmpty) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
            }
        }
        // The language now on screen, for the notifications and the widget on Android 8 to 12.
        AppLanguage.remember(this)
        // The system lays every screen out below the status bar and above the navigation bar, so no screen can slide
        // under the clock, the signal or the battery icons, whatever the phone's maker does with window insets.
        WindowCompat.setDecorFitsSystemWindows(window, true)
        if (savedInstanceState == null) takeOpen(intent)
        // Once the model is on the phone, load it as Itqan opens so the Recite tab is ready to listen straight away.
        if (ReciteEngine.isDownloaded(this)) ReciteEngine.load(this)
        askNotificationsOnce()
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

    private fun askNotificationsOnce() {
        if (Build.VERSION.SDK_INT < 33) return
        // Kept apart from the backed-up settings: a new phone that gets them back must still ask once.
        val prefs = getSharedPreferences("itqan_device", MODE_PRIVATE)
        if (prefs.getBoolean(ASKED_NOTIFICATIONS, false)) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val s = Store.get(this).current.settings.salah
        if (!(s.prayerAlerts || s.countdown || s.dhikr)) return
        prefs.edit().putBoolean(ASKED_NOTIFICATIONS, true).apply()
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** A notification or the widget names the screen to open; ItqanRoot opens it. */
    private fun takeOpen(intent: Intent?) {
        val open = intent?.getStringExtra(SalahAlarms.EXTRA_OPEN) ?: return
        intent.removeExtra(SalahAlarms.EXTRA_OPEN)
        PendingOpen.target.value = open
    }

    private companion object {
        const val ASKED_NOTIFICATIONS = "askedNotifications198"
    }
}
