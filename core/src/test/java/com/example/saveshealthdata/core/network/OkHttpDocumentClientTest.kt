package com.example.saveshealthdata.core.network

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OkHttpDocumentClientTest {
    @Test
    fun `reads a normal response smaller than the size limit without EOF`() = runBlocking {
        val body = """{"name":"Day 1","exercises":[]}"""
        val client = clientReturning(body)

        val document = OkHttpDocumentClient(client, maxBytes = 1_024)
            .get("https://api.hevyapp.com/workout/id")

        assertEquals(body, document.body)
    }

    @Test
    fun `rejects a response larger than the size limit`() = runBlocking {
        val client = clientReturning("123456")

        val error = runCatching {
            OkHttpDocumentClient(client, maxBytes = 5)
                .get("https://api.hevyapp.com/workout/id")
        }.exceptionOrNull()

        assertTrue(error is DocumentLoadException.TooLarge)
    }

    private fun clientReturning(body: String) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .header("Content-Type", "application/json")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        .build()
}
