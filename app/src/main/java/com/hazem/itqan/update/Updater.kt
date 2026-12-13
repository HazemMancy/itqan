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
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val fraction: Float) : UpdateState
    data class Verifying(val release: Release) : UpdateState
    data class ReadyToInstall(val release: Release, val file: File) : UpdateState
    /** Android must allow Itqan to install apps before the update can go in. */
    data class NeedsPermission(val release: Release, val file: File) : UpdateState
    data class Installing(val release: Release, val file: File) : UpdateState
    /**
     * Android's own "update this app?" screen is ready. The open screen of the app starts it (see UpdateDialog): Android
     * may refuse to open it from the background, which left the install waiting before 1.2.1.
     */
    data class Confirm(val release: Release, val file: File, val intent: Intent) : UpdateState
    data class Failed(val reason: Reason, val detail: String? = null) : UpdateState

    enum class Reason { NETWORK, NO_APK, CHECKSUM, PACKAGE, INSTALL }
}

/** A server answer other than success, kept apart so the error can say what the server said. */
class UpdateHttpError(val status: Int) : IOException("HTTP $status")

/**
 * The built-in updater. It reads the newest release of the app's GitHub repository for this build's channel, downloads its APK with progress,
 * checks it against the SHA-256 published with the release, and hands it to Android's package installer. Android only
 * accepts the update when it is signed with the same key as the installed app and has a higher versionCode.
 */
object Updater {
    /**
     * The repository's newest releases, prereleases included, which /releases/latest leaves out. Five is enough, since
     * the newest release always comes first, and it keeps the answer small: an older data release lists 600 files.
     */
    private const val LIST = "https://api.github.com/repos/%s/releases?per_page=5"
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

    fun reset() {
        val st = _state.value
        if (st !is UpdateState.Downloading && st !is UpdateState.Verifying && st !is UpdateState.Installing) _state.value = UpdateState.Idle
    }

    /** Closes the install step; the checked download stays for the next try. */
    fun closeInstall() {
        val st = _state.value
        if (st is UpdateState.Installing || st is UpdateState.Confirm || st is UpdateState.ReadyToInstall) _state.value = UpdateState.Idle
    }

    /** Checks GitHub for a newer release. [quiet] leaves the state Idle when there is nothing new (for the launch check). */
    fun check(quiet: Boolean = false, skipped: String? = null, onChecked: () -> Unit = {}) {
        if (job?.isActive == true) return
        if (!quiet) _state.value = UpdateState.Checking
        job = scope.launch {
            val result = runCatching { fetchLatest(BuildConfig.UPDATE_REPO) }
            onChecked()
            val release = result.getOrNull()
            // A check never interrupts a download or an install under way.
            val now = _state.value
            if (now !is UpdateState.Idle && now !is UpdateState.Checking && now !is UpdateState.UpToDate &&
                now !is UpdateState.Failed && now !is UpdateState.Available
            ) return@launch
            _state.value = when {
                result.isFailure -> if (quiet) UpdateState.Idle else UpdateState.Failed(UpdateState.Reason.NETWORK, errorCode(result.exceptionOrNull()))
                release == null -> if (quiet) UpdateState.Idle else UpdateState.Failed(UpdateState.Reason.NO_APK)
                Versions.isNewer(release.version, currentVersion) && !(quiet && release.version == skipped) -> UpdateState.Available(release)
                else -> if (quiet) UpdateState.Idle else UpdateState.UpToDate
            }
        }
    }

    /**
     * Downloads the release's APK to the app's own files (not the cache, which Android may clear), checks it, keeps a note
     * of it, and goes on to install it. An APK of the same version already downloaded and checked is used as it is.
     */
    fun download(context: Context, release: Release) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        _state.value = UpdateState.Downloading(release, 0f)
        job = scope.launch {
            try {
                kept(app)?.takeIf { it.first.version == release.version }?.let { (_, file) ->
                    _state.value = UpdateState.ReadyToInstall(release, file)
                    install(app, release, file)
                    return@launch
                }
                File(app.cacheDir, "updates").deleteRecursively() // where 1.2.0 and older kept the download
                forget(app)
                val dir = dir(app).apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val file = File(dir, "itqan-${release.version}.apk")
                val part = File(dir, file.name + ".part")
                val digest = MessageDigest.getInstance("SHA-256")
                open(release.apkUrl).let { conn ->
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
                    conn.inputStream.use { input ->
                        part.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var done = 0L
                            var lastShown = -1
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                digest.update(buf, 0, n)
                                done += n
                                val pct = if (total > 0) (done * 100 / total).toInt() else 0
                                if (pct != lastShown) {
                                    lastShown = pct
                                    _state.value = UpdateState.Downloading(release, (pct / 100f).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                    conn.disconnect()
                }
                _state.value = UpdateState.Verifying(release)
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                val expected = release.checksumUrl?.let { Checksums.parse(fetchText(it), release.apkName) }
                if (expected == null || !expected.equals(actual, ignoreCase = true) || !part.renameTo(file)) {
                    part.delete()
                    _state.value = UpdateState.Failed(UpdateState.Reason.CHECKSUM)
                    return@launch
                }
                if (!isValidPackage(app, file)) {
                    file.delete()
                    _state.value = UpdateState.Failed(UpdateState.Reason.PACKAGE)
                    return@launch
                }
                keep(app, release, file, actual)
                _state.value = UpdateState.ReadyToInstall(release, file)
                install(app, release, file)
            } catch (e: Throwable) {
                _state.value = UpdateState.Failed(UpdateState.Reason.NETWORK, errorCode(e))
            }
        }
    }

    /**
     * On launch: picks up a downloaded update. Android often closes the app while the user allows it to install apps,
     * which used to lose the download. If the user was on that step, the install goes on by itself once it is allowed.
     * An update that is now installed (or older than the app) is deleted.
     */
    fun restore(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val (release, file) = kept(app) ?: return@launch
            if (!Versions.isNewer(release.version, currentVersion)) {
                forget(app)
                dir(app).deleteRecursively()
                return@launch
            }
            if (_state.value != UpdateState.Idle && _state.value !is UpdateState.Available) return@launch
            if (prefs(app).getBoolean("askedPermission", false)) install(app, release, file)
        }
    }

    /** When the app comes back to the front: if the user has just allowed installs, the update goes on by itself. */
    fun onResume(context: Context) {
        val st = _state.value
        if (st is UpdateState.NeedsPermission && canInstall(context)) install(context, st.release, st.file)
    }

    private fun canInstall(context: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun keep(context: Context, release: Release, file: File, sha256: String) {
        prefs(context).edit()
            .putString("version", release.version).putString("tag", release.tag).putString("apkName", release.apkName)
            .putString("pageUrl", release.pageUrl).putString("file", file.name).putString("sha256", sha256)
            .putLong("size", file.length()).putBoolean("askedPermission", false)
            .apply()
    }

    private fun forget(context: Context) = prefs(context).edit().clear().apply()

    /** The kept update and its file, checked again against its size and SHA-256; null (and forgotten) if anything is off. */
    private fun kept(context: Context): Pair<Release, File>? {
        val p = prefs(context)
        val version = p.getString("version", null) ?: return null
        val file = File(dir(context), p.getString("file", null) ?: return null)
        val ok = file.isFile && file.length() == p.getLong("size", -1) &&
            sha256(file).equals(p.getString("sha256", ""), ignoreCase = true)
        if (!ok) {
            forget(context)
            file.delete()
            return null
        }
        val release = Release(
            version = version,
            tag = p.getString("tag", "") ?: "",
            notes = "",
            apkUrl = "",
            apkName = p.getString("apkName", file.name) ?: file.name,
            apkSize = file.length(),
            checksumUrl = null,
            pageUrl = p.getString("pageUrl", "") ?: "",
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

    /** Hands the verified APK to Android's package installer, which asks the user to confirm. */
    fun install(context: Context, release: Release, file: File) {
        val app = context.applicationContext
        if (!canInstall(app)) {
            prefs(app).edit().putBoolean("askedPermission", true).apply()
            _state.value = UpdateState.NeedsPermission(release, file)
            return
        }
        prefs(app).edit().putBoolean("askedPermission", false).apply()
        _state.value = UpdateState.Installing(release, file)
        scope.launch {
            try {
                val installer = app.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(app.packageName)
                    setSize(file.length())
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                }
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    file.inputStream().use { input ->
                        session.openWrite("itqan.apk", 0, file.length()).use { out ->
                            input.copyTo(out)
                            session.fsync(out)
                        }
                    }
                    val intent = Intent(app, InstallResultReceiver::class.java).setPackage(app.packageName)
                    val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                    val pending = PendingIntent.getBroadcast(app, id, intent, flags)
                    session.commit(pending.intentSender)
                }
            } catch (e: Throwable) {
                _state.value = UpdateState.Failed(UpdateState.Reason.INSTALL, e.message)
            }
        }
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

    internal fun onInstallResult(status: Int, message: String?, confirm: Intent?) {
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val st = _state.value
            if (confirm != null && st is UpdateState.Installing) _state.value = UpdateState.Confirm(st.release, st.file, confirm)
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            _state.value = UpdateState.Idle
        } else if (status != PackageInstaller.STATUS_PENDING_USER_ACTION) {
            _state.value = if (status == PackageInstaller.STATUS_FAILURE_ABORTED) UpdateState.Idle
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
        )
    }
}
