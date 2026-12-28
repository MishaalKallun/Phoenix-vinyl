package com.personal.tunog.drive

import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/**
 * The small web server the browser comes back to after signing in. Every connection gets its own
 * thread: browsers open spare ones without ever sending anything, and one of those mustn't keep
 * the real one waiting (the page would load forever).
 */
internal object Loopback {
    /** What to show for a request (null: not found), and the end of the wait if this was the one. */
    class Answer<T>(val page: String?, val result: Result<T>? = null)

    /** Blocks until a request brings a result. Closing [server] ends it with an IOException. */
    fun <T> await(server: ServerSocket, quietMs: Int = 10_000, answer: (target: String) -> Answer<T>): T {
        val done = LinkedBlockingQueue<Result<T>>()
        thread(name = "sign-in", isDaemon = true) {
            while (true) {
                val sock = try { server.accept() } catch (e: IOException) { done.put(Result.failure(e)); break }
                thread(name = "sign-in request", isDaemon = true) {
                    try {
                        sock.use { s -> s.soTimeout = quietMs; reply(s, answer)?.let { done.put(it) } }
                    } catch (_: IOException) {
                        // a spare connection, or a browser that went away
                    }
                }
            }
        }
        return done.take().getOrThrow()
    }

    private fun <T> reply(sock: Socket, answer: (String) -> Answer<T>): Result<T>? {
        val reader = sock.getInputStream().bufferedReader()
        val target = (reader.readLine() ?: return null).split(' ').getOrNull(1) ?: "/"
        val a = answer(target)
        // the answer counts even if showing the page fails
        try {
            try { while (!reader.readLine().isNullOrEmpty()) Unit } catch (_: SocketTimeoutException) { }
            val out = sock.getOutputStream()
            val bytes = (a.page ?: "").toByteArray()
            val status = if (a.page == null) "404 Not Found" else "200 OK"
            out.write("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            out.write(bytes)
            out.flush()
        } catch (e: IOException) {
            if (a.result == null) throw e
        }
        return a.result
    }
}
