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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.hazem.itqan.data.Store
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.salah.MakerBattery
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
        askBatteryOnce()
    }

    // From 1.10.0 Itqan also asks once to be left out of battery saving, so the adhan and the counter keep their time,
    // then, on a phone whose maker stops apps with a battery manager of its own, offers that maker's screen in one tap.
    private val askBattery = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { offerMakerOnce() }
    private val makerDialog = mutableStateOf<String?>(null)
    /** The "keep the adhan on time" steps: null when closed, -1 opened from the maker's offer, else the minutes the last adhan was late. */
    private val reliableDialog = mutableStateOf<Long?>(null)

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
                makerDialog.value?.let { name ->
                    AlertDialog(
                        onDismissRequest = { makerDialog.value = null; makerAsked() },
                        title = { Text(stringResource(R.string.maker_battery_title)) },
                        text = { Text(stringResource(R.string.maker_battery_text, name)) },
                        confirmButton = {
                            TextButton(onClick = { makerDialog.value = null; makerAsked(); reliableDialog.value = -1L }) {
                                Text(stringResource(R.string.reliable_show))
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { makerDialog.value = null; makerAsked() }) { Text(stringResource(R.string.maker_battery_later)) }
                        },
                    )
                }
                reliableDialog.value?.let { late ->
                    com.hazem.itqan.ui.AdhanReliableDialog(lateMinutes = late.takeIf { it >= 0 }) { reliableDialog.value = null }
                }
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
        // The questions come once Itqan's screen is up in its language, never before it, so they can't cost it.
        // A short wait lets a screen that Android is about to redraw in Arabic go first; a question set off from it would
        // be lost with it. The new screen asks instead, and nothing is marked as asked until a question is on screen.
        if (asksDone) return
        asksDone = true
        Handler(Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                if (!askNotificationsOnce()) askBatteryOnce()
            } else asksDone = false
        }, 700)
    }

    /** Asks for notifications once (Android 13+); true when the question is on screen (its answer goes on to battery). */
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

    /** Android's own question to leave Itqan out of battery saving, once; then the maker's screen, once. */
    private fun askBatteryOnce() {
        if (!reminders()) return
        val prefs = getSharedPreferences("itqan_device", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 23 && !SalahAlarms.unrestricted(this) && !prefs.getBoolean(ASKED_BATTERY, false)) {
            prefs.edit().putBoolean(ASKED_BATTERY, true).apply()
            val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            if (runCatching { askBattery.launch(ask) }.isSuccess) return
        }
        if (offerAfterLate()) return
        offerMakerOnce()
    }

    /**
     * Once after an adhan came late (its alarm rang a minute or more after the prayer's time), at most once a week: the
     * steps that keep it on time, with how late it was (1.12.1).
     */
    private fun offerAfterLate(): Boolean {
        val (by, at) = com.hazem.itqan.salah.SalahAlarms.lastLate(this) ?: return false
        val prefs = getSharedPreferences("itqan_device", MODE_PRIVATE)
        if (prefs.getLong("lateOffered", 0) == at) return false
        if (System.currentTimeMillis() - prefs.getLong("lateOfferedOn", 0) < 7L * 86_400_000L) return false
        prefs.edit().putLong("lateOffered", at).putLong("lateOfferedOn", System.currentTimeMillis()).apply()
        reliableDialog.value = (by + 30) / 60
        return true
    }

    private fun offerMakerOnce() {
        val name = MakerBattery.makerName(this) ?: return
        val prefs = getSharedPreferences("itqan_device", MODE_PRIVATE)
        if (prefs.getBoolean(ASKED_MAKER, false)) return
        makerDialog.value = name
    }

    /** Marked once the reader has answered, so a dialog lost to a screen redraw comes back at the next opening. */
    private fun makerAsked() {
        getSharedPreferences("itqan_device", MODE_PRIVATE).edit().putBoolean(ASKED_MAKER, true).apply()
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
        const val ASKED_BATTERY = "askedBattery1100"
        const val ASKED_MAKER = "askedMakerBattery1121"
        const val LOCALE_PENDING = "localePending1100"
        /** Arabic set again at most twice in one run, so the questions can never be held back for good. */
        private var localeTries = 0
    }
}
