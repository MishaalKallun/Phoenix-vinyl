package com.personal.tunog.ui.theme

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class PlayerStyle(val label: String, val blurb: String) {
    Vinyl("Vinyl", "Record shop: warm amber, sleeves and a turntable"),
    CD("CD player", "Chrome and glass: a shimmering disc and an LCD"),
    Cassette("Cassette deck", "80s tape deck: turning reels and typewriter labels"),
    Retro("Desktop player", "Late-90s computer player: green LCD, spectrum bars, beveled keys"),
    Modern("Modern", "Clean and current: big rounded covers, soft colour from the artwork, nothing in the way"),
    ;

    companion object {
        /** The saved style; the old Phoenix style became Modern. */
        fun of(name: String): PlayerStyle =
            entries.firstOrNull { it.name == name } ?: if (name == "Phoenix") Modern else Vinyl
    }
}

enum class ThemeMode { System, Dark, Light }

data class Look(
    val style: PlayerStyle,
    val mode: ThemeMode,
    val artColors: Boolean,
    /** Your main colour: tints backgrounds and surfaces. Null keeps the style's own. */
    val mainColor: Int? = null,
    /** Your accent colour: buttons, highlights, progress. Null uses album art or the style's. */
    val accentColor: Int? = null,
    /**
     * "Cleaner look": quieter tabs, the album's cover above the rack, no standing hints,
     * tidied YouTube titles and a narrower font for the CD style.
     */
    val clean: Boolean = false,
    /** The app's font; [AppFont.Style] keeps each player style's own. */
    val font: AppFont = AppFont.Style,
)

/**
 * Fonts to choose from. All are built into Android, so nothing is downloaded; a phone that
 * lacks one (some makers trim the list) shows its normal font instead.
 */
enum class AppFont(val label: String) {
    Style("Style's own"),
    Sans("Sans"),
    Condensed("Condensed"),
    Serif("Serif"),
    Mono("Mono"),
    Casual("Casual"),
    Handwritten("Handwritten"),
    SmallCaps("Small caps"),
    ;

    /** Null for [Style]: the player style decides. */
    val family: FontFamily?
        get() = when (this) {
            Style -> null
            Sans -> FontFamily.SansSerif
            Condensed -> systemFont("sans-serif-condensed")
            Serif -> FontFamily.Serif
            Mono -> FontFamily.Monospace
            Casual -> systemFont("casual")
            Handwritten -> FontFamily.Cursive
            SmallCaps -> systemFont("sans-serif-smallcaps")
        }

    /** Android's name for the font, for places outside Compose (the home-screen widget). */
    val systemName: String?
        get() = when (this) {
            Style -> null
            Sans -> "sans-serif"
            Condensed -> "sans-serif-condensed"
            Serif -> "serif"
            Mono -> "monospace"
            Casual -> "casual"
            Handwritten -> "cursive"
            SmallCaps -> "sans-serif-smallcaps"
        }

    companion object {
        fun of(name: String?): AppFont = entries.firstOrNull { it.name == name } ?: Style
    }
}

private fun systemFont(name: String) =
    FontFamily(androidx.compose.ui.text.font.Typeface(android.graphics.Typeface.create(name, android.graphics.Typeface.NORMAL)))

val LocalLook = staticCompositionLocalOf { Look(PlayerStyle.Vinyl, ThemeMode.System, true) }

/** Base colors of one style in one brightness; the accent is layered on top. */
private data class Paint(
    val bg: Color, val low: Color, val high: Color, val highest: Color,
    val text: Color, val dim: Color, val outline: Color, val outlineVariant: Color,
    val accent: Color, val secondary: Color, val error: Color,
)

val Amber = Color(0xFFE8A33D)

private fun paint(style: PlayerStyle, dark: Boolean): Paint = when (style) {
    PlayerStyle.Vinyl -> if (dark) Paint(
        Color(0xFF14110F), Color(0xFF1C1815), Color(0xFF26201C), Color(0xFF322A24),
        Color(0xFFF2E8DA), Color(0xFFB9AA96), Color(0xFF6B5D50), Color(0xFF3A322B),
        Amber, Color(0xFFC4502E), Color(0xFFFF8A73),
    ) else Paint(
        Color(0xFFF4ECDF), Color(0xFFEFE5D5), Color(0xFFE6D9C4), Color(0xFFDDCFB8),
        Color(0xFF3B2A20), Color(0xFF6E5A4A), Color(0xFF9C8A78), Color(0xFFD5C7B2),
        Color(0xFF9A5B12), Color(0xFFC4502E), Color(0xFFB3261E),
    )
    PlayerStyle.CD -> if (dark) Paint(
        Color(0xFF0D1015), Color(0xFF151A21), Color(0xFF1E252F), Color(0xFF28303C),
        Color(0xFFE7ECF3), Color(0xFF93A0B3), Color(0xFF56627A), Color(0xFF2C3441),
        Color(0xFF5CC8F5), Color(0xFFB38CFF), Color(0xFFFF8A80),
    ) else Paint(
        Color(0xFFF1F3F6), Color(0xFFE8ECF1), Color(0xFFDDE3EA), Color(0xFFD0D8E2),
        Color(0xFF18202B), Color(0xFF4D5A6C), Color(0xFF8A96A8), Color(0xFFC9D1DC),
        Color(0xFF0277BD), Color(0xFF6A47C9), Color(0xFFB3261E),
    )
    PlayerStyle.Cassette -> if (dark) Paint(
        Color(0xFF17121F), Color(0xFF201929), Color(0xFF2A2136), Color(0xFF352A44),
        Color(0xFFF4EAD5), Color(0xFFB8A9C0), Color(0xFF6E5E80), Color(0xFF3A2F48),
        Color(0xFFFF8A4C), Color(0xFF2EC4B6), Color(0xFFFF8A80),
    ) else Paint(
        Color(0xFFF7EFDF), Color(0xFFF0E5CF), Color(0xFFE7D8BC), Color(0xFFDCCBAA),
        Color(0xFF3A2C35), Color(0xFF6C5763), Color(0xFFA08E86), Color(0xFFD9C9AE),
        Color(0xFFD9480F), Color(0xFF0E8C80), Color(0xFFB3261E),
    )
    PlayerStyle.Retro -> if (dark) Paint(
        Color(0xFF121418), Color(0xFF1A1D23), Color(0xFF23272F), Color(0xFF2E333D),
        Color(0xFFD9DEE7), Color(0xFF8C95A6), Color(0xFF4C5466), Color(0xFF2B303A),
        Color(0xFF7CFF4F), Color(0xFFFFB020), Color(0xFFFF8A80),
    ) else Paint(
        Color(0xFFD4D7DD), Color(0xFFCACED6), Color(0xFFBDC2CC), Color(0xFFB0B6C2),
        Color(0xFF1B1F27), Color(0xFF454D5C), Color(0xFF7A8293), Color(0xFFA9AFBB),
        Color(0xFF1E7B1E), Color(0xFFB8650A), Color(0xFFB3261E),
    )
    // neutral greys so the artwork supplies the colour
    PlayerStyle.Modern -> if (dark) Paint(
        Color(0xFF0B0B0D), Color(0xFF141417), Color(0xFF1C1C20), Color(0xFF26262B),
        Color(0xFFF4F4F5), Color(0xFFA1A1AA), Color(0xFF52525B), Color(0xFF27272A),
        Color(0xFF8B9CFF), Color(0xFF5EEAD4), Color(0xFFFF8A80),
    ) else Paint(
        Color(0xFFFAFAFA), Color(0xFFF4F4F5), Color(0xFFEAEAEC), Color(0xFFE0E0E3),
        Color(0xFF18181B), Color(0xFF52525B), Color(0xFFA1A1AA), Color(0xFFE4E4E7),
        Color(0xFF4F46E5), Color(0xFF0F766E), Color(0xFFB3261E),
    )
}

private fun scheme(p: Paint, dark: Boolean, accent: Color): ColorScheme {
    val container = accent.copy(alpha = if (dark) 0.24f else 0.18f).compositeOver(if (dark) p.high else p.low)
    return if (dark) darkColorScheme(
        primary = accent, onPrimary = p.bg,
        primaryContainer = container, onPrimaryContainer = p.text,
        secondary = p.secondary, onSecondary = p.bg,
        secondaryContainer = container, onSecondaryContainer = p.text,
        tertiary = p.dim, onTertiary = p.bg,
        background = p.bg, onBackground = p.text,
        surface = p.bg, onSurface = p.text,
        surfaceVariant = p.high, onSurfaceVariant = p.dim,
        surfaceTint = accent,
        surfaceContainerLowest = p.bg, surfaceContainerLow = p.low, surfaceContainer = p.low,
        surfaceContainerHigh = p.high, surfaceContainerHighest = p.highest,
        outline = p.outline, outlineVariant = p.outlineVariant,
        error = p.error, onError = p.bg,
    ) else lightColorScheme(
        primary = accent, onPrimary = p.bg,
        primaryContainer = container, onPrimaryContainer = p.text,
        secondary = p.secondary, onSecondary = p.bg,
        secondaryContainer = container, onSecondaryContainer = p.text,
        tertiary = p.dim, onTertiary = p.bg,
        background = p.bg, onBackground = p.text,
        surface = p.bg, onSurface = p.text,
        surfaceVariant = p.high, onSurfaceVariant = p.dim,
        surfaceTint = accent,
        surfaceContainerLowest = p.bg, surfaceContainerLow = p.low, surfaceContainer = p.low,
        surfaceContainerHigh = p.high, surfaceContainerHighest = p.highest,
        outline = p.outline, outlineVariant = p.outlineVariant,
        error = p.error, onError = p.bg,
    )
}

private val base = Typography()

/** The phone's narrow sans: a more technical, "readout" feel than the default font. */
private val Condensed = FontFamily(androidx.compose.ui.text.font.Typeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.NORMAL)))

private fun typography(style: PlayerStyle, clean: Boolean, font: AppFont): Typography {
    val (styleFamily, weight) = when (style) {
        PlayerStyle.Vinyl -> FontFamily.Serif to FontWeight.SemiBold // record-sleeve serif
        PlayerStyle.CD -> (if (clean) Condensed else FontFamily.SansSerif) to FontWeight.Medium // clean digital
        PlayerStyle.Cassette -> FontFamily.Monospace to FontWeight.Bold // typewriter label
        PlayerStyle.Retro -> FontFamily.SansSerif to FontWeight.Bold // chunky desktop UI
        PlayerStyle.Modern -> FontFamily.SansSerif to FontWeight.SemiBold // plain and confident
    }
    // a chosen font is used everywhere, body text included; the style's own only in headings
    val chosen = font.family
    val family = chosen ?: styleFamily
    fun body(t: androidx.compose.ui.text.TextStyle) = if (chosen != null) t.copy(fontFamily = chosen) else t
    val tight = when (style) {
        PlayerStyle.Cassette -> (-0.3).sp
        PlayerStyle.Modern -> (-0.2).sp // tighter titles read as more modern
        else -> base.titleLarge.letterSpacing
    }
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = family),
        displayMedium = base.displayMedium.copy(fontFamily = family),
        displaySmall = base.displaySmall.copy(fontFamily = family),
        headlineLarge = base.headlineLarge.copy(fontFamily = family, fontWeight = weight),
        headlineMedium = base.headlineMedium.copy(fontFamily = family, fontWeight = weight),
        headlineSmall = base.headlineSmall.copy(fontFamily = family, fontWeight = weight),
        titleLarge = base.titleLarge.copy(fontFamily = family, fontWeight = weight, letterSpacing = tight),
        titleMedium = base.titleMedium.copy(fontFamily = family, fontWeight = weight, letterSpacing = tight),
        titleSmall = base.titleSmall.copy(fontFamily = family, fontWeight = weight, letterSpacing = tight),
        bodyLarge = body(base.bodyLarge), bodyMedium = body(base.bodyMedium), bodySmall = body(base.bodySmall),
        labelLarge = body(base.labelLarge), labelMedium = body(base.labelMedium), labelSmall = body(base.labelSmall),
    )
}

/**
 * App theme for the chosen [Look]. With album-art colors on, the accent follows the
 * current song's artwork, tuned so it stays readable on this style's background.
 */
@Composable
fun AppTheme(look: Look, artwork: Any?, content: @Composable () -> Unit) {
    val dark = when (look.mode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Dark -> true
        ThemeMode.Light -> false
    }
    val context = LocalContext.current
    var artColor by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(artwork, look.artColors) {
        artColor = if (!look.artColors) null else artwork?.let { runCatching { dominantColor(context, it) }.getOrNull() }
    }

    val p = paint(look.style, dark).let { base -> look.mainColor?.let { tinted(base, it, dark) } ?: base }
    val target = look.accentColor?.let { Color(it) } ?: artColor?.let { tuneAccent(it, dark) } ?: p.accent
    // The accent changes in one step: animating it rebuilt the whole colour scheme every frame
    // for most of a second, which recomposed the entire app at each song change.
    val colors = remember(p, dark, target) { scheme(p, dark, target) }
    val type = remember(look.style, look.clean, look.font) { typography(look.style, look.clean, look.font) }

    CompositionLocalProvider(LocalLook provides look) {
        MaterialTheme(colorScheme = colors, typography = type, content = content)
    }
}

private suspend fun dominantColor(context: Context, model: Any): Int? {
    val request = ImageRequest.Builder(context).data(model).allowHardware(false).size(96).memoryCachePolicy(coil.request.CachePolicy.READ_ONLY).build()
    val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
    return withContext(Dispatchers.Default) {
        val bmp: Bitmap = result.drawable.toBitmap()
        val p = Palette.from(bmp).generate()
        (p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.mutedSwatch ?: p.dominantSwatch)?.rgb
    }
}

/**
 * Surfaces in your main colour's hue: dark or light versions of it, so text stays readable
 * whatever colour you pick. Text colours stay the style's own.
 */
private fun tinted(p: Paint, argb: Int, dark: Boolean): Paint {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(argb, hsl)
    val s = hsl[1].coerceAtMost(if (dark) 0.45f else 0.35f)
    fun at(l: Float) = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], s, l)))
    return if (dark) p.copy(bg = at(0.07f), low = at(0.10f), high = at(0.14f), highest = at(0.19f), outlineVariant = at(0.22f))
    else p.copy(bg = at(0.95f), low = at(0.92f), high = at(0.88f), highest = at(0.83f), outlineVariant = at(0.80f))
}

/** Keeps the art color usable as an accent: enough saturation, readable lightness. */
private fun tuneAccent(argb: Int, dark: Boolean): Color? {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(argb, hsl)
    if (hsl[1] < 0.15f) return null // grey art: keep the style's own accent
    hsl[1] = hsl[1].coerceIn(0.45f, 0.85f)
    hsl[2] = if (dark) hsl[2].coerceIn(0.58f, 0.70f) else hsl[2].coerceIn(0.30f, 0.42f)
    return Color(ColorUtils.HSLToColor(hsl))
}
