package com.personal.tunog.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.text.SpannableString
import android.text.Spanned
import android.text.style.TypefaceSpan
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.Player
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.personal.tunog.R
import com.personal.tunog.TunogApp
import com.personal.tunog.app
import com.personal.tunog.ui.MainActivity
import com.personal.tunog.ui.theme.Look
import com.personal.tunog.ui.theme.PlayerStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Home-screen widget: the song playing, its cover, and the keys. It wears the app's player
 * style (each style has its own design) and the font picked in Settings.
 */
class PlayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Widget.update(context.app, Widget.player)
    }
}

object Widget {
    /** Set by PlaybackService while it runs. */
    @Volatile var player: Player? = null

    private var artKey: Any? = null
    private var art: Bitmap? = null
    /** The cover blurred right out, for the Modern style's frosted glass. */
    private var frosted: Bitmap? = null

    fun update(app: TunogApp, p: Player?) {
        val mgr = AppWidgetManager.getInstance(app)
        val ids = mgr.getAppWidgetIds(ComponentName(app, PlayerWidget::class.java))
        if (ids.isEmpty()) return
        val md = p?.currentMediaItem?.mediaMetadata
        val playing = p?.isPlaying == true
        val title = md?.title?.toString() ?: "Phoenix Vinyl"
        val artist = md?.artist?.toString() ?: "Tap to open"
        val artUri = md?.artworkUri

        fun push() {
            val look = app.look.value
            val style = look.style
            val v = RemoteViews(
                app.packageName,
                when (style) {
                    PlayerStyle.Vinyl -> R.layout.widget_player
                    PlayerStyle.CD -> R.layout.widget_style_cd
                    PlayerStyle.Cassette -> R.layout.widget_style_tape
                    PlayerStyle.Retro -> R.layout.widget_style_retro
                    PlayerStyle.Modern -> R.layout.widget_style_modern
                },
            )
            val font = fontFor(look)
            v.setTextViewText(R.id.widget_title, inFont(title, font))
            v.setTextViewText(R.id.widget_artist, inFont(artist, font))
            v.setImageViewResource(R.id.widget_play, if (playing) R.drawable.widget_ic_pause else R.drawable.widget_ic_play)

            val bmp = if (artKey == artUri) art else null
            when {
                bmp != null -> v.setImageViewBitmap(R.id.widget_art, bmp)
                style == PlayerStyle.Vinyl -> v.setImageViewResource(R.id.widget_art, R.drawable.widget_art_clip)
                else -> v.setImageViewResource(R.id.widget_art, R.drawable.widget_modern) // a note on a tile
            }
            if (style == PlayerStyle.Modern) {
                val glass = if (artKey == artUri) frosted else null
                if (glass != null) v.setImageViewBitmap(R.id.widget_glass_art, glass)
                else v.setImageViewResource(R.id.widget_glass_art, 0) // clear glass when there's no cover
            }

            v.setOnClickPendingIntent(R.id.widget_prev, key(app, KeyEvent.KEYCODE_MEDIA_PREVIOUS))
            v.setOnClickPendingIntent(R.id.widget_play, key(app, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            v.setOnClickPendingIntent(R.id.widget_next, key(app, KeyEvent.KEYCODE_MEDIA_NEXT))
            v.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            mgr.updateAppWidget(ids, v)
        }

        push()
        if (artUri != null && artKey != artUri) {
            // load the cover in the background, then show it
            app.appScope.launch(Dispatchers.IO) {
                val req = ImageRequest.Builder(app).data(artUri).size(160).allowHardware(false).memoryCachePolicy(coil.request.CachePolicy.READ_ONLY).build()
                val result = app.imageLoader.execute(req) as? SuccessResult
                art = result?.drawable?.toBitmap(160, 160)
                frosted = art?.let { frost(it) }
                artKey = artUri
                launch(Dispatchers.Main) { push() }
            }
        }
    }

    /** The font the widget's text is written in: the one picked in Settings, or the style's own. */
    private fun fontFor(look: Look): String =
        look.font.systemName ?: when (look.style) {
            PlayerStyle.Vinyl -> "serif"
            PlayerStyle.CD -> if (look.clean) "sans-serif-condensed" else "sans-serif-medium"
            PlayerStyle.Cassette -> "monospace"
            PlayerStyle.Retro -> "monospace" // LCD readout
            PlayerStyle.Modern -> "sans-serif"
        }

    /** Widgets can't be handed a font directly, but text carrying a font span keeps it. */
    private fun inFont(text: String, family: String): CharSequence =
        SpannableString(text).apply { setSpan(TypefaceSpan(family), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }

    /**
     * Frosted glass from the cover: shrink it to a few pixels and smoothly scale it back up,
     * which leaves only its soft colours — far blurrier than a blur filter, and cheap.
     */
    private fun frost(b: Bitmap): Bitmap {
        val tiny = Bitmap.createScaledBitmap(b, 8, 8, true)
        val mid = Bitmap.createScaledBitmap(tiny, 32, 32, true)
        return Bitmap.createScaledBitmap(mid, 160, 160, true)
    }

    /** A media-key press delivered to the player through Media3's media button receiver. */
    private fun key(app: TunogApp, code: Int): PendingIntent {
        val i = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(app, androidx.media3.session.MediaButtonReceiver::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
        return PendingIntent.getBroadcast(app, code, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
