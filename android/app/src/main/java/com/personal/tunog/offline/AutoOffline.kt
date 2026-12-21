package com.personal.tunog.offline

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import com.personal.tunog.TunogApp
import com.personal.tunog.playlist.PlaylistRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * "Keep liked songs offline": whenever the player is on Wi-Fi and charging, liked songs that
 * aren't saved yet are downloaded; unliking a song removes the copy this made (copies you
 * saved yourself stay). Checks when the app starts, when you like a song, and when the
 * charger or Wi-Fi comes and goes while the app is running.
 */
class AutoOffline(private val app: TunogApp) {
    private val prefs = app.getSharedPreferences("auto_offline", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())

    private val _enabled = MutableStateFlow(prefs.getBoolean("liked", false))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private var autoPinned: Set<String>
        get() = prefs.getStringSet("pinned", emptySet())!!.toSet()
        set(v) { prefs.edit().putStringSet("pinned", v).apply() }

    fun setEnabled(on: Boolean) {
        _enabled.value = on
        prefs.edit().putBoolean("liked", on).apply()
        sync()
    }

    fun start() {
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = sync()
        }, IntentFilter().apply { addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED) })
        app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { main.post { sync() } }
        })
        main.postDelayed({ sync() }, 5000)
    }

    /** True when downloading lots won't cost data or battery. */
    fun conditionsMet(): Boolean {
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        val unmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val battery = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        return unmetered && plugged
    }

    /** Brings offline copies in line with the liked songs. Main thread. */
    fun sync() {
        val liked = app.playlists.playlists.value.find { it.id == PlaylistRepository.LIKED }?.entries ?: emptyList()
        val likedIds = liked.map { it.mediaId }.toSet()
        val pins = app.offline.pins.value
        // unliked (or feature off): remove only the copies this feature made
        val drop = autoPinned.filter { !_enabled.value || it !in likedIds }
        if (drop.isNotEmpty()) {
            app.offline.unpin(drop)
            autoPinned = autoPinned - drop.toSet()
        }
        if (!_enabled.value || !conditionsMet()) return
        // wait until the saved-songs list is known, so copies you made yourself aren't claimed
        if (!app.offline.manager.isInitialized) { main.postDelayed({ sync() }, 3000); return }
        val library = app.library.tracks.value.associateBy { it.id }
        val missing = liked.filter { pins[it.mediaId] == null || pins[it.mediaId]?.failed == true }
        if (missing.isEmpty()) return
        app.offline.pin(missing.map { it.toMediaItem(library) })
        autoPinned = autoPinned + missing.filter { pins[it.mediaId] == null }.map { it.mediaId }
    }
}
