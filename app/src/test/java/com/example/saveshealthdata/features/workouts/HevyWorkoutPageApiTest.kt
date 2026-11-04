package com.example.saveshealthdata.features.workouts

import com.example.saveshealthdata.core.network.HttpDocument
import com.example.saveshealthdata.core.network.HttpDocumentClient
import com.example.saveshealthdata.features.workouts.data.api.HevyWorkoutPageApi
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HevyWorkoutPageApiTest {
    @Test fun `converts a public page URL to the web API request`() = runBlocking {
        val client = RecordingClient()
        val api = HevyWorkoutPageApi(client)

        api.loadStructured("https://hevy.com/workout/d471bdb0-d4f2-45e3-b23e-272dd8e81b5d")

        assertEquals("https://api.hevyapp.com/workout/d471bdb0-d4f2-45e3-b23e-272dd8e81b5d", client.url)
        assertEquals("shelobs_hevy_web", client.headers["x-api-key"])
        assertEquals("web", client.headers["Hevy-Platform"])
        assertEquals("close", client.headers["Connection"])
        assertTrue(client.headers["x-client-time"]!!.toLong() > 0)
    }

    private class RecordingClient : HttpDocumentClient {
        var url: String? = null
        var headers: Map<String, String> = emptyMap()

        override suspend fun get(url: String, headers: Map<String, String>): HttpDocument {
            this.url = url
            this.headers = headers
            return HttpDocument(url, url, 200, "application/json", emptyMap(), "{}")
        }
    }
}
