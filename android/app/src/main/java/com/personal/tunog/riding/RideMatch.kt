package com.personal.tunog.riding

import com.personal.tunog.library.RomajiIndex
import java.text.Normalizer

/**
 * How well something said fits a name. Speech is heard imperfectly, so words may be spelled a
 * little differently ("rapsody"), split or joined ("radio head"), and small words hardly count.
 *
 * No Android in here, so it can be tested on its own.
 */
object RideMatch {
    /** From here on it's taken to be what was meant. */
    const val ENOUGH = 0.72

    private val marks = Regex("\\p{Mn}+")
    private val apostrophes = Regex("['’`]")
    private val notWords = Regex("[^\\p{L}\\p{N} ]")
    private val spaces = Regex("\\s+")
    private val brackets = Regex("\\([^)]*\\)|\\[[^]]*]|【[^】]*】")
    private val small = setOf("the", "a", "an", "by", "of", "and", "from", "in", "on", "to", "my", "me", "some", "please", "song", "with", "feat", "ft")

    fun norm(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(marks, "")
        .lowercase().replace(apostrophes, " ").replace(notWords, " ").replace(spaces, " ").trim()

    private class Word(val raw: String) {
        val fold = RomajiIndex.fold(raw)
        val weight = if (raw in small) 0.3 else raw.length.coerceAtMost(8).toDouble()
    }

    /** Text cut up once, to be compared many times. */
    class Text(s: String) {
        private val words = norm(s).split(' ').filter { it.isNotEmpty() }.map { Word(it) }
        internal val folds = words.map { it.fold }
        internal val weights = words.map { it.weight }
        internal val joined = folds.joinToString("")
        val isEmpty get() = folds.isEmpty()
    }

    /** What was asked for; "X by Y" is also understood as the thing X, made by Y. */
    class Query(s: String) {
        internal val all = Text(s)
        private val at = norm(s).lastIndexOf(" by ")
        internal val what = if (at > 0) Text(norm(s).substring(0, at)) else null
        internal val who = if (at > 0) Text(norm(s).substring(at + 4)) else null
    }

    /** A name to look among, with who it's by. [also] is another way to write them (romaji). */
    class Name(name: String, by: String? = null, also: String? = null, byAlso: String? = null) {
        internal val full = listOfNotNull(name, also).map { Text(it) }
        // "(Remastered 2011)" isn't something people say, so leaving it out costs nothing
        internal val core = listOfNotNull(name, also).map { n -> Text(n.replace(brackets, " ")).let { if (it.isEmpty) Text(n) else it } }
        internal val by = listOfNotNull(by, byAlso).map { Text(it) }
    }

    /** 0 to 1 for how well it fits, and some more when it's exactly the name. */
    fun score(q: Query, n: Name): Double {
        if (q.all.isEmpty) return 0.0
        val exact = (n.full + n.core).any { it.joined == q.all.joined }
        if (exact) return 1.3
        var best = 0.0
        for (i in n.core.indices) {
            val covered = cover(n.core[i], listOf(q.all))
            // it has to be named: an artist's name alone doesn't ask for each of their songs
            if (covered < 0.12) continue
            best = maxOf(best, 0.8 * cover(q.all, n.full + n.by) + 0.2 * covered)
        }
        val what = q.what; val who = q.who
        if (best > 0 && what != null && who != null && n.by.isNotEmpty()) {
            // the right name by somebody else isn't what was asked for
            if (cover(who, n.by) < 0.6) best *= 0.5
            else if ((n.full + n.core).any { it.joined == what.joined }) best = 1.3
        }
        return best
    }

    /** How much of [a] turns up in any of [b], 0 to 1; long words count for more. */
    private fun cover(a: Text, b: List<Text>): Double {
        val total = a.weights.sum()
        if (total == 0.0) return 0.0
        val hit = DoubleArray(a.folds.size)
        for (t in b) {
            for (i in a.folds.indices) for (j in t.folds.indices) {
                hit[i] = maxOf(hit[i], alike(a.folds[i], t.folds[j]))
                // one word heard as two, or two as one
                if (j + 1 < t.folds.size) hit[i] = maxOf(hit[i], joinedAlike(a.folds[i], t.folds[j] + t.folds[j + 1]))
                if (i + 1 < a.folds.size) {
                    val s = joinedAlike(a.folds[i] + a.folds[i + 1], t.folds[j])
                    hit[i] = maxOf(hit[i], s); hit[i + 1] = maxOf(hit[i + 1], s)
                }
            }
        }
        return a.weights.indices.sumOf { a.weights[it] * hit[it] } / total
    }

    private fun joinedAlike(a: String, b: String) = if (minOf(a.length, b.length) < 5) 0.0 else alike(a, b).let { if (it >= 0.85) it else 0.0 }

    /** 1 for the same word, less for one spelled a little differently, 0 for another word. */
    private fun alike(a: String, b: String): Double {
        if (a == b) return 1.0
        val long = maxOf(a.length, b.length)
        if (minOf(a.length, b.length) < 4 || (long - minOf(a.length, b.length)) > long * 0.26) return 0.0
        val s = 1 - edits(a, b).toDouble() / long
        return if (s >= 0.74) s else 0.0
    }

    /** How many letters to change, add or drop to get from one to the other. */
    private fun edits(a: String, b: String): Int {
        var before = IntArray(b.length + 1) { it }
        var now = IntArray(b.length + 1)
        for (i in 1..a.length) {
            now[0] = i
            for (j in 1..b.length) now[j] = minOf(before[j] + 1, now[j - 1] + 1, before[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            val t = before; before = now; now = t
        }
        return before[b.length]
    }
}
