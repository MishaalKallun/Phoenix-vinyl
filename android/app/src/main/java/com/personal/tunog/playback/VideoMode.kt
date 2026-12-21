package com.personal.tunog.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.personal.tunog.TunogApp

/** Set in a YouTube song's request extras when it should play with its video. */
const val EXTRA_VIDEO = "video"

val MediaItem.wantsVideo: Boolean get() = requestMetadata.extras?.getBoolean(EXTRA_VIDEO) == true

val MediaItem.isYouTube: Boolean get() = mediaId.startsWith("yt:")

/** The same song with its video switched on or off (the audio is the same either way). */
fun MediaItem.withVideo(on: Boolean): MediaItem {
    val extras = Bundle(requestMetadata.extras ?: Bundle()).apply { putBoolean(EXTRA_VIDEO, on) }
    return buildUpon().setRequestMetadata(requestMetadata.buildUpon().setExtras(extras).build()).build()
}

/**
 * Builds media sources as usual, except YouTube songs in video mode: those get the music
 * video's picture stream played in step with the normal audio stream, so the sound (and
 * everything done with it: EQ, levelling, Direct output) is exactly as in audio mode.
 */
class VideoAwareMediaSourceFactory(private val app: TunogApp, private val base: MediaSource.Factory) : MediaSource.Factory {
    private val video by lazy { ProgressiveMediaSource.Factory(MediaSources.video(app)) }

    override fun setDrmSessionManagerProvider(p: DrmSessionManagerProvider): MediaSource.Factory = apply {
        base.setDrmSessionManagerProvider(p); video.setDrmSessionManagerProvider(p)
    }

    override fun setLoadErrorHandlingPolicy(p: LoadErrorHandlingPolicy): MediaSource.Factory = apply {
        base.setLoadErrorHandlingPolicy(p); video.setLoadErrorHandlingPolicy(p)
    }

    override fun getSupportedTypes(): IntArray = base.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val audio = base.createMediaSource(mediaItem)
        if (!mediaItem.isYouTube || !mediaItem.wantsVideo) return audio
        val id = mediaItem.mediaId.removePrefix("yt:")
        val picture = video.createMediaSource(MediaItem.fromUri(Uri.parse("ytv:$id")))
        // the audio source comes first, so the player still sees the song's own media item
        return MergingMediaSource(true, audio, picture)
    }
}
