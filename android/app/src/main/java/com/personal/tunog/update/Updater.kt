package com.personal.tunog.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import com.personal.tunog.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Keeps the app up to date from the GitHub releases of MishaalKallun/Phoenix-vinyl.
 *
 * Every few hours it looks at the latest release; a higher build number is downloaded in the
 * background and checked (same app, same signature). It's installed when the app is closed
 * and nothing is playing, so music is never cut off. The very first update asks for a tap
 * (and permission to install apps); after that Android lets the app update itself silently.
 */
object Updater {
    private const val REPO = "MishaalKallun/Phoenix-vinyl"
    private const val EVERY_MS = 3 * 60 * 60 * 1000L

    data class State(
        val checking: Boolean = false,
        /** Build number of a downloaded, checked update waiting to be installed. */
        val ready: Int? = null,
        /** Android wants a tap before installing (the first update, or install permission). */
        val needsTap: Boolean = false,
        val message: String? = null,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private val lock = Mutex()
    private var confirm: Intent? = null

    val current: Int get() = BuildConfig.VERSION_CODE

    private fun dir(c: Context) = File(c.filesDir, "update").apply { mkdirs() }
    private fun apk(c: Context, build: Int) = File(dir(c), "phoenix-vinyl-$build.apk")

    private fun prefs(c: Context) = c.getSharedPreferences("tunog", Context.MODE_PRIVATE)

    /** Looks for a newer build (at most every few hours unless [force]) and downloads it. */
    suspend fun check(c: Context, force: Boolean = false) = lock.withLock {
        val p = prefs(c)
        if (!force && System.currentTimeMillis() - p.getLong("update_checked", 0L) < EVERY_MS) {
            findDownloaded(c); return@withLock
        }
        _state.value = _state.value.copy(checking = true, message = null)
        val msg = runCatching { withContext(Dispatchers.IO) { fetch(c) } }.getOrElse { "Couldn't check for updates: ${it.message ?: it.javaClass.simpleName}" }
        p.edit().putLong("update_checked", System.currentTimeMillis()).apply()
        _state.value = _state.value.copy(checking = false, message = msg)
        // the app was closed while it downloaded: install now if nothing is playing
        if (_state.value.ready != null) installIfIdle(c.applicationContext)
    }

    /** Is the app on screen? (Set by the main screen.) */
    @Volatile var foreground = false

    /** Installs the waiting update if the app isn't on screen and no music is playing. */
    suspend fun installIfIdle(c: Context) = withContext(Dispatchers.Main) {
        val s = _state.value
        if (s.ready != null && !s.needsTap && !foreground && com.personal.tunog.playback.Widget.player?.isPlaying != true) install(c)
    }

    private fun get(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        setRequestProperty("User-Agent", "PhoenixVinyl/${BuildConfig.VERSION_NAME}")
        setRequestProperty("Accept", "application/vnd.github+json")
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
    }

    private fun fetch(c: Context): String {
        // remove builds that are already installed
        dir(c).listFiles()?.forEach { f -> buildOf(f.name)?.let { if (it <= current) f.delete() } }
        val conn = get("https://api.github.com/repos/$REPO/releases/latest")
        val json = try {
            if (conn.responseCode == 404) return "No releases yet"
            if (conn.responseCode !in 200..299) return "GitHub answered ${conn.responseCode}"
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally { conn.disconnect() }
        val build = Regex("\\d+").find(json.optString("tag_name"))?.value?.toIntOrNull() ?: return "The latest release has no build number"
        if (build <= current) { _state.value = _state.value.copy(ready = null); return "Up to date (build $current)" }
        val assets = json.getJSONArray("assets")
        val url = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
            ?: return "Build $build has no APK attached"
        val target = apk(c, build)
        if (!target.exists() || !verify(c, target, build)) {
            val part = File(dir(c), "download.part")
            val d = get(url)
            try {
                if (d.responseCode !in 200..299) return "Download failed (${d.responseCode})"
                d.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
            } finally { d.disconnect() }
            if (!verify(c, part, build)) { part.delete(); return "Build $build didn't pass the check, so it wasn't installed" }
            part.renameTo(target)
        }
        // a prompt still waiting for an older build must not install that one instead
        if (_state.value.ready != build) confirm = null
        _state.value = _state.value.copy(ready = build, needsTap = if (confirm == null) false else _state.value.needsTap)
        return "Build $build is ready; it installs when the app is closed and nothing is playing"
    }

    /** An update downloaded earlier (e.g. before a restart). */
    private fun findDownloaded(c: Context) {
        val best = dir(c).listFiles()?.mapNotNull { f -> buildOf(f.name)?.takeIf { it > current }?.let { it to f } }?.maxByOrNull { it.first }
        if (best != null && _state.value.ready == null && verify(c, best.second, best.first)) _state.value = _state.value.copy(ready = best.first)
    }

    private fun buildOf(name: String) = Regex("phoenix-vinyl-(\\d+)\\.apk").matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()

    /** The file is this app, the promised build, and signed with the same key as the installed one. */
    @Suppress("DEPRECATION")
    private fun verify(c: Context, f: File, build: Int): Boolean = runCatching {
        val pm = c.packageManager
        val info = pm.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
        if (info.packageName != c.packageName || info.longVersionCode != build.toLong()) return false
        val mine = pm.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
        val theirs = info.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
        mine != null && mine == theirs
    }.getOrDefault(false)

    /**
     * Installs the waiting update. Call only when the app isn't in use and nothing plays:
     * the app is closed and restarted by Android as part of it.
     */
    fun install(c: Context) {
        val build = _state.value.ready ?: return
        val f = apk(c, build)
        if (!f.exists()) { _state.value = _state.value.copy(ready = null); return }
        runCatching {
            val pi = c.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(c.packageName)
                setSize(f.length())
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = pi.createSession(params)
            pi.openSession(id).use { s ->
                s.openWrite("base.apk", 0, f.length()).use { out ->
                    f.inputStream().use { it.copyTo(out) }
                    s.fsync(out)
                }
                val done = PendingIntent.getBroadcast(
                    c, id, Intent(c, InstallResult::class.java).setPackage(c.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                s.commit(done.intentSender)
            }
        }.onFailure { _state.value = _state.value.copy(message = "Couldn't install: ${it.message}") }
    }

    /** Opens Android's "install this update?" screen; only from the app in front. */
    fun confirm(c: Context) {
        val i = confirm ?: return install(c)
        confirm = null
        _state.value = _state.value.copy(needsTap = false)
        runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    internal fun onResult(c: Context, i: Intent) {
        when (i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                confirm = i.getParcelableExtra(Intent.EXTRA_INTENT)
                _state.value = _state.value.copy(needsTap = confirm != null, message = "Tap to install the update")
            }
            PackageInstaller.STATUS_SUCCESS -> _state.value = _state.value.copy(ready = null, needsTap = false, message = "Updated")
            else -> _state.value = _state.value.copy(
                needsTap = false,
                message = "Update not installed: ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "unknown reason"}",
            )
        }
    }
}

/** Android's answer to an install. */
class InstallResult : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.onResult(context, intent)
}
