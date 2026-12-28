package com.personal.tunog

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.personal.tunog.data.Prefs
import com.personal.tunog.drive.DriveAuth
import com.personal.tunog.drive.DriveClient
import com.personal.tunog.library.LibraryRepository
import com.personal.tunog.lyrics.LyricsRepository
import com.personal.tunog.offline.OfflineStore
import com.personal.tunog.playlist.PlaylistRepository
import com.personal.tunog.youtube.YouTubeAccount
import com.personal.tunog.playback.HibyDirect
import com.personal.tunog.playback.SleepTimer
import com.personal.tunog.radio.RadioRepository
import com.personal.tunog.youtube.YouTubeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import com.personal.tunog.ui.theme.Look
import com.personal.tunog.ui.theme.PlayerStyle
import com.personal.tunog.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TunogApp : Application(), coil.ImageLoaderFactory {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Covers: up to a fifth of the app's memory for decoded images (enough for a screen of
     * racks and lists), and a 150 MB disk cache for covers fetched over the internet
     * (radio logos, YouTube thumbnails). Album covers from Drive are already local files.
     */
    override fun newImageLoader(): coil.ImageLoader = coil.ImageLoader.Builder(this)
        .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.2).build() }
        .diskCache { coil.disk.DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(150L * 1024 * 1024).build() }
        .respectCacheHeaders(false)
        .components { add(com.personal.tunog.ui.Covers.Loader) }
        .build()

    lateinit var prefs: Prefs; private set
    lateinit var driveAuth: DriveAuth; private set
    lateinit var drive: DriveClient; private set
    lateinit var library: LibraryRepository; private set
    lateinit var radio: RadioRepository; private set
    lateinit var hiby: HibyDirect; private set
    lateinit var youtube: YouTubeRepository; private set
    lateinit var ytAuth: DriveAuth; private set
    lateinit var ytAccount: YouTubeAccount; private set
    lateinit var playlists: PlaylistRepository; private set
    lateinit var offline: OfflineStore; private set
    lateinit var lyrics: LyricsRepository; private set

    val databaseProvider by lazy { StandaloneDatabaseProvider(this) }

    private val _look = MutableStateFlow(Look(PlayerStyle.Vinyl, ThemeMode.System, true))
    val look: StateFlow<Look> = _look.asStateFlow()

    fun setLook(look: Look) {
        _look.value = look
        prefs.playerStyle = look.style.name
        prefs.themeMode = look.mode.name
        prefs.artColors = look.artColors
        prefs.mainColor = look.mainColor ?: 0
        prefs.accentColor = look.accentColor ?: 0
        prefs.cleanLook = look.clean
        prefs.font = look.font.name
        com.personal.tunog.library.TidyTitle.enabled = look.clean
        // the home-screen widget wears the style and font too
        com.personal.tunog.playback.Widget.update(this, com.personal.tunog.playback.Widget.player)
    }

    /** What you drive, for directions; null until it's been picked, which counts as a small motorbike. */
    private val _vehicle = MutableStateFlow<com.personal.tunog.riding.Vehicle?>(null)
    val vehicle: StateFlow<com.personal.tunog.riding.Vehicle?> = _vehicle.asStateFlow()
    fun setVehicle(v: com.personal.tunog.riding.Vehicle) { _vehicle.value = v; prefs.vehicle = v.name }

    private val _orientation = MutableStateFlow("System")
    val orientation: StateFlow<String> = _orientation.asStateFlow()
    fun setOrientation(v: String) { _orientation.value = v; prefs.orientation = v }
    /** Driving mode is open (asked for from Now Playing or Settings). */
    val riding = MutableStateFlow(false)
    /**
     * The app's own volume while driving mode is open (0–1), applied by the player on top of
     * fades. It never touches the phone's volume, so Android's "too loud" warning can't appear.
     * Exactly 1 outside driving mode.
     */
    val rideVolume = MutableStateFlow(1f)
    val sleepTimer by lazy { SleepTimer(appScope) }
    val eq by lazy { com.personal.tunog.playback.EqStore(this) }
    val abLoop = com.personal.tunog.playback.AbLoop()
    val output by lazy { com.personal.tunog.playback.OutputMonitor(this) }
    val autoOffline by lazy { com.personal.tunog.offline.AutoOffline(this) }
    val history by lazy { com.personal.tunog.history.HistoryStore(this, appScope) }
    val ytForYou by lazy { com.personal.tunog.youtube.YtForYou(history, youtube, appScope) }
    val scrobbler by lazy { com.personal.tunog.history.Scrobbler(this, prefs, appScope) { library.rawTracks() } }
    val smartLists by lazy { com.personal.tunog.library.SmartListStore(this) }

    /** Show romaji under Japanese titles. */
    val showRomaji by lazy { MutableStateFlow(getSharedPreferences("tunog", MODE_PRIVATE).getBoolean("show_romaji", true)) }
    fun setShowRomaji(on: Boolean) {
        showRomaji.value = on
        getSharedPreferences("tunog", MODE_PRIVATE).edit().putBoolean("show_romaji", on).apply()
    }

    /** Likes or unlikes a song, keeping the offline copies of liked songs up to date. */
    fun toggleLike(e: com.personal.tunog.playlist.Entry): Boolean =
        playlists.toggleLike(e).also { autoOffline.sync() }

    /** Routes recorded in driving mode. They show where you live and work, so they stay out of backups. */
    val rideRoutes by lazy { com.personal.tunog.riding.RouteBook(File(noBackupFilesDir, "routes")) }

    /** Local copy of streamed Drive files (least-recently-played files are evicted first). */
    val mediaCache: SimpleCache by lazy {
        SimpleCache(
            File(filesDir, "media-cache"),
            LeastRecentlyUsedCacheEvictor(prefs.cacheLimitGb * GB),
            databaseProvider
        )
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        _look.value = Look(
            PlayerStyle.of(prefs.playerStyle),
            runCatching { ThemeMode.valueOf(prefs.themeMode) }.getOrDefault(ThemeMode.System),
            prefs.artColors,
            prefs.mainColor.takeIf { it != 0 },
            prefs.accentColor.takeIf { it != 0 },
            prefs.cleanLook,
            com.personal.tunog.ui.theme.AppFont.of(prefs.font),
        )
        com.personal.tunog.library.TidyTitle.enabled = prefs.cleanLook
        _orientation.value = prefs.orientation
        _vehicle.value = com.personal.tunog.riding.Vehicle.of(prefs.vehicle)
        driveAuth = DriveAuth(this, prefs, appScope)
        drive = DriveClient(driveAuth)
        library = LibraryRepository(this, prefs, drive, driveAuth, appScope)
        radio = RadioRepository(this, prefs, appScope)
        youtube = YouTubeRepository(appScope)
        ytAuth = DriveAuth(
            this, prefs, appScope,
            oauthScope = DriveAuth.YOUTUBE_READONLY,
            tokenKey = "youtube_refresh",
            grantText = "Phoenix Vinyl can now read your YouTube playlists.",
        )
        ytAccount = YouTubeAccount(ytAuth)
        playlists = PlaylistRepository(this, appScope)
        offline = OfflineStore(this, appScope)
        lyrics = LyricsRepository(this, drive, library)
        hiby = HibyDirect(this)
        hiby.start()
        autoOffline.start()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(OfflineStore.CHANNEL, "Offline downloads", NotificationManager.IMPORTANCE_LOW)
        )
    }

    companion object {
        const val GB = 1024L * 1024L * 1024L
    }
}

val Context.app: TunogApp get() = applicationContext as TunogApp
