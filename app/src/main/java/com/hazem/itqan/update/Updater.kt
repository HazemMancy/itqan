package com.hazem.itqan.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.hazem.itqan.BuildConfig
import com.hazem.itqan.data.DataCatalog
import com.hazem.itqan.data.PackDownload
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/** A GitHub release that carries an Itqan APK. */
data class Release(
    val version: String,
    val tag: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    val checksumUrl: String?,
    val pageUrl: String,
    /** When it was published, in epoch milliseconds; 0 when the source doesn't say. */
    val publishedAt: Long = 0,
)

/**
 * Where an update stands, for the Updates card in Settings. Nothing outside that card shows it: updates go in by
 * themselves (see AutoUpdate).
 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    /** Found by the button on a metered connection: its download waits for a tap. */
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val fraction: Float) : UpdateState
    /** Downloaded and checked: it goes in once the app has been closed a while, or now from its button. */
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Installing(val release: Release, val file: File) : UpdateState
    /**
     * Android's own "update this app?" screen is ready. The open screen of the app starts it (see UpdateConfirm): Android
     * may refuse to open it from the background, which left the install waiting before 1.2.1.
     */
    data class Confirm(val release: Release, val file: File, val intent: Intent) : UpdateState
    data class Failed(val reason: Reason, val detail: String? = null) : UpdateState

    enum class Reason { NETWORK, NO_APK, CHECKSUM, PACKAGE, INSTALL }
}

/** A server answer other than success, kept apart so the error can say what the server said. */
class UpdateHttpError(val status: Int) : IOException("HTTP $status")

/**
 * The built-in updater. It reads the newest release of the app's GitHub repository for this build's channel, downloads its
 * APK, checks it against the SHA-256 published with the release, and hands it to Android's package installer. Android only
 * accepts the update when it is signed with the same key as the installed app and has a higher versionCode.
 *
 * It works in two ways: by itself in the background ([fetchQuietly] and [installQuietly], run by AutoUpdate), where
 * nothing is shown or asked, and from the button in Settings ([check], [installNow]).
 */
object Updater {
    /**
     * The repository's newest releases, prereleases included, which /releases/latest leaves out. Five is enough, since
     * the newest release always comes first, and it keeps the answer small: an older data release lists 600 files.
     */
    private const val LIST = "https://api.github.com/repos/%s/releases?per_page=5"
    /** The newest full release, which is all the signed app takes: no data release can push it off a list. */
    private const val LATEST = "https://api.github.com/repos/%s/releases/latest"
    /** GitHub's release feed on github.com itself: used when the API can't be reached or limits requests. */
    private const val FEED = "https://github.com/%s/releases.atom"

    /** The repository's releases page, for opening in the browser when the check fails. */
    val releasesPage: String get() = "https://github.com/${BuildConfig.UPDATE_REPO}/releases"

    /**
     * Preview builds (test-signed, "-debug" in their version name) update to newer previews; the signed app only to
     * signed releases, since Android can't install one over the other.
     */
    val previewChannel: Boolean get() = BuildConfig.VERSION_NAME.endsWith("-debug")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    /** The downloaded, checked update, kept in the app's own files until it is installed (see [restore]). */
    private const val PREFS = "itqan_update"
    private fun dir(context: Context) = File(context.applicationContext.filesDir, "updates")

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    val currentVersion: String get() = BuildConfig.VERSION_NAME.removeSuffix("-debug")

    /** One download at a time, the background's or the button's. */
    private val downloading = Mutex()

    /** The button in Settings: looks for a newer release and, on an unmetered connection, downloads it at once. */
    fun check(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        _state.value = UpdateState.Checking
        job = scope.launch {
            val stop = runCatching { DataCatalog.fetch(app) }.getOrNull() ?: DataCatalog.saved(app)
            val release = try {
                fetchLatest(BuildConfig.UPDATE_REPO)
            } catch (e: Throwable) {
                _state.value = UpdateState.Failed(UpdateState.Reason.NETWORK, errorCode(e))
                return@launch
            }
            when {
                release == null -> _state.value = UpdateState.Failed(UpdateState.Reason.NO_APK)
                !Versions.isNewer(release.version, currentVersion) || release.version in stop?.stop.orEmpty() -> _state.value = UpdateState.UpToDate
                kept(app)?.first?.version != release.version && metered(app) -> _state.value = UpdateState.Available(release)
                else -> fetch(app, release, mayGoOn = { !metered(app) })
            }
        }
    }

    /** The download the reader asked for on a metered connection. */
    fun download(context: Context, release: Release) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        job = scope.launch { fetch(app, release) }
    }

    fun metered(context: Context) =
        context.getSystemService(android.net.ConnectivityManager::class.java)?.isActiveNetworkMetered != false

    /**
     * In the background: downloads and checks the newest release when it is newer than this version, has been out as long as
     * [catalog] says, and isn't stopped there. True when there is a checked update on the phone to install; throws when the
     * network failed it.
     */
    suspend fun fetchQuietly(context: Context, catalog: DataCatalog.Catalog, now: Long = System.currentTimeMillis(), mayGoOn: () -> Boolean): Boolean {
        val app = context.applicationContext
        val release = fetchLatest(BuildConfig.UPDATE_REPO) ?: return false
        if (!Versions.isNewer(release.version, currentVersion)) return false
        if (release.version in catalog.stop) {
            drop(app)
            return false
        }
        // Without the time it was published, the time this phone first saw it counts.
        val p = prefs(app)
        if (p.getString("seenVersion", null) != release.version) p.edit().putString("seenVersion", release.version).putLong("seenAt", now).apply()
        val since = release.publishedAt.takeIf { it > 0 } ?: p.getLong("seenAt", now)
        if (now - since < catalog.waitHours * 3_600_000L) return false
        fetch(app, release, quiet = true, mayGoOn)
        return note(app)?.first?.version == release.version
    }

    /**
     * Downloads the release's APK to the app's own files (not the cache, which Android may clear), going on from where a
     * download cut off before stopped, checks it and keeps a note of it. An APK already here and checked is used as it is.
     */
    private suspend fun fetch(app: Context, release: Release, quiet: Boolean = false, mayGoOn: () -> Boolean = { true }) = downloading.withLock {
        // What goes wrong in the background isn't the reader's concern: it is tried again at the next look.
        fun failed(reason: UpdateState.Reason, detail: String? = null) {
            _state.value = if (quiet) UpdateState.Idle else UpdateState.Failed(reason, detail)
        }
        kept(app)?.takeIf { it.first.version == release.version }?.let { (r, file) ->
            _state.value = UpdateState.Ready(r, file)
            return@withLock
        }
        _state.value = UpdateState.Downloading(release, 0f)
        try {
            File(app.cacheDir, "updates").deleteRecursively() // where 1.2.0 and older kept the download
            val sha = release.checksumUrl?.let { Checksums.parse(fetchText(it), release.apkName) }
            if (sha == null) {
                failed(UpdateState.Reason.CHECKSUM)
                return@withLock
            }
            val dir = dir(app).apply { mkdirs() }
            val file = File(dir, "itqan-${release.version}.apk")
            // The checksum is in the name, so the rest of one file is never added to the start of another.
            val part = File(dir, "${release.version}-${sha.take(8)}.part")
            dir.listFiles()?.forEach { if (it != part) it.delete() }
            forget(app)
            val size = release.apkSize.takeIf { it > 0 } ?: open(release.apkUrl).let { c -> c.contentLengthLong.also { c.disconnect() } }
            PackDownload(listOf(release.apkUrl), size, sha, size, sha, plain = true, mayGoOn = mayGoOn)
                .run(part, file, progress = { _state.value = UpdateState.Downloading(release, it) }, unpacking = {})
            if (!isValidPackage(app, file)) {
                file.delete()
                failed(UpdateState.Reason.PACKAGE)
                return@withLock
            }
            keep(app, release, file, sha)
            _state.value = UpdateState.Ready(release, file)
        } catch (e: PackDownload.Damaged) {
            failed(UpdateState.Reason.CHECKSUM)
        } catch (e: kotlinx.coroutines.CancellationException) {
            _state.value = UpdateState.Idle
            throw e
        } catch (e: Throwable) {
            failed(UpdateState.Reason.NETWORK, errorCode(e))
            if (quiet) throw e
        }
    }

    /**
     * On launch: an update that is now installed (or older than the app) is deleted; one still waiting shows in Settings.
     */
    fun restore(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val (release, file) = note(app) ?: return@launch
            if (!Versions.isNewer(release.version, currentVersion)) drop(app)
            else if (_state.value == UpdateState.Idle) _state.value = UpdateState.Ready(release, file)
        }
    }

    /** The checked update waiting on the phone, if it is newer than this version. Off the main thread. */
    fun waiting(context: Context): Pair<Release, File>? = kept(context)?.takeIf { Versions.isNewer(it.first.version, currentVersion) }

    /** Whether one is waiting, without reading the whole file. */
    fun hasWaiting(context: Context): Boolean = waitingVersion(context) != null

    fun waitingVersion(context: Context): String? = prefs(context).getString("version", null)?.takeIf { Versions.isNewer(it, currentVersion) }

    /** When the waiting update was downloaded, in epoch milliseconds. */
    fun waitingSince(context: Context): Long = prefs(context).getLong("keptAt", 0)

    /** Removes the waiting update and its file. */
    fun drop(context: Context) {
        forget(context)
        dir(context).deleteRecursively()
        if (_state.value is UpdateState.Ready) _state.value = UpdateState.Idle
    }

    /** When the app comes back to the front: if the reader has just allowed installs, the update they asked for goes on. */
    fun onResume(context: Context) {
        val p = prefs(context)
        if (p.getBoolean("askedPermission", false)) {
            p.edit().putBoolean("askedPermission", false).apply()
            if (canInstall(context)) installNow(context)
        }
    }

    /** Whether the reader has let Itqan install apps (Android's "Install unknown apps"). */
    fun canInstall(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun keep(context: Context, release: Release, file: File, sha256: String) {
        prefs(context).edit()
            .putString("version", release.version).putString("tag", release.tag).putString("apkName", release.apkName)
            .putString("pageUrl", release.pageUrl).putString("file", file.name).putString("sha256", sha256)
            .putLong("size", file.length()).putLong("keptAt", System.currentTimeMillis()).putLong("publishedAt", release.publishedAt)
            .apply()
    }

    private fun forget(context: Context) = prefs(context).edit().apply {
        for (k in listOf("version", "tag", "apkName", "pageUrl", "file", "sha256", "size", "keptAt", "publishedAt", "askedPermission", "tries")) remove(k)
    }.apply()

    /** The kept update and its file, checked again against its size and SHA-256; null (and forgotten) if anything is off. */
    private fun kept(context: Context): Pair<Release, File>? {
        val k = note(context)
        if (k != null && sha256(k.second).equals(prefs(context).getString("sha256", ""), ignoreCase = true)) return k
        if (prefs(context).contains("version")) {
            forget(context)
            k?.second?.delete()
        }
        return null
    }

    /** The kept update as noted down, without reading its file through. */
    private fun note(context: Context): Pair<Release, File>? {
        val p = prefs(context)
        val version = p.getString("version", null) ?: return null
        val file = File(dir(context), p.getString("file", null) ?: return null)
        if (!file.isFile || file.length() != p.getLong("size", -1)) return null
        val release = Release(
            version = version,
            tag = p.getString("tag", "") ?: "",
            notes = "",
            apkUrl = "",
            apkName = p.getString("apkName", file.name) ?: file.name,
            apkSize = file.length(),
            checksumUrl = null,
            pageUrl = p.getString("pageUrl", "") ?: "",
            publishedAt = p.getLong("publishedAt", 0),
        )
        return release to file
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * The reader's own tap (the button in Settings, or the one quiet notification where Android won't update by itself):
     * Android shows its "update this app?" screen, which also opens the app again afterwards.
     */
    fun installNow(context: Context) {
        val app = context.applicationContext
        if (!canInstall(app)) {
            prefs(app).edit().putBoolean("askedPermission", true).apply()
            openInstallPermissionSettings(app)
            return
        }
        scope.launch {
            val (release, file) = waiting(app) ?: run {
                _state.value = UpdateState.Idle
                return@launch
            }
            _state.value = UpdateState.Installing(release, file)
            runCatching { commit(app, file, quiet = false) }
                .onFailure { _state.value = UpdateState.Failed(UpdateState.Reason.INSTALL, it.message) }
        }
    }

    enum class Quiet { INSTALLED, NEEDS_TAP, FAILED }

    @Volatile private var quietAnswer: CompletableDeferred<Pair<Int, Int>>? = null

    /**
     * In the background: installs the waiting update without asking, as Android allows from version 12 to an app that
     * updates itself. Android closes the app to put it in, so a success is mostly never seen here; the new version starts
     * by itself and sets the alarms, the counter and the widgets again (SalahRescheduleReceiver). When Android wants the
     * reader's word after all, its screen isn't opened: the answer is [Quiet.NEEDS_TAP].
     */
    suspend fun installQuietly(context: Context, file: File): Quiet {
        val app = context.applicationContext
        val answer = CompletableDeferred<Pair<Int, Int>>().also { quietAnswer = it }
        return try {
            val id = commit(app, file, quiet = true)
            val (status, _) = withTimeoutOrNull(5 * 60_000L) { answer.await() } ?: return Quiet.FAILED
            when (status) {
                PackageInstaller.STATUS_SUCCESS -> Quiet.INSTALLED
                PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                    runCatching { app.packageManager.packageInstaller.abandonSession(id) }
                    Quiet.NEEDS_TAP
                }
                else -> Quiet.FAILED
            }
        } catch (e: IOException) {
            Quiet.FAILED
        } catch (e: SecurityException) {
            Quiet.NEEDS_TAP
        } finally {
            quietAnswer = null
        }
    }

    /** Hands the verified APK to Android's package installer; its answer comes to InstallResultReceiver. */
    private fun commit(app: Context, file: File, quiet: Boolean): Int {
        val installer = app.packageManager.packageInstaller
        // A session left from a try that never ended would keep its copy of the APK on the phone.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(
                    if (quiet) PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED else PackageInstaller.SessionParams.USER_ACTION_REQUIRED,
                )
            }
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            file.inputStream().use { input ->
                session.openWrite("itqan.apk", 0, file.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(app, InstallResultReceiver::class.java).setPackage(app.packageName).putExtra(EXTRA_QUIET, quiet)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(app, id, intent, flags).intentSender)
        }
        return id
    }

    internal const val EXTRA_QUIET = "com.hazem.itqan.QUIET"

    /** Counts a try at installing the waiting update quietly; false once it has been tried often enough. */
    fun mayTryAgain(context: Context): Boolean {
        val p = prefs(context)
        val n = p.getInt("tries", 0)
        p.edit().putInt("tries", n + 1).commit()
        return n < 5
    }

    /**
     * Another way in when Android's update screen doesn't come up: hands the same checked APK to Android's package
     * installer app, which shows its own "update this app?" screen.
     */
    fun installWithSystemInstaller(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Opens the system screen where the user lets Itqan install apps. */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    internal fun onInstallResult(status: Int, message: String?, confirm: Intent?, quiet: Boolean) {
        if (quiet) {
            if (BuildConfig.DEBUG) android.util.Log.i("ItqanUpdate", "quiet install: Android answered $status ${message.orEmpty()}")
            quietAnswer?.complete(status to 0)
            return
        }
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val st = _state.value
            if (confirm != null && st is UpdateState.Installing) _state.value = UpdateState.Confirm(st.release, st.file, confirm)
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            _state.value = UpdateState.Idle
        } else if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val st = _state.value
            // Closed without installing: the checked file stays, for its button or for when the app is closed.
            _state.value = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) when (st) {
                is UpdateState.Confirm -> UpdateState.Ready(st.release, st.file)
                is UpdateState.Installing -> UpdateState.Ready(st.release, st.file)
                else -> UpdateState.Idle
            }
            else UpdateState.Failed(UpdateState.Reason.INSTALL, message)
        }
    }

    private fun isValidPackage(context: Context, file: File): Boolean {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val info = (if (Build.VERSION.SDK_INT >= 33) pm.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))
        else pm.getPackageArchiveInfo(file.path, 0)) ?: return false
        val installed = if (Build.VERSION.SDK_INT >= 33) pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        else @Suppress("DEPRECATION") pm.getPackageInfo(context.packageName, 0)
        val newCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        val oldCode = if (Build.VERSION.SDK_INT >= 28) installed.longVersionCode else @Suppress("DEPRECATION") installed.versionCode.toLong()
        return info.packageName == context.packageName && newCode > oldCode
    }

    /**
     * The newest release of this build's channel. It asks GitHub's API first; when that fails (no answer, or GitHub
     * limiting requests from the network) it reads the release feed on github.com and builds the download addresses
     * from the tag, as every release names its files the same way. Null when no release of the channel has an APK.
     */
    private suspend fun fetchLatest(repo: String): Release? = withContext(Dispatchers.IO) {
        // A test build reads its own release, so that no test ever shows on the public channel.
        if (BuildConfig.TEST_FEED.isNotEmpty()) return@withContext Releases.parse(JSONObject(fetchText("${BuildConfig.TEST_FEED}/release.json")))
        if (!previewChannel) runCatching { Releases.parse(JSONObject(fetchText(LATEST.format(repo), accept = "application/vnd.github+json"))) }
            .getOrNull()?.let { return@withContext it }
        try {
            Releases.pick(JSONArray(fetchText(LIST.format(repo), accept = "application/vnd.github+json")), previewChannel)
        } catch (api: Throwable) {
            val feed = try {
                fetchText(FEED.format(repo), accept = "application/atom+xml")
            } catch (_: Throwable) {
                throw api
            }
            Releases.fromFeed(feed, repo, previewChannel)
        }
    }

    /** A short code for why a check or download failed, shown in words by the settings screen. */
    internal fun errorCode(e: Throwable?): String = when (e) {
        is UpdateHttpError -> when (e.status) {
            403, 429 -> "limit"
            else -> "http:${e.status}"
        }
        is java.net.UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> "offline"
        is java.net.SocketTimeoutException -> "timeout"
        is javax.net.ssl.SSLException -> "secure"
        is org.json.JSONException -> "broken"
        else -> "lost"
    }

    private fun open(url: String, accept: String? = null): HttpURLConnection {
        var target = URL(url)
        repeat(5) {
            val conn = (target.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Itqan-Android/${BuildConfig.VERSION_NAME}")
                accept?.let { setRequestProperty("Accept", it) }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location") ?: throw IOException("redirect without location")
                conn.disconnect()
                val next = URL(target, location)
                if (next.protocol != "https") throw IOException("insecure redirect")
                target = next
            } else if (code !in 200..299) {
                conn.disconnect()
                throw UpdateHttpError(code)
            } else {
                return conn
            }
        }
        throw IOException("too many redirects")
    }

    private fun fetchText(url: String, accept: String? = null): String {
        val conn = open(url, accept)
        return try {
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

/** Version names like 1.2.3 (a leading v and any -suffix are ignored). */
object Versions {
    fun parse(v: String): List<Int> =
        v.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
            .split('.').map { it.toIntOrNull() ?: 0 }

    fun compare(a: String, b: String): Int {
        val x = parse(a)
        val y = parse(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    fun isNewer(candidate: String, current: String) = compare(candidate, current) > 0
}

/** Reads `sha256sum` output: `<hex>  <file name>` lines, or a bare hex digest. */
object Checksums {
    fun parse(text: String, fileName: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val parts = line.split(Regex("\\s+"), limit = 2)
            val hex = parts[0].lowercase()
            if (!hex.matches(Regex("[0-9a-f]{64}"))) continue
            val name = parts.getOrNull(1)?.trimStart('*')
            if (name == null || name == fileName) return hex
        }
        return null
    }
}

/** Turns GitHub's release JSON into a [Release]; null when it has no APK asset. */
object Releases {
    /** True when [tag] is an app release of the channel: "v1.2.3-preview" for previews, "v1.2.3" for the signed app. */
    fun inChannel(tag: String, preview: Boolean): Boolean {
        if (!Regex("v\\d+(\\.\\d+)*(-preview)?").matches(tag)) return false
        return tag.endsWith("-preview") == preview
    }

    /** The newest release of the channel in GitHub's list of releases, or null. */
    fun pick(list: JSONArray, preview: Boolean): Release? =
        (0 until list.length()).mapNotNull { parse(list.getJSONObject(it), preview) }
            .maxWithOrNull { a, b -> Versions.compare(a.version, b.version) }

    /**
     * The newest release of the channel in the repository's Atom feed (github.com/OWNER/REPO/releases.atom), with its
     * download addresses built from the tag: the APK is itqan-<version>.apk and its checksum the same name with .sha256.
     */
    fun fromFeed(atom: String, repo: String, preview: Boolean): Release? {
        val tags = Regex("/releases/tag/([^\"'<>\\s]+)").findAll(atom).map { it.groupValues[1] }.distinct()
            .filter { inChannel(it, preview) }.toList()
        val tag = tags.maxWithOrNull { a, b -> Versions.compare(a, b) } ?: return null
        val name = "itqan-${tag.removePrefix("v")}.apk"
        val base = "https://github.com/$repo/releases/download/$tag/"
        return Release(
            version = tag.removePrefix("v"),
            tag = tag,
            notes = "",
            apkUrl = base + name,
            apkName = name,
            apkSize = 0,
            checksumUrl = "$base$name.sha256",
            pageUrl = "https://github.com/$repo/releases/tag/$tag",
        )
    }

    fun parse(json: JSONObject, preview: Boolean = false): Release? {
        if (json.optBoolean("draft")) return null
        val tag = json.getString("tag_name")
        // The signed app takes only full releases; previews are published as prereleases.
        if (!preview && json.optBoolean("prerelease")) return null
        if (!inChannel(tag, preview)) return null
        val assets = json.optJSONArray("assets") ?: return null
        var apk: JSONObject? = null
        var sum: JSONObject? = null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.getString("name")
            when {
                name.endsWith(".apk") && apk == null -> apk = a
                name.endsWith(".sha256") && sum == null -> sum = a
            }
        }
        apk ?: return null
        return Release(
            version = tag.removePrefix("v"),
            tag = tag,
            notes = json.optString("body", "").trim(),
            apkUrl = apk.getString("browser_download_url"),
            apkName = apk.getString("name"),
            apkSize = apk.optLong("size", 0),
            checksumUrl = sum?.getString("browser_download_url"),
            pageUrl = json.optString("html_url", ""),
            publishedAt = runCatching { java.time.Instant.parse(json.getString("published_at")).toEpochMilli() }.getOrDefault(0),
        )
    }
}
