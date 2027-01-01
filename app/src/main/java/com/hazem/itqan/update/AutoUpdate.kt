package com.hazem.itqan.update

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.R
import com.hazem.itqan.data.DataCatalog
import com.hazem.itqan.data.DataRefresh
import com.hazem.itqan.data.SinglePack
import com.hazem.itqan.data.Store
import com.hazem.itqan.harakat.HarakatModel
import com.hazem.itqan.listen.AyahPlayer
import com.hazem.itqan.listen.ReciterDownload
import com.hazem.itqan.recite.EngineState
import com.hazem.itqan.recite.ReciteEngine
import com.hazem.itqan.salah.AdhanService
import com.hazem.itqan.salah.Adhans
import com.hazem.itqan.salah.EventKind
import com.hazem.itqan.salah.Events
import com.hazem.itqan.salah.SalahAlarms
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Whether one of the app's screens is showing, and since when none is. */
object OnScreen : Application.ActivityLifecycleCallbacks {
    private var started = 0
    private var hiddenAt = 0L
    val now: Boolean get() = started > 0

    /** Milliseconds since the last screen was left; a day when none has been open since the app started. */
    fun hiddenFor(): Long = if (now) 0 else if (hiddenAt == 0L) 86_400_000L else SystemClock.elapsedRealtime() - hiddenAt

    override fun onActivityStarted(activity: Activity) { started++ }
    override fun onActivityStopped(activity: Activity) {
        started--
        if (started == 0) {
            hiddenAt = SystemClock.elapsedRealtime()
            if (!activity.isChangingConfigurations) AutoUpdate.onLeft(activity.applicationContext)
        }
    }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityResumed(activity: Activity) {}
    override fun onActivityPaused(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}

/**
 * The app and its data keep themselves up to date from our GitHub repository, with nothing for the reader to see or do
 * (Hazem, Jan 1). About twice a day, on a connection that isn't metered, [SyncWorker] reads the catalogue, fetches newer
 * copies of the books, texts and adhans ([DataRefresh]) and the newest release ([Updater.fetchQuietly]). [InstallWorker]
 * then puts the release in at a quiet moment ([quietReason]). One switch in Settings turns all of it off.
 */
object AutoUpdate {
    private const val SYNC = "itqan-update-sync"
    private const val SYNC_NOW = "itqan-update-sync-now"
    private const val INSTALL = "itqan-update-install"
    private const val PREFS = "itqan_sync"
    private const val EVERY_HOURS = 12L
    private const val OPENED_HOURS = 6L

    internal fun log(s: String) { if (BuildConfig.DEBUG) Log.i("ItqanUpdate", s) }

    fun on(context: Context): Boolean = Store.get(context).current.settings.autoUpdateCheck

    // Not WorkManager's "storage not low": a phone short of space should still get small texts; an APK that doesn't fit
    // fails its download and is tried again.
    private val wifi = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()

    /** Sets the background work as the switch says. Called as the app starts, and when the switch is turned. */
    fun start(context: Context) {
        val wm = WorkManager.getInstance(context)
        if (!on(context)) {
            listOf(SYNC, SYNC_NOW, INSTALL).forEach { wm.cancelUniqueWork(it) }
            return
        }
        wm.enqueueUniquePeriodicWork(
            SYNC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(EVERY_HOURS, TimeUnit.HOURS).setConstraints(wifi).build(),
        )
        // The first start of a new version: what it reads may have changed shape, so its data is looked at now.
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getString("version", null) != BuildConfig.VERSION_NAME) {
            p.edit().putString("version", BuildConfig.VERSION_NAME).apply()
            syncNow(context)
        }
        if (Updater.hasWaiting(context)) planInstall(context) else UpdateNotice.clear(context)
    }

    private fun syncNow(context: Context) = WorkManager.getInstance(context).enqueueUniqueWork(
        SYNC_NOW, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(wifi).build(),
    )

    /** The app was opened: on phones whose battery manager holds back work in the background, this is when it gets done. */
    fun onOpened(context: Context) {
        if (!on(context)) return
        val last = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("last", 0)
        if (System.currentTimeMillis() - last > OPENED_HOURS * 3_600_000L) syncNow(context)
    }

    internal fun synced(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("last", System.currentTimeMillis()).apply()

    /** The app's last screen was left. */
    fun onLeft(context: Context) {
        if (on(context) && Updater.hasWaiting(context)) planInstall(context, again = true)
    }

    /** Looks for a quiet moment some minutes from now ([again]: counted from now), then every quarter of an hour (the shortest Android allows) until the waiting update is in. */
    fun planInstall(context: Context, again: Boolean = false) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            INSTALL, if (again) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<InstallWorker>(15, TimeUnit.MINUTES).setInitialDelay(FIRST_LOOK_MIN, TimeUnit.MINUTES).build(),
        )
    }

    fun endInstall(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(INSTALL)
    }

    /** A test build (one with a feed of its own) waits less, so that a test doesn't take an evening. */
    private val test = BuildConfig.TEST_FEED.isNotEmpty()
    private val FIRST_LOOK_MIN = if (test) 1L else 10L
    /** A little less than the first look's wait, or that look could come a moment too soon and cost a quarter of an hour. */
    private val HIDDEN_MS = if (test) 45_000L else 9 * 60_000L

    /** Installing takes the app away for some seconds (up to a minute or two on a slow phone): never this close to an alarm. */
    val BEFORE_ALARM: Duration = Duration.ofMinutes(15)
    val AFTER_ALARM: Duration = Duration.ofMinutes(10)

    /**
     * Why now isn't the time to install, or null when it is. Installing closes the app, so it waits until no screen of it is
     * open or was in the last minutes, the phone isn't being used, nothing of Itqan is playing or downloading, and no adhan,
     * counter or reminder is near.
     */
    fun quietReason(context: Context, now: Instant = Instant.now()): String? {
        if (OnScreen.now) return "on screen"
        if (OnScreen.hiddenFor() < HIDDEN_MS) return "just left"
        if (AdhanService.playing) return "adhan"
        if (AyahPlayer.state.value != AyahPlayer.State.Idle) return "listening"
        if (downloading()) return "downloading"
        val data = Store.get(context).current
        if (nearAlarm(data, now)) return "near an alarm"
        // With the phone in use, the update would take the widget and the counter away for a moment under the reader's eyes:
        // it waits for the screen to go dark, for a day at most.
        val waited = now.toEpochMilli() - Updater.waitingSince(context)
        if (context.getSystemService(PowerManager::class.java)?.isInteractive == true && waited < 86_400_000L) return "phone in use"
        return null
    }

    internal fun nearAlarm(
        data: com.hazem.itqan.data.AppData, now: Instant, zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
        ramadan: (java.time.LocalDate) -> Boolean = SalahAlarms.isRamadan,
    ): Boolean =
        Events.upcoming(data.settings.salah, now.minus(AFTER_ALARM), widget = false, localZone = zone, ramadan = ramadan, awrad = data.awrad)
            // The dhikr reminder can come every few minutes all day, and one that falls due meanwhile shows right after.
            .any { it.kind != EventKind.DHIKR && it.kind != EventKind.REFRESH && !it.at.isAfter(now.plus(BEFORE_ALARM)) }

    private fun downloading(): Boolean =
        HarakatModel.state.value is HarakatModel.State.Downloading ||
            (ReciteEngine.state.value as? EngineState.Loading)?.fraction != null ||
            ReciterDownload.states.value.values.any { it is ReciterDownload.State.Running || it is ReciterDownload.State.Waiting } ||
            Adhans.downloading || DataRefresh.packs.any { it.state.value is SinglePack.State.Downloading }
}

/** Reads what is new in our repository and fetches it. Nothing in use changes here. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext
        if (!AutoUpdate.on(app)) return@withContext Result.success()
        // The twice-a-day look and the one at opening can fall together, and both would write the same files.
        oneAtATime.withLock { sync(app) }
    }

    private suspend fun sync(app: Context): Result =
        try {
            val mayGoOn = { !isStopped && !Updater.metered(app) }
            val catalog = DataCatalog.fetch(app)
            // A book whose newer copy this version of the app brings: fetched now, not when it is next opened.
            DataRefresh.packs.forEach { it.ensureIfReplaced(app) }
            val whole = DataRefresh.fetch(app, catalog, mayGoOn)
            val waiting = Updater.fetchQuietly(app, catalog, mayGoOn = mayGoOn)
            AutoUpdate.log("sync: data ${if (whole) "up to date" else "to try again"}, ${if (waiting) "an update is waiting" else "no update to install"}")
            if (waiting) AutoUpdate.planInstall(app)
            if (whole) AutoUpdate.synced(app)
            if (whole || runAttemptCount >= 3) Result.success() else Result.retry()
        } catch (e: java.io.IOException) {
            AutoUpdate.log("sync: $e")
            if (runAttemptCount >= 3) Result.success() else Result.retry()
        } catch (e: org.json.JSONException) {
            AutoUpdate.log("sync: $e")
            Result.success()
        }

    private companion object { val oneAtATime = Mutex() }
}

/** Installs the waiting update when the moment is quiet; otherwise leaves it for the next look. */
class InstallWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private fun stopped(app: Context, version: String): Result {
        AutoUpdate.log("install: $version is stopped, or its file isn't whole")
        Updater.drop(app)
        AutoUpdate.endInstall(app)
        return Result.success()
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext
        val version = Updater.waitingVersion(app)
        if (!AutoUpdate.on(app) || version == null) {
            AutoUpdate.endInstall(app)
            return@withContext Result.success()
        }
        if (version in DataCatalog.saved(app)?.stop.orEmpty()) return@withContext stopped(app, version)
        // Android 11 and older always ask, and so does a phone that hasn't let Itqan install: one quiet notification.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !Updater.canInstall(app)) {
            AutoUpdate.log("install: needs a tap")
            UpdateNotice.show(app, version)
            AutoUpdate.endInstall(app)
            return@withContext Result.success()
        }
        AutoUpdate.quietReason(app)?.let {
            AutoUpdate.log("install: later ($it)")
            return@withContext Result.success()
        }
        // Stopped since it was downloaded: read again now, if the network is there.
        runCatching { DataCatalog.fetch(app) }
        val waiting = Updater.waiting(app)
        if (version in DataCatalog.saved(app)?.stop.orEmpty() || waiting == null) return@withContext stopped(app, version)
        // Those checks took a moment: still quiet?
        if (AutoUpdate.quietReason(app) != null) return@withContext Result.success()
        if (!Updater.mayTryAgain(app)) {
            UpdateNotice.show(app, version)
            AutoUpdate.endInstall(app)
            return@withContext Result.success()
        }
        AutoUpdate.log("install: $version now")
        val answer = Updater.installQuietly(app, waiting.second)
        AutoUpdate.log("install: $answer")
        if (answer == Updater.Quiet.NEEDS_TAP) {
            UpdateNotice.show(app, version)
            AutoUpdate.endInstall(app)
        }
        Result.success()
    }
}

/**
 * Where Android itself won't let an app update without its owner's word (Android 11 and older, or installing not allowed):
 * one notification for each version, in the shade only, with no sound, no vibration and no window. A tap on it opens
 * Android's own install screen.
 */
object UpdateNotice {
    private const val CHANNEL = "app_update"
    private const val ID = 170
    const val OPEN = "update"

    fun show(context: Context, version: String) {
        val p = context.getSharedPreferences("itqan_sync", Context.MODE_PRIVATE)
        if (p.getString("noticed", null) == version || !SalahAlarms.allowedToNotify(context)) return
        p.edit().putString("noticed", version).apply()
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.settings_updates), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.update_notice_title))
            .setContentText(context.getString(R.string.update_notice_text))
            .setContentIntent(SalahAlarms.openIntent(context, OPEN, ID))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(ID, n)
    }

    fun clear(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
