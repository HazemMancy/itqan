package com.hazem.itqan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.Text
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.hazem.itqan.data.Store
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.salah.SalahAlarms
import com.hazem.itqan.ui.ItqanRoot
import com.hazem.itqan.ui.PendingOpen
import com.hazem.itqan.ui.theme.ItqanTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    // From 1.9.8 the adhan alert, the prayer counter and the dhikr reminder are on for everyone. On Android 13 and up
    // notifications need the reader's leave, so Itqan asks once; the answer sets the next alarm either way.
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        Thread { runCatching { SalahAlarms.schedule(applicationContext) } }.start()
        askNext()
    }

    // From 1.18.0 the location is asked for at the first opening too, so the adhan works with no visit to the prayer tab.
    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) findPlace()
        askNext()
    }

    // From 1.10.0 Itqan also asks once to be left out of battery saving, so the adhan and the counter keep their time.
    private val askBattery = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { askNext() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Itqan opens in Arabic. English is a choice in Settings, which Android then remembers for the app. This has to
        // come after super.onCreate: on Android 13 and up AppCompat reaches Android's language service only through a
        // screen that has started, and before it the choice was silently dropped, so a new install there opened in the
        // phone's own language. Android redraws the screen once in Arabic. A new key, so phones where it was dropped get
        // Arabic now; a language already chosen (Arabic or English) is kept.
        val prefs = getSharedPreferences("itqan", MODE_PRIVATE)
        if (!prefs.getBoolean("localeInitialized2", false)) {
            prefs.edit().putBoolean("localeInitialized2", true).putBoolean(LOCALE_PENDING, true).apply()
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

    private var asksDone = false

    override fun onResume() {
        super.onResume()
        // The Stop button is the only way to stop the adhan; where Android can't show its notification (notifications
        // turned off for Itqan), opening Itqan stops it instead.
        if (com.hazem.itqan.salah.AdhanService.playing && !com.hazem.itqan.salah.AdhanService.canShowStop(this)) {
            com.hazem.itqan.salah.AdhanService.stop(this)
        }
        // The Arabic set on a new install can be lost when another screen comes up before Itqan's own has started (the
        // battery question did, in a check run). On a new install, until Android has kept the language, set Arabic again;
        // after that a choice made in Android's own settings, "System default" included, is left alone.
        val prefs = getSharedPreferences("itqan", MODE_PRIVATE)
        if (prefs.getBoolean(LOCALE_PENDING, false)) {
            if (AppCompatDelegate.getApplicationLocales().isEmpty && localeTries < 2) {
                localeTries++
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
                return
            }
            prefs.edit().putBoolean(LOCALE_PENDING, false).apply()
        }
        // The prayer place follows the phone when it was set from the phone's location (moved more than 5 km).
        lifecycleScope.launch(Dispatchers.Default) {
            runCatching { com.hazem.itqan.salah.Locate.followPhone(applicationContext) }
        }
        // A place not found yet (the phone's location was off, say) is looked for again each time Itqan opens.
        findPlace()
        // The questions come once Itqan's screen is up in its language, never before it, so they can't cost it.
        // A short wait lets a screen that Android is about to redraw in Arabic go first; a question set off from it would
        // be lost with it. The new screen asks instead, and nothing is marked as asked until a question is on screen.
        if (asksDone) return
        asksDone = true
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                askNext()
            } else asksDone = false
        }, 700)
    }

    /** The first of Android's questions not asked yet; each one's answer leads to the next. */
    private fun askNext() {
        if (!askLocationOnce() && !askNotificationsOnce() && !askBatteryOnce()) askInstallOnce()
    }

    /**
     * Android's own question for the approximate location, once and with no words of ours (Hazem, Jan 1: at the first
     * opening, so the adhan works by itself), only while no place is set: a city picked by hand needs none. Refused,
     * nothing else changes: the prayer tab offers the city list as before.
     */
    private fun askLocationOnce(): Boolean {
        val prefs = getSharedPreferences("itqan_device", MODE_PRIVATE)
        if (prefs.getBoolean(ASKED_LOCATION, false) || Store.get(this).current.settings.salah.lat != null) return false
        if (com.hazem.itqan.salah.Locate.allowed(this)) return false
        prefs.edit().putBoolean(ASKED_LOCATION, true).apply()
        askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        return true
    }

    /** In a scope of its own: the questions that follow, or a redraw in Arabic, don't stop it. */
    private fun findPlace() {
        val app = applicationContext
        kotlinx.coroutines.CoroutineScope(Dispatchers.Default).launch { runCatching { com.hazem.itqan.salah.Locate.firstPlace(app) } }
    }

    /** Asks for notifications once (Android 13+); true when the question is on screen (its answer leads to the next). */
    private fun askNotificationsOnce(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        // Kept apart from the backed-up settings: a new phone that gets them back must still ask once.
        val prefs = getSharedPreferences("itqan_device", MODE_PRIVATE)
        if (prefs.getBoolean(ASKED_NOTIFICATIONS, false)) return false
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return false
        if (!reminders()) return false
        prefs.edit().putBoolean(ASKED_NOTIFICATIONS, true).apply()
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        return true
    }

    private fun reminders(): Boolean {
        val s = Store.get(this).current.settings.salah
        return s.prayerAlerts || s.countdown || s.dhikr
    }

    /**
     * Android's own question to leave Itqan out of battery saving, once. Nothing else pops up (1.16.0, Hazem: the list
     * "ليصل الأذان في وقته" was a bother; just ask for the permissions): the maker's own battery settings, which no app
     * can read or ask for, and a late adhan are shown quietly in the prayer settings, where the steps open on a tap.
     */
    private fun askBatteryOnce(): Boolean {
        if (!reminders()) return false
        val prefs = getSharedPreferences("itqan_device", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 23 && !SalahAlarms.unrestricted(this) && !prefs.getBoolean(ASKED_BATTERY, false)) {
            prefs.edit().putBoolean(ASKED_BATTERY, true).apply()
            val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            return runCatching { askBattery.launch(ask) }.isSuccess
        }
        return false
    }

    /**
     * Android's own page where an app is allowed to install, once, after the other questions and with no words of ours
     * (Hazem, Dec 30: just ask for the permissions), so that Itqan can keep itself up to date. Only from Android 12, where
     * it is then never asked again; before it Android asks at each update whatever is allowed here.
     */
    private fun askInstallOnce() {
        if (Build.VERSION.SDK_INT < 31 || !Store.get(this).current.settings.autoUpdateCheck) return
        if (com.hazem.itqan.update.Updater.canInstall(this)) return
        val prefs = getSharedPreferences("itqan_device", MODE_PRIVATE)
        if (prefs.getBoolean(ASKED_INSTALL, false)) return
        prefs.edit().putBoolean(ASKED_INSTALL, true).apply()
        runCatching { startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) }
    }

    /** A notification or the widget names the screen to open; ItqanRoot opens it. */
    private fun takeOpen(intent: Intent?) {
        if (intent?.getBooleanExtra(SalahAlarms.EXTRA_STOP_ADHAN, false) == true) {
            intent.removeExtra(SalahAlarms.EXTRA_STOP_ADHAN)
            com.hazem.itqan.salah.AdhanService.stop(this)
        }
        val open = intent?.getStringExtra(SalahAlarms.EXTRA_OPEN) ?: return
        intent.removeExtra(SalahAlarms.EXTRA_OPEN)
        PendingOpen.target.value = open
    }

    private companion object {
        const val ASKED_NOTIFICATIONS = "askedNotifications198"
        const val ASKED_LOCATION = "askedLocation1180"
        const val ASKED_BATTERY = "askedBattery1100"
        const val ASKED_INSTALL = "askedInstall1180"
        const val LOCALE_PENDING = "localePending1100"
        /** Arabic set again at most twice in one run, so the questions can never be held back for good. */
        private var localeTries = 0
    }
}
