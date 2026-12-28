package com.personal.tunog.riding

import com.personal.tunog.youtube.YouTubeRepository.Companion.versionOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StreamVersionTest {
    private fun url(host: String, itag: Int, lmt: Long, expire: Int) = "https://$host/videoplayback?expire=$expire&itag=$itag&clen=4176556&lmt=$lmt&sig=x$expire"

    @Test fun aNewAddressForTheSameFileIsTheSameVersion() =
        assertEquals(versionOf(url("a.googlevideo.com", 251, 1796495707743422, 1)), versionOf(url("b.googlevideo.com", 251, 1796495707743422, 2)))

    @Test fun anotherFormatOrEncodingIsNot() {
        val v = versionOf(url("a", 251, 1796495707743422, 1))
        assertNotEquals(v, versionOf(url("a", 251, 1800000000000000, 1)))
        assertNotEquals(v, versionOf(url("a", 140, 1796495707743422, 1)))
    }
}
