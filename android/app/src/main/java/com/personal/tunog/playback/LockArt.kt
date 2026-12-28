package com.personal.tunog.playback

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.FlagSet
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.personal.tunog.TunogApp
import com.personal.tunog.ui.theme.PlayerStyle
import java.io.ByteArrayOutputStream
import java.util.concurrent.CopyOnWriteArraySet

/**
 * The picture the lock screen and notification show: the song's cover set into the current
 * player style — on a record's label, printed on a disc, as a tape's sleeve, in the desktop
 * player's window, or plain and rounded on a soft wash of its own colours. Only the picture changes; the audio is untouched.
 */
object LockArt {
    private const val S = 512

    suspend fun render(app: TunogApp, artwork: android.net.Uri?): ByteArray? {
        val style = PlayerStyle.of(app.prefs.playerStyle)
        val cover = artwork?.let { uri ->
            val r = app.imageLoader.execute(ImageRequest.Builder(app).data(uri).size(S).allowHardware(false).memoryCachePolicy(coil.request.CachePolicy.READ_ONLY).build())
            ((r as? SuccessResult)?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        }
        val out = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        when (style) {
            PlayerStyle.Vinyl -> vinyl(c, cover)
            PlayerStyle.CD -> disc(c, cover)
            PlayerStyle.Cassette -> tape(c, cover)
            PlayerStyle.Retro -> desktop(c, cover)
            PlayerStyle.Modern -> modern(c, cover)
        }
        return ByteArrayOutputStream().use { b -> out.compress(Bitmap.CompressFormat.JPEG, 90, b); out.recycle(); b.toByteArray() }
    }

    private val f = S.toFloat()
    private fun paint(color: Int = Color.WHITE) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** The cover, drawn to fill a circle. */
    private fun coverCircle(c: Canvas, cover: Bitmap?, cx: Float, cy: Float, r: Float, fallback: Int) {
        if (cover == null) { c.drawCircle(cx, cy, r, paint(fallback)); return }
        val p = paint()
        val sh = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = 2 * r / minOf(cover.width, cover.height)
        sh.setLocalMatrix(Matrix().apply {
            postScale(scale, scale)
            postTranslate(cx - cover.width * scale / 2, cy - cover.height * scale / 2)
        })
        p.shader = sh
        c.drawCircle(cx, cy, r, p)
    }

    private fun coverRect(c: Canvas, cover: Bitmap?, r: RectF, fallback: Int) {
        if (cover == null) { c.drawRect(r, paint(fallback)); return }
        val side = minOf(cover.width, cover.height)
        val src = android.graphics.Rect((cover.width - side) / 2, (cover.height - side) / 2, (cover.width + side) / 2, (cover.height + side) / 2)
        c.drawBitmap(cover, src, r, Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun vinyl(c: Canvas, cover: Bitmap?) {
        c.drawColor(Color.rgb(0x2A, 0x1C, 0x12))
        val cx = f / 2; val r = f * 0.47f
        c.drawCircle(cx, cx, r, paint(Color.rgb(0x10, 0x10, 0x10)))
        val groove = paint(Color.argb(40, 255, 255, 255)).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
        var g = r * 0.42f
        while (g < r - 4) { c.drawCircle(cx, cx, g, groove); g += 5f }
        // light catching the grooves
        c.drawCircle(cx, cx, r, paint().apply {
            shader = SweepGradient(cx, cx, intArrayOf(0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF), null)
        })
        coverCircle(c, cover, cx, cx, r * 0.38f, Color.rgb(0xC8, 0x6B, 0x2A))
        c.drawCircle(cx, cx, f * 0.012f, paint(Color.rgb(0x2A, 0x1C, 0x12)))
    }

    private fun disc(c: Canvas, cover: Bitmap?) {
        c.drawColor(Color.rgb(0x1B, 0x22, 0x2C))
        val cx = f / 2; val r = f * 0.47f
        coverCircle(c, cover, cx, cx, r, Color.rgb(0xB8, 0xC4, 0xD0))
        // iridescent sheen over the print
        c.drawCircle(cx, cx, r, paint().apply {
            shader = SweepGradient(cx, cx, intArrayOf(0x20FF0000, 0x20FFFF00, 0x2000FF00, 0x2000FFFF, 0x200000FF, 0x20FF00FF, 0x20FF0000), null)
        })
        c.drawCircle(cx, cx, r * 0.2f, paint(Color.argb(200, 0xD8, 0xDE, 0xE6)))
        c.drawCircle(cx, cx, r * 0.075f, paint(Color.rgb(0x1B, 0x22, 0x2C)))
        c.drawCircle(cx, cx, r, paint(Color.argb(120, 255, 255, 255)).apply { style = Paint.Style.STROKE; strokeWidth = 3f })
    }

    private fun tape(c: Canvas, cover: Bitmap?) {
        c.drawColor(Color.rgb(0x2B, 0x26, 0x22))
        val shell = RectF(f * 0.06f, f * 0.2f, f * 0.94f, f * 0.8f)
        c.drawRoundRect(shell, 22f, 22f, paint(Color.rgb(0x1A, 0x1A, 0x1A)))
        // the sleeve's picture as the label
        val label = RectF(shell.left + 22, shell.top + 18, shell.right - 22, shell.bottom - 70)
        c.save(); c.clipRect(label)
        coverRect(c, cover, RectF(label.left, label.centerY() - label.width() / 2, label.right, label.centerY() + label.width() / 2), Color.rgb(0xE8, 0xDC, 0xC0))
        c.restore()
        // window with two reels
        val win = RectF(f * 0.3f, label.centerY() - 34, f * 0.7f, label.centerY() + 34)
        c.drawRoundRect(win, 30f, 30f, paint(Color.argb(220, 20, 20, 20)))
        listOf(win.left + 34, win.right - 34).forEach { x ->
            c.drawCircle(x, win.centerY(), 24f, paint(Color.rgb(0x5A, 0x3A, 0x22)))
            c.drawCircle(x, win.centerY(), 11f, paint(Color.rgb(0xEE, 0xEE, 0xEE)))
        }
        c.drawRect(RectF(shell.left + 60, shell.bottom - 52, shell.right - 60, shell.bottom - 14), paint(Color.rgb(0x2E, 0x2E, 0x2E)))
    }

    private fun desktop(c: Canvas, cover: Bitmap?) {
        c.drawColor(Color.rgb(0x6E, 0x7A, 0x8C))
        val win = RectF(f * 0.05f, f * 0.05f, f * 0.95f, f * 0.95f)
        c.drawRect(win, paint().apply { shader = LinearGradient(0f, win.top, 0f, win.bottom, Color.rgb(0xC9, 0xD1, 0xDC), Color.rgb(0x7D, 0x88, 0x99), Shader.TileMode.CLAMP) })
        c.drawRect(RectF(win.left, win.top, win.right, win.top + 26), paint().apply {
            shader = LinearGradient(win.left, 0f, win.right, 0f, Color.rgb(0x10, 0x24, 0x6A), Color.rgb(0x3A, 0x6E, 0xD0), Shader.TileMode.CLAMP)
        })
        val art = RectF(win.left + 16, win.top + 40, win.right - 16, win.bottom - 70)
        c.drawRect(RectF(art.left - 3, art.top - 3, art.right + 3, art.bottom + 3), paint(Color.rgb(0x30, 0x36, 0x40)))
        c.save(); c.clipRect(art)
        coverRect(c, cover, RectF(art.left, art.centerY() - art.width() / 2, art.right, art.centerY() + art.width() / 2), Color.BLACK)
        c.restore()
        // spectrum bars on a black LCD
        val lcd = RectF(win.left + 16, win.bottom - 58, win.right - 16, win.bottom - 14)
        c.drawRect(lcd, paint(Color.BLACK))
        val green = paint(Color.rgb(0x39, 0xFF, 0x5A))
        val n = 28
        val w = lcd.width() / n
        for (i in 0 until n) {
            val h = (0.25f + 0.7f * (0.5f + 0.5f * kotlin.math.sin(i * 0.9f) * kotlin.math.cos(i * 0.37f))) * (lcd.height() - 8)
            c.drawRect(lcd.left + i * w + 2, lcd.bottom - 4 - h, lcd.left + (i + 1) * w - 2, lcd.bottom - 4, green)
        }
    }

    /** Modern: the cover, rounded, on a blurred wash of itself. */
    private fun modern(c: Canvas, cover: Bitmap?) {
        c.drawColor(Color.rgb(0x14, 0x14, 0x17))
        if (cover == null) return
        // a cheap blur: shrink the cover to a few pixels and stretch it back with filtering
        val tiny = Bitmap.createScaledBitmap(cover, 12, 12, true)
        c.drawBitmap(tiny, null, RectF(0f, 0f, f, f), Paint(Paint.FILTER_BITMAP_FLAG))
        tiny.recycle()
        c.drawColor(Color.argb(90, 0, 0, 0))
        val inset = f * 0.12f
        val box = RectF(inset, inset, f - inset, f - inset)
        val p = paint()
        val sh = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = box.width() / minOf(cover.width, cover.height)
        sh.setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(box.left - (cover.width * scale - box.width()) / 2, box.top - (cover.height * scale - box.height()) / 2)
        })
        p.shader = sh
        c.drawRoundRect(box, f * 0.05f, f * 0.05f, p)
    }
}

/**
 * The player as the media session sees it: the same player, except the current song's
 * artwork is the styled picture from [LockArt] once it's ready.
 */
class StyledArtPlayer(player: Player) : ForwardingPlayer(player) {
    private val listeners = CopyOnWriteArraySet<Player.Listener>()
    private var art: Pair<String, ByteArray>? = null

    override fun addListener(listener: Player.Listener) { super.addListener(listener); listeners += listener }
    override fun removeListener(listener: Player.Listener) { super.removeListener(listener); listeners -= listener }

    override fun getMediaMetadata(): MediaMetadata {
        val md = super.getMediaMetadata()
        val a = art ?: return md
        if (a.first != currentMediaItem?.mediaId) return md
        return md.buildUpon().setArtworkUri(null).setArtworkData(a.second, MediaMetadata.PICTURE_TYPE_FRONT_COVER).build()
    }

    /** Main thread. */
    fun setArt(mediaId: String?, jpeg: ByteArray?) {
        art = if (mediaId != null && jpeg != null) mediaId to jpeg else null
        val md = mediaMetadata
        val events = Player.Events(FlagSet.Builder().add(Player.EVENT_MEDIA_METADATA_CHANGED).build())
        listeners.forEach { it.onMediaMetadataChanged(md); it.onEvents(this, events) }
    }
}
