package com.hazem.itqan.drive

import android.accounts.Account
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.R
import com.hazem.itqan.data.Store
import com.hazem.itqan.salah.SalahAlarms
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The reader's backups in their own Google Drive: once a day by itself after they connect an account, and whenever they
 * ask. Itqan asks only for its own hidden folder (drive.appdata), so it never sees another file. Without Google's
 * services on the phone the whole thing stays hidden and the backup file is the way.
 */
object DriveBackup {
    /** False takes Google Drive out of the app (its card and the daily backup) in one small update; the backup file stays. */
    private const val ON = true
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val PREFS = "drive"
    private const val WORK = "drive-backup"
    private const val CHANNEL = "backup"
    private const val NOTE_ID = 126

    /** [needsSignIn]: Google wants the reader's yes again. [lastSaved] 0: no backup from this phone yet. */
    data class State(val connected: Boolean = false, val email: String = "", val lastSaved: Long = 0, val size: Long = 0, val needsSignIn: Boolean = false)

    private val _state = MutableStateFlow<State?>(null)
    private val lock = Mutex()

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun state(c: Context): StateFlow<State?> {
        if (_state.value == null) _state.value = read(c)
        return _state
    }

    private fun read(c: Context) = prefs(c).let {
        State(it.getBoolean("connected", false), it.getString("email", "").orEmpty(), it.getLong("lastSaved", 0), it.getLong("size", 0), it.getBoolean("needsSignIn", false))
    }

    private fun edit(c: Context, block: android.content.SharedPreferences.Editor.() -> Unit) {
        prefs(c).edit().apply(block).commit()
        _state.value = read(c)
    }

    /** A random id for this installation: tells this phone's backups from another's, and says nothing about the phone. */
    fun device(c: Context): String = prefs(c).getString("device", null) ?: UUID.randomUUID().toString().also { id -> prefs(c).edit().putString("device", id).commit() }

    fun available(c: Context): Boolean =
        ON && runCatching { GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(c) == ConnectionResult.SUCCESS }.getOrDefault(false)

    /** Asks Google for the permission. The result either has a token, or a screen of Google's to show the reader. */
    suspend fun authorize(c: Context, email: String = state(c).value?.email.orEmpty()): AuthorizationResult = suspendCancellableCoroutine { k ->
        val req = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).apply { if (email.isNotBlank()) setAccount(Account(email, "com.google")) }.build()
        Identity.getAuthorizationClient(c).authorize(req)
            .addOnSuccessListener { k.resume(it) }.addOnFailureListener { k.resumeWithException(it) }.addOnCanceledListener { k.resumeWithException(NotAllowed()) }
    }

    /** What the reader answered on Google's screen. [NotAllowed] when they closed it or said no. */
    fun answer(activity: Activity, data: Intent?): AuthorizationResult = try {
        Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
    } catch (e: ApiException) {
        throw if (e.statusCode in CLOSED) NotAllowed() else e
    }

    /** Google's code for a sign-in it would not do (not the reader's no, and not the connection); null for any other failure. */
    fun refusal(e: Exception): Int? = (e as? ApiException)?.statusCode?.takeIf { it !in CLOSED && it !in OFFLINE }

    private val CLOSED = setOf(CommonStatusCodes.CANCELED, CommonStatusCodes.SUCCESS, CommonStatusCodes.SUCCESS_CACHE)
    private val OFFLINE = setOf(CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT, CommonStatusCodes.INTERRUPTED)

    /** The account is connected: remembers it and starts the daily backup. Returns the backups already there. */
    suspend fun connected(c: Context, token: String): List<DriveFile> = withContext(Dispatchers.IO) {
        val api = DriveApi(token)
        val files = api.list()
        val email = runCatching { api.email() }.getOrDefault("")
        edit(c) {
            if (email != prefs(c).getString("email", "")) remove("hash").remove("lastSaved").remove("size")
            putBoolean("connected", true).putString("email", email).putBoolean("needsSignIn", false)
        }
        NotificationManagerCompat.from(c).cancel(NOTE_ID)
        schedule(c)
        files
    }

    /** Stops the backups on this phone. The ones in the account stay; Google's permission stays until it is taken back there. */
    fun disconnect(c: Context) {
        WorkManager.getInstance(c).cancelUniqueWork(WORK)
        edit(c) { remove("connected").remove("email").remove("lastSaved").remove("size").remove("hash").remove("needsSignIn") }
    }

    /** Runs [block] with a token, and once more with a new one if Drive says the first has ended. */
    private suspend fun <T> withApi(c: Context, block: (DriveApi) -> T): T = withContext(Dispatchers.IO) {
        suspend fun token(): String {
            val r = authorize(c)
            if (r.hasResolution()) {
                edit(c) { putBoolean("needsSignIn", true) }
                throw NeedsSignIn()
            }
            return r.accessToken ?: throw NeedsSignIn()
        }
        val t = token()
        try {
            block(DriveApi(t))
        } catch (e: DriveError) {
            if (e.code != 401) throw e
            runCatching { GoogleAuthUtil.clearToken(c, t) }
            block(DriveApi(token()))
        }
    }

    class NeedsSignIn : Exception()

    /** The reader closed Google's screen or didn't allow the folder. */
    class NotAllowed : Exception()

    /** Saves what is on the phone now. With [force] false, does nothing when nothing changed since the last backup. */
    suspend fun backUp(c: Context, force: Boolean): Boolean = lock.withLock {
        val store = Store.get(c)
        val text = Backups.text(c)
        val hash = DriveApi.md5(SAVED_AT.replace(text, "").toByteArray())
        if (!force && hash == prefs(c).getString("hash", null)) return@withLock false
        val summary = Backups.summary(store.current)
        val made = withApi(c) { api ->
            val f = api.create(text, device(c), Build.MODEL.orEmpty(), Store.today(), System.currentTimeMillis(), BuildConfig.VERSION_NAME, summary)
            // Only now that the new one is there and whole, the older ones it takes the place of go.
            runCatching { DriveApi.extra(api.list().filter { it.device == device(c) }).filter { it.id != f.id }.forEach { api.delete(it.id) } }
            f
        }
        edit(c) { putString("hash", hash).putLong("lastSaved", made.savedAt).putLong("size", made.size).putBoolean("needsSignIn", false) }
        true
    }

    private val SAVED_AT = Regex("\"savedAt\"\\s*:\\s*\\d+")

    suspend fun list(c: Context): List<DriveFile> = withApi(c) { it.list() }

    suspend fun restore(c: Context, f: DriveFile): Boolean = Backups.restore(c, withApi(c) { it.download(f) })

    /** Deletes every backup of Itqan in the account, and stops, so none comes back by itself. */
    suspend fun deleteAll(c: Context) {
        withApi(c) { api -> api.list().forEach { api.delete(it.id) } }
        disconnect(c)
    }

    fun schedule(c: Context) {
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(
            WORK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DriveWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES).build(),
        )
    }

    /** Once, when Google wants the reader's yes again: otherwise the backups would stop without a word. */
    fun askAgain(c: Context) {
        if (!SalahAlarms.allowedToNotify(c)) return
        if (Build.VERSION.SDK_INT >= 26) c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.backup_page), NotificationManager.IMPORTANCE_LOW),
        )
        val open: PendingIntent = SalahAlarms.openIntent(c, "backup", 126)
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(c).notify(
            NOTE_ID,
            NotificationCompat.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle(c.getString(R.string.drive_stopped))
                .setContentText(c.getString(R.string.drive_stopped_sub)).setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}

class DriveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        val s = DriveBackup.state(c).value
        if (s?.connected != true || !DriveBackup.available(c)) return Result.success()
        return try {
            DriveBackup.backUp(c, force = false)
            Result.success()
        } catch (e: DriveBackup.NeedsSignIn) {
            if (!s.needsSignIn) DriveBackup.askAgain(c)
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 4) Result.retry() else Result.success()
        }
    }
}
