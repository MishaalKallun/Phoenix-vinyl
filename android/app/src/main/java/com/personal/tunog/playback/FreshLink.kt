package com.personal.tunog.playback

import android.net.Uri
import android.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.personal.tunog.TunogApp

/**
 * YouTube's links stop working after some hours, and at once when the phone gets another internet
 * address (Wi-Fi to mobile data, or between mobile networks). YouTube then answers "403". This gets
 * a new link and carries on from the same place, so the player never notices.
 */
@UnstableApi
class FreshLink private constructor(private val app: TunogApp, private val http: DataSource) : DataSource by http {

    override fun open(spec: DataSpec): Long {
        val key = spec.key
        val id = key?.substringAfter(':')
        val renew: ((String) -> String)? = when {
            id == null -> null
            key.startsWith("yt:") -> { dead ->
                val new = app.youtube.renewAudio(id, dead)
                // another encoding can't be joined to what has been read already
                if (new.version != com.personal.tunog.youtube.YouTubeRepository.versionOf(dead)) throw StreamChangedException()
                new.url
            }
            key.startsWith(VIDEO) -> { dead -> app.youtube.renewVideo(id, dead).url }
            else -> null
        }
        if (renew == null) return http.open(spec)
        return withFreshLink(
            spec.uri.toString(), renew,
            refused = { it is HttpDataSource.InvalidResponseCodeException && (it.responseCode == 403 || it.responseCode == 410) },
            // the phone may still be changing over to the other network
            pause = { n -> Log.i("FreshLink", "link for $key refused, getting a new one ($n)"); http.close(); if (n > 1) Thread.sleep(1500) },
        ) { url -> http.open(spec.buildUpon().setUri(Uri.parse(url)).build()) }
    }

    class Factory(private val app: TunogApp, private val http: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = FreshLink(app, http.createDataSource())
    }

    companion object { const val VIDEO = "ytv:" }
}

/** Opens [url], or when it's [refused] a new link from [renew], up to [tries] new ones. */
internal fun <T> withFreshLink(
    url: String, renew: (String) -> String, refused: (Exception) -> Boolean, pause: (Int) -> Unit, tries: Int = 3, open: (String) -> T,
): T {
    var link = url
    var n = 0
    while (true) {
        try {
            return open(link)
        } catch (e: java.io.IOException) {
            if (!refused(e) || n >= tries) throw e
            n++
            pause(n)
            link = try { renew(link) } catch (r: StreamChangedException) { throw r } catch (r: InterruptedException) { throw java.io.InterruptedIOException() } catch (r: Exception) { e.addSuppressed(r); throw e }
        }
    }
}
