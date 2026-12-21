package com.personal.tunog.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Backs up what you've made in the app — playlists and likes, EQ profiles, tag fixes, chosen
 * lyrics and their timing, listening history, learned loudness and settings — into one file
 * in Download/Phoenix Vinyl/Backup, and restores it (on this player or a new phone).
 * Sign-ins and the music cache aren't included.
 */
object Backup {
    private val files = listOf(
        "playlists.json", "eq.json", "tag_edits.json", "history.json", "loudness.json", "romaji2.json", "resume.json", "smartlists.json",
    )
    private val prefs = listOf("tunog", "lyrics_offsets", "auto_offline")
    private val secretKeys = setOf("google_refresh", "youtube_refresh")

    fun export(context: Context): String {
        val dir = context.filesDir
        val o = JSONObject().put("app", "Phoenix Vinyl").put("version", 1).put("made", System.currentTimeMillis())
        val f = JSONObject()
        for (name in files) File(dir, name).takeIf { it.exists() }?.let { f.put(name, it.readText()) }
        // chosen lyrics (small text files)
        File(dir, "lyrics").listFiles()?.forEach { if (it.length() < 512 * 1024) f.put("lyrics/${it.name}", it.readText()) }
        o.put("files", f)
        val p = JSONObject()
        for (name in prefs) {
            val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val m = JSONObject()
            for ((k, v) in sp.all) {
                if (k in secretKeys) continue // sign-ins stay on the device
                when (v) {
                    is Set<*> -> m.put(k, JSONObject().put("set", org.json.JSONArray(v.toList())))
                    is Boolean, is Int, is Long, is Float, is String -> m.put(k, JSONObject().put(v.javaClass.simpleName, v))
                }
            }
            p.put(name, m)
        }
        o.put("prefs", p)

        val name = "phoenix-vinyl-backup-" + SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(Date()) + ".json"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Phoenix Vinyl/Backup")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw java.io.IOException("Couldn't create the backup file")
        context.contentResolver.openOutputStream(uri)?.use { it.write(o.toString().toByteArray()) }
        return "Download/Phoenix Vinyl/Backup/$name"
    }

    /** Writes a backup's contents back. The app must restart afterwards to pick them up. */
    fun restore(context: Context, uri: Uri) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw java.io.IOException("Couldn't read the file")
        val o = JSONObject(text)
        require(o.optString("app") == "Phoenix Vinyl") { "That isn't a Phoenix Vinyl backup" }
        val dir = context.filesDir
        val f = o.getJSONObject("files")
        for (k in f.keys()) {
            if (k.contains("..")) continue
            val target = File(dir, k)
            target.parentFile?.mkdirs()
            target.writeText(f.getString(k))
        }
        val p = o.optJSONObject("prefs") ?: JSONObject()
        for (name in p.keys()) {
            if (name !in prefs) continue
            val m = p.getJSONObject(name)
            val e = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            for (k in m.keys()) {
                if (k in secretKeys) continue
                val v = m.getJSONObject(k)
                when {
                    v.has("set") -> e.putStringSet(k, v.getJSONArray("set").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
                    v.has("Boolean") -> e.putBoolean(k, v.getBoolean("Boolean"))
                    v.has("Integer") -> e.putInt(k, v.getInt("Integer"))
                    v.has("Long") -> e.putLong(k, v.getLong("Long"))
                    v.has("Float") -> e.putFloat(k, v.getDouble("Float").toFloat())
                    v.has("String") -> e.putString(k, v.getString("String"))
                }
            }
            e.commit()
        }
    }
}
