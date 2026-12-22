package com.yaksh.thali.net

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread

/** [UrlConnectionHttp] against a server on localhost: no internet needed. */
class HttpCancelTest {

    private fun server(answer: ((ServerSocket) -> Unit)) = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).also { s ->
        thread(isDaemon = true) { runCatching { answer(s) } }
    }

    @Test fun aCancelledCallReturnsAtOnceNotAfterTheReadTimeout() {
        // Accepts, then never answers: a plain blocking read would sit out the whole read timeout.
        val silent = server { s -> s.accept().use { Thread.sleep(10_000) } }
        silent.use {
            val http = UrlConnectionHttp(connectTimeoutMs = 4_000, readTimeoutMs = 8_000)
            val started = System.nanoTime()
            val r = runBlocking { withTimeoutOrNull(300) { http.call("GET", "http://127.0.0.1:${it.localPort}/", emptyMap(), null) } }
            val tookMs = (System.nanoTime() - started) / 1_000_000
            assertNull(r)
            assertTrue("took ${tookMs}ms", tookMs < 2_000)
        }
    }

    @Test fun anAnsweredCallStillReadsTheResponse() {
        val ok = server { s ->
            s.accept().use { c ->
                val reader = c.getInputStream().bufferedReader()
                while (reader.readLine().orEmpty().isNotEmpty()) Unit  // the request's headers
                c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nRetry-After: 3\r\nConnection: close\r\n\r\nok".toByteArray())
                c.getOutputStream().flush()
            }
        }
        ok.use {
            val r = runBlocking { UrlConnectionHttp(4_000, 4_000).call("GET", "http://127.0.0.1:${it.localPort}/", emptyMap(), null) }
            assertEquals(200, r.code)
            assertEquals("ok", r.body)
            assertEquals("3", r.headers["retry-after"])
        }
    }
}
