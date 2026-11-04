package com.example.saveshealthdata.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody
import okio.Buffer
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit

class OkHttpDocumentClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false).followSslRedirects(false)
        // api.hevyapp.com intermittently leaves HTTP/2 streams open until OkHttp times out.
        // HTTP/1.1 consistently returns the same small JSON payloads and closes them correctly.
        .protocols(listOf(Protocol.HTTP_1_1))
        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS).build(),
    private val maxBytes: Long = 3L * 1024 * 1024,
) : HttpDocumentClient {
    override suspend fun get(url: String, headers: Map<String, String>): HttpDocument = withContext(Dispatchers.IO) {
        var current = validate(url)
        repeat(6) { redirectIndex ->
            val requestBuilder = Request.Builder().url(current.toString())
                .header("User-Agent", "SaveSHealthData/1.0 (Android)")
                .header("Accept", "text/html, application/json;q=0.9, */*;q=0.1")
            headers.forEach(requestBuilder::header)
            val request = requestBuilder.get().build()
            val response = try { client.newCall(request).execute() }
            catch (error: Exception) { throw DocumentLoadException.Network(error) }
            response.use { res ->
                if (res.code in 300..399) {
                    if (redirectIndex == 5) throw DocumentLoadException.Http(res.code)
                    val location = res.header("Location") ?: throw DocumentLoadException.Http(res.code)
                    current = validate(current.resolve(location).toString())
                    return@use
                }
                if (!res.isSuccessful) throw DocumentLoadException.Http(res.code)
                val type = res.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
                if (type != "text/html" && type != "application/json" && type != "application/ld+json") {
                    throw DocumentLoadException.UnsupportedContentType(type)
                }
                val body = res.body ?: throw DocumentLoadException.UnsupportedContentType(type)
                val bytes = try {
                    readBounded(body)
                } catch (error: IOException) {
                    throw DocumentLoadException.Network(error)
                }
                val headers = res.headers.names().associateWith { name -> res.headers.values(name) }
                return@withContext HttpDocument(url, current.toString(), res.code, type, headers, bytes.toString(Charsets.UTF_8))
            }
        }
        throw DocumentLoadException.Http(310)
    }

    /**
     * BufferedSource.readByteArray(byteCount) requires exactly byteCount bytes and throws EOFException
     * for every normal response smaller than the limit. Read incrementally instead, while preserving
     * the response-size guard for chunked bodies whose Content-Length is unknown.
     */
    private fun readBounded(body: ResponseBody): ByteArray {
        if (body.contentLength() > maxBytes) throw DocumentLoadException.TooLarge()
        val source = body.source()
        val buffer = Buffer()
        var total = 0L
        while (total <= maxBytes) {
            val remaining = maxBytes + 1 - total
            val read = source.read(buffer, minOf(8_192L, remaining))
            if (read == -1L) break
            total += read
        }
        if (total > maxBytes) throw DocumentLoadException.TooLarge()
        return buffer.readByteArray()
    }

    private fun validate(raw: String): URI {
        val uri = try { URI(raw).normalize() } catch (_: Exception) { throw DocumentLoadException.InvalidUrl() }
        val host = uri.host?.lowercase() ?: throw DocumentLoadException.InvalidUrl()
        val allowedHost = host == "hevy.com" || host.endsWith(".hevy.com") || host == "api.hevyapp.com"
        if (uri.scheme?.lowercase() != "https" || !allowedHost || uri.userInfo != null) {
            throw DocumentLoadException.RedirectOutsideHevy()
        }
        return uri
    }
}
