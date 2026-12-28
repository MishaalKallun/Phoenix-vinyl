package com.personal.tunog.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.network.HttpException
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.request.SuccessResult
import coil.size.Dimension
import coil.size.Scale
import java.util.concurrent.ConcurrentHashMap

/**
 * Covers, sharp and without a flash of the placeholder: the songs around the current one are
 * loaded ahead, and a cover that's already in memory is there from the first frame.
 */
object Covers {
    /** Where each cover is in memory, by the address it was asked for with. */
    private val inMemory = ConcurrentHashMap<String, MemoryCache.Key>()
    private val large = ConcurrentHashMap.newKeySet<String>()
    /** Large covers that don't exist (old videos). */
    private val none = ConcurrentHashMap.newKeySet<String>()

    private val music = Regex("(https://(?:lh3|yt3)\\.(?:googleusercontent|ggpht)\\.com/.+=)w\\d+-h\\d+(.*)")
    private val video = Regex("https://i\\d*\\.ytimg\\.com/vi(?:_webp)?/([\\w-]{11})/.*")

    /** The same picture in its largest useful size, or null when [url] isn't one of YouTube's. */
    fun sharp(url: String): String? =
        music.matchEntire(url)?.let { "${it.groupValues[1]}w1080-h1080${it.groupValues[2]}" }
            ?: video.matchEntire(url)?.let { "https://i.ytimg.com/vi/${it.groupValues[1]}/maxresdefault.jpg" }

    fun inMemory(loader: coil.ImageLoader, art: Any?): MemoryCache.Key? =
        inMemory[art.toString()]?.takeIf { art != null && loader.memoryCache?.get(it) != null }

    /** Gets the larger picture wherever a cover is shown larger than in a list. */
    object Loader : Interceptor {
        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            val asked = chain.request.data.toString()
            val w = (chain.size.width as? Dimension.Pixels)?.px ?: Int.MAX_VALUE
            val big = w >= 200
            val url = if (big) sharp(asked)?.takeIf { it !in none } else null
            if (url != null && url != asked) {
                val r = chain.proceed(chain.request.newBuilder().data(url).build())
                if (r is SuccessResult) return r.also { note(asked, it, true) }
                // offline or missing: the one that was asked for will do
                if ((((r as? coil.request.ErrorResult)?.throwable) as? HttpException)?.response?.code == 404) none += url
            }
            return chain.proceed(chain.request).also { if (it is SuccessResult) note(asked, it, big) }
        }

        private fun note(asked: String, r: SuccessResult, big: Boolean) {
            val key = r.memoryCacheKey ?: return
            if (inMemory.size > 4000) { inMemory.clear(); large.clear() }
            // a small one never takes the place of a large one
            if (big) { inMemory[asked] = key; large += asked } else if (asked !in large) inMemory[asked] = key
        }
    }
}

/** What to give AsyncImage for [art], so that it shows at once when it's in memory. */
@Composable
fun cover(art: Any?): Any? {
    val context = LocalContext.current
    return remember(art) {
        if (art == null) null
        else ImageRequest.Builder(context).data(art).placeholderMemoryCacheKey(Covers.inMemory(context.imageLoader, art)).build()
    }
}

/** Loads the covers of the two songs before and after the current one, in the order they play. */
@Composable
fun LoadCoversAhead(p: PlayerUi) {
    val context = LocalContext.current
    LaunchedEffect(p.currentIndex, p.playOrder, p.queue) {
        val at = p.playOrder.indexOf(p.currentIndex)
        if (at < 0) return@LaunchedEffect
        val px = context.resources.displayMetrics.let { minOf(it.widthPixels, it.heightPixels) }.coerceAtMost(1080)
        for (by in intArrayOf(0, 1, -1, 2, -2)) {
            val art = p.playOrder.getOrNull(at + by)?.let { p.queue.getOrNull(it) }?.mediaMetadata?.artworkUri ?: continue
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(art).size(px).scale(Scale.FILL).build())
        }
    }
}
