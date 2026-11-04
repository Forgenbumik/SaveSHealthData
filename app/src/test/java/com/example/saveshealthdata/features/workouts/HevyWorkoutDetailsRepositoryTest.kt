package com.example.saveshealthdata.features.workouts

import com.example.saveshealthdata.core.network.HttpDocument
import com.example.saveshealthdata.core.network.HttpDocumentClient
import com.example.saveshealthdata.features.workouts.data.HevyWorkoutDetailsRepository
import com.example.saveshealthdata.features.workouts.data.api.HevyWorkoutPageApi
import com.example.saveshealthdata.features.workouts.data.hevy.HevyPageInspector
import com.example.saveshealthdata.features.workouts.data.hevy.HevyWorkoutPageParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.SocketTimeoutException

class HevyWorkoutDetailsRepositoryTest {
    private val workoutJson = """{
      "name":"Day 1", "start_time":1791539469,
      "exercises":[{"title":"Bench press","sets":[{"indicator":"normal","weight_kg":50,"reps":8}]}]
    }"""

    @Test fun `retries a transient API timeout and then returns parsed workout`() = runBlocking {
        var calls = 0
        val client = object : HttpDocumentClient {
            override suspend fun get(url: String, headers: Map<String, String>): HttpDocument {
                calls++
                if (calls < 3) throw com.example.saveshealthdata.core.network.DocumentLoadException.Network(SocketTimeoutException("timeout"))
                return HttpDocument(url, url, 200, "application/json", emptyMap(), workoutJson)
            }
        }
        val repository = HevyWorkoutDetailsRepository(HevyWorkoutPageApi(client), HevyPageInspector(), HevyWorkoutPageParser())

        val result = repository.load("https://hevy.com/workout/id")

        assertEquals(3, calls)
        assertEquals("Bench press", result.workout.exercises.single().title)
    }

    @Test fun `reports API 404 as deleted without loading the HTML shell`() = runBlocking {
        var calls = 0
        val client = object : HttpDocumentClient {
            override suspend fun get(url: String, headers: Map<String, String>): HttpDocument {
                calls++
                throw com.example.saveshealthdata.core.network.DocumentLoadException.Http(404)
            }
        }
        val repository = HevyWorkoutDetailsRepository(HevyWorkoutPageApi(client), HevyPageInspector(), HevyWorkoutPageParser())

        val error = runCatching { repository.load("https://hevy.com/workout/deleted") }.exceptionOrNull()

        assertEquals(1, calls)
        assertTrue(error?.message?.contains("deleted", true) == true)
    }

    @Test fun `reports a missing shared workout distinctly`() = runBlocking {
        val html = "<html><head><title>Workout</title></head><body><main>Workout not found. This workout might not exist anymore.</main></body></html>"
        val client = object : HttpDocumentClient {
            override suspend fun get(url: String, headers: Map<String, String>) =
                HttpDocument(url, url, 200, "text/html", emptyMap(), html)
        }
        val repository = HevyWorkoutDetailsRepository(HevyWorkoutPageApi(client), HevyPageInspector(), HevyWorkoutPageParser())

        val error = runCatching { repository.load("https://hevy.com/workout/missing") }.exceptionOrNull()
        assertTrue(error?.message?.contains("not found", true) == true)
    }
}
