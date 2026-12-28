package com.personal.tunog.riding

import com.personal.tunog.playback.StreamChangedException
import com.personal.tunog.playback.withFreshLink
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class FreshLinkTest {
    private class Refused : IOException()
    private fun run(good: String?, renew: (String) -> String, asked: MutableList<String>) =
        withFreshLink("a", renew, { it is Refused }, {}) { asked += it; if (it == good) it else throw Refused() }

    @Test fun aDeadLinkIsReplaced() {
        val asked = mutableListOf<String>()
        assertEquals("aaa", run("aaa", { it + "a" }, asked)) // the first new one is refused too
        assertEquals(listOf("a", "aa", "aaa"), asked)
    }

    @Test fun aGoodLinkIsLeftAlone() { assertEquals("a", run("a", { fail(); "" }, mutableListOf())) }

    @Test fun itGivesUpInTheEnd() {
        val asked = mutableListOf<String>()
        assertThrows(Refused::class.java) { run(null, { it + "a" }, asked) }
        assertEquals(4, asked.size)
    }

    @Test fun otherErrorsAndOtherFilesPassThrough() {
        assertThrows(Refused::class.java) { run("x", { throw IOException("no internet") }, mutableListOf()) }
        assertThrows(StreamChangedException::class.java) { run("x", { throw StreamChangedException() }, mutableListOf()) }
        var n = 0
        assertThrows(IOException::class.java) { withFreshLink("a", { it }, { it is Refused }, {}) { n++; throw IOException("offline") } }
        assertEquals(1, n)
    }
}
