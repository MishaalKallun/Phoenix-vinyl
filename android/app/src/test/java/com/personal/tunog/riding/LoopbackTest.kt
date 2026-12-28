package com.personal.tunog.riding

import com.personal.tunog.drive.Loopback
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.*
import kotlin.concurrent.thread

class LoopbackTest {
    private val here = InetAddress.getByName("127.0.0.1")
    private fun answer(t: String) = when {
        "code=" in t -> Loopback.Answer("signed in", Result.success(t.substringAfter("code=")))
        "error=" in t -> Loopback.Answer("cancelled", Result.failure<String>(IOException("cancelled")))
        else -> Loopback.Answer<String>(null)
    }
    private fun get(port: Int, path: String): Pair<Int, String> {
        val c = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
        c.connectTimeout = 3000; c.readTimeout = 3000
        return c.responseCode to ((if (c.responseCode < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: "")
    }

    @Test(timeout = 8000) fun aSilentConnectionDoesNotHoldUpTheRealOne() {
        ServerSocket(0, 50, here).use { server ->
            val spare = List(3) { Socket(here, server.localPort) } // opened, but never says anything
            var page: Pair<Int, String>? = null
            var other: Pair<Int, String>? = null
            val browser = thread { other = get(server.localPort, "/favicon.ico"); page = get(server.localPort, "/?code=abc") }
            assertEquals("abc", Loopback.await(server) { answer(it) })
            browser.join()
            assertEquals(404, other!!.first)
            assertEquals(200 to "signed in", page)
            spare.forEach { it.close() }
        }
    }

    @Test(timeout = 8000) fun cancellingInTheBrowserEndsIt() {
        ServerSocket(0, 50, here).use { server ->
            thread { get(server.localPort, "/?error=access_denied") }
            assertThrows(IOException::class.java) { Loopback.await<String>(server) { answer(it) } }
        }
    }

    @Test(timeout = 8000) fun startingAgainEndsTheOldWait() {
        val server = ServerSocket(0, 50, here)
        thread { Thread.sleep(300); server.close() }
        assertThrows(IOException::class.java) { Loopback.await<String>(server) { answer(it) } }
    }
}
