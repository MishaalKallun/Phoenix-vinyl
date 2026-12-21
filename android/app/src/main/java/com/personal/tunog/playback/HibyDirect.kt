package com.personal.tunog.playback

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * HiBy firmware routes apps listed in the global setting `direct_support_app_list`
 * to a DIRECT output (no Android mixer / resampler) on the headphone outputs.
 * HiBy syncs that list from its servers, so we watch it and re-add ourselves
 * whenever it changes. Writing it needs WRITE_SECURE_SETTINGS, granted once via adb.
 */
class HibyDirect(private val context: Context) {

    data class Status(val isHiby: Boolean, val canWrite: Boolean, val listed: Boolean)

    private val pkg = context.packageName
    private val _status = MutableStateFlow(read())
    val status: StateFlow<Status> = _status.asStateFlow()

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            ensure()
        }
    }

    fun start() {
        if (!isHiby) return
        context.contentResolver.registerContentObserver(Settings.Global.getUriFor(KEY), false, observer)
        ensure()
    }

    /** Makes sure this app is on the list. Returns true if it is. */
    fun ensure(): Boolean {
        if (!isHiby) return false
        val cr = context.contentResolver
        val raw = Settings.Global.getString(cr, KEY)
        if (!isListed(raw) && canWrite()) {
            try {
                val obj = parse(raw)
                obj.getJSONArray("list").put(JSONObject().put("packageName", pkg))
                Settings.Global.putString(cr, KEY, obj.toString())
                Log.i(TAG, "Added $pkg to $KEY")
            } catch (e: Exception) {
                Log.w(TAG, "Could not update $KEY", e)
            }
        }
        val s = read()
        _status.value = s
        return s.listed
    }

    private fun read() = Status(
        isHiby = isHiby,
        canWrite = canWrite(),
        listed = isHiby && isListed(Settings.Global.getString(context.contentResolver, KEY))
    )

    private fun canWrite() =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private fun parse(raw: String?): JSONObject {
        val obj = try { JSONObject(raw ?: "") } catch (e: Exception) { JSONObject() }
        if (obj.optJSONArray("list") == null) obj.put("list", JSONArray())
        return obj
    }

    private fun isListed(raw: String?): Boolean {
        val list = parse(raw).getJSONArray("list")
        for (i in 0 until list.length()) {
            if (list.optJSONObject(i)?.optString("packageName") == pkg) return true
        }
        return false
    }

    companion object {
        const val KEY = "direct_support_app_list"
        private const val TAG = "HibyDirect"
        val isHiby: Boolean = Build.MANUFACTURER.equals("HiBy", ignoreCase = true)
    }
}
