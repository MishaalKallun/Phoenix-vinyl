package com.personal.tunog.data

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("tunog", Context.MODE_PRIVATE)

    /** Google OAuth refresh token (app-private storage). */
    var refreshToken: String?
        get() = sp.getString("google_refresh", null)
        set(v) = sp.edit().putString("google_refresh", v).apply()

    val driveConnected: Boolean get() = refreshToken != null

    /** Music folder on the device (a folder-picker address), and its name. */
    var localFolderUri: String?
        get() = sp.getString("local_folder", null)
        set(v) = sp.edit().putString("local_folder", v).apply()
    var localFolderName: String?
        get() = sp.getString("local_folder_name", null)
        set(v) = sp.edit().putString("local_folder_name", v).apply()

    /** Driving mode's own volume, kept between rides. */
    var rideVolume: Float
        get() = sp.getFloat("ride_volume", 0.8f)
        set(v) = sp.edit().putFloat("ride_volume", v).apply()

    /** What you drive (a Vehicle's name); null until it's been picked. */
    var vehicle: String?
        get() = sp.getString("vehicle", null)
        set(v) = sp.edit().putString("vehicle", v).apply()

    fun token(key: String): String? = sp.getString(key, null)
    fun setToken(key: String, v: String?) = sp.edit().putString(key, v).apply()

    /** "Vinyl" | "CD" | "Cassette" */
    var playerStyle: String
        get() = sp.getString("player_style", "Vinyl")!!
        set(v) = sp.edit().putString("player_style", v).apply()

    /** "System" | "Dark" | "Light" */
    var themeMode: String
        get() = sp.getString("theme_mode", "System")!!
        set(v) = sp.edit().putString("theme_mode", v).apply()

    var artColors: Boolean
        get() = sp.getBoolean("art_colors", true)
        set(v) = sp.edit().putBoolean("art_colors", v).apply()

    /** "System" | "Portrait" | "Landscape" */
    var orientation: String
        get() = sp.getString("orientation", "System")!!
        set(v) = sp.edit().putString("orientation", v).apply()

    /** Your own main / accent colours (ARGB), 0 = the style's own. */
    var mainColor: Int
        get() = sp.getInt("main_color", 0)
        set(v) = sp.edit().putInt("main_color", v).apply()

    var accentColor: Int
        get() = sp.getInt("accent_color", 0)
        set(v) = sp.edit().putInt("accent_color", v).apply()

    var cleanLook: Boolean
        get() = sp.getBoolean("clean_look", false)
        set(v) = sp.edit().putBoolean("clean_look", v).apply()

    var font: String
        get() = sp.getString("font", "Style")!!
        set(v) = sp.edit().putString("font", v).apply()

    /** Fade each song out and the next one in. */
    var fadeTransitions: Boolean
        get() = sp.getBoolean("fade_transitions", false)
        set(v) = sp.edit().putBoolean("fade_transitions", v).apply()

    /** Play again when headphones come back within an hour of being unplugged. */
    var resumeOnConnect: Boolean
        get() = sp.getBoolean("resume_on_connect", true)
        set(v) = sp.edit().putBoolean("resume_on_connect", v).apply()

    /** Show the style's own picture (record, disc, tape…) on the lock screen and notification. */
    var styledLockArt: Boolean
        get() = sp.getBoolean("styled_lock_art", true)
        set(v) = sp.edit().putBoolean("styled_lock_art", v).apply()

    var albumsAsCrate: Boolean
        get() = sp.getBoolean("albums_crate", true)
        set(v) = sp.edit().putBoolean("albums_crate", v).apply()

    /** Sort order names for the Albums / Songs / Artists tabs. */
    var albumSort: String
        get() = sp.getString("album_sort", "Title")!!
        set(v) = sp.edit().putString("album_sort", v).apply()

    var songSort: String
        get() = sp.getString("song_sort", "Title")!!
        set(v) = sp.edit().putString("song_sort", v).apply()

    var artistSort: String
        get() = sp.getString("artist_sort", "Name")!!
        set(v) = sp.edit().putString("artist_sort", v).apply()

    var rootFolderId: String?
        get() = sp.getString("root_id", null)
        set(v) = sp.edit().putString("root_id", v).apply()

    var rootFolderName: String?
        get() = sp.getString("root_name", null)
        set(v) = sp.edit().putString("root_name", v).apply()

    var cacheLimitGb: Int
        get() = sp.getInt("cache_gb", 8)
        set(v) = sp.edit().putInt("cache_gb", v).apply()

    var radioFavorites: Set<String>
        get() = sp.getStringSet("radio_favs", emptySet())!!.toSet()
        set(v) = sp.edit().putStringSet("radio_favs", v).apply()
}
