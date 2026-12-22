package com.yaksh.thali.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import java.net.HttpURLConnection
import java.net.URL

/** One HTTPS exchange. A seam so tests never touch the network. */
fun interface Http {
    /** Throws IOException when the server can't be reached at all. */
    fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse
}

/**
 * An [Http] whose exchange stops the moment the coroutine is cancelled. A blocking socket read
 * ignores cancellation (and Thread.interrupt), so without this a cancelled or timed-out parse
 * still waited out the connect and read timeouts.
 */
interface CancellableHttp : Http {
    /** Like [send], but cancellation drops the connection at once and throws CancellationException. */
    suspend fun sendCancellable(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse
}

/**
 * [Http.send] from a coroutine: cancellable when the [Http] is a [CancellableHttp], else a plain
 * blocking call on the caller's thread (the parsers are already on their IO dispatcher; test fakes
 * answer at once).
 */
suspend fun Http.call(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse =
    if (this is CancellableHttp) sendCancellable(method, url, headers, body) else send(method, url, headers, body)

data class HttpResponse(
    val code: Int,
    val body: String,
    /** Lower-case names; the first value of each. Only what callers read (e.g. `retry-after`). */
    val headers: Map<String, String> = emptyMap(),
)

/** [Http] over [HttpURLConnection]: no extra dependency, and it runs on the JVM for the evals. */
class UrlConnectionHttp(private val connectTimeoutMs: Int, private val readTimeoutMs: Int) : CancellableHttp {
    override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse =
        exchange(open(url), method, headers, body)

    /**
     * The blocking exchange runs on an IO thread while this coroutine waits on it. On cancellation
     * the coroutine resumes at once with the CancellationException (never Offline), and the
     * connection is dropped so the blocked read throws and frees its thread. That thread's result,
     * if it still comes, is ignored.
     */
    override suspend fun sendCancellable(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        val c = open(url)  // no network yet: this only builds the connection object
        val io = Dispatchers.IO.asExecutor()
        return suspendCancellableCoroutine<Result<HttpResponse>> { cont ->
            // Off the cancelling thread (often main): disconnect may wait on the connection's lock.
            cont.invokeOnCancellation { io.execute { runCatching { c.disconnect() } } }
            io.execute {
                if (cont.isActive) cont.resume(runCatching { exchange(c, method, headers, body) })
            }
        }.getOrThrow()
    }

    private fun open(url: String) = URL(url).openConnection() as HttpURLConnection

    private fun exchange(c: HttpURLConnection, method: String, headers: Map<String, String>, body: String?): HttpResponse {
        try {
            c.requestMethod = method
            c.connectTimeout = connectTimeoutMs
            c.readTimeout = readTimeoutMs
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val stream = if (code < 400) c.inputStream else c.errorStream
            val answered = c.headerFields.orEmpty().entries
                .mapNotNull { (k, v) -> k?.lowercase()?.let { it to v.firstOrNull().orEmpty() } }.toMap()
            return HttpResponse(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty(), answered)
        } finally {
            c.disconnect()
        }
    }
}
