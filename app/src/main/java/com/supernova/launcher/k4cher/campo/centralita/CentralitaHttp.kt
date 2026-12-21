package com.supernova.launcher.k4cher.campo.centralita

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

// k4cher CAMPO: one request to the Centralita over HttpURLConnection (no
// library: the app has none for HTTP). Ten seconds to connect and ten to
// read; redirects are not followed, since a signature is made for one path;
// cleartext goes only where the network security config lets it.
internal object CentralitaHttp {

    class Answer(val code: Int, val body: ByteArray)

    private const val JSON = "application/json"
    private const val TIMEOUT_MS = 10_000
    private const val BUFFER = 8192
    private const val MAX_BYTES = 1_048_576

    @Throws(IOException::class)
    fun exchange(url: String, method: String, body: ByteArray?, headers: Map<String, String>): Answer {
        val connection = URL(url).openConnection() as? HttpURLConnection ?: throw IOException("not http")
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            connection.requestMethod = method
            connection.setRequestProperty("Accept", JSON)
            connection.setRequestProperty("User-Agent", "k4cher")
            headers.forEach(connection::setRequestProperty)
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", JSON)
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { it.write(body) }
            }
            val code = connection.responseCode
            val stream = if (code >= HttpURLConnection.HTTP_BAD_REQUEST) {
                connection.errorStream
            } else {
                connection.inputStream
            }
            return Answer(code, stream?.use(::readCapped) ?: ByteArray(0))
        } finally {
            connection.disconnect()
        }
    }

    private fun readCapped(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_BYTES) throw IOException("answer too large")
        }
        return out.toByteArray()
    }
}
