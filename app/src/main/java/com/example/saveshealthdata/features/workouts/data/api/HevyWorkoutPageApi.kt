package com.example.saveshealthdata.features.workouts.data.api

import com.example.saveshealthdata.core.network.HttpDocument
import com.example.saveshealthdata.core.network.HttpDocumentClient
import java.net.URI
import java.time.Instant

class HevyWorkoutPageApi(private val client: HttpDocumentClient) {
    suspend fun loadStructured(url: String): HttpDocument {
        val workoutId = URI(url).path.split('/').lastOrNull(String::isNotBlank)
            ?: error("The Hevy workout URL has no workout ID")
        return client.get(
            url = "https://api.hevyapp.com/workout/$workoutId",
            headers = mapOf(
                "Accept" to "application/json",
                "Content-Type" to "application/json",
                // The public Hevy endpoint intermittently stalls reused keep-alive connections.
                // Each payload is small, so a fresh connection is more reliable on mobile networks.
                "Connection" to "close",
                "x-api-key" to HEVY_WEB_API_KEY,
                "Hevy-Platform" to "web",
                "x-client-time" to Instant.now().epochSecond.toString(),
            ),
        )
    }

    suspend fun loadPage(url: String): HttpDocument = client.get(url)

    private companion object {
        // Public client identifier shipped in Hevy's web application. It is not a user's API key.
        const val HEVY_WEB_API_KEY = "shelobs_hevy_web"
    }
}
