package com.personal.tunog.library

import android.content.Context
import android.icu.text.Transliterator
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.text.Normalizer

/**
 * Romaji readings of Japanese titles, artists and albums ("残響散歌" → "Zankyou Sanka"), for
 * showing under Japanese text and for searching by romaji. Readings come from Kuromoji's
 * dictionary; they're worked out once per name in the background and kept on the player.
 */
class RomajiIndex(context: Context, private val scope: CoroutineScope) {
    // bump the name when the reading rules change, so names are read again
    private val file = File(context.filesDir, "romaji2.json").also { File(context.filesDir, "romaji.json").delete() }
    private val _map = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Japanese text → romaji. */
    val map: StateFlow<Map<String, String>> = _map.asStateFlow()

    fun of(text: String?): String? = text?.let { _map.value[it] }

    @OptIn(FlowPreview::class)
    fun follow(tracks: StateFlow<List<Track>>) {
        val io = CoroutineScope(scope.coroutineContext + Dispatchers.IO)
        io.launch { load() }
        tracks.debounce(3000).onEach { update(it) }.launchIn(io)
    }

    private fun update(tracks: List<Track>) {
        val known = _map.value
        val todo = tracks.flatMap { listOfNotNull(it.title, it.artist, it.album, it.albumArtist) }
            .distinct().filter { isJapanese(it) && it !in known }
        if (todo.isEmpty()) return
        runCatching {
            val tokenizer = com.atilika.kuromoji.ipadic.Tokenizer()
            val out = HashMap(known)
            for (t in todo) toRomaji(tokenizer, t)?.let { out[t] = it }
            _map.value = out
            save(out)
            Log.d(TAG, "romaji for ${todo.size} names")
        }.onFailure { Log.w(TAG, "romaji failed", it) }
    }

    private val kanaLatin: Transliterator by lazy { Transliterator.getInstance("Katakana-Latin; Hiragana-Latin") }

    private fun toRomaji(tk: com.atilika.kuromoji.ipadic.Tokenizer, text: String): String? {
        val words = ArrayList<String>()
        for (tok in tk.tokenize(text)) {
            val surface = tok.surface
            val reading = tok.reading?.takeIf { it != "*" }
            val particle = tok.partOfSpeechLevel1 == "助詞"
            val latin = when {
                // particles are read differently from how they're written
                particle && surface == "は" -> "wa"
                particle && surface == "へ" -> "e"
                particle && surface == "を" -> "o"
                reading != null -> plain(kanaLatin.transliterate(reading))
                isJapanese(surface) -> plain(kanaLatin.transliterate(surface))
                else -> surface
            }
            if (latin.isBlank()) continue
            val pos = tok.partOfSpeechLevel1
            // particles stay separate words; endings and suffixes join the word before
            if (words.isNotEmpty() && (pos == "助動詞" || tok.partOfSpeechLevel2 == "接尾" || latin.all { !it.isLetterOrDigit() })) {
                words[words.lastIndex] = words.last() + latin
            } else words += latin
        }
        val r = words.joinToString(" ")
            .replace(Regex("\\s*([(\\[「『（])\\s*"), " $1") // "word (other"
            .replace(Regex("\\s*([)\\]」』）])"), "$1")      // "other)"
            .replace(Regex("\\s+([,.!?、。！？])"), "$1")
            .replace(Regex("\\s+"), " ").trim()
        if (r.isEmpty() || r == text) return null
        return r.replaceFirstChar { it.uppercase() }
    }

    /** "zankyō" → "zankyou" style: long vowels written out, no accents. */
    private fun plain(s: String): String = Normalizer.normalize(
        s.replace("ā", "aa").replace("ī", "ii").replace("ū", "uu").replace("ē", "ee").replace("ō", "ou")
            .replace("~", "").replace("'", ""),
        Normalizer.Form.NFD,
    ).replace(Regex("\\p{Mn}+"), "")

    private fun load() = runCatching {
        if (!file.exists()) return@runCatching
        val o = JSONObject(file.readText())
        _map.value = o.keys().asSequence().associateWith { o.getString(it) }
    }

    @Synchronized
    private fun save(m: Map<String, String>) = runCatching {
        val o = JSONObject()
        m.forEach { (k, v) -> o.put(k, v) }
        val tmp = File(file.path + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file)
    }

    companion object {
        private const val TAG = "Romaji"
        private val jp = Regex("[\\u3040-\\u30ff\\u3400-\\u4dbf\\u4e00-\\u9fff\\uff66-\\uff9f]")
        fun isJapanese(s: String) = jp.containsMatchIn(s)

        /**
         * Folds text for forgiving search: lower case, no accents or spaces, and long vowels
         * shortened, so "zankyosanka", "Zankyou Sanka" and "zankyō" all match.
         */
        private val MARKS = Regex("\\p{Mn}+")
        private val SEPARATORS = Regex("[\\s\\-_.·・'’]")

        fun fold(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(MARKS, "")
            .replace(SEPARATORS, "")
            .replace("ou", "o").replace("oo", "o").replace("uu", "u").replace("ei", "e")
    }
}
