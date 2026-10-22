package com.yaksh.thali.net

import java.net.HttpURLConnection
import java.net.URL

/** One HTTPS exchange. A seam so tests never touch the network. */
fun interface Http {
    /** Throws IOException when the server can't be reached at all. */
    fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse
}

data class HttpResponse(val code: Int, val body: String)

/** [Http] over [HttpURLConnection]: no extra dependency, and it runs on the JVM for the evals. */
class UrlConnectionHttp(private val connectTimeoutMs: Int, private val readTimeoutMs: Int) : Http {
    override fun send(method: String, url: String, headers: Map<String, String>, body: String?): HttpResponse {
        val c = URL(url).openConnection() as HttpURLConnection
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
            return HttpResponse(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            c.disconnect()
        }
    }
}
