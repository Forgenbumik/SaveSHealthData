package com.example.saveshealthdata.core.network

data class HttpDocument(
    val requestedUrl: String,
    val finalUrl: String,
    val statusCode: Int,
    val contentType: String?,
    val headers: Map<String, List<String>>,
    val body: String,
)

sealed class DocumentLoadException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidUrl : DocumentLoadException("Only HTTPS Hevy workout URLs are supported")
    class RedirectOutsideHevy : DocumentLoadException("The workout URL redirected outside Hevy")
    class Network(cause: Throwable) : DocumentLoadException("Could not connect to Hevy", cause)
    class Http(val status: Int) : DocumentLoadException("Hevy returned HTTP $status")
    class UnsupportedContentType(val value: String?) : DocumentLoadException("Unsupported response type: ${value ?: "unknown"}")
    class TooLarge : DocumentLoadException("Hevy response is too large")
}
