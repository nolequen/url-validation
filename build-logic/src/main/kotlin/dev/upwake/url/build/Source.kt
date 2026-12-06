package dev.upwake.url.build

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration

class Source(
    val url: String,
    val bytes: ByteArray,
) {
    val sha256: String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    val text: String get() = bytes.toString(Charsets.UTF_8)

    companion object {
        private val client: HttpClient =
            HttpClient
                .newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30))
                .build()

        fun download(url: String): Source {
            val request =
                HttpRequest
                    .newBuilder(URI(url))
                    .timeout(Duration.ofMinutes(5))
                    .header("User-Agent", "url-validation-data-update")
                    .build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
            check(response.statusCode() == 200) { "GET $url failed with HTTP ${response.statusCode()}" }
            return Source(url, response.body())
        }
    }
}
